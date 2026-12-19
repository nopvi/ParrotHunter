package dev.nopvi.parrothunter.dex

import android.content.Context
import android.content.pm.PackageManager
import dev.nopvi.parrothunter.core.RootExecutor
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipFile

data class PayloadInfo(val file: File, val type: String, val sha256: String, val size: Long,
                       val entries: List<String>, val packageName: String? = null)

object PayloadInspector {
    private const val MAX_FILE = 256L * 1024 * 1024
    private const val MAX_ENTRIES = 100_000
    fun inspect(context: Context, file: File): PayloadInfo {
        require(file.isFile && !Files.isSymbolicLink(file.toPath()) && file.length() in 1..MAX_FILE) { "Payload must be a regular file up to 256 MiB" }
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) { val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count) }
        }
        val name = file.name.lowercase()
        val type = when {
            name.endsWith(".dex") -> "DEX"
            name.endsWith(".jar") -> "JAR"
            name.endsWith(".apk") -> "APK"
            name.endsWith(".sh") || name.endsWith(".py") || name.endsWith(".bin") -> "SCRIPT/PAYLOAD"
            else -> "FILE"
        }
        val entries = if (type in setOf("JAR", "APK")) ZipFile(file).use { zip ->
            require(zip.size() <= MAX_ENTRIES) { "Archive contains too many entries" }
            zip.entries().asSequence().map { it.name }.filter { it.length <= 512 && !it.startsWith("/") && ".." !in it.split('/') }.take(100).toList()
        } else emptyList()
        val packageName = if (type == "APK") context.packageManager.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_META_DATA)?.packageName else null
        return PayloadInfo(file, type, digest.digest().joinToString("") { "%02x".format(it) }, file.length(), entries, packageName)
    }

    fun executeInAndroidShell(file: File, mainClass: String, args: List<String>): String {
        require(file.isFile && file.canonicalFile.parentFile == file.parentFile?.canonicalFile) { "Untrusted payload path" }
        require(file.extension.lowercase() in setOf("dex", "jar", "sh", "py")) { "Only DEX, JAR, shell and Python payloads can run" }
        require(file.extension.lowercase() !in setOf("dex", "jar") || mainClass.matches(Regex("[A-Za-z_$][A-Za-z0-9_$.]*"))) {
            "Enter a valid DEX/JAR main class"
        }
        val quotedFile = RootExecutor.quote(file.absolutePath)
        val quotedArgs = args.joinToString(" ") { RootExecutor.quote(it) }
        val command = when {
            file.extension.lowercase() in setOf("dex", "jar") ->
                "command -v dalvikvm >/dev/null || { echo 'dalvikvm unavailable' >&2; exit 127; }; dalvikvm -cp $quotedFile ${RootExecutor.quote(mainClass)} $quotedArgs"
            file.extension.lowercase() == "py" -> "command -v python3 >/dev/null || exit 127; python3 $quotedFile $quotedArgs"
            else -> "command -v sh >/dev/null || exit 127; sh $quotedFile $quotedArgs"
        }
        return RootExecutor.run(command).requireSuccess()
    }

    fun executeInChroot(file: File, mainClass: String, args: List<String>): String {
        require(file.isFile && file.canonicalFile.parentFile == file.parentFile?.canonicalFile) { "Untrusted payload path" }
        require(file.extension.lowercase() in setOf("dex", "jar", "sh", "py")) { "Only DEX, JAR, shell and Python payloads can run" }
        require(file.extension.lowercase() !in setOf("dex", "jar") || mainClass.matches(Regex("[A-Za-z_$][A-Za-z0-9_$.]*"))) {
            "Enter a valid DEX/JAR main class"
        }
        val staged = "/data/local/tmp/parrothunter-${UUID.randomUUID().toString().replace("-", "")}.${file.extension.lowercase()}"
        RootExecutor.run("cp ${RootExecutor.quote(file.absolutePath)} ${RootExecutor.quote(staged)} && chmod 0700 ${RootExecutor.quote(staged)}").requireSuccess()
        val command = when {
            file.extension.lowercase() in setOf("dex", "jar") -> listOf("/usr/bin/dalvikvm", "-cp", staged, mainClass) + args
            file.extension.lowercase() == "py" -> listOf("/usr/bin/python3", staged) + args
            else -> listOf("/bin/sh", staged) + args
        }
        return try { RootExecutor.helper("parrot-boot", "--exec", *command.toTypedArray(), timeoutSeconds = 120).requireSuccess() }
        finally { RootExecutor.run("rm -f ${RootExecutor.quote(staged)}") }
    }
}
