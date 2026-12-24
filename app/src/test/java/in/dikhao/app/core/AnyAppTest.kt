package `in`.dikhao.app.core

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A chat app drawn as many new ones are: rows full of extra words, icons without names, and presses that are never reported. */
class AnyAppTest {
    private val hidden = Vocabulary.HIDDEN
    private var now = 10_000L

    private fun button(label: String, top: Int = 100) = Control(label, "", Role.BUTTON, 900, top, 1000, top + 100)
    private fun row(name: String, news: String, n: Int) = Control("$name, $news, 2h", "row", Role.ITEM, 0, 400 + n * 200, 1080, 580 + n * 200, forAi = hidden, within = listOf(name, news, "2h"))
    private fun inbox(vararg first: String) = Screen("i", "me_123", (first.toList() + listOf("Farida", "Ravi", "Zoya")).mapIndexed { n, p -> row(p, "Active now", n) } +
        listOf(button("Back"), button("New message"), button("Search"), Control("(thread camera)", "cam", Role.BUTTON, forAi = "(thread camera)")), canScroll = true, titleForAi = hidden, height = 2400)
    private fun chat(name: String) = Screen("i", name, listOf(button("Back"), button("Voice call"), button("Video call"), button("Gallery", 2200), button("Open camera", 2200), button("Message...", 2200)),
        titleForAi = hidden, words = listOf(Word(name, 120, 180), Word("Active now", 185, 220)), height = 2400, canScroll = true)
    private val camera = Screen("i", "", listOf(button("Close"), button("Flash"), button("Shutter", 2000), button("Flip camera")), height = 2400)

    /** The teacher opens a chat, then the camera. [reported] says whether Android told us about the first press. */
    private fun taught(reported: Boolean): Lesson {
        val r = Recorder("i", "Any chat")
        r.onScreen(inbox("Asha"), 0)
        if (reported) r.onTap(Target.of(inbox("Asha").controls[0], inbox("Asha")), 1500)
        r.onScreen(chat("Asha"), 2000); r.onTap(Target("Open camera", "", Role.BUTTON), 3500); r.onScreen(camera, 4000)
        val events = r.request(listOf("en")).getJSONArray("events").objects()
        assertEquals("person", events[1].getString("choice"))
        assertFalse("no name is sent", events.toString().contains("Asha"))
        fun w(s: String) = JSONObject(mapOf("en" to s))
        fun step(id: String, s: String) = JSONObject().put("events", JSONArray(listOf(id))).put("say", w(s)).put("why", w("x"))
        val answer = JSONObject().put("status", "ready").put("goal", w("g")).put("success", w("s")).put("ignored", JSONArray()).put("steps", JSONArray(listOf(step("E2", "who"), step("E4", "camera"))))
        return (r.lessonFrom(answer, "1") as Recorder.Draft.Ready).lesson.let { Lesson.fromJson(it.toJson()) }
    }
    private val feed = Screen("i", "", listOf("Create", "Notifications", "Home", "Reels", "Like", "Comment", "Repost").map { button(it) }, height = 2400)
    private fun kinds(r: Recorder) = r.request(listOf("en")).getJSONArray("events").objects().map { it.getString("kind") + it.optString("choice") }

    /** As recorded from the real Instagram: the list keeps being redrawn, and opening a chat is never reported. */
    @Test fun aPersonIsNoticedEvenIfTheListNeverHoldsStill() {
        val r = Recorder("i", "Any chat")
        fun list(more: String) = inbox("Asha").let { s -> s.copy(controls = s.controls + button(more)) }
        r.onScreen(feed, 0); r.onTap(Target("Home", "", Role.BUTTON), 2000); r.onScreen(feed.copy(controls = feed.controls + button("Loading")), 2100)
        r.onScreen(list("Requests"), 2500); r.onScroll(2600); r.onScreen(list("New"), 3300); r.onScroll(3900); r.onScreen(list("Requests"), 4000)
        r.onScreen(chat("Asha"), 4400)
        r.onTap(Target("Open camera", "", Role.BUTTON), 6000); r.onScreen(camera, 6400)
        assertEquals(listOf("tap", "tapperson", "tap"), kinds(r).filter { it != "screen" })
    }

    private fun bar(open: String) = listOf("Home", "Reels", "(direct tab)", "(search tab)", "Profile").mapIndexed { n, l -> Control(l, l, Role.BUTTON, n * 216, 2250, n * 216 + 216, 2390, on = l == open) }

