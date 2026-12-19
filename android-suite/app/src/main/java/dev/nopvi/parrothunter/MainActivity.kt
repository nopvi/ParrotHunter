package dev.nopvi.parrothunter

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import dev.nopvi.parrothunter.core.RootExecutor as Root
import dev.nopvi.parrothunter.core.Screen
import dev.nopvi.parrothunter.terminal.TerminalActivity
import dev.nopvi.parrothunter.store.StoreActivity
import dev.nopvi.parrothunter.dex.DexActivity

class MainActivity : Screen() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        heading("ParrotHunter")
        note("Parrot ARM64 • terminal • KeX • device tools")
        button("Refresh root / module / chroot status") { status() }
        button("Start chroot") { task("Mounting") { Root.helper("parrot-boot", "--mount").requireSuccess() } }
        button("Stop chroot") { confirm("Close terminals and stop KeX first. Busy mounts will be kept.") {
            task("Unmounting") { Root.helper("parrot-kill").requireSuccess() }
        } }
        button("Terminal") { startActivity(Intent(this, TerminalActivity::class.java)) }
        button("Parrot Store") { startActivity(Intent(this, StoreActivity::class.java)) }
        button("DEX & Payload Manager") { startActivity(Intent(this, DexActivity::class.java)) }
        heading("KeX desktop")
        note("Set a password in Terminal with parrot-kex passwd. VNC listens on localhost only.")
        button("Start KeX") { task("Starting KeX") { Root.helper("parrot-kex", "start", timeoutSeconds = 90).requireSuccess() } }
        button("Stop KeX") { task("Stopping KeX") { Root.helper("parrot-kex", "stop").requireSuccess() } }
        button("Open VNC client") {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("vnc://127.0.0.1:5901"))) }
                .onFailure { output.text = "Install a VNC client and connect to 127.0.0.1:5901." }
        }
        heading("USB HID / BadUSB")
        note("Use your own 8-byte keyboard-report file in the payload manager. No preset payloads are bundled.")
        button("HID status") { task("HID status") { Root.helper("parrot-hid", "status").requireSuccess() } }
        button("Enable HID gadget") { confirm("Changes USB connectivity. This refuses to detach Android's existing USB gadget.") {
            task("Enabling HID") { Root.helper("parrot-hid", "enable", "--confirm").requireSuccess() }
        } }
        button("Disable HID gadget") { confirm("Disconnect the ParrotHunter keyboard gadget?") {
            task("Disabling HID") { Root.helper("parrot-hid", "disable", "--confirm").requireSuccess() }
        } }
        heading("Wi-Fi monitor / injection support")
        val iface = field("External Wi-Fi interface", "wlan1")
        button("Inspect radio capabilities") { task("Checking radio") { Root.helper("parrot-wifi", "capabilities", iface.text.toString()).requireSuccess() } }
        for (mode in listOf("monitor", "managed")) button("Set $mode mode") {
            val name = iface.text.toString()
            confirm("Set $name to $mode mode? This disconnects that adapter.") {
                task("Changing interface mode") { Root.helper("parrot-wifi", mode, name, "--confirm").requireSuccess() }
            }
        }
        note("Injection depends on the adapter, firmware and driver. Capability inspection does not transmit test frames.")
        showOutput()
        status()
    }
    private fun status() = task("Checking device") {
        Root.run("""
            echo "Root: ${'$'}(id)"
            echo "Kernel: ${'$'}(uname -r)"
            if command -v magisk >/dev/null 2>&1; then echo "Magisk: ${'$'}(magisk -v)"; else echo 'Magisk: not detected'; fi
            if [ -d /data/adb/ksu ]; then echo 'KernelSU: present'; else echo 'KernelSU: not detected'; fi
            if [ -f /data/adb/modules/parrothunter/module.prop ]; then echo 'ParrotHunter module: installed'; else echo 'ParrotHunter module: missing'; fi
            if command -v parrot-boot >/dev/null 2>&1; then parrot-boot --status || true; else echo 'Chroot helpers: unavailable'; fi
        """.trimIndent()).requireSuccess()
    }
}
