// Text-to-speech announcements of alerts (French or Arabic voice).
package tn.sanad.cheffe

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

object Voix {

    private const val PREFS = "sanad_reglages"

    private val _active = MutableStateFlow(true)
    val active: StateFlow<Boolean> = _active.asStateFlow()

    private var tts: TextToSpeech? = null
    private var pret = false

    fun charger(c: Context) {
        _active.value = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("voix", true)
    }

    fun choisir(c: Context, actif: Boolean) {
        _active.value = actif
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("voix", actif).apply()
        if (!actif) tts?.stop()
    }

    fun demarrer(c: Context) {
        if (tts != null) return
        tts = TextToSpeech(c.applicationContext) { statut ->
            pret = statut == TextToSpeech.SUCCESS
        }
    }

    fun arreter() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        pret = false
    }

    fun annoncer(texte: String) {
        if (!_active.value || !pret) return
        val moteur = tts ?: return
        val langue = if (Textes.langue.value == Langue.FR) Locale.FRANCE else Locale.forLanguageTag("ar")
        if (moteur.isLanguageAvailable(langue) >= TextToSpeech.LANG_AVAILABLE) moteur.language = langue
        moteur.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        moteur.speak(texte, TextToSpeech.QUEUE_FLUSH, null, "sanad_alerte")
    }
}
