package `in`.dikhao.app

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import `in`.dikhao.app.core.ClockTimer
import `in`.dikhao.app.core.Control
import `in`.dikhao.app.core.Lesson
import `in`.dikhao.app.core.Recorder
import `in`.dikhao.app.core.inLanguage
import `in`.dikhao.app.core.objects
import `in`.dikhao.app.core.strings
import `in`.dikhao.app.core.words
import `in`.dikhao.app.phone.Ai
import `in`.dikhao.app.phone.GuideService
import `in`.dikhao.app.phone.OtherPhones
import org.json.JSONObject
import `in`.dikhao.app.core.LessonFailure
import java.io.File
import java.util.UUID

/** One thing the teacher did, and what the AI made of it. [step] is null when it was left out. */
data class Noticed(val label: String, val step: Int?, val why: Map<String, String>)

sealed interface Page {
    data object Welcome : Page
    data object Language : Page
    data object Home : Page
    data class Access(val then: Page) : Page
    data object ChooseApp : Page
    /** [hidden] presses were on things whose names stay on the phone. */
    data class Consent(val app: String, val preview: String, val presses: Int, val hidden: Int = 0) : Page
    /** The app did not say what was pressed here, so the teacher is asked. [of] counts all presses. */
    data class WhatWasIt(val app: String, val press: Recorder.Unsure, val of: Int) : Page
    data object Thinking : Page
    data object Opening : Page
    /** [sent] is what the AI received, or null when the lesson came from another phone. */
    data class Review(val lesson: Lesson, val sent: String?, val sources: List<String> = emptyList(), val noticed: List<Noticed> = emptyList()) : Page
    data class Message(val title: String, val text: String) : Page
    data class Problem(val text: String, val app: String?, val attempt: Int = 0) : Page
    data class Ready(val lesson: Lesson) : Page
    /** Asked once for each lesson, before its first practice. */
    data class AskHelp(val lesson: Lesson, val alone: Boolean) : Page
    data class Result(val lesson: Lesson, val alone: Boolean, val hints: Int, val wrongTurns: Int) : Page
}

/** Everything the screens show. The guide service changes it from outside the app's own window. */
object Dikhao {
    var page by mutableStateOf<Page>(Page.Home)
    var language by mutableStateOf("hi"); private set
    var connected by mutableStateOf(false)
    val lessons = mutableStateListOf<Lesson>()
    var unreadable by mutableStateOf(0); private set
    var stars by mutableStateOf(emptySet<String>()); private set

    fun star(id: String, enabled: Boolean) {
        stars = if (enabled) stars + id else stars - id
        context.getSharedPreferences("dikhao", 0).edit().putStringSet("stars", stars).apply()
    }

    private lateinit var folder: File
    private lateinit var context: Context
    private data class Recording(val recorder: Recorder, val app: String, val request: JSONObject)
    private var recording: Recording? = null
    /**
     * Agreeing to send a demonstration is not agreeing to this. A teacher checks made-up details first, but help sends words
     * from the learner's own live screen. So it is asked separately, for each lesson, and stays off until someone says yes.
     */
    fun allowHelp(lesson: Lesson, on: Boolean): Lesson = lesson.copy(aiHelp = on).also(::save)

    var speakAloud by mutableStateOf(true); private set

    var slowSpeech by mutableStateOf(false); private set

    fun chooseSlowSpeech(enabled: Boolean) {
        slowSpeech = enabled
        context.getSharedPreferences("dikhao", 0).edit().putBoolean("slowSpeech", enabled).apply()
    }

    /** Dark colours. Null follows the phone. */
    var night by mutableStateOf<Boolean?>(null); private set

    fun chooseNight(on: Boolean) {
        night = on
        context.getSharedPreferences("dikhao", 0).edit().putBoolean("night", on).apply()
    }

    fun setSpeech(enabled: Boolean) {
        speakAloud = enabled
        context.getSharedPreferences("dikhao", 0).edit().putBoolean("speak", enabled).apply()
    }
    private var asked = 0

    fun start(c: Context) {
        if (::context.isInitialized) return
        context = c.applicationContext
        clearDraft()
        folder = File(context.filesDir, "lessons").apply { mkdirs() }
        speakAloud = context.getSharedPreferences("dikhao", 0).getBoolean("speak", true)
        slowSpeech = context.getSharedPreferences("dikhao", 0).getBoolean("slowSpeech", false)
        context.getSharedPreferences("dikhao", 0).let { if (it.contains("night")) night = it.getBoolean("night", false) }
        val saved = context.getSharedPreferences("dikhao", 0).getString("language", null)
        if (saved == null) {
            language = if (context.resources.configuration.locales[0].language == "hi") "hi" else "en"
            page = Page.Welcome
        } else language = saved
        stars = context.getSharedPreferences("dikhao", 0).getStringSet("stars", null).orEmpty().toSet()
        val files = folder.listFiles { f -> f.extension == "json" }.orEmpty()
        lessons += files.sortedByDescending { it.lastModified() }.mapNotNull { file ->
            runCatching { Lesson.fromJson(file.readText()) }.getOrNull()
        }
        unreadable = files.size - lessons.size
    }

