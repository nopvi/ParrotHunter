package dev.nopvi.parrothunter.dex

import android.os.Bundle
import android.content.Intent
import dev.nopvi.parrothunter.core.Screen
import java.io.File

class DexActivity : Screen() {
    private lateinit var path: android.widget.EditText
    private lateinit var args: android.widget.EditText
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        heading("DEX & Payload Manager")
        note("Inspect and hash local .dex/.jar/.apk files. Execution is explicit and runs only a path you enter; review payloads before granting root.")
        path = field("Private app path, e.g. /data/user/0/dev.nopvi.parrothunter/files/payload.dex")
        val mainClass = field("DEX/JAR main class (required for bytecode execution)")
        args = field("Arguments (space separated; quote paths in payload code)")
        button("Import payload from device storage") {
            val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            @Suppress("DEPRECATION")
            startActivityForResult(picker, IMPORT_REQUEST)
        }
        button("Inspect + SHA-256") {
            task("Inspecting") {
                val info = PayloadInspector.inspect(this, checkedPath())
                "${info.type}\nFile: ${info.file.absolutePath}\nBytes: ${info.size}\nSHA-256: ${info.sha256}\nPackage: ${info.packageName ?: "n/a"}\nZIP entries: ${info.entries.joinToString()}"
            }
        }
        button("Execute in Android root shell") {
            confirmPayload(false, mainClass)
        }
        button("Execute inside mounted Parrot chroot") {
            confirmPayload(true, mainClass)
        }
        note("Android package files are inspected only here. Install APKs through Parrot Store so Android's package installer can verify and ask for approval.")
        showOutput()
    }
    private fun checkedPath(): File {
        val value = path.text.toString().trim()
        require(value.isNotBlank() && !value.contains('\u0000')) { "Enter a payload path" }
        val file = File(value).canonicalFile
        require(file.path.startsWith(filesDir.canonicalPath + File.separator)) { "Payload must be inside ParrotHunter private files" }
        return file
    }
    private fun confirmPayload(chroot: Boolean, mainClass: android.widget.EditText) {
        task("Inspecting payload before approval") {
            val info = PayloadInspector.inspect(this, checkedPath())
            require(info.file.extension.lowercase() in setOf("dex", "jar", "sh", "py")) {
                "APK and data files can be inspected but not executed"
            }
            val warning = if (chroot) "Runs as chroot root; shared Android mounts can still affect the host." else "Runs with Android root privileges."
            runOnUiThread {
                android.app.AlertDialog.Builder(this)
                    .setTitle("Review payload")
                    .setMessage("${info.type}: ${info.file.name}\nSHA-256: ${info.sha256}\n\n$warning")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Execute") { _, _ ->
                        if (chroot) task("Executing in chroot") {
                            PayloadInspector.executeInChroot(checkedPath(), mainClass.text.toString().trim(), splitArgs())
                        } else task("Executing as Android root") {
                            PayloadInspector.executeInAndroidShell(checkedPath(), mainClass.text.toString().trim(), splitArgs())
                        }
                    }
                    .show()
            }
            "Payload inspected. Verify the SHA-256 shown in the approval dialog."
        }
    }
    private fun splitArgs() = args.text.toString().trim().split(Regex("\\s+"), limit = 100).filter(String::isNotBlank)

    @Deprecated("Uses the platform document picker on API 26")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != IMPORT_REQUEST || resultCode != RESULT_OK || data?.data == null) return
        val uri = data.data!!
        task("Importing payload") {
            val displayName = contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                .orEmpty()
            val extension = displayName.substringAfterLast('.', "").lowercase()
            require(extension in setOf("dex", "jar", "apk", "sh", "py", "bin")) { "Choose a .dex, .jar, .apk, .sh, .py, or .bin file" }
            val directory = File(filesDir, "payloads").apply { mkdirs() }
            val imported = File(directory, "${java.util.UUID.randomUUID()}.$extension")
            val input = contentResolver.openInputStream(uri) ?: error("Could not read selected file")
            try {
                input.use { source -> imported.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= 256L * 1024 * 1024) { "Payload exceeds 256 MiB" }
                        output.write(buffer, 0, count)
                    }
                    require(total > 0) { "Selected file is empty" }
                } }
                val info = PayloadInspector.inspect(this, imported)
                runOnUiThread { path.setText(imported.absolutePath) }
                "Imported ${info.type} (${info.size} bytes)\nSHA-256: ${info.sha256}"
            } catch (e: Exception) {
                imported.delete()
                throw e
            }
        }
    }

    companion object { private const val IMPORT_REQUEST = 5201 }
}
