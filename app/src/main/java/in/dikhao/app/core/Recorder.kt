package `in`.dikhao.app.core

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

sealed interface Event {
    data class Tap(val target: Target) : Event
    data class Type(val target: Target) : Event
    /**
     * Something was pressed, but it is not known what. [at] is when the screen was touched, or -1 on a phone that does not tell, where the
     * press was only noticed because the screen changed. [back] means that she went back. [place] is known on newer phones.
     */
    data class Missed(val at: Long = -1, val slid: Boolean = false, val back: Boolean = false, val place: Place? = null) : Event { val open get() = at >= 0 && !back }
    data class Seen(val screen: Screen, val at: Long) : Event
}

/** Where the screen was touched: on this button, or on none. At the [edge] it can also be the swipe that goes back. */
data class Place(val on: Control?, val edge: Boolean = false)

/**
 * Turns one demonstration into a short, ordered list. It notes that something was typed, never what.
 *
 * Apps do not report every press, and report some late. But Android tells of every touch, and newer phones also where it was. So each touch is one
 * press, kept in its order. Its button is the one that was touched, or, without a place, the one the app reports. What is left open at the end is
 * asked, never guessed: see [unsure].
 */
class Recorder(private val app: String, private val appName: String) {
    private val events = mutableListOf<Event>()
    val actions: Int get() = events.count { it !is Event.Seen }

    private fun numberField(screen: Screen?): Target =
        screen?.controls?.firstOrNull { it.role == Role.FIELD }?.let { Target.of(it, screen) }
            ?: Target(SOME_NUMBER, "", Role.FIELD)

    // Clock keeps the keypad in place as digits change. A running countdown alone is not a new action.
    private fun unchanged(a: Screen, b: Screen) = a.shape == b.shape && a.timerEntry == b.timerEntry
    /** This phone tells of touches, so nothing has to be concluded from a changing screen. */
    private var feels = false
    private var touchedAt = 0L
    /** How well the page kept hold of itself since the touch. While a list is scrolled, each look still shows some of the one before. */
    private var flow = 1.0
    private var lastLook: Screen? = null
    /** Where the touched button should be by now if it moved along with the list, and whether it did. */
    private var carried = 0
    private var rolled = false
    private var scrolling = false

    /** The screen was touched. [onScreen] must have been given the page as it was just then. */
    fun onTouch(now: Long, place: Place? = null) {
        if (isFull) return
        // Until now nobody had touched anything, so whatever changed did so by itself.
        if (!feels) { feels = true; events.removeAll { it is Event.Missed }; shorten() }
        judge()
        // Some dial pads never emit CLICKED. A coordinate alone must never reveal which key was pressed.
        val on = place?.on
        if (on != null && Private.privateKey(lastLook?.app ?: app, on.role)) {
            onType(numberField(lastLook))
            return
        }
        events += Event.Missed(now, place = place)
        touchedAt = now; flow = 1.0; carried = place?.on?.top ?: 0; rolled = false; scrolling = false
    }

    /** How each touch was understood, for finding faults. Holds only names that the AI may see. */
    val notes = mutableListOf<String>()
    private fun note(text: String) { if (notes.size < 200) notes += text }

    /** Call when the demonstration is over, before anything else is asked of it. */
    fun close() = judge()

