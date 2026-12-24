package `in`.dikhao.app

import android.accessibilityservice.AccessibilityService
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.View
import android.view.WindowManager
import kotlin.math.sin

/** Draws over the real app. Touches pass straight through to the button underneath. */
class RingOverlay(private val service: AccessibilityService) {
    private val windows = service.getSystemService(WindowManager::class.java)
    private var view: RingView? = null

    fun show(target: Node, caption: String, wrong: Boolean) = put(target, caption, wrong)
    fun message(caption: String) = put(null, caption, false)

    fun hide() {
        view?.let { windows.removeView(it) }
        view = null
    }

    private fun put(target: Node?, caption: String, wrong: Boolean) {
        val v = view ?: RingView(service).also {
            windows.addView(it, params())
            view = it
        }
        v.update(target, caption, wrong)
    }

    private fun params() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        if (Build.VERSION.SDK_INT >= 28) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private class RingView(service: AccessibilityService) : View(service) {
        private val dp = resources.displayMetrics.density
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val card = Paint(Paint.ANTI_ALIAS_FLAG)
        private val words = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 22 * dp }
        private var target: Node? = null
        private var caption = ""
        private var wrong = false

        fun update(target: Node?, caption: String, wrong: Boolean) {
            this.target = target; this.caption = caption; this.wrong = wrong
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val origin = IntArray(2).also { getLocationOnScreen(it) }
            val t = target
            if (t != null) {
                val pulse = (4 + 4 * sin(SystemClock.uptimeMillis() / 220.0)).toFloat() * dp
                val box = RectF(t.left.toFloat(), t.top.toFloat(), t.right.toFloat(), t.bottom.toFloat())
                box.offset(-origin[0].toFloat(), -origin[1].toFloat())
                box.inset(-pulse, -pulse)
                line.color = Color.WHITE; line.strokeWidth = 10 * dp
                canvas.drawRoundRect(box, 28 * dp, 28 * dp, line)
                line.color = ORANGE; line.strokeWidth = 6 * dp
                canvas.drawRoundRect(box, 28 * dp, 28 * dp, line)
                postInvalidateDelayed(40)
            }

            val pad = 16 * dp
            val text = StaticLayout.Builder
                .obtain(caption, 0, caption.length, words, (width - 4 * pad).toInt().coerceAtLeast(1))
                .setAlignment(Layout.Alignment.ALIGN_CENTER).build()
            // Keep the caption on the opposite half of the screen from the button.
            val targetIsLow = t == null || t.top - origin[1] > height / 2
            val top = if (targetIsLow) height * 0.28f else height * 0.62f
            card.color = if (wrong) RED else GREEN
            canvas.drawRoundRect(RectF(pad, top - pad, width - pad, top + text.height + pad), pad, pad, card)
            canvas.save()
            canvas.translate(2 * pad, top)
            text.draw(canvas)
            canvas.restore()
        }
    }

    private companion object {
        val ORANGE = Color.rgb(255, 111, 0)
        val GREEN = Color.rgb(0, 90, 70)
        val RED = Color.rgb(150, 50, 20)
    }
}
