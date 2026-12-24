package `in`.dikhao.app.phone

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import android.view.accessibility.AccessibilityManager
import `in`.dikhao.app.BuildConfig
import `in`.dikhao.app.Dikhao
import `in`.dikhao.app.core.SpokenCue
import java.util.Locale

/** One current utterance per guide. Never send local cues (including names) to a network voice. */
class Voice(context: Context) {
    enum class State { Preparing, Speaking, Finished, Muted, ScreenReader, Unavailable, Disabled }

    private val audio = context.getSystemService(AudioManager::class.java)
    private val accessibility = context.getSystemService(AccessibilityManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var closed = false
    private var started: Boolean? = null
    private var waiting: (() -> Unit)? = null
    private var selected: String? = null
    private var serial = 0L
    private var report: ((State) -> Unit)? = null
    private var nextPart: (() -> Unit)? = null
    private var activeId: String? = null
    private var timeout: Runnable? = null

    // Engine callbacks may arrive from different threads or after a new step replaced this one.
    private val listener = object : UtteranceProgressListener() {
        private fun current(id: String?, run: () -> Unit) {
            main.post { if (!closed && id != null && id == activeId) run() }
        }

        override fun onStart(utteranceId: String?) = current(utteranceId) {
            guard(90_000)
            report?.invoke(State.Speaking)
        }

        override fun onDone(utteranceId: String?) = current(utteranceId) {
            val next = nextPart
            nextPart = null
            if (next == null) finish(State.Finished) else next()
        }

        @Deprecated("Required by Android")
        override fun onError(utteranceId: String?) = current(utteranceId) { finish(State.Unavailable) }
        override fun onError(utteranceId: String?, errorCode: Int) = current(utteranceId) { finish(State.Unavailable) }
        override fun onStop(utteranceId: String?, interrupted: Boolean) = current(utteranceId) { finish(State.Unavailable) }
    }

    private val tts = TextToSpeech(context.applicationContext) { status ->
        main.post { connected(status) }
    }

    private fun connected(status: Int) {
        if (closed) return
        started = status == TextToSpeech.SUCCESS
        if (started == true) {
            tts.setOnUtteranceProgressListener(listener)
            tts.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        }
        val next = waiting
        waiting = null
        next?.invoke()
    }

    private fun prepare(language: String): State? {
        if (accessibility.isTouchExplorationEnabled) return State.ScreenReader
        if (audio.isStreamMute(AudioManager.STREAM_MUSIC) || audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) return State.Muted
        if (started != true) return State.Unavailable
        if (selected != language) {
            val locale = Locale.forLanguageTag("$language-IN")
            val installed = tts.voices.orEmpty().filter {
                it.locale.language == language && !it.isNetworkConnectionRequired &&
                    TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
            }
            val voice = installed.maxWithOrNull(compareBy({ it.locale == locale }, { it.quality }, { -it.latency }))
                ?: return State.Unavailable
            if (tts.setVoice(voice) != TextToSpeech.SUCCESS) return State.Unavailable
            val actual = tts.voice
            if (actual == null || actual.isNetworkConnectionRequired || actual.locale.language != language) return State.Unavailable
            selected = language
            if (BuildConfig.DEBUG) Log.d(TAG, "Offline voice ${actual.locale.toLanguageTag()}")
        }
        if (tts.setSpeechRate(if (Dikhao.slowSpeech) 0.75f else 0.94f) != TextToSpeech.SUCCESS) return State.Unavailable
        return null
    }

    fun say(text: String, language: String, preview: Boolean = false, status: (State) -> Unit = {}) {
        if (closed) return
        stop()
        if (!preview && !Dikhao.speakAloud) { status(State.Disabled); return }
        report = { state ->
            if (BuildConfig.DEBUG) Log.d(TAG, "$language $state")
            status(state)
        }
        report?.invoke(State.Preparing)
        guard(8000)
        val start: () -> Unit = {
            runCatching {
                val unavailable = prepare(language)
                val parts = SpokenCue.sections(SpokenCue.read(text, language), TextToSpeech.getMaxSpeechInputLength() - 1)
                if (unavailable != null || parts.isEmpty()) finish(unavailable ?: State.Unavailable)
                else read(parts, 0)
            }.onFailure { finish(State.Unavailable) }
        }
        if (started == null) waiting = start else start()
    }

    private fun read(parts: List<String>, index: Int) {
        val id = "cue-${++serial}"
        activeId = id
        if (index < parts.lastIndex) nextPart = { read(parts, index + 1) }
        guard(8000)
        if (tts.speak(parts[index], TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS)
            finish(State.Unavailable)
    }

    private fun guard(ms: Long) {
        timeout?.let(main::removeCallbacks)
        timeout = Runnable {
            val result = report
            stop()
            selected = null
            result?.invoke(State.Unavailable)
        }.also { main.postDelayed(it, ms) }
    }

    private fun finish(state: State) {
        val done = report
        if (state == State.Unavailable) selected = null
        clear()
        done?.invoke(state)
    }

    private fun clear() {
        activeId = null
        report = null
        waiting = null
        nextPart = null
        timeout?.let(main::removeCallbacks)
        timeout = null
    }

    fun stop() {
        val playing = activeId != null
        clear()
        if (playing && started == true) tts.stop()
    }

    fun close() {
        if (closed) return
        closed = true
        stop()
        tts.shutdown()
    }

    companion object {
        private const val TAG = "DikhaoVoice"

        fun installData(context: Context): Boolean = runCatching {
            context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }
}
