package `in`.dikhao.app.core

import org.json.JSONArray
import org.json.JSONObject

typealias Words = Map<String, String>

data class Action(val types: Boolean, val target: Target)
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
) {
    fun toJson(): String = JSONObject()
        .put("v", 1).put("id", id).put("app", app).put("appName", appName)
        .put("goal", JSONObject(goal)).put("success", JSONObject(success))
        .put("steps", JSONArray(steps.map { s ->
            JSONObject().put("say", JSONObject(s.say)).put("why", JSONObject(s.why)).put("actions", JSONArray(s.actions.map { a ->
                JSONObject().put("types", a.types).put("label", a.target.label).put("id", a.target.id).put("role", a.target.role.name).put("nth", a.target.nth).put("symbol", a.target.symbol)
            }))
        }))
        .put("leftOut", JSONArray(leftOut.map { JSONObject(it) }))
        .put("finish", JSONArray(finish.toList())).put("timesAlone", timesAlone).toString()

    companion object {
        fun fromJson(text: String): Lesson {
            val o = JSONObject(text)
            return Lesson(
                o.getString("id"), o.getString("app"), o.getString("appName"), words(o.getJSONObject("goal")), words(o.getJSONObject("success")),
                o.getJSONArray("steps").objects().map { s ->
                    Step(words(s.getJSONObject("say")), words(s.getJSONObject("why")), s.getJSONArray("actions").objects().map { a ->
                        Action(a.getBoolean("types"), Target(a.getString("label"), a.getString("id"), Role.valueOf(a.getString("role")), a.getInt("nth"), a.optBoolean("symbol")))
                    })
                },
                o.getJSONArray("leftOut").objects().map(::words), o.getJSONArray("finish").strings().toSet(), o.optInt("timesAlone"),
            )
        }
    }
}

fun words(o: JSONObject): Words = o.keys().asSequence().associateWith { o.getString(it) }
fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }
fun JSONArray.strings(): List<String> = List(length()) { getString(it) }

fun Words.inLanguage(language: String) = this[language] ?: this["en"] ?: values.firstOrNull().orEmpty()