    fun choose(newLanguage: String) {
        language = newLanguage
        context.getSharedPreferences("dikhao", 0).edit().putString("language", newLanguage).apply()
    }

    fun t(hindi: String, english: String) = if (language == "hi") hindi else english

    private fun clearDraft() {
        recording = null
        asking = null
        if (BuildConfig.DEBUG) runCatching { File(context.filesDir, "last-recording.json").delete() }
    }

    fun teach(app: String) {
        val service = GuideService.running ?: return run { page = Page.Access(Page.ChooseApp) }
        clearDraft()
        val name = runCatching { context.packageManager.let { it.getApplicationLabel(it.getApplicationInfo(app, 0)).toString() } }.getOrNull()
        if (name == null || context.packageManager.getLaunchIntentForPackage(app) == null) return missingApp()
        service.teach(app, name)
    }

    fun practise(lesson: Lesson, alone: Boolean) {
        val service = GuideService.running ?: return run { page = Page.Access(Page.Ready(lesson)) }
        if (context.packageManager.getLaunchIntentForPackage(lesson.app) == null) return missingApp()
        if (lesson.aiHelp == null && lesson.id != ClockTimer.SAMPLE) return run { page = Page.AskHelp(lesson, alone) }
        service.practise(lesson, alone)
    }

    fun nameOf(app: String) = context.packageManager.let { it.getApplicationLabel(it.getApplicationInfo(app, 0)).toString() }

    fun missingApp() {
        page = Page.Message(t("ऐप नहीं खुला", "Could not open the app"), t("देखिए यह ऐप इस फ़ोन में है या नहीं।", "Check that this app is installed and enabled."))
    }

    private var asking: Pair<Recorder, String>? = null

    /** First the teacher fills in what the app kept to itself, one press at a time. Only then is there anything to send. */
    fun understand(recorder: Recorder, app: String) {
        asking = recorder to app
        val open = recorder.unsure()
        page = when {
            recorder.actions == 0 -> Page.Problem(t("मुझे कोई काम नहीं दिखा। एक बार फिर दिखाइए।", "I did not see anything being done. Please show me again."), app)
            open != null -> Page.WhatWasIt(app, open, recorder.actions)
            else -> return review(recorder, app)
        }
    }

    /** What the teacher says it was: a button, or going back, or nothing at all. */
    fun itWas(press: Recorder.Unsure, button: Control?, back: Boolean = false) {
        val (recorder, app) = asking ?: return cancel()
        if (button != null) recorder.itWas(press, button) else if (back) recorder.wentBack(press) else recorder.nothingPressed(press)
        understand(recorder, app)
    }

    /** Hold the exact redacted request in memory until the teacher agrees to send it. */
    private fun review(recorder: Recorder, app: String) {
        asking = null
        val request = recorder.request(listOf("hi", "en"))
        recording = Recording(recorder, app, request)
        // For finding faults with a cable. Only what the AI would get, only in test builds, and replaced each time.
        if (BuildConfig.DEBUG) runCatching { File(context.filesDir, "last-recording.json").writeText(request.toString()) }
        // A developer's own build keeps the last few, to see why two were different.
        if (BuildConfig.DEBUG && BuildConfig.SERVER.startsWith("http://")) runCatching {
            val kept = File(context.filesDir, "recordings").apply { mkdirs() }
            File(kept, "${System.currentTimeMillis()}.json").writeText(request.put("notes", org.json.JSONArray(recorder.notes)).toString()); request.remove("notes")
            kept.listFiles()?.sortedByDescending { it.name }?.drop(12)?.forEach { it.delete() }
        }
        page = Page.Consent(app, readable(request), request.getJSONArray("events").objects().count { it.getString("kind") != "screen" },
            request.getJSONArray("events").objects().count { it.optString("choice") == "own" })
    }

