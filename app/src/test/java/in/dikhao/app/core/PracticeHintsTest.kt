package `in`.dikhao.app.core

import org.junit.Assert.*
import org.junit.Test

class PracticeHintsTest {
    private val help = PracticeHints(alone = true)
    private val two = Cue.Point(Control("2"), "Press 2", 1)
    private val zeros = Cue.Point(Control("00"), "Press 00", 1)
    private val wrong = Cue.Point(Control("Timer"), "Return to Timer", null)

    @Test fun pressingHelpOnlyRevealsThisAction() {
        assertFalse(help.show(two, 0))
        help.request()
        assertTrue(help.show(two, 100))
        assertTrue(help.show(two, 300))
        help.request()
        assertTrue(help.show(two, 400))
        assertFalse(help.show(zeros, 500))
        assertEquals(1, help.count)
    }

    @Test fun anotherTimerAndWrongTurnsAllowSelfCorrection() {
        assertFalse(help.show(wrong, 1000))
        assertFalse(help.show(two, 2000))
        assertFalse(help.show(zeros, 3000))
        assertEquals(0, help.count)
    }

    @Test fun aPauseOrAnotherTapRestartsTheWaitEvenForTheSameDigit() {
        assertFalse(help.show(two, 0))
        assertTrue(help.show(two, 15000))
        help.moved()
        assertFalse(help.show(two, 16000))
        assertFalse(help.show(two, 30999))
        assertTrue(help.show(two, 31000))
        assertEquals(2, help.count)
    }

    @Test fun aWrongPageGetsHelpSoonerThanAHardStep() {
        assertFalse(help.show(wrong, 1000, lost = true))
        assertFalse(help.show(wrong, 4900, lost = true))
        assertTrue(help.show(wrong, 5000, lost = true))
        assertFalse(help.show(two, 6000))
        assertFalse(help.show(two, 20_900))
        assertTrue(help.show(two, 21_000))
    }

    @Test fun scrollingAndSpokenAdviceAlsoWaitExceptForSafety() {
        assertFalse(help.show(Cue.Scroll, 0))
        assertFalse(help.show(Cue.Say("Go back"), 5000))
        assertTrue(help.show(Cue.Say("Check the recipient"), 5100, safety = true))
        assertEquals(1, help.count)
        assertTrue(PracticeHints(alone = false).show(two, 0))
    }
}
