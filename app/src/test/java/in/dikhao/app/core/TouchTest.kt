package `in`.dikhao.app.core

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** One touch is one press. Nothing is lost, nothing is guessed, and what the app keeps to itself is asked. */
class TouchTest {
    private val hidden = Vocabulary.HIDDEN
    private val r = Recorder("i", "Any app")
    private fun button(label: String, top: Int = 300) = Control(label, "", Role.BUTTON, 900, top, 1000, top + 100)
    private fun page(vararg l: String, title: String = "", texts: List<String> = emptyList()) = Screen("i", title, l.map { button(it) }, texts, height = 2400)
    private fun bar(open: String) = listOf("Home", "Reels", "Inbox", "Find", "Profile").mapIndexed { n, l -> Control(l, l, Role.BUTTON, n * 216, 2250, n * 216 + 216, 2390, on = l == open) }
    private fun row(name: String, news: String, n: Int) = Control("$name, $news, 2h", "row", Role.ITEM, 0, 400 + n * 200, 1080, 580 + n * 200, forAi = hidden, within = listOf(name, news, "2h"))
    private val feed = Screen("i", "", listOf(button("Create"), button("Notifications")) + bar("Home"), height = 2400)
    private fun inbox(news: String = "Active now") = Screen("i", "", listOf("Asha", "Farida", "Ravi").mapIndexed { n, p -> row(p, news, n) } + listOf(button("New message"), button("Requests")) + bar("Inbox"), height = 2400, canScroll = true)
    private fun chat(vararg texts: String) = Screen("i", "Asha", listOf(button("Back"), button("Audio call"), button("Video call"), button("Open camera", 2200), button("Stickers", 2200)), texts.toList(), titleForAi = hidden,
        words = listOf(Word("Asha", 120, 180), Word("Active now", 185, 220)), height = 2400)
    private val camera = page("Effects", "Flash", "Shutter", "Gallery", "Switch")
    private val tray = page("(gallery cancel)", "Camera settings", "Many", "Take one")
    private val ready = page("View once", "Text", "Draw", "Back", "Send")
    private val menu = Screen("i", "", listOf("View once", "View twice").map { Control(it, "entry", Role.ITEM, on = it == "View once") }, height = 2400)

    /** The phone looks just as the touch happens, as [GuideService] does. */
    private fun touch(s: Screen, now: Long) { r.onScreen(s, now); r.onTouch(now) }
    private fun tap(s: Screen, label: String) = Target.of(s.controls.first { it.label.startsWith(label) }, s)
    private fun kinds() = r.request(listOf("en")).getJSONArray("events").objects().map { it.getString("kind") + it.optString("choice") }.filter { it != "screen" }
    private fun labels() = r.request(listOf("en")).getJSONArray("events").objects().filter { it.getString("kind") == "tap" }.map { it.getString("label") }

    @Test fun aWholeTaskIsKeptWhenTheAppReportsAlmostNothing() {
        r.onScreen(feed, 0)
        // Reported late, when the list is already there and refreshing.
        touch(feed, 2000); r.onScreen(inbox(), 2300); r.onScreen(inbox("Typing"), 2700); r.onTap(tap(feed, "Inbox"), 3200); r.onScreen(inbox(), 3400)
        touch(inbox(), 3900); r.onScroll(4000); r.onScreen(chat(), 4300)
        touch(chat(), 6000); r.onTap(tap(chat(), "Open camera"), 6100); r.onScreen(camera, 6500)
        // The gallery slides over bit by bit.
        touch(camera, 8000); r.onScreen(page("Effects", "Gallery", "Switch", "(gallery cancel)"), 8200); r.onScreen(tray, 8500)
        touch(tray, 10000); r.onScreen(ready, 10400)
        touch(ready, 12000); r.onScreen(menu, 12200)
        touch(menu, 13000); r.onTap(tap(menu, "View twice"), 13100); r.onScreen(page("View twice", "Text", "Draw", "Back", "Send"), 13400)
        touch(page("View twice", "Text", "Draw", "Back", "Send"), 15000); r.onScreen(chat("Sending…"), 15600)
        r.close()
        assertEquals(8, r.actions)

        val asked = generateSequence { r.unsure() }.map { u ->
            val said = "${u.number}: ${u.earlier} ? ${u.guess?.label}"
            // The guess is right each time but for the photo, which has no telling name.
            r.itWas(u, u.guess ?: u.page.controls.first { it.label == "Take one" }); said
        }.toList()
        assertEquals(listOf("4: Open camera ? Gallery", "5: Gallery ? null", "6: Take one ? View once", "8: View twice ? Send"), asked)
        assertEquals(listOf("tap", "tapperson", "tap", "tap", "tap", "tap", "tap", "tap"), kinds())
        assertEquals(listOf("Inbox", hidden, "Open camera", "Gallery", "Take one", "View once", "View twice", "Send"), labels())
        assertFalse(r.request(listOf("en")).toString().contains("Asha"))
    }