    fun askAgain() {
        if (page !is Page.Consent && page !is Page.Problem) return
        val (recorder, app, request) = recording ?: return cancel()
        val attempt = ((page as? Page.Problem)?.attempt ?: 0) + 1
        page = Page.Thinking
        val mine = ++asked
        Ai.lesson(request) { answer, status ->
            if (mine != asked || page != Page.Thinking) return@lesson
            val draft = answer?.let { runCatching { recorder.lessonFrom(it, UUID.randomUUID().toString()) }.getOrNull() }
            if (draft != null) clearDraft()
            page = when (draft) {
                is Recorder.Draft.Ready -> Page.Review(draft.lesson, readable(request),
                    List(answer!!.getJSONArray("steps").length()) { i ->
                        val ids = answer.getJSONArray("steps").getJSONObject(i).getJSONArray("events")
                        t("दिखाए गए कदम", "From your demonstration") + " • " + (0 until ids.length()).joinToString(", ") { ids.getString(it) }
                    }, noticed(request, answer, draft.lesson))
                is Recorder.Draft.Question -> Page.Problem(draft.ask.inLanguage(language), app)
                null -> lessonProblem(status, app, attempt)
            }
        }
    }

    private fun lessonProblem(status: Int, app: String, attempt: Int): Page.Problem {
        val reason = LessonFailure.from(status, BuildConfig.SERVER.startsWith("http://127.0.0.1:"))
        val text = when (reason) {
            LessonFailure.Shorter -> {
                clearDraft()
                return Page.Problem(t("इस बार एक छोटा काम दिखाएँ। केवल ज़रूरी बटन दबाएँ।",
                    "Show a shorter task with just the essential taps. This recording couldn’t be processed."), app)
            }
            LessonFailure.Usb -> t("कंप्यूटर से कनेक्शन नहीं हुआ। USB केबल और कंप्यूटर पर चल रहे सर्वर की जाँच करें।",
                "Can’t reach the computer. Check the USB cable, the demo server and USB port forwarding.")
            LessonFailure.Network -> t("सर्वर से कनेक्शन नहीं हुआ। इंटरनेट जाँचकर फिर कोशिश करें।",
                "Can’t reach the lesson server. Check your connection and try again.")
            LessonFailure.Limit -> t("एक मिनट रुककर फिर कोशिश करें।", "Too many requests. Wait a minute before trying again.")
            LessonFailure.Busy -> t("अभी AI उपलब्ध नहीं है। थोड़ी देर बाद फिर कोशिश करें।",
                "The AI service is unavailable. Try again in a moment.")
            LessonFailure.Unclear -> t("जवाब आपके कदमों से मेल नहीं खाया। फिर कोशिश करें।",
                "We couldn’t verify the steps in the AI response. Try again.")
        }
        return Page.Problem(text, null, attempt)
    }

    private var cancelOpen: (() -> Unit)? = null

    fun open(file: Uri) {
        asked++
        clearDraft()
        cancelOpen?.invoke()
        if (page == Page.Welcome) page = Page.Language
        if (page == Page.Language) afterLanguage = Page.Opening else page = Page.Opening
        cancelOpen = OtherPhones.open(context, file) { result ->
            cancelOpen = null
            if (page == Page.Opening) page = reviewFile(result)
            else if (page == Page.Language && afterLanguage == Page.Opening) afterLanguage = reviewFile(result)
        }
    }

    private fun reviewFile(o: OtherPhones.Opened): Page = when (o) {
        is OtherPhones.Opened.Ready -> Page.Review(o.lesson, null)
        is OtherPhones.Opened.NoSuchApp -> Page.Message(t("यह ऐप इस फ़ोन में नहीं है", "This phone does not have that app"), t("यह पाठ ${o.name} के लिए है। पहले वह ऐप लगाइए, फिर पाठ खोलिए।", "This lesson is for ${o.name}. Install that app first, then open the lesson."))
        OtherPhones.Opened.NotALesson -> Page.Message(t("यह पाठ नहीं खुला", "This lesson could not be opened"), t("यह फ़ाइल दिखाओ का पाठ नहीं है, या इसमें कुछ ऐसा है जो सुरक्षित नहीं।", "This file is not a Dikhao lesson, or it asks for something unsafe."))
    }

    /** Where to go once a new user has chosen a language. */
    var afterLanguage: Page = Page.Home

    fun send(lesson: Lesson, from: Context) {
        val started = runCatching {
            val share = OtherPhones.send(context, lesson, language) ?: return@runCatching false
            from.startActivity(share)
            true
        }.getOrDefault(false)
        if (!started) page = Page.Message(t("यह पाठ नहीं भेज सकते", "This lesson cannot be sent"),
            t("निजी जानकारी वाले पाठ इसी फ़ोन पर रहते हैं। दूसरा पाठ चुनिए या बाद में कोशिश कीजिए।",
                "Personal lessons stay on this phone. Choose another lesson or try again later."))
    }

    fun cancel() {
        cancelOpen?.invoke()
        cancelOpen = null
        afterLanguage = Page.Home
        asked++
        clearDraft()
        page = ((page as? Page.Access)?.then as? Page.Ready) ?: (page as? Page.AskHelp)?.let { Page.Ready(it.lesson) } ?: Page.Home
    }

