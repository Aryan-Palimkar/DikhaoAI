package `in`.dikhao.app.core

import org.json.JSONArray
import org.json.JSONObject

/** What to show the learner now. */
sealed interface Cue {
    /** Circle [control] and say [say]. [step] is null when the way back came from the AI. */
    data class Point(val control: Control, val say: String, val step: Int?) : Cue
    data class Say(val say: String, val goBack: Boolean = false, val scroll: Boolean = false) : Cue
    data object Scroll : Cue
    data object Wait : Cue
    /** She has left the path and the AI should look at the screen. */
    data object AskAi : Cue
    data object Done : Cue
    data object Lost : Cue
}

/**
 * Follows a learner through a lesson. Expected screens are recognised here, at once and offline.
 * Anything unexpected is handed to the AI. No Android code, so all of it can be tested.
 */
class Guide(val lesson: Lesson, private val language: String) {
    private class Place(val step: Int, val action: Action)
    private class WayBack(val target: Target?, val say: String, val goBack: Boolean, val resume: Int?, val from: String, val scroll: Boolean = false) { var since = 0L }

    private val path = lesson.steps.flatMapIndexed { i, s -> s.actions.map { Place(i, it) } }
    private var at = 0
    private var astray = false
    private var asking = false
    private var wayBack: WayBack? = null
    private var missingSince: Long? = null
    private var typedAt: Long? = null
    private var movedAt = 0L
    private var rescuesInARow = 0
    private val recent = ArrayDeque<String>()
    /** Taught actions she really did this time. A result left over from yesterday must not count as success. */
    private val done = mutableSetOf<Int>()
    private val didMost get() = done.size * 2 >= path.size
    var wrongTurns = 0; private set
    var finished = false; private set

    fun onTap(target: Target, now: Long) {
        recent.addLast(target.label); if (recent.size > 6) recent.removeFirst()
        movedAt = now
        missingSince = null
        if (path.getOrNull(at)?.action?.target?.sameAs(target) == true) done += at
        val way = wayBack
        if (way != null) {
            if (way.target != null && way.target.sameAs(target)) return resume(way.resume, target)
            if (way.target != null && target.role == Role.FIELD) return
            wayBack = null
        }
        val here = path.getOrNull(at) ?: return
        if (here.action.target.sameAs(target)) {
            astray = false
            if (!here.action.types) forward()
        } else if (!(here.action.types && target.role == Role.KEY)) {
            leavePath()
        }
    }

    fun onType(target: Target, now: Long) {
        movedAt = now
        typedAt = now
        // Typing in another taught field is fine. Its own step will find it already filled.
        if (wayBack?.target?.sameAs(target) == true) resume(wayBack!!.resume, target)
        path.forEachIndexed { i, p -> if (p.action.types && p.action.target.sameAs(target)) { done += i; astray = false } }
    }

    fun look(screen: Screen, now: Long): Cue {
        if (finished) return Cue.Done
        // Checked before anything else, because a tip or a list can cover the result a moment later.
        if (at >= path.size && didMost && looksFinished(screen)) { finished = true; return Cue.Done }
        if (asking) return Cue.Wait
        wayBack?.let { way ->
            if (way.since == 0L) way.since = now
            if (way.scroll) {
                val there = lesson.steps[way.resume ?: path[minOf(at, path.lastIndex)].step].actions.any { it.target.find(screen) != null }
                if (!there && now - way.since < SCROLLING) return Cue.Say(way.say, scroll = true)
                resume(way.resume, null)
            } else if (way.target == null) {
                if (screen.shape == way.from) return Cue.Say(way.say, way.goBack)
                resume(way.resume, null)
            } else {
                way.target.find(screen)?.let { return Cue.Point(it, way.say, null) }
                resume(way.resume, null)
            }
        }
        if (now - movedAt < SETTLE) return Cue.Wait
        if (astray) return askAi()

        while (at < path.size) {
            val action = path[at].action
            val control = action.target.find(screen) ?: break
            val done = if (action.types) control.filled && now - (typedAt ?: 0) > TYPING_PAUSE else control.role == Role.TAB && control.on
            if (!done) break
            forward()
        }

        if (at >= path.size) return waitThenAsk(now)
        val place = path[at]
        val control = place.action.target.find(screen)
        if (control != null) {
            missingSince = null
            rescuesInARow = 0
            return Cue.Point(control, lesson.steps[place.step].say.inLanguage(language), place.step)
        }
        // Another taught button is here, so this is the right screen and the one she needs is further down.
        val rightScreen = path.any { it !== place && it.action.target.find(screen) != null }
        val missing = now - (missingSince ?: now)
        if (screen.canScroll && rightScreen && missing >= PATIENCE && missing < SCROLLING) return Cue.Scroll
        return waitThenAsk(now)
    }

