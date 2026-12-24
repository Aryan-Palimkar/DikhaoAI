package `in`.dikhao.app.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun b(label: String, role: Role = Role.BUTTON, on: Boolean = false, filled: Boolean = false, id: String = "") = Control(label, id, role, on = on, filled = filled)
private fun t(label: String, role: Role = Role.BUTTON) = Target(label, "", role)
private fun say(s: String) = mapOf("hi" to s, "en" to s)

private fun people() = Screen("c", "Contacts", listOf(b("Search contacts"), b("Create contact"), b("Contacts", Role.TAB, on = true), b("Organize", Role.TAB)))
private fun organize() = Screen("c", "Organize", listOf(b("Trash"), b("Contacts", Role.TAB), b("Organize", Role.TAB, on = true)))
private fun form(name: Boolean = false, phone: Boolean = false) =
    Screen("c", "Create contact", listOf(b("Cancel"), b("Save"), b("First name", Role.FIELD, filled = name), b("Phone", Role.FIELD, filled = phone)))
private fun saved() = Screen("c", Private.TYPED, listOf(b("Edit contact"), b("Call"), b("Text"), b("Video")))

private val contact = Lesson("1", "c", "Contacts", say("Save a number"), say("Saved"), listOf(
    Step(say("create"), say(""), listOf(Action(false, t("Create contact")))),
    Step(say("name"), say(""), listOf(Action(true, t("First name", Role.FIELD)))),
    Step(say("phone"), say(""), listOf(Action(true, t("Phone", Role.FIELD)))),
    Step(say("save"), say(""), listOf(Action(false, t("Save")))),
), emptyList(), setOf("Edit contact", "Call", "Text", "Video"))

class GuideTest {
    private var now = 10_000L
    private val g = Guide(contact, "hi")
    private fun look(s: Screen, wait: Long = 500): Cue { now += wait; return g.look(s, now) }
    private fun point(s: Screen) = look(s) as Cue.Point
    private fun ai(s: Screen, what: String, act: String, control: Int, resume: Int, after: Screen = s) {
        g.request(s)
        g.onAnswer(JSONObject(mapOf("what" to what, "do" to act, "control" to control, "resume" to resume, "say" to "way back")), s, after)
    }

    @Test fun followsTheWholeTaskWithoutTheAi() {
        assertEquals("create", point(people()).say)
        g.onTap(t("Create contact"), now)
        assertEquals("name", point(form()).say)
        g.onTap(t("First name", Role.FIELD), now); g.onType(t("First name", Role.FIELD), now)
        assertEquals("still typing", "name", point(form(name = true)).say)
        now += 2000
        assertEquals("phone", point(form(name = true)).say)
        g.onType(t("Phone", Role.FIELD), now); now += 2000
        assertEquals("save", point(form(name = true, phone = true)).say)
        g.onTap(t("Save"), now)
        assertEquals(Cue.Done, look(saved()))
        assertEquals(0, g.wrongTurns)
    }

    @Test fun aWrongTurnGoesToTheAiAndBack() {
        point(people())
        g.onTap(t("Organize", Role.TAB), now)
        assertEquals(Cue.AskAi, look(organize()))
        ai(organize(), "wrong_place", "tap", 2, 1)
        val back = point(organize())
        assertEquals("Contacts", back.control.label); assertNull(back.step)
        g.onTap(t("Contacts", Role.TAB), now)
        assertEquals("create", point(people()).say)
        assertEquals(1, g.wrongTurns)
    }

    @Test fun nobodyHasToTeachThePopUp() {
        point(people()); g.onTap(t("Create contact"), now)
        val offer = Screen("c", "", listOf(b("Add account"), b("Not now")))
        look(offer)
        assertEquals(Cue.AskAi, look(offer, 1300))
        ai(offer, "popup", "tap", 2, 2)
        assertEquals("Not now", point(offer).control.label)
        g.onTap(t("Not now"), now)
        assertEquals("name", point(form()).say)
    }

