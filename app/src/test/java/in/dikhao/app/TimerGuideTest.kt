package `in`.dikhao.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerGuideTest {
    private val names = listOf("Alarm", "Clock", "Timer", "Stopwatch")

    /** A made-up clock screen with tabs along the bottom. */
    private fun screen(selected: String?, labels: List<String> = names) = labels.mapIndexed { i, name ->
        Node(name, i * 270, 2100, i * 270 + 270, 2300, selected = name == selected)
    }

    @Test fun pointsAtTimerFirst() {
        val cue = TimerGuide().onScreen(screen("Alarm"), 0) as Cue.Point
        assertEquals("Timer", cue.target.label)
        assertNull(cue.wrong)
    }

    @Test fun stopwatchIsCorrectedThenTimerFinishes() {
        val g = TimerGuide()
        g.onScreen(screen("Alarm"), 0)
        val cue = g.onScreen(screen("Stopwatch"), 100) as Cue.Point
        assertEquals(Tab.STOPWATCH, cue.wrong)
        assertEquals("Timer", cue.target.label)
        assertTrue("स्टॉपवॉच" in cue.say)
        assertTrue(g.onScreen(screen("Timer"), 200) is Cue.Done)
    }

    @Test fun secondWrongTurnNamesTheNewTab() {
        val g = TimerGuide()
        g.onScreen(screen("Alarm"), 0)
        g.onScreen(screen("Stopwatch"), 100)
        assertEquals(Tab.ALARM, (g.onScreen(screen("Alarm"), 200) as Cue.Point).wrong)
    }

    @Test fun worksWhenAppHidesWhichTabIsSelected() {
        val g = TimerGuide()
        g.onScreen(screen(null), 0)
        g.onClick("Stopwatch")
        assertEquals(Tab.STOPWATCH, (g.onScreen(screen(null), 100) as Cue.Point).wrong)
        g.onClick("Timer")
        assertTrue(g.onScreen(screen(null), 200) is Cue.Done)
    }

    @Test fun openingOnTimerDoesNotCountAsLearning() {
        val g = TimerGuide()
        assertEquals("Stopwatch", (g.onScreen(screen("Timer"), 0) as Cue.Point).target.label)
        val next = g.onScreen(screen("Stopwatch"), 100) as Cue.Point
        assertEquals("Timer", next.target.label)
        assertNull(next.wrong)
        assertTrue(g.onScreen(screen("Timer"), 200) is Cue.Done)
    }

    @Test fun pageTitleIsNotMistakenForTheButton() {
        val title = Node("Timer", 40, 100, 400, 200, clickable = false)
        val cue = TimerGuide().onScreen(listOf(title) + screen("Alarm"), 0) as Cue.Point
        assertEquals(2100, cue.target.top)
    }

    @Test fun hindiPhoneWorks() {
        val hindi = listOf("अलार्म", "घड़ी", "टाइमर", "स्टॉपवॉच")
        val g = TimerGuide()
        assertEquals("टाइमर", (g.onScreen(screen("अलार्म", hindi), 0) as Cue.Point).target.label)
        assertEquals(Tab.STOPWATCH, (g.onScreen(screen("स्टॉपवॉच", hindi), 100) as Cue.Point).wrong)
    }

    @Test fun waitsThenAdmitsItIsNotSure() {
        val g = TimerGuide()
        assertEquals(Cue.Wait, g.onScreen(emptyList(), 0))
        assertEquals(Cue.Wait, g.onScreen(emptyList(), 2900))
        assertTrue(g.onScreen(emptyList(), 3000) is Cue.NotSure)
        assertTrue(g.onScreen(screen("Alarm"), 3100) is Cue.Point)
    }

    @Test fun understandsLabelVariants() {
        assertEquals(Tab.TIMER, Tab.of("Timer, tab 3 of 4"))
        assertEquals(Tab.TIMER, Tab.of("Timer tab"))
        assertNull(Tab.of("Add timer"))
        assertNull(Tab.of("Start"))
    }
}
