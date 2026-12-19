package dev.nopvi.parrothunter.core

import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class ShellResult(val exitCode: Int, val output: String) {
    val ok get() = exitCode == 0
    fun requireSuccess(): String {
        check(ok) { "Command failed ($exitCode)\n$output" }
        return output
    }
}

object RootExecutor {
    const val ROOTFS = "/data/local/parrothunter"
    const val MODULE_BIN = "/data/adb/modules/parrothunter/system/bin"
    private const val PREFIX = "export PATH='$MODULE_BIN/ph-tools:$MODULE_BIN:/system/bin:/system/xbin:/sbin:/data/adb/magisk'; "
    @Volatile private var rootArgs: List<String>? = null
    fun quote(value: String): String {
        require('\u0000' !in value) { "NUL is not valid in a shell argument" }
        return "'" + value.replace("'", "'\\''") + "'"
    }

    @Synchronized fun rootPrefix(): List<String> {
        rootArgs?.let { return it }
        val errors = mutableListOf<String>()
        for (args in listOf(listOf("su", "-mm", "-c"), listOf("su", "-c"))) {
            val result = execute(args + "id -u", 20)
            if (result.ok && result.output.lineSequence().any { it.trim() == "0" }) {
                rootArgs = args
                return args
            }
            errors += "${args.joinToString(" ")}: ${result.output.trim()}"
        }
        error("Root access unavailable or denied. Grant ParrotHunter access in Magisk/KernelSU.\n${errors.joinToString("\n")}")
    }

    fun run(command: String, timeoutSeconds: Long = 45): ShellResult =
        execute(rootPrefix() + (PREFIX + "set -eu; " + command), timeoutSeconds)

    fun helper(name: String, vararg args: String, timeoutSeconds: Long = 45): ShellResult {
        require(name.matches(Regex("parrot-[a-z]+")))
        return run((listOf(name) + args).joinToString(" ", transform = ::quote), timeoutSeconds)
    }

    fun execute(args: List<String>, timeoutSeconds: Long): ShellResult {
        val reader = Executors.newSingleThreadExecutor()
        return try {
            val process = ProcessBuilder(args).redirectErrorStream(true).start()
            val output = reader.submit<String> {
                val text = StringBuilder()
                process.inputStream.bufferedReader().use { input ->
                    val buffer = CharArray(4096)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (text.length < 1024 * 1024) text.append(buffer, 0, minOf(count, 1024 * 1024 - text.length))
                    }
                }
                text.toString()
            }
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                process.inputStream.close()
                ShellResult(124, "Timed out after $timeoutSeconds seconds. A privileged child may still be running; inspect status before retrying.")
            } else ShellResult(process.exitValue(), output.get(5, TimeUnit.SECONDS))
        } catch (e: Exception) {
            ShellResult(127, e.message ?: e.javaClass.simpleName)
        } finally { reader.shutdownNow() }
    }
}