    @Test fun aPopUpAfterTheLastStepDoesNotRepeatIt() {
        point(people()); g.onTap(t("Create contact"), now)
        for (f in listOf("First name", "Phone")) { g.onType(t(f, Role.FIELD), now); look(form(name = true, phone = f == "Phone"), 2000) }
        g.onTap(t("Save"), now)
        val tip = Screen("c", "", listOf(b("Close Popup Window")))
        look(tip); assertEquals(Cue.AskAi, look(tip, 1300))
        ai(tip, "popup", "tap", 1, 4)
        point(tip); g.onTap(t("Close Popup Window"), now)
        val other = Screen("c", "", listOf(b("Something new")))
        look(other); assertEquals(Cue.AskAi, look(other, 1300))
        ai(other, "finished", "nothing", 0, 4)
        assertTrue("every step was done and the AI agrees", g.finished)
    }

    @Test fun aResultLeftFromBeforeIsNotSuccess() {
        look(saved()); assertEquals(Cue.AskAi, look(saved(), 1300))
        assertTrue(g.request(saved()).getBoolean("oldResult"))
        g.onAnswer(JSONObject(mapOf("what" to "finished", "do" to "nothing", "control" to 0, "resume" to 4, "say" to "x")), saved(), saved())
        assertFalse(g.finished)
    }

    @Test fun aLateAnswerIsDroppedWhenSheHasMovedOn() {
        point(people()); g.onTap(t("Organize", Role.TAB), now)
        look(organize())
        ai(organize(), "wrong_place", "tap", 2, 1, after = people())
        assertEquals("create", point(people()).say)
    }

    @Test fun theAiAloneCannotDeclareSuccess() {
        point(people()); g.onTap(t("Organize", Role.TAB), now); look(organize())
        ai(organize(), "finished", "nothing", 0, 4)
        assertFalse(g.finished)
        assertTrue(look(organize()) !is Cue.Done)
    }

    @Test fun offlineItPointsAtTheLastTaughtButtonItCanSee() {
        point(people()); g.onTap(t("Create contact"), now); point(form())
        g.onTap(t("Cancel"), now)
        assertEquals(Cue.AskAi, look(people()))
        g.request(people()); g.onAnswer(null, people(), people())
        assertEquals("Create contact", point(people()).control.label)
    }

    @Test fun aWrongKeyIsNoticedEvenThoughTheScreenLooksTheSame() {
        val keys = Screen("k", "Timer", listOf(b("3", Role.KEY), b("5", Role.KEY), b("00", Role.KEY), b("Backspace", Role.KEY)))
        val timer = Lesson("2", "k", "Clock", say(""), say(""), listOf(Step(say("5 min"), say(""), listOf(Action(false, t("5", Role.KEY)), Action(false, t("00", Role.KEY))))), emptyList(), setOf("Pause"))
        val k = Guide(timer, "hi")
        k.look(keys, 1000); k.onTap(t("3", Role.KEY), 1000)
        assertEquals(Cue.AskAi, k.look(keys, 2000))
    }

    @Test fun aTipOverTheResultStillCountsAsFinished() {
        point(people()); g.onTap(t("Create contact"), now)
        for (f in listOf("First name", "Phone")) { g.onType(t(f, Role.FIELD), now); look(form(name = true, phone = f == "Phone"), 2000) }
        g.onTap(t("Save"), now)
        assertEquals("seen for a moment only", Cue.Done, look(saved(), 50))
    }

    @Test fun asksToScrollWhenTheNextFieldIsHidden() {
        point(people()); g.onTap(t("Create contact"), now)
        val top = Screen("c", "Create contact", listOf(b("Save"), b("Phone", Role.FIELD)), canScroll = true)
        look(top)
        assertEquals(Cue.Scroll, look(top, 1300))
        assertEquals("name", point(form()).say)
    }

    @Test fun followsTheAisAdviceToScroll() {
        val settings = Screen("c", "Settings", listOf(b("Battery")), canScroll = true)
        look(settings); assertEquals(Cue.AskAi, look(settings, 1300))
        ai(settings, "on_track", "scroll", 0, 1)
        assertEquals(Cue.Say("way back", scroll = true), look(settings))
        assertEquals("create", point(people()).say)
    }

