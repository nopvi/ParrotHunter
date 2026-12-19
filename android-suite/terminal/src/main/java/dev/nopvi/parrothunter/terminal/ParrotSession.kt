package dev.nopvi.parrothunter.terminal

import android.content.Context
import android.view.KeyEvent
import android.view.MotionEvent
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import dev.nopvi.parrothunter.core.RootExecutor
import java.util.concurrent.Executors

/** PTY launcher adapter; terminal rendering/ANSI handling is the licensed MikasaLinuxVX implementation. */
class ParrotSession(private val context: Context) {
    private val executor = Executors.newSingleThreadExecutor()
    @Volatile private var starting = true
    private val callbacks = object : TerminalSessionClient, TerminalViewClient {
        override fun onTextChanged(changedSession: TerminalSession) = view?.onScreenUpdated() ?: Unit
        override fun onTitleChanged(changedSession: TerminalSession) = view?.onScreenUpdated() ?: Unit
        override fun onSessionFinished(finishedSession: TerminalSession) = view?.onScreenUpdated() ?: Unit
        override fun onCopyTextToClipboard(session: TerminalSession, text: String?) {}
        override fun onPasteTextFromClipboard(session: TerminalSession?) {}
        override fun onBell(session: TerminalSession) {}
        override fun onColorsChanged(session: TerminalSession) = view?.invalidate() ?: Unit
        override fun onTerminalCursorStateChange(state: Boolean) {}
        override fun setTerminalShellPid(session: TerminalSession, pid: Int) {}
        override fun getTerminalCursorStyle(): Int = 0
        override fun onScale(scale: Float) = scale
        override fun onSingleTapUp(e: MotionEvent?) {}
        override fun shouldBackButtonBeMappedToEscape() = false
        override fun shouldEnforceCharBasedInput() = true
        override fun shouldUseCtrlSpaceWorkaround() = false
        override fun isTerminalViewSelected() = true
        override fun copyModeChanged(copyMode: Boolean) {}
        override fun onKeyDown(keyCode: Int, e: KeyEvent?, session: TerminalSession?) = false
        override fun onKeyUp(keyCode: Int, e: KeyEvent?) = false
        override fun onLongPress(event: MotionEvent?) = false
        override fun readControlKey() = false
        override fun readAltKey() = false
        override fun readShiftKey() = false
        override fun readFnKey() = false
        override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession?) = false
        override fun onEmulatorSet() {}
        override fun logError(tag: String?, message: String?) { android.util.Log.e(tag ?: "ParrotTerminal", message.orEmpty()) }
        override fun logWarn(tag: String?, message: String?) { android.util.Log.w(tag ?: "ParrotTerminal", message.orEmpty()) }
        override fun logInfo(tag: String?, message: String?) { android.util.Log.i(tag ?: "ParrotTerminal", message.orEmpty()) }
        override fun logDebug(tag: String?, message: String?) { android.util.Log.d(tag ?: "ParrotTerminal", message.orEmpty()) }
        override fun logVerbose(tag: String?, message: String?) {}
        override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) { android.util.Log.e(tag ?: "ParrotTerminal", message, e) }
        override fun logStackTrace(tag: String?, e: Exception?) { android.util.Log.e(tag ?: "ParrotTerminal", e?.message, e) }
        override fun hasLogLevelDebug() = false
        override fun hasLogLevelVerbose() = false
    }
    @Volatile private var view: TerminalView? = null
    @Volatile private var session: TerminalSession? = null

    fun attach(target: TerminalView) {
        view = target
        target.setTerminalViewClient(callbacks)
        target.isFocusableInTouchMode = true
        target.setBackgroundColor(android.graphics.Color.rgb(6, 15, 22))
        target.setTextSize((15f * target.resources.displayMetrics.scaledDensity).toInt())
        target.attachSession(session ?: return)
    }

    fun start(onMessage: (String) -> Unit) {
        executor.submit {
            runCatching {
                val rootArgs = runCatching { RootExecutor.rootPrefix() }.getOrNull()
                val preferred = rootArgs?.let { RootExecutor.run("command -v parrot-boot >/dev/null 2>&1 && parrot-boot --status") }
                val inChroot = preferred?.ok == true
                val env = if (inChroot) arrayOf(
                    "HOME=/home/parrot", "TERM=xterm-256color", "LANG=C.UTF-8",
                    "PATH=/data/adb/modules/parrothunter/system/bin/ph-tools:/data/adb/modules/parrothunter/system/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:/system/bin:/system/xbin:/sbin:/data/adb/magisk",
                ) else arrayOf(
                    "HOME=${context.filesDir.absolutePath}", "TERM=xterm-256color", "LANG=C.UTF-8",
                    "PATH=/system/bin:/system/xbin:/sbin:/data/adb/magisk:${System.getenv("PATH").orEmpty()}",
                    "ANDROID_ROOT=/system", "ANDROID_DATA=/data",
                )
                val target = view ?: error("Terminal view is no longer available")
                val shell = if (rootArgs == null) "/system/bin/sh" else rootArgs.first()
                val rootCommand = if (inChroot) "exec parrot-boot --shell" else "exec /system/bin/sh -i"
                val args = if (rootArgs == null) arrayOf("sh") else (rootArgs + rootCommand).toTypedArray()
                val cwd = if (inChroot) "/data/local/parrothunter" else context.filesDir.absolutePath
                target.post {
                    if (view !== target) return@post
                    runCatching {
                        // TerminalSession creates an Android Handler in its constructor, so bind it to the UI looper.
                        val started = TerminalSession(shell, cwd, args, env, 10000, callbacks)
                        session = started
                        started.updateSize(80, 24, 10, 20)
                        starting = false
                        target.attachSession(started)
                        onMessage(when {
                            inChroot -> "Parrot chroot terminal"
                            rootArgs != null -> "Android root shell. Start the chroot from the dashboard to enter Parrot."
                            else -> "Root unavailable: Android app shell. Grant root access and start the chroot to enter Parrot."
                        })
                    }.onFailure {
                        starting = false
                        session?.finishIfRunning()
                        session = null
                        onMessage("Could not start PTY: ${it.message}")
                    }
                }
            }.onFailure { starting = false; onMessage("Could not start PTY: ${it.message}") }
        }
    }

    fun write(text: String) { val bytes = text.toByteArray(Charsets.UTF_8); session?.write(bytes, 0, bytes.size) }
    fun running() = starting || session?.isRunning == true
    fun close() { starting = false; session?.finishIfRunning(); session = null; view = null; executor.shutdownNow() }
}
