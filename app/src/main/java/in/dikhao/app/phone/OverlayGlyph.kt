package `in`.dikhao.app.phone

import android.animation.ValueAnimator
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.text.style.ReplacementSpan
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.PathParser
import `in`.dikhao.app.ui.Symbol

/** The colours over other apps. They carry their own dark or light ground, so they can be read on any app. */
internal object Tint {
    val FOREST = Color.rgb(18, 61, 49)
    val LIME = Color.rgb(179, 241, 124)
    val PALE = Color.rgb(226, 248, 217)
    val SLATE = Color.rgb(38, 48, 44)
    val SOFT = Color.rgb(205, 220, 212)
    val EDGE = Color.argb(150, 255, 255, 255)
}

/** The app's own signs, drawn on a 24 by 24 field. */
internal object Glyphs {
    private val kept = HashMap<String, Path>()
    private const val PAUSE = "M9 6v12M15 6v12"
    private const val AGAIN = "M20 12a8 8 0 1 1-2.6-5.9M18.5 2.5v4.5H14"
    private const val HELP = "M8 8.7a4 4 0 1 1 5.9 3.5c-1.3.7-1.9 1.4-1.9 2.8M12 19.2v.1"
    const val LOCK = "M6 11h12v9H6ZM8.5 11V7.5a3.5 3.5 0 0 1 7 0V11M12 14.5v2"
    val CHECK = Symbol.Check.path
    val BACK = Symbol.Back.path

    fun path(data: String) = kept.getOrPut(data) { PathParser().parsePathString(data).toPath().asAndroidPath() }

    /** The sign for a button, or null when its text is shown as it is. */
    fun of(symbol: String) = when (symbol) {
        "✓" -> CHECK; "✕" -> Symbol.Close.path; "▶" -> Symbol.Play.path; "Ⅱ" -> PAUSE; "↻" -> AGAIN; "?" -> HELP
        else -> null
    }

    fun draw(canvas: Canvas, data: String, x: Float, y: Float, size: Float, paint: Paint, solid: Boolean = false) {
        val at = canvas.save()
        canvas.translate(x, y); canvas.scale(size / 24, size / 24)
        paint.style = if (solid) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
        paint.strokeWidth = 2.4f; paint.strokeCap = Paint.Cap.ROUND; paint.strokeJoin = Paint.Join.ROUND
        canvas.drawPath(path(data), paint)
        canvas.restoreToCount(at)
    }
}

internal class Glyph(private val data: String, color: Int, private val size: Int) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).also { it.color = color }
    override fun draw(canvas: Canvas) = Glyphs.draw(canvas, data, bounds.left.toFloat(), bounds.top.toFloat(), bounds.width().toFloat(), paint, solid = data == Symbol.Play.path)
    override fun getIntrinsicWidth() = size
    override fun getIntrinsicHeight() = size
    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(filter: ColorFilter?) { paint.colorFilter = filter }
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Shows a button's own sign inside a sentence, because some phones would draw the character as a coloured emoji. */
internal class SignSpan(private val data: String, private val color: Int) : ReplacementSpan() {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun getSize(paint: Paint, text: CharSequence?, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        if (fm != null) paint.getFontMetricsInt(fm)
        return (paint.textSize * 1.1f).toInt()
    }
    override fun draw(canvas: Canvas, text: CharSequence?, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        pen.color = color
        Glyphs.draw(canvas, data, x + paint.textSize * 0.05f, y - paint.textSize * 0.86f, paint.textSize, pen, solid = data == Symbol.Play.path)
    }
}

/** False when "remove animations" is on. */
internal fun moves() = ValueAnimator.areAnimatorsEnabled()

/** Fast at first, then gentle. */
internal fun settle(part: Float) = 1 - (1 - part.coerceIn(0f, 1f)).let { it * it * it }

internal fun Resources.dp(n: Float) = n * displayMetrics.density