    /** The real recording from a phone, event by event: a press reported late, a page that slides over, and a small menu. */
    @Test fun nothingIsLostFromARealInstagramRecording() {
        val r = Recorder("i", "Any chat")
        fun page(vararg l: String, title: String = "") = Screen("i", title, l.map { button(it) }, height = 2400)
        val home = Screen("i", "", listOf(button("Create"), button("Notifications")) + bar(""), height = 2400)
        val list = inbox("Asha").let { s -> s.copy(title = "", titleForAi = "", controls = s.controls.filter { it.role == Role.ITEM } + listOf(button("New Message"), button("Requests")) + bar("(direct tab)")) }
        r.onScreen(home, 0); r.onScreen(list, 3000); r.onTap(Target.of(home.controls.first { it.label == "(direct tab)" }, home), 4200)
        r.onScreen(chat("Asha"), 6000); r.onTap(Target("Open camera", "", Role.BUTTON), 8000)
        r.onScreen(page("Effects", "(camera home)", "Flash", "Shutter", "Gallery", "Switch"), 9000)
        r.onScreen(page("Effects", "Gallery", "Switch", "(gallery cancel)", "Camera settings", "Many"), 11000)
        r.onScreen(page("(gallery cancel)", "Camera settings", "Many", "Take one"), 11300)
        val ready = arrayOf("Text", "Stickers", "Draw", "(overflow)", "Back", "Send")
        r.onScreen(page("View once", *ready), 14000); r.onScreen(page("View once", *ready, "Tip"), 15500)
        val menu = Screen("i", "", listOf("View once", "View twice").map { Control(it, "context_menu_item", Role.ITEM, on = it == "View once") }, height = 2400)
        r.onScreen(menu, 16200); r.onTap(Target.of(menu.controls[1], menu), 18000); r.onScreen(page("View twice", *ready), 18300)
        r.onScreen(chat("Asha"), 21000)
        assertEquals(listOf("tap", "tapperson", "tap", "missed", "missed", "missed", "tap", "missed"), kinds(r).filter { it != "screen" })
        val tapped = r.request(listOf("en")).getJSONArray("events").objects().filter { it.getString("kind") == "tap" }.map { it.getString("label") }
        assertEquals(listOf("(direct tab)", hidden, "Open camera", "View twice"), tapped)
    }

    @Test fun theBottomBarDoesNotMakeTwoPagesAlike() {
        val a = Screen("i", "", listOf(button("Create"), button("Notifications")) + bar("Home"), height = 2400)
        val b = Screen("i", "", listOf(button("New Message"), button("Requests")) + bar("(direct tab)"), height = 2400)
        assertEquals(0.0, likeness(pageOf(a), b)!!, 0.0)
    }

    @Test fun aChoiceBesideSendIsNotAPerson() {
        val r = Recorder("i", "Any chat")
        val menu = Screen("i", "", listOf("View once", "Keep in chat", "Look twice").mapIndexed { n, l -> Control(l, "menu", Role.ITEM, 0, 900 + n * 100, 500, 990 + n * 100, forAi = if (n == 2) hidden else l) } + button("Back"), height = 2400)
        val ready = Screen("i", "", listOf(button("Text"), button("Draw"), button("Stickers"), button("Send", 2200)), words = listOf(Word("Look twice", 2210, 2290)), height = 2400)
        r.onScreen(menu, 0); r.onTap(Target.of(menu.controls[2], menu), 1500); r.onScreen(ready, 2000)
        assertEquals(listOf("tapown"), kinds(r).filter { it != "screen" })
    }

    private fun Guide.at(s: Screen, wait: Long = 800): Cue { now += wait; return look(s, now) }

    @Test fun theRowIsKnownByItsNameWhateverElseItSays() = listOf(true, false).forEach { reported ->
        val lesson = taught(reported)
        assertEquals("Asha", lesson.person)
        val g = Guide(lesson, "en")
        val cue = g.at(inbox("Asha")) as Cue.Point
        assertTrue(cue.control.isAbout("Asha"))
        g.onTap(Target.of(cue.control, inbox("Asha")), now)
        assertEquals("Open camera", (g.at(chat("Asha")) as Cue.Point).control.label)
        assertEquals(0, g.wrongTurns)
    }

    @Test fun neverLooksForAButtonOnAnotherPage() {
        val g = Guide(taught(true), "en")
        g.at(inbox("Asha")); g.onTap(Target.of(inbox("Asha").controls[0], inbox("Asha")), now); g.at(chat("Asha"))
        // She is back on the list, which can scroll and has a camera of its own.
        g.at(inbox("Asha"))
        val cue = g.at(inbox("Asha"), 1500)
        assertTrue(cue.toString(), cue is Cue.Point && cue.control.isAbout("Asha"))
    }

    @Test fun someoneFurtherDownIsLookedForInTheList() {
        val g = Guide(taught(true), "en")
        g.at(inbox())
        assertTrue((g.at(inbox(), 1500) as Cue.Say).scroll)
    }

    @Test fun anotherChatIsNotTakenForTheRightOne() {
        val g = Guide(taught(true), "en")
        g.at(inbox("Asha")); g.onTap(Target.of(inbox("Asha").controls[1], inbox("Asha")), now)
        g.at(chat("Farida")); val cue = g.at(chat("Farida"), 1500)
        assertFalse(cue.toString(), cue is Cue.Point && cue.control.label == "Open camera")
    }

    @Test fun aListIsSeenFromItsShape() {
        val rows = (0..4).map { Control("p$it", "", Role.BUTTON, 0, 300 + it * 180, 1080, 460 + it * 180) }
        val others = listOf(button("Send"), Control("Search", "", Role.BUTTON, 40, 150, 1040, 260))
        assertEquals(rows.toSet(), rowsIn(rows + others))
        assertTrue(rowsIn(rows.take(2) + others).isEmpty())
        val grid = (0..5).map { Control("g$it", "", Role.BUTTON, it % 3 * 360, 300 + it / 3 * 360, it % 3 * 360 + 350, 650 + it / 3 * 360) }
        assertEquals(grid.toSet(), rowsIn(grid))
    }

    @Test fun newsInAButtonsNameDoesNotHideIt() {
        val s = Screen("i", "", listOf(Control("Inbox, 5 unread"), Control("5 minutes"), Control("Home")))
        assertEquals("Inbox, 5 unread", Target("Inbox", "", Role.BUTTON).find(s)?.label)
        assertNull(Target("10 minutes", "", Role.BUTTON).find(s))
    }
}
