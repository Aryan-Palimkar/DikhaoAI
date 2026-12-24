package `in`.dikhao.app.core

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun b(label: String, role: Role = Role.BUTTON, on: Boolean = false, filled: Boolean = false) = Control(label, "", role, on = on, filled = filled)
private fun say(s: String) = mapOf("hi" to s, "en" to s)
private fun Recorder.lesson(vararg steps: List<String>): Lesson {
    val a = JSONObject().put("status", "ready").put("goal", JSONObject(say("g"))).put("success", JSONObject(say("s"))).put("ignored", JSONArray())
        .put("steps", JSONArray(steps.map { JSONObject().put("say", JSONObject(say("step ${it.first()}"))).put("why", JSONObject(say("y"))).put("events", JSONArray(it)) }))
    return (lessonFrom(a, "id") as Recorder.Draft.Ready).lesson
}

/** A page and a clock. [see] looks often enough for a page to be steady, and gives the last cue. */
private class Run(val g: Guide) {
    var now = 10_000L
    fun see(s: Screen, forMs: Long = 900): Cue { var cue: Cue = Cue.Wait; val end = now + forMs; while (now < end) { now += 300; cue = g.look(s, now) }; return cue }
    fun press(name: String, s: Screen) = g.onTap(Target.of(s.controls.first { it.label == name }, s), now)
    fun aiSaysFinished(s: Screen) { g.request(s); g.onAnswer(JSONObject(mapOf("what" to "finished", "do" to "nothing", "control" to 0, "resume" to 1, "say" to "x")), s, s) }
}

/** An Instagram lesson: the photo is sent so that it can be seen once. What must never happen is a "done" for a photo that has not gone. */
class ViewOnceTest {
    private val app = "com.instagram.android"
    private fun row(name: String) = Control(name, role = Role.ITEM, forAi = "[private]")
    private val chats = Screen(app, "Chats", listOf(row("Asha"), row("Sunita"), b("New message"), b("Search")), height = 2000)
    private val old = b("View photo", Role.ITEM)
    private fun chat(vararg more: Control, texts: List<String> = emptyList(), name: String = "Sunita") = Screen(app, name, listOf(b("Back"), Control(name, forAi = "[private]"), b("Audio call")) + more + listOf(b("Camera"), b("Voice message")),
        texts, words = listOf(Word(name, 100, 160)), height = 2000, titleForAi = "")
    private val photos = Screen(app, "", listOf(row("Photo 1 May"), row("Photo 2 May"), row("Photo 3 May"), b("Albums"), b("Cancel")), height = 2000)
    private fun composer(mode: String, vararg chip: String) = Screen(app, "", listOf(b("Close"), b("Draw"), b("Text"), b("Stickers"), b(mode), Control("Send", top = 1850, bottom = 1950)), words = chip.map { Word(it, 1860, 1940) }, height = 2000)
    private val keep = composer("Keep in chat"); private val replay = composer("Allow replay"); private val once = composer("View once")

    private val lesson: Lesson = Recorder(app, "Instagram").run {
        fun tap(name: String, s: Screen) = onTap(Target.of(s.controls.first { it.label == name }, s))
        onScreen(chats, 0); tap("Sunita", chats); onScreen(chat(), 2000); tap("Camera", chat()); onScreen(photos, 4000); tap("Photo 2 May", photos)
        onScreen(keep, 6000); tap("Keep in chat", keep); onScreen(replay, 8000); tap("Allow replay", replay); onScreen(once, 10_000)
        tap("Send", once); onScreen(chat(old), 12_000)
        lesson(listOf("E2"), listOf("E4"), listOf("E6"), listOf("E8", "E10"), listOf("E12"))
    }

