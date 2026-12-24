package `in`.dikhao.app.phone

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import `in`.dikhao.app.Dikhao
import `in`.dikhao.app.Dikhao.t
import `in`.dikhao.app.MainActivity
import `in`.dikhao.app.core.Cue
import `in`.dikhao.app.core.Guide
import `in`.dikhao.app.core.Lesson
import `in`.dikhao.app.core.Private
import `in`.dikhao.app.core.Recorder
import `in`.dikhao.app.core.Screen
import `in`.dikhao.app.core.inLanguage
import kotlin.concurrent.thread

/** Watches one app while someone teaches or learns, and nothing at any other time. It never taps. */
class GuideService : AccessibilityService() {
    private sealed interface Session { val app: String }
    private class Teaching(override val app: String, val recorder: Recorder) : Session
    private class Learning(override val app: String, val lesson: Lesson, val alone: Boolean, val ways: MutableMap<String, String>) : Session {
        val guide = Guide(lesson, Dikhao.language, ways)
        var hints = 0
        var helpFor: Int? = null
        var waitingSince = 0L
        val introUntil = SystemClock.elapsedRealtime() + 4500
        var step: Int? = null
    }

    private val handler = Handler(Looper.getMainLooper())
    private val look = Runnable { nextLook = Long.MAX_VALUE; lookNow() }
    private var nextLook = Long.MAX_VALUE
    private lateinit var overlay: Overlay
    private lateinit var voice: Voice
    private lateinit var reader: ScreenReader
    private var session: Session? = null
    private var screen: Screen? = null
    private var said = ""
    private var awaySince: Long? = null
    private var paused = false
    private var entered = false
    private var completing = false
    private var generation = 0
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            session?.let { pause(it) }
        }
    }

    override fun onServiceConnected() {
        overlay = Overlay(this); voice = Voice(this); reader = ScreenReader(resources.displayMetrics.heightPixels)
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
        running = this
        Dikhao.start(this)
        Dikhao.connected = true
        (Dikhao.page as? `in`.dikhao.app.Page.Access)?.let { Dikhao.page = it.then; openDikhao() }
    }

    fun teach(app: String, name: String) {
        begin(Teaching(app, Recorder(app, name)))
    }

    fun practise(lesson: Lesson, alone: Boolean) {
        begin(Learning(lesson.app, lesson, alone, Dikhao.waysBack(lesson)))
        if (Dikhao.onlineHelp) Ai.wake()
    }

    private fun controls(s: Session) {
        val stop = Overlay.Button("✕", t("बंद करें", "Stop")) { end(); openDikhao() }
        val pause = Overlay.Button("Ⅱ", t("रोकें", "Pause")) { pause(s); lookIn(0) }
        when (s) {
            is Teaching -> {
                val text = t("काम पूरा होने पर ✓ दबाइए।", "Show the task, then press ✓ to finish.")
                overlay.show(text)
                speak(t("काम पूरा होने पर सही का निशान दबाइए।", "Show the task, then press the tick to finish."))
                handler.postDelayed({ if (session === s && !paused) overlay.clear() }, 4500)
                overlay.buttons(listOf(Overlay.Button("✓", t("पूरा हुआ", "Finished"), Overlay.TEAL) { finishTeaching() }, pause, stop))
            }
            is Learning -> {
                overlay.buttons(listOfNotNull(
                    Overlay.Button("?", t("मदद", "Help"), Overlay.TEAL) { help() }.takeIf { s.alone },
                    Overlay.Button("↻", t("फिर से सुनें", "Say it again")) { said.takeIf { it.isNotEmpty() }?.let { voice.say(it, Dikhao.language) } },
                    pause, stop,
                ))
                if (s.alone && s.step == null) {
                    val text = s.lesson.goal.inLanguage(Dikhao.language) + "\n" + t("मदद चाहिए तो ? दबाइए।", "Press ? if you want help.")
                    overlay.show(text); speak(text)
                }
            }
        }
    }

    /** No screen reads, speech, remembered recipient or pending rescue while interrupted. */
    private fun pause(s: Session) {
        if (session !== s) return
        overlay.hide()
        voice.stop()
        said = ""
        screen = null
        if (paused) return
        paused = true
        generation++
        if (s is Learning) s.guide.interrupt()
    }

    private fun offerResume(s: Session) {
        overlay.show(t("रुका हुआ है। फिर शुरू करने के लिए ▶ दबाइए।", "Paused. Press ▶ to continue."))
        overlay.buttons(listOf(
            Overlay.Button("▶", t("फिर शुरू करें", "Resume"), Overlay.TEAL) {
                if (session === s) {
                    paused = false
                    entered = false
                    if (s is Learning) s.waitingSince = SystemClock.elapsedRealtime()
                    overlay.hide()
                    lookIn(0)
                }
            },
            Overlay.Button("✕", t("बंद करें", "Stop")) { end(); openDikhao() },
        ))
    }

    private fun begin(new: Session) {
        end()
        session = new
        thread { AppWords.load(this, new.app) { words -> handler.post { if (session === new) reader.words = words } } }
        val intent = packageManager.getLaunchIntentForPackage(new.app)
        if (intent == null || runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isFailure) {
            end(); Dikhao.missingApp(); return
        }
        lookIn(400)
    }

    private fun end() {
        (session as? Learning)?.let {
            Dikhao.remember(it.lesson, it.ways)
            // Keep whatever was matched to this phone, even if she stopped halfway.
            if (it.guide.lesson != it.lesson) Dikhao.save(it.guide.lesson)
        }
        session = null; screen = null; said = ""; awaySince = null
        paused = false; entered = false; completing = false; generation++
        handler.removeCallbacksAndMessages(null); nextLook = Long.MAX_VALUE
        overlay.hide(); voice.stop(); reader.forget()
    }

    private fun finishTeaching() {
        val s = session as? Teaching ?: return
        if (!s.recorder.isFull) lookNow()
        if (session !== s || paused) return
        end()
        if (s.recorder.actions == 0) Dikhao.page = `in`.dikhao.app.Page.Problem(t("मुझे कोई काम नहीं दिखा। एक बार फिर दिखाइए।", "I did not see anything being done. Please show me again."), s.app)
        else Dikhao.understand(s.recorder, s.app)
        openDikhao()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val s = session ?: return
        val from = event.packageName?.toString() ?: return
        if (completing) return
        if (paused || !entered || event.isPassword) { lookIn(0); return }
        if (from == s.app || from in AppWords.CHOOSERS) when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED -> reader.target(event, screen)?.let { target ->
                val secret = reader.isSecretKey(target, screen)
                if (s is Teaching) { if (secret) s.recorder.onType(reader.numberBox(screen!!)) else s.recorder.onTap(target, SystemClock.elapsedRealtime()) }
                if (s is Learning) { overlay.clear(); voice.stop(); said = ""; if (secret) s.guide.onType(reader.numberBox(screen!!), SystemClock.elapsedRealtime()) else s.guide.onTap(target, SystemClock.elapsedRealtime()); s.waitingSince = SystemClock.elapsedRealtime() }
            }
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> if (s is Teaching) s.recorder.onScroll(SystemClock.elapsedRealtime())
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> if (event.source?.isEditable == true && !event.isPassword) reader.target(event, screen)?.let { target ->
                if (s is Teaching) s.recorder.onType(target)
                if (s is Learning) { s.guide.onType(target, SystemClock.elapsedRealtime()); s.waitingSince = SystemClock.elapsedRealtime() }
            }
        }
        lookIn(120)
    }

    /** Keeps one check queued, at the earliest time asked for, however many events arrive. */
    private fun lookIn(delayMs: Long) {
        val at = SystemClock.uptimeMillis() + delayMs
        if (at >= nextLook) return
        handler.removeCallbacks(look)
        nextLook = at
        handler.postAtTime(look, at)
    }

    private fun lookNow() {
        val s = session ?: return
        lookIn(450)
        if (!getSystemService(PowerManager::class.java).isInteractive || getSystemService(KeyguardManager::class.java).isKeyguardLocked) {
            pause(s); return
        }
        val root = rootInActiveWindow ?: return away(s)
        val app = root.packageName?.toString().orEmpty()
        if (app == packageName && root.window?.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) return
        if (app != s.app && (!entered || app !in AppWords.CHOOSERS) || Private.isBlocked(app)) return away(s)
        awaySince = null
        if (paused) return offerResume(s)
        val now = reader.read(root, floatingOver(root))
        if (reader.sawPassword) return pause(s)
        if (!entered || screen == null) { entered = true; controls(s) }
        screen = now
        when (s) {
            is Teaching -> { s.recorder.onScreen(now, SystemClock.elapsedRealtime()); if (s.recorder.isFull) finishTeaching() }
            is Learning -> guide(s, now)
        }
    }

    /** Windows of the same app above the one in use. Anything below it may be covered, so it is left out. */
    private fun floatingOver(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val all = windows
        val layer = all.firstOrNull { it.id == root.windowId }?.layer ?: return emptyList()
        return all.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.layer > layer }.mapNotNull { it.root }.filter { it.packageName == root.packageName }
    }

    private fun guide(s: Learning, now: Screen) {
        val clock = SystemClock.elapsedRealtime()
        val language = Dikhao.language
        val cue = s.guide.look(now, clock)
        overlay.cover(s.guide.covered(now), t("अभी मत भेजिए", "Do not send yet")) { val why = s.guide.notFor(); overlay.show(why, backHint = true); voice.say(why, language) }
        when (cue) {
            is Cue.Point -> {
                if (cue.step != s.step) { s.step = cue.step; s.waitingSince = clock }
                val quiet = s.alone && cue.step != null && s.helpFor != cue.step
                if (quiet && clock - s.waitingSince < 15_000) { if (clock > s.introUntil || s.step != 0) { overlay.clear(); said = "" } }
                else {
                    if (s.alone && s.helpFor != cue.step || cue.step == null && said != cue.say) s.hints++
                    s.helpFor = cue.step
                    overlay.show(cue.say, cue.control)
                    speak(cue.say)
                    if (clock - s.waitingSince > 14_000) { s.waitingSince = clock; voice.say(cue.say, language) }
                }
            }
            is Cue.Say -> {
                if (s.alone && said != cue.say && cue.say.isNotEmpty()) s.hints++
                val text = cue.say.ifEmpty { t("कोई बात नहीं। एक बार पीछे जाइए।", "That's okay. Go back once.") }
                if (s.alone && cue.say.isEmpty() && said != text) s.hints++
                overlay.show(text, backHint = cue.goBack, scrollHint = cue.scroll); speak(text)
            }
            Cue.Scroll -> { val text = t("नीचे और भी है। उँगली से ऊपर खिसकाइए।", "There is more below. Slide up with your finger."); if (s.alone && said != text) s.hints++; overlay.show(text, scrollHint = true); speak(text) }
            Cue.Wait -> overlay.dropIfGone(now.controls)
            Cue.AskAi -> askAi(s, now)
            Cue.Done -> {
                completing = true
                val text = s.lesson.success.inLanguage(language)
                overlay.show("✓  $text"); speak(text)
                handler.removeCallbacks(look); nextLook = Long.MAX_VALUE
                handler.postDelayed({ if (session === s) { end(); Dikhao.finished(s.guide.lesson, s.alone, s.hints, s.guide.wrongTurns); openDikhao() } }, 1400)
            }
            Cue.Lost -> {
                end()
                Dikhao.page = `in`.dikhao.app.Page.Ready(s.guide.lesson)
                openDikhao()
            }
        }
    }

    private fun askAi(s: Learning, asked: Screen) {
        val text = if (s.guide.isMatching) t("इस फ़ोन पर सही बटन ढूँढ रही हूँ…", "Finding the right button on this phone…")
        else t("कोई बात नहीं, मैं देख रही हूँ…", "That's okay, let me look…")
        val request = s.guide.request(asked)
        val mine = generation
        if (!Dikhao.onlineHelp) {
            s.guide.onAnswer(null, asked, asked)
            lookIn(0)
            return
        }
        if (s.guide.isGuessing) lookIn(0)
        else {
            overlay.show(text, thinking = true)
            // A quick answer would cut this off mid-word, so only say it when there is a wait.
            handler.postDelayed({ if (session === s && s.guide.isWaiting(asked)) speak(text) }, 900)
        }
        Ai.rescue(request) { answer ->
            if (session !== s || paused || mine != generation) return@rescue
            s.guide.onAnswer(answer, asked, screen ?: asked)
            lookIn(0)
        }
    }

    private fun help() {
        val s = session as? Learning ?: return
        if (s.helpFor != s.step) s.hints++
        s.helpFor = s.step
        said = ""
        lookIn(0)
    }

    private fun away(s: Session) {
        val clock = SystemClock.elapsedRealtime()
        val since = awaySince ?: clock.also { awaySince = it }
        // A brief gap between two windows can have no root. Suppress all output immediately.
        if (entered) {
            overlay.hide(); voice.stop(); said = ""
            if (clock - since >= 350 || rootInActiveWindow != null) pause(s)
            else { screen = null; lookIn(350) }
        }
        if (clock - since > 180_000) end()
    }

    private fun speak(text: String) { if (text != said) { said = text; voice.say(text, Dikhao.language) } }

    private fun openDikhao() = startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))

    override fun onInterrupt() { if (::voice.isInitialized) voice.stop() }

    override fun onDestroy() {
        running = null
        Dikhao.connected = false
        if (::overlay.isInitialized) { unregisterReceiver(screenOff); end(); voice.close() }
        super.onDestroy()
    }

    companion object {
        var running: GuideService? = null
            private set
    }
}
