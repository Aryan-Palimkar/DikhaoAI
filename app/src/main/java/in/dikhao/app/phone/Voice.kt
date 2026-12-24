package `in`.dikhao.app.phone

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.accessibility.AccessibilityManager
import `in`.dikhao.app.Dikhao
import java.util.Locale

/** Prefer an installed voice. Never send local cues (including names) to a network voice. */
class Voice(context: Context) {
    enum class State { Ready, Muted, ScreenReader, Unavailable }

    private val audio = context.getSystemService(AudioManager::class.java)
    private val accessibility = context.getSystemService(AccessibilityManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var closed = false
    private var started: Boolean? = null
    private var waiting: (() -> Unit)? = null
    private var selected: String? = null
    private val tts = TextToSpeech(context.applicationContext) { status ->
        main.post {
            if (!closed) {
                started = status == TextToSpeech.SUCCESS
                val next = waiting
                waiting = null
                next?.invoke()
            }
        }
    }

    private fun prepare(language: String): State {
        if (accessibility.isTouchExplorationEnabled) return State.ScreenReader
        if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) return State.Muted
        if (started != true) return State.Unavailable
        if (selected == language) return State.Ready
        val locale = Locale.forLanguageTag("$language-IN")
        val voice = tts.voices.orEmpty()
            .filter { it.locale.language == language && !it.isNetworkConnectionRequired && "notInstalled" !in it.features.orEmpty() }
            .maxWithOrNull(compareBy({ it.locale == locale }, { it.quality }, { -it.latency }))
            ?: return State.Unavailable
        if (tts.setVoice(voice) != TextToSpeech.SUCCESS) return State.Unavailable
        tts.setSpeechRate(0.9f)
        selected = language
        return State.Ready
    }

    fun say(text: String, language: String, preview: Boolean = false, status: (State) -> Unit = {}) {
        if (closed || !preview && !Dikhao.speakAloud) return
        if (started == null) {
            waiting = { say(text, language, preview, status) }
            return
        }
        val result = runCatching {
            val state = prepare(language)
            if (state == State.Ready && tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "cue") == TextToSpeech.ERROR)
                State.Unavailable else state
        }.getOrDefault(State.Unavailable)
        status(result)
    }

    fun stop() { waiting = null; if (started == true) tts.stop() }
    fun close() { closed = true; stop(); tts.shutdown() }
}