    /** Up to the photo page. When not [told], the app reports no presses at all. */
    private fun atPhoto(chat: Screen, told: Boolean = true, first: Screen = keep, language: String = "en") = Run(Guide(lesson, language)).apply {
        assertEquals("Sunita", (see(chats) as Cue.Point).control.label); if (told) press("Sunita", chats)
        assertEquals("Camera", (see(chat) as Cue.Point).control.label); if (told) press("Camera", chat)
        assertTrue(see(photos) is Cue.Say); if (told) press("Photo 3 May", photos)
        see(first)
    }
    private fun atSend(chat: Screen, told: Boolean = true, language: String = "en") = atPhoto(chat, told, language = language).apply {
        if (told) press("Keep in chat", keep); see(replay); if (told) press("Allow replay", replay)
        assertEquals("Send", (see(once) as Cue.Point).control.label)
    }
    private fun Run.notDone(s: Screen, forMs: Long = 9000) { val end = now + forMs; while (now < end) { assertFalse(see(s, 300) == Cue.Done); assertFalse(g.finished) } }

    @Test fun anOldPhotoInTheChatIsNotTheResult() {
        val r = Run(Guide(lesson, "en")); r.see(chats); r.press("Sunita", chats)
        r.notDone(chat(old)); r.aiSaysFinished(chat(old)); assertFalse(r.g.finished)
        // Far enough along to have done most of it, and back in the chat.
        val late = atPhoto(chat(old)); late.press("Keep in chat", keep); late.see(replay)
        late.aiSaysFinished(chat(old)); assertFalse(late.g.finished); late.notDone(chat(old))
    }

    @Test fun goingBackFromThePhotoPageIsNotSending() {
        for (told in listOf(true, false)) for (chat in listOf(chat(), chat(old), chat(old, old), chat(old, texts = listOf("Sent 5m ago")))) {
            val r = atSend(chat, told)
            assertEquals("a little time for the photo to appear", Cue.Wait, r.see(chat, 600))
            val cue = r.see(chat, 3000) as Cue.Point
            assertEquals("Camera", cue.control.label); assertTrue(cue.say, "not been sent yet" in cue.say)
            r.aiSaysFinished(chat); assertFalse(r.g.finished); r.notDone(chat)
            // And once more, this time really.
            if (told) r.press("Camera", chat); r.see(photos); if (told) r.press("Photo 3 May", photos); r.see(keep)
            r.see(replay); assertEquals("Send", (r.see(once) as Cue.Point).control.label)
            assertEquals(Cue.Done, r.see(Screen(app, "", chat.controls.take(3) + old + chat.controls.drop(3), chat.texts, words = chat.words, height = 2000, titleForAi = "")))
        }
    }

    @Test fun goingBackThroughThePhotosIsNotSending() {
        val r = atSend(chat(old)); r.see(photos, 300); r.notDone(chat(old))
        assertEquals("Camera", (r.see(chat(old)) as Cue.Point).control.label)
    }

    @Test fun aReportedCloseIsNotSending() {
        val r = atSend(chat(old)); r.press("Close", once); r.notDone(chat(old), 1500)
        assertEquals("Camera", (r.see(chat(old)) as Cue.Point).control.label)
    }

    @Test fun aReportedSendIsDone() {
        for (chat in listOf(chat(), chat(old))) { val r = atSend(chat); r.press("Send", once); assertEquals(Cue.Done, r.see(chat(old), 600)) }
        val r = atSend(chat()); r.press("Send", once)
        assertEquals("the chat need not look like the teacher's", Cue.Done, r.see(chat(row("something")), 600))
    }

    @Test fun aSendReportedLateIsDoneToo() {
        val r = atSend(chat(old)); r.see(chat(old), 600); r.press("Send", once); assertEquals(Cue.Done, r.see(chat(old), 600))
    }

    @Test fun aSendThatIsNotReportedIsDoneWhenThePhotoAppears() {
        for (told in listOf(true, false)) {
            assertEquals("the first one", Cue.Done, atSend(chat(), told).see(chat(old), 600))
            assertEquals("one more than before", Cue.Done, atSend(chat(old), told).see(chat(old, old), 600))
            assertEquals(Cue.Done, atSend(chat(old), told).see(chat(old, texts = listOf("Sending…")), 600))
            val seen = chat(old, texts = listOf("Seen"))
            assertEquals("below one that was read", Cue.Done, atSend(seen, told).see(chat(old, texts = listOf("Seen", "Sent just now")), 600))
        }
        val slow = atSend(chat(old)); slow.see(chat(old), 4000); assertEquals("a slow upload", Cue.Done, slow.see(chat(old, old), 600))
    }

