package dev.nopvi.parrothunter.store

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import dev.nopvi.parrothunter.core.RootExecutor
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.tukaani.xz.XZInputStream
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

data class CatalogItem(val id: String, val name: String, val kind: String, val description: String,
                       val url: String? = null, val sha256: String? = null)

class StoreRepository(private val context: Context) {
    private val worker = Executors.newSingleThreadExecutor()
    private val destination = File(context.filesDir, "downloads").apply { mkdirs() }

    fun load(manifestUrl: String): List<CatalogItem> {
        val json = if (manifestUrl.isBlank()) context.assets.open("catalog.json").bufferedReader().use { it.readText() }
        else fetchManifest(manifestUrl)
        val root = JSONObject(json)
        require(root.optInt("version") == 1) { "Unsupported catalog version" }
        val array = root.getJSONArray("items")
        require(array.length() <= 500) { "Catalog contains too many entries" }
        val items = (0 until array.length()).map { index ->
            val entry = array.getJSONObject(index)
            val item = CatalogItem(
                entry.getString("id"), entry.getString("name"), entry.getString("kind"),
                entry.optString("description"), entry.optString("url").takeIf(String::isNotBlank),
                entry.optString("sha256").lowercase().takeIf(String::isNotBlank),
            )
            require(item.id.matches(Regex("[a-z0-9][a-z0-9+._-]{0,80}"))) { "Invalid item id" }
            require(item.name.length <= 120 && item.description.length <= 500) { "Catalog text too long" }
            require(item.kind in setOf("apt", "apk", "rootfs", "file")) { "Unsupported item kind: ${item.kind}" }
            if (item.kind == "apt") require(item.url == null && item.sha256 == null) { "APT uses signed repository metadata, not file URLs" }
            else if (item.kind == "rootfs" && item.url == null && item.sha256 == null) Unit
            else require(item.url != null && item.sha256?.matches(Regex("[0-9a-f]{64}")) == true) {
                "${item.id} needs an HTTPS URL and SHA-256"
            }
            item.url?.let(::requireHttps)
            item
        }
        require(items.map { it.id }.toSet().size == items.size) { "Catalog contains duplicate item IDs" }
        return items
    }