    /** What the AI needs to find the way back. Call only after [Cue.AskAi]. */
    fun request(screen: Screen): JSONObject {
        asking = true
        return JSONObject()
            .put("v", 1).put("app", lesson.appName).put("locale", language).put("goal", lesson.goal.inLanguage(language))
            .put("steps", JSONArray(lesson.steps.map { s -> JSONObject().put("say", s.say.inLanguage(language)).put("controls", JSONArray(s.actions.map { it.target.label })) }))
            .put("current", (path.getOrNull(at)?.step ?: lesson.steps.lastIndex) + 1)
            .put("practised", didMost).put("oldResult", !didMost && looksFinished(screen)).put("recent", JSONArray(recent.toList()))
            .put("screen", JSONObject().put("title", screen.title).put("canScroll", screen.canScroll).put("texts", JSONArray(screen.texts.take(15))).put("controls", JSONArray(screen.controls.take(60).map {
                JSONObject().put("label", it.label).put("role", it.role.wire).put("on", it.on).put("filled", it.filled).put("symbol", it.symbol)
            })))
    }

    /** Uses the AI's answer only if it still fits what is on the screen [now]. [asked] is the screen it was asked about. */
    fun onAnswer(answer: JSONObject?, asked: Screen, now: Screen) {
        asking = false
        if (asked.shape != now.shape) { astray = false; missingSince = null; return }
        if (answer == null) return offline(now)
        val say = answer.getString("say")
        // Closing a pop-up changes nothing she has already done, so carry on from the same place.
        val resume = if (answer.getString("what") == "popup") null else answer.getInt("resume") - 1
        val control = asked.controls.getOrNull(answer.getInt("control") - 1)
        when {
            // The AI alone may not declare success. Every step must be done, or the screen must look like the end of the demonstration.
            answer.getString("what") == "finished" && didMost && (at >= path.size || looksFinished(now)) -> finished = true
            answer.getString("do") in listOf("tap", "type") && control != null -> wayBack = WayBack(Target.of(control, asked), say, false, resume, now.shape)
            answer.getString("do") == "go_back" -> wayBack = WayBack(null, say, true, resume, now.shape)
            answer.getString("do") == "scroll" && now.canScroll -> wayBack = WayBack(null, say, false, resume, now.shape, scroll = true)
            else -> offline(now)
        }
        astray = false
    }

    /** Without the AI, return to the latest taught button that can be seen. */
    private fun offline(screen: Screen) {
        astray = false
        val back = (minOf(at, path.lastIndex) downTo 0).firstOrNull { path[it].action.target.find(screen) != null }
        wayBack = if (back == null) WayBack(null, "", true, path[minOf(at, path.lastIndex)].step, screen.shape)
        else path[back].let { WayBack(it.action.target, lesson.steps[it.step].say.inLanguage(language), false, it.step, screen.shape) }
    }

    private fun resume(step: Int?, tapped: Target?) {
        wayBack = null
        astray = false
        missingSince = null
        if (step == null) return
        at = path.indexOfFirst { it.step == step }.coerceAtLeast(0)
        if (tapped != null && !path[at].action.types && path[at].action.target.sameAs(tapped)) forward()
    }

    private fun forward() { at++; missingSince = null }

    private fun leavePath() {
        if (!astray) wrongTurns++
        astray = true
    }

    private fun waitThenAsk(now: Long): Cue {
        val since = missingSince ?: now.also { missingSince = it }
        return if (now - since < PATIENCE) Cue.Wait else askAi()
    }

    private fun askAi(): Cue = if (++rescuesInARow > 6) Cue.Lost else Cue.AskAi

    private fun looksFinished(screen: Screen): Boolean {
        val now = screen.controls.map { it.label }.toSet()
        return lesson.finish.isNotEmpty() && lesson.finish.count { it in now } >= lesson.finish.size * 0.7
    }

    private fun Target.sameAs(other: Target) = if (label == Target.NO_NAME) id == other.id else label.equals(other.label, true) && (id.isEmpty() || other.id.isEmpty() || id == other.id)

    private companion object {
        const val SETTLE = 350L
        const val PATIENCE = 1200L
        const val TYPING_PAUSE = 1800L
        const val SCROLLING = 10_000L
    }
}