    /** Drops the last touch if it did nothing, only scrolled, or only opened or closed the keyboard. Otherwise it was a press, on the button in that place. */
    private fun judge() {
        val i = events.indexOfLast { it !is Event.Seen }
        val touch = (events.getOrNull(i) as? Event.Missed)?.takeIf { it.open } ?: return
        val from = before(i)
        val to = (events.last() as? Event.Seen)?.screen
        val alike = if (from == null || to == null) 0.0 else likeness(pageOf(from), to) ?: alike(from.labels, to.labels)
        val nothing = from == null || to == null || unchanged(from, to)
        // A list also reports scrolling when it only opens. In a real scroll the buttons around the list stay, or each look still shows some of the last.
        val around = if (from == null || to == null) null else likeness(pageOf(from, rows = false), pageOf(to, rows = false))
        // A button that stands outside any list, under the finger, was pressed unless it moved away with a scroll. How far the next page had opened
        // by the next touch must make no difference, or a quick teacher gets another lesson than a slow one.
        val button = touch.place?.on?.takeIf { it.role == Role.BUTTON || it.role == Role.TAB || it.role == Role.SWITCH }
        // Pressed twice because nothing seemed to happen at first.
        val again = button != null && from != null && (events.getOrNull(i - 1) as? Event.Tap)?.target == Target.of(button, from)
        val drop = when {
            from == null || again -> true
            to != null && from.keyboard != to.keyboard && alike >= 0.5 -> true
            // Kept even if nothing was seen to change: the next touch may have come before the next look.
            button != null -> scrolling && rolled
            to == null -> true
            else -> nothing || scrolling && rolled || touch.slid && (around?.let { it >= 0.6 } ?: (flow >= 0.3))
        }
        note("${touch.place?.on?.let { "${it.forAi} ${it.role} ${it.id}" } ?: if (touch.place == null) "no place" else "nothing there"}: ${if (drop) "dropped" else "kept"} same=$nothing slid=${touch.slid} rolled=$rolled around=$around keyboard=${from?.keyboard}>${to?.keyboard}")
        if (drop) { events.removeAt(i); shorten(); return }
        val place = touch.place ?: return
        val returned = to != null && pageBefore(i, from!!)?.let { (likeness(pageOf(it), to) ?: 0.0) >= 0.8 } == true
        if (returned && (place.edge || place.on == null)) events[i] = touch.copy(back = true)
        else if (place.on != null) events[i] = Event.Tap(Target.of(place.on, from!!))
        // Nothing can be pressed there, so the page changed by itself.
        else { events.removeAt(i); shorten() }
    }

    /** A finger that moves a list takes the button under it along. Something that was pressed stays, or is gone although it should still be in sight. */
    private fun roll(from: Screen, to: Screen) {
        val on = (events.lastOrNull { it !is Event.Seen } as? Event.Missed)?.takeIf { it.open }?.place?.on ?: return
        val by = movedBy(from, to) ?: return
        val there = to.controls.filter { it.label == on.label && it.id == on.id && it.role == on.role }.minByOrNull { abs(it.top - carried - by) }
        // Positions read while the list is moving do not fit together exactly, so the direction is enough.
        if (there != null) { if (abs(there.top - carried) > 12 && (there.top > carried) == (by > 0)) rolled = true; carried = there.top }
        else { carried += by; if (if (by < 0) carried + on.bottom - on.top <= to.height * 0.15 else carried >= to.height * 0.85) rolled = true }
    }

    /** The page that was open before the one she was on at [i]. */
    private fun pageBefore(i: Int, page: Screen) = events.take(i).filterIsInstance<Event.Seen>().map { it.screen }.lastOrNull { (likeness(pageOf(page), it) ?: 1.0) < 0.5 }

    /** Between two presses only the first and the last look at a page matter: where it began, and what was reached by scrolling. */
    private fun shorten() {
        var i = 1
        while (i < events.size - 1) if (events[i - 1] is Event.Seen && events[i] is Event.Seen && events[i + 1] is Event.Seen) events.removeAt(i) else i++
    }

    private fun before(i: Int) = events.take(i).filterIsInstance<Event.Seen>().lastOrNull()?.screen
    private fun after(i: Int) = events.drop(i + 1).takeWhile { it is Event.Seen || it is Event.Missed }.filterIsInstance<Event.Seen>().map { it.screen }

    /** A press whose button only the teacher can tell. [guess] fits what came next, and [back] means that the page before came back. */
    class Unsure(val i: Int, val number: Int, val page: Screen, val guess: Control?, val back: Boolean, val earlier: String?, val later: String?)

