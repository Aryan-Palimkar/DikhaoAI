package `in`.dikhao.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Real recording sequences that need more evidence than just the screen's list of buttons. */
class RecordingEvidenceTest {
    private fun actions(r: Recorder) = r.request(listOf("en")).getJSONArray("events").objects()
        .filter { it.getString("kind") != "screen" }.map { it.getString("kind") to it.optString("label") }

    private fun list(start: Int, header: String) = Screen("settings", header,
        listOf(Control("Search $header"), Control("Header $header")) +
            List(7) { i -> Control("Row ${'a' + start + i}", "row", Role.ITEM, 0, 400 + 240 * i, 1080, 620 + 240 * i) },
        canScroll = true, height = 2400)

    @Test fun fastFlingChangesTheHeadingAndLeavesOnlyTwoRowsInCommon() {
        val r = Recorder("settings", "Settings")
        val first = list(0, "expanded")
        val last = list(5, "collapsed")
        r.onScreen(first, 100)
        r.onTouch(200, Place(first.controls.last()))
        r.onScroll(300)
        r.onScreen(last, 590)
        r.onTouch(1300, Place(last.controls.last()))
        r.onScreen(Screen("settings", "Detail", listOf(Control("Back"), Control("More"))), 1500)
        r.close()
        assertEquals(listOf("tap" to "Row l"), actions(r))
        assertNull(r.unsure())
    }

    @Test fun twoUnrelatedMovingControlsAreNotEvidenceOfAListScroll() {
        val first = list(0, "before")
        val last = list(5, "after")
        val uneven = last.copy(controls = last.controls.map { if (it.label == "Row g") it.copy(top = 1050) else it })
        assertNull(movedBy(first, uneven))
    }

    @Test fun keypadKeepsRepeatedPressesEvenWhenOnlyTheTimeChanges() {
        val r = Recorder(ClockTimer.APP, "Clock")
        val key = Control("1", "timer_setup_digit_1", Role.KEY)
        val keys = listOf(key, Control("Start", "fab"), Control("Erase"))
        fun show(digits: String, now: Long) = r.onScreen(Screen(ClockTimer.APP, "Timer", keys, timerEntry = digits), now)
        show("000000", 100)
        r.onTouch(200, Place(key))
        show("000001", 300)
        r.onTouch(600, Place(key))
        show("000011", 700)
        r.onTouch(900, Place(key))
        show("000011", 950)
        r.close()
        assertEquals(listOf("tap" to "1", "tap" to "1"), actions(r))
    }

    @Test fun unreportedPersonalKeysNeverBecomeTaughtDigits() {
        val r = Recorder("dialer", "Phone")
        val key = Control("4", "digit_four", Role.KEY)
        val field = Control("Number", "dial", Role.FIELD)
        val before = Screen("dialer", "Dial", listOf(field, key))
        r.onScreen(before, 100)
        r.onTouch(200, Place(key))
        r.onScreen(before.copy(controls = before.controls + Control("Clear")), 400)
        r.close()
        assertTrue(actions(r).none { it.first == "tap" && it.second == "4" })
    }

    @Test fun earlyTabClickGoesBetweenTheScreensEvenIfTheAppReportsItLate() {
        val r = Recorder(ClockTimer.APP, "Clock")
        fun tabs(stopwatch: Boolean) = Screen(ClockTimer.APP, if (stopwatch) "Stopwatch" else "Timer", listOf(
            Control("Timer", "timer", Role.TAB, on = !stopwatch),
            Control("Stopwatch", "watch", Role.TAB, on = stopwatch),
            Control("Start", "fab"),
        ))
        r.onScreen(tabs(false), 100)
        r.onScreen(tabs(true), 310)
        r.onTap(Target.of(tabs(false).controls[1], tabs(false)), 300)
        r.onScreen(tabs(true), 510)
        r.close()
        assertEquals(listOf("Timer", "Stopwatch", "Stopwatch"),
            r.request(listOf("en")).getJSONArray("events").objects().map { it.optString("title", it.optString("label")) })
    }

    @Test fun lateEventForALongerListDoesNotStealAnEarlierPress() {
        val r = Recorder("settings", "Settings")
        val first = list(0, "expanded")
        val last = list(5, "collapsed")
        r.onScreen(first, 10)
        r.onScroll(950)
        r.onScreen(last, 1030)
        r.onTap(Target.of(last.controls.last(), last), 1090)
        r.onScreen(Screen("settings", "Detail", listOf(Control("Back"))), 1630)
        r.close()
        val events = r.request(listOf("en")).getJSONArray("events").objects()
        assertEquals(listOf("Row l"), events.filter { it.optString("kind") == "tap" }.map { it.getString("label") })
        assertEquals("collapsed", events.takeWhile { it.getString("kind") == "screen" }.last().getString("title"))
    }

    @Test fun initialClickIsPreservedEvenWhenFirstSnapshotIsLate() {
        val r = Recorder("settings", "Settings")
        val first = list(0, "start")
        r.onTap(Target.of(first.controls.last(), first), 100)
        r.onScreen(first, 200)
        r.onTouch(500, Place(first.controls[2]))
        r.onScreen(list(6, "other"), 700)
        r.close()
        assertEquals(listOf("tap" to "Row g", "tap" to "Row a"), actions(r))
    }
}
