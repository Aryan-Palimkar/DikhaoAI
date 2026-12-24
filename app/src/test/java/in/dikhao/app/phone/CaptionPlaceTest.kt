package `in`.dikhao.app.phone

import `in`.dikhao.app.core.Control
import `in`.dikhao.app.core.Role
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptionPlaceTest {
    private fun at(l: Int, t: Int, r: Int, b: Int, role: Role = Role.BUTTON) = Control("x", "", role, left = l, top = t, right = r, bottom = b)
    private fun place(target: Control?, others: List<Control>) = CaptionPlace.top(target, others + listOfNotNull(target), 180f, 1050f, 220f, 2400, 0, 2.6f)

    private val pad = (0..3).flatMap { row -> (0..2).map { col -> at(140 + col * 275, 690 + row * 275, 400 + col * 275, 950 + row * 275, Role.KEY) } }

    @Test fun staysOffTheNumberPad() = pad.take(10).forEach { key ->
        val top = place(key, pad)
        assertTrue("$top", top + 220 <= 690 || top >= 1775)
    }

    @Test fun neverCoversTheCircledButton() = listOf(at(0, 60, 1080, 300), at(870, 1930, 1010, 2090), at(0, 1000, 1080, 1200), at(130, 2130, 400, 2340, Role.TAB)).forEach { b ->
        val top = place(b, emptyList())
        assertTrue("$top", top + 220 <= b.top || top >= b.bottom)
    }

    @Test fun staysOffHerPhotos() {
        val photos = (0..5).map { at(it % 3 * 364, 280 + it / 3 * 350, it % 3 * 364 + 352, 620 + it / 3 * 350, Role.ITEM) }
        assertTrue(place(null, photos) >= 970)
    }

    @Test fun staysAboveTheKeyboard() = assertTrue(place(at(130, 1500, 930, 1640, Role.FIELD), emptyList()) + 220 <= 1500)
}
