package `in`.dikhao.app.phone

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.PowerManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import `in`.dikhao.app.BuildConfig
import `in`.dikhao.app.Dikhao
import `in`.dikhao.app.Dikhao.t
import `in`.dikhao.app.MainActivity
import `in`.dikhao.app.R
import `in`.dikhao.app.core.ClockTimer
import `in`.dikhao.app.core.Control
import `in`.dikhao.app.core.Cue
import `in`.dikhao.app.core.Guide
import `in`.dikhao.app.core.Lesson
import `in`.dikhao.app.core.PracticeHints
import `in`.dikhao.app.core.Private
import `in`.dikhao.app.core.Role
import `in`.dikhao.app.core.Recorder
import `in`.dikhao.app.core.Screen
import `in`.dikhao.app.core.inLanguage
import kotlin.concurrent.thread

/** Watches one app while someone teaches or learns, and nothing at any other time. It never taps. */
class GuideService : AccessibilityService() {
    private sealed interface Session { val app: String }
    private class Teaching(override val app: String, val desk: TeachingDesk) : Session
    private class Learning(override val app: String, val lesson: Lesson, val alone: Boolean, val ways: MutableMap<String, String>) : Session {
        val guide = Guide(lesson, Dikhao.language, ways)
        val hints = PracticeHints(alone)
        var introUntil = 0L
        var warnedUntil = 0L
        /** She is being asked whether it is done, and there is a button to say yes. */
        var asked = false
        var why = ""
        var repeatAt = 0L
    }

