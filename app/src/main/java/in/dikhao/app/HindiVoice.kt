package `in`.dikhao.app

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

/** The phone's own Hindi voice. [onStatus] reports when the phone has none. */
class HindiVoice(context: Context, private val onStatus: (Boolean) -> Unit = {}) {
    private var ready = false
    private var waiting: String? = null
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { result -> started(result) }

    private fun started(result: Int) {
        ready = result == TextToSpeech.SUCCESS &&
            tts.setLanguage(Locale.forLanguageTag("hi-IN")) >= TextToSpeech.LANG_AVAILABLE
        if (ready) tts.setSpeechRate(0.9f)
        Log.i(GuideService.TAG, "hindi voice ready: $ready")
        onStatus(ready)
        waiting?.let { say(it) }
        waiting = null
    }

    fun say(text: String) {
        if (ready) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "cue") else waiting = text
    }

    fun stop() { tts.stop() }
    fun close() { tts.shutdown() }
}
