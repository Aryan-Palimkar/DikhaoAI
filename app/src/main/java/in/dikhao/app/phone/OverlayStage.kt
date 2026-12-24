package `in`.dikhao.app.phone

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import `in`.dikhao.app.core.Control
import kotlin.math.PI
import kotlin.math.cos

/**
 * The one see-through window with the ring and the caption. Each is its own small view, so a movement redraws only that part of the screen.
 * [space] gives the free part of the screen without our own buttons, and [from] is where the last ring was a moment ago.
 */
internal class Stage(context: Context, private val space: () -> Area, private val screen: () -> Area, private val from: Area?) : ViewGroup(context) {
    private fun dp(n: Float) = resources.dp(n)
    private val halo = Hoop(context, soft = true); private val hoop = Hoop(context, soft = false); private val card = Card(context)
    var target: Control? = null; private set
    /** Where the ring is now, on the screen. */
    var ring: Area? = null; private set
    private var said: Said? = null
    private var around: List<Control> = emptyList()
    private var keyboard: Float? = null
    private var done: List<Any?>? = null
    private var spot: CaptionPlace.Spot? = null
    private var move: ValueAnimator? = null; private var pulse: ValueAnimator? = null

    init { clipChildren = false; addView(halo); addView(hoop); addView(card); halo.visibility = GONE; hoop.visibility = GONE }

    fun set(said: Said, target: Control?, around: List<Control>, keyboard: Float?) {
        this.said = said; this.target = target; this.around = around; this.keyboard = keyboard
        contentDescription = listOf(said.text, said.more).filter { it.isNotEmpty() }.joinToString("\n")
        arrange()
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) = arrange()

    /** Moving our own drawings is no news to the service, which would read the screen again for each step of it. */
    override fun notifySubtreeAccessibilityStateChanged(child: View, source: View, changeType: Int) {}

    override fun onDetachedFromWindow() { move?.cancel(); pulse?.cancel(); card.animate().cancel(); super.onDetachedFromWindow() }

    /** Does nothing unless something has changed, because it is called for every look at the screen. */
    fun arrange() {
        val said = said ?: return
        if (width == 0 || height == 0) return
        val origin = IntArray(2).also(::getLocationOnScreen)
        val room = space(); val t = target
        val now = listOf(said, t, around, keyboard, room, width, height, origin[0], origin[1])
        if (now == done) return
        done = now
        circle(t, origin)

        val before = card.face; val same = before?.said == said
        val free = keyboard?.let { room.copy(bottom = minOf(room.bottom, it - dp(8f))) }?.takeIf { it.tall > dp(64f) } ?: room
        val dp = resources.displayMetrics.density
        fun put(f: Face, r: Area, stay: CaptionPlace.Spot? = null) = CaptionPlace.find(t, around, r, f.wide.toFloat(), f.tall.toFloat(), dp, keyboard != null, stay)
        var face = before?.takeIf { same }
        var place = face?.let { put(it, free, spot) }?.takeIf { it.clear }
        if (place == null) {
            face = null
            val widths = listOf(440f, 300f).map { minOf(dp(it), room.wide).toInt().coerceAtLeast(1) }.distinct()
            // Smaller letters only where the card would not fit beside the button. The last way out is to lie over the keyboard, never over the button.
            search@ for (r in listOf(free, room).distinct()) for ((k, tight) in SIZES) for (w in widths) {
                val f = Face(said, w, k, tight, context)
                if (k < 1 && !f.readable) continue
                val p = put(f, r)
                val better = place?.clear != true || p.clear
                if (better) { face = f; place = p }
                // Without a button to point at, it should not fill the screen either.
                if (p.clear && (t != null || tight || f.tall <= r.tall * 0.55f)) break@search
            }
        }
        val f = face ?: return; val p = place ?: return
        val old = spot?.takeIf { same }
        spot = p
        card.put(f, (p.x - origin[0]).toInt(), (p.y - origin[1]).toInt())
        if (old != null && old.y == p.y && old.x == p.x) return
        card.animate().cancel()
        card.translationX = if (old != null) old.x - p.x else 0f
        card.translationY = if (old != null) old.y - p.y else dp(14f)
        card.alpha = if (old != null) 1f else 0.35f
        card.animate().alpha(1f).translationX(0f).translationY(0f).setDuration(220).setInterpolator(DecelerateInterpolator(1.6f)).start()
    }

