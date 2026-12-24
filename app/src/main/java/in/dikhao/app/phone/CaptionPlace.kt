package `in`.dikhao.app.phone

import `in`.dikhao.app.core.Control
import `in`.dikhao.app.core.Role
import kotlin.math.abs

/** A part of the screen, in screen pixels. */
internal data class Area(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val wide get() = right - left
    val tall get() = bottom - top
    fun shared(o: Area) = maxOf(0f, minOf(right, o.right) - maxOf(left, o.left)) * maxOf(0f, minOf(bottom, o.bottom) - maxOf(top, o.top))
    fun grown(by: Float) = Area(left - by, top - by, right + by, bottom + by)
}

internal val Control.area get() = Area(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())

/** Finds the place for the caption: close to the circled button, never over it, and over as few other buttons as possible. */
internal object CaptionPlace {
    /** [clear] is false when it had to touch the button or did not fit. */
    class Spot(val x: Float, val y: Float, val clear: Boolean)

    /**
     * [room] is what is free: without the status bar, a keyboard and our own buttons. [stay] is where the caption is now.
     * It stays there unless another place is clearly better, so that nobody has to look for it again.
     */
    fun find(target: Control?, others: List<Control>, room: Area, wide: Float, tall: Float, dp: Float, keyboard: Boolean = false, stay: Spot? = null): Spot {
        val button = target?.area
        // Room for the ring as well.
        val keep = button?.grown(18 * dp)
        val taken = others.map { it.area to if (it.role == Role.KEY) 3f else 1f }
        fun card(x: Float, y: Float) = Area(x, y, x + wide, y + tall)
        fun hits(c: Area) = keep != null && c.shared(keep) > 0
        fun cost(x: Float, y: Float): Float {
            val c = card(x, y)
            // Number buttons matter most, because she must see which ones there are.
            val covered = taken.sumOf { (a, weight) -> (c.shared(a) * weight).toDouble() }.toFloat() / (wide * tall)
            // Nothing is circled, so stay in the upper part, where she looks first.
            if (button == null || keep == null) return 2 * covered + abs(y - room.top - room.tall * 0.15f) / room.tall + abs(x + wide / 2 - (room.left + room.right) / 2) / room.wide / 10
            if (hits(c)) return 100 + 100 * c.shared(button) / (wide * tall) + c.shared(keep) / (wide * tall)
            val away = maxOf(keep.top - c.bottom, c.top - keep.bottom, keep.left - c.right, c.left - keep.right, 0f)
            // The heading at the top tells her where she is.
            val heading = if (y < room.top + room.tall * 0.09f) 0.3f else 0f
            // A keyboard may open below a box that is being filled.
            val low = if (target.role == Role.FIELD && !keyboard && c.bottom > room.top + room.tall * 0.62f) 1.5f else 0f
            return 2 * covered + away / room.tall + heading + low + abs(x + wide / 2 - (button.left + button.right) / 2) / room.wide / 10
        }
        val last = room.bottom - tall
        val fits = last >= room.top && wide <= room.wide + 1
        val ys = generateSequence(room.top) { it + 12 * dp }.takeWhile { it < last }.toMutableList()
        if (fits) ys += last else ys += room.top
        if (keep != null) for (y in listOf(keep.top - tall, keep.bottom)) if (y >= room.top && y <= last) ys += y
        val spare = maxOf(0f, room.wide - wide)
        val xs = if (spare < 8 * dp) listOf(room.left) else listOf(room.left, room.left + spare / 2, room.left + spare)
        val (best, x, y) = xs.flatMap { x -> ys.map { y -> Triple(cost(x, y), x, y) } }.minBy { it.first }
        if (stay != null && stay.x >= room.left - 1 && stay.x + wide <= room.right + 1 && stay.y >= room.top - 1 && stay.y <= last + 1 && cost(stay.x, stay.y) <= best + 0.15f)
            return Spot(stay.x, stay.y, fits && !hits(card(stay.x, stay.y)))
        return Spot(x, y, fits && !hits(card(x, y)))
    }
}

/** The ring fits the button: round for a small icon, a rounded box for a row or a field. */
internal object RingShape {
    class Ring(val box: Area, val round: Float)

    fun around(c: Area, screen: Area, dp: Float): Ring {
        val small = maxOf(c.wide, c.tall) <= 76 * dp && maxOf(c.wide, c.tall) <= 1.5f * minOf(c.wide, c.tall)
        val box = if (small) {
            val r = maxOf(c.wide, c.tall) / 2 + 7 * dp
            val x = (c.left + c.right) / 2; val y = (c.top + c.bottom) / 2
            Area(x - r, y - r, x + r, y + r)
        } else c.grown(7 * dp)
        // Never off the screen, or a side of it is missing.
        val edge = 5 * dp
        val left = maxOf(box.left, screen.left + edge); val top = maxOf(box.top, screen.top + edge)
        val inside = Area(left, top, maxOf(left + 1, minOf(box.right, screen.right - edge)), maxOf(top + 1, minOf(box.bottom, screen.bottom - edge)))
        val half = minOf(inside.wide, inside.tall) / 2
        return Ring(inside, if (small) half else minOf(half, 24 * dp))
    }
}