    /** The phone also says where the finger was, as Android 13 and newer do. */
    @Test fun aFingerThatMovesTheListPressesNothing() {
        // As in Settings: the heading and the picture beside it go away while the list moves, so the page around the list changes too.
        fun list(by: Int) = Screen("s", if (by == 0) "Settings" else "", listOfNotNull(button("Profile picture").takeIf { by == 0 }, button("Search").takeIf { by == 0 }, button("Look for").takeIf { by > 0 }, button("Up").takeIf { by > 0 }) +
            (0 until 20).map { Control("Entry ${'a' + it}", "", Role.ITEM, 0, 600 + it * 200 - by, 1080, 800 + it * 200 - by) }.filter { it.top in 300..2200 }, canScroll = true, height = 2400)
        fun scrolled(s: Screen, label: String, at: Long, vararg by: Int) {
            val on = s.controls.first { it.label == label }
            r.onScreen(s, at); r.onTouch(at, Place(on)); r.onScroll(at + 60)
            by.forEachIndexed { n, b -> r.onScreen(list(b), at + 120 + n * 400) }
        }
        scrolled(list(0), "Entry d", 1000, 300, 700, 900)
        r.close(); assertEquals(0, r.actions)
        // Someone who holds the finger still before moving it.
        r.onScreen(list(900), 5000); r.onTouch(5000, Place(list(900).controls.first { it.label == "Entry h" })); r.onScroll(7200); r.onScreen(list(300), 7300)
        r.close(); assertEquals(0, r.actions)
        // Pressing a row opens a page, whose list also reports scrolling when it opens.
        val open = list(900).controls.first { it.label == "Entry h" }
        r.onScreen(list(900), 9000); r.onTouch(9000, Place(open)); r.onScroll(9100)
        r.onScreen(Screen("s", "Entry h", listOf(button("Back"), button("Bright"), button("Dark"), button("Sleep")), height = 2400), 9400)
        r.close(); assertEquals(1, r.actions); assertEquals(null, r.unsure())
    }

    @Test fun sendIsAPressThoughTheMessagesMoveUp() {
        // The messages move up together, and Send turns into another button.
        fun chat(by: Int, vararg low: String) = Screen("i", "", (0 until 6).map { Control("Line ${'a' + it}", "", Role.ITEM, 0, 700 + it * 200 - by, 1080, 900 + it * 200 - by) } + low.map { button(it, 2200) }, canScroll = true, height = 2400)
        val s = chat(0, "Emoji", "Send")
        r.onScreen(s, 0); r.onTouch(1000, Place(s.controls.first { it.label == "Send" })); r.onScroll(1100); r.onScreen(chat(150, "Voice message", "Camera", "Attach"), 1300)
        r.close(); assertEquals(1, r.actions)
    }