    /** The first press that is still open, or null when all are known. */
    fun unsure(): Unsure? {
        val i = events.indices.firstOrNull { (events[it] as? Event.Missed)?.open == true && who(it) == null } ?: return null
        val page = before(i) ?: return null
        val next = (events.getOrNull(i + 1) as? Event.Seen)?.let { events.drop(i + 1).takeWhile { e -> e is Event.Seen }.last() as Event.Seen }?.screen
        val guess = next?.let { likelyPress(page, it) }
        val previous = pageBefore(i, page)
        val back = guess == null && next != null && previous != null && (likeness(pageOf(previous), next) ?: 0.0) >= 0.8
        val presses = events.withIndex().filter { it.value !is Event.Seen }
        fun name(e: Event?) = ((e as? Event.Tap)?.target ?: (e as? Event.Type)?.target)?.label?.takeIf { it != Target.NO_NAME }
        val n = presses.indexOfFirst { it.index == i }
        return Unsure(i, n + 1, page, guess, back, name(presses.getOrNull(n - 1)?.value), name(presses.getOrNull(n + 1)?.value))
    }

    fun itWas(u: Unsure, pressed: Control) {
        events[u.i] = if (Private.privateKey(u.page.app, pressed.role)) Event.Type(numberField(u.page))
        else Event.Tap(Target.of(pressed, u.page))
    }
    fun wentBack(u: Unsure) { events[u.i] = (events[u.i] as Event.Missed).copy(back = true) }
    fun nothingPressed(u: Unsure) { events.removeAt(u.i); shorten() }
    val isFull: Boolean get() = events.size >= 76

    fun onScreen(screen: Screen, now: Long) {
        if (isFull) return
        lastLook?.let { roll(it, screen); flow = minOf(flow, likeness(pageOf(it), screen) ?: alike(it.labels, screen.labels)) }
        lastLook = screen
        if (feels) return follow(screen, now)
        val scrolled = scrolledAt >= 0 && events.lastOrNull().let {
            it is Event.Seen && it.at <= scrolledAt && (movedBy(it.screen, screen) != null ||
                it.screen.title == screen.title && (it.screen.labels intersect screen.labels).isNotEmpty())
        }
        val last = events.lastOrNull()
        val before = events.filterIsInstance<Event.Seen>().lastOrNull()?.screen
        when {
            before == null -> events += Event.Seen(screen, now)
            // A fast tab switch is meaningful even while the opening screen is still populating.
            last is Event.Seen && selectedTabChanged(before, screen) -> events += Event.Seen(screen, now)
            last is Event.Seen && (unchanged(last.screen, screen) || now - last.at < 700 && last.screen.controls.size <= screen.controls.size) -> events[events.lastIndex] = last.copy(screen = screen)
            last is Event.Seen && now - last.at >= 1000 && !scrolled && changedByAPress(last.screen, screen) -> { events += Event.Missed(); events += Event.Seen(screen, now) }
            !unchanged(before, screen) || (last !is Event.Seen && before.texts != screen.texts) -> events += Event.Seen(screen, now)
        }
    }

    /** The page as it began after a press, and as it is now. */
    private fun follow(screen: Screen, now: Long) {
        val last = events.lastOrNull()
        if (last is Event.Seen) {
            if (unchanged(last.screen, screen) || now - last.at < 700 || events.getOrNull(events.lastIndex - 1) is Event.Seen) events[events.lastIndex] = last.copy(screen = screen)
            else events += Event.Seen(screen, now)
            return
        }
        val from = before(events.size)
        if (from == null || !unchanged(from, screen) || last !is Event.Missed && from.texts != screen.texts) events += Event.Seen(screen, now)
    }

