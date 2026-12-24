package `in`.dikhao.app.core

import org.json.JSONArray
import org.json.JSONObject

sealed interface Event {
    data class Tap(val target: Target) : Event
    data class Type(val target: Target) : Event
    data class Seen(val screen: Screen, val at: Long) : Event
}

/** Turns one demonstration into a short, ordered list. It notes that something was typed, never what. */
class Recorder(private val app: String, private val appName: String) {
    private val events = mutableListOf<Event>()
    val actions: Int get() = events.count { it !is Event.Seen }
    val isFull: Boolean get() = events.size >= 76

    fun onScreen(screen: Screen, now: Long) {
        if (isFull) return
        val last = events.lastOrNull()
        val before = events.filterIsInstance<Event.Seen>().lastOrNull()?.screen
        when {
            before == null -> events += Event.Seen(screen, now)
            last is Event.Seen && (last.screen.shape == screen.shape || now - last.at < 700 && last.screen.controls.size <= screen.controls.size) -> events[events.lastIndex] = last.copy(screen = screen)
            before.shape != screen.shape || (last !is Event.Seen && before.texts != screen.texts) -> events += Event.Seen(screen, now)
        }
    }

    fun onTap(target: Target) { if (!isFull) events += Event.Tap(target) }

    fun onType(target: Target) {
        // Typing a word sends an event per letter. Keep one.
        val last = events.lastOrNull { it !is Event.Seen }
        if (!isFull && !(last is Event.Type && last.target.copy(nth = 0) == target.copy(nth = 0))) events += Event.Type(target)
    }

    /** Exactly what the AI will receive. */
    fun request(languages: List<String>): JSONObject = JSONObject()
        .put("v", 1).put("app", appName).put("locales", JSONArray(languages))
        .put("events", JSONArray(events.mapIndexed { i, e ->
            val o = JSONObject().put("id", "E${i + 1}")
            when (e) {
                is Event.Tap -> o.put("kind", "tap").put("label", e.target.label).put("role", e.target.role.wire).put("symbol", e.target.symbol)
                is Event.Type -> o.put("kind", "type").put("label", e.target.label)
                is Event.Seen -> o.put("kind", "screen").put("title", e.screen.title)
                    .put("buttons", JSONArray(e.screen.controls.map { it.label }.distinct().take(25)))
                    .put("texts", JSONArray(e.screen.texts.take(12)))
            }
        }))

    /**
     * The screen that shows the task is done. The old screen can linger for a moment after the last tap,
     * and a tip can cover the result soon after it appears, so neither of those counts if there is a better one.
     */
    private fun result(): Screen? {
        val last = events.indexOfLast { it !is Event.Seen }
        val after = events.drop(last + 1).filterIsInstance<Event.Seen>().map { it.screen }
        val before = events.take(last.coerceAtLeast(0)).filterIsInstance<Event.Seen>().lastOrNull()?.screen?.controls?.map { it.label }?.toSet().orEmpty()
        return after.lastOrNull { s -> s.controls.size >= 3 && s.controls.count { it.label in before } < s.controls.size * 0.7 }
            ?: after.maxByOrNull { it.controls.size }
    }

    sealed interface Draft {
        data class Ready(val lesson: Lesson) : Draft
        data class Question(val ask: Words) : Draft
    }

    /** Joins the AI's words to the buttons recorded on this phone. Returns null if it refers to anything that did not happen. */
    fun lessonFrom(answer: JSONObject, id: String): Draft? {
        if (answer.getString("status") != "ready") return Draft.Question(words(answer.getJSONObject("question")))
        val steps = answer.getJSONArray("steps").objects().map { s ->
            val actions = s.getJSONArray("events").strings().map { eventId ->
                when (val e = events.getOrNull((eventId.drop(1).toIntOrNull() ?: 0) - 1)) {
                    is Event.Tap -> Action(false, e.target)
                    is Event.Type -> Action(true, e.target)
                    else -> return null
                }
            }
            // Touching a field and typing in it is one action for the learner.
            val joined = actions.filterIndexed { i, a -> !(a.target.role == Role.FIELD && !a.types && actions.getOrNull(i + 1)?.let { it.types && it.target.label == a.target.label } == true) }
            Step(words(s.getJSONObject("say")), words(s.getJSONObject("why")), joined)
        }
        val end = result()
        if (steps.isEmpty() || steps.any { it.actions.isEmpty() } || end == null) return null
        return Draft.Ready(Lesson(
            id, app, appName, words(answer.getJSONObject("goal")), words(answer.getJSONObject("success")), steps,
            answer.getJSONArray("ignored").objects().map { words(it.getJSONObject("reason")) }, end.controls.map { it.label }.toSet(),
        ))
    }
}
