package dev.nopvi.parrothunter.store

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.widget.Toast

class InstallStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
        val result = if (status == PackageInstaller.STATUS_SUCCESS) "APK installed" else "APK install failed: $message"
        Toast.makeText(context, result, Toast.LENGTH_LONG).show()
    }
    companion object { const val ACTION = "dev.nopvi.parrothunter.store.INSTALL_STATUS" }
}
