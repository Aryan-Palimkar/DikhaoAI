package `in`.dikhao.app.phone

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.graphics.Rect
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import `in`.dikhao.app.core.Place
import `in`.dikhao.app.core.Private
import `in`.dikhao.app.core.Recorder
import `in`.dikhao.app.core.Screen
import `in`.dikhao.app.core.Target
import `in`.dikhao.app.core.Vocabulary
import `in`.dikhao.app.core.controlAt
import `in`.dikhao.app.core.likeness
import `in`.dikhao.app.core.pageOf
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Watches one demonstration, on a thread of its own. To read a page is to wait for the app that shows it, and [Touches] needs the main thread
 * free at every moment: a touch that is passed on late is lost.
 */
class TeachingDesk(private val service: AccessibilityService, private val app: String, val recorder: Recorder, private val tell: (News) -> Unit) {
    sealed interface News {
        /** The app is in front and this is its page. */
        data class Here(val page: Screen) : News
        /** Something else is in front, or for a moment nothing ([empty]). */
        data class Away(val empty: Boolean) : News
        /** Android itself is asking something. */
        data object Asks : News
        /** The phone is locked, or a password is asked for. */
        data object Private : News
        /** Dikhao was opened again. */
        data object Left : News
        data object Full : News
    }

    private val thread = HandlerThread("teaching").apply { start() }
    private val desk = Handler(thread.looper)
    private val main = Handler(Looper.getMainLooper())
    private val metrics get() = service.resources.displayMetrics
    val reader = ScreenReader { metrics.heightPixels }
    private var page: Screen? = null
    @Volatile private var inside = false
    @Volatile private var paused = false
    @Volatile private var epoch = 0
    private var lost = false
    @Volatile private var asked = false
    @Volatile private var closed = false

    private class Felt(val touch: Touches.Touch?, val at: Long, val clock: Long)
    private val felt = ConcurrentLinkedQueue<Felt>()

    private fun news(n: News) {
        val mine = epoch
        main.post { if (!closed && !paused && mine == epoch) tell(n) }
    }

    fun look() {
        if (asked || closed || paused) return
        asked = true
        desk.post { asked = false; if (!closed && !paused) lookNow() }
    }

    fun touched(touch: Touches.Touch?) {
        if (closed || paused) return
        val now = SystemClock.uptimeMillis()
        val at = touch?.at ?: now
        felt += Felt(touch, at, SystemClock.elapsedRealtime() - (now - at).coerceIn(0, 10_000))
        // Before anything else that waits, because the page is about to change.
        desk.postAtFrontOfQueue { if (!closed && !paused) settle(null) }
    }

    /** A paused demonstration must not process any queued observations. */
    fun pause() {
        paused = true
        epoch++
        desk.removeCallbacksAndMessages(null)
        asked = false
        felt.clear()
    }

    fun resume() { paused = false }

    fun event(e: AccessibilityEvent) {
        if (closed || paused || e.isPassword) return
        val from = e.packageName?.toString() ?: return
        if (from != app && (!inside || from !in AppWords.CHOOSERS)) return
        if (e.eventType != AccessibilityEvent.TYPE_VIEW_CLICKED && e.eventType != AccessibilityEvent.TYPE_VIEW_SCROLLED && e.eventType != AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) return
        @Suppress("DEPRECATION") val copy = AccessibilityEvent.obtain(e)
        desk.post { if (!closed && !paused) report(copy) }
    }

    /** One last look, and then [done] on the main thread. */
    fun finish(done: () -> Unit) = desk.post {
        if (!recorder.isFull) lookNow()
        recorder.close()
        main.post { if (!closed) done() }
    }

    fun close() { closed = true; pause(); thread.quitSafely() }