    private val handler = Handler(Looper.getMainLooper())
    private val look = Runnable { nextLook = Long.MAX_VALUE; lookNow() }
    private var nextLook = Long.MAX_VALUE
    private lateinit var overlay: Overlay
    private lateinit var touches: Touches
    private lateinit var voice: Voice
    private lateinit var reader: ScreenReader
    private var session: Session? = null
    private var screen: Screen? = null
    private var said = ""
    private var awaySince: Long? = null
    private var paused = false
    private var pausedNote = ""
    private var pausedNoteUntil = 0L
    private var entered = false
    private var completing = false
    private var generation = 0
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            session?.let { pause(it) }
        }
    }

    override fun onServiceConnected() {
        overlay = Overlay(this); touches = Touches(this, overlay, ::touched, ::missedTap); voice = Voice(this); reader = ScreenReader { resources.displayMetrics.heightPixels }
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
        running = this
        Dikhao.start(this)
        Dikhao.connected = true
        (Dikhao.page as? `in`.dikhao.app.Page.Access)?.let { Dikhao.page = it.then; openDikhao() }
    }

    fun teach(app: String, name: String) {
        val desk = TeachingDesk(this, app, Recorder(app, name), ::hear)
        begin(Teaching(app, desk))
    }

    /** What [TeachingDesk] saw. The recording is made there, and only what is shown or said happens here. */
    private fun hear(news: TeachingDesk.News) {
        val s = session as? Teaching ?: return
        if (paused) return
        when (news) {
            is TeachingDesk.News.Here -> {
                awaySince = null
                touches.keyboard(news.page.keyboard)
                if (!entered || screen == null) { entered = true; controls(s) }
                screen = news.page
            }
            is TeachingDesk.News.Away -> away(s, somethingElse = !news.empty)
            TeachingDesk.News.Asks -> phoneAsks(s)
            TeachingDesk.News.Private -> pause(s)
            TeachingDesk.News.Left -> end()
            TeachingDesk.News.Full -> finishTeaching()
        }
    }

    private fun touched(touch: Touches.Touch?) {
        val s = session as? Teaching ?: return
        if (paused || !entered || screen == null) return
        s.desk.touched(touch)
        lookIn(120)
    }

    private fun missedTap() {
        if (session !is Teaching || paused || screen == null) return
        val text = t("अगर कुछ नहीं बदला, तो फिर से दबाइए।", "If nothing changed, tap again.")
        android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_SHORT).show()
    }

    fun practise(lesson: Lesson, alone: Boolean) {
        begin(Learning(lesson.app, lesson, alone, Dikhao.waysBack(lesson)))
        if (lesson.aiHelp == true && lesson.id != ClockTimer.SAMPLE) Ai.wake()
    }

    private fun practiceButtons(s: Learning) {
        val stop = Overlay.Button("✕", t("बंद करें", "Stop")) { end(); openDikhao() }
        val pause = Overlay.Button("Ⅱ", t("रोकें", "Pause")) { pause(s, keepCovers = true); lookNow() }
        overlay.buttons(listOfNotNull(
            Overlay.Button("✓", t("हाँ, हो गया", "Yes, it is done"), Overlay.TEAL, label = t("हाँ", "Yes")) { s.guide.saysDone(); lookIn(0) }.takeIf { s.asked },
            Overlay.Button("?", t("मदद", "Help"), Overlay.TEAL, label = t("मदद", "Help")) { help() }.takeIf { s.alone && !s.asked },
            Overlay.Button("↻", t("फिर से सुनें", "Say it again")) {
                val repeat = said.ifBlank { s.lesson.goal.inLanguage(Dikhao.language) }
                voice.say(repeat, Dikhao.language, preview = true) { state ->
                    val note = when (state) {
                        Voice.State.Muted -> t("मीडिया की आवाज़ बढ़ाइए।", "Raise the media volume to hear this.")
                        Voice.State.Unavailable -> t("भाषा और आवाज़ में आवाज़ जोड़ें।", "Install a voice in Language & voice.")
                        Voice.State.ScreenReader -> t("स्क्रीन रीडर चालू है।", "Your screen reader is on.")
                        else -> null
                    }
                    if (note != null && session === s && !paused) {
                        android.widget.Toast.makeText(this, note, android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
                s.repeatAt = SystemClock.elapsedRealtime() + 15_000
            },
            pause, stop,
        ))
    }

    private fun controls(s: Session) {
        val stop = Overlay.Button("✕", t("बंद करें", "Stop")) { end(); openDikhao() }
        val pause = Overlay.Button("Ⅱ", t("रोकें", "Pause")) { pause(s, keepCovers = true); lookNow() }
        when (s) {
            is Teaching -> {
                touches.start()
                val text = t("काम पूरा होने पर ✓ दबाइए।", "Show the task, then press ✓ to finish.")
                overlay.show(text)
                speak(t("काम पूरा होने पर सही का निशान दबाइए।", "Show the task, then press the tick to finish."))
                handler.postDelayed({ if (session === s && !paused) overlay.clear() }, 4500)
                overlay.buttons(listOf(Overlay.Button("✓", t("पूरा हुआ", "Finished"), Overlay.TEAL, label = t("पूरा", "Done")) { finishTeaching() }, pause, stop))
            }
            is Learning -> {
                practiceButtons(s)
                if (s.alone) {
                    s.introUntil = SystemClock.elapsedRealtime() + 4500
                    val text = s.lesson.goal.inLanguage(Dikhao.language) + "\n" + t("मदद चाहिए तो ? दबाइए।", "Press ? if you want help.")
                    overlay.show(text); speak(text)
                }
            }
        }
    }

    /**
     * A paused lesson reads nothing, with one exception. When it sends to one person, the send button stays covered in every other chat.
     * What is read here is used only for that and never leaves the phone.
     */
    private fun coverWhilePaused(s: Learning, root: AccessibilityNodeInfo) {
        val now = reader.read(root, floatingOver(root))
        overlay.cover(if (reader.sawPassword) emptyList() else s.guide.covered(now), t("अभी मत भेजिए", "Do not send yet")) {
            pausedNote = s.guide.notWhilePaused()
            pausedNoteUntil = SystemClock.elapsedRealtime() + 6000
            voice.say(pausedNote, Dikhao.language)
            offerResume(s)
        }
    }

    /** No screen reads, speech, remembered recipient or pending rescue while interrupted. */
    private fun pause(s: Session, keepCovers: Boolean = false) {
        if (session !== s) return
        overlay.hide(keepCovers)
        voice.stop()
        said = ""
        screen = null
        if (paused) return
        if (completing) { end(); return }
        paused = true
        if (s is Teaching) s.desk.pause()
        touches.stop()
        generation++
        if (s is Learning) { s.guide.interrupt(); s.hints.moved() }
    }

    private fun offerResume(s: Session) {
        val speech = if (Dikhao.speakAloud) t("आवाज़ चालू है", "Voice on") else t("आवाज़ बंद है", "Voice off")
        overlay.show(if (SystemClock.elapsedRealtime() < pausedNoteUntil) pausedNote
            else t("रुका हुआ है। फिर शुरू करने के लिए ▶ दबाइए।", "Paused. Press ▶ to continue.") + "\n" + speech)
        overlay.buttons(listOf(
            Overlay.Button("▶", t("फिर शुरू करें", "Resume"), Overlay.TEAL) {
                if (session === s) {
                    if (s is Teaching) s.desk.resume()
                    paused = false
                    entered = false
                    overlay.hide(keepCovers = true)
                    lookNow()
                }
            },
            Overlay.Button("",
                if (Dikhao.speakAloud) t("आवाज़ बंद करें", "Turn voice off") else t("आवाज़ चालू करें", "Turn voice on"),
                icon = if (Dikhao.speakAloud) R.drawable.voice_on else R.drawable.voice_off) {
                if (session === s && paused) {
                    Dikhao.setSpeech(!Dikhao.speakAloud)
                    offerResume(s)
                }
            },
            Overlay.Button(t("EN", "हिं"), t("Switch to English", "हिन्दी में बदलें")) {
                if (session === s && paused) {
                    Dikhao.choose(t("en", "hi"))
                    if (s is Learning) s.guide.changeLanguage(Dikhao.language)
                    offerResume(s)
                }
            },
            Overlay.Button("✕", t("बंद करें", "Stop")) { end(); openDikhao() },
        ))
    }

    private fun begin(new: Session) {
        end()
        session = new
        thread { AppWords.load(this, new.app) { words -> handler.post { if (session === new) (if (new is Teaching) new.desk.reader else reader).words = words } } }
        // Always from the front page. A page left open earlier, such as somebody's contact, is not where the lesson begins.
        val intent = packageManager.getLaunchIntentForPackage(new.app)
        if (intent == null || runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) }.isFailure) {
            end(); Dikhao.missingApp(); return
        }
        lookIn(if (new is Teaching) 60 else 400)
    }

    private fun end() {
        val was = session
        (session as? Learning)?.let {
            Dikhao.remember(it.lesson, it.ways)
            // Keep whatever was matched to this phone, even if she stopped halfway.
            if (it.guide.lesson != it.lesson) Dikhao.save(it.guide.lesson)
        }
        session = null; screen = null; said = ""; awaySince = null
        paused = false; pausedNoteUntil = 0L; entered = false; completing = false; generation++
        handler.removeCallbacksAndMessages(null); nextLook = Long.MAX_VALUE
        overlay.hide(); touches.stop(); voice.stop(); reader.forget()
        (was as? Teaching)?.desk?.close()
    }

    private fun finishTeaching() {
        val s = session as? Teaching ?: return
        if (paused) return
        s.desk.finish {
            if (session !== s || paused) return@finish
            end()
            Dikhao.understand(s.desk.recorder, s.app)
            openDikhao()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType == AccessibilityEvent.TYPE_TOUCH_INTERACTION_START) return touches.fingerDown(event.eventTime)
        // At once, so that the first key is not lost.
        if (event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            val teacher = session as? Teaching ?: return
            if (paused) return
            if (entered) touches.keyboard(windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD })
            teacher.desk.look()
            return
        }
        val s = session ?: return
        val from = event.packageName?.toString() ?: return
        if (completing) {
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && from != s.app && from != packageName &&
                rootInActiveWindow?.packageName?.toString() != s.app) end()
            return
        }
        if (s is Teaching && !paused) {
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) s.desk.look()
            s.desk.event(event)
            lookIn(120)
            return
        }
        if (paused || !entered || screen == null || event.isPassword) { lookIn(120); return }
        if (from == s.app || from in AppWords.CHOOSERS) when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED -> reader.target(event, screen)?.let { target ->
                val secret = reader.isSecretKey(target, screen)
                if (s is Learning) {
                    overlay.clear(); voice.stop(); said = ""
                    s.hints.moved()
                    s.introUntil = 0L
                    if (secret) s.guide.onType(reader.numberBox(screen!!), SystemClock.elapsedRealtime())
                    else s.guide.onTap(target, SystemClock.elapsedRealtime())
                }
            }
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> if (event.source?.isEditable == true && !event.isPassword) reader.target(event, screen)?.let { target ->
                if (s is Learning) { s.guide.onType(target, SystemClock.elapsedRealtime()); s.hints.moved() }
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
        if (s is Teaching && !paused) return s.desk.look()
        if (!getSystemService(PowerManager::class.java).isInteractive || getSystemService(KeyguardManager::class.java).isKeyguardLocked) {
            pause(s); return
        }
        val root = rootInActiveWindow ?: return if (entered && !paused && screen == null && behind(s)) phoneAsks(s) else away(s)
        val app = root.packageName?.toString().orEmpty()
        if (app == packageName && root.window?.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) return
        // Opening Dikhao again is an explicit exit from the session, including a paused recording.
        if (entered && app == packageName) return end()
        if (!paused && app in TeachingDesk.DIALOGS) return phoneAsks(s)
        if (app != s.app && (!entered || app !in AppWords.CHOOSERS) || Private.isBlocked(app)) return away(s)
        awaySince = null
        if (paused) {
            offerResume(s)
            if (s is Learning && s.lesson.person != null) coverWhilePaused(s, root)
            return
        }
        val now = reader.read(root, floatingOver(root))
        if (reader.sawPassword) return pause(s)
        if (!entered || screen == null) { entered = true; controls(s) }
        screen = now
        if (s is Learning) guide(s, now)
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
        // Words count too, such as the time she is setting.
        overlay.around = now.controls + now.words.map { Control("", "", Role.ITEM, left = 0, top = it.top, right = resources.displayMetrics.widthPixels, bottom = it.bottom) }
        if (s.guide.asksIfDone != s.asked) { s.asked = s.guide.asksIfDone; practiceButtons(s) }
        val blocked = s.guide.covered(now)
        if (BuildConfig.DEBUG) (if (blocked.isEmpty()) "" else s.guide.whyCovered(now)).let { if (it != s.why) { s.why = it; android.util.Log.i("DIKHAO", "send " + it.ifEmpty { "free" }) } }
        overlay.cover(blocked, t("अभी मत भेजिए", "Do not send yet")) {
            val why = s.guide.notFor()
            s.hints.request()
            s.warnedUntil = SystemClock.elapsedRealtime() + 5000
            overlay.show(why, backHint = true)
            voice.say(why, language)
        }
        // Long enough to read why Send is covered. It ends as soon as nothing is covered any more.
        if (blocked.isNotEmpty() && clock < s.warnedUntil && cue != Cue.Done) return
        if (cue is Cue.Point || cue is Cue.Say || cue == Cue.Scroll) {
            val safety = s.asked || blocked.isNotEmpty() || (s.lesson.person != null && cue is Cue.Say)
            val lost = cue is Cue.Point && cue.step == null || cue is Cue.Say && cue.goBack
            if (!s.hints.show(cue, clock, safety, lost)) {
                if (clock >= s.introUntil) { overlay.clear(); said = "" }
                return
            }
            s.introUntil = 0L
        }
        when (cue) {
            is Cue.Point -> {
                overlay.show(cue.say, cue.control, progress = cue.step?.let { it to s.guide.lesson.steps.size })
                if (said != cue.say || clock >= s.repeatAt) {
                    said = cue.say
                    voice.say(cue.say, language)
                    s.repeatAt = clock + 15_000
                }
            }
            is Cue.Say -> {
                val text = cue.say.ifEmpty { t("कोई बात नहीं। एक बार पीछे जाइए।", "That's okay. Go back once.") }
                overlay.show(text, backHint = cue.goBack, scrollHint = cue.scroll)
                speak(text)
            }
            Cue.Scroll -> {
                val text = t("नीचे और भी है। उँगली से ऊपर खिसकाइए।", "There is more below. Slide up with your finger.")
                overlay.show(text, scrollHint = true)
                speak(text)
            }
            Cue.Wait -> overlay.dropIfGone(now.controls)
            Cue.AskAi -> askAi(s, now)
            Cue.Done -> {
                completing = true
                val text = s.lesson.success.inLanguage(language)
                overlay.hide()
                overlay.show("✓  $text")
                handler.removeCallbacks(look); nextLook = Long.MAX_VALUE
                val finish = Runnable {
                    if (session === s && completing) {
                        val stillHere = rootInActiveWindow?.packageName?.toString() == s.app
                        end()
                        Dikhao.finished(s.guide.lesson, s.alone, s.hints.count, s.guide.wrongTurns)
                        if (stillHere) openDikhao()
                    }
                }
                // Allow the final line to finish speaking. An unresponsive engine must not trap the learner.
                handler.postDelayed(finish, 8000)
                voice.say(text, language) { state ->
                    if (state != Voice.State.Preparing && state != Voice.State.Speaking && session === s && completing) {
                        handler.removeCallbacks(finish)
                        val elapsed = SystemClock.elapsedRealtime() - clock
                        handler.postDelayed(finish, maxOf(150, 1400 - elapsed))
                    }
                }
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
        else if (s.guide.isAtTheEnd) t("देख रही हूँ कि काम पूरा हुआ…", "Checking that it is done…")
        else t("कोई बात नहीं, मैं देख रही हूँ…", "That's okay, let me look…")
        val request = s.guide.request(asked)
        val mine = generation
        if (s.lesson.aiHelp != true || s.lesson.id == ClockTimer.SAMPLE) {
            s.guide.onAnswer(null, asked, asked, helpOff = true)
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
        s.hints.request()
        said = ""
        lookIn(0)
    }

    /** The lesson's app is still on screen, behind something that Android does not let this service read. */
    private fun behind(s: Session) = windows.any { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.root?.packageName == s.app }

    /** Android's own question, such as "Allow access to photos?". It is not read and no answer is suggested. The lesson carries on after it. */
    private fun phoneAsks(s: Session) {
        awaySince = null
        if (s is Teaching) touches.stop()
        if (screen != null) { screen = null; overlay.hide(); voice.stop(); if (s is Learning) { s.guide.interrupt(leftTheApp = true); s.hints.moved() } }
        if (s !is Learning) return
        val text = t("फ़ोन आपसे कुछ पूछ रहा है। पढ़कर खुद चुनिए, या घर में किसी से पूछ लीजिए।", "Your phone is asking you something. Read it and choose, or ask someone at home.")
        overlay.show(text); speak(text)
    }

    private fun away(s: Session, somethingElse: Boolean = rootInActiveWindow != null) {
        val clock = SystemClock.elapsedRealtime()
        val since = awaySince ?: clock.also { awaySince = it }
        // A brief gap between two windows can have no root. Suppress all output immediately.
        if (entered) {
            if (s is Teaching) touches.stop()
            overlay.hide(); voice.stop(); said = ""
            // Turning the phone redraws the app, which takes longer.
            if (clock - since >= 1500 || somethingElse) pause(s)
            else { screen = null; lookIn(150) }
        }
        if (clock - since > 180_000) end()
    }

    private fun speak(text: String) { if (text != said) { said = text; voice.say(text, Dikhao.language) } }

    private fun openDikhao() = startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (::overlay.isInitialized) overlay.turned()
    }

    override fun onInterrupt() {
        if (::voice.isInitialized) voice.stop()
        said = ""
    }

    override fun onDestroy() {
        running = null
        Dikhao.connected = false
        if (::overlay.isInitialized) { unregisterReceiver(screenOff); end(); touches.close(); voice.close() }
        super.onDestroy()
    }

    companion object {
        var running: GuideService? = null
            private set
    }
}
