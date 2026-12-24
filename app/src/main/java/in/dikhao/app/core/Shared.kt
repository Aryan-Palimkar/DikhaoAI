package `in`.dikhao.app.core

import org.json.JSONArray
import org.json.JSONObject

/** Sending a lesson to another phone, and opening one safely. A file from elsewhere is never trusted as it is. */
object Shared {
    const val MAX_BYTES = 64_000
    val KINDS = setOf("contacts", "phone", "messages", "clock", "settings", "camera", "calendar", "")
    private val LANGUAGES = setOf("hi", "en", "mr")
    /** A lesson from elsewhere may never lead to these, whoever sent it. */
    private val DANGEROUS = Regex("\\b(pay|buy|purchase|transfer|uninstall|erase|reset|install|format)\\b|भुगतान|खरीद|अनइंस्टॉल|इंस्टॉल|रीसेट|फ़ॉर्मैट", RegexOption.IGNORE_CASE)

    private val SENSITIVE = Regex(
        "\\b(otp|pin|password|passcode|banking|upi|delete|remove account|allow access)\\b|" +
            "पासवर्ड|ओटीपी|भुगतान|पैसे भेज|पैसे पाठव|खाता हट|खाते हट|परवानगी द्या|अनुमति दें", RegexOption.IGNORE_CASE,
    )

    /** Null when a step points at one person or chat. That name is private, and means nothing on another phone. */
    fun write(lesson: Lesson, kind: String): String? {
        val actions = lesson.steps.flatMap { it.actions }
        if (lesson.person != null || actions.any { !it.any && Vocabulary.HIDDEN in it.target.forAi || !it.any && it.target.forAi == Target.NO_NAME }) return null
        return JSONObject().put("dikhao", 1).put("kind", kind).put("app", lesson.app).put("appName", lesson.appName)
            .put("goal", JSONObject(lesson.goal)).put("success", JSONObject(lesson.success))
            .put("steps", JSONArray(lesson.steps.flatMap { s ->
                // One button per step, so each can be matched to the other phone by itself.
                s.actions.map { a -> JSONObject().put("say", JSONObject(s.say)).put("why", JSONObject(s.why)).put("types", a.types).put("any", a.any).put("label", if (a.any) "own choice" else a.target.forAi).put("role", a.target.role.name).put("symbol", a.target.symbol).put("on", a.on) }
            })).toString()
    }

    class Received(val kind: String, val lesson: Lesson)

    /** Null when it is not a lesson, or asks for something a lesson should never do. */
    fun read(text: String, id: String): Received? = runCatching {
        if (text.length > MAX_BYTES || text.toByteArray().size > MAX_BYTES) return null
        val o = JSONObject(text)
        if (o.optInt("dikhao") != 1) return null
        val app = o.getString("app")
        if (app.length !in 3..120 || !Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+").matches(app) ||
            app == "in.dikhao.app" || Private.isBlocked(app)) return null
        val steps = o.getJSONArray("steps").objects()
        if (steps.size !in 1..40) return null
        val lesson = Lesson(
            id, app, plain(o.getString("appName"), 40), said(o.getJSONObject("goal")), said(o.getJSONObject("success")),
            steps.map { s ->
                val label = plain(s.getString("label"), 60)
                if (label.isEmpty() || label == Vocabulary.HIDDEN || label == Target.NO_NAME || unsafe(label)) return null
                val role = Role.valueOf(s.getString("role"))
                val original = said(s.getJSONObject("say"))
                if (original.isEmpty() || original.values.any(::unsafe)) return null
                // A transferred step is one action. A grouped instruction like "7, then 00" must not play twice.
                val cue = if (role == Role.KEY && label.length <= 2 && label.all(Char::isDigit))
                    original + mapOf("hi" to "'$label' दबाइए।", "en" to "Press '$label'.", "mr" to "'$label' दाबा.")
                else original
                Step(cue, said(s.getJSONObject("why")), listOf(Action(s.getBoolean("types"), Target(label, "", role, symbol = s.optBoolean("symbol")), any = s.optBoolean("any"), on = if (s.has("on")) s.getBoolean("on") else null)))
            },
            emptyList(), emptySet(), borrowed = true,
        )
        if (lesson.goal.isEmpty() || lesson.success.isEmpty() || lesson.steps.any { it.say.isEmpty() }) return null
        val visible = listOf(lesson.goal, lesson.success) + lesson.steps.flatMap { listOf(it.say, it.why) }
        if (visible.any { it.values.any(::unsafe) }) return null
        Received(o.getString("kind").takeIf { it in KINDS } ?: "", lesson)
    }.getOrNull()

    private fun unsafe(text: String) = DANGEROUS.containsMatchIn(text) || SENSITIVE.containsMatchIn(text)
    private fun plain(text: String, max: Int) = text.replace(Regex("[\\p{Cc}\\p{Cf}\\s]+"), " ").trim().take(max)
    private fun said(o: JSONObject): Words = words(o).filterKeys { it in LANGUAGES }.mapValues { plain(it.value, 240) }.filterValues { it.isNotEmpty() }
}
