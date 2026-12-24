package `in`.dikhao.app.core

import org.json.JSONArray
import org.json.JSONObject

typealias Words = Map<String, String>

/**
 * [after] is what the teacher's screen showed next, because phones do not report every press.
 * [below] means the teacher had to scroll to reach it.
 * [tab] is the tab the teacher was on, so a learner on another tab can be sent there at once.
 * [any] means she chooses for herself, such as which photo to send.
 * [on] is how a switch or a choice stood after the press, when the press changed it. If it already stands so, pressing would undo it.
 * [page] is what the page looked like where the teacher did this, so that she is never asked to look for it on another page.
 */
data class Action(val types: Boolean, val target: Target, val after: Set<String> = emptySet(), val below: Boolean = false, val tab: Target? = null, val any: Boolean = false, val page: Set<String> = emptySet(), val on: Boolean? = null)
data class Step(val say: Words, val why: Words, val actions: List<Action>)

data class Lesson(
    val id: String,
    val app: String,
    val appName: String,
    val goal: Words,
    val success: Words,
    val steps: List<Step>,
    val leftOut: List<Words>,
    /** What the last screen looked like, used to check that the task is really finished. */
    val finish: Set<String>,
    val timesAlone: Int = 0,
    /** Taught on another phone, and not yet fully matched to the buttons of this one. */
    val borrowed: Boolean = false,
    /** The one person this lesson sends to. Kept only on this phone. */
    val person: String? = null,
    /** May the AI see short words from the learner's own screen when they are stuck? Null until someone has answered. Never sent along with a lesson. */
    val aiHelp: Boolean? = null,
    /** Detours in the last guided try, to compare with trying alone. */
    val guidedTurns: Int? = null,
) {
    fun toJson(): String = JSONObject()
        .put("v", 1).put("id", id).put("app", app).put("appName", appName)
        .put("goal", JSONObject(goal)).put("success", JSONObject(success))
        .put("steps", JSONArray(steps.map { s ->
            JSONObject().put("say", JSONObject(s.say)).put("why", JSONObject(s.why)).put("actions", JSONArray(s.actions.map { a ->
                a.target.toJson().put("types", a.types).put("tab", a.tab?.toJson()).put("after", JSONArray(a.after.toList())).put("below", a.below).put("any", a.any).put("page", JSONArray(a.page.toList())).put("on", a.on)
            }))
        }))
        .put("leftOut", JSONArray(leftOut.map { JSONObject(it) }))
        .put("finish", JSONArray(finish.toList())).put("timesAlone", timesAlone).put("borrowed", borrowed).put("person", person).put("aiHelp", aiHelp).put("guidedTurns", guidedTurns).toString()

    companion object {
        fun fromJson(text: String): Lesson {
            val o = JSONObject(text)
            return Lesson(
                o.getString("id"), o.getString("app"), o.getString("appName"), words(o.getJSONObject("goal")), words(o.getJSONObject("success")),
                o.getJSONArray("steps").objects().map { s ->
                    Step(words(s.getJSONObject("say")), words(s.getJSONObject("why")), s.getJSONArray("actions").objects().map { a ->
                        Action(a.getBoolean("types"), target(a), a.optJSONArray("after")?.strings().orEmpty().toSet(), a.optBoolean("below"), a.optJSONObject("tab")?.let(::target), a.optBoolean("any"), a.optJSONArray("page")?.strings().orEmpty().toSet(), if (a.has("on")) a.getBoolean("on") else null)
                    })
                },
                o.getJSONArray("leftOut").objects().map(::words), o.getJSONArray("finish").strings().toSet(), o.optInt("timesAlone"), o.optBoolean("borrowed"), o.optString("person").ifEmpty { null },
                if (o.has("aiHelp")) o.getBoolean("aiHelp") else null, if (o.has("guidedTurns")) o.getInt("guidedTurns") else null,
            )
        }
    }
}

fun words(o: JSONObject): Words = o.keys().asSequence().associateWith { o.getString(it) }
fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }
fun JSONArray.strings(): List<String> = List(length()) { getString(it) }

fun Words.inLanguage(language: String) = this[language] ?: this["en"] ?: values.firstOrNull().orEmpty()

private fun Target.toJson() = JSONObject().put("label", label).put("id", id).put("role", role.name).put("nth", nth).put("symbol", symbol).put("forAi", forAi)
private fun target(o: JSONObject) = Target(o.getString("label"), o.getString("id"), Role.valueOf(o.getString("role")), o.getInt("nth"), o.optBoolean("symbol"), o.optString("forAi", o.getString("label")))
