package `in`.dikhao.app.phone

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.SystemClock
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import `in`.dikhao.app.R
import kotlin.math.sin

internal enum class Look(val ground: Int, val ink: Int = Color.WHITE, val soft: Int = Tint.SOFT, val accent: Int = Overlay.MARIGOLD) {
    STEP(Tint.FOREST), LOOKING(Tint.FOREST), PAUSED(Tint.SLATE), WARN(Overlay.AMBER, soft = Color.rgb(255, 232, 196)),
    DONE(Tint.PALE, Overlay.INK, Color.rgb(62, 82, 73), Tint.FOREST)
}

/** A small moving picture under the words. */
internal enum class Sign(val wide: Float, val tall: Float) { BACK(92f, 62f), SCROLL(92f, 62f), DOTS(52f, 16f), CHECK(76f, 76f) }

internal data class Said(val look: Look, val sign: Sign?, val text: String, val more: String, val head: String, val at: Int = 0, val all: Int = 0)

/** Everything of a caption, measured for one width. [k] makes the letters smaller where there is little room, and [tight] leaves out what is not needed. */
internal class Face(val said: Said, val wide: Int, val k: Float, val tight: Boolean, context: Context) {
    private val res = context.resources
    private fun dp(n: Float) = res.dp(n)
    private fun letters(sp: Float, bold: Boolean, tint: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, res.displayMetrics) * k
        color = tint; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }
    private fun lines(text: String, paint: TextPaint): StaticLayout {
        val shown = SpannableString(text)
        for ((i, c) in text.withIndex()) if (c == '✓' || c == '▶')
            shown.setSpan(SignSpan(Glyphs.of(c.toString())!!, Tint.LIME), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return StaticLayout.Builder.obtain(shown, 0, shown.length, paint, (wide - 2 * pad).toInt().coerceAtLeast(1))
            .setAlignment(if (said.look == Look.DONE) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            // Hindi letters reach further up and down than English ones.
            .setLineSpacing(0f, 1.12f).apply { if (Build.VERSION.SDK_INT >= 28) setUseLineSpacingFromFallbacks(true) }.build()
    }

    val pad = dp(if (tight) 12f else 16f)
    val header = said.look != Look.DONE && (!tight || said.all > 0)
    val heading = letters(14f, true, said.look.soft)
    val rowTall = if (header) maxOf(dp(24f), heading.fontMetrics.let { it.descent - it.ascent }) else 0f
    val sign = said.sign?.takeIf { !tight }
    /** The tick stands above the words, and the other pictures below. */
    private val lead = if (sign == Sign.CHECK) dp(sign.tall) else rowTall + if (header) dp(6f) else 0f
    val main = lines(said.text, letters(if (said.look == Look.DONE) 22f else 21f, true, said.look.ink))
    val more = if (said.more.isEmpty()) null else lines(said.more, letters(16f, false, said.look.soft))
    val mainTop = pad + lead
    val moreTop = mainTop + main.height + dp(4f)
    private val wordsEnd = if (more != null) moreTop + more.height else mainTop + main.height
    val signTop = if (sign == Sign.CHECK) pad - dp(4f) else wordsEnd + dp(10f)
    val tall = (if (sign == null || sign == Sign.CHECK) wordsEnd + pad else signTop + dp(sign.tall) + pad).toInt()
    /** Smaller than this is not worth showing. */
    val readable get() = main.paint.textSize >= dp(15f)
}

/** The caption. It is drawn once for each text. Only the small picture in it moves. */
internal class Card(context: Context) : ViewGroup(context) {
    private fun dp(n: Float) = resources.dp(n)
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val mark = context.getDrawable(R.drawable.icon_ring)
    private val picture = SignView(context)
    var face: Face? = null; private set

    init {
        setWillNotDraw(false)
        addView(picture)
        elevation = dp(6f)
        outlineProvider = object : ViewOutlineProvider() { override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(24f)) }
    }

    fun put(f: Face, x: Int, y: Int) {
        val new = f !== face
        face = f
        layout(x, y, x + f.wide, y + f.tall)
        if (!new) return
        val s = f.sign
        picture.visibility = if (s == null) GONE else VISIBLE
        if (s != null) {
            val w = dp(s.wide).toInt(); val left = if (s == Sign.CHECK || s != Sign.DOTS) (f.wide - w) / 2 else f.pad.toInt()
            picture.layout(left, f.signTop.toInt(), left + w, (f.signTop + dp(s.tall)).toInt())
        }
        picture.show(s)
        invalidate()
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {}

    override fun onDraw(canvas: Canvas) {
        val f = face ?: return
        val look = f.said.look
        pen.style = Paint.Style.FILL; pen.color = look.ground
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), dp(24f), dp(24f), pen)
        // A light edge, or it disappears on a dark app. The tick's pale card gets a dark one.
        pen.style = Paint.Style.STROKE; pen.strokeWidth = dp(1.5f); pen.color = if (look == Look.DONE) Tint.FOREST else Tint.EDGE
        val e = dp(0.75f)
        canvas.drawRoundRect(e, e, width - e, height - e, dp(23.25f), dp(23.25f), pen)
        if (f.header) header(canvas, f)
        canvas.save(); canvas.translate(f.pad, f.mainTop); f.main.draw(canvas); canvas.restore()
        f.more?.let { canvas.save(); canvas.translate(f.pad, f.moreTop); it.draw(canvas); canvas.restore() }
    }

    private fun header(canvas: Canvas, f: Face) {
        val middle = f.pad + f.rowTall / 2; val size = dp(22f)
        pen.color = f.said.look.accent
        when (f.said.look) {
            Look.WARN -> Glyphs.draw(canvas, Glyphs.LOCK, f.pad, middle - size / 2, size, pen)
            Look.PAUSED -> Glyphs.draw(canvas, Glyphs.of("Ⅱ")!!, f.pad, middle - size / 2, size, pen)
            else -> mark?.run { setBounds(f.pad.toInt(), (middle - size / 2).toInt(), (f.pad + size).toInt(), (middle + size / 2).toInt()); draw(canvas) }
        }
        val from = f.pad + size + dp(8f); val end = width - f.pad
        val name = TextUtils.ellipsize(f.said.head, f.heading, maxOf(0f, end - from), TextUtils.TruncateAt.END).toString()
        val m = f.heading.fontMetrics
        canvas.drawText(name, from, middle - (m.ascent + m.descent) / 2, f.heading)
        val left = from + f.heading.measureText(name) + dp(12f)
        val all = f.said.all
        if (all !in 2..12 || end - left < dp(56f)) return
        val gap = dp(3f); val wide = minOf(end - left, dp(150f)); val each = (wide - gap * (all - 1)) / all
        pen.style = Paint.Style.FILL
        for (i in 0 until all) {
            val x = end - wide + i * (each + gap)
            pen.color = if (i <= f.said.at) Overlay.MARIGOLD else Color.argb(90, 255, 255, 255)
            canvas.drawRoundRect(x, middle - dp(2.5f), x + each, middle + dp(2.5f), dp(2.5f), dp(2.5f), pen)
        }
    }
}

