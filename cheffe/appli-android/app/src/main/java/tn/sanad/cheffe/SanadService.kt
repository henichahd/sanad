// Foreground service: keeps the relay connection alive, rings and speaks alerts even when the phone is locked.
package tn.sanad.cheffe

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SanadService : Service() {

    companion object {
        private const val TAG = "SanadService"
        const val CANAL_SUIVI = "sanad_suivi"
        const val CANAL_ALERTE = "sanad_alertes"
        const val CANAL_INFO = "sanad_infos"
        const val CANAL_LIAISON = "sanad_liaison"
        const val NOTIF_SUIVI = 1
        const val NOTIF_ALERTE = 2
        const val NOTIF_LIAISON = 3
        const val LIAISON_PERDUE_MS = 90_000L
        const val RAPPEL_LIAISON_MS = 5 * 60_000L
        const val RALLUMER_ECRAN_MS = 30_000L
        private var prochainIdInfo = 100

        fun demarrer(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, SanadService::class.java))
        }
    }

    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var ble: LiaisonBle
    private var lecteur: MediaPlayer? = null
    private var vibreur: Vibrator? = null
    private var sonneEnCours = false
    private var volumeAvantAlerte: Int? = null
    private var dernierReveilEcran = 0L
    private var alerteAffichee: Triple<Int, Int, Boolean>? = null
    private val sansNouvellesSignalees = mutableSetOf<Int>()
    private var suiviPositionDemarre = false
    private var liaisonPerdueSignaleeA = 0L
    private val alertesAnnoncees = mutableSetOf<Triple<Int, Int, Boolean>>()
    private var derniereAnnonce = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Textes.charger(this)
        Voix.charger(this)
        Voix.demarrer(this)
        Stockage.charger(this)
        creerCanaux()
        passerAuPremierPlan()

        ble = LiaisonBle(this)
        Equipe.envoyer = { ligne -> ble.ecrire(ligne) }
        Equipe.informer = { texte -> notifierInfo(texte) }
        ble.demarrer()
        suivrePosition()

        portee.launch { Equipe.alertes.collect { majAlertes(it) } }
        portee.launch {
            while (isActive) {
                verifierSansNouvelles()
                verifierLiaison()
                verifierNotificationAlerte()
                Stockage.sauver(this@SanadService)
                delay(5_000)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        passerAuPremierPlan()
        suivrePosition()
        return START_STICKY
    }

    override fun onDestroy() {
        Stockage.sauver(this)
        portee.cancel()
        ble.arreter()
        arreterSonnerie()
        Voix.arreter()
        if (suiviPositionDemarre) getSystemService(LocationManager::class.java)?.removeUpdates(ecouteurPosition)
        Equipe.envoyer = null
        Equipe.informer = null
        super.onDestroy()
    }

    private fun aLaPosition() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun passerAuPremierPlan() {
        val ouvrir = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(this, CANAL_SUIVI)
            .setSmallIcon(R.drawable.ic_notif_sanad)
            .setContentTitle(t("suivi_titre"))
            .setContentText(t("suivi_texte"))
            .setOngoing(true)
            .setContentIntent(ouvrir)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val bluetooth = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            try {
                val types = if (aLaPosition()) bluetooth or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else bluetooth
                startForeground(NOTIF_SUIVI, notif, types)
            } catch (e: Exception) {
                Log.w(TAG, "Premier plan avec position refuse, sans position", e)
                startForeground(NOTIF_SUIVI, notif, bluetooth)
            }
        } else {
            startForeground(NOTIF_SUIVI, notif)
        }
    }

    private fun creerCanaux() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CANAL_SUIVI, t("canal_suivi"), NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CANAL_ALERTE, t("canal_alertes"), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CANAL_INFO, t("canal_infos"), NotificationManager.IMPORTANCE_DEFAULT)
        )
        nm.createNotificationChannel(
            NotificationChannel(CANAL_LIAISON, t("canal_liaison"), NotificationManager.IMPORTANCE_HIGH).apply {
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
    }

    private fun majAlertes(liste: List<Alerte>) {
        val nm = getSystemService(NotificationManager::class.java)
        val aSonner = liste.firstOrNull { it.sonne }
        val enCours = aSonner ?: liste.firstOrNull { it.active }

        if (aSonner != null) demarrerSonnerie() else arreterSonnerie()
        annoncerNouvelles(liste)

        if (enCours == null) {
            nm.cancel(NOTIF_ALERTE)
            alerteAffichee = null
            return
        }
        val cle = Triple(enCours.id, enCours.n, enCours.sonne)
        if (cle != alerteAffichee) {
            alerteAffichee = cle
            afficherNotificationAlerte(enCours)
        }
    }

    private fun annoncerNouvelles(liste: List<Alerte>) {
        for (a in liste) {
            if (!a.sonne) continue
            val cle = Triple(a.id, a.n, a.test)
            if (alertesAnnoncees.add(cle)) annoncer(a)
        }
    }

    private fun annoncer(a: Alerte) {
        derniereAnnonce = System.currentTimeMillis()
        val type = t(if (a.type == "SOS") "voix_sos" else "voix_chute")
        val p = Equipe.maPosition.value
        val lat = a.lat ?: Equipe.ouvrieres.value[a.id]?.lat
        val lon = a.lon ?: Equipe.ouvrieres.value[a.id]?.lon
        val texte = if (p != null && lat != null && lon != null) {
            val r = FloatArray(1)
            android.location.Location.distanceBetween(p.latitude, p.longitude, lat, lon, r)
            t("voix_alerte_distance", type, nomOuvriere(a.id, a.test), r[0].toInt())
        } else {
            t("voix_alerte", type, nomOuvriere(a.id, a.test))
        }
        Voix.annoncer(texte)
    }

    private fun verifierNotificationAlerte() {
        val a = alertesActives(Equipe.alertes.value).firstOrNull { it.sonne } ?: return
        val nm = getSystemService(NotificationManager::class.java)
        val presente = nm.activeNotifications.any { it.id == NOTIF_ALERTE }
        if (!presente) afficherNotificationAlerte(a)
        if (System.currentTimeMillis() - derniereAnnonce >= RALLUMER_ECRAN_MS) annoncer(a)
        rallumerEcranSiEteint(a)
        forcerVolumeAlarme()
    }

    @Suppress("DEPRECATION")
    private fun rallumerEcranSiEteint(a: Alerte) {
        val pm = getSystemService(PowerManager::class.java) ?: return
        val maintenant = System.currentTimeMillis()
        if (pm.isInteractive) return
        if (maintenant - dernierReveilEcran < RALLUMER_ECRAN_MS) return
        dernierReveilEcran = maintenant
        try {
            pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "sanad:alerte",
            ).acquire(10_000L)
        } catch (e: Exception) {
            Log.w(TAG, "Impossible de rallumer l'ecran", e)
        }
        getSystemService(NotificationManager::class.java).cancel(NOTIF_ALERTE)
        alerteAffichee = null
        afficherNotificationAlerte(a)
        try {
            startActivity(
                Intent(this, AlerteActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        } catch (e: Exception) {
            Log.w(TAG, "Ouverture directe de l'ecran d'alerte refusee", e)
        }
    }

    private fun forcerVolumeAlarme() {
        val am = getSystemService(AudioManager::class.java) ?: return
        try {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val actuel = am.getStreamVolume(AudioManager.STREAM_ALARM)
            if (volumeAvantAlerte == null) volumeAvantAlerte = actuel
            if (actuel < max) am.setStreamVolume(AudioManager.STREAM_ALARM, max, 0)
        } catch (e: Exception) {
            Log.w(TAG, "Volume de l'alarme non modifiable", e)
        }
    }

    private fun remettreVolume() {
        val avant = volumeAvantAlerte ?: return
        volumeAvantAlerte = null
        try {
            getSystemService(AudioManager::class.java)?.setStreamVolume(AudioManager.STREAM_ALARM, avant, 0)
        } catch (e: Exception) {
            Log.w(TAG, "Volume de l'alarme non remis", e)
        }
    }

    private fun afficherNotificationAlerte(a: Alerte) {
        val intention = Intent(this, AlerteActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(
            this, 1, intention, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val actives = Equipe.alertes.value.count { it.active }
        val titre = t(if (a.type == "SOS") "sos" else "glissade") + " : " + nomOuvriere(a.id, a.test) +
            (if (actives > 1) "  (+${actives - 1})" else "")
        val texte = t(if (a.sonne) "alerte_toucher" else "alerte_en_route")
        val notif = NotificationCompat.Builder(this, CANAL_ALERTE)
            .setSmallIcon(R.drawable.ic_notif_sanad)
            .setContentTitle(titre)
            .setContentText(texte)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(pi)
            .apply { if (a.sonne) setFullScreenIntent(pi, true) }
            .build()
        try {
            getSystemService(NotificationManager::class.java).notify(NOTIF_ALERTE, notif)
        } catch (e: SecurityException) {
            Log.w(TAG, "Notifications refusees", e)
        }
    }

    private fun demarrerSonnerie() {
        if (sonneEnCours) return
        sonneEnCours = true
        forcerVolumeAlarme()
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        if (uri != null) {
            try {
                lecteur = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(this@SanadService, uri)
                    isLooping = true
                    prepare()
                    start()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Sonnerie impossible", e)
                lecteur?.release()
                lecteur = null
            }
        }
        vibreur = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        vibreur?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 400), 0))
    }

    private fun arreterSonnerie() {
        if (sonneEnCours) remettreVolume()
        sonneEnCours = false
        lecteur?.let {
            try {
                if (it.isPlaying) it.stop()
            } catch (_: Exception) {
            }
            it.release()
        }
        lecteur = null
        vibreur?.cancel()
        vibreur = null
    }

    private fun verifierSansNouvelles() {
        val maintenant = System.currentTimeMillis()
        for (o in Equipe.ouvrieres.value.values) {
            val silence = o.dernierSignal > 0 && maintenant - o.dernierSignal > Equipe.SANS_NOUVELLES_MS
            if (silence && o.id !in sansNouvellesSignalees) {
                sansNouvellesSignalees += o.id
                notifierInfo(t("info_sans_nouvelles", nomOuvriere(o.id)))
            } else if (!silence) {
                sansNouvellesSignalees -= o.id
            }
        }
    }

    private fun verifierLiaison() {
        val nm = getSystemService(NotificationManager::class.java)
        val maintenant = System.currentTimeMillis()
        val connecte = Equipe.relaisConnecte.value
        if (connecte) {
            if (liaisonPerdueSignaleeA > 0) {
                nm.cancel(NOTIF_LIAISON)
                liaisonPerdueSignaleeA = 0
                notifierInfo(t("relais_retrouve"))
            }
            return
        }
        if (!Equipe.relaisDejaConnecte) return
        if (maintenant - Equipe.relaisChangeA < LIAISON_PERDUE_MS) return
        if (liaisonPerdueSignaleeA > 0 && maintenant - liaisonPerdueSignaleeA < RAPPEL_LIAISON_MS) return
        liaisonPerdueSignaleeA = maintenant
        val ouvrir = PendingIntent.getActivity(
            this, 3, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(this, CANAL_LIAISON)
            .setSmallIcon(R.drawable.ic_notif_sanad)
            .setContentTitle(t("relais_perdu_titre"))
            .setContentText(t("relais_perdu_texte"))
            .setStyle(NotificationCompat.BigTextStyle().bigText(t("relais_perdu_texte")))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setContentIntent(ouvrir)
            .build()
        try {
            nm.notify(NOTIF_LIAISON, notif)
        } catch (e: SecurityException) {
            Log.w(TAG, "Notifications refusees", e)
        }
    }

    private fun notifierInfo(texte: String) {
        val ouvrir = PendingIntent.getActivity(
            this, 2, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(this, CANAL_INFO)
            .setSmallIcon(R.drawable.ic_notif_sanad)
            .setContentTitle("Sanad")
            .setContentText(texte)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texte))
            .setContentIntent(ouvrir)
            .setAutoCancel(true)
            .build()
        try {
            getSystemService(NotificationManager::class.java).notify(prochainIdInfo++, notif)
        } catch (e: SecurityException) {
            Log.w(TAG, "Notifications refusees", e)
        }
    }

    private val ecouteurPosition = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            Equipe.majPosition(location)
        }

        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}

        @Deprecated("Ancienne methode, gardee pour Android 8 a 10")
        @Suppress("DEPRECATION")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }

    @SuppressLint("MissingPermission")
    private fun suivrePosition() {
        if (suiviPositionDemarre || !aLaPosition()) return
        val lm = getSystemService(LocationManager::class.java) ?: return
        for (fournisseur in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            try {
                if (!lm.isProviderEnabled(fournisseur)) continue
                lm.getLastKnownLocation(fournisseur)?.let { Equipe.majPosition(it) }
                lm.requestLocationUpdates(fournisseur, 2000L, 1f, ecouteurPosition, Looper.getMainLooper())
                suiviPositionDemarre = true
            } catch (e: Exception) {
                Log.w(TAG, "Position : $fournisseur indisponible", e)
            }
        }
    }
}

fun nomOuvriere(id: Int, test: Boolean = false) =
    if (test) t("ouvriere_test") else t("ceinture", id, t("couleur_${indexCouleur(id)}"))

fun indexCouleur(id: Int): Int = ((id - 1) % 8 + 8) % 8
