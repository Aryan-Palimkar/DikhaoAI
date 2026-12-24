package `in`.dikhao.app.phone

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.LinearLayout
import android.widget.TextView
import `in`.dikhao.app.core.Control
import kotlin.math.abs
import kotlin.math.sin

/** The circle and caption over the real app, plus a few small buttons. Only those buttons can be touched. */
class Overlay(private val service: AccessibilityService) {
    class Button(val symbol: String, val name: String, val color: Int = INK, val icon: Int? = null, val press: () -> Unit)

    private val windows = service.getSystemService(WindowManager::class.java)
    private val dp = service.resources.displayMetrics.density
    private var picture: Picture? = null
    /** Everything that can be pressed now, so that the caption covers as little of it as possible. */
    var around: List<Control> = emptyList()
    private var bar: LinearLayout? = null
    private var barNames: List<String> = emptyList()
    private lateinit var barPlace: LayoutParams

    fun show(caption: String, target: Control? = null, thinking: Boolean = false, backHint: Boolean = false, scrollHint: Boolean = false, progress: Pair<Int, Int>? = null) {
        val v = picture ?: Picture().also { windows.addView(it, window(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, LayoutParams.FLAG_NOT_TOUCHABLE)); picture = it }
        v.set(caption, target, thinking, backHint, scrollHint, progress)
        if (target != null) avoid(target)
    }

    fun clear() { picture?.let(windows::removeView); picture = null }

    private var feeler: View? = null

