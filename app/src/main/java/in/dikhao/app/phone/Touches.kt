package `in`.dikhao.app.phone

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.TouchInteractionController
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.MotionEvent
import androidx.annotation.RequiresApi
import `in`.dikhao.app.BuildConfig
import java.util.concurrent.Executors
import kotlin.math.hypot

/**
 * Tells of every touch while someone teaches. The touch itself always goes on to the app at once.
 *
 * From Android 13 the phone also says where it was. That needs the mode made for screen readers, in which keyboards do not take plain taps, so it
 * is off while a keyboard is open, and at all times when nobody is teaching. Older phones, and touches in between, come without a place.
 */
class Touches(private val service: AccessibilityService, private val overlay: Overlay, private val told: (Touch?) -> Unit, private val tooLate: (Touch) -> Unit) {
    class Touch(val x: Int, val y: Int, val at: Long)

    private val main = Handler(Looper.getMainLooper())
    /** Its own thread, so that a busy moment here never holds up the finger. */
    private val quick by lazy { Executors.newSingleThreadExecutor() }
    private var running = false
    private var exact = false
    private var keyboard = false
    /** When a finger last came down. */
    @Volatile private var downAt = 0L
    /** When a touch was last told with its place. The dot in [Overlay.feel] is about to tell of the same one. */
    @Volatile private var placedAt = 0L
    private var last: Touch? = null

    fun start() {
        if (running) return
        running = true
        overlay.feel { downAt = SystemClock.uptimeMillis(); if (downAt - placedAt < 250) placedAt = 0L else told(null) }
        whenQuiet(3)
    }

    fun stop() {
        if (!running) return
        running = false; keyboard = false; quiet = false
        main.removeCallbacks(settling)
        exact(false); overlay.unfeel()
    }

    fun keyboard(open: Boolean) { keyboard = open; if (running) settle() }

    /**
     * Android hands us each touch on the main thread. Just after teaching starts, that thread is busy drawing our buttons, and a touch would reach the
     * app late or never. So take part only once the thread has answered at once, [times] in a row. Until then touches go straight to the app.
     */
    private fun whenQuiet(times: Int) {
        if (times == 0) { quiet = true; return settle() }
        val due = SystemClock.uptimeMillis() + 60
        main.postAtTime({ if (running && !quiet) whenQuiet(if (SystemClock.uptimeMillis() - due < 40) times - 1 else 3) }, due)
    }
    private var quiet = false

    /** Changing the mode under a finger would cancel its touch, so wait until it is surely gone. */
    private fun settle() {
        main.removeCallbacks(settling)
        if (!running || !quiet || exact == !keyboard) return
        val left = 350 - (SystemClock.uptimeMillis() - downAt)
        if (left > 0) main.postDelayed(settling, left) else exact(!keyboard)
    }
    private val settling = Runnable { settle() }

    private fun exact(on: Boolean) {
        if (on == exact || Build.VERSION.SDK_INT < 33 || on && failed) return
        exact = on
        val flag = AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE
        runCatching {
            val c = service.getTouchInteractionController(Display.DEFAULT_DISPLAY)
            // In this order: a listener that comes before the mode is forgotten, and then nobody passes the touches on.
            service.serviceInfo = service.serviceInfo.apply { flags = if (on) flags or flag else flags and flag.inv() }
            if (on) c.registerCallback(quick, listener) else c.unregisterCallback(listener)
        }.onFailure { if (on) giveUp("could not start: ${it.message}") }
    }

    /** The mode did not work on this phone. A touch that reaches nobody must not happen twice, so it stays off until Dikhao is started again. */
    private var failed = false
    private fun giveUp(why: String) {
        Log.w("DIKHAO", "touches without a place from now on: $why")
        failed = true
        exact(false)
    }

    /**
     * The phone says that a finger is on the screen. While the mode is on, that touch must have come to us and been passed on at once.
     * If not, the phone is treating the finger as a screen reader's, and the app does not feel it.
     */
    fun fingerDown(at: Long) {
        if (!exact) return
        main.postDelayed({
            if (!exact || passedAt >= at - 200) return@postDelayed
            if (missed++ > 0) return@postDelayed giveUp("touches did not reach us")
            // Once can be bad timing. Ask to be told again.
            Log.w("DIKHAO", "a touch did not reach us")
            exact(false); main.postDelayed(settling, 300)
        }, 250)
    }
    private var missed = 0
    @Volatile private var passedAt = 0L

    private val listener by lazy @RequiresApi(33) {
        object : TouchInteractionController.Callback {
            override fun onMotionEvent(e: MotionEvent) {
                val before = last
                // When a touch is passed on, its end is never told here. So this one was over before that: a quick tap while the phone was busy.
                if (e.actionMasked == MotionEvent.ACTION_UP && before != null && e.eventTime - before.at < 700 && hypot(e.rawX - before.x, e.rawY - before.y) < 24 * service.resources.displayMetrics.density) {
                    last = null
                    main.post { if (running) tooLate(before) }
                }
                if (e.actionMasked != MotionEvent.ACTION_DOWN) return
                val touch = Touch(e.rawX.toInt(), e.rawY.toInt(), e.eventTime)
                last = touch
                placedAt = SystemClock.uptimeMillis(); downAt = placedAt
                // First of all pass it on. From here the app gets the whole movement, as if nobody had listened.
                runCatching { service.getTouchInteractionController(Display.DEFAULT_DISPLAY).requestDelegating() }
                    .onSuccess { passedAt = SystemClock.uptimeMillis(); if (BuildConfig.DEBUG) Log.i("DIKHAO", "touch passed on after ${passedAt - e.eventTime}ms") }.onFailure { e -> main.post { giveUp("a touch was not passed on: ${e.message}") } }
                main.post { if (running && !overlay.holds(touch.x, touch.y)) told(touch) }
            }
            override fun onStateChanged(state: Int) {}
        }
    }
}