    private var circled: Control? = null

    private fun circle(t: Control?, origin: IntArray) {
        if (t == null) {
            move?.cancel(); pulse?.cancel(); halo.visibility = GONE; hoop.visibility = GONE; ring = null; circled = null
            return
        }
        val fits = RingShape.around(t.area, screen(), resources.displayMetrics.density)
        val new = circled?.label != t.label || circled?.role != t.role
        val at = ring ?: from
        circled = t
        if (ring == fits.box && !new) return
        move?.cancel()
        hoop.visibility = VISIBLE; halo.visibility = VISIBLE
        fun lay(a: Area) {
            ring = a
            val inside = a.copy(left = a.left - origin[0], top = a.top - origin[1], right = a.right - origin[0], bottom = a.bottom - origin[1])
            val round = minOf(fits.round, minOf(a.wide, a.tall) / 2).let { if (fits.round * 2 >= minOf(fits.box.wide, fits.box.tall) - 1) minOf(a.wide, a.tall) / 2 else it }
            hoop.put(inside, round); halo.put(inside, round)
        }
        if (!moves()) { lay(fits.box); hoop.alpha = 1f; halo.alpha = 0.5f; return }
        // It slides over from the last button. The first one closes in from outside, which leads the eye to it.
        val start = at ?: fits.box.grown(dp(44f))
        fun part(f: Float, a: Float, b: Float) = a + (b - a) * f
        lay(start)
        move = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (at == null) 340 else 260; interpolator = DecelerateInterpolator(1.8f)
            addUpdateListener {
                val f = it.animatedValue as Float
                lay(if (f >= 1f) fits.box else Area(part(f, start.left, fits.box.left), part(f, start.top, fits.box.top), part(f, start.right, fits.box.right), part(f, start.bottom, fits.box.bottom)))
                if (at == null) hoop.alpha = 0.25f + 0.75f * f
            }
            start()
        }
        if (at != null) hoop.alpha = 1f
        if (new) breathe()
    }

    /** A soft glow comes and goes three times to be noticed, then holds still. */
    private fun breathe() {
        pulse?.cancel()
        halo.alpha = 0f
        pulse = ValueAnimator.ofFloat(0f, 3.5f).apply {
            duration = 4900; startDelay = 200; interpolator = LinearInterpolator()
            addUpdateListener { halo.alpha = 0.5f * (1 - cos((it.animatedValue as Float) * 2 * PI).toFloat()) * 0.9f }
            start()
        }
    }

    private companion object { val SIZES = listOf(1f to false, 0.88f to false, 0.88f to true, 0.76f to true, 0.66f to true, 0.55f to true) }
}

/** One ring. A dark line on both sides keeps it visible on light and dark apps. */
internal class Hoop(context: Context, private val soft: Boolean) : View(context) {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val margin = resources.dp(if (soft) 14f else 6f)
    private var round = 0f

    fun put(a: Area, round: Float) {
        if (this.round != round) { this.round = round; invalidate() }
        layout((a.left - margin).toInt(), (a.top - margin).toInt(), (a.right + margin).toInt(), (a.bottom + margin).toInt())
    }

    override fun hasOverlappingRendering() = false

    override fun onDraw(canvas: Canvas) {
        fun line(color: Int, wide: Float, out: Float) {
            pen.color = color; pen.strokeWidth = resources.dp(wide)
            val m = margin - resources.dp(out); val r = round + resources.dp(out)
            canvas.drawRoundRect(m, m, width - m, height - m, r, r, pen)
        }
        if (soft) { line(0x59FFA000, 8f, 8f); return }
        line(Overlay.INK, 9f, 0f)
        line(Overlay.MARIGOLD, 5.5f, 0f)
    }
}