    /** A practice that ends late must not bring a deleted lesson back. */
    private val gone = mutableSetOf<String>()

    fun save(lesson: Lesson) {
        if (lesson.id == ClockTimer.SAMPLE || lesson.id in gone) return
        val file = File(folder, "${lesson.id}.json")
        // The list is sorted by this date. Keep it, so a lesson never moves after practice.
        val made = file.lastModified()
        file.writeText(lesson.toJson())
        if (made > 0) file.setLastModified(made)
        val i = lessons.indexOfFirst { it.id == lesson.id }
        if (i >= 0) lessons[i] = lesson else lessons.add(0, lesson)
    }

    /** Ways back that have worked for this lesson. Kept beside it on the phone. */
    fun waysBack(lesson: Lesson): MutableMap<String, String> = runCatching {
        val o = JSONObject(File(folder, "${lesson.id}.ways").readText())
        o.keys().asSequence().associateWith { o.getString(it) }.toMutableMap()
    }.getOrDefault(mutableMapOf())

    fun remember(lesson: Lesson, ways: Map<String, String>) {
        if (ways.isNotEmpty() && lessons.any { it.id == lesson.id }) File(folder, "${lesson.id}.ways").writeText(JSONObject(ways).toString())
    }

    /** Everything kept for this lesson goes: its steps, the ways back, its star and the copy made for sending. */
    fun delete(lesson: Lesson) {
        if (lesson.id == ClockTimer.SAMPLE) return
        gone += lesson.id
        File(folder, "${lesson.id}.json").delete()
        File(folder, "${lesson.id}.ways").delete()
        File(context.cacheDir, "shared").deleteRecursively()
        if (lesson.id in stars) star(lesson.id, false)
        lessons.removeAll { it.id == lesson.id }
        page = Page.Home
    }

    fun finished(lesson: Lesson, alone: Boolean, hints: Int, wrongTurns: Int) {
        val now = when {
            !alone -> lesson.copy(guidedTurns = wrongTurns)
            hints == 0 -> lesson.copy(timesAlone = lesson.timesAlone + 1)
            else -> lesson
        }
        save(now)
        page = Page.Result(now, alone, hints, wrongTurns)
    }

    private fun noticed(request: JSONObject, answer: JSONObject, lesson: Lesson): List<Noticed> {
        fun ids(o: JSONObject) = o.getJSONArray("events").strings()
        val steps = answer.getJSONArray("steps").objects().map(::ids)
        val pressed = answer.optJSONArray("pressed")?.objects().orEmpty().associate { it.getString("id") to it.getString("label") }
        return request.getJSONArray("events").objects().filter { it.getString("kind") != "screen" }.mapNotNull { e ->
            val id = e.getString("id")
            val step = steps.indexOfFirst { id in it }.takeIf { it >= 0 }
            val left = answer.getJSONArray("ignored").objects().firstOrNull { id in ids(it) }
            val label = when {
                e.optString("choice") == "person" -> lesson.person
                e.getString("kind") == "missed" -> pressed[id]
                else -> e.getString("label")
            }?.ifBlank { null }
            // A screen that changed by itself was nobody's doing.
            if (step == null && left == null || label == null) null
            else Noticed(if (label.startsWith("[")) t("निजी नाम छिपाया", "private, hidden") else label.replace("[private]", "…").removeSurrounding("(", ")"), step, left?.let { words(it.getJSONObject("reason")) }.orEmpty())
        }.fold(emptyList()) { all, n -> if (all.lastOrNull()?.let { it.label == n.label && it.step == n.step } == true) all else all + n }
    }

    private fun readable(request: JSONObject): String {
        val events = request.getJSONArray("events")
        return request.getString("app") + "\n\n" + (0 until events.length()).joinToString("\n\n") { i ->
            val e = events.getJSONObject(i)
            e.getString("id") + " " + when (e.getString("kind")) {
                "tap" -> "• ${t("दबाया", "Pressed")}: ${e.getString("label")}"
                "type" -> "• ${t("कुछ लिखा", "Typed something in")}: ${e.getString("label")}"
                "missed" -> "• " + if (e.optBoolean("back")) t("पीछे गए", "Went back") else t("कुछ दबाया, पर फ़ोन ने नाम नहीं बताया", "Something was pressed, but the phone did not say what")
                else -> listOf(e.optString("title"), e.getJSONArray("buttons").join(" · "), e.getJSONArray("texts").join(" · "), e.getJSONArray("on").join(" · "))
                    .filter { it.isNotBlank() }.joinToString("\n") { it.replace("\"", "") }
            }
        }
    }
}
