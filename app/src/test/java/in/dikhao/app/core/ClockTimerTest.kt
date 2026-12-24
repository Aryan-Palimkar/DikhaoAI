package `in`.dikhao.app.core

import org.junit.Assert.*
import org.junit.Test

class ClockTimerTest {
    private val lesson = ClockTimer.sample()
    private val guide = Guide(lesson, "en")
    private val timer = Control("Timer", "tab_menu_timer", Role.TAB, on = true)
    private val start = Control("Start", "fab")
    private val pad = Screen(ClockTimer.APP, "Timer", listOf(timer, start,
        Control("2", "timer_setup_digit_2", Role.KEY), Control("00", "timer_setup_digit_00", Role.KEY),
        Control("Backspace", "timer_setup_delete", Role.KEY)), timerEntry = "000000")
    private val running = Screen(ClockTimer.APP, "Timer", listOf(timer, Control("Pause", "play_pause"),
        Control("Add timer", "fab")), timerReadings = listOf(120))

    private fun startTimer() {
        val ready = pad.copy(timerEntry = "000200")
        assertEquals(start, (guide.look(ready, 1000) as Cue.Point).control)
        guide.onTap(Target.of(start, ready), 1100)
    }

    @Test fun screenEvidenceIncludesHindiDigits() {
        assertEquals("000200", ClockTimer.entry("00h 02m 00s"))
        assertEquals("000200", ClockTimer.entry("०० घंटे ०२ मिनट ०० सेकंड"))
        assertEquals(119, ClockTimer.remaining("१:५९"))
        assertEquals(40, ClockTimer.remaining("40"))
        assertNull(ClockTimer.remaining("−0:14"))
        assertNull(ClockTimer.remaining("1:99"))
        assertNull(ClockTimer.entry("2"))
        assertNull(ClockTimer.remaining("200:01:03"))
    }

    @Test fun startsANewTimerOnlyAfterTheRightValueAndATick() {
        assertEquals("Add timer", (guide.look(running, 100) as Cue.Point).control.label)
        assertEquals("Backspace", (guide.look(pad.copy(timerEntry = "000300"), 200) as Cue.Point).control.label)
        assertEquals("2", (guide.look(pad, 300) as Cue.Point).control.label)
        assertEquals("00", (guide.look(pad.copy(timerEntry = "000002"), 400) as Cue.Point).control.label)
        startTimer()
        assertEquals(Cue.Wait, guide.look(running, 1400))
        assertEquals(Cue.Wait, guide.look(running, 1550))
        assertEquals(Cue.Done, guide.look(running.copy(timerReadings = listOf(119)), 2150))
        assertTrue(guide.finished)
    }

    @Test fun anotherTimerCanStayInPlaceDuringPractice() {
        val list = running.copy(controls = running.controls + Control("Start", "play_pause"))
        val add = guide.look(list, 100) as Cue.Point
        assertEquals(0, add.step)
        assertEquals(0, guide.wrongTurns)
        startTimer()
        assertEquals(Cue.Wait, guide.look(list.copy(timerReadings = listOf(63)), 1350))
        assertEquals(Cue.Wait, guide.look(list, 1600))
        assertEquals(Cue.Done, guide.look(list.copy(timerReadings = listOf(119)), 2300))
    }

    @Test fun anOldTimerOfTheSameLengthNeverCountsWithoutAStart() {
        guide.look(pad.copy(timerEntry = "000200"), 1000)
        assertNotEquals(Cue.Done, guide.look(running, 1400))
        assertNotEquals(Cue.Done, guide.look(running.copy(timerReadings = listOf(119)), 2300))
        assertFalse(guide.finished)
    }

    @Test fun theNewestTimerCanBeBelowTheOneThatExpiresFirst() {
        val rows = running.copy(controls = running.controls + Control("Pause", "play_pause"))
        startTimer()
        assertEquals(Cue.Wait, guide.look(rows.copy(timerReadings = listOf(80, 119, 63)), 1500))
        assertEquals(Cue.Wait, guide.look(rows.copy(timerReadings = listOf(79, 119, 63)), 2000))
        assertEquals(Cue.Done, guide.look(rows.copy(timerReadings = listOf(79, 118, 63)), 2900))
    }

    @Test fun anOffscreenTimerNeedsTwoVisibleReadings() {
        startTimer()
        val other = running.copy(timerReadings = listOf(40, 54), canScroll = true)
        assertEquals(Cue.Scroll, guide.look(other, 3500))
        assertEquals(Cue.Wait, guide.look(other.copy(timerReadings = listOf(51, 115)), 6100))
        assertEquals(Cue.Done, guide.look(other.copy(timerReadings = listOf(50, 114)), 7100))
    }

    @Test fun wrongTabNeverCountsAsAResult() {
        startTimer()
        val stopwatch = running.copy(controls = listOf(timer.copy(on = false), Control("Pause", "play_pause")))
        assertEquals("Timer", (guide.look(stopwatch, 1500) as Cue.Point).control.label)
        assertFalse(guide.finished)
    }

    @Test fun aDifferentDurationCannotCompleteIt() {
        startTimer()
        guide.look(running.copy(timerReadings = listOf(300)), 1500)
        assertNotEquals(Cue.Done, guide.look(running.copy(timerReadings = listOf(299)), 2500))
    }

    @Test fun interruptionInvalidatesPriorCountdownEvidence() {
        startTimer()
        guide.look(running, 1500)
        guide.interrupt()
        assertNotEquals(Cue.Done, guide.look(running.copy(timerReadings = listOf(119)), 2500))
    }

    @Test fun languageCanChangeMidEntryWithoutLosingTheNextButton() {
        val screen = pad.copy(timerEntry = "000002")
        assertEquals("Press '00'.", (guide.look(screen, 300) as Cue.Point).say)
        guide.changeLanguage("hi")
        val inHindi = guide.look(screen, 1200) as Cue.Point
        assertEquals("00", inHindi.control.label)
        assertTrue(inHindi.say.contains("दबाइए"))
    }

    @Test fun newlyTaughtKeysDecideTheNextCue() {
        val steps = lesson.steps.toMutableList()
        steps[1] = steps[1].copy(actions = listOf(Action(false, Target("7", "timer_setup_digit_7", Role.KEY)), steps[1].actions.last()))
        val changed = Guide(lesson.copy(id = "family", steps = steps), "hi")
        val screen = pad.copy(controls = pad.controls + Control("7", "timer_setup_digit_7", Role.KEY))
        val cue = changed.look(screen, 1000) as Cue.Point
        assertEquals("7", cue.control.label)
        assertTrue(cue.say.contains("दबाइए"))
    }
}