    fun download(item: CatalogItem): File {
        require(item.kind != "apt") { "APT packages install from Parrot's signed repository" }
        val url = requireHttps(requireNotNull(item.url))
        val expected = requireNotNull(item.sha256)
        val extension = when (item.kind) { "rootfs" -> "tar.xz"; "apk" -> "apk"; else -> "bin" }
        val target = File(destination, "${item.id}.$extension")
        val partial = File(destination, "${item.id}.partial")
        try {
            val connection = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "ParrotHunter/1")
            }
            connection.connect()
            if (connection.responseCode in 300..399) error("Redirects are not accepted for downloads")
            check(connection.responseCode == 200) { "Download failed: HTTP ${connection.responseCode}" }
            val length = connection.contentLengthLong
            require(length in 1..MAX_DOWNLOAD) { "Invalid/oversized download ($length bytes)" }
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            connection.inputStream.use { input -> partial.outputStream().buffered().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= MAX_DOWNLOAD) { "Download exceeds 8 GiB" }
                    digest.update(buffer, 0, count)
                    output.write(buffer, 0, count)
                }
            } }
            connection.disconnect()
            check(total == length) { "Download length mismatch" }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            check(actual == expected) { "SHA-256 mismatch (expected $expected, got $actual)" }
            if (item.kind == "rootfs") validateRootfs(partial)
            check(partial.renameTo(target)) { "Could not finalize verified download" }
            return target
        } catch (e: Exception) {
            partial.delete()
            throw e
        }
    }

    fun importRootfs(input: InputStream, expectedSha256: String): File {
        require(expectedSha256.matches(Regex("[0-9a-fA-F]{64}"))) { "Enter the 64-character SHA-256 from the trusted build sidecar" }
        val partial = File(destination, "rootfs-local.partial")
        val target = File(destination, "rootfs-local.tar.xz")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            input.use { source -> partial.outputStream().buffered().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = source.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= MAX_DOWNLOAD) { "Rootfs archive exceeds 8 GiB" }
                    digest.update(buffer, 0, count)
                    output.write(buffer, 0, count)
                }
            } }
            require(total > 0) { "Empty rootfs archive" }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            check(actual.equals(expectedSha256, ignoreCase = true)) { "Rootfs SHA-256 mismatch" }
            validateRootfs(partial)
            check(partial.renameTo(target)) { "Could not finalize verified rootfs" }
            File(destination, "rootfs-local.sha256").writeText(actual)
            return target
        } catch (e: Exception) {
            partial.delete()
            throw e
        }
    }

    private fun validateRootfs(file: File) {
        val entries = HashMap<String, Char>()
        val links = HashMap<String, String>()
        var count = 0
        var total = 0L
        TarArchiveInputStream(XZInputStream(file.inputStream().buffered())).use { tar ->
            while (true) {
                val entry = tar.nextEntry ?: break
                val name = entry.name
                require(!name.startsWith('/') && '\\' !in name && name.none { it.code < 32 }) { "Unsafe archive path" }
                val parts = name.split('/').filter { it.isNotEmpty() && it != "." }
                require(parts.none { it == ".." }) { "Archive path traversal" }
                val path = parts.joinToString("/")
                if (path.isEmpty() && entry.isDirectory) continue
                require(path.isNotEmpty() && !entry.isSparse) { "Unsupported archive entry" }
                val kind = when {
                    entry.isSymbolicLink -> 's'
                    entry.isLink -> 'h'
                    entry.isDirectory -> 'd'
                    entry.isFile -> 'f'
                    else -> error("Special archive entry not allowed: $path")
                }
                val previous = entries.put(path, kind)
                require(previous == null || kind == 'd' && previous == 'd') { "Duplicate entry: $path" }
                if (kind == 's') require(entry.linkName.isNotEmpty() && entry.linkName.none { it.code < 32 })
                if (kind == 'h') {
                    val raw = entry.linkName
                    require(!raw.startsWith('/') && '\\' !in raw && raw.split('/').none { it == ".." }) { "Unsafe hard link" }
                    links[path] = raw.split('/').filter { it.isNotEmpty() && it != "." }.joinToString("/")
                }
                require(entry.size in 0..MAX_ENTRY)
                total += entry.size
                require(total <= MAX_EXPANDED && ++count <= MAX_ENTRIES) { "Rootfs exceeds extraction limits" }
            }
        }
        fun checkParents(path: String) {
            var parent = path.substringBeforeLast('/', "")
            while (parent.isNotEmpty()) {
                require(entries[parent] == null || entries[parent] == 'd') { "Archive writes through link: $path" }
                parent = parent.substringBeforeLast('/', "")
            }
        }
        entries.keys.forEach(::checkParents)
        links.values.forEach { target ->
            checkParents(target)
            require(entries[target] == 'f') { "Invalid hard link target" }
        }
        require(count > 0 && (entries["etc/parrothunter/release"] == 'f' || entries["etc/parrothunter/release"] == 'd')) {
            "Archive is not a ParrotHunter ARM64 rootfs"
        }
    }

    fun install(item: CatalogItem, file: File): String {
        if (item.kind != "apt") {
            require(file.isFile && file.canonicalFile.parentFile == destination.canonicalFile) { "Untrusted download path" }
        }
        return when (item.kind) {
            "apt" -> {
                require(item.id.matches(Regex("[a-z0-9][a-z0-9+.-]*")))
                RootExecutor.helper("parrot-boot", "--exec", "/bin/sh", "-c", "/usr/bin/apt-get update && /usr/bin/apt-get install --yes --no-install-recommends ${item.id}",
                    timeoutSeconds = 900).requireSuccess()
            }
            "apk" -> installApk(file)
            "rootfs" -> installRootfs(file, item.sha256 ?: File(destination, "rootfs-local.sha256").takeIf { it.isFile }?.readText()?.trim()
                ?: error("Verify the local rootfs SHA-256 before installation"))
            "file" -> "Verified and saved to ${file.absolutePath} (no install action is defined)."
            else -> error("Unsupported install kind")
        }
    }

    private fun installApk(file: File): String {
        require(context.packageManager.canRequestPackageInstalls()) { "Allow ParrotHunter to install APKs in Android Settings first" }
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                file.inputStream().use { input -> session.openWrite(file.name, 0, file.length()).use { out -> input.copyTo(out); session.fsync(out) } }
                val intent = Intent(context, InstallStatusReceiver::class.java).setAction(InstallStatusReceiver.ACTION)
                val pending = android.app.PendingIntent.getBroadcast(context, id, intent,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_MUTABLE)
                session.commit(pending.intentSender)
            }
            return "Android package installer opened for ${file.name}. Approve the system confirmation to continue."
        } catch (e: Exception) {
            installer.abandonSession(id)
            throw e
        }
    }

    private fun installRootfs(file: File, expectedSha256: String): String {
        require(expectedSha256.matches(Regex("[0-9a-fA-F]{64}"))) { "Invalid rootfs SHA-256" }
        val path = RootExecutor.quote(file.absolutePath)
        val checksum = RootExecutor.quote(expectedSha256.lowercase())
        return RootExecutor.run("""
            set -eu
            source=$path
            expected=$checksum
            target='${RootExecutor.ROOTFS}'
            [ -f "${'$'}source" ] || { echo 'Verified rootfs file is not accessible to su' >&2; exit 1; }
            actual=${'$'}(sha256sum "${'$'}source" | awk '{print ${'$'}1}')
            [ "${'$'}actual" = "${'$'}expected" ] || { echo 'Rootfs changed after verification' >&2; exit 1; }
            [ ! -e "${'$'}target" ] || { echo 'Rootfs already exists; refusing to overwrite it' >&2; exit 1; }
            command -v xz >/dev/null 2>&1 || { echo 'Install BusyBox xz applet before rootfs import' >&2; exit 1; }
            command -v tar >/dev/null 2>&1 || { echo 'Install BusyBox tar applet before rootfs import' >&2; exit 1; }
            stage='/data/local/parrothunter-staging-'"${'$'}${'$'}"
            [ ! -e "${'$'}stage" ] || { echo 'Staging path already exists' >&2; exit 1; }
            mkdir -m 0700 "${'$'}stage"
            if ! xz -dc "${'$'}source" | tar --numeric-owner -xpf - -C "${'$'}stage"; then
                rm -rf "${'$'}stage"
                echo 'Rootfs extraction failed; no partial rootfs installed' >&2
                exit 1
            fi
            [ -s "${'$'}stage/etc/parrothunter/release" ] && [ -x "${'$'}stage/bin/bash" ] || { rm -rf "${'$'}stage"; echo 'Rootfs identity check failed' >&2; exit 1; }
            chmod 0755 "${'$'}stage"
            mv "${'$'}stage" "${'$'}target"
            echo 'Installed rootfs atomically. Start it from the dashboard.'
        """.trimIndent(), 900).requireSuccess()
    }

    fun installDownloadedApk(contextUri: Uri) {
        context.startActivity(Intent(Intent.ACTION_INSTALL_PACKAGE).setData(contextUri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    private fun fetchManifest(url: String): String {
        val endpoint = requireHttps(url)
        val connection = (endpoint.openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false; connectTimeout = 15_000; readTimeout = 30_000
            setRequestProperty("Accept-Encoding", "identity")
        }
        try {
            connection.connect()
            check(connection.responseCode == 200) { "Manifest HTTP ${connection.responseCode}" }
            val length = connection.contentLengthLong
            require(length in 2..1024 * 1024) { "Manifest is missing or too large" }
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val text = StringBuilder()
                val buffer = CharArray(8192)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    require(text.length + count <= 1024 * 1024) { "Manifest exceeds 1 MiB" }
                    text.append(buffer, 0, count)
                }
                text.toString()
            }
        } finally { connection.disconnect() }
    }

    private fun requireHttps(value: String): URL {
        val parsed = URL(value)
        require(parsed.protocol == "https" && parsed.host.isNotBlank() && parsed.userInfo == null && parsed.port in listOf(-1, 443)) {
            "Catalog and item URLs must use HTTPS without credentials or custom ports"
        }
        return parsed
    }

    fun close() { worker.shutdownNow() }
    companion object {
        private const val MAX_DOWNLOAD = 8L * 1024 * 1024 * 1024
        private const val MAX_ENTRY = 64L * 1024 * 1024 * 1024
        private const val MAX_EXPANDED = 64L * 1024 * 1024 * 1024
        private const val MAX_ENTRIES = 1_000_000
    }
}