    private fun lookNow() {
        if (!service.getSystemService(PowerManager::class.java).isInteractive || service.getSystemService(KeyguardManager::class.java).isKeyguardLocked) { news(News.Private); return }
        val root = service.rootInActiveWindow
        if (root == null) {
            val asks = inside && lost && service.windows.any { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.root?.packageName == app }
            lost = true
            news(if (asks) News.Asks else News.Away(true)); return
        }
        lost = false
        val front = root.packageName?.toString().orEmpty()
        if (front == service.packageName) { if (root.window?.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY && inside) news(News.Left); return }
        if (front in DIALOGS) { news(News.Asks); return }
        if (front != app && (!inside || front !in AppWords.CHOOSERS) || Private.isBlocked(front)) { news(News.Away(false)); return }
        val now = read(root)
        if (closed || paused) return
        if (reader.sawPassword) { news(News.Private); return }
        inside = true
        settle(now)
        news(News.Here(now))
        if (recorder.isFull) news(News.Full)
    }

    private fun read(root: AccessibilityNodeInfo): Screen {
        val all = service.windows
        val layer = all.firstOrNull { it.id == root.windowId }?.layer
        val above = if (layer == null) emptyList() else all.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.layer > layer }.mapNotNull { it.root }.filter { it.packageName == root.packageName }
        return reader.read(root, above).copy(keyboard = all.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD })
    }

    /** Puts what was seen and what was touched in the right order. [now] is a page that was just read, if any. */
    private fun settle(now: Screen?) {
        var fresh = now
        while (true) {
            val f = felt.poll() ?: break
            if (!inside) continue
            // At once, the page is still as it was under the finger. Later it may be the next one already, and then the last look is the truer one.
            if (fresh == null && SystemClock.uptimeMillis() - f.at < 120) fresh = service.rootInActiveWindow?.takeIf { r -> r.packageName?.toString().let { it == app || it in AppWords.CHOOSERS } }?.let(::read)?.takeIf { !reader.sawPassword }
            fresh?.let { if (page == null || (likeness(pageOf(page!!), it) ?: 1.0) >= 0.5 || SystemClock.uptimeMillis() - f.at < 120) { see(it); fresh = null } }
            val on = page ?: continue
            recorder.onTouch(f.clock, f.touch?.let { place(it, on) })
        }
        fresh?.let(::see)
    }

    private fun see(s: Screen) { page = s; recorder.onScreen(s, SystemClock.elapsedRealtime()) }

    private fun place(t: Touches.Touch, on: Screen): Place? {
        val edge = 24 * metrics.density
        val control = if (onSystem(t.x, t.y)) null else controlAt(on, t.x, t.y, (8 * metrics.density).toInt())
        // The whole page as one nameless button says nothing. Then it is asked what was pressed.
        if (control != null && control.bottom - control.top > metrics.heightPixels * 0.45 && (control.label == Target.NO_NAME || Vocabulary.HIDDEN in control.forAi)) return null
        return Place(control, t.x < edge || t.x > metrics.widthPixels - edge)
    }

    /** On the keyboard, or on the phone's own bar with Back and Home. */
    private fun onSystem(x: Int, y: Int) = service.windows.any { w ->
        val r = Rect().also { w.getBoundsInScreen(it) }
        r.contains(x, y) && (w.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD || w.type == AccessibilityWindowInfo.TYPE_SYSTEM && r.height() in (40 * metrics.density).toInt()..metrics.heightPixels / 4)
    }

    private fun report(e: AccessibilityEvent) {
        val from = e.packageName?.toString() ?: return
        if (e.isPassword || from != app && from !in AppWords.CHOOSERS) return
        // A click can arrive before the first scheduled snapshot on a cold launch.
        // Confirm the foreground app and its privacy state before accepting that event.
        if (!inside && from == app && e.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) lookNow()
        if (!inside || paused || closed || reader.sawPassword) return
        val on = page ?: return
        // When it happened, not when it got its turn here, which can be a second later.
        val clock = SystemClock.elapsedRealtime() - (SystemClock.uptimeMillis() - e.eventTime).coerceIn(0, 10_000)
        when (e.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED -> reader.target(e, on)?.let { if (reader.isSecretKey(it, on)) recorder.onType(reader.numberBox(on)) else recorder.onTap(it, clock) }
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> recorder.onScroll(clock)
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> if (e.source?.isEditable == true) reader.target(e, on)?.let(recorder::onType)
        }
    }

    companion object {
        /** Android's own questions, such as "Allow access to photos?". */
        val DIALOGS = setOf("com.android.permissioncontroller", "com.google.android.permissioncontroller")
    }
}