    @Test fun theSpeedOfTheTeacherMakesNoDifference() {
        // From four real tries: the photo tray slides up over the camera and reports scrolling, and the next touch can come at any moment of that.
        val camera = page("Effects", "Flash", "Shutter", "Gallery", "Switch camera", "Camera home")
        val halfway = page("Effects", "Flash", "Shutter")
        val both = page("Effects", "Flash", "Shutter", "Camera settings", "Open camera", "Cancel")
        val tray = page("Camera settings", "Open camera", "Cancel", "Choose several")
        val photo = Control("Photo", "", Role.ITEM, 0, 900, 350, 1250, symbol = true, forAi = hidden)
        for (seen in listOf(emptyList(), listOf(camera), listOf(halfway), listOf(both), listOf(halfway, both), listOf(both, tray), listOf(tray))) {
            val r = Recorder("i", "Instagram"); var now = 1000L
            r.onScreen(camera, now); r.onTouch(now, Place(camera.controls.first { it.label == "Gallery" })); r.onScroll(now + 80)
            for (s in seen) { now += 130; r.onScreen(s, now) }
            val last = seen.lastOrNull() ?: camera
            r.onTouch(now + 100, Place(photo)); r.onScreen(page("Text", "Draw", "Send"), now + 700); r.close()
            assertEquals("after ${seen.map { it.labels }} on ${last.labels}", 2, r.actions); assertEquals(null, r.unsure())
        }
    }

    @Test fun aSecondTryOfTheSameButtonIsOnePress() {
        val s = page("Gallery", "Flash", "Shutter")
        r.onScreen(s, 0); val on = Place(s.controls[0]); r.onTouch(1000, on); r.onTouch(1700, on); r.onScreen(page("Photos", "Albums", "Cancel"), 2400); r.close()
        assertEquals(1, r.actions)
    }

    private fun press(s: Screen, label: String?, now: Long, edge: Boolean = false) {
        r.onScreen(s, now); r.onTouch(now, Place(label?.let { l -> s.controls.first { it.label.startsWith(l) } }, edge))
    }

    @Test fun nothingHasToBeAskedWhenThePlaceIsKnown() {
        val chosen = page("View twice", "Text", "Draw", "Back", "Send")
        r.onScreen(feed, 0)
        press(feed, "Inbox", 2000); r.onScreen(inbox(), 2300); r.onScreen(inbox("Typing"), 2700)
        press(inbox(), "Asha", 3900)
        // Only now does the app tell of the first press.
        r.onTap(tap(inbox(), "Inbox"), 3950); r.onScroll(4000); r.onScreen(chat(), 4300)
        press(chat(), "Open camera", 6000); r.onTap(tap(chat(), "Open camera"), 6100); r.onScreen(camera, 6500)
        press(camera, "Gallery", 8000); r.onScreen(tray, 8500)
        press(tray, "Take one", 10000); r.onScreen(ready, 10400)
        press(ready, "View once", 12000); r.onScreen(menu, 12200)
        press(menu, "View twice", 13000); r.onScreen(chosen, 13400)
        press(chosen, "Send", 15000); r.onScreen(chat("Sent"), 15600)
        r.close()
        assertNull("nothing to ask", r.unsure())
        assertEquals(listOf("tap", "tapperson", "tap", "tap", "tap", "tap", "tap", "tap"), kinds())
        assertEquals(listOf("Inbox", hidden, "Open camera", "Gallery", "Take one", "View once", "View twice", "Send"), labels())
    }

    @Test fun theBackSwipeIsNotAPressOnTheRowUnderIt() {
        r.onScreen(feed, 0); press(feed, "Inbox", 1000); r.onScreen(inbox(), 1400)
        press(inbox(), "Farida", 3000, edge = true); r.onScreen(feed, 3400)
        press(feed, "Create", 5000); r.onScreen(tray, 5400); r.close()
        assertNull(r.unsure()); assertEquals(listOf("tap", "missed", "tap"), kinds()); assertEquals(listOf("Inbox", "Create"), labels())
    }

    @Test fun aTouchBesideEverythingIsNoPress() {
        r.onScreen(camera, 0); press(camera, null, 1000); r.onScreen(tray, 1500); press(tray, "Many", 3000); r.onScreen(ready, 3400); r.close()
        assertNull(r.unsure()); assertEquals(listOf("Many"), labels())
    }