    @Test fun anOlderMessageThatMovesOnProvesNothing() {
        for ((was, now) in listOf("Sent just now" to "Sent 1m ago", "Sent 1m ago" to "Sent 2m ago", "Sending…" to "Sent", "Sent" to "Delivered", "Delivered" to "Seen"))
            atSend(chat(old, texts = listOf(was))).notDone(chat(old, texts = listOf(now)))
    }

    @Test fun anOldPhotoUncoveredByTheKeyboardProvesNothing() {
        val r = atSend(chat().copy(keyboard = true)); r.notDone(chat(old))
        val two = atSend(chat(old).copy(keyboard = true)); two.notDone(chat(old, old))
    }

    @Test fun asksWhenItCannotTell() {
        for (language in listOf("en" to "Did it go?", "hi" to "क्या यह चला गया?")) {
            val r = atSend(chat(old), language = language.first)
            // It may be hers, or a message that came in.
            val cue = r.see(chat(old, row("a new line")), 4000) as Cue.Say
            assertTrue(cue.say, language.second in cue.say); assertFalse(r.g.finished)
            r.press("Camera", chat(old)); assertTrue("begins again", r.see(photos) is Cue.Say)
        }
        val yes = atSend(chat(old)); yes.g.saysDone(); assertFalse("not asked yet", yes.g.finished)
        yes.see(chat(old, row("a new line")), 4000); assertTrue(yes.g.asksIfDone)
        yes.g.saysDone(); assertEquals(Cue.Done, yes.see(chat(old, row("a new line")), 300))
    }

    @Test fun noOneElseGetsItAndGoingBackIsNotTheEnd() {
        val r = atSend(chat(old)); val two = composer("View once", "Sunita", "Asha")
        assertTrue("Someone else is chosen" in (r.see(two) as Cue.Say).say); assertEquals(two.sendButtons, r.g.covered(two))
        r.notDone(chat(old)); assertEquals("Camera", (r.see(chat(old)) as Cue.Point).control.label)
        assertTrue(r.g.covered(once).isEmpty())
        r.press("Close", once); r.see(chat(old, name = "Asha")); assertEquals(once.sendButtons, r.g.covered(once))
    }

    @Test fun theRightChoiceNeedsNoPress() {
        assertEquals("Send", (atPhoto(chat(old), first = once).see(once) as Cue.Point).control.label)
        assertEquals("one press left", "Allow replay", (atPhoto(chat(old), first = replay).see(replay) as Cue.Point).control.label)
    }

    @Test fun followsTheChoiceRoundAndRound() {
        for (told in listOf(true, false)) {
            val r = atSend(chat(old), told)
            if (told) r.press("View once", once)
            assertEquals("one press too many", "Keep in chat", (r.see(keep) as Cue.Point).control.label)
            if (told) r.press("Keep in chat", keep); assertEquals("Allow replay", (r.see(replay) as Cue.Point).control.label)
            if (told) r.press("Allow replay", replay); assertEquals("Send", (r.see(once) as Cue.Point).control.label)
            assertTrue("not a wrong press", r.g.covered(once).isEmpty()); assertEquals(0, r.g.wrongTurns)
        }
    }
}

/** The same in apps that send nothing. */
class OldResultTest {
    private fun list(vararg names: String) = Screen("a", "Alarm", names.flatMap { listOf(b(it), b("Delete $it")) } + listOf(b("Add alarm"), b("Sort"), b("Menu")))
    private val form = Screen("a", "New alarm", listOf(b("Name", Role.FIELD), b("Repeat"), b("OK"), b("Cancel")))
    private val lesson = Recorder("a", "Alarms").run {
        onScreen(list(), 0); onTap(Target.of(b("Add alarm"), list())); onScreen(form, 2000); onTap(Target.of(b("OK"), form)); onScreen(list("6:00"), 4000)
        lesson(listOf("E2"), listOf("E4"))
    }
    private fun atOk(first: Screen) = Run(Guide(lesson, "en")).apply { see(first); press("Add alarm", first); assertEquals("OK", (see(form) as Cue.Point).control.label) }