/** Shows the movement a few times and then holds still. */
internal class SignView(context: Context) : View(context) {
    private fun dp(n: Float) = resources.dp(n)
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private var sign: Sign? = null
    private var since = 0L
    private val box = RectF(); private val trim = Path()
    /** On phones without the three buttons, going back is a slide from the side. */
    private val slides by lazy {
        runCatching { android.provider.Settings.Secure.getInt(context.contentResolver, "navigation_mode", 0) == 2 }.getOrDefault(false)
    }

    fun show(s: Sign?) { sign = s; since = SystemClock.uptimeMillis(); invalidate() }

    private fun stroke(color: Int, wide: Float) { pen.style = Paint.Style.STROKE; pen.color = color; pen.strokeWidth = dp(wide) }
    private fun fill(color: Int) { pen.style = Paint.Style.FILL; pen.color = color }

    override fun onDraw(canvas: Canvas) {
        val t = SystemClock.uptimeMillis() - since
        val cx = width / 2f; val cy = height / 2f
        when (sign ?: return) {
            Sign.DOTS -> {
                fill(Tint.LIME)
                for (i in 0..2) canvas.drawCircle(dp(8f) + i * dp(18f), cy, dp(if (moves()) 4.5f + 1.7f * sin(t / 320.0 - i).toFloat() else 5f), pen)
                if (moves()) postInvalidateDelayed(50)
            }
            Sign.CHECK -> check(canvas, cx, cy, if (moves()) t else Long.MAX_VALUE)
            Sign.BACK, Sign.SCROLL -> {
                val moving = moves() && t < TURN * 4
                // Slides, waits a little, and starts again.
                val f = if (moving) settle(t % TURN / 1100f) else 1f
                if (sign == Sign.SCROLL) scroll(canvas, cx, cy, f) else if (slides) slide(canvas, cx, cy, f) else key(canvas, cx, cy, f)
                if (moving) if (t % TURN < 1100) postInvalidateOnAnimation() else postInvalidateDelayed(TURN - t % TURN)
            }
        }
    }

