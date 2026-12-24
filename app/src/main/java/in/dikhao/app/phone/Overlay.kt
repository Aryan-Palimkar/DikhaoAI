package `in`.dikhao.app.phone

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import `in`.dikhao.app.Dikhao.t
import `in`.dikhao.app.core.Control
import kotlin.math.abs

/** The ring and caption over the real app, plus a few small buttons. Only those buttons can be touched. */
class Overlay(private val service: AccessibilityService) {
    /** [label] is written under the button. [name] is for screen readers. */
    class Button(val symbol: String, val name: String, val color: Int = INK, val icon: Int? = null, val label: String? = null, val press: () -> Unit)

    private val windows = service.getSystemService(WindowManager::class.java)
    private val dp get() = service.resources.displayMetrics.density
    private fun px(n: Float) = (n * dp).toInt()
    private var picture: Stage? = null
    /** Everything that can be pressed now, so that the caption covers as little of it as possible. */
    var around: List<Control> = emptyList()
    private var bar: LinearLayout? = null
    private var barNames: List<String> = emptyList()
    private var resting = false
    private lateinit var barPlace: LayoutParams
    /** Where the last ring was and when it went, so that the next one can start from there. */
    private var lastRing: Area? = null
    private var lastRingAt = 0L
    private var lastSaid = ""
    private var warned = false
    private var pressingCover = false

    /** A window may already be gone, for example when the service is being switched off. */
    private fun add(v: View, at: LayoutParams) = runCatching { windows.addView(v, at) }.isSuccess
    private fun remove(v: View) { runCatching { windows.removeView(v) } }
    private fun move(v: View, to: LayoutParams) { runCatching { windows.updateViewLayout(v, to) } }

    fun show(caption: String, target: Control? = null, thinking: Boolean = false, backHint: Boolean = false, scrollHint: Boolean = false, progress: Pair<Int, Int>? = null) {
        if (target != null) avoid(target)
        val v = picture ?: Stage(service, ::free, ::whole, lastRing?.takeIf { SystemClock.uptimeMillis() - lastRingAt < 2500 }).also {
            if (!add(it, window(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, LayoutParams.FLAG_NOT_TOUCHABLE))) return
            picture = it
        }
        // The reason why Send is covered keeps its own look for as long as it is shown.
        warned = pressingCover || warned && caption == lastSaid
        lastSaid = caption
        val done = caption.startsWith("✓")
        val lines = (if (done) caption.drop(1) else caption).trim().split("\n", limit = 2)
        val steps = progress?.takeIf { it.second >= 2 && it.first in 0 until it.second }
        val said = Said(
            if (done) Look.DONE else if (warned) Look.WARN else if (thinking) Look.LOOKING else if (target == null && (resting || "▶" in caption)) Look.PAUSED else Look.STEP,
            if (done) Sign.CHECK else if (thinking) Sign.DOTS else if (backHint) Sign.BACK else if (scrollHint) Sign.SCROLL else null,
            lines[0], lines.getOrElse(1) { "" },
            if (warned) t("अभी मत भेजिए", "Do not send yet") else steps?.let { (at, all) -> t("$all में से ${at + 1}", "Step ${at + 1} of $all") } ?: t("दिखाओ", "Dikhao"),
            steps?.first ?: 0, steps?.second ?: 0,
        )
        v.set(said, target, around, keyboard())
    }

    fun clear() {
        picture?.let { v -> v.ring?.let { lastRing = it; lastRingAt = SystemClock.uptimeMillis() }; remove(v) }
        picture = null
    }