    /**
     * One see-through dot that Android tells of every touch elsewhere on the screen. It does not take the touch, and is not told where it was:
     * other apps' touches arrive as 0, 0, and only those on our own buttons have a place.
     */
    fun feel(touched: () -> Unit) {
        if (feeler != null) return
        feeler = View(service).also { v ->
            v.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            v.setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_OUTSIDE && e.rawX == 0f && e.rawY == 0f) touched(); false }
            windows.addView(v, window(1, 1, LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH).apply { gravity = Gravity.TOP or Gravity.LEFT })
        }
    }

    /** Whether this place is on one of our own buttons. */
    fun holds(x: Int, y: Int) = bar?.let { x >= barPlace.x && x <= barPlace.x + it.width && y >= barPlace.y && y <= barPlace.y + it.height } == true

    /** Presses our own button at this place, for a tap that could not reach it. */
    fun press(x: Int, y: Int): Boolean {
        val b = bar ?: return false
        for (i in 0 until b.childCount) b.getChildAt(i).let { v ->
            if (x - barPlace.x in v.left..v.right && y - barPlace.y in v.top..v.bottom) return v.performClick()
        }
        return false
    }

    fun unfeel() { feeler?.let(windows::removeView); feeler = null }

    private val shields = ArrayList<Pair<Control, View>>()
    private var shieldPressed: () -> Unit = {}

    /** Covers buttons that must not be pressed yet. A press lands on the cover, which explains why. */
    fun cover(controls: List<Control>, name: String, pressed: () -> Unit) {
        fun at(c: Control) = listOf(c.left, c.top, c.right, c.bottom)
        shieldPressed = pressed
        if (shields.map { at(it.first) } == controls.map(::at)) return
        uncover()
        for (c in controls) {
            val v = TextView(service).apply {
                text = "✋"; textSize = 20f; gravity = Gravity.CENTER; contentDescription = name
                background = GradientDrawable().apply { cornerRadius = 28 * dp; setColor(AMBER); setStroke((2 * dp).toInt(), Color.WHITE) }
                setOnClickListener { shieldPressed() }
            }
            val place = window(maxOf(c.right - c.left, (48 * dp).toInt()), maxOf(c.bottom - c.top, (48 * dp).toInt()), 0).apply {
                gravity = Gravity.TOP or Gravity.LEFT
                x = (c.left + c.right) / 2 - width / 2; y = (c.top + c.bottom) / 2 - height / 2
            }
            windows.addView(v, place); shields += c to v
        }
    }

    fun uncover() { shields.forEach { windows.removeView(it.second) }; shields.clear() }

    /** A circle must not stay behind when its button has gone. */
    fun dropIfGone(controls: List<Control>) {
        val t = picture?.target ?: return
        if (controls.none { it.label == t.label && it.left == t.left && it.top == t.top }) clear()
    }

    /** With [keepCovers], a covered send button is never free, not even for a moment. */
    fun hide(keepCovers: Boolean = false) { clear(); if (!keepCovers) uncover(); bar?.let(windows::removeView); bar = null; barNames = emptyList() }

    fun buttons(list: List<Button>) {
        if (bar != null && barNames == list.map { it.name }) return
        bar?.let(windows::removeView)
        barNames = list.map { it.name }
        val box = LinearLayout(service).apply { orientation = LinearLayout.VERTICAL }
        for (b in list) box.addView(TextView(service).apply {
            text = b.symbol; contentDescription = b.name; gravity = Gravity.CENTER
            textSize = if (b.symbol.length > 1) 17f else 22f
            maxLines = 1
            b.icon?.let { foreground = InsetDrawable(service.getDrawable(it), (14 * dp).toInt()) }
            setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(b.color); setStroke((2 * dp).toInt(), Color.WHITE) }
            isClickable = true
            setOnClickListener { b.press() }
            setOnTouchListener(Drag())
        }, LinearLayout.LayoutParams((56 * dp).toInt(), (56 * dp).toInt()).apply { bottomMargin = (10 * dp).toInt() })
        barPlace = window(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0).apply { gravity = Gravity.TOP or Gravity.LEFT; x = (6 * dp).toInt(); y = (service.resources.displayMetrics.heightPixels * 0.36).toInt() }
        windows.addView(box, barPlace)
        bar = box
    }

    /** The phone was turned. Keep our buttons on the screen. */
    fun turned() {
        val b = bar ?: return
        val m = service.resources.displayMetrics
        barPlace.x = (6 * dp).toInt()
        barPlace.y = barPlace.y.coerceIn(0, maxOf(0, m.heightPixels - b.height - (16 * dp).toInt()))
        windows.updateViewLayout(b, barPlace)
    }

    /** Our buttons must never sit on top of the one she needs. */
    private fun avoid(c: Control) {
        val b = bar ?: return
        if (b.width == 0) return
        val hits = c.left < barPlace.x + b.width && c.right > barPlace.x && c.top < barPlace.y + b.height && c.bottom > barPlace.y
        if (!hits) return
        val right = service.resources.displayMetrics.widthPixels - b.width - (6 * dp).toInt()
        barPlace.x = if (c.right > right) (6 * dp).toInt() else right
        // A wide field reaches both sides. Go above it if possible, because a keyboard may be below.
        if (c.right > right && c.left < b.width) barPlace.y = (c.top - b.height - 20 * dp).toInt().takeIf { it > 90 * dp } ?: (c.bottom + 20 * dp).toInt()
        windows.updateViewLayout(b, barPlace)
    }

    private inner class Drag : View.OnTouchListener {
        private var x0 = 0f; private var y0 = 0f; private var px = 0; private var py = 0; private var moved = false
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { x0 = e.rawX; y0 = e.rawY; px = barPlace.x; py = barPlace.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(e.rawX - x0) + abs(e.rawY - y0) > ViewConfiguration.get(service).scaledTouchSlop) moved = true
                    if (moved) { barPlace.x = (px + e.rawX - x0).toInt(); barPlace.y = (py + e.rawY - y0).toInt(); bar?.let { windows.updateViewLayout(it, barPlace) } }
                }
                MotionEvent.ACTION_UP -> if (!moved) v.performClick() else bar?.let {
                    val screen = service.resources.displayMetrics.widthPixels
                    barPlace.x = if (barPlace.x + it.width / 2 < screen / 2) (6 * dp).toInt() else screen - it.width - (6 * dp).toInt()
                    windows.updateViewLayout(it, barPlace)
                }
            }
            return true
        }
    }

    private fun window(w: Int, h: Int, extra: Int) = LayoutParams(
        w, h, LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS or extra, PixelFormat.TRANSLUCENT,
    ).apply { if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }

    private inner class Picture : View(service) {
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val words = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 21 * resources.displayMetrics.scaledDensity; typeface = Typeface.DEFAULT_BOLD }
        private var caption = ""; var target: Control? = null; private set
        private var thinking = false; private var back = false; private var scroll = false
        private var since = 0L
        private var saidSince = 0L
        private var progress: Pair<Int, Int>? = null

        fun set(caption: String, target: Control?, thinking: Boolean, back: Boolean, scroll: Boolean, progress: Pair<Int, Int>?) {
            if (target?.let { it.left to it.top } != this.target?.let { it.left to it.top }) since = SystemClock.uptimeMillis()
            if (caption != this.caption) saidSince = SystemClock.uptimeMillis()
            this.caption = caption; this.target = target; this.thinking = thinking; this.back = back; this.scroll = scroll
            this.progress = progress?.takeIf { it.second in 2..9 }
            contentDescription = caption
            invalidate()
        }

        /** Fast at first, then gentle. */
        private fun settle(part: Float) = 1 - (1 - part.coerceIn(0f, 1f)).let { it * it * it }

        override fun onDraw(canvas: Canvas) {
            val origin = IntArray(2).also(::getLocationOnScreen)
            val t = target
            val now = SystemClock.uptimeMillis()
            if (t != null) {
                val box = RectF(t.left.toFloat(), t.top.toFloat(), t.right.toFloat(), t.bottom.toFloat())
                box.offset(-origin[0].toFloat(), -origin[1].toFloat())
                // Breathes for a few seconds to be noticed, then holds still.
                val moving = ValueAnimator.areAnimatorsEnabled() && now - since < 4000
                // It closes in from outside in a third of a second, which leads the eye to the button.
                val near = if (moving) settle((now - since) / 340f) else 1f
                val grow = if (moving) (10 + 4 * sin((now - since) / 230.0)).toFloat() * dp + (1 - near) * 56 * dp else 8 * dp
                box.inset(-grow, -grow)
                val strong = (255 * (0.25f + 0.75f * near)).toInt()
                val edge = 4 * dp
                if (box.left < edge) box.left = edge; if (box.right > width - edge) box.right = width - edge
                val round = minOf(box.height() / 2, 34 * dp)
                line.color = INK; line.alpha = strong; line.strokeWidth = 11 * dp; canvas.drawRoundRect(box, round, round, line)
                line.color = MARIGOLD; line.alpha = strong; line.strokeWidth = 7 * dp; canvas.drawRoundRect(box, round, round, line)
                if (moving) postInvalidateDelayed(if (near < 1f) 16 else 33)
            }

            val pad = 18 * dp
            // Leave the side with our own buttons free.
            val side = bar?.width?.takeIf { it > 0 }?.let { it + 14 * dp } ?: pad
            val onLeft = bar != null && barPlace.x < width / 2
            val from = if (onLeft) side else 10 * dp
            val to = width - if (onLeft || bar == null) 10 * dp else side
            val text = StaticLayout.Builder.obtain(caption, 0, caption.length, words, (to - from - 2 * pad).toInt().coerceAtLeast(1))
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(0f, 1.15f).build()
            val extra = if (thinking || back || scroll) 34 * dp else 0f
            val dots = if (progress != null) 20 * dp else 0f
            val tall = text.height + extra + dots
            val top = CaptionPlace.top(t, around, from, to, tall + 2 * pad, height, origin[1], dp) + pad
            val eased = if (ValueAnimator.areAnimatorsEnabled()) settle((now - saidSince) / 220f) else 1f
            val whole = canvas.saveLayerAlpha(from - 4 * dp, top - pad - 4 * dp, to + 4 * dp, top + tall + pad + 24 * dp, (255 * (0.35f + 0.65f * eased)).toInt())
            canvas.translate(0f, (1 - eased) * 14 * dp)
            if (eased < 1f) postInvalidateDelayed(16)
            fill.color = if (thinking) AMBER else INK
            canvas.drawRoundRect(RectF(from, top - pad, to, top + tall + pad), 22 * dp, 22 * dp, fill)
            // A light edge, or it disappears on a dark app.
            line.color = Color.argb(150, 255, 255, 255); line.strokeWidth = 1.5f * dp
            canvas.drawRoundRect(RectF(from, top - pad, to, top + tall + pad), 22 * dp, 22 * dp, line)
            progress?.let { (at, all) ->
                for (i in 0 until all) {
                    val x = (from + to) / 2 + (i - (all - 1) / 2f) * 16 * dp
                    fill.color = if (i <= at) MARIGOLD else Color.argb(110, 255, 255, 255)
                    canvas.drawCircle(x, top + 2 * dp, (if (i == at) 5.5f else 3.5f) * dp, fill)
                }
            }
            canvas.save(); canvas.translate(from + pad, top + dots); text.draw(canvas); canvas.restore()
            val cy = top + dots + text.height + 20 * dp
            fill.color = Color.WHITE
            if (thinking) {
                for (i in 0..2) canvas.drawCircle((from + to) / 2 + (i - 1) * 20 * dp, cy, (4 + 2 * sin(now / 180.0 + i)).toFloat() * dp, fill)
                postInvalidateDelayed(50)
            } else if (back || scroll) {
                line.color = MARIGOLD; line.strokeWidth = 5 * dp; line.strokeCap = Paint.Cap.ROUND
                val x = (from + to) / 2
                if (back) { canvas.drawLine(x - 18 * dp, cy, x + 18 * dp, cy, line); canvas.drawLine(x - 18 * dp, cy, x - 7 * dp, cy - 10 * dp, line); canvas.drawLine(x - 18 * dp, cy, x - 7 * dp, cy + 10 * dp, line) }
                else { canvas.drawLine(x, cy - 14 * dp, x, cy + 14 * dp, line); canvas.drawLine(x, cy - 14 * dp, x - 10 * dp, cy - 3 * dp, line); canvas.drawLine(x, cy - 14 * dp, x + 10 * dp, cy - 3 * dp, line) }
            }
            canvas.restoreToCount(whole)
        }
    }

    companion object {
        val INK = Color.rgb(23, 43, 42)
        val TEAL = Color.rgb(0, 102, 93)
        val MARIGOLD = Color.rgb(255, 160, 0)
        val AMBER = Color.rgb(122, 78, 0)
    }
}
