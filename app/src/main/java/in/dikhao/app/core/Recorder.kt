package `in`.dikhao.app.core

import org.json.JSONArray
import org.json.JSONObject

sealed interface Event {
    data class Tap(val target: Target) : Event
    data class Type(val target: Target) : Event
    /** The screen changed, but Android did not say what was pressed. The AI works it out from the screens around it. */
    data object Missed : Event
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
        val old = (last as? Event.Seen)?.screen
        // Apps scroll by themselves too, so something of the page must still be there for this to be a scroll.
        val scrolled = old != null && scrolledAt >= 0 && last.at <= scrolledAt && old.title == screen.title && (old.labels intersect screen.labels).isNotEmpty() && (likeness(pageOf(old), screen) ?: 1.0) >= 0.2
        // Quite another page than the one that opened last. That one is compared, not the last frame, because a page can slide over bit by bit.
        // Its fixed buttons decide when there are any, since they stay while a list is scrolled.
        val began = began
        val another = old != null && began != null && (likeness(pageOf(began, rows = false), pageOf(screen, rows = false))
            ?: if (scrolled) 1.0 else likeness(pageOf(began), screen) ?: 1.0) < 0.3
        // A small menu over the page. Someone opened it.
        val menu = old != null && !another && screen.controls.size in 2..6 && old.controls.size >= screen.controls.size * 2 && screen.controls.count { it.role == Role.ITEM } >= 2
        val opened = (another && !lingers(began!!) || menu) && old!!.controls.size >= 3 && now - pageSince >= 500
        when {
            before == null -> events += Event.Seen(screen, now)
            opened -> { events += Event.Missed; events += Event.Seen(screen, now) }
            last is Event.Seen && (last.screen.shape == screen.shape || now - last.at < 700 && last.screen.controls.size <= screen.controls.size) -> events[events.lastIndex] = last.copy(screen = screen)
            last is Event.Seen && now - last.at >= 1000 && !scrolled && changedByAPress(last.screen, screen) -> { events += Event.Missed; events += Event.Seen(screen, now) }
            before.shape != screen.shape || (last !is Event.Seen && before.texts != screen.texts) -> events += Event.Seen(screen, now)
        }
        if (another || menu || began == null || last !is Event.Seen && events.last() is Event.Seen) { this.began = screen; pageSince = now }
    }

    /** The present page as it was when it opened, and when that was, however often it has been redrawn since. */
    private var began: Screen? = null
    private var pageSince = 0L

    /** The page from before the last press can stay for a moment. Leaving it is that press, not another one. */
    private fun lingers(old: Screen): Boolean {
        val press = events.indexOfLast { it !is Event.Seen }
        val from = events.take(press.coerceAtLeast(0)).filterIsInstance<Event.Seen>().lastOrNull()?.screen ?: return false
        return (likeness(pageOf(from), old) ?: 0.0) >= 0.7
    }

    /** Where the present page starts in the list, if nothing was reported between the page before it and this one. */
    private fun startOfPage(): Int {
        val now = began ?: return -1
        var i = events.size
        while (i > 0 && (events[i - 1] as? Event.Seen)?.let { (likeness(pageOf(it.screen), now) ?: 1.0) >= 0.3 } == true) i--
        return i
    }

    /** Pop-ups close and pickers move on without always reporting the press. A page that is only still loading does not count. */
    private fun changedByAPress(old: Screen, new: Screen): Boolean =
        old.controls.size >= 3 && !new.labels.containsAll(old.labels) && (alike(old.labels, new.labels) < 0.8 || old.chosen != new.chosen)

    private var scrolledAt = -1L
    fun onScroll(now: Long) { scrolledAt = now }

    fun onTap(target: Target, now: Long = Long.MAX_VALUE) {
        if (isFull) return
        // Some pages open before Android reports the press that opened them. Then it belongs before the page, not after it: otherwise the
        // next page would seem to be its result, and whatever really opened that one would be lost.
        val start = startOfPage()
        val seen = events.lastOrNull() as? Event.Seen
        val from = events.take(start.coerceAtLeast(0)).filterIsInstance<Event.Seen>().lastOrNull()?.screen
        val chosenNow = seen != null && from != null && target.find(seen.screen)?.on == true && target.find(from)?.on == false
        val late = seen != null && from != null && (now - pageSince < 700 || chosenNow && now - pageSince < 5000)
        when {
            late && events[start - 1] is Event.Missed -> events[start - 1] = Event.Tap(target)
            late && events[start - 1] is Event.Seen && target.find(from!!) != null -> events.add(start, Event.Tap(target))
            else -> events += Event.Tap(target)
        }
    }

    fun onType(target: Target) {
        // Typing a word sends an event per letter. Keep one.
        val last = events.lastOrNull { it !is Event.Seen }
        // Number buttons and the box they fill both report typing. The box is the one to point at later.
        if (last is Event.Type && target.label == SOME_NUMBER) return
        if (last is Event.Type && last.target.label == SOME_NUMBER) { events[events.lastIndexOf(last)] = Event.Type(target); return }
        if (!isFull && !(last is Event.Type && last.target.copy(nth = 0) == target.copy(nth = 0))) events += Event.Type(target)
    }

    companion object { const val SOME_NUMBER = "number" }

    /** Exactly what the AI will receive. */
    fun request(languages: List<String>): JSONObject = JSONObject()
        .put("v", 1).put("app", appName).put("locales", JSONArray(languages))
        .put("events", JSONArray(events.indices.map { i ->
            val e = settled(i)
            val o = JSONObject().put("id", "E${i + 1}")
            when (e) {
                is Event.Tap -> o.put("kind", "tap").put("label", e.target.forAi).put("role", e.target.role.wire).put("symbol", e.target.symbol)
                    .also { if (Vocabulary.HIDDEN in e.target.forAi) it.put("choice", if (who(i) != null) "person" else "own") }
                is Event.Type -> o.put("kind", "type").put("label", e.target.forAi)
                is Event.Missed -> o.put("kind", "missed")
                is Event.Seen -> o.put("kind", "screen").put("title", e.screen.titleForAi)
                    .put("buttons", JSONArray(e.screen.controls.map { it.forAi }.distinct().take(40))).put("on", JSONArray(e.screen.chosen.take(12).toList()))
                    .put("texts", JSONArray(e.screen.textsForAi.take(12)))
            }
        }))

    /**
     * The screen that shows the task is done. The old screen can linger for a moment after the last tap,
     * and a tip can cover the result soon after it appears, so neither of those counts if there is a better one.
     */
    private fun result(last: Int): Screen? {
        val after = events.drop(last + 1).filterIsInstance<Event.Seen>().map { it.screen }
        val before = events.take(last.coerceAtLeast(0)).filterIsInstance<Event.Seen>().lastOrNull()?.screen?.labels.orEmpty()
        return after.lastOrNull { s -> s.controls.size >= 3 && s.controls.count { it.forAi in before } < s.controls.size * 0.7 }
            ?: after.maxByOrNull { it.controls.size }
    }

    sealed interface Draft {
        data class Ready(val lesson: Lesson) : Draft
        data class Question(val ask: Words) : Draft
    }

    private fun before(i: Int) = events.take(i).filterIsInstance<Event.Seen>().lastOrNull()?.screen

    /**
     * The person or group that was chosen, when that is certain: a name in the row is the heading of the next page. The row may also show a
     * message or a time, and the press may not have been reported at all. It must be certain, because several hidden names look alike to
     * the AI, and guessing could send something to the wrong person.
     */
    private fun who(i: Int): Target? {
        val screen = before(i) ?: return null
        val e = events[i]
        val rows = when {
            e is Event.Tap && Vocabulary.HIDDEN in e.target.forAi -> listOf(e.target.find(screen) ?: Control(e.target.label, e.target.id, e.target.role, forAi = e.target.forAi))
            e is Event.Missed -> screen.controls.filter { Vocabulary.HIDDEN in it.forAi }
            else -> return null
        }
        val next = events.drop(i + 1).takeWhile { it is Event.Seen || it is Event.Missed }.filterIsInstance<Event.Seen>().map { it.screen }
        val (row, name) = rows.mapNotNull { c -> c.names().firstOrNull { n -> next.any { it.isHeadedBy(n) && it.isOnlyFor(n) != false } }?.let { c to it } }.distinctBy { it.second }.singleOrNull() ?: return null
        return Target(name, row.id, row.role, forAi = Vocabulary.HIDDEN)
    }

    /** One of a list was opened, but the phone did not say which. The page that came next has a private heading, as a chat or an album has. */
    private fun choseFromList(i: Int): Boolean {
        val screen = before(i) ?: return false
        val next = events.drop(i + 1).takeWhile { it is Event.Seen }.filterIsInstance<Event.Seen>().firstOrNull { it.screen.controls.size >= 3 }?.screen ?: return false
        // The heading may be a button of its own, as in most chat apps.
        val someones = Vocabulary.HIDDEN in next.titleForAi || next.controls.any { it.role != Role.ITEM && Vocabulary.HIDDEN in it.forAi && it.bottom <= next.height * 0.2 }
        return screen.controls.count { Vocabulary.HIDDEN in it.forAi && it.top > screen.height * 0.1 } >= 3 && someones && (likeness(pageOf(screen), next) ?: 1.0) < 0.5
    }

    private fun settled(i: Int): Event {
        val e = events[i]
        who(i)?.let { return Event.Tap(it) }
        return if (e is Event.Missed && choseFromList(i)) Event.Tap(Target(Vocabulary.HIDDEN, "", Role.ITEM)) else e
    }

    private fun tap(target: Target, i: Int): Action {
        val next = events.drop(i + 1).takeWhile { it is Event.Seen }.filterIsInstance<Event.Seen>().map { it.screen }
        val earlier = events.take(i).takeLastWhile { it is Event.Seen }.filterIsInstance<Event.Seen>().map { it.screen }
        val before = earlier.lastOrNull()?.labels.orEmpty()
        val after = next.firstOrNull { it.controls.size >= 3 && alike(it.labels, before) < 0.8 }?.labels.orEmpty()
        val first = earlier.firstOrNull { it.controls.size >= 3 }
        val page = pageAt(i)
        if (Vocabulary.HIDDEN in target.forAi && who(i) == null) return Action(false, target, any = true, page = page)
        return Action(false, target, after, below = first?.canScroll == true && target.find(first) == null && target.find(earlier.last()) != null, tab = tabBefore(i).takeIf { target.role != Role.TAB }, page = page)
    }

    /** All of the page the teacher saw before this, also what was scrolled past. */
    private fun pageAt(i: Int): Set<String> = events.take(i).takeLastWhile { it is Event.Seen }.filterIsInstance<Event.Seen>().ifEmpty { events.take(i).filterIsInstance<Event.Seen>().takeLast(1) }
        .flatMap { pageOf(it.screen) }.toSet()

    private fun tabBefore(i: Int): Target? {
        val screen = events.take(i).filterIsInstance<Event.Seen>().lastOrNull()?.screen ?: return null
        return screen.controls.singleOrNull { it.role == Role.TAB && it.on }?.let { Target.of(it, screen) }
    }

    /** Joins the AI's words to the buttons recorded on this phone. Returns null if it refers to anything that did not happen. */
    fun lessonFrom(answer: JSONObject, id: String): Draft? {
        if (answer.getString("status") != "ready") return Draft.Question(words(answer.getJSONObject("question")))
        val pressed = answer.optJSONArray("pressed")?.objects().orEmpty().associate { it.getString("id") to it.getString("label") }
        val steps = answer.getJSONArray("steps").objects().map { s ->
            val actions = s.getJSONArray("events").strings().map { eventId ->
                val i = (eventId.drop(1).toIntOrNull() ?: 0) - 1
                when (val e = events.getOrNull(i)?.let { settled(i) }) {
                    is Event.Tap -> tap(e.target, i)
                    is Event.Missed -> {
                        val before = events.take(i).filterIsInstance<Event.Seen>().last().screen
                        val control = before.controls.lastOrNull { it.forAi == pressed[eventId] } ?: return null
                        tap(Target.of(control, before), i)
                    }
                    is Event.Type -> Action(true, e.target, tab = tabBefore(i), page = pageAt(i))
                    else -> return null
                }
            }
            // Touching a field and typing in it is one action for the learner.
            val joined = actions.filterIndexed { i, a -> !(a.target.role == Role.FIELD && !a.types && actions.getOrNull(i + 1)?.let { it.types && it.target.label == a.target.label } == true) }
            val name = joined.singleOrNull()?.target?.takeIf { t -> !joined[0].any && Vocabulary.HIDDEN in t.forAi }?.label
            // The AI never learns the name, so the phone puts it in.
            val say = if (name == null) words(s.getJSONObject("say")) else mapOf("hi" to "'$name' को चुनिए।", "en" to "Choose '$name'.")
            Step(say, words(s.getJSONObject("why")), joined)
        }
        val person = steps.flatMap { it.actions }.lastOrNull { !it.any && !it.types && Vocabulary.HIDDEN in it.target.forAi }?.target?.label
        val lastTaught = answer.getJSONArray("steps").objects().flatMap { it.getJSONArray("events").strings() }.maxOfOrNull { it.drop(1).toIntOrNull() ?: 0 } ?: 0
        val end = result(lastTaught - 1)
        if (steps.isEmpty() || steps.any { it.actions.isEmpty() } || end == null) return null
        return Draft.Ready(Lesson(
            id, app, appName, words(answer.getJSONObject("goal")), words(answer.getJSONObject("success")), steps,
            answer.getJSONArray("ignored").objects().map { words(it.getJSONObject("reason")) }, end.labels, person = person,
        ))
    }
}