    @Test fun theBoxAndItsKeysAreOneThingWhenThePlaceIsKnown() {
        val box = Control("Name", "name", Role.FIELD, 0, 300, 900, 400)
        fun form(filled: Boolean, keyboard: Boolean) = Screen("c", "New", listOfNotNull(button("Save"), box.copy(filled = filled), button("More").takeIf { !keyboard }), height = 2400, keyboard = keyboard)
        r.onScreen(form(false, false), 0); press(form(false, false), "Name", 1000); r.onTap(Target.of(box, form(false, false)), 1050); r.onScreen(form(false, true), 1300)
        // The mode is off while the keyboard is open, so these come without a place.
        for (n in 0..3) { touch(form(n > 0, true), 2000L + n * 300); r.onType(Target.of(box, form(false, true))); r.onScreen(form(true, true), 2100L + n * 300) }
        touch(form(true, true), 5000); r.onTap(tap(form(true, true), "Save"), 5050); r.onScreen(page("Edit", "Call", "Text"), 5400); r.close()
        assertNull(r.unsure()); assertEquals(listOf("type", "tap"), kinds()); assertEquals(listOf("Save"), labels())
    }

    @Test fun whatWasTouchedIsTheSmallestThingThere() {
        val s = Screen("i", "", listOf(Control("Row", "", Role.ITEM, 0, 400, 1080, 600), Control("Call", "", Role.BUTTON, 900, 450, 1000, 550), Control(Target.NO_NAME, "", Role.BUTTON, 20, 420, 700, 580), Control(Target.NO_NAME, "camera_button", Role.BUTTON, 500, 1000, 600, 1100)))
        assertEquals("Call", controlAt(s, 950, 500)?.label)
        assertEquals("a nameless part of a row is the row", "Row", controlAt(s, 100, 500)?.label)
        assertEquals("known by what its makers called it", "camera_button", controlAt(s, 550, 1050)?.id)
        assertEquals("just missed", "camera_button", controlAt(s, 610, 1050)?.id)
        assertNull(controlAt(s, 550, 1500))
    }

    @Test fun scrollingIsNotAPress() {
        fun list(from: Int) = Screen("s", "Settings", (from until from + 8).map { Control("Entry ${'a' + it}", "", Role.ITEM) }, canScroll = true, height = 2400)
        r.onScreen(list(0), 0); touch(list(0), 1000); r.onScroll(1100)
        for (n in 1..4) r.onScreen(list(n * 4), 1000L + n * 120)
        touch(list(16), 3000); r.onTap(tap(list(16), "Entry s"), 3050); r.onScreen(page("Dark", "Large", title = "Display"), 3400); r.close()
        assertEquals(listOf("tap"), kinds())
        val answer = JSONObject().put("status", "ready").put("goal", w("g")).put("success", w("s")).put("ignored", JSONArray()).put("steps", JSONArray(listOf(JSONObject().put("events", JSONArray(listOf("E3"))).put("say", w("x")).put("why", w("x")))))
        val action = (r.lessonFrom(answer, "1") as Recorder.Draft.Ready).lesson.steps[0].actions[0]
        assertTrue("the teacher had to scroll to it", action.below)
        assertTrue("both ends of the list are remembered", "Entry a" in action.page && "Entry s" in action.page)
    }
    /** Found in the sample chat: a list says that it scrolled when it only appears, and both pages have a Back button. */
    @Test fun aListThatOpensIsNotAScroll() {
        val before = page("Back", "Crop", "Caption", "Add people", "Send"); val after = page("Back", "Call", "Message", "Attach")
        r.onScreen(before, 0); touch(before, 1000); r.onScroll(1200); r.onScreen(after, 1300); r.close()
        assertEquals("Send", r.unsure().let { u -> r.itWas(u!!, before.controls.last()); labels().single() })
    }
    private fun w(s: String) = JSONObject(mapOf("en" to s))

    @Test fun typingIsOneThingHoweverManyKeys() {
        val box = Control("Name", "name", Role.FIELD, 0, 300, 900, 400)
        fun form(filled: Boolean, keyboard: Boolean) = Screen("c", "New", listOfNotNull(button("Save"), box.copy(filled = filled), button("More").takeIf { !keyboard }), height = 2400, keyboard = keyboard)
        r.onScreen(form(false, false), 0); touch(form(false, false), 1000); r.onScreen(form(false, true), 1300)
        for (n in 0..5) { touch(form(n > 0, true), 2000L + n * 300); r.onType(Target.of(box, form(false, true))); r.onScreen(form(true, true), 2100L + n * 300) }
        // The keyboard is put away, which shows more of the page.
        touch(form(true, true), 5000); r.onScreen(form(true, false), 5300)
        touch(form(true, false), 7000); r.onTap(tap(form(true, false), "Save"), 7050); r.onScreen(page("Edit", "Call", "Text"), 7400); r.close()
        assertNull(r.unsure()); assertEquals(listOf("type", "tap"), kinds())
    }