    /** Pop-ups close and pickers move on without always reporting the press. A page that is only still loading does not count. */
    private fun changedByAPress(old: Screen, new: Screen): Boolean =
        old.controls.size >= 3 && !new.labels.containsAll(old.labels) && (alike(old.labels, new.labels) < 0.8 || old.chosen != new.chosen)

    private fun selectedTabChanged(from: Screen, to: Screen): Boolean {
        val tab = to.controls.singleOrNull { it.role == Role.TAB && it.on } ?: return false
        return from.controls.any { it.role == Role.TAB && it.on } &&
            from.controls.any { it.role == Role.TAB && !it.on && it.label == tab.label }
    }

    private var scrolledAt = -1L
    fun onScroll(now: Long) {
        scrolledAt = now
        val i = events.indexOfLast { it !is Event.Seen }
        (events.getOrNull(i) as? Event.Missed)?.takeIf { it.open && now >= it.at }?.let { scrolling = true; if (now - it.at < 1500) events[i] = it.copy(slid = true) }
    }

    fun onTap(target: Target, now: Long = Long.MAX_VALUE) {
        if (isFull) return
        if (Private.privateKey(lastLook?.app ?: app, target.role)) return onType(numberField(lastLook))
        if (feels) {
            val touch = events.lastOrNull { it !is Event.Seen }
            // Where the finger was is surer than a report, which can be late and belong to an earlier press.
            if (touch is Event.Missed && touch.place?.on != null) return
            // The report of a press that is already known.
            if (now - touchedAt < 5000 && events.filter { it !is Event.Seen }.takeLast(2).any { it is Event.Tap && it.target.copy(nth = 0) == target.copy(nth = 0) }) return
            // The report belongs to a touch, however late it comes: to the last one made where this button was.
            val open = events.indices.filter { (events[it] as? Event.Missed)?.open == true }
            val i = open.lastOrNull { n -> before(n)?.let { target.find(it) } != null } ?: open.lastOrNull()
            if (i != null) {
                events[i] = Event.Tap(target)
                if (i == events.lastIndex) orderClick(target, now)
            }
            // One touch can be reported twice, by a row and by something inside it. Without any touch it came from a keyboard or another helper.
            else if (now - touchedAt >= 1000) events += Event.Tap(target)
            return
        }
        // Some screens open just before Android reports the press that opened them.
        val seen = events.lastOrNull() as? Event.Seen
        if (events.getOrNull(events.lastIndex - 1) is Event.Missed && seen != null && now - seen.at in -700..700) {
            events[events.lastIndex - 1] = Event.Tap(target)
        } else {
            events += Event.Tap(target)
            orderClick(target, now)
        }
    }

    /** A launch click may arrive after the page it opened. Reorder only with evidence
     * from both sides of the transition, never just because a second screen was read. */
    private fun orderClick(target: Target, now: Long) {
        val i = events.lastIndex
        val after = events.getOrNull(i - 1) as? Event.Seen ?: return
        val before = events.getOrNull(i - 2) as? Event.Seen ?: return
        if (now - after.at !in -700..700 || before.screen.app != after.screen.app) return
        val original = target.find(before.screen) ?: return
        val visible = target.find(after.screen)
        val selected = original.role == Role.TAB && !original.on && visible?.on == true
        if (!selected && (visible != null || now > after.at || scrolledAt >= before.at)) return
        events[i - 1] = Event.Tap(Target.of(original, before.screen))
        events[i] = after
    }

