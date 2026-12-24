package `in`.dikhao.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import `in`.dikhao.app.core.Lesson
import `in`.dikhao.app.core.Recorder
import `in`.dikhao.app.core.inLanguage
import `in`.dikhao.app.core.words
import `in`.dikhao.app.phone.Ai
import `in`.dikhao.app.phone.GuideService
import org.json.JSONObject
import java.io.File
import java.util.UUID

sealed interface Page {
    data object Language : Page
    data object Home : Page
    data class Access(val then: Page) : Page
    data object ChooseApp : Page
    data object Thinking : Page
    data class Review(val lesson: Lesson, val sent: String) : Page
    data class Problem(val text: String, val app: String?) : Page
    data class Ready(val lesson: Lesson) : Page
    data class Result(val lesson: Lesson, val alone: Boolean, val hints: Int, val wrongTurns: Int) : Page
}

/** Everything the screens show. The guide service changes it from outside the app's own window. */
object Dikhao {
    var page by mutableStateOf<Page>(Page.Home)
    var language by mutableStateOf("hi"); private set
    var connected by mutableStateOf(false)
    val lessons = mutableStateListOf<Lesson>()
    private lateinit var folder: File
    private lateinit var context: Context
    private var recording: Recorder? = null
    private var asked = 0

    fun start(c: Context) {
        if (::context.isInitialized) return
        context = c.applicationContext
        folder = File(context.filesDir, "lessons").apply { mkdirs() }
        val saved = context.getSharedPreferences("dikhao", 0).getString("language", null)
        if (saved == null) page = Page.Language else language = saved
        lessons += folder.listFiles { f -> f.extension == "json" }.orEmpty().sortedByDescending { it.lastModified() }.mapNotNull { f -> runCatching { Lesson.fromJson(f.readText()) }.getOrNull() }
    }

    fun choose(newLanguage: String) {
        language = newLanguage
        context.getSharedPreferences("dikhao", 0).edit().putString("language", newLanguage).apply()
    }

    fun t(hindi: String, english: String) = if (language == "hi") hindi else english

    fun teach(app: String) {
        val service = GuideService.running ?: return run { page = Page.Access(Page.ChooseApp) }
        val name = context.packageManager.let { it.getApplicationLabel(it.getApplicationInfo(app, 0)).toString() }
        service.teach(app, name)
    }

    fun practise(lesson: Lesson, alone: Boolean) {
        val service = GuideService.running ?: return run { page = Page.Access(Page.Ready(lesson)) }
        service.practise(lesson, alone)
    }

    /** The demonstration is over. Ask the AI to work out the lesson. */
    fun understand(recorder: Recorder, app: String) {
        recording = recorder
        page = Page.Thinking
        val mine = ++asked
        val request = recorder.request(listOf("hi", "en"))
        if (BuildConfig.DEBUG) android.util.Log.i("DIKHAO", "sent $request")
        Ai.lesson(request) { answer ->
            if (mine != asked || page != Page.Thinking) return@lesson
            page = when (val draft = answer?.let { runCatching { recorder.lessonFrom(it, UUID.randomUUID().toString()) }.getOrNull() }) {
                is Recorder.Draft.Ready -> Page.Review(draft.lesson, readable(request))
                is Recorder.Draft.Question -> Page.Problem(draft.ask.inLanguage(language), app)
                null -> Page.Problem(t("अभी AI से बात नहीं हो पाई। इंटरनेट देखकर फिर से कोशिश कीजिए।", "The AI could not be reached. Check the internet and try again."), null)
            }
        }
    }

    fun askAgain() { recording?.let { understand(it, "") } }
    fun cancel() { asked++; page = Page.Home }

    fun save(lesson: Lesson) {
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

    fun delete(lesson: Lesson) { File(folder, "${lesson.id}.json").delete(); File(folder, "${lesson.id}.ways").delete(); lessons.removeAll { it.id == lesson.id }; page = Page.Home }

    fun finished(lesson: Lesson, alone: Boolean, hints: Int, wrongTurns: Int) {
        val now = if (alone && hints == 0) lesson.copy(timesAlone = lesson.timesAlone + 1) else lesson
        save(now)
        page = Page.Result(now, alone, hints, wrongTurns)
    }

    private fun readable(request: JSONObject): String {
        val events = request.getJSONArray("events")
        return (0 until events.length()).joinToString("\n") { i ->
            val e = events.getJSONObject(i)
            when (e.getString("kind")) {
                "tap" -> "• ${t("दबाया", "Pressed")}: ${e.getString("label")}"
                "type" -> "• ${t("कुछ लिखा", "Typed something in")}: ${e.getString("label")}"
                "missed" -> "• ${t("कुछ दबाया, पर फ़ोन ने नाम नहीं बताया", "Something was pressed, but the phone did not say what")}"
                else -> "• ${t("स्क्रीन", "Screen")}: ${e.getString("title").ifEmpty { "–" }}"
            }
        }
    }
}
