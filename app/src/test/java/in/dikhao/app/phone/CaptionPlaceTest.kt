package `in`.dikhao.app.phone

import `in`.dikhao.app.core.Control
import `in`.dikhao.app.core.Role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptionPlaceTest {
    private val dp = 2.6f
    private val room = Area(180f, 90f, 1050f, 2300f)
    private fun at(l: Int, t: Int, r: Int, b: Int, role: Role = Role.BUTTON) = Control("x", "", role, left = l, top = t, right = r, bottom = b)
    private fun place(target: Control?, others: List<Control>, room: Area = this.room, wide: Float = room.wide, stay: CaptionPlace.Spot? = null, keyboard: Boolean = false) =
        CaptionPlace.find(target, others + listOfNotNull(target), room, wide, 220f, dp, keyboard, stay)

    private val pad = (0..3).flatMap { row -> (0..2).map { col -> at(140 + col * 275, 690 + row * 275, 400 + col * 275, 950 + row * 275, Role.KEY) } }

    @Test fun staysOffTheNumberPad() = pad.take(10).forEach { key ->
        val top = place(key, pad).y
        // Places are not whole pixels.
        assertTrue("$top", top + 220 <= 691 || top >= 1774)
    }

    @Test fun neverCoversTheCircledButton() = listOf(at(0, 60, 1080, 300), at(870, 1930, 1010, 2090), at(0, 1000, 1080, 1200), at(130, 2130, 400, 2340, Role.TAB)).forEach { b ->
        val p = place(b, emptyList())
        assertTrue("${p.y}", p.clear && (p.y + 220 <= b.top || p.y >= b.bottom))
    }

    @Test fun staysOffHerPhotos() {
        val photos = (0..5).map { at(it % 3 * 364, 280 + it / 3 * 350, it % 3 * 364 + 352, 620 + it / 3 * 350, Role.ITEM) }
        assertTrue(place(null, photos).y >= 970)
    }

    @Test fun staysAboveTheKeyboard() {
        assertTrue(place(at(130, 1500, 930, 1640, Role.FIELD), emptyList()).y + 220 <= 1500)
        val p = place(at(130, 700, 930, 840, Role.FIELD), emptyList(), room.copy(bottom = 1300f), keyboard = true)
        assertTrue("${p.y}", p.clear && p.y + 220 <= 1300)
    }

    @Test fun goesBesideTheButtonWhenThePhoneLiesOnItsSide() {
        val button = at(1500, 350, 1650, 500)
        val p = place(button, emptyList(), Area(200f, 80f, 2300f, 620f), wide = 1000f)
        assertTrue(p.clear && Area(p.x, p.y, p.x + 1000, p.y + 220).shared(button.area) == 0f)
        assertTrue(p.x >= 200 && p.x + 1000 <= 2300 && p.y >= 80 && p.y + 220 <= 620)
    }

    @Test fun saysSoWhenThereIsNoRoom() {
        assertFalse(place(at(0, 100, 1080, 280), emptyList(), room.copy(bottom = 400f)).clear)
        assertFalse(place(null, emptyList(), room.copy(bottom = 200f)).clear)
    }

    @Test fun staysWhereItIsForASmallGain() {
        val first = place(null, emptyList())
        val now = CaptionPlace.Spot(first.x, first.y + 60, true)
        assertEquals(now.y, place(null, emptyList(), stay = now).y, 0f)
        // Not when it would lie on the button.
        val button = at(200, first.y.toInt(), 900, first.y.toInt() + 200)
        val p = place(button, emptyList(), stay = now)
        assertTrue(p.clear && p.y != now.y)
    }

    @Test fun theRingFitsTheButton() {
        val screen = Area(0f, 0f, 1080f, 2400f)
        val icon = RingShape.around(Area(500f, 500f, 630f, 610f), screen, dp)
        assertEquals(icon.box.wide, icon.box.tall, 0.01f)
        assertEquals(icon.box.wide / 2, icon.round, 0.01f)
        val row = RingShape.around(Area(0f, 1000f, 1080f, 1200f), screen, dp)
        assertTrue(row.box.left > 0 && row.box.right < 1080 && row.box.top < 1000 && row.round < row.box.tall / 2)
        // Partly outside the screen, and even wholly outside, it still is a ring.
        for (c in listOf(Area(1000f, 2350f, 1120f, 2470f), Area(1200f, 2500f, 1300f, 2600f))) RingShape.around(c, screen, dp).let { assertTrue(it.box.wide >= 1 && it.box.tall >= 1 && it.round > 0) }
    }
}
