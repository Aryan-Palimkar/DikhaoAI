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
    private fun answer(what: String, act: String, control: Int, resume: Int) = JSONObject(mapOf("what" to what, "do" to act, "control" to control, "resume" to resume, "say" to "way back"))
    private fun ai(s: Screen, what: String, act: String, control: Int, resume: Int, after: Screen = s) { g.request(s); g.onAnswer(answer(what, act, control, resume), s, after) }

    @Test fun aPendingAnswerCannotResumeAfterAnInterruption() {
        val asked = organize()
        g.request(asked)
        g.interrupt()
        assertFalse(g.isWaiting(asked))
        g.onAnswer(answer("wrong_place", "tap", 1, 1), asked, asked)
        assertEquals("Create contact", point(people()).control.label)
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

    @Test fun aWrongTabIsFixedAtOnceWithoutTheAi() {
        point(people())
        g.onTap(t("Organize", Role.TAB), now)
        val back = point(organize())
        assertEquals("Contacts", back.control.label); assertNull(back.step)
        g.onTap(t("Contacts", Role.TAB), now)
        assertEquals("create", point(people()).say)
        assertEquals(1, g.wrongTurns)
    }

    @Test fun aScreenDrawnBeforeItsTapDoesNotConfuseTheGuess() {
        point(people()); point(people())
        look(Screen("c", "", listOf(b("Create contact"), b("Contacts", Role.TAB), b("Organize", Role.TAB, on = true))), 100)
        g.onTap(t("Organize", Role.TAB), now)
        val asked = organize()
        assertEquals("Contacts", point(asked).control.label)
    }

    @Test fun carriesOnAtOnceWhenSheReturnsByHerself() {
        val top = Screen("c", "Contacts", listOf(b("Create contact"), b("Settings")))
        val settings = Screen("c", "Settings", listOf(b("Theme"), b("Sound")))
        // Nothing was reported as pressed, so the phone cannot be sure how she got here.
        point(top); look(settings); assertEquals(Cue.AskAi, look(settings, 700)); g.request(settings)
        assertEquals(Cue.Wait, look(settings))
        assertEquals("create", point(top).say)
        g.onAnswer(answer("wrong_place", "go_back", 0, 1), settings, top)
        assertEquals("a late answer changes nothing", "create", point(top).say)
    }

    @Test fun remembersAWayBackThatWorked() {
        val ways = mutableMapOf<String, String>()
        val settings = Screen("c", "Settings", listOf(b("Theme"), b("Done")))
        val top = Screen("c", "Contacts", listOf(b("Create contact"), b("Settings")))
        fun lost() = Guide(contact, "hi", ways).apply { look(top, 1000); look(settings, 1500) }
        val first = lost()
        assertEquals(Cue.AskAi, first.look(settings, 2200))
        first.request(settings); first.onAnswer(answer("wrong_place", "tap", 2, 1), settings, settings)
        first.look(settings, 2300); first.onTap(t("Done"), 2400)
        assertEquals("Done", (lost().look(settings, 2200) as Cue.Point).control.label)
    }

    private val timer = Lesson("2", "k", "Clock", say(""), say(""), listOf(Step(say("5 min"), say(""), listOf(Action(false, t("5", Role.KEY)), Action(false, t("00", Role.KEY))))), emptyList(), setOf("Pause"))
    private fun pad(value: String, vararg extra: String) = Screen("k", "Timer", (1..9).map { b("$it", Role.KEY) } + b("00", Role.KEY) + b("Backspace", Role.KEY) + extra.map { b(it) }, listOf(value))

    @Test fun remembersAWrongNumberButNotForAnotherNumber() {
        val ways = mutableMapOf<String, String>()
        fun lost(key: String, value: String, vararg extra: String): Pair<Guide, Cue> {
            val k = Guide(timer, "hi", ways)
            k.look(pad("0"), 1000); k.onTap(t(key, Role.KEY), 1000)
            return k to k.look(pad(value, *extra), 1500)
        }
        val asked = pad("3")
        val (first, _) = lost("3", "3"); first.look(asked, 1550); first.request(asked)
        first.onAnswer(answer("wrong_value", "tap", 11, 1), asked, asked)
        first.look(asked, 1600); first.onTap(t("Backspace", Role.KEY), 1700); first.look(pad("0"), 2100)
        assertEquals("Backspace", (lost("3", "3", "Try now").second as Cue.Point).control.label)
        assertEquals("another number is a new question", Cue.AskAi, lost("4", "4").second)
    }

    @Test fun erasingAWrongNumberNeedsNoAi() {
        val k = Guide(timer, "hi")
        k.look(pad("0"), 1000); k.onTap(t("3", Role.KEY), 1000)
        val asked = pad("3"); assertEquals(Cue.AskAi, k.look(asked, 1500)); k.request(asked)
        k.onTap(t("Backspace", Role.KEY), 1600)
        assertEquals("5", (k.look(pad("0"), 2000) as Cue.Point).control.label)
    }

    @Test fun circlesTheEraseKeyUntilTheWrongNumberIsGone() {
        val k = Guide(timer, "hi")
        k.look(pad("0"), 1000); k.onTap(t("3", Role.KEY), 1000); k.onTap(t("3", Role.KEY), 1100)
        val two = pad("33"); assertEquals(Cue.AskAi, k.look(two, 1500)); k.request(two)
        assertEquals("Backspace", (k.look(two, 1510) as Cue.Point).control.label)
        k.onTap(t("Backspace", Role.KEY), 1600)
        val one = pad("3"); assertEquals("still a wrong number", Cue.AskAi, k.look(one, 2000)); k.request(one)
        k.look(one, 2010); k.onTap(t("Backspace", Role.KEY), 2100)
        assertEquals("5", (k.look(pad("0"), 2500) as Cue.Point).control.label)
    }

    @Test fun aSlowAiDoesNotLeaveHerWaiting() {
        val lesson = contact.copy(steps = contact.steps.drop(1), finish = setOf("x"))
        val k = Guide(lesson, "hi")
        k.look(form(), 1000); k.onType(t("First name", Role.FIELD), 1000); k.look(form(name = true), 3000)
        val other = Screen("c", "", listOf(b("First name", Role.FIELD), b("Topics")))
        k.look(other, 3000); assertEquals(Cue.AskAi, k.look(other, 3700)); k.request(other)
        assertEquals(Cue.Wait, k.look(other, 5000))
        assertEquals("First name", (k.look(other, 7700) as Cue.Point).control.label)
    }

    @Test fun anotherRouteToTheRightScreenNeedsNoAi() {
        val old = Screen("k", "Timer", listOf(b("Pause"), b("Add timer")))
        val k = Guide(timer, "hi")
        k.look(old, 1000); k.onTap(t("Add timer"), 1200)
        assertEquals("5", (k.look(pad("0"), 1700) as Cue.Point).control.label)
    }

    @Test fun sendsHerToTheTeachersTabWithoutTheAi() {
        val lesson = contact.copy(steps = listOf(Step(say("create"), say(""), listOf(Action(false, t("Create contact"), tab = t("Contacts", Role.TAB))))) + contact.steps.drop(1))
        assertEquals(lesson, Lesson.fromJson(lesson.toJson()))
        val k = Guide(lesson, "hi")
        assertEquals("the app opened on another tab", "Contacts", (k.look(organize(), 1000) as Cue.Point).control.label)
        k.onTap(t("Contacts", Role.TAB), 1500)
        assertEquals("create", (k.look(people(), 2000) as Cue.Point).say)
    }

    @Test fun skipsAWelcomeScreenThatDoesNotComeAgain() {
        val lesson = contact.copy(steps = listOf(Step(say("next"), say(""), listOf(Action(false, t("Next"))))) + contact.steps)
        val k = Guide(lesson, "hi")
        k.look(people(), 1000)
        assertEquals("create", (k.look(people(), 1700) as Cue.Point).say)
    }

    @Test fun aSlowScreenGetsTimeToLoad() {
        point(people()); g.onTap(t("Create contact"), now)
        val blank = Screen("c", "", emptyList())
        look(blank); assertEquals(Cue.Wait, look(blank, 1500))
        assertEquals("name", point(form()).say)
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
        look(tip); assertEquals(Cue.AskAi, look(tip, 1600))
        ai(tip, "popup", "tap", 1, 4)
        point(tip); g.onTap(t("Close Popup Window"), now)
        val other = Screen("c", "", listOf(b("Something new")))
        look(other); assertEquals(Cue.AskAi, look(other, 1600))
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
        val asked = people()
        assertEquals(Cue.AskAi, look(asked))
        g.request(asked); g.onAnswer(null, asked, people())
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

    @Test fun aWrongPageIsFixedAtOnceWithoutTheAi() {
        val person = Screen("c", "", listOf(b("Navigate up"), b("Edit contact"), b("Call")))
        point(people()); g.onTap(t("Sunita", Role.ITEM), now)
        val cue = look(person) as Cue.Say
        assertTrue(cue.goBack); assertTrue("पीछे" in cue.say)
        assertEquals("create", point(people()).say)
    }

    @Test fun aWrongPageIsFixedEvenIfThePressWasNotReported() {
        val person = Screen("c", "", listOf("Navigate up", "Edit contact", "Call", "Text", "Block numbers").map { b(it) })
        point(people()); look(person)
        val cue = look(person, 700) as Cue.Say
        assertTrue(cue.goBack); assertEquals("create", point(people()).say); assertEquals(1, g.wrongTurns)
    }

    @Test fun asksTheAiWhenGoingBackDidNotHelp() {
        val saved = Screen("c", "", listOf(b("Navigate up"), b("Edit contact"), b("Call")))
        val other = Screen("c", "", listOf(b("Something"), b("Else"), b("More")))
        point(people()); g.onTap(t("Sunita", Role.ITEM), now); assertTrue(look(saved) is Cue.Say)
        look(other); assertEquals(Cue.AskAi, look(other, 1300))
    }

    @Test fun pressingSaveRightAfterTypingIsNotAWrongTurn() {
        val saved = Screen("c", "", listOf("Navigate up", "Edit contact", "Call", "Text", "Block numbers").map { b(it) })
        point(people()); g.onTap(t("Create contact"), now); point(form())
        g.onType(t("First name", Role.FIELD), now); now += 3000; point(form(name = true))
        g.onType(t("Phone", Role.FIELD), now); g.onTap(t("Save"), now + 300)
        val cue = look(saved)
        assertFalse(cue.toString(), cue is Cue.Say)
        assertEquals(0, g.wrongTurns)
    }

    @Test fun neverCirclesAButtonUnderAnOpenList() {
        fun at(label: String, role: Role, t: Int, right: Int = 900) = Control(label, "", role, 100, t, right, t + 100)
        val page = Screen("c", "Create contact", listOf(at("Save", Role.BUTTON, 0), at("First name", Role.FIELD, 300), at("Phone", Role.FIELD, 900)), canScroll = true)
        val covered = page.under(listOf(Control("", "", Role.BUTTON, 100, 200, 550, 800)))
        assertEquals(listOf("Save", "Phone"), covered.controls.map { it.label })
        point(people()); g.onTap(t("Create contact"), now); point(page); g.onTap(t("Mobile"), now)
        val cue = look(covered.copy(controls = covered.controls + b("Home") + b("Work")), 1500)
        assertFalse(cue.toString(), cue is Cue.Point || cue == Cue.Scroll)
    }

    @Test fun aHalfHiddenSendButtonStillCounts() {
        val chat = Screen("w", "", listOf(Control("Send", "", Role.BUTTON, 0, 0, 100, 100)))
        assertEquals(1, chat.under(listOf(Control("", "", Role.BUTTON, 0, 0, 100, 50))).sendButtons.size)
    }

    @Test fun theAiExplainsASmallQuestionIfItMay() {
        val asks = Screen("c", "", listOf(b("Discard"), b("Save")))
        fun lost(help: Boolean) = Guide(contact.copy(aiHelp = help), "hi").run { look(form(), 1000); onTap(t("Create contact"), 1000); look(form(), 1500); onTap(t("Cancel"), 1600); look(asks, 2600) }
        assertEquals(Cue.AskAi, lost(true))
        assertTrue((lost(false) as Cue.Say).goBack)
    }

    @Test fun doesNotRememberAdviceSheDidNotFollow() {
        val ways = mutableMapOf<String, String>()
        val asks = Screen("c", "", listOf(b("Discard"), b("Save")))
        fun lost() = Guide(contact.copy(aiHelp = true), "hi", ways).apply { look(form(), 1000); onTap(t("Create contact"), 1000); look(form(), 1500); onTap(t("Cancel"), 1600) }
        val first = lost()
        assertEquals(Cue.AskAi, first.look(asks, 2600)); first.request(asks)
        first.onAnswer(answer("popup", "tap", 2, 2), asks, asks)
        assertEquals("Save", (first.look(asks, 2700) as Cue.Point).control.label)
        first.look(form(), 3500)
        assertEquals("she pressed Back instead", Cue.AskAi, lost().look(asks, 2600))
    }

    @Test fun saysWhereSheIsBeforeWhatToDo() {
        point(people()); g.onTap(t("Organize", Role.TAB), now)
        assertEquals("यह 'Organize' है। कोई बात नहीं। 'Contacts' दबाइए।", point(organize()).say)
    }

    @Test fun neverSaysGoBackWithoutKnowingWhereSheCameFrom() {
        val odd = Screen("c", "", listOf(b("Something"), b("Else")))
        fun advice(k: Guide, s: Screen): Cue.Say { now += 500; k.look(s, now); now += 700; k.look(s, now); k.request(s); k.onAnswer(null, s, s, helpOff = true); now += 100; return k.look(s, now) as Cue.Say }
        val fresh = advice(Guide(contact, "en"), odd)
        assertFalse(fresh.goBack); assertTrue("cannot see the right button" in fresh.say)
        val k = Guide(contact, "en"); now += 500; k.look(people(), now); now += 500; k.look(people(), now)
        assertTrue("she was on the right page a moment ago", advice(k, odd).goBack)
    }

    @Test fun skipsATabThatIsAlreadyOpen() {
        val lesson = contact.copy(steps = listOf(Step(say("tab"), say(""), listOf(Action(false, t("Contacts", Role.TAB))))) + contact.steps)
        assertEquals("create", (Guide(lesson, "hi").look(people(), 1000) as Cue.Point).say)
    }
}

class OtherPhoneTest {
    private var now = 10_000L
    private val sent = Shared.write(contact.copy(app = "com.example.contacts"), "contacts")!!
    private val lesson = Shared.read(sent, "new")!!.lesson
    private fun home() = Screen("s", "", listOf(b("खोजें"), b("संपर्क जोड़ें"), b("फ़ोन", Role.TAB), b("संपर्क", Role.TAB, on = true)))
    private fun form(name: Boolean = false, phone: Boolean = false) = Screen("s", "", listOf(b("रद्द करें"), b("सेव करें"), b("नाम", Role.FIELD, filled = name), b("मोबाइल", Role.FIELD, filled = phone)))
    private fun result() = Screen("s", "", listOf(b("कॉल"), b("मैसेज"), b("वीडियो"), b("बदलें")))
    private fun Guide.at(s: Screen, wait: Long = 500): Cue { now += wait; return look(s, now) }
    private fun Guide.ask(s: Screen, control: Int, does: Int, what: String = "on_track") {
        at(s); assertEquals(Cue.AskAi, at(s, 1600))
        assertTrue(request(s).getBoolean("otherPhone"))
        onAnswer(JSONObject(mapOf("what" to what, "do" to if (control == 0) "nothing" else "tap", "control" to control, "resume" to maxOf(does, 1), "does_step" to does, "say" to "AI words $does")), s, s)
    }
    private fun practise(g: Guide) {
        g.ask(home(), 2, 1); assertEquals("संपर्क जोड़ें", (g.at(home()) as Cue.Point).control.label); g.at(home())
        g.onTap(t("संपर्क जोड़ें"), now)
        g.ask(form(), 3, 2); g.at(form()); g.onType(t("नाम", Role.FIELD), now)
        now += 2000; g.ask(form(name = true), 4, 3); g.at(form(name = true)); g.onType(t("मोबाइल", Role.FIELD), now)
        now += 2000; g.ask(form(true, true), 2, 4); g.at(form(true, true)); g.onTap(t("सेव करें"), now)
        g.ask(result(), 0, 0, "finished"); assertTrue(g.finished)
    }

    @Test fun aSharedLessonCarriesNothingPrivate() {
        assertFalse("id" in JSONObject(sent).getJSONArray("steps").getJSONObject(0).keys().asSequence().toSet())
        val person = contact.copy(steps = listOf(Step(say("x"), say(""), listOf(Action(false, Target("Sunita", "", Role.ITEM, forAi = "[private]"))))))
        assertNull("points at one person", Shared.write(person, "contacts"))
    }

    @Test fun refusesFilesThatAreNotSafeLessons() {
        assertNull(Shared.read("hello", "x"))
        assertNull(Shared.read("{}", "x"))
        assertNull(Shared.read(sent.replace("\"app\":\"com.example.contacts\"", "\"app\":\"com.phonepe.app\""), "x"))
        assertNull(Shared.read(sent.replace("\"Save\"", "\"Factory reset\""), "x"))
        assertNull(Shared.read(sent + " ".repeat(Shared.MAX_BYTES), "x"))
    }

    @Test fun learnsTheButtonsOfThisPhoneOnceAndKeepsThem() {
        val first = Guide(lesson, "hi"); practise(first)
        assertEquals(listOf("संपर्क जोड़ें", "नाम", "मोबाइल", "सेव करें"), first.lesson.steps.map { it.actions.single().target.label })
        assertFalse("fully matched", first.lesson.borrowed)
        val saved = Lesson.fromJson(first.lesson.toJson()); assertEquals(first.lesson, saved)

        val second = Guide(saved, "hi")
        assertEquals("AI words 1", (second.at(home()) as Cue.Point).say); second.onTap(t("संपर्क जोड़ें"), now)
        assertEquals("AI words 2", (second.at(form()) as Cue.Point).say); second.onType(t("नाम", Role.FIELD), now); now += 2000
        assertEquals("AI words 3", (second.at(form(name = true)) as Cue.Point).say); second.onType(t("मोबाइल", Role.FIELD), now); now += 2000
        assertEquals("AI words 4", (second.at(form(true, true)) as Cue.Point).say); second.onTap(t("सेव करें"), now)
        assertEquals("no AI the second time", Cue.Done, second.at(result()))
    }

    @Test fun oneQuestionMatchesAWholeForm() {
        val g = Guide(lesson, "hi"); g.ask(home(), 2, 1); g.at(home()); g.onTap(t("संपर्क जोड़ें"), now)
        val f = form(); g.at(f); assertEquals(Cue.AskAi, g.at(f, 700)); g.request(f)
        g.onAnswer(JSONObject("""{"what":"on_track","do":"type","control":3,"resume":2,"does_step":2,"say":"name","also":[{"does_step":3,"control":4},{"does_step":4,"control":2}]}"""), f, f)
        g.at(f); g.onType(t("नाम", Role.FIELD), now); now += 2000
        assertEquals("'मोबाइल' में लिखिए।", (g.at(form(name = true)) as Cue.Point).say); g.onType(t("मोबाइल", Role.FIELD), now); now += 2000
        assertEquals("'सेव करें' दबाइए।", (g.at(form(true, true)) as Cue.Point).say)
    }

    @Test fun movesOnWhenAPressIsNotReportedOnThisPhoneEither() {
        fun hours(on: String) = Screen("k", "", (1..12).map { b("$it बजे", on = "$it" == on) } + listOf(b("पूर्वाह्न"), b("ठीक है")))
        val mins = Screen("k", "", listOf(b("5 बजे")) + (0..11).map { b("${it * 5} मिनट") } + listOf(b("पूर्वाह्न"), b("ठीक है")))
        val taught = contact.copy(borrowed = true, steps = listOf(
            Step(say("five"), say(""), listOf(Action(false, t("5 बजे")))), Step(say("am"), say(""), listOf(Action(false, t("पूर्वाह्न")))), Step(say("ok"), say(""), listOf(Action(false, t("ठीक है"))))))
        val g = Guide(taught, "hi")
        g.at(hours("2")); assertEquals("five", (g.at(hours("2")) as Cue.Point).say)
        g.at(mins); assertEquals("am", (g.at(mins) as Cue.Point).say)
    }

    @Test fun finishesWhenOnlyTheLastPressWasNotReported() {
        val g = Guide(lesson, "hi"); g.ask(home(), 2, 1); g.at(home()); g.onTap(t("संपर्क जोड़ें"), now)
        g.ask(form(), 3, 2); g.at(form()); g.onType(t("नाम", Role.FIELD), now); now += 2000
        g.ask(form(name = true), 4, 3); g.at(form(name = true))
        val early = form(name = true); g.request(early); g.onAnswer(answerFinished(), early, early)
        assertFalse("the AI alone is not enough", g.finished)
        g.onType(t("मोबाइल", Role.FIELD), now); now += 2000
        g.ask(form(true, true), 2, 4); g.at(form(true, true))
        g.ask(result(), 0, 0, "finished"); assertTrue(g.finished)
    }
    private fun answerFinished() = JSONObject(mapOf("what" to "finished", "do" to "nothing", "control" to 0, "resume" to 1, "does_step" to 0, "say" to "x"))

    @Test fun bringsAHalfHiddenBoxIntoViewFirst() {
        val k = Guide(contact, "hi"); k.at(people()); k.onTap(t("Create contact"), now)
        fun box(name: String, tall: Int) = Control(name, role = Role.FIELD, bottom = tall)
        assertEquals(Cue.Scroll, k.at(Screen("c", "", listOf(box("Last name", 150), box("First name", 30), b("Save")), canScroll = true)))
        assertTrue(k.at(Screen("c", "", listOf(box("Last name", 150), box("First name", 150), b("Save")), canScroll = true)) is Cue.Point)
    }

    @Test fun usesTheSameButtonsWhenThePhonesAgree() =
        assertEquals("create", (Guide(lesson, "hi").at(people()) as Cue.Point).say)

    @Test fun saysItNeedsTheInternetInsteadOfSendingHerBack() {
        val g = Guide(lesson, "hi"); val s = home()
        g.at(s); g.at(s, 700); g.request(s); g.onAnswer(null, s, s)
        val cue = g.at(s) as Cue.Say
        assertFalse(cue.goBack); assertTrue("इंटरनेट" in cue.say)
        g.at(s, 7000); assertEquals("tries again by itself", Cue.AskAi, g.at(s, 700))
    }

    @Test fun saysThatAiHelpIsOffInsteadOfBlamingTheInternet() {
        val g = Guide(lesson, "en"); val s = home()
        g.at(s); g.at(s, 700); g.request(s); g.onAnswer(null, s, s, helpOff = true)
        val cue = g.at(s) as Cue.Say
        assertTrue("turn on AI help" in cue.say); assertFalse("internet" in cue.say)
    }

    @Test fun aStepShePressedHerselfIsAskedAboutAgainNextTime() {
        val g = Guide(lesson, "hi"); g.at(home()); g.onTap(t("संपर्क जोड़ें"), now)
        g.ask(form(), 3, 2); g.at(form()); g.onType(t("नाम", Role.FIELD), now); now += 2000
        g.ask(form(name = true), 4, 3); g.at(form(name = true)); g.onType(t("मोबाइल", Role.FIELD), now); now += 2000
        g.ask(form(true, true), 2, 4); g.at(form(true, true)); g.onTap(t("सेव करें"), now)
        g.ask(result(), 0, 0, "finished")
        assertEquals("nothing is lost", 4, g.lesson.steps.size); assertTrue(g.lesson.borrowed)
    }
}

class OnePersonTest {
    private var now = 10_000L
    private fun row(name: String, on: Boolean = false) = Control(name, role = Role.ITEM, on = on, forAi = "[private]")
    private fun chats(vararg names: String, scroll: Boolean = true) = Screen("w", "Chats", names.map { row(it) } + listOf(b("New chat"), b("Camera")), canScroll = scroll, height = 2000)
    private fun chat(name: String, vararg more: Control) = Screen("w", name, listOf(b("Back"), Control(name, forAi = "[private]"), Control("Attach", top = 1850, bottom = 1950), Control("Voice message", top = 1850, bottom = 1950)) + more, words = listOf(Word(name, 100, 160)), height = 2000, titleForAi = "")
    private val send = Control("Send", top = 1850, bottom = 1950)
    private val menu = Screen("w", "", listOf(b("Document"), b("Gallery"), b("Location"), b("Close")), height = 2000)
    private val photos = Screen("w", "", listOf(row("Photo taken 1 May"), row("Photo taken 2 May"), row("Photo taken 3 May"), b("Albums"), b("Cancel")), height = 2000)
    private fun preview(vararg chip: String) = Screen("w", "", listOf(b("Crop"), b("Draw"), b("Add text"), send), words = chip.map { Word(it, 1860, 1940) }, height = 2000)

    private fun taught(): Lesson {
        val r = Recorder("w", "WhatsApp")
        fun tap(name: String, s: Screen) = r.onTap(Target.of(s.controls.first { it.label == name }, s))
        val c = chats("Ramesh", "Sunita"); r.onScreen(c, 0); tap("Sunita", c); r.onScreen(chat("Sunita"), 2000)
        tap("Attach", chat("Sunita")); r.onScreen(menu, 4000); tap("Gallery", menu); r.onScreen(photos, 6000)
        tap("Photo taken 2 May", photos); r.onScreen(preview("Sunita"), 8000); tap("Send", preview("Sunita")); r.onScreen(chat("Sunita", b("Forward")), 10_000)
        val sent = r.request(listOf("hi"))
        assertFalse("the name never leaves the phone", "Sunita" in sent.toString())
        assertEquals(listOf("person", "", "", "own", ""), sent.getJSONArray("events").objects().filter { it.getString("kind") == "tap" }.map { it.optString("choice") })
        val a = JSONObject().put("status", "ready").put("goal", JSONObject(say("g"))).put("success", JSONObject(say("s"))).put("ignored", org.json.JSONArray())
            .put("steps", org.json.JSONArray(listOf("E2", "E4", "E6", "E8", "E10").map { JSONObject().put("say", JSONObject(say("step $it"))).put("why", JSONObject(say("y"))).put("events", org.json.JSONArray(listOf(it))) }))
        return (r.lessonFrom(a, "id") as Recorder.Draft.Ready).lesson
    }
    private fun Guide.at(s: Screen, wait: Long = 500): Cue { now += wait; look(s, now); now += wait; return look(s, now) }
    private fun Guide.press(name: String, s: Screen) = onTap(Target.of(s.controls.first { it.label == name }, s), now)
    private fun toPreview(g: Guide) {
        val c = chats("Asha", "Sunita"); g.at(c); g.press("Sunita", c); g.at(chat("Sunita")); g.press("Attach", chat("Sunita"))
        g.at(menu); g.press("Gallery", menu)
        assertEquals("she picks her own", Cue.Say("step E8"), g.at(photos)); g.press("Photo taken 3 May", photos)
    }

    @Test fun aPausedLessonStillCoversSendForEveryoneElse() {
        val g = Guide(taught(), "en"); val c = chats("Asha", "Sunita"); g.at(c); g.press("Sunita", c); g.at(chat("Sunita"))
        g.interrupt()
        assertEquals("another chat", listOf(send), g.covered(chat("Asha", send)))
        assertEquals("someone else as well", listOf(send), g.covered(preview("Sunita, Ramesh")))
        assertEquals("no name to go by after a pause", listOf(send), g.covered(preview()))
        assertTrue("her own chat", g.covered(chat("Sunita", send)).isEmpty())
        assertTrue("only for 'Sunita'" in g.notWhilePaused())
    }

    @Test fun aRescueNeverSendsThePrivateSpokenName() {
        for (language in listOf("hi", "en")) {
            val g = Guide(taught(), language)
            toPreview(g)
            val request = g.request(preview("Sunita")).toString()
            assertFalse(request, "Sunita" in request)
            assertFalse(request, "Photo taken" in request)
        }
    }

    @Test fun sendsToThatPersonOnly() {
        val lesson = taught()
        assertEquals("Sunita", lesson.person); assertEquals(lesson, Lesson.fromJson(lesson.toJson()))
        assertNull("cannot be sent to another phone", Shared.write(lesson, "messages"))
        val g = Guide(lesson, "en"); val c = chats("Asha", "Sunita")
        val first = g.at(c) as Cue.Point; assertEquals("Sunita", first.control.label); assertEquals("Choose 'Sunita'.", first.say)
        toPreview(g)
        assertEquals("Send", (g.at(preview("Sunita")) as Cue.Point).control.label); assertTrue(g.covered(preview("Sunita")).isEmpty())
        g.press("Send", preview("Sunita")); assertEquals(Cue.Done, g.at(chat("Sunita", b("Forward"))))
    }

    @Test fun coversSendInTheWrongChat() {
        val g = Guide(taught(), "en"); val c = chats("Asha", "Sunita"); g.at(c); g.press("Asha", c)
        val wrong = chat("Asha", send)
        val cue = g.at(wrong) as Cue.Say; assertTrue(cue.goBack); assertTrue("This is not 'Sunita'" in cue.say)
        assertEquals(listOf(send), g.covered(wrong))
        assertEquals("Sunita", (g.at(c) as Cue.Point).control.label)
    }

    @Test fun coversSendWhenSomeoneElseIsAddedToo() {
        val g = Guide(taught(), "en"); toPreview(g)
        for (chip in listOf("Sunita, Ramesh", "Sunita and 2 others")) { assertEquals(chip, listOf(send), g.covered(preview(chip))); assertTrue("Someone else is chosen" in (g.at(preview(chip)) as Cue.Say).say) }
        val two = Screen("w", "Send to", listOf(row("Sunita", on = true), row("Ramesh", on = true), send), height = 2000)
        assertEquals(listOf(send), g.covered(two))
        assertTrue(g.covered(two.copy(controls = listOf(row("Sunita", on = true), row("Ramesh"), send))).isEmpty())
    }

    /**
     * This test used to want Send covered on a photo page that names nobody at all. The photo pages of WhatsApp and Instagram often do not,
     * so the learner was told to go back for ever. Opened straight from the right chat such a page is trusted again, with a spoken reminder.
     * What speaks for someone else still covers Send: another person seen in the list, one more person, another chat, a pause, or an unknown start.
     * In real use Send was also covered after "View once" was pressed and for a user name that nobody could place. Neither says that the person
     * changed, and there was no way on, so the chat is remembered now and an unknown name is read out instead.
     */
    @Test fun socialAppsCoverSendWhenAnythingSpeaksAgainstTheRecipient() {
        for (app in listOf("com.whatsapp", "com.whatsapp.w4b", "com.instagram.android")) {
            fun page(vararg chips: String) = preview(*chips).copy(app = app)
            val g = Guide(taught().copy(app = app), "en")
            toPreview(g)
            for (chips in listOf(listOf("Asha"), listOf("Sunita", "Asha"), listOf("Sunita", "Asha Rao"), listOf("Sunita", "+1"), listOf("+1"), listOf("Sunita and 2 others")))
                assertEquals("$app $chips", listOf(send), g.covered(page(*chips.toTypedArray())))
            assertEquals("a chat headed by someone else", listOf(send), g.covered(page().copy(words = listOf(Word("Asha", 100, 160)))))
            assertTrue(g.covered(page("Sunita")).isEmpty())
            assertTrue("names nobody", g.covered(page()).isEmpty())
            assertTrue("the app's own words are no names", g.covered(page("Crop", "0:15")).isEmpty())
            assertTrue("First check that it is for 'Sunita'" in (g.at(page()) as Cue.Point).say)

            assertTrue("an unknown name", g.covered(page("sunita_99")).isEmpty())
            assertTrue("It says 'sunita_99' here. Send only if that is 'Sunita'" in (g.at(page("sunita_99")) as Cue.Point).say)

            g.press("Crop", page()); g.look(page(), now)
            assertTrue("a press on the photo page changes nobody", g.covered(page()).isEmpty())
            val left = Guide(taught().copy(app = app), "en"); toPreview(left); left.interrupt(leftTheApp = true)
            assertTrue("after a question from the phone", left.covered(page()).isEmpty())
            g.at(chats("Asha", "Sunita").copy(app = app)); g.at(page())
            assertEquals("back at the list", listOf(send), g.covered(page()))
            assertEquals("an unknown start", listOf(send), Guide(taught().copy(app = app), "en").apply { at(page()) }.covered(page()))
            val paused = Guide(taught().copy(app = app), "en"); toPreview(paused); paused.interrupt()
            assertEquals("after a pause", listOf(send), paused.covered(page()))
        }
    }

    @Test fun sendIconsStayCoveredWhenTheLabelIsMissingOrLocalised() {
        val g = Guide(taught(), "en")
        for (id in listOf("send", "sendButton", "media_send_button", "row_thread_composer_button_send")) {
            val icon = Control("→", id, Role.ITEM, symbol = true)
            assertEquals(listOf(icon), g.covered(chat("Asha", icon)))
        }
        assertTrue(g.covered(chat("Asha", row("Send"), Control("Sender", "sender_name"))).isEmpty())
    }

    @Test fun aMessageThatMentionsTheNameProvesNothing() {
        val g = Guide(taught(), "en"); val c = chats("Asha", "Sunita"); g.at(c); g.press("Asha", c)
        val wrong = chat("Asha", row("Sunita"), send).copy(texts = listOf("Sunita", "Is Sunita home?"))
        g.look(wrong, now); assertEquals(listOf(send), g.covered(wrong))
    }

    @Test fun trustsTheRightChatOnScreensWithoutTheNameUntilSomeoneElseIsChosen() {
        val g = Guide(taught(), "en"); toPreview(g)
        val bare = preview()
        val cue = g.at(bare) as Cue.Point; assertEquals("Send", cue.control.label); assertTrue("First check that it is for 'Sunita'" in cue.say)
        g.press("Crop", bare); g.look(bare, now); assertTrue(g.covered(bare).isEmpty())
        // Someone else is added from a list of people, and the page itself does not say so.
        val more = Screen("w", "", listOf(row("Asha"), row("Sunita", on = true), row("Ramesh"), b("Done")), height = 2000)
        g.look(more, now); g.press("Asha", more); g.look(bare, now); assertEquals(listOf(send), g.covered(bare))
    }

    @Test fun worksInAppsThatReportNoPresses() {
        val r = Recorder("w", "Messages")
        r.onScreen(chats("Meena", "Sunita", "Asha"), 0); r.onScreen(chat("Sunita"), 3000)
        val first = r.request(listOf("hi")).getJSONArray("events").getJSONObject(1)
        assertEquals("tap", first.getString("kind")); assertEquals("person", first.getString("choice"))

        val g = Guide(taught(), "en"); val c = chats("Asha", "Sunita"); g.at(c)
        val wrong = chat("Asha", send)
        assertTrue("This is not 'Sunita'" in (g.at(wrong, 700) as Cue.Say).say); assertEquals(listOf(send), g.covered(wrong))
        g.at(c); g.at(chat("Sunita")); assertTrue(g.covered(chat("Sunita", send)).isEmpty())
        g.at(wrong); assertEquals("another chat after the right one", listOf(send), g.covered(wrong))
        g.at(chat("Sunita")); g.at(c); g.at(preview()); assertEquals("been back at the list", listOf(send), g.covered(preview()))
    }

    @Test fun twoPeopleWithTheSameNameNeedAHuman() {
        val cue = Guide(taught(), "en").at(chats("Sunita", "Sunita", "Asha")) as Cue.Say
        assertTrue("more than one" in cue.say)
    }

    @Test fun findsThePersonFurtherDownWithoutTheAi() {
        val cue = Guide(taught(), "en").at(chats("Asha", "Meena", "Lata")) as Cue.Say
        assertTrue(cue.scroll && "Look for 'Sunita'" in cue.say)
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

    private val alarms = Screen("c", "Alarm", listOf(b("8:30 AM"), b("Add alarm"), b("Clock", Role.TAB), b("Timer", Role.TAB)))
    private fun picker(hour: String) = Screen("c", "", (1..12).map { b("$it o'clock", on = "$it" == hour) } + listOf(b("AM"), b("PM"), b("Cancel"), b("OK")))
    private fun minutes(hour: String) = Screen("c", "", listOf(b("$hour o'clock")) + (0..11).map { b("${it * 5} minutes") } + listOf(b("AM"), b("PM"), b("Cancel"), b("OK")))
    private val set = Screen("c", "Alarm", listOf(b("6:00 AM"), b("Delete"), b("Sunday"), b("Monday"), b("Add alarm"), b("Clock", Role.TAB), b("Timer", Role.TAB)))

    private fun alarmLesson(): Lesson {
        val r = Recorder("c", "Clock")
        r.onScreen(alarms, 0); r.onTap(t("Add alarm")); r.onScreen(picker("1"), 1000); r.onScreen(minutes("6"), 3000); r.onScreen(set, 5000)
        assertEquals(listOf("screen", "tap", "screen", "missed", "screen", "missed", "screen"), r.request(listOf("hi")).getJSONArray("events").objects().map { it.getString("kind") })
        val a = answer(listOf("E2"), listOf("E4"), listOf("E6")).put("pressed", org.json.JSONArray(listOf(JSONObject(mapOf("id" to "E4", "label" to "6 o'clock")), JSONObject(mapOf("id" to "E6", "label" to "OK")))))
        assertNull("a button that was not there", r.lessonFrom(JSONObject(a.toString().replace("\"OK\"", "\"Buy\"")), "id"))
        return (r.lessonFrom(a, "id") as Recorder.Draft.Ready).lesson
    }

    @Test fun findsPressesThePhoneDidNotReport() =
        assertEquals(listOf("Add alarm", "6 o'clock", "OK"), alarmLesson().steps.flatMap { it.actions }.map { it.target.label })

    @Test fun movesOnWhenHerPressIsNotReported() {
        val g = Guide(alarmLesson(), "hi")
        fun at(s: Screen, now: Long) = g.look(s, now)
        at(alarms, 1000); g.onTap(t("Add alarm"), 1500)
        at(picker("1"), 2000); assertEquals("6 o'clock", (at(picker("1"), 2500) as Cue.Point).control.label)
        at(minutes("6"), 3000); assertEquals("OK", (at(minutes("6"), 3500) as Cue.Point).control.label)
        assertEquals(Cue.Done, listOf(at(set, 4000), at(set, 4500)).last())
    }

    @Test fun aWrongHourIsNotMistakenForTheRightOne() {
        val g = Guide(alarmLesson(), "hi")
        g.look(alarms, 1000); g.onTap(t("Add alarm"), 1500); g.look(picker("1"), 2000); g.look(picker("1"), 2500)
        g.look(minutes("7"), 3000)
        assertEquals(Cue.AskAi, g.look(minutes("7"), 3700))
    }

    @Test fun dialledNumbersAreOneStepAndNeverRecorded() {
        val pad = Screen("c", "", (0..9).map { b("$it", Role.KEY) } + b("Phone Number") + b("dial"))
        val r = Recorder("c", "Phone")
        r.onScreen(pad, 0); r.onType(t("number", Role.FIELD)); r.onType(t("Phone Number")); r.onType(t("number", Role.FIELD)); r.onTap(t("dial")); r.onScreen(set, 3000)
        val lesson = (r.lessonFrom(answer(listOf("E2"), listOf("E3")), "id") as Recorder.Draft.Ready).lesson
        assertEquals(listOf("Phone Number", "dial"), lesson.steps.flatMap { it.actions }.map { it.target.label })
        val g = Guide(lesson, "hi")
        g.look(pad, 1000); g.onTap(t("5", Role.KEY), 1500); g.onType(t("Phone Number"), 1510)
        assertEquals("still dialling", "Phone Number", (g.look(pad, 2500) as Cue.Point).control.label)
        assertEquals("dial", (g.look(pad, 3600) as Cue.Point).control.label)
    }

    @Test fun aTapReportedLateIsNotCountedTwice() {
        val r = Recorder("c", "Clock")
        r.onScreen(alarms, 0); r.onScreen(picker("1"), 3000); r.onTap(t("Add alarm"), 3200); r.onScreen(set, 6000)
        assertEquals(listOf("screen", "tap", "screen", "missed", "screen"), r.request(listOf("hi")).getJSONArray("events").objects().map { it.getString("kind") })
    }

    @Test fun scrollingIsNotAPress() {
        val r = Recorder("c", "Settings")
        fun list(vararg n: String) = Screen("c", "", (listOf("Search") + n).map { b(it) }, canScroll = true)
        r.onScreen(list("Wi-Fi", "Apps", "Battery"), 0); r.onScroll(1000); r.onScreen(list("Battery", "Sound", "Display"), 1100)
        r.onTap(t("Display")); r.onScreen(Screen("c", "Display", listOf(b("Text"), b("Dark"), b("Back"))), 2000)
        val lesson = (r.lessonFrom(answer(listOf("E3")), "id") as Recorder.Draft.Ready).lesson
        assertTrue("remembers that the teacher scrolled", lesson.steps[0].actions[0].below)
        val g = Guide(lesson, "hi"); g.look(list("Wi-Fi", "Apps", "Battery"), 1000)
        assertEquals("no AI needed", Cue.Scroll, g.look(list("Wi-Fi", "Apps", "Battery"), 1400))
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

    @Test fun onlyTheAppsOwnWordsAreSafe() {
        val v = Vocabulary(listOf("Save", "End call", "Quick contact for %1\$s", "%1\$s %2\$s", "Call %s from %s", "Mobile"))
        assertEquals("End call", v.safe("End call"))
        assertEquals("SAVE", v.safe("SAVE"))
        assertEquals("Quick contact for [private]", v.safe("Quick contact for Asha"))
        assertEquals("Call [private] from Mobile", v.safe("Call Asha Rao from Mobile"))
        assertEquals("[private]", v.safe("Asha Rao"))
        assertEquals("[private]", v.safe("Mummy, please save the date"))
    }

    @Test fun namesNeverReachTheAi() {
        val row = Control("Sunita", role = Role.ITEM, forAi = "[private]")
        val call = Screen("c", "Sunita", listOf(row, b("End call"), b("Mute")), listOf("Sunita"), titleForAi = "", textsForAi = emptyList())
        val r = Recorder("c", "Phone").apply { onScreen(call, 0); onTap(Target.of(row, call)); onScreen(people(), 1000) }
        assertFalse("Sunita" in r.request(listOf("hi")).toString())
        val lesson = (r.lessonFrom(answer(listOf("E2")), "id") as Recorder.Draft.Ready).lesson
        assertEquals("the phone itself still knows whom to press", "Sunita", lesson.steps[0].actions[0].target.label)
        val g = Guide(lesson, "hi"); g.onTap(Target.of(row, call), 1)
        assertFalse("Sunita" in g.request(call).toString())
    }

    @Test fun findsTheRightOneOfTwoButtonsWithTheSameName() {
        val s = Screen("s", "Text", listOf(Control("Make larger", top = 1), Control("Make larger", top = 2)))
        assertEquals(2, Target.of(s.controls[1], s).find(s)?.top)
    }
}
