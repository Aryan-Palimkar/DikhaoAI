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
import android.view.accessibility.AccessibilityManager
import androidx.annotation.RequiresApi
import `in`.dikhao.app.BuildConfig
import java.util.concurrent.Executors
import kotlin.math.hypot

/**
 * Counts touches only in the chosen app during a demonstration. Newer phones can also
 * tell us the position. The original gesture belongs to Android. Never replay it.
 */
class Touches(
    private val service: AccessibilityService,
    private val overlay: Overlay,
    private val told: (Touch?) -> Unit,
    private val missedTap: () -> Unit,
) {
    class Touch(val x: Int, val y: Int, val at: Long)

    private val main = Handler(Looper.getMainLooper())
    private val quick = Executors.newSingleThreadExecutor()
    private var running = false
    private var exact = false
    private var keyboard = false
    private var failed = false
    /** This phone refuses the mode altogether. */
    private var unusable = false
    private var quiet = false
    private var consecutive = 0
    private var missed = 0
    @Volatile private var generation = 0
    @Volatile private var downAt = 0L
    @Volatile private var placedAt = 0L
    @Volatile private var passedAt = 0L
    private var unregister: (() -> Unit)? = null

    fun start() {
        if (running) return
        running = true
        downAt = 0L
        placedAt = 0L
        passedAt = 0L
        missed = 0
        // One bad moment must not decide how every later demonstration is recorded.
        if (!unusable) failed = false
        val mine = ++generation
        // Before position reporting is ready, Android and the app still receive normal taps.
        overlay.feel { at ->
            if (running && mine == generation) {
                downAt = SystemClock.uptimeMillis()
                if (placedAt != at) told(null)
            }
        }
        if (Build.VERSION.SDK_INT < 33 || failed ||
            service.getSystemService(AccessibilityManager::class.java).isTouchExplorationEnabled) return
        consecutive = 0
        whenQuiet()
    }

    fun stop() {
        if (!running) return
        running = false
        generation++
        keyboard = false
        quiet = false
        main.removeCallbacksAndMessages(null)
        exact(false)
        overlay.unfeel()
    }

    fun close() {
        stop()
        quick.shutdown()
    }

    fun keyboard(open: Boolean) {
        if (keyboard == open) return
        keyboard = open
        if (running) settle()
    }

    // Wait through the first draw and any launch stalls. Do not change mode under a finger.
    private fun whenQuiet() {
        val due = SystemClock.uptimeMillis() + 80
        main.postAtTime({
            if (!running) return@postAtTime
            consecutive = if (SystemClock.uptimeMillis() - due < 35) consecutive + 1 else 0
            if (consecutive < 4) whenQuiet() else {
                quiet = true
                settle()
            }
        }, due)
    }

    private val settling = Runnable { settle() }
    private fun settle() {
        main.removeCallbacks(settling)
        if (!running || !quiet || exact == !keyboard) return
        val left = 350 - (SystemClock.uptimeMillis() - downAt)
        if (left > 0) main.postDelayed(settling, left) else exact(!keyboard)
    }

    private fun exact(on: Boolean) {
        if (Build.VERSION.SDK_INT < 33 || exact == on || on && failed) return
        val flag = AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE
        exact = on
        // Disable the mode before releasing the callback, including a failed registration.
        val changed = runCatching {
            service.serviceInfo = service.serviceInfo.apply { flags = if (on) flags or flag else flags and flag.inv() }
            if (on) register(generation)
        }
        if (!on) {
            runCatching { unregister?.invoke() }
            unregister = null
        } else if (changed.isFailure) { unusable = true; giveUp() }
    }

    private fun giveUp() {
        failed = true
        exact(false)
        if (BuildConfig.DEBUG) Log.w("DIKHAO", "Using ordinary app events for this recording")
    }

    fun fingerDown(at: Long) {
        if (!running) return
        downAt = SystemClock.uptimeMillis()
        if (!exact) return
        main.postDelayed({
            if (!running || !exact || passedAt >= at - 200) return@postDelayed
            if (missed++ > 0) giveUp() else {
                exact(false)
                main.postDelayed(settling, 350)
            }
            missedTap()
        }, 250)
    }

    @RequiresApi(33)
    private fun register(mine: Int) {
        val controller = service.getTouchInteractionController(Display.DEFAULT_DISPLAY)
        val listener = object : TouchInteractionController.Callback {
            private var last: Touch? = null
            override fun onMotionEvent(e: MotionEvent) {
                if (mine != generation) return
                val before = last
                // A delegated stream no longer sends us UP. If delegation was too late,
                // the user decides whether to retry. Never click whatever is there now.
                if (e.actionMasked == MotionEvent.ACTION_UP && before != null &&
                    e.eventTime - before.at in 0..700 && hypot(e.rawX - before.x, e.rawY - before.y) < 24 * service.resources.displayMetrics.density) {
                    last = null
                    main.post { if (mine == generation && exact) { if (missed++ > 0) giveUp(); missedTap() } }
                }
                if (e.actionMasked != MotionEvent.ACTION_DOWN) return
                val touch = Touch(e.rawX.toInt(), e.rawY.toInt(), e.eventTime)
                last = touch
                placedAt = e.downTime
                downAt = SystemClock.uptimeMillis()
                runCatching { controller.requestDelegating() }
                    .onSuccess {
                        passedAt = SystemClock.uptimeMillis()
                        if (BuildConfig.DEBUG) Log.i("DIKHAO", "touch passed on after ${passedAt - touch.at}ms")
                    }
                    .onFailure { main.post { if (mine == generation && exact) { giveUp(); missedTap() } } }
                main.post { if (mine == generation && !overlay.holds(touch.x, touch.y)) told(touch) }
            }

            override fun onStateChanged(state: Int) {}
        }
        unregister = { controller.unregisterCallback(listener) }
        controller.registerCallback(quick, listener)
    }
}
