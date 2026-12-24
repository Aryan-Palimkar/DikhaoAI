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
class Guide(
    taught: Lesson,
    language: String,
    /** Ways back that worked before, so the same wrong turn needs no waiting and no internet. */
    private val remembered: MutableMap<String, String> = mutableMapOf(),
) {
    private var language = language
    fun changeLanguage(to: String) {
        if (to == language) return
        interrupt()
        language = to
    }

    private class Place(val step: Int, val action: Action)
    private class WayBack(val target: Target?, val say: String, val goBack: Boolean, val resume: Int?, val from: String, val scroll: Boolean = false, val learnt: Pair<String, String>? = null) { var since = 0L }

    /** Changes as a lesson from another phone is matched to this one. */
    var lesson = taught; private set
    private var path = placesIn(taught)
    private fun placesIn(l: Lesson) = l.steps.flatMapIndexed { i, s -> s.actions.map { Place(i, it) } }
    private val fromElsewhere = taught.borrowed
    /** Steps whose button was seen on this phone, and steps this phone does not have. */
    private val matched = mutableSetOf<Int>()
    private val unneeded = mutableSetOf<Int>()
    private var tapsSince = 0
    private var at = 0
    private var astray = false
    private var asking: Screen? = null
    /** The last screen where the next taught button was in view. */
    private var home: Screen? = null
    private var homeStep = -1
    private var leftHome = false
    private var triedBack = false
    /** The last press was on a button of this lesson, so what it opened may well be the result. */
    private var taught = false
    private var steadyShape = ""
    private var steadySince = 0L
    private var lookedAt = 0L
    private var askedAt = 0L
    private var wayBack: WayBack? = null
    private var missingSince: Long? = null
    private var typedAt: Long? = null
    private var movedAt = 0L
    private var lastRole = Role.BUTTON
    private var rescuesInARow = 0
    private val recent = ArrayDeque<String>()
    /** Taught actions she really did this time. A result left over from yesterday must not count as success. */
    private val done = mutableSetOf<Int>()
    private val didMost get() = done.size * 2 >= path.size
    private val timer = ClockTimer.from(taught)
    private var detours = 0
    val wrongTurns get() = timer?.wrongTurns ?: detours
    var finished = false; private set
    /** Every step is done and only the result is left to check. */
    val isAtTheEnd get() = at >= path.size
    /** True while the phone's own quick answer is showing and the AI is still checking. */
    val isGuessing get() = asking != null && wayBack != null

    /** She has done nothing odd. The AI is only looking for this phone's version of the next button. */
    val isMatching get() = lesson.borrowed && tapsSince == 0

    fun isWaiting(asked: Screen) = asking === asked

    /** Where she has been in this run. */
    private val trail = Trail()
    /** The page as it was when the last button was last in view and free to press. [ready] means that nothing else was left to do. */
    private class LastPage(val page: Screen, val ready: Boolean) {
        /** Some other press was reported on it, such as Close, so leaving it was probably that. */
        var other = false
        /** The earlier page that came up instead, as its place in [trail]. */
        var back: Int? = null
        var since = 0L
        var changed = false
    }
    private var lastPage: LastPage? = null
    /** The last button is a switch or a choice, and it was seen the other way round in this run. */
    private var sawUndone = false
    private val lastAction get() = path.last().action
    private val sends get() = lastAction.target.let { t -> !lastAction.any && !lastAction.types && Screen("", "", emptyList()).sends(Control(t.label, t.id, t.role, symbol = t.symbol)) }

    /** Never carry a rescue or a recipient check across an interruption. */
    /** [leftTheApp] means that something else came to the front, so nothing can have changed in the app itself. After a pause it can. */
    fun interrupt(leftTheApp: Boolean = false) {
        timer?.interrupt()
        asking = null
        wayBack = null
        if (!leftTheApp) rightPerson = false
        steadyShape = ""
        missingSince = null
        home = null
        homeStep = -1
    }

    /** The screen as it was last seen, to know which row a press was on. */
    private var seen: Screen? = null

    private fun choosesPerson(a: Action) = !a.any && !a.types && lesson.person != null && a.target.label == lesson.person && Vocabulary.HIDDEN in a.target.forAi

    /** The row she pressed is that person's, whatever else is written in it. */
    private fun Action.isPressedBy(pressed: Target) = target.sameAs(pressed) || choosesPerson(this) && seen?.let { pressed.find(it) }?.isAbout(target.label) == true

    fun onTap(target: Target, now: Long) {
        timer?.press(target, now)
        // She chose somebody else.
        if (lesson.person != null && seen?.let { s -> (target.find(s)?.let(::nameOf) ?: target.label) in others } == true) rightPerson = false
        recent.addLast(target.forAi); if (recent.size > 6) recent.removeFirst()
        movedAt = now
        missingSince = null
        lastRole = target.role
        tapsSince++
        lastPage?.let { p ->
            when {
                lastAction.isPressedBy(target) -> {
                    lastPage = null
                    // The report came after the page it opened, or a choice on the way could not be read.
                    if (p.ready && at < path.lastIndex) { resume(null, null); at = path.lastIndex; done += at; taught = true; forward(); return }
                }
                p.back != null -> {
                    lastPage = null
                    (minOf(at, path.lastIndex) downTo 0).firstOrNull { path[it].action.isPressedBy(target) }?.takeIf { it < at }?.let { resume(null, null); at = it }
                }
                else -> p.other = true
            }
        }
        if (path.getOrNull(at)?.action?.isPressedBy(target) == true) done += at
        val way = wayBack
        if (way != null) {
            if (way.target != null && way.target.sameAs(target)) {
                resume(way.resume, target)
                // One press may not erase everything. Keep watching until the number is back to what it was.
                if (ERASE.containsMatchIn(target.id + " " + target.label) && homeStep == at) { astray = true; leftHome = true }
                return
            }
            if (way.target != null && target.role == Role.FIELD) return
            wayBack = null
        }
        asking = null
        taught = path.any { it.action.isPressedBy(target) }
        // She typed and pressed the next taught button at once, before the typing was counted.
        while (path.getOrNull(at)?.action?.let { it.types && !it.target.sameAs(target) } == true && at in done && path.drop(at + 1).firstOrNull { !it.action.types }?.action?.target?.sameAs(target) == true) forward()
        if (pressedAgain(target)) return
        val here = path.getOrNull(at) ?: return
        if (here.action.any && (target.role == Role.ITEM || Vocabulary.HIDDEN in target.forAi)) { done += at; astray = false; forward(); return }
        if (here.action.isPressedBy(target)) {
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
        asksIfDone = false
        timer?.look(screen, now, language)?.let {
            asking = null
            wayBack = null
            if (it == Cue.Done) finished = true
            return it
        }
        lesson.person?.let { name ->
            val only = screen.isOnlyFor(name)
            othersToo = only == false
            if (only == true && screen.isHeadedBy(name)) theirNames = screen.heading
            val personStep = path.indexOfFirst { it.action.target.label == name }
            val list = screen.controls.filter { it.role == Role.ITEM && !it.symbol && Vocabulary.HIDDEN in it.forAi }
            // A page where people are chosen: that person's own row is on it, among others.
            val choosing = list.size > 1 && list.any { it.isAbout(name) } && !screen.isHeadedBy(name)
            if (choosing) others = (others + list.filterNot { it.isAbout(name) }.map(::nameOf)).take(300).toSet() - theirNames
            when {
                only == true -> { rightPerson = at >= personStep; theirChat = screen.labels }
                choosing || screen.heading.any { it in others } -> rightPerson = false
                // Someone else too, or back at the list, or in a chat that looks the same but has another heading.
                only == false || at <= personStep || people?.let { alike(it, screen.labels) >= 0.5 } == true || theirChat?.let { alike(it, screen.labels) >= 0.6 } == true -> rightPerson = false
            }
        }
        val cue = next(screen, now)
        seen = screen
        if (at < path.size) remember(screen)
        if (cue is Cue.Point && cue.step != null && lastPage?.back != null && sends)
            return cue.copy(say = (if (language == "hi") "लगता है अभी भेजा नहीं गया है। " else "It looks like it has not been sent yet. ") + cue.say)
        // Never lead her to a send button unless it is certain who it goes to.
        if (cue is Cue.Point && cue.control in covered(screen)) return Cue.Say(notFor())
        // The name is not on this page, but nothing has changed since it was. Ask her to look as well.
        if (cue is Cue.Point && lesson.person != null && cue.control in screen.sendButtons && screen.isOnlyFor(lesson.person!!) == null)
            return cue.copy(say = cue.say + screen.unknownBesideSend(lesson.person!!, theirNames).let { shown ->
                if (shown != null) if (language == "hi") " यहाँ '$shown' लिखा है। यह '${lesson.person}' ही हो, तभी भेजिए।" else " It says '$shown' here. Send only if that is '${lesson.person}'."
                else if (language == "hi") " पहले देख लीजिए कि यह '${lesson.person}' के लिए है।" else " First check that it is for '${lesson.person}'."
            })
        return cue
    }

    private var othersToo = false
    private var rightPerson = false
    private var theirChat: Set<String>? = null
    /** What else stood in the heading of that person's chat, such as a user name. */
    private var theirNames: Set<String> = emptySet()
    /** Other people seen where someone is chosen. Kept only while this lesson runs. */
    private var others: Set<String> = emptySet()
    private fun nameOf(row: Control) = (row.within.firstOrNull() ?: row.label.substringBefore(',')).trim()

    /**
     * Send buttons to cover, because this may not go to the right person, or not only to them.
     * Many photo pages name nobody, or show words that nobody can place. So once her chat with that person was seen, it is remembered, whatever
     * she presses on the photo page. It is forgotten when there is a sign of someone else: the list of people, another chat, another name, or a
     * number of others. Also after a pause, because nobody was watching then.
     */
    fun covered(screen: Screen): List<Control> {
        val name = lesson.person ?: return emptyList()
        val sure = screen.isOnlyFor(name) ?: (rightPerson && !screen.namesSomeoneElse(name, others))
        return if (sure) emptyList() else screen.sendButtons
    }

    /** For finding faults. Holds no names. */
    fun whyCovered(screen: Screen) = "only=${screen.isOnlyFor(lesson.person.orEmpty())} remembered=$rightPerson otherNamed=${screen.namesSomeoneElse(lesson.person.orEmpty(), others)} step=${at + 1}/${path.size}"

    /** Said when a covered send button is pressed while the lesson is paused. */
    fun notWhilePaused(): String = lesson.person.orEmpty().let { if (language == "hi") "यह पाठ सिर्फ़ '$it' के लिए है। किसी और को भेजना हो, तो पहले ✕ दबाकर पाठ बंद कीजिए।" else "This lesson is only for '$it'. To send to someone else, close the lesson with ✕ first." }

    fun notFor(): String = lesson.person.orEmpty().let {
        if (othersToo) return if (language == "hi") "रुकिए। '$it' के साथ कोई और भी चुना गया है। पहले उसे हटाइए, फिर भेजिए।" else "Wait. Someone else is chosen along with '$it'. Take them out first, then send."
        return if (language == "hi") "रुकिए। यह सिर्फ़ '$it' को जाएगा, ऐसा मुझे नहीं दिख रहा। अभी मत भेजिए। एक बार पीछे जाइए।" else "Wait. I cannot see that this goes only to '$it'. Do not send it yet. Go back once." }

    /** Choosing the one person. The AI cannot help with a name it never sees, so all of this happens here. Null when she is somewhere else entirely. */
    private fun choosePerson(name: String, screen: Screen, now: Long): Cue? {
        val rows = screen.controls.filter { it.role == Role.ITEM && Vocabulary.HIDDEN in it.forAi }
        val about = screen.controls.filter { it.isAbout(name) && Vocabulary.HIDDEN in it.forAi }
        // The same name can also be on a story or a small picture. The row the teacher pressed was of one kind, so prefer that.
        val kind = path[at].action.target.id
        val found = about.filter { kind.isNotEmpty() && it.id == kind }.ifEmpty { about }
        if (found.none { it.role == Role.ITEM } && screen.isOnlyFor(name) == true) { done += at; forward(); astray = false; return next(screen, now) }
        if (people == null && rows.isNotEmpty() && !(astray && lastRole == Role.ITEM)) people = screen.labels
        val onList = people?.let { alike(it, screen.labels) >= 0.5 } == true
        return when {
            found.size > 1 -> Cue.Say(if (language == "hi") "'$name' नाम के एक से ज़्यादा लोग हैं। सही कौन है, घर में किसी से पूछ लीजिए।" else "There is more than one '$name'. Ask someone at home which one is right.")
            found.size == 1 -> { astray = false; missingSince = null; rescuesInARow = 0; home = screen; homeStep = at; leftHome = false; Cue.Point(found[0], lesson.steps[path[at].step].say.inLanguage(language), path[at].step) }
            people != null && !onList && !(astray && lastRole == Role.ITEM) && now - steadySince < STEADY -> Cue.Wait
            people != null && !onList -> Cue.Say(if (language == "hi") "यह '$name' नहीं है। एक बार पीछे जाइए।" else "This is not '$name'. Go back once.", goBack = true)
            onList && screen.canScroll -> Cue.Say(if (language == "hi") "सूची में '$name' को ढूँढिए। उँगली से ऊपर खिसकाइए।" else "Look for '$name' in the list. Slide up with your finger.", scroll = true)
            else -> null
        }
    }
    private var people: Set<String>? = null

    /** She picks her own photo or file. Nothing is circled, because the teacher's choice is not hers. */
    private fun chooseOwn(screen: Screen, now: Long): Cue {
        val next = path.getOrNull(at + 1)?.action?.target
        if (homeStep == at && next?.find(screen) != null && alike(home!!.labels, screen.labels) < 0.8) { done += at; forward(); return next(screen, now) }
        if (homeStep != at && now - steadySince >= SETTLE) { home = screen; homeStep = at }
        return Cue.Say(lesson.steps[path[at].step].say.inLanguage(language))
    }

    private fun next(screen: Screen, now: Long): Cue {
        if (finished) return Cue.Done
        // Checked before anything else, because a tip or a list can cover the result a moment later.
        if (timer == null && at >= path.size) {
            // She pressed the switch, but it stands the wrong way, so it was already right before. Give it a moment to turn.
            if (lastAction.target.role != Role.TAB && stands(path.lastIndex, screen) == false) { if (now - movedAt < TURNING) return Cue.Wait; at = path.lastIndex; sawUndone = true }
            else if (didMost && (looksFinished(screen) || sent(screen))) { finish(screen); return Cue.Done }
        }
        lookedAt = now
        if (screen.shape != steadyShape) { steadyShape = screen.shape; steadySince = now }
        if (timer == null && at < path.size) lastPage?.let { p ->
            val press = lastPress(screen)
            if (press == Press.DONE && p.ready) {
                resume(null, null); at = path.lastIndex; done += at; forward(); lastPage = null
                if (didMost && (looksFinished(screen) || sent(screen))) { finish(screen); return Cue.Done }
            } else if (press == Press.NOT_DONE || press == Press.UNSURE) cameBack(p, screen, now, press)?.let { return it }
            // She has gone on to a page she was not on before.
            else if (p.back != null && lastAction.target.find(screen) == null && trail.find(screen) == null && screen.controls.size >= 3 && now - steadySince >= STEADY) lastPage = null
        }
        if (astray || asking != null || wayBack != null) {
            // The phone reported some other press, or none, but the screen is the one the lesson leads to.
            if (path.getOrNull(at)?.action?.let { pressedUnseen(it, screen) } == true) resume(null, null)
            else if (!isHome(screen)) leftHome = true
            // She found the way back herself, or pressed something that changed nothing. No need to wait for the AI.
            else if (leftHome || lastRole != Role.KEY && now - movedAt >= HARMLESS) resume(null, null)
            // Whatever she pressed, the next taught button is in view, so simply carry on. A wrong number is different: it has to be fixed.
            if (astray && lastRole != Role.KEY && now - movedAt >= SETTLE && steadyShape != home?.shape && path.getOrNull(at)?.action?.target?.find(screen) != null) resume(null, null)
        }
        // The AI is slow today. Show the best way back known here, and let its answer replace this if it comes.
        if (asking != null && wayBack == null && lastRole != Role.KEY && !lesson.borrowed && now - askedAt >= SLOW) knownWay(screen)
        wayBack?.let { way ->
            if (way.since == 0L) way.since = now
            if (way.scroll) {
                val there = lesson.steps[way.resume ?: path[minOf(at, path.lastIndex)].step].actions.any { it.target.find(screen) != null }
                if (!there && now - way.since < SCROLLING) return Cue.Say(way.say, scroll = true)
                resume(way.resume, null)
            } else if (way.target == null) {
                if (screen.shape == way.from && (way.goBack || now - way.since < RETRY)) return Cue.Say(way.say, way.goBack)
                resume(way.resume, null)
            } else {
                way.target.find(screen)?.let { return Cue.Point(it, way.say, null) }
                resume(way.resume, null)
            }
        }
        if (asking != null || now - movedAt < SETTLE) return Cue.Wait
        if (timer == null && !astray) followChoice(screen, now)
        path.getOrNull(at)?.action?.let { a ->
            if (now - steadySince >= STEADY) elsewhere(screen)?.let { at = it; astray = false; missingSince = null; typedAt = null; return next(screen, now) }
            if (a.any && !astray && (onPage(a, screen) != false || path.getOrNull(at + 1)?.action?.target?.find(screen) != null)) return chooseOwn(screen, now)
            if (choosesPerson(a)) choosePerson(a.target.label, screen, now)?.let { return it }
        }
        // The teacher was on another tab here. That is certain, so there is nothing to ask the AI.
        val step = path.getOrNull(at)?.action
        val tab = step?.tab
        if (tab != null && lastRole != Role.KEY && step.target.find(screen) == null && tab.find(screen)?.on == false) {
            wayBack = WayBack(tab, quickly(tab.label, screen), false, null, screen.shape)
            return Cue.Point(tab.find(screen)!!, quickly(tab.label, screen), null)
        }
        // She pressed something that opened another page. The way back to a page she has just been on is known, so nobody has to be asked.
        // A small question, such as "Your changes have not been saved", is worth explaining, so the AI reads that one if it may.
        val question = lesson.aiHelp == true && screen.controls.size in 1..4
        // Back on the page of an earlier step. That is noticed as soon as the page is steady.
        if (astray && now - steadySince < STEADY && elsewhere(screen) != null) return Cue.Wait
        if (astray && lastRole != Role.KEY && !question) wayHome(screen)?.let { return it }
        if (astray) return if (isHome(screen) && lastRole != Role.KEY) Cue.Wait else askAi(screen, now)

        val before = at
        while (at < path.size) {
            val action = path[at].action
            // Choosing a person or her own photo has its own rules, above.
            if (at != before && (action.any || Vocabulary.HIDDEN in action.target.forAi)) return next(screen, now)
            if (pressedUnseen(action, screen)) { done += at; forward(); continue }
            val stands = stands(at, screen)
            if (at == path.lastIndex && stands == false) sawUndone = true
            if (timer == null && stands == true) {
                // Pressing would undo it. But if it was like this from the beginning, she has not done it either.
                if (at == path.lastIndex && !sawUndone) return alreadySo()
                if (action.target.role != Role.TAB || at == path.lastIndex) done += at
                forward(); continue
            }
            val control = action.target.find(screen) ?: break
            if (at == path.lastIndex && action.types && !control.filled) sawUndone = true
            val done = action.types && (control.filled || control.role != Role.FIELD && typedAt != null) && now - (typedAt ?: 0) > TYPING_PAUSE
            if (!done && !(timer != null && control.role == Role.TAB && control.on)) break
            // It was filled before she began.
            if (timer == null && at == path.lastIndex && at !in this.done && !sawUndone) break
            forward()
        }

        if (at >= path.size) return waitThenAsk(screen, now)
        val place = path[at]
        val control = if (place.action.any) null else place.action.target.find(screen)
        if (control != null) {
            missingSince = null
            rescuesInARow = 0
            // A new screen can be drawn just before Android reports the tap that opened it, so wait for one that stays.
            if (home == null || now - steadySince >= SETTLE) {
                if (homeStep == at - 1) noteResult(at - 1, screen)
                home = screen; homeStep = at
            }
            matched += at
            triedBack = false
            tapsSince = 0
            leftHome = false
            // Only its edge is showing, usually above the keyboard. Too small to press, so bring it into view first.
            val usual = screen.controls.filter { it.role == Role.FIELD }.maxOfOrNull { it.bottom - it.top } ?: 0
            if (control.role == Role.FIELD && screen.canScroll && (control.bottom - control.top) * 2 < usual) return Cue.Scroll
            return Cue.Point(control, lesson.steps[place.step].say.inLanguage(language), place.step)
        }
        // A welcome screen that the teacher saw may never come again. Before anything is done, start from the first taught button in view.
        if (!lesson.borrowed && done.isEmpty() && place.step == 0 && missingFor(now) >= STEADY) {
            val later = (at + 1..path.lastIndex).firstOrNull { path[it].action.target.role != Role.TAB && path[it].action.target.find(screen) != null }
            if (later != null) { at = later; missingSince = null; return next(screen, now) }
        }
        // Another taught button is here, so this is the right screen and the one she needs is further down.
        // If it is known what the page of this step looks like, that decides. Another button of the lesson can be on several pages.
        val page = onPage(place.action, screen)
        val rightScreen = page ?: (!lesson.borrowed && path.any { it !== place && it.action.target.role != Role.TAB && it.action.target.find(screen) != null })
        val missing = now - (missingSince ?: now)
        if (screen.canScroll && place.action.below && page != false && now - steadySince < SCROLLING && missingFor(now) >= SETTLE) return Cue.Scroll
        if (screen.canScroll && rightScreen && !screen.floating && missing >= PATIENCE && missing < SCROLLING) return Cue.Scroll
        // The same, when the phone did not report the press. A small pop-up is left to the AI, which can read what it says.
        if (!lesson.borrowed && !rightScreen && screen.controls.size >= 5 && missingFor(now) >= STEADY && now - steadySince >= STEADY) wayHome(screen)?.let { return it }
        return waitThenAsk(screen, now)
    }

    /** Is this the page where the teacher did it? Null when that was not noted. */
    private fun onPage(a: Action, screen: Screen): Boolean? = if (lesson.borrowed) null else likeness(a.page, screen)?.let { it >= 0.5 }

    /**
     * She is on the page of an earlier step: still on the list of chats, or back at the start.
     * Found by comparing pages, so it does not matter how she got there or whether the phone reported it.
     * Never used to go ahead, or a wrong choice, such as 7 o'clock for 6, would pass unnoticed.
     */
    private fun elsewhere(screen: Screen): Int? {
        if (lastRole == Role.KEY || timer != null || path.getOrNull(at)?.let { onPage(it.action, screen) } != false) return null
        return path.indices.filter { it < at }.mapNotNull { i -> likeness(path[i].action.page, screen)?.takeIf { it >= 0.6 }?.let { i to it } }
            .filter { (i, _) -> path[i].action.let { it.any || choosesPerson(it) || it.target.find(screen) != null } }
            .maxWithOrNull(compareBy({ it.second }, { -kotlin.math.abs(it.first - at) }))?.first
    }

    /** Back to the page where the next taught button was, a moment ago. Null when that is not known, or when it has been tried. */
    private fun wayHome(screen: Screen): Cue? {
        val left = home ?: return null
        if (triedBack || taught || homeStep != at || screen.controls.isEmpty() || alike(left.labels, screen.labels) >= 0.8) return null
        if (!astray) detours++
        // The tab she came from is still there: that is the shortest way.
        val tab = left.controls.singleOrNull { it.role == Role.TAB && it.on }?.let { Target.of(it, left) }
        val there = tab?.find(screen)?.takeIf { !it.on }
        if (there != null) {
            wayBack = WayBack(tab, quickly(tab.label, screen), false, null, screen.shape)
            return Cue.Point(there, quickly(tab.label, screen), null)
        }
        triedBack = true
        val say = if (language == "hi") "${here(screen)}कोई बात नहीं। एक बार पीछे जाइए।" else "${here(screen)}That's okay. Go back once."
        wayBack = WayBack(null, say, true, null, screen.shape)
        return Cue.Say(say, goBack = true)
    }

    private fun missingFor(now: Long) = now - (missingSince ?: now.also { missingSince = it })

    /**
     * Android does not report every press. If her screen now looks like the teacher's did after this step, she did it.
     * When the teacher's screen still showed the choice, such as "6 o'clock", hers must show it too.
     */
    private fun pressedUnseen(action: Action, screen: Screen): Boolean {
        // The last step ends the lesson, so it needs more than a likeness: see [lastPress].
        if (at == path.lastIndex && timer == null) return false
        return looksPressed(action, at, home?.takeIf { homeStep == at } ?: return false, screen)
    }

    private fun looksPressed(action: Action, i: Int, from: Screen, screen: Screen): Boolean {
        val before = from.labels
        if (action.types || screen.controls.size < 3) return false
        // Every chat looks the same with the names hidden, so a likeness proves nothing about who it is.
        if (Vocabulary.HIDDEN in action.target.forAi) return false
        // On a phone the lesson was not taught on, there is no such screen to compare with yet. If everything around the button
        // changed and it was not scrolling, she pressed it: choosing "5" on a clock face brings up the minutes.
        if (action.after.isEmpty()) return fromElsewhere && i in matched && !screen.canScroll && !from.canScroll && alike(before, screen.labels) < 0.6 && action.target.find(screen) != null
        val kept = action.target.forAi in action.after
        return alike(screen.labels, action.after) >= 0.6 && alike(screen.labels, action.after) > alike(screen.labels, before) + 0.2 && (!kept || action.target.forAi in screen.labels)
    }

    private enum class Press { DONE, NOT_DONE, UNSURE, OPEN }

    /**
     * Was the last button pressed? Apps such as Instagram often do not report it, and Android does not tell this service of a back gesture. A touch
     * would say nothing either, because the back button and the edge are touched too. So only what the screen shows counts:
     * a page she has not been on in this run, which looks like the end, cannot come from going back. A page she has been on can, and
     * then something must be there that was not there before. [Press.OPEN] means that she is still at it, or that the page is not known.
     */
    private fun lastPress(screen: Screen): Press {
        val p = lastPage ?: return Press.OPEN
        val visible = lastAction.target.find(screen) != null
        if (screen.controls.size < 2 || visible && samePage(p.page, screen)) return Press.OPEN
        val visit = trail.find(screen)
        if (visit == null) {
            if (looksPressed(lastAction, path.lastIndex, p.page, screen) || looksFinished(screen)) {
                // A page of an earlier step which she came past in some other way. It is not known what was there before.
                if (path.dropLast(1).any { (likeness(it.action.page, screen) ?: 0.0) >= 0.6 }) return if (p.other) Press.NOT_DONE else Press.UNSURE
                return if (p.other && sends) Press.OPEN else Press.DONE
            }
            return Press.OPEN
        }
        if (!visible && visit.shows(screen, lesson.finish, path.flatMap { it.action.page }.toSet(), sends)) return Press.DONE
        if (samePage(p.page, visit.page)) {
            // A message is sent from the chat itself: its box is empty again and there is something new above it.
            fun written(s: Screen) = s.controls.any { it.role == Role.FIELD && it.filled }
            return if (sends && !visible && written(p.page) && !written(screen) && screen.controls.any { it.role == Role.FIELD } && visit.changed(screen)) Press.DONE else Press.OPEN
        }
        return if (!p.other && visit.changed(screen)) Press.UNSURE else Press.NOT_DONE
    }

    /** An earlier page is here instead of the last one. Wait a little for a sign that it was done, then ask, or carry on from this page. */
    private fun cameBack(p: LastPage, screen: Screen, now: Long, press: Press): Cue? {
        if (!p.ready) return null
        val place = trail.placeOf(trail.find(screen)).let { if (it < 0) Int.MAX_VALUE else it }
        // She went on from there, so she has begun again.
        if (p.back?.let { place > it } == true) { if (now - steadySince >= STEADY) lastPage = null; return null }
        if (p.back == null) { p.since = now; resume(null, null) }
        p.back = place
        if (press == Press.UNSURE) p.changed = true
        if (!p.other && now - p.since < RESULT_SHOWS) return Cue.Wait
        if (p.changed) return didItWork()
        if (at == path.lastIndex) {
            val i = elsewhere(screen) ?: (path.lastIndex - 1 downTo 0).firstOrNull { i -> path[i].action.let { !it.types && it.target.role != Role.TAB && it.target.find(screen) != null } } ?: return null
            resume(null, null)
            at = i; typedAt = null
        }
        return null
    }

    /** Only she can tell whether it is done. Her yes ends the lesson: see [saysDone]. */
    var asksIfDone = false; private set
    fun saysDone() { if (asksIfDone) seen?.let(::finish) }

    private fun didItWork() = Cue.Say(when {
        sends -> if (language == "hi") "क्या यह चला गया? अगर हाँ, तो ✓ दबाइए। अगर नहीं, तो फिर से भेजिए।" else "Did it go? If yes, press ✓. If not, please send it again."
        language == "hi" -> "क्या यह हो गया? अगर हाँ, तो ✓ दबाइए। अगर नहीं, तो पिछला काम फिर से कीजिए।"
        else -> "Did it work? If yes, press ✓. If not, please do the last step again."
    }).also { asksIfDone = true }

    private fun alreadySo() = Cue.Say(if (language == "hi") "यह पहले से ही ऐसा है। आपको कुछ दबाने की ज़रूरत नहीं। ✕ दबाकर पाठ बंद कीजिए।" else "This is already set. You do not need to press anything. Press ✕ to close the lesson.")

    /** The last button was pressed for sure, it is gone, and she is back where she sent from. The chat need not look like the teacher's. */
    private fun sent(screen: Screen) = sends && lastAction.target.find(screen) == null && trail.find(screen) != null

    private fun remember(screen: Screen) {
        val button = lastAction.target.find(screen)
        val choice = lastAction.on != null || lastAction.target.role == Role.TAB || lastAction.types || lastAction.any || choosesPerson(lastAction) || becomes(path.lastIndex) != null
        if (button != null && timer == null && !choice && (lastPage?.back == null || samePage(lastPage!!.page, screen))) {
            // A covered button cannot be pressed.
            lastPage = if (button in covered(screen)) null else LastPage(screen, (at until path.lastIndex).all { becomes(it) != null && path[it].action.target.find(screen) == null })
            trail.follow(screen)
        } else if (lastPage == null) trail.follow(screen)
    }

    // Buttons that change their own name, such as "Keep in chat", "Allow replay" and "View once", and switches.

    /** The name that this button got when the teacher pressed it, if the page stayed the same and just one thing on it changed. */
    private fun becomes(i: Int): String? {
        val a = path.getOrNull(i)?.action ?: return null
        if (a.types || a.any || a.target.role == Role.KEY || a.target.role == Role.TAB || Vocabulary.HIDDEN in a.target.forAi || i == path.lastIndex && sends) return null
        fun plain(page: Set<String>) = page.filter { !it.startsWith("tab:") && !it.startsWith("heading:") && Vocabulary.HIDDEN !in it && it != Target.NO_NAME }.toSet()
        val was = plain(a.page)
        val then = plain(if (i < path.lastIndex) path[i + 1].action.page else lesson.finish)
        return if (a.target.forAi in was && was.size >= 3 && (likeness(was, then) ?: 0.0) >= 0.6) (then - was).singleOrNull() else null
    }

    /** The presses on one such button, one after the other, and the name it should have in the end. */
    private class Choice(val steps: IntRange, val wanted: String)
    private fun choice(): Choice? {
        var end = if (becomes(at) != null) at else if (becomes(at - 1) != null) at - 1 else return null
        var first = end
        fun linked(i: Int) = becomes(i)?.equals(path.getOrNull(i + 1)?.action?.target?.forAi, true) == true
        while (linked(first - 1)) first--
        while (linked(end) && becomes(end + 1) != null) end++
        val wanted = becomes(end)!!
        // Such as Edit and Done: these are two buttons that take turns, and the next step is to press the other one.
        return Choice(first..end, wanted).takeIf { linked(end).not() && (first..end).none { path[it].action.target.forAi.equals(wanted, true) } }
    }

    /** Which press is next depends only on the name it has now, however it got there. If that is already right, none is needed. */
    private fun followChoice(screen: Screen, now: Long) {
        val c = choice() ?: return
        val after = path.getOrNull(c.steps.last + 1)?.action
        // The wanted name can also be somewhere else, such as on an old photo in the chat.
        if (if (after == null || after.any) onPage(path[c.steps.last].action, screen) != true else after.target.find(screen) == null) return
        val shown = c.steps.firstOrNull { path[it].action.target.find(screen) != null }
        if (shown != null) {
            if (after == null) sawUndone = true
            // One press too many turns it round again. After a press, first give the name time to change.
            if (shown > at || shown < at && now - movedAt >= STEADY) { done += at until shown; at = shown; missingSince = null }
        } else if (at in c.steps && screen.controls.any { it.forAi.equals(c.wanted, true) }) {
            if (after == null) { done += at until c.steps.last; at = c.steps.last }
            else { done += at..c.steps.last; at = c.steps.last + 1 }
            missingSince = null
        }
    }

    /** She pressed that button at another of its names, so it is not a wrong press. */
    private fun pressedAgain(target: Target): Boolean {
        val c = choice() ?: return false
        val i = c.steps.firstOrNull { path[it].action.isPressedBy(target) }
        if (i == at || i == null && !target.forAi.equals(c.wanted, true)) return false
        val after = path.getOrNull(c.steps.last + 1)?.action
        if (after != null && !after.any && seen?.let { after.target.find(it) } == null) return false
        if (i != null) { done += i; at = i + 1 }
        astray = false
        missingSince = null
        return true
    }

    /** Whether it already stands as this step leaves it. Null when the step is an ordinary button, or when it cannot be seen. */
    private fun stands(i: Int, screen: Screen): Boolean? {
        val a = path[i].action
        if (a.types || a.any) return null
        val control = a.target.find(screen)
        if (a.target.role == Role.TAB) return control?.on
        if (a.on != null) return control?.let { screen.isOn(it) == a.on }
        val name = becomes(i) ?: return null
        val next = path.getOrNull(i + 1)?.action
        return when {
            control != null -> false
            (if (next == null || next.any) onPage(a, screen) == true else next.target.find(screen) != null) && screen.controls.any { it.forAi.equals(name, true) } -> true
            else -> null
        }
    }

    /** What the AI needs to find the way back. Call only after [Cue.AskAi]. */
    fun request(screen: Screen): JSONObject {
        asking = screen
        askedAt = lookedAt
        // Usually right after opening the wrong tab: go back to the one she came from. Shown at once, then checked by the AI.
        val tab = home?.controls?.firstOrNull { it.role == Role.TAB && it.on }?.let { Target.of(it, home!!) }
        if (tab != null && homeStep == at && tab.find(screen)?.on == false) wayBack = WayBack(tab, quickly(tab.label, screen), false, null, screen.shape)
        // Or a wrong number, which has to be erased first.
        val erase = screen.controls.singleOrNull { it.role == Role.KEY && ERASE.containsMatchIn(it.id + " " + it.label) }
        if (lastRole == Role.KEY && erase != null && homeStep == at) wayBack = WayBack(Target.of(erase, screen), if (language == "hi") "कोई बात नहीं। इसे मिटाने वाला बटन दबाइए।" else "That's okay. Press this button to erase it.", false, null, screen.shape)
        val old = looksFinished(screen) && at < path.size && lastPress(screen) != Press.DONE
        return JSONObject()
            .put("v", 1).put("app", lesson.appName).put("locale", language).put("goal", lesson.goal.inLanguage(language))
            .put("steps", JSONArray(lesson.steps.map { s -> JSONObject().put("say", when {
                // The recorder puts the name back into the spoken cue for the phone only.
                s.actions.any { !it.any && Vocabulary.HIDDEN in it.target.forAi } -> "Choose the intended person"
                else -> s.say.inLanguage(language)
            }).put("controls", JSONArray(s.actions.map { it.target.forAi })).put("types", s.actions.any { it.types }) }))
            .put("otherPhone", lesson.borrowed)
            .put("current", (path.getOrNull(at)?.step ?: lesson.steps.lastIndex) + 1)
            .put("practised", didMost && !old).put("oldResult", old || !didMost && looksFinished(screen)).put("recent", JSONArray(recent.toList()))
            .put("screen", JSONObject().put("title", screen.titleForAi).put("canScroll", screen.canScroll).put("texts", JSONArray(screen.textsForAi.take(15))).put("controls", JSONArray(screen.controls.take(60).map {
                JSONObject().put("label", it.forAi).put("role", it.role.wire).put("on", it.on).put("filled", it.filled).put("symbol", it.symbol)
            })))
    }

    /** Uses the AI's answer only if it still fits what is on the screen [now]. [asked] is the screen it was asked about. */
    fun onAnswer(answer: JSONObject?, asked: Screen, now: Screen, helpOff: Boolean = false) {
        if (asking !== asked) return
        asking = null
        val guess = wayBack
        if (answer == null) return if (guess != null) Unit else offline(now, helpOff = helpOff)
        val pointsAt = asked.controls.getOrNull(answer.getInt("control") - 1)?.let { Target.of(it, asked) }
        if (asked.shape != now.shape || values(asked) != values(now)) { astray = false; missingSince = null; wayBack = null; return }
        wayBack = null
        val does = answer.optInt("does_step")
        if (lesson.borrowed && does in 1..path.size && pointsAt != null && Vocabulary.HIDDEN !in pointsAt.forAi) { match(does - 1, pointsAt, answer, asked); return }
        // Do not change the words she is already listening to when the AI agrees.
        if (guess?.target != null && guess.target == pointsAt) { use(answer, pointsAt, asked, now, guess.say); return }
        use(answer, pointsAt, asked, now, answer.getString("say"))
    }

    /** From now on, step [i] of the lesson means this button of this phone. */
    private fun match(i: Int, button: Target, answer: JSONObject, screen: Screen) {
        val say = answer.getString("say")
        // Steps passed over without a press do not exist here. After a press nobody can be sure, so those are asked about again next time.
        if (tapsSince == 0) unneeded += (at until i)
        become(i, button, screen) { if (button.symbol) mapOf(language to say) else it + (language to say) }
        // Later steps that are already in view, such as the other boxes of a form, so she waits only once.
        answer.optJSONArray("also")?.objects().orEmpty().forEach { o ->
            val n = o.optInt("does_step") - 1
            val c = screen.controls.getOrNull(o.optInt("control") - 1) ?: return@forEach
            if (n in i + 1..path.lastIndex && n !in matched && !c.symbol && Vocabulary.HIDDEN !in c.forAi) become(n, Target.of(c, screen), screen) { it }
        }
        at = i
        astray = false
        missingSince = null
    }

    private fun become(i: Int, button: Target, screen: Screen, words: (Words) -> Words) {
        val types = path[i].action.types
        val name = button.forAi
        val plain = if (types) mapOf("hi" to "'$name' में लिखिए।", "en" to "Type in '$name'.") else mapOf("hi" to "'$name' दबाइए।", "en" to "Press '$name'.")
        val tab = screen.controls.singleOrNull { it.role == Role.TAB && it.on }?.let { Target.of(it, screen) }?.takeIf { button.role != Role.TAB }
        change(i) { it.copy(say = words(plain), actions = listOf(Action(types, button, tab = tab, on = path[i].action.on))) }
    }

    private fun change(i: Int, how: (Step) -> Step) {
        lesson = lesson.copy(steps = lesson.steps.mapIndexed { n, s -> if (n == i) how(s) else s })
        path = placesIn(lesson)
    }

    /** Remembers what this phone showed after a step, as the recorder does on the teacher's phone. */
    private fun noteResult(i: Int, screen: Screen) {
        val before = home?.labels ?: return
        if (!fromElsewhere || i !in matched || screen.controls.size < 3 || alike(before, screen.labels) >= 0.8) return
        change(i) { s -> s.copy(actions = s.actions.map { it.copy(after = screen.labels) }) }
    }

    private fun finish(screen: Screen) {
        finished = true
        if (!lesson.borrowed) return
        if (homeStep == path.lastIndex) noteResult(path.lastIndex, screen)
        lesson = lesson.copy(
            finish = if (screen.controls.size >= 3) screen.labels else emptySet(),
            borrowed = lesson.steps.indices.any { it !in matched && it !in unneeded },
            steps = lesson.steps.filterIndexed { i, _ -> i !in unneeded },
        )
    }

    /** The last button was in view and is gone now, on a phone that has not shown this result before. Counts only if the AI agrees. */
    private fun lastPressUnseen(screen: Screen) = lesson.borrowed && at == path.lastIndex && homeStep == at && path[at].action.target.find(screen) == null && trail.find(screen) == null

    /** First where she is, then the one thing to do. */
    private fun quickly(name: String, screen: Screen): String {
        return if (language == "hi") "${here(screen)}कोई बात नहीं। '$name' दबाइए।" else "${here(screen)}That's okay. Press '$name'."
    }

    private fun here(screen: Screen): String {
        if (screen.floating) return if (language == "hi") "ऊपर कुछ और खुल गया है। " else "Something opened on top. "
        val name = (screen.controls.singleOrNull { it.role == Role.TAB && it.on && it.forAi != home?.controls?.singleOrNull { h -> h.role == Role.TAB && h.on }?.forAi }?.forAi ?: screen.titleForAi)
        if (name.isEmpty() || name.startsWith('(') || name.length > 24 || Vocabulary.HIDDEN in name || name == Target.NO_NAME) return ""
        return if (language == "hi") "यह '$name' है। " else "This is '$name'. "
    }

    private fun use(answer: JSONObject, target: Target?, asked: Screen, now: Screen, say: String) {
        val learnt = toRemember(answer, target, say, asked)
        // Closing a pop-up changes nothing she has already done, so carry on from the same place.
        val resume = if (answer.getString("what") == "popup") null else answer.getInt("resume") - 1
        when {
            // The AI alone may not declare success. Every step must be done, or the screen must prove the last press. An old result can look the same.
            answer.getString("what") == "finished" && timer == null && didMost && (at >= path.size || lastPress(now) == Press.DONE || lastPressUnseen(now)) -> finish(now)
            answer.getString("do") in listOf("tap", "type") && target != null -> wayBack = WayBack(target, say, false, resume, now.shape, learnt = learnt)
            answer.getString("do") == "go_back" -> wayBack = WayBack(null, say, true, resume, now.shape, learnt = learnt)
            answer.getString("do") == "scroll" && now.canScroll -> wayBack = WayBack(null, say, false, resume, now.shape, scroll = true)
            else -> offline(now, answered = true)
        }
        astray = false
    }

    /** Without the AI, return to the latest taught button that can be seen. */
    private fun offline(screen: Screen, answered: Boolean = false, helpOff: Boolean = false) {
        astray = false
        if (path.getOrNull(at)?.action?.target?.find(screen) != null) { missingSince = null; return }
        if (lesson.borrowed && recall(screen, loose = true) == null) {
            val text = if (answered) {
                if (language == "hi") "यह बटन मुझे इस फ़ोन पर नहीं मिल रहा। घर में किसी से पूछ लीजिए।" else "I cannot find this button on this phone. Please ask someone at home."
            } else if (helpOff) {
                if (language == "hi") "इस फ़ोन के बटन अलग हैं। ✕ दबाइए और पाठ के पन्ने पर AI की मदद चालू कीजिए।" else "This phone's buttons are different. Press ✕ and turn on AI help on the lesson page."
            } else if (language == "hi") "इस फ़ोन के बटन अलग हैं। इन्हें पहचानने में मदद नहीं मिल पाई। इंटरनेट देख लीजिए, मैं फिर कोशिश करती हूँ।" else "This phone's buttons are different, and I could not get help to recognise them. Please check the internet. I will try again."
            wayBack = WayBack(null, text, false, null, screen.shape)
            return
        }
        if (knownWay(screen)) return
        // "Go back" is right only if she was on the right page a moment ago. Otherwise say plainly that the button is not here.
        val back = home != null && homeStep == at
        val lost = if (language == "hi") "मुझे यहाँ सही बटन नहीं दिख रहा। कुछ खुल गया हो तो बंद कीजिए, या ✕ दबाकर फिर से शुरू कीजिए।" else "I cannot see the right button here. If something popped up, close it. Or press ✕ and start again."
        wayBack = WayBack(null, if (back) "" else lost, back, path[minOf(at, path.lastIndex)].step, screen.shape)
    }

    private fun knownWay(screen: Screen): Boolean {
        recall(screen, loose = true)?.let { (known, target) -> use(known, target, screen, screen, known.getString("say")); return wayBack != null }
        val back = (minOf(at, path.lastIndex) downTo 0).firstOrNull { i -> path[i].action.target.find(screen)?.let { it.role != Role.TAB || !it.on } == true } ?: return false
        wayBack = path[back].let { WayBack(it.action.target, lesson.steps[it.step].say.inLanguage(language), false, it.step, screen.shape) }
        return true
    }

    private fun resume(step: Int?, tapped: Target?) {
        // It worked, so remember it. If she got back without pressing what was suggested, it proves nothing.
        wayBack?.takeIf { it.target == null || tapped != null }?.learnt?.let { (screen, answer) -> remembered[screen] = answer }
        asking = null
        leftHome = false
        wayBack = null
        astray = false
        missingSince = null
        if (step == null) return
        at = path.indexOfFirst { it.step == step }.coerceAtLeast(0)
        if (tapped != null && !path[at].action.types && path[at].action.target.sameAs(tapped)) forward()
    }

    private fun forward() { at++; missingSince = null; typedAt = null }

    private fun leavePath() {
        if (!astray) detours++
        astray = true
    }

    /** Asks as soon as the screen has stopped changing. A slow phone gets longer to load. */
    private fun waitThenAsk(screen: Screen, now: Long): Cue {
        val since = missingSince ?: now.also { missingSince = it }
        val loaded = screen.controls.isNotEmpty() && now - maxOf(since, steadySince) >= if (at >= path.size) RESULT else STEADY
        return if (loaded || now - since >= LOADING) askAi(screen, now) else Cue.Wait
    }

    private fun askAi(screen: Screen, now: Long): Cue {
        if (++rescuesInARow > 6) return Cue.Lost
        val (known, target) = recall(screen, loose = false) ?: return Cue.AskAi
        use(known, target, screen, screen, known.getString("say"))
        return if (wayBack == null) Cue.AskAi else next(screen, now)
    }

    private val place get() = "$language $at $didMost "

    /** Numbers matter only while she is entering them, as clocks keep ticking. */
    private fun values(screen: Screen) = if (lastRole == Role.KEY) screen.texts.filter { t -> t.any(Char::isDigit) } else emptyList()

    private fun toRemember(answer: JSONObject, target: Target?, say: String, screen: Screen): Pair<String, String> {
        val labels = screen.controls.map { it.forAi }.distinct()
        val o = JSONObject().put("what", answer.getString("what")).put("do", answer.getString("do")).put("resume", answer.getInt("resume")).put("say", say)
            .put("labels", JSONArray(labels)).put("values", JSONArray(values(screen)))
        if (target != null) o.put("target", JSONObject().put("label", target.label).put("id", target.id).put("role", target.role.name).put("nth", target.nth))
        return place + labels.hashCode() + values(screen).hashCode() to o.toString()
    }

    /** A way back that worked on a screen like this one. [loose] accepts any screen that has the same button, for when there is no AI to ask. */
    private fun recall(screen: Screen, loose: Boolean): Pair<JSONObject, Target?>? {
        val labels = screen.labels
        for ((key, text) in remembered) {
            if (!key.startsWith(place)) continue
            val o = JSONObject(text)
            val target = o.optJSONObject("target")?.let { Target(it.getString("label"), it.getString("id"), Role.valueOf(it.getString("role")), it.getInt("nth")) }
            val before = o.getJSONArray("labels").strings().toSet()
            val alike = (labels intersect before).size >= 0.8 * (labels union before).size && o.getJSONArray("values").strings() == values(screen)
            if (if (target != null) target.find(screen) != null && (alike || loose) else alike) return o to target
        }
        return null
    }

    /** Back where the next taught button was, with the same numbers. A tip that came or went makes no difference. */
    private fun isHome(screen: Screen): Boolean {
        val before = home?.takeIf { homeStep == at } ?: return false
        val a = before.labels
        val b = screen.labels
        fun numbers(s: Screen) = s.texts.filter { t -> t.any(Char::isDigit) }
        fun on(s: Screen) = s.controls.filter { it.on }.map { it.label }
        return (a intersect b).size >= 0.8 * (a union b).size && numbers(before) == numbers(screen) && on(before) == on(screen) && path.getOrNull(at)?.action?.target?.find(screen) != null
    }

    private fun looksFinished(screen: Screen): Boolean {
        val now = screen.labels
        return lesson.finish.isNotEmpty() && lesson.finish.count { it in now } >= lesson.finish.size * 0.7
    }

    private fun Target.sameAs(other: Target) = if (label == Target.NO_NAME) id == other.id else almost(Control(other.label, other.id, other.role)) || label.equals(other.label, true) && (id.isEmpty() || other.id.isEmpty() || id == other.id)

    private companion object {
        const val SETTLE = 350L
        const val HARMLESS = 700L
        const val SLOW = 4000L
        val ERASE = Regex("back ?space|delete|erase|clear|⌫", RegexOption.IGNORE_CASE)
        const val STEADY = 600L
        /** After the last step the result may still be loading, so do not rush to ask. */
        const val RESULT = 1500L
        const val LOADING = 2500L
        /** How long a sent photo or a new alarm may take to appear before it is taken as not done. */
        const val RESULT_SHOWS = 2500L
        /** Some switches, such as Wi-Fi, take a moment to turn. */
        const val TURNING = 1500L
        const val PATIENCE = 1200L
        const val TYPING_PAUSE = 1800L
        const val RETRY = 6000L
        const val SCROLLING = 10_000L
    }
}