    /** The top of an open keyboard. Not asked while teaching, when nothing may keep the touches waiting. */
    private fun keyboard(): Float? {
        if (feeler != null) return null
        val r = android.graphics.Rect()
        return runCatching {
            service.windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }?.let { it.getBoundsInScreen(r); r.top.toFloat() }
        }.getOrNull()?.takeIf { it > 0 && r.height() > 60 * dp }
    }

    private var safe: Area? = null

    /** The screen without the status bar, the buttons of the phone and a camera hole. */
    private fun safe() = safe ?: (if (Build.VERSION.SDK_INT >= 30) runCatching {
        val m = windows.currentWindowMetrics
        val i = m.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        m.bounds.let { Area(it.left + i.left.toFloat(), it.top + i.top.toFloat(), it.right - i.right.toFloat(), it.bottom - i.bottom.toFloat()) }
    }.getOrNull() else null)?.takeIf { it.wide > 0 && it.tall > 0 }.let { it ?: older() }.also { safe = it }

    private fun older(): Area {
        val r = service.resources; val m = r.displayMetrics
        val id = r.getIdentifier("status_bar_height", "dimen", "android")
        return Area(0f, (if (id != 0) r.getDimensionPixelSize(id) else px(24f)).toFloat(), m.widthPixels.toFloat(), m.heightPixels.toFloat())
    }

    private fun whole() = picture?.let { v ->
        val at = IntArray(2).also(v::getLocationOnScreen)
        Area(at[0].toFloat(), at[1].toFloat(), at[0] + v.width.toFloat(), at[1] + v.height.toFloat())
    } ?: safe()

    /** Where the caption may be. The side with our own buttons stays free. */
    private fun free(): Area {
        val s = safe().let { Area(it.left + 10 * dp, it.top + 8 * dp, it.right - 10 * dp, it.bottom - 10 * dp) }
        val b = bar ?: return s
        return if (onLeft()) s.copy(left = barPlace.x + b.measuredWidth + 8 * dp) else s.copy(right = barPlace.x - 8 * dp)
    }

    private fun onLeft() = bar?.let { barPlace.x + it.measuredWidth / 2 < safe().let { s -> (s.left + s.right) / 2 } } != false

    private var feeler: View? = null

    /**
     * One see-through dot that Android tells of every touch elsewhere on the screen. It does not take the touch, and is not told where it was:
     * other apps' touches arrive as 0, 0, and only those on our own buttons have a place.
     */
    fun feel(touched: (Long) -> Unit) {
        if (feeler != null) return
        feeler = View(service).also { v ->
            v.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            v.setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_OUTSIDE && e.rawX == 0f && e.rawY == 0f) touched(e.downTime); false }
            if (!add(v, window(1, 1, LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH).apply { gravity = Gravity.TOP or Gravity.LEFT })) return
        }
    }

    /** Whether this place is on one of our own buttons. */
    fun holds(x: Int, y: Int) = bar?.let { x >= barPlace.x && x <= barPlace.x + it.width && y >= barPlace.y && y <= barPlace.y + it.height } == true

    fun unfeel() { feeler?.let(::remove); feeler = null }

    private class Shield(val view: TextView, val place: LayoutParams, var at: List<Int>)
    private val shields = ArrayList<Shield>()
    private var shieldPressed: () -> Unit = {}

    /** Covers buttons that must not be pressed yet. A press lands on the cover, which explains why. */
    fun cover(controls: List<Control>, name: String, pressed: () -> Unit) {
        shieldPressed = pressed
        while (shields.size > controls.size) remove(shields.removeAt(shields.lastIndex).view)
        for ((i, c) in controls.withIndex()) {
            val at = listOf(c.left, c.top, c.right, c.bottom)
            val old = shields.getOrNull(i)
            // A cover moves along with its button, so that the button is never free in between.
            if (old == null || old.at != at) {
                val place = old?.place ?: window(0, 0, 0).apply { gravity = Gravity.TOP or Gravity.LEFT }
                place.width = maxOf(c.right - c.left, px(48f)); place.height = maxOf(c.bottom - c.top, px(48f))
                place.x = (c.left + c.right) / 2 - place.width / 2; place.y = (c.top + c.bottom) / 2 - place.height / 2
                if (old != null) { old.at = at; move(old.view, place) }
                else { val v = lock(); if (add(v, place)) shields += Shield(v, place, at) else continue }
            }
            shields.getOrNull(i)?.let { name(it, name) }
        }
    }

    private fun lock() = TextView(service).apply {
        gravity = Gravity.CENTER; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
        setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
        background = GradientDrawable().apply { cornerRadius = 28 * dp; setColor(AMBER); setStroke(px(2f), Color.rgb(255, 232, 196)) }
        setOnClickListener { pressingCover = true; try { shieldPressed() } finally { pressingCover = false } }
    }

    /** A wide button has room for the words. On a small one, the lock is enough. */
    private fun name(s: Shield, name: String) {
        val v = s.view
        val key = name to (s.place.width to s.place.height)
        if (v.tag == key) return
        v.tag = key
        val size = px(24f)
        val lock = Glyph(Glyphs.LOCK, Color.WHITE, size).apply { setBounds(0, 0, size, size) }
        v.contentDescription = name
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX, minOf(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 16f, service.resources.displayMetrics), s.place.height * 0.4f))
        val words = s.place.width >= v.paint.measureText(name) + size + 40 * dp
        v.text = if (words) name else ""
        v.compoundDrawablePadding = if (words) px(8f) else 0
        val side = if (words) px(14f) else (s.place.width - size) / 2
        v.setPadding(side, 0, if (words) side else 0, 0)
        v.gravity = if (words) Gravity.CENTER else Gravity.CENTER_VERTICAL or Gravity.LEFT
        v.setCompoundDrawables(lock, null, null, null)
    }

    fun uncover() { shields.forEach { remove(it.view) }; shields.clear() }

    /** A ring must not stay behind when its button has gone. */
    fun dropIfGone(controls: List<Control>) {
        val t = picture?.target ?: return
        if (controls.none { it.label == t.label && it.left == t.left && it.top == t.top }) clear()
    }

    /** With [keepCovers], a covered send button is never free, not even for a moment. */
    fun hide(keepCovers: Boolean = false) {
        clear(); if (!keepCovers) uncover()
        bar?.let(::remove); bar = null; barNames = emptyList(); resting = false
        lastRing = null; safe = null
    }

    fun buttons(list: List<Button>) {
        if (bar != null && barNames == list.map { it.name }) return
        bar?.let(::remove)
        barNames = list.map { it.name }
        resting = list.any { it.symbol == "▶" }
        val box = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(px(5f), px(5f), px(5f), px(5f))
            background = GradientDrawable().apply { cornerRadius = 30 * dp; setColor(Tint.FOREST); setStroke(px(1.5f), Tint.EDGE) }
            // It can be held between the buttons too.
            setOnTouchListener(Drag())
        }
        for (b in list) box.addView(button(b), LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        // Known before it is on the screen, so that the caption can leave room for it at once.
        box.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val right = ::barPlace.isInitialized && !leftSide
        val y = if (::barPlace.isInitialized) barPlace.y else safe().let { (it.top + it.tall * 0.3f).toInt() }
        barPlace = window(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0).apply { gravity = Gravity.TOP or Gravity.LEFT; this.y = y }
        toSide(box, !right)
        if (!add(box, barPlace)) { barNames = emptyList(); bar = null; return }
        bar = box
        picture?.target?.let(::avoid)
        picture?.arrange()
    }

    private var leftSide = true

    /** To one side, and wholly on the screen. */
    private fun toSide(b: View, left: Boolean) {
        val s = safe()
        leftSide = left
        barPlace.x = if (left) (s.left + 6 * dp).toInt() else (s.right - b.measuredWidth - 6 * dp).toInt()
        val top = (s.top + 4 * dp).toInt()
        barPlace.y = barPlace.y.coerceIn(top, maxOf(top, (s.bottom - b.measuredHeight - 6 * dp).toInt()))
    }

    /** The main button is a bright disc. The others lie flat on the dark ground, so that they do not compete with it. */
    private fun button(b: Button): View {
        val main = b.color == TEAL
        val ink = if (main) INK else Color.WHITE
        fun disc(color: Int) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }
        val face = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), disc(if (main) Tint.PALE else Color.argb(70, 255, 255, 255)))
            addState(intArrayOf(), disc(if (main) Tint.LIME else Color.TRANSPARENT))
        }
        val size = px(if (main) 52f else 48f)
        val sign: Drawable? = b.icon?.let { service.getDrawable(it) } ?: Glyphs.of(b.symbol)?.let { Glyph(it, ink, px(if (main) 28f else 23f)) }
        val top = if (sign != null) ImageView(service).apply { scaleType = ImageView.ScaleType.CENTER; setImageDrawable(sign) }
            else TextView(service).apply {
                text = b.symbol; gravity = Gravity.CENTER; maxLines = 1
                setTextSize(TypedValue.COMPLEX_UNIT_PX, 17 * dp); setTextColor(ink); typeface = Typeface.DEFAULT_BOLD
            }
        top.background = face
        top.isDuplicateParentStateEnabled = true
        top.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        return LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            addView(top, LinearLayout.LayoutParams(size, size))
            b.label?.let { words ->
                addView(TextView(service).apply {
                    text = words; gravity = Gravity.CENTER; maxLines = 1; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
                    // It grows with large text only as far as the narrow bar allows.
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, 13 * dp * service.resources.configuration.fontScale.coerceIn(1f, 1.25f))
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { bottomMargin = px(3f) })
            }
            contentDescription = b.name
            isClickable = true
            setOnClickListener { b.press() }
            setOnTouchListener(Drag())
        }
    }

    /** The phone was turned. Keep our buttons on the screen. */
    fun turned() {
        safe = null; lastRing = null
        val b = bar ?: return
        toSide(b, leftSide)
        move(b, barPlace)
        picture?.arrange()
    }

    /** Our buttons must never sit on top of the one she needs. */
    private fun avoid(c: Control) {
        val b = bar ?: return
        val wide = b.measuredWidth; val tall = b.measuredHeight
        val need = c.area.grown(12 * dp)
        fun hits() = need.shared(Area(barPlace.x.toFloat(), barPlace.y.toFloat(), barPlace.x + wide.toFloat(), barPlace.y + tall.toFloat())) > 0
        if (!hits()) return
        toSide(b, !leftSide)
        // A wide field reaches both sides. Go above it if possible, because a keyboard may be below.
        if (hits()) {
            toSide(b, !leftSide)
            val s = safe()
            barPlace.y = (need.top - tall).toInt().takeIf { it > s.top } ?: need.bottom.toInt()
            toSide(b, leftSide)
        }
        move(b, barPlace)
    }

    private inner class Drag : View.OnTouchListener {
        private var x0 = 0f; private var y0 = 0f; private var px = 0; private var py = 0; private var moved = false
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { x0 = e.rawX; y0 = e.rawY; px = barPlace.x; py = barPlace.y; moved = false; v.isPressed = true }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(e.rawX - x0) + abs(e.rawY - y0) > ViewConfiguration.get(service).scaledTouchSlop) { moved = true; v.isPressed = false }
                    if (moved) { barPlace.x = (px + e.rawX - x0).toInt(); barPlace.y = (py + e.rawY - y0).toInt(); bar?.let { move(it, barPlace) } }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    if (moved) bar?.let { toSide(it, onLeft()); move(it, barPlace); picture?.arrange() }
                    else if (e.actionMasked == MotionEvent.ACTION_UP) v.performClick()
                }
            }
            return true
        }
    }

    private fun window(w: Int, h: Int, extra: Int) = LayoutParams(
        w, h, LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS or extra, PixelFormat.TRANSLUCENT,
    ).apply { if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }

    companion object {
        val INK = Color.rgb(21, 28, 25)
        val TEAL = Color.rgb(23, 87, 66)
        val MARIGOLD = Color.rgb(255, 160, 0)
        val AMBER = Color.rgb(110, 70, 0)
    }
}
