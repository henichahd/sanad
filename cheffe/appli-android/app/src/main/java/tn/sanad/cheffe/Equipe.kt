// App state: belts heard over LoRa, open alerts and the leader's position (StateFlow).
package tn.sanad.cheffe

import android.location.Location
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.cos

enum class EtatOuvriere { OK, PENCHEE, ALERTE }

data class Ouvriere(
    val id: Int,
    val lat: Double? = null,
    val lon: Double? = null,
    val fix: Boolean = false,
    val dernierSignal: Long = 0L,
    val etat: EtatOuvriere = EtatOuvriere.OK,
    val batterie: Int? = null,
    val minutes30: Int? = null,
    val minutes60: Int? = null,
    val flexions: Int? = null,
    val bilanSimule: Boolean = false,
    val positionA: Long = 0L,
)

data class Alerte(
    val id: Int,
    val n: Int,
    val type: String,
    val debut: Long,
    val lat: Double? = null,
    val lon: Double? = null,
    val vueA: Long? = null,
    val fermeeA: Long? = null,
    val annuleeParOuvriere: Boolean = false,
    val test: Boolean = false,
    val distanceFermeture: Float? = null,
    val raison: String? = null,
    val etatOuvriere: String? = null,
) {
    val active: Boolean get() = fermeeA == null
    val sonne: Boolean get() = active && vueA == null
}

object Equipe {
    const val SANS_NOUVELLES_MS = 3 * 60 * 1000L
    const val DISTANCE_ARRIVEE_M = 30f

    private val _ouvrieres = MutableStateFlow<Map<Int, Ouvriere>>(emptyMap())
    val ouvrieres: StateFlow<Map<Int, Ouvriere>> = _ouvrieres.asStateFlow()

    private val _alertes = MutableStateFlow<List<Alerte>>(emptyList())
    val alertes: StateFlow<List<Alerte>> = _alertes.asStateFlow()

    private val _relaisConnecte = MutableStateFlow(false)
    val relaisConnecte: StateFlow<Boolean> = _relaisConnecte.asStateFlow()

    var relaisDejaConnecte = false
        private set
    var relaisChangeA = System.currentTimeMillis()
        private set

    private val batterieSignalee = mutableSetOf<Int>()

    private val _loraRelais = MutableStateFlow<Boolean?>(null)
    val loraRelais: StateFlow<Boolean?> = _loraRelais.asStateFlow()

    private val _maPosition = MutableStateFlow<Location?>(null)
    val maPosition: StateFlow<Location?> = _maPosition.asStateFlow()

    var envoyer: ((String) -> Unit)? = null
    var informer: ((String) -> Unit)? = null

    private var compteurTest = 0

    fun recevoir(ligne: String) {
        val c = Protocole.lire(ligne)
        if (c.containsKey("RELAIS")) {
            _loraRelais.value = c["LORA"] == "1"
            return
        }
        val id = c["ID"]?.toIntOrNull() ?: return
        val n = c["N"]?.toIntOrNull() ?: 0
        val t = System.currentTimeMillis()
        val lat = c["LAT"]?.toDoubleOrNull()
        val lon = c["LON"]?.toDoubleOrNull()
        val fix = c["FIX"] == "1" && lat != null && lon != null

        when (c["TYPE"]?.uppercase()) {
            "VIE" -> majOuvriere(id, t, lat, lon, fix) { o ->
                o.copy(
                    etat = when {
                        alerteActiveDe(id) != null -> EtatOuvriere.ALERTE
                        c["ETAT"]?.uppercase() == "PENCHEE" -> EtatOuvriere.PENCHEE
                        else -> EtatOuvriere.OK
                    },
                    batterie = c["BAT"]?.toIntOrNull() ?: o.batterie,
                )
            }.also { verifierBatterie(id, c["BAT"]?.toIntOrNull()) }

            "CHUTE", "SOS" -> recevoirAlerte(id, n, c["TYPE"]!!.uppercase(), t,
                if (fix) lat else null, if (fix) lon else null)

            "FIN" -> {
                val a = alerteActiveDe(id) ?: return
                remplacer(a.copy(fermeeA = t, annuleeParOuvriere = true))
                majOuvriere(id, t, lat, lon, fix) { it.copy(etat = EtatOuvriere.OK) }
                informer?.invoke(t("info_va_bien", nomOuvriere(id)))
            }

            "VU_RELAIS" -> {
                val a = trouver(id, n) ?: return
                if (a.vueA == null) remplacer(a.copy(vueA = t))
            }

            "FERME_RELAIS" -> {
                val a = trouver(id, n) ?: return
                if (a.active) remplacer(a.copy(vueA = a.vueA ?: t, fermeeA = t, raison = "raison_relais"))
                majOuvriere(id, t, null, null, false) { it.copy(etat = EtatOuvriere.OK) }
            }

            "BILAN" -> majOuvriere(id, t, lat, lon, fix) { o ->
                o.copy(
                    minutes30 = c["M30"]?.toIntOrNull() ?: o.minutes30,
                    minutes60 = c["M60"]?.toIntOrNull() ?: o.minutes60,
                    flexions = c["FLEX"]?.toIntOrNull() ?: o.flexions,
                    bilanSimule = c["SIM"] == "1",
                )
            }
        }
    }

