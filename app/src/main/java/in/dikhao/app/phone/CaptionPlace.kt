package `in`.dikhao.app.phone

import `in`.dikhao.app.core.Control
import `in`.dikhao.app.core.Role
import kotlin.math.abs

/** Finds the place for the caption: close to the circled button, never over it, and over as few other buttons as possible. */
internal object CaptionPlace {
    fun top(target: Control?, others: List<Control>, from: Float, to: Float, tall: Float, height: Int, shift: Int, dp: Float): Float {
        val gap = 24 * dp
        val above = (target?.top ?: 0) - shift - gap
        val below = (target?.bottom ?: 0) - shift + gap
        // A keyboard may be open below a box that is being filled.
        val lowest = height * (if (target == null || target.role == Role.FIELD) 0.62f else 0.9f)
        val places = generateSequence(height * 0.06f) { it + 12 * dp }.takeWhile { it + tall <= lowest }.toList().ifEmpty { listOf(height * 0.06f) }
        fun cost(top: Float): Float {
            val bottom = top + tall
            val covered = others.sumOf { c ->
                val w = minOf(to, c.right.toFloat()) - maxOf(from, c.left.toFloat())
                val h = minOf(bottom, (c.bottom - shift).toFloat()) - maxOf(top, (c.top - shift).toFloat())
                // Number buttons matter most, because she must see which ones there are.
                if (w <= 0 || h <= 0) 0.0 else (w * h).toDouble() * (if (c.role == Role.KEY) 3 else 1)
            } / ((to - from) * tall)
            // Nothing is circled, so stay in the upper part, where she looks first.
            if (target == null) return (2 * covered).toFloat() + abs(top - height * 0.2f) / height
            val away = if (bottom <= above) above - bottom else if (top >= below) top - below else return 100f - abs((top + bottom) / 2 - (above + below) / 2) / height
            // The heading at the top tells her where she is.
            return (2 * covered).toFloat() + away / height + (if (top < height * 0.14f) 0.3f else 0f)
        }
        return places.minBy(::cost)
    }
}
