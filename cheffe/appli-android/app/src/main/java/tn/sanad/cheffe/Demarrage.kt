// Restarts the background service after the phone reboots.
package tn.sanad.cheffe

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class Demarrage : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!Permissions.bluetoothOk(context)) return
        try {
            SanadService.demarrer(context)
        } catch (e: Exception) {
            Log.w("SanadDemarrage", "Impossible de relancer le suivi", e)
        }
    }
}