    private fun recevoirAlerte(id: Int, n: Int, type: String, t: Long, lat: Double?, lon: Double?) {
        val existante = trouver(id, n)
        if (existante != null) {
            if (!existante.active) return
            if (lat != null && lon != null) remplacer(existante.copy(lat = lat, lon = lon))
            if (existante.vueA != null) envoyer?.invoke(Protocole.vu(id, n))
            else envoyer?.invoke(Protocole.recu(id, n))
        } else {
            _alertes.update { it + Alerte(id = id, n = n, type = type, debut = t, lat = lat, lon = lon) }
            envoyer?.invoke(Protocole.recu(id, n))
        }
        majOuvriere(id, t, lat, lon, lat != null) { it.copy(etat = EtatOuvriere.ALERTE) }
    }

    fun jyVais(a: Alerte) {
        if (a.vueA != null) return
        remplacer(a.copy(vueA = System.currentTimeMillis()))
        if (!a.test) envoyer?.invoke(Protocole.vu(a.id, a.n))
    }

    fun fermer(a: Alerte, distance: Float?, raison: String?, etatOuvriere: String? = null) {
        val t = System.currentTimeMillis()
        remplacer(a.copy(vueA = a.vueA ?: t, fermeeA = t, distanceFermeture = distance, raison = raison,
            etatOuvriere = etatOuvriere))
        if (!a.test) {
            envoyer?.invoke(Protocole.fermer(a.id, a.n))
            _ouvrieres.update { m ->
                val o = m[a.id] ?: return@update m
                m + (a.id to o.copy(etat = EtatOuvriere.OK))
            }
        }
    }

    fun faireSonner(id: Int) {
        envoyer?.invoke(Protocole.bip(id))
    }

    fun lancerAlerteTest() {
        val p = _maPosition.value
        val (lat, lon) = if (p != null) decaler(p.latitude, p.longitude, 60.0, 60.0) else Pair(null, null)
        compteurTest--
        _alertes.update {
            it + Alerte(id = 0, n = compteurTest, type = "CHUTE", debut = System.currentTimeMillis(),
                lat = lat, lon = lon, test = true)
        }
    }

    fun majRelais(connecte: Boolean) {
        if (connecte != _relaisConnecte.value) relaisChangeA = System.currentTimeMillis()
        if (connecte) relaisDejaConnecte = true
        _relaisConnecte.value = connecte
        if (!connecte) _loraRelais.value = null
    }

    private fun verifierBatterie(id: Int, bat: Int?) {
        if (bat == null) return
        if (bat <= 20 && id !in batterieSignalee) {
            batterieSignalee += id
            informer?.invoke(t("info_batterie", nomOuvriere(id), bat))
        } else if (bat >= 30) {
            batterieSignalee -= id
        }
    }

    fun restaurer(ouvrieresSauvees: Map<Int, Ouvriere>, alertesSauvees: List<Alerte>) {
        if (_ouvrieres.value.isEmpty()) _ouvrieres.value = ouvrieresSauvees
        if (_alertes.value.isEmpty()) _alertes.value = alertesSauvees
    }

    fun majPosition(position: Location) {
        val actuelle = _maPosition.value
        val gpsRecent = actuelle != null && actuelle.provider == "gps" &&
            position.time - actuelle.time < 10_000
        if (position.provider != "gps" && gpsRecent) return
        _maPosition.value = position
    }

    fun alerteActiveDe(id: Int): Alerte? = _alertes.value.firstOrNull { it.id == id && it.active && !it.test }

    private fun trouver(id: Int, n: Int): Alerte? = _alertes.value.firstOrNull { it.id == id && it.n == n && !it.test }

    private fun remplacer(a: Alerte) {
        _alertes.update { liste ->
            liste.map { if (it.id == a.id && it.n == a.n && it.test == a.test) a else it }
        }
    }

    private fun majOuvriere(
        id: Int, t: Long, lat: Double?, lon: Double?, fix: Boolean,
        transformer: (Ouvriere) -> Ouvriere,
    ) {
        _ouvrieres.update { m ->
            var o = (m[id] ?: Ouvriere(id)).copy(dernierSignal = t, fix = fix)
            if (fix && lat != null && lon != null) o = o.copy(lat = lat, lon = lon, positionA = t)
            m + (id to transformer(o))
        }
    }

    fun decaler(lat: Double, lon: Double, nord: Double, est: Double): Pair<Double, Double> {
        val nouvelleLat = lat + nord / 111320.0
        val nouvelleLon = lon + est / (111320.0 * cos(Math.toRadians(lat)))
        return Pair(nouvelleLat, nouvelleLon)
    }
}
