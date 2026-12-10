// Bluetooth LE link to the relay (Nordic UART Service): scan, connect, send and receive text lines.
package tn.sanad.cheffe

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.util.Log
import java.util.UUID

@SuppressLint("MissingPermission")
class LiaisonBle(private val context: Context) {

    companion object {
        private const val TAG = "SanadBle"
        val SERVICE: UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
        val RX: UUID = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E")
        val TX: UUID = UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E")
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }

    private val adaptateur = context.getSystemService(BluetoothManager::class.java)?.adapter
    private val main = Handler(Looper.getMainLooper())

    private var actif = false
    private var enScan = false
    private var gatt: BluetoothGatt? = null
    private var rx: BluetoothGattCharacteristic? = null

    private val tampon = StringBuilder()
    private val fileEnvoi = ArrayDeque<ByteArray>()
    private var ecritureEnCours = true
    private var tailleMorceau = 20

    fun demarrer() {
        actif = true
        scanner()
    }

    fun arreter() {
        actif = false
        arreterScan()
        gatt?.close()
        gatt = null
        rx = null
        Equipe.majRelais(false)
    }

    fun ecrire(ligne: String) {
        main.post {
            if (gatt == null) {
                Log.w(TAG, "Relais non connecte, message perdu : $ligne")
                return@post
            }
            val octets = (ligne + "\n").toByteArray(Charsets.UTF_8)
            var i = 0
            while (i < octets.size) {
                val fin = minOf(i + tailleMorceau, octets.size)
                fileEnvoi.addLast(octets.copyOfRange(i, fin))
                i = fin
            }
            envoyerSuivant()
        }
    }

    private val rappelScan = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            main.post {
                if (gatt != null) return@post
                arreterScan()
                Log.i(TAG, "Relais trouve : ${result.device.address}")
                connecter(result.device)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            Log.w(TAG, "Scan echoue : $errorCode")
            main.post {
                enScan = false
                main.postDelayed({ scanner() }, 5000)
            }
        }
    }

    private fun scanner() {
        if (!actif || enScan || gatt != null) return
        val a = adaptateur
        if (a == null || !a.isEnabled) {
            main.postDelayed({ scanner() }, 5000)
            return
        }
        val filtre = ScanFilter.Builder().setServiceUuid(ParcelUuid(SERVICE)).build()
        val reglages = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        try {
            a.bluetoothLeScanner?.startScan(listOf(filtre), reglages, rappelScan)
            enScan = true
            Log.i(TAG, "Recherche du relais...")
        } catch (e: Exception) {
            Log.w(TAG, "Impossible de lancer le scan", e)
            main.postDelayed({ scanner() }, 5000)
        }
    }

    private fun arreterScan() {
        if (!enScan) return
        try {
            adaptateur?.bluetoothLeScanner?.stopScan(rappelScan)
        } catch (e: Exception) {
            Log.w(TAG, "stopScan", e)
        }
        enScan = false
    }

    private fun connecter(appareil: BluetoothDevice) {
        ecritureEnCours = true
        gatt = appareil.connectGatt(context, false, rappelGatt, BluetoothDevice.TRANSPORT_LE)
    }

    private fun deconnecte(g: BluetoothGatt) {
        g.close()
        if (gatt == g) gatt = null
        rx = null
        ecritureEnCours = true
        fileEnvoi.clear()
        tampon.clear()
        tailleMorceau = 20
        Equipe.majRelais(false)
        if (actif) main.postDelayed({ scanner() }, 2000)
    }

    private val rappelGatt = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            main.post {
                if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                    Log.i(TAG, "Connecte, demande de MTU")
                    if (!g.requestMtu(185)) g.discoverServices()
                } else {
                    Log.i(TAG, "Deconnecte (status $status)")
                    deconnecte(g)
                }
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            main.post {
                tailleMorceau = if (status == BluetoothGatt.GATT_SUCCESS) (mtu - 3).coerceIn(20, 180) else 20
                g.discoverServices()
            }
        }

        @Suppress("DEPRECATION")
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            main.post {
                val service = g.getService(SERVICE)
                val tx = service?.getCharacteristic(TX)
                val ecriture = service?.getCharacteristic(RX)
                if (tx == null || ecriture == null) {
                    Log.w(TAG, "Service Sanad introuvable sur cet appareil")
                    g.disconnect()
                    return@post
                }
                rx = ecriture
                g.setCharacteristicNotification(tx, true)
                val descripteur = tx.getDescriptor(CCCD)
                if (descripteur == null) {
                    Log.w(TAG, "Descripteur de notification absent")
                    g.disconnect()
                    return@post
                }
                descripteur.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                g.writeDescriptor(descripteur)
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            main.post {
                Log.i(TAG, "Liaison prete")
                Equipe.majRelais(true)
                ecritureEnCours = false
                envoyerSuivant()
            }
        }

        @Deprecated("Remplacee a partir d'Android 13, mais toujours appelee")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (c.uuid != TX) return
            val copie = c.value?.copyOf() ?: return
            main.post { recevoirMorceau(copie) }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            main.post {
                ecritureEnCours = false
                envoyerSuivant()
            }
        }
    }

    private fun recevoirMorceau(octets: ByteArray) {
        tampon.append(String(octets, Charsets.UTF_8))
        while (true) {
            val fin = tampon.indexOf("\n")
            if (fin < 0) break
            val ligne = tampon.substring(0, fin).trim()
            tampon.delete(0, fin + 1)
            if (ligne.isNotEmpty()) {
                Log.i(TAG, "<- $ligne")
                Equipe.recevoir(ligne)
            }
        }
        if (tampon.length > 1000) tampon.clear()
    }

    @Suppress("DEPRECATION")
    private fun envoyerSuivant() {
        if (ecritureEnCours) return
        val g = gatt ?: return
        val c = rx ?: return
        val morceau = fileEnvoi.removeFirstOrNull() ?: return
        c.value = morceau
        c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        ecritureEnCours = g.writeCharacteristic(c)
        if (!ecritureEnCours) {
            fileEnvoi.addFirst(morceau)
            ecritureEnCours = true
            main.postDelayed({
                ecritureEnCours = false
                envoyerSuivant()
            }, 200)
        }
    }
}