    private fun phone(canvas: Canvas, cx: Float, cy: Float) {
        box.set(cx - dp(20f), cy - dp(29f), cx + dp(20f), cy + dp(29f))
        fill(Color.argb(30, 255, 255, 255)); canvas.drawRoundRect(box, dp(8f), dp(8f), pen)
        stroke(Color.argb(190, 255, 255, 255), 2f); canvas.drawRoundRect(box, dp(8f), dp(8f), pen)
    }

    private fun finger(canvas: Canvas, x: Float, y: Float) {
        fill(Overlay.MARIGOLD); canvas.drawCircle(x, y, dp(7f), pen)
        stroke(Color.WHITE, 2f); canvas.drawCircle(x, y, dp(7f), pen)
    }

    private fun slide(canvas: Canvas, cx: Float, cy: Float, f: Float) {
        phone(canvas, cx, cy)
        val from = cx + dp(20f); val x = from - dp(26f) * f
        stroke(Overlay.MARIGOLD, 4f); canvas.drawLine(from, cy, x, cy, pen)
        finger(canvas, x, cy)
        val tip = cx - dp(40f)
        stroke(Color.WHITE, 3.5f)
        canvas.drawLine(tip, cy, tip + dp(12f), cy, pen)
        canvas.drawLine(tip, cy, tip + dp(6f), cy - dp(6f), pen); canvas.drawLine(tip, cy, tip + dp(6f), cy + dp(6f), pen)
    }

    private fun key(canvas: Canvas, cx: Float, cy: Float, f: Float) {
        fill(Color.argb(38, 255, 255, 255)); canvas.drawCircle(cx, cy, dp(22f), pen)
        pen.color = Color.WHITE
        Glyphs.draw(canvas, Glyphs.BACK, cx - dp(13f), cy - dp(13f), dp(26f), pen)
        stroke(Overlay.MARIGOLD, 3f); canvas.drawCircle(cx, cy, dp(28f - 4f * f), pen)
    }

    private fun scroll(canvas: Canvas, cx: Float, cy: Float, f: Float) {
        phone(canvas, cx, cy)
        canvas.save(); canvas.clipRect(cx - dp(18f), cy - dp(27f), cx + dp(18f), cy + dp(27f))
        stroke(Color.argb(140, 255, 255, 255), 3f)
        for (i in 0..5) { val y = cy + dp(-20f + i * 11f - 22f * f); canvas.drawLine(cx - dp(12f), y, cx + dp(if (i % 2 == 0) 8f else 2f), y, pen) }
        canvas.restore()
        finger(canvas, cx + dp(12f), cy + dp(17f - 28f * f))
        val x = cx + dp(36f); val top = cy - dp(12f)
        stroke(Color.WHITE, 3.5f)
        canvas.drawLine(x, top, x, cy + dp(12f), pen)
        canvas.drawLine(x, top, x - dp(7f), top + dp(7f), pen); canvas.drawLine(x, top, x + dp(7f), top + dp(7f), pen)
    }

    /** The tick draws itself and one ring opens around it. */
    private fun check(canvas: Canvas, cx: Float, cy: Float, t: Long) {
        val r = dp(25f)
        val ring = ((t - 420) / 700f).coerceIn(0f, 1f)
        if (ring > 0f && ring < 1f) { stroke(Color.argb((170 * (1 - ring)).toInt(), 255, 160, 0), 3f); canvas.drawCircle(cx, cy, r + dp(11f) * settle(ring), pen) }
        fill(Tint.FOREST); canvas.drawCircle(cx, cy, r * (0.7f + 0.3f * settle(t / 260f)), pen)
        val drawn = settle((t - 140) / 380f)
        if (drawn > 0f) {
            val m = PathMeasure(Glyphs.path(Glyphs.CHECK), false)
            trim.reset(); m.getSegment(0f, m.length * drawn, trim, true)
            val size = dp(30f)
            canvas.save(); canvas.translate(cx - size / 2, cy - size / 2); canvas.scale(size / 24, size / 24)
            pen.style = Paint.Style.STROKE; pen.color = Tint.LIME; pen.strokeWidth = 3f
            canvas.drawPath(trim, pen); canvas.restore()
        }
        if (t < 1120) postInvalidateOnAnimation()
    }

    private companion object { const val TURN = 1900L }
}