    @Test fun skipsATabThatIsAlreadyOpen() {
        val lesson = contact.copy(steps = listOf(Step(say("tab"), say(""), listOf(Action(false, t("Contacts", Role.TAB))))) + contact.steps)
        assertEquals("create", (Guide(lesson, "hi").look(people(), 1000) as Cue.Point).say)
    }
}

class RecorderTest {
    private fun record() = Recorder("c", "Contacts").apply {
        onScreen(people(), 0); onTap(t("Create contact")); onScreen(form(), 1000)
        onTap(t("First name", Role.FIELD)); repeat(5) { onType(t("First name", Role.FIELD)); onScreen(form(name = true), 1100L + it * 50) }
        onTap(t("Save")); onScreen(saved(), 5000)
    }
    private fun answer(vararg steps: List<String>) = JSONObject().put("status", "ready").put("goal", JSONObject(say("g"))).put("success", JSONObject(say("s")))
        .put("ignored", org.json.JSONArray()).put("steps", org.json.JSONArray(steps.map { JSONObject().put("say", JSONObject(say("x"))).put("why", JSONObject(say("x"))).put("events", org.json.JSONArray(it)) }))

    @Test fun keepsOneEventPerIdea() {
        val kinds = record().request(listOf("hi")).getJSONArray("events").objects().map { it.getString("kind") }
        assertEquals(listOf("screen", "tap", "screen", "tap", "type", "tap", "screen"), kinds)
    }

    @Test fun buildsALessonFromRecordedButtons() {
        val draft = record().lessonFrom(answer(listOf("E2"), listOf("E4", "E5"), listOf("E6")), "id") as Recorder.Draft.Ready
        assertEquals(listOf("Create contact", "First name", "Save"), draft.lesson.steps.flatMap { it.actions }.map { it.target.label })
        assertTrue(draft.lesson.steps[1].actions.single().types)
        assertEquals(draft.lesson, Lesson.fromJson(draft.lesson.toJson()))
    }

    @Test fun keepsTheResultWhenATipCoversIt() {
        val r = Recorder("c", "Contacts")
        r.onScreen(form(), 0); r.onTap(t("Save")); r.onScreen(Screen("c", "Create contact", listOf(b("Cancel"), b("Save"), b("First name"), b("Phone"), b("More options"))), 900); r.onScreen(saved(), 1000); r.onScreen(Screen("c", "", listOf(b("Close Popup Window"))), 1200)
        val lesson = (r.lessonFrom(answer(listOf("E2")), "id") as Recorder.Draft.Ready).lesson
        assertEquals(setOf("Edit contact", "Call", "Text", "Video"), lesson.finish)
    }

    @Test fun aRunningClockIsNotANewScreenEverySecond() {
        val r = Recorder("c", "Clock")
        repeat(60) { r.onScreen(Screen("c", "Stopwatch", listOf(b("34:%02d".format(it)), b("Pause"))), it * 1000L) }
        assertEquals(1, r.request(listOf("hi")).getJSONArray("events").length())
    }

    @Test fun refusesEventsThatDidNotHappen() {
        assertNull(record().lessonFrom(answer(listOf("E99")), "id"))
        assertNull(record().lessonFrom(answer(listOf("E1")), "id"))
    }

    @Test fun removesPrivateText() {
        assertEquals("Call [typed text] [number]", Private.clean("Call Sunita  98765 43210", listOf("Sunita")))
        assertTrue(Private.isBlocked("com.google.android.apps.nbu.paisa.user")); assertFalse(Private.isBlocked("com.google.android.contacts"))
    }

    @Test fun findsTheRightOneOfTwoButtonsWithTheSameName() {
        val s = Screen("s", "Text", listOf(Control("Make larger", top = 1), Control("Make larger", top = 2)))
        assertEquals(2, Target.of(s.controls[1], s).find(s)?.top)
    }
}
