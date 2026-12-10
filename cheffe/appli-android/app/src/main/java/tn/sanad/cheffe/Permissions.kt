// Checks and settings shortcuts for Bluetooth, location, notifications, full-screen alerts and battery.
package tn.sanad.cheffe

import android.Manifest
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

object Permissions {

    fun necessaires(): Array<String> {
        val liste = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            liste += Manifest.permission.BLUETOOTH_SCAN
            liste += Manifest.permission.BLUETOOTH_CONNECT
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            liste += Manifest.permission.POST_NOTIFICATIONS
        }
        return liste.toTypedArray()
    }

    private fun accordee(c: Context, p: String) =
        ContextCompat.checkSelfPermission(c, p) == PackageManager.PERMISSION_GRANTED

    fun bluetoothOk(c: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            accordee(c, Manifest.permission.BLUETOOTH_SCAN) && accordee(c, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            accordee(c, Manifest.permission.ACCESS_FINE_LOCATION)
        }

    fun positionOk(c: Context) = accordee(c, Manifest.permission.ACCESS_FINE_LOCATION)

    fun notificationsOk(c: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || accordee(c, Manifest.permission.POST_NOTIFICATIONS)

    fun bluetoothActive(c: Context): Boolean =
        c.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true

    fun pleinEcranOk(c: Context): Boolean =
        Build.VERSION.SDK_INT < 34 ||
            c.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    fun ouvrirReglagePleinEcran(c: Context) {
        if (Build.VERSION.SDK_INT < 34) return
        ouvrir(c, Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${c.packageName}")))
    }

    fun batterieOk(c: Context): Boolean =
        c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

    fun ouvrirReglageBatterie(c: Context) {
        ouvrir(c, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${c.packageName}")))
    }

    fun ouvrirReglagesAppli(c: Context) {
        ouvrir(c, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}")))
    }

    fun ouvrirReglagesBluetooth(c: Context) {
        ouvrir(c, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
    }

    private fun ouvrir(c: Context, i: Intent) {
        try {
            c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            ouvrirSecours(c)
        }
    }

    private fun ouvrirSecours(c: Context) {
        try {
            c.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
        }
    }
}
