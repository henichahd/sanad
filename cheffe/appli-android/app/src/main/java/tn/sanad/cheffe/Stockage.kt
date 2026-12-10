// Saves belts and alerts so they survive an app restart.
package tn.sanad.cheffe

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject

object Stockage {

    private const val FICHIER = "sanad_etat"
    private const val CLE = "etat"
    private const val GARDER_MS = 7L * 24 * 3600 * 1000

    private var derniereSauvegarde: Pair<Any?, Any?>? = null

    fun sauver(c: Context) {
        val ouvrieres = Equipe.ouvrieres.value
        val alertes = Equipe.alertes.value
        val etat = Pair<Any?, Any?>(ouvrieres, alertes)
        if (etat == derniereSauvegarde) return

        val racine = JSONObject()
        val tabO = JSONArray()
        for (o in ouvrieres.values) {
            tabO.put(JSONObject().apply {
                put("id", o.id)
                o.lat?.let { put("lat", it) }
                o.lon?.let { put("lon", it) }
                put("signal", o.dernierSignal)
                o.batterie?.let { put("bat", it) }
                o.minutes30?.let { put("m30", it) }
                o.minutes60?.let { put("m60", it) }
                o.flexions?.let { put("flex", it) }
                put("sim", o.bilanSimule)
                put("posA", o.positionA)
            })
        }
        val limite = System.currentTimeMillis() - GARDER_MS
        val tabA = JSONArray()
        for (a in alertes) {
            if (a.test) continue
            if (!a.active && a.debut < limite) continue
            tabA.put(JSONObject().apply {
                put("id", a.id)
                put("n", a.n)
                put("type", a.type)
                put("debut", a.debut)
                a.lat?.let { put("lat", it) }
                a.lon?.let { put("lon", it) }
                a.vueA?.let { put("vue", it) }
                a.fermeeA?.let { put("fermee", it) }
                put("annulee", a.annuleeParOuvriere)
                a.distanceFermeture?.let { put("dist", it.toDouble()) }
                a.raison?.let { put("raison", it) }
                a.etatOuvriere?.let { put("etatO", it) }
            })
        }
        racine.put("ouvrieres", tabO)
        racine.put("alertes", tabA)
        c.getSharedPreferences(FICHIER, Context.MODE_PRIVATE).edit().putString(CLE, racine.toString()).apply()
        derniereSauvegarde = etat
    }

    fun charger(c: Context) {
        val texte = c.getSharedPreferences(FICHIER, Context.MODE_PRIVATE).getString(CLE, null) ?: return
        try {
            val racine = JSONObject(texte)
            val ouvrieres = mutableMapOf<Int, Ouvriere>()
            val tabO = racine.optJSONArray("ouvrieres") ?: JSONArray()
            for (i in 0 until tabO.length()) {
                val j = tabO.getJSONObject(i)
                val id = j.getInt("id")
                ouvrieres[id] = Ouvriere(
                    id = id,
                    lat = j.nombre("lat"),
                    lon = j.nombre("lon"),
                    fix = false,
                    dernierSignal = j.optLong("signal", 0L),
                    etat = EtatOuvriere.OK,
                    batterie = j.entier("bat"),
                    minutes30 = j.entier("m30"),
                    minutes60 = j.entier("m60"),
                    flexions = j.entier("flex"),
                    bilanSimule = j.optBoolean("sim", false),
                    positionA = j.optLong("posA", 0L),
                )
            }
            val alertes = mutableListOf<Alerte>()
            val tabA = racine.optJSONArray("alertes") ?: JSONArray()
            for (i in 0 until tabA.length()) {
                val j = tabA.getJSONObject(i)
                alertes += Alerte(
                    id = j.getInt("id"),
                    n = j.getInt("n"),
                    type = j.optString("type", "CHUTE"),
                    debut = j.getLong("debut"),
                    lat = j.nombre("lat"),
                    lon = j.nombre("lon"),
                    vueA = if (j.has("vue")) j.getLong("vue") else null,
                    fermeeA = if (j.has("fermee")) j.getLong("fermee") else null,
                    annuleeParOuvriere = j.optBoolean("annulee", false),
                    distanceFermeture = j.nombre("dist")?.toFloat(),
                    raison = if (j.has("raison")) j.getString("raison") else null,
                    etatOuvriere = if (j.has("etatO")) j.getString("etatO") else null,
                )
            }
            for (a in alertes) {
                if (a.active) ouvrieres[a.id]?.let { ouvrieres[a.id] = it.copy(etat = EtatOuvriere.ALERTE) }
            }
            Equipe.restaurer(ouvrieres, alertes)
            derniereSauvegarde = Pair(Equipe.ouvrieres.value, Equipe.alertes.value)
        } catch (e: Exception) {
            Log.w("SanadStockage", "Sauvegarde illisible, ignoree", e)
        }
    }

    private fun JSONObject.nombre(cle: String): Double? = if (has(cle)) getDouble(cle) else null
    private fun JSONObject.entier(cle: String): Int? = if (has(cle)) getInt(cle) else null
}