    fun onType(target: Target) {
        if (feels) {
            // That touch was on the keyboard, and the one before it was on the box itself.
            fun drop(when_: (Int) -> Boolean) { val i = events.indexOfLast { it !is Event.Seen }; if ((events.getOrNull(i) as? Event.Missed)?.open == true && when_(i)) { events.removeAt(i); shorten() } }
            drop { true }
            drop { i -> before(i)?.let { target.find(it) } != null }
        }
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
                is Event.Missed -> o.put("kind", "missed").also { if (e.back) it.put("back", true) }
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

    /**
     * The person or group that was chosen, when that is certain: a name in the row is the heading of the page that opened. The row may also show a
     * message or a time. It must be certain, because several hidden names look alike to the AI, and guessing could send something to the wrong person.
     */
    private fun who(i: Int): Target? {
        val screen = before(i) ?: return null
        val e = events[i]
        val rows = when {
            e is Event.Tap && Vocabulary.HIDDEN in e.target.forAi -> listOf(e.target.find(screen) ?: Control(e.target.label, e.target.id, e.target.role, forAi = e.target.forAi))
            e is Event.Missed && !e.back -> screen.controls.filter { it.role == Role.ITEM && Vocabulary.HIDDEN in it.forAi }
            else -> return null
        }
        val next = after(i)
        val (row, name) = rows.mapNotNull { c -> c.names().firstOrNull { n -> !screen.isHeadedBy(n) && next.any { it.isHeadedBy(n) && it.isOnlyFor(n) != false } }?.let { c to it } }
            .distinctBy { it.second }.singleOrNull() ?: return null
        return Target(name, row.id, row.role, forAi = Vocabulary.HIDDEN)
    }

    private fun settled(i: Int): Event = who(i)?.let { Event.Tap(it) } ?: events[i]

    private fun tap(target: Target, i: Int): Action {
        val next = events.drop(i + 1).takeWhile { it is Event.Seen }.filterIsInstance<Event.Seen>().map { it.screen }
        val earlier = events.take(i).takeLastWhile { it is Event.Seen }.filterIsInstance<Event.Seen>().map { it.screen }
        val before = earlier.lastOrNull()?.labels.orEmpty()
        val after = next.firstOrNull { it.controls.size >= 3 && alike(it.labels, before) < 0.8 }?.labels.orEmpty()
        val first = earlier.firstOrNull { it.controls.size >= 3 }
        val page = pageAt(i)
        if (Vocabulary.HIDDEN in target.forAi && who(i) == null) return Action(false, target, any = true, page = page)
        // Only when the page stayed, so that it is the press which turned it on or off.
        val was = earlier.lastOrNull()
        val on = was?.let { w -> next.lastOrNull { alike(it.labels, w.labels) >= 0.8 && target.find(it) != null }?.let { it.isOn(target.find(it)!!) to target.find(w)?.let(w::isOn) } }
            ?.takeIf { (now, then) -> target.role != Role.TAB && target.role != Role.KEY && then != null && now != then }?.first
        return Action(false, target, after, below = first?.canScroll == true && target.find(first) == null && target.find(earlier.last()) != null, tab = tabBefore(i).takeIf { target.role != Role.TAB }, page = page, on = on)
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
        val lesson = Lesson(
            id, app, appName, words(answer.getJSONObject("goal")), words(answer.getJSONObject("success")), steps,
            answer.getJSONArray("ignored").objects().map { words(it.getJSONObject("reason")) }, end.labels, person = person,
        )
        // A missing digit can turn two minutes into two seconds. Check the proposed path
        // against the keypad just before Start and the timer list immediately afterwards.
        if (app == ClockTimer.APP && events.any { it is Event.Tap && it.target.id.startsWith("timer_setup_digit_") }) {
            val shown = before(lastTaught - 1)?.timerEntry?.trimStart('0')
            val timer = ClockTimer.from(lesson)
            if (timer == null || shown != timer.digits ||
                after(lastTaught - 1).none { it.timerEntry == null && it.controls.any { c -> c.id == "play_pause" } }) {
                return Draft.Question(mapOf(
                    "en" to "I couldn’t verify the timer. Please show the full time again, press Start and wait for the countdown before ✓.",
                    "hi" to "टाइमर की पुष्टि नहीं हो सकी। फिर से पूरा समय डालें, शुरू करें और गिनती घटने के बाद ✓ दबाएँ।",
                ))
            }
        }
        return Draft.Ready(lesson)
    }
}