    @Test fun aTouchThatDoesNothingIsForgotten() {
        r.onScreen(camera, 0); touch(camera, 1000); r.onScreen(camera, 1200); touch(camera, 2000); r.onTap(tap(camera, "Gallery"), 2050); r.onTap(tap(camera, "Flash"), 2060); r.onScreen(tray, 2300); r.close()
        assertEquals("one touch, reported twice", listOf("Gallery"), labels()); assertEquals(1, r.actions)
    }

    @Test fun aPageThatOpensByItselfIsNotAPress() {
        r.onScreen(page("Skip", "Close", "Offer"), 0); r.onScreen(feed, 3000); touch(feed, 5000); r.onTap(tap(feed, "Inbox"), 5050); r.onScreen(inbox(), 5400); r.close()
        assertEquals(listOf("tap"), kinds())
    }

    @Test fun goingBackIsOfferedAndIsNoStep() {
        r.onScreen(feed, 0); touch(feed, 1000); r.onTap(tap(feed, "Create"), 1050); r.onScreen(tray, 1500)
        touch(tray, 3000); r.onScreen(feed, 3400); r.close()
        val u = r.unsure()!!
        assertTrue(u.back); assertNull(u.guess); r.wentBack(u)
        val last = r.request(listOf("en")).getJSONArray("events").objects().last { it.getString("kind") != "screen" }
        assertEquals("missed", last.getString("kind")); assertTrue(last.getBoolean("back")); assertNull(r.unsure())
    }

    @Test fun aChoiceBesideSendIsNotTakenForAPerson() {
        val entries = Screen("i", "", listOf("View once", "Look twice", "Keep").map { Control(it, "entry", Role.ITEM, forAi = if (it == "Look twice") hidden else it) }, height = 2400)
        val after = page("Text", "Draw", "Send").copy(words = listOf(Word("Look twice", 2210, 2290)))
        r.onScreen(entries, 0); touch(entries, 1000); r.onTap(tap(entries, "Look twice"), 1050); r.onScreen(after, 1400); r.close()
        assertEquals(listOf("tapown"), kinds())
    }

    @Test fun anotherButtonOfTheLessonDoesNotMakeItTheRightPage() {
        // A lesson of person, then camera. She is back on the list, which can scroll and has a camera button of its own.
        fun list() = inbox().let { it.copy(controls = it.controls + button("Camera roll") + button("Stickers")) }
        val lesson = Lesson("1", "i", "Any app", mapOf("en" to "g"), mapOf("en" to "s"), listOf(
            Step(mapOf("en" to "who"), mapOf("en" to ""), listOf(Action(false, Target("Asha", "row", Role.ITEM, forAi = hidden), page = pageOf(list())))),
            Step(mapOf("en" to "camera"), mapOf("en" to ""), listOf(Action(false, Target("Open camera", "", Role.BUTTON), page = pageOf(chat())))),
            Step(mapOf("en" to "stickers"), mapOf("en" to ""), listOf(Action(false, Target("Stickers", "", Role.BUTTON), page = pageOf(camera))))), emptyList(), emptySet(), person = "Asha")
        val g = Guide(lesson, "en"); var now = 1000L
        fun at(s: Screen, wait: Long = 800): Cue { now += wait; return g.look(s, now) }
        assertTrue((at(list()) as Cue.Point).control.isAbout("Asha")); g.onTap(tap(list(), "Asha"), now)
        assertEquals("Open camera", (at(chat()) as Cue.Point).control.label)
        at(list()); val cue = at(list(), 1500)
        assertTrue(cue.toString(), cue is Cue.Point && cue.control.isAbout("Asha"))
    }
}
