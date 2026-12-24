package `in`.dikhao.app.phone

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import `in`.dikhao.app.BuildConfig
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
    private var hiddenSince: Long? = null

    override fun onServiceConnected() {
        overlay = Overlay(this); voice = Voice(this); reader = ScreenReader(resources.displayMetrics.heightPixels)
        running = this
        Dikhao.start(this)
        Dikhao.connected = true
        (Dikhao.page as? `in`.dikhao.app.Page.Access)?.let { Dikhao.page = it.then; openDikhao() }
    }

    fun teach(app: String, name: String) {
        begin(Teaching(app, Recorder(app, name)))
        overlay.show(t("जैसे रोज़ करते हैं, वैसे ही कीजिए। पूरा होने पर ✓ दबाइए।", "Do it the way you always do. Press ✓ when you finish."))
        speak(t("जैसे रोज़ करते हैं, वैसे ही कीजिए। पूरा होने पर सही का निशान दबाइए।", "Do it the way you always do. Press the tick when you finish."))
        handler.postDelayed({ if (session is Teaching) overlay.clear() }, 5000)
        overlay.buttons(listOf(
            Overlay.Button("✓", t("पूरा हुआ", "Finished"), Overlay.TEAL) { finishTeaching() },
            Overlay.Button("✕", t("रद्द करें", "Cancel")) { end(); openDikhao() },
        ))
    }

    fun practise(lesson: Lesson, alone: Boolean) {
        begin(Learning(lesson.app, lesson, alone, Dikhao.waysBack(lesson)))
        Ai.wake()
        overlay.buttons(listOfNotNull(
            Overlay.Button("?", t("मदद", "Help"), Overlay.TEAL) { help() }.takeIf { alone },
            Overlay.Button("↻", t("फिर से सुनें", "Say it again")) { said.takeIf { it.isNotEmpty() }?.let { voice.say(it, Dikhao.language) } },
            Overlay.Button("✕", t("बंद करें", "Stop")) { end(); openDikhao() },
        ))
        if (alone) {
            overlay.show("${lesson.goal.inLanguage(Dikhao.language)}\n${t("मदद चाहिए तो ? दबाइए।", "Press ? if you want help.")}")
            speak("${lesson.goal.inLanguage(Dikhao.language)}। ${t("खुद करके देखिए। मैं साथ हूँ।", "Try it yourself. I am here.")}")
        }
    }

    private fun begin(new: Session) {
        end()
        session = new
        thread { AppWords.load(this, new.app) { words -> handler.post { if (session === new) reader.words = words } } }
        packageManager.getLaunchIntentForPackage(new.app)?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) }
        lookIn(400)
    }

    private fun end() {
        (session as? Learning)?.let {
            Dikhao.remember(it.lesson, it.ways)
            // Keep whatever was matched to this phone, even if she stopped halfway.
            if (it.guide.lesson != it.lesson) Dikhao.save(it.guide.lesson)
        }
        session = null; screen = null; said = ""; awaySince = null; hiddenSince = null
        handler.removeCallbacksAndMessages(null); nextLook = Long.MAX_VALUE
        overlay.hide(); voice.stop(); reader.forget()
    }

    private fun finishTeaching() {
        val s = session as? Teaching ?: return
        lookNow()
        end()
        if (s.recorder.actions == 0) Dikhao.page = `in`.dikhao.app.Page.Problem(t("मुझे कोई काम नहीं दिखा। एक बार फिर दिखाइए।", "I did not see anything being done. Please show me again."), s.app)
        else Dikhao.understand(s.recorder, s.app)
        openDikhao()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val s = session ?: return
        val from = event.packageName?.toString() ?: return
        if (from == s.app || from in DIALOGS || from in AppWords.CHOOSERS) when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED -> reader.target(event, screen)?.let { target ->
                val secret = reader.isSecretKey(target, screen)
                note(if (secret) "tap on a number" else "tap ${target.forAi} ${target.role}")
                if (s is Teaching) { if (secret) s.recorder.onType(reader.numberBox(screen!!)) else s.recorder.onTap(target, SystemClock.elapsedRealtime()) }
                if (s is Learning) { overlay.clear(); s.guide.onTap(target, SystemClock.elapsedRealtime()); s.waitingSince = SystemClock.elapsedRealtime() }
            }
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> if (s is Teaching) s.recorder.onScroll(SystemClock.elapsedRealtime())
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> if (event.source?.isEditable == true && !event.isPassword) reader.target(event, screen)?.let { target ->
                note("type in ${target.forAi}")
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
        val root = rootInActiveWindow ?: return unreadable(s)
        val app = root.packageName?.toString().orEmpty()
        if (app == packageName && root.window?.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) return
        if (app != s.app && app !in DIALOGS && app !in AppWords.CHOOSERS) return away(s, app)
        val now = reader.read(root, floatingOver(root))
        if (now.controls.isEmpty() && app in DIALOGS) return unreadable(s)
        awaySince = null; hiddenSince = null
        if (reader.sawPassword || Private.isBlocked(app)) {
            overlay.show(t("यहाँ मैं नहीं देखती। यह काम खुद कीजिए।", "I do not look at this screen. Please do this part yourself."))
            return
        }
        if (now.shape != screen?.shape) note("screen '${now.titleForAi}' ${now.controls.map { it.forAi + if (it.on) "*" else "" }} filled=${now.controls.filter { it.filled }.map { it.forAi }}")
        screen = now
        when (s) {
            is Teaching -> { s.recorder.onScreen(now, SystemClock.elapsedRealtime()); if (s.recorder.isFull) finishTeaching() }
            is Learning -> guide(s, now)
        }
    }

    /** Android hides its own permission questions from apps like this one, and that is right. Say so, and wait. */
    private fun unreadable(s: Session) {
        val clock = SystemClock.elapsedRealtime()
        val since = hiddenSince ?: clock.also { hiddenSince = it }
        if (s !is Learning || clock - since < 1500) return
        val text = t("फ़ोन आपसे कुछ पूछ रहा है। इसे मैं नहीं पढ़ सकती। पढ़कर खुद चुनिए, या घर में किसी से पूछ लीजिए।", "Your phone is asking you something that I cannot read. Please read it and choose, or ask someone at home.")
        overlay.show(text); speak(text)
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
                    if (cue.say != said) note("circle ${cue.control.forAi}")
                    overlay.show(cue.say, cue.control)
                    speak(cue.say)
                    if (clock - s.waitingSince > 14_000) { s.waitingSince = clock; voice.say(cue.say, language) }
                }
            }
            is Cue.Say -> {
                val text = cue.say.ifEmpty { t("कोई बात नहीं। एक बार पीछे जाइए।", "That's okay. Go back once.") }
                overlay.show(text, backHint = cue.goBack, scrollHint = cue.scroll); speak(text)
            }
            Cue.Scroll -> { val text = t("नीचे और भी है। उँगली से ऊपर खिसकाइए।", "There is more below. Slide up with your finger."); overlay.show(text, scrollHint = true); speak(text) }
            Cue.Wait -> overlay.dropIfGone(now.controls)
            Cue.AskAi -> askAi(s, now)
            Cue.Done -> {
                val text = s.lesson.success.inLanguage(language)
                overlay.show("✓  $text"); speak(text)
                handler.removeCallbacks(look); nextLook = Long.MAX_VALUE
                handler.postDelayed({ if (session === s) { end(); Dikhao.finished(s.guide.lesson, s.alone, s.hints, s.guide.wrongTurns); openDikhao() } }, 4500)
            }
            Cue.Lost -> {
                val text = t("चलिए, यह काम फिर से शुरू करते हैं।", "Let's start this again from the beginning.")
                overlay.show(text); speak(text)
                handler.removeCallbacks(look); nextLook = Long.MAX_VALUE
                handler.postDelayed({ if (session === s) practise(s.guide.lesson, s.alone) }, 3500)
            }
        }
    }

    private fun askAi(s: Learning, asked: Screen) {
        val text = if (s.guide.isMatching) t("इस फ़ोन पर सही बटन ढूँढ रही हूँ…", "Finding the right button on this phone…")
        else t("कोई बात नहीं, मैं देख रही हूँ…", "That's okay, let me look…")
        val request = s.guide.request(asked)
        if (s.guide.isGuessing) lookIn(0)
        else {
            overlay.show(text, thinking = true)
            // A quick answer would cut this off mid-word, so only say it when there is a wait.
            handler.postDelayed({ if (session === s && s.guide.isWaiting(asked)) speak(text) }, 900)
        }
        Ai.rescue(request) { answer ->
            if (session !== s) return@rescue
            note("ai ${answer?.optString("what")} ${answer?.optString("do")} ${answer?.optInt("control")} -> ${answer?.optString("say")}")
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

    /** She pressed Home, took a call or opened something else. Stop pointing at once, and offer the way back. */
    private fun away(s: Session, app: String) {
        val clock = SystemClock.elapsedRealtime()
        val since = awaySince ?: clock.also { awaySince = it }
        // The app is still opening.
        if (screen == null && clock - since < 8000) return
        overlay.clear(); overlay.uncover()
        if (clock - since > 180_000) return end()
        if (s is Learning && clock - since > 2500 && app in launchers) {
            val text = t("अभ्यास रुका है। वापस ${s.lesson.appName} खोलिए।", "Paused. Open ${s.lesson.appName} again to continue.")
            overlay.show(text); speak(text)
        }
    }

    private val launchers by lazy { packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0).map { it.activityInfo.packageName }.toSet() }

    private fun speak(text: String) { if (text != said) { said = text; voice.say(text, Dikhao.language) } }

    private fun openDikhao() = startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))

    /** Development builds only. What is on someone's screen never goes to the log of a released app. */
    private fun note(text: String) { if (BuildConfig.DEBUG) Log.i("DIKHAO", text) }

    override fun onInterrupt() { if (::voice.isInitialized) voice.stop() }

    override fun onDestroy() {
        running = null
        Dikhao.connected = false
        if (::overlay.isInitialized) { end(); voice.close() }
        super.onDestroy()
    }

    companion object {
        var running: GuideService? = null
            private set
        /** System windows that can appear on top of any app. */
        private val DIALOGS = setOf("android", "com.android.permissioncontroller", "com.google.android.permissioncontroller")
    }
}
