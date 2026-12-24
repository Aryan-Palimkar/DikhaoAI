package `in`.dikhao.app.phone

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import `in`.dikhao.app.BuildConfig
import java.util.Locale

/** The phone's own voice. Captions always say the same thing, in case there is no voice or the sound is off. */
class Voice(context: Context) {
    private var ready = false
    private var waiting: Pair<String, String>? = null
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { started(it) }

    private fun started(result: Int) {
        ready = result == TextToSpeech.SUCCESS
        if (ready && BuildConfig.DEBUG) runCatching { tts.voices.filter { it.locale.language in listOf("hi", "en") && it.locale.country == "IN" }.sortedBy { it.name }.forEach { Log.i("DIKHAO", "voice ${it.name} quality=${it.quality} online=${it.isNetworkConnectionRequired} installed=${"notInstalled" !in it.features}") } }
        waiting?.let { say(it.first, it.second) }
        waiting = null
    }

    fun say(text: String, language: String) {
        if (!ready) { waiting = text to language; return }
        if (tts.setLanguage(Locale.forLanguageTag("$language-IN")) < TextToSpeech.LANG_AVAILABLE) return
        tts.setSpeechRate(0.9f)
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "cue")
    }

    fun stop() { waiting = null; if (ready) tts.stop() }
    fun close() = tts.shutdown()
}