    @Test fun anOldAlarmIsNotTheNewOne() {
        val r = atOk(list("6:00")); assertEquals("Add alarm", (r.see(list("6:00"), 3600) as Cue.Point).control.label); assertFalse(r.g.finished)
        assertEquals("not reported, but there is a new one", Cue.Done, atOk(list("7:00")).see(list("6:00", "7:00")))
        assertEquals("one more of the same", Cue.Done, atOk(list("6:00")).see(list("6:00", "6:00")))
        val told = atOk(list("6:00")); told.press("OK", form); assertEquals(Cue.Done, told.see(list("6:00")))
    }

    private fun settings(dark: Boolean) = Screen("s", "Display", listOf(b("Brightness"), b("Dark theme", Role.SWITCH, on = dark), b("Text size"), b("Wallpaper")))
    private val dark = Recorder("s", "Settings").run {
        onScreen(settings(false), 0); onTap(Target.of(settings(false).controls[1], settings(false))); onScreen(settings(true), 2000); lesson(listOf("E2"))
    }

    @Test fun aSwitchThatIsAlreadyOnIsNotPressedAgain() {
        assertEquals(true, dark.steps[0].actions[0].on); assertEquals(dark, Lesson.fromJson(dark.toJson()))
        val r = Run(Guide(dark, "en")); val cue = r.see(settings(true), 3000) as Cue.Say
        assertTrue("already set" in cue.say); assertFalse(r.g.finished)
        r.press("Dark theme", settings(true)); assertEquals("she turned it off", "Dark theme", (r.see(settings(false), 2400) as Cue.Point).control.label)
        r.press("Dark theme", settings(false)); assertEquals(Cue.Done, r.see(settings(true)))
        val quiet = Run(Guide(dark, "en")); assertTrue(quiet.see(settings(false)) is Cue.Point); assertEquals("not reported", Cue.Done, quiet.see(settings(true)))
    }

    @Test fun theStateOfARowIsOnTheSwitchInsideIt() {
        fun page(on: Boolean) = Screen("s", "", listOf(Control("Wi-Fi", right = 900, bottom = 100), Control("[no name]", "switch", Role.SWITCH, 700, 10, 850, 90, on = on)))
        assertTrue(page(true).isOn(page(true).controls[0])); assertFalse(page(false).isOn(page(false).controls[0]))
    }

    /** Writing to somebody happens in the chat itself, so no page comes and goes. */
    @Test fun aMessageSentFromTheChatIsSeen() {
        fun chat(written: Boolean, vararg lines: String) = Screen("m", "", listOf(b("Back"), b("Call")) + lines.map { b(it, Role.ITEM) } + listOf(b("Emoji"), b("Message", Role.FIELD, filled = written), if (written) b("Send") else b("Voice message")))
        val lesson = Recorder("m", "Messages").run {
            onScreen(chat(false), 0); onType(Target.of(b("Message", Role.FIELD), chat(false))); onScreen(chat(true), 2000); onTap(Target.of(b("Send"), chat(true))); onScreen(chat(false, "Reply"), 4000)
            lesson(listOf("E2"), listOf("E4"))
        }
        fun writing() = Run(Guide(lesson, "en")).apply { see(chat(false, "a")); g.onType(Target.of(b("Message", Role.FIELD), chat(false)), now); assertEquals("Send", (see(chat(true, "a"), 2400) as Cue.Point).control.label) }
        assertEquals(Cue.Done, writing().see(chat(false, "a", "b")))
        val r = writing(); repeat(5) { assertFalse("she only rubbed it out", r.see(chat(false, "a")) == Cue.Done) }
    }
}
