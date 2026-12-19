package dev.nopvi.parrothunter.store

import android.os.Bundle
import android.widget.TextView
import dev.nopvi.parrothunter.core.Screen
import java.util.concurrent.Executors

class StoreActivity : Screen() {
    private lateinit var repository: StoreRepository
    private val queue = Executors.newSingleThreadExecutor()
    private var url = ""
    private var rootfsHash: android.widget.EditText? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = StoreRepository(this)
        heading("Parrot Store")
        note("Local Parrot package catalog + optional versioned HTTPS manifest. Downloaded files must match the manifest SHA-256.")
        val endpoint = field("Optional HTTPS catalog manifest URL")
        button("Load catalog") {
            url = endpoint.text.toString().trim()
            showOutput()
            task("Loading catalog") {
                val items = repository.load(url)
                runOnUiThread { render(items) }
                "Loaded ${items.size} signed-repository package entries${if (url.isBlank()) " from the built-in catalog" else " from HTTPS manifest"}."
            }
        }
        showOutput()
        task("Loading catalog") {
            val items = repository.load("")
            runOnUiThread { render(items) }
            "Loaded ${items.size} built-in catalog entries."
        }
    }
    private fun render(items: List<CatalogItem>) {
        items.forEach { item ->
            body.addView(TextView(this).apply {
                text = "${item.name}\n${item.description}\n${item.kind.uppercase()}"
                setTextColor(android.graphics.Color.WHITE); textSize = 15f; setPadding(0, 20, 0, 6)
            })
            when (item.kind) {
                "apt" -> button("Install ${item.id} in Parrot") {
                    task("Installing ${item.name}") { repository.install(item, java.io.File(".")) }
                }
                "rootfs" -> if (item.url == null) {
                    rootfsHash = field("Trusted rootfs SHA-256 sidecar")
                    button("Choose and verify Parrot ARM64 rootfs") {
                        val picker = android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT)
                            .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("application/octet-stream")
                        @Suppress("DEPRECATION")
                        startActivityForResult(picker, ROOTFS_REQUEST)
                    }
                    button("Install verified local rootfs") {
                        val file = java.io.File(filesDir, "downloads/rootfs-local.tar.xz")
                        if (!file.isFile) output.text = "Select the archive and verify its SHA-256 first."
                        else task("Installing Parrot rootfs") { repository.install(item, file) }
                    }
                }
                else -> {
                    var downloaded: java.io.File? = null
                    button("Download + verify SHA-256") {
                        task("Downloading ${item.name}") {
                            repository.download(item).also { downloaded = it }.let { "Verified: ${it.name}" }
                        }
                    }
                    button("Install verified ${item.name}") {
                        val file = downloaded ?: java.io.File(filesDir, "downloads/${item.id}.${if (item.kind == "rootfs") "tar.xz" else "bin"}")
                        if (!file.isFile) output.text = "Download and verify this item first."
                        else task("Installing ${item.name}") { repository.install(item, file) }
                    }
                }
            }
        }
    }

    @Deprecated("Uses the platform document picker for compatibility with API 26")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != ROOTFS_REQUEST || resultCode != RESULT_OK || data?.data == null) return
        val expected = rootfsHash?.text?.toString()?.trim().orEmpty()
        val uri = data.data!!
        task("Verifying rootfs archive") {
            val input = contentResolver.openInputStream(uri) ?: error("Could not read selected archive")
            val file = repository.importRootfs(input, expected)
            "SHA-256 verified and rootfs archive validated: ${file.name}"
        }
    }

    override fun onDestroy() { queue.shutdownNow(); repository.close(); super.onDestroy() }
    companion object { private const val ROOTFS_REQUEST = 5011 }
}
