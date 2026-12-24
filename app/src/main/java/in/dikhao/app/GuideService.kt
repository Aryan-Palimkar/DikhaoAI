package `in`.dikhao.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/** Watches the Clock app during a lesson, circles the next button and speaks. It never taps. */
class GuideService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val look = Runnable { nextLook = Long.MAX_VALUE; lookAtScreen() }
    private var nextLook = Long.MAX_VALUE
    private lateinit var ring: RingOverlay
    private lateinit var voice: HindiVoice
    private var guide: TimerGuide? = null
    private var clockPackage: String? = null
    private var lastSaid = ""
    private var lastDump = ""

    override fun onServiceConnected() {
        ring = RingOverlay(this)
        voice = HindiVoice(this)
        running = this
        if (MainActivity.waitingForAccess) {
            // Bring the person back from Settings, so they never have to find their own way.
            MainActivity.waitingForAccess = false
            startActivity(Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
    }

    fun startLesson(packageName: String) {
        guide = TimerGuide()
        clockPackage = packageName
        lastSaid = ""
        lookIn(120)
    }

    fun stopLesson() {
        guide = null
        handler.removeCallbacks(look)
        nextLook = Long.MAX_VALUE
        ring.hide()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val lesson = guide ?: return
        if (event.packageName?.toString() == clockPackage && event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            val label = event.contentDescription?.toString() ?: event.text.joinToString(" ")
            Log.i(TAG, "tap: $label")
            lesson.onClick(label)
        }
        lookIn(120)
    }

    /** Keeps one check queued, at the earliest time asked for, even while a running stopwatch sends constant events. */
    private fun lookIn(delayMs: Long) {
        val at = SystemClock.uptimeMillis() + delayMs
        if (at >= nextLook) return
        handler.removeCallbacks(look)
        nextLook = at
        handler.postAtTime(look, at)
    }

    private fun lookAtScreen() {
        val lesson = guide ?: return
        val root = rootInActiveWindow
        if (root == null || root.packageName?.toString() != clockPackage) {
            ring.hide()
            lookIn(500)
            return
        }
        val nodes = ArrayList<Node>()
        collect(root, null, false, nodes)
        dump(nodes)

        val cue = lesson.onScreen(nodes, SystemClock.elapsedRealtime())
        when (cue) {
            is Cue.Point -> ring.show(cue.target, cue.say, cue.wrong != null)
            is Cue.Done -> ring.message(cue.say)
            is Cue.NotSure -> ring.message(cue.say)
            Cue.Wait -> ring.hide()
        }
        if (cue.say.isNotEmpty() && cue.say != lastSaid) {
            Log.i(TAG, "say: ${cue.say}")
            voice.say(cue.say)
            lastSaid = cue.say
        }
        if (cue is Cue.Done) {
            guide = null
            handler.postDelayed({ if (guide == null) ring.hide() }, 5000)
        } else {
            lookIn(500)
        }
    }

    /** A label inside a button takes the button's own area, so the circle surrounds the whole button. */
    private fun collect(node: AccessibilityNodeInfo, button: Rect?, selected: Boolean, out: MutableList<Node>) {
        if (!node.isVisibleToUser) return
        val own = Rect().also { node.getBoundsInScreen(it) }
        val area = if (node.isClickable && own.height() < resources.displayMetrics.heightPixels / 4) own else button
        val isSelected = selected || node.isSelected || node.isChecked
        val label = node.contentDescription?.toString()?.takeIf { it.isNotBlank() } ?: node.text?.toString()
        if (!label.isNullOrBlank()) {
            val r = area ?: own
            out += Node(label, r.left, r.top, r.right, r.bottom, isSelected, area != null)
        }
        for (i in 0 until node.childCount) node.getChild(i)?.let { collect(it, area, isSelected, out) }
    }

    /** Only tab names are logged, so alarm names and other personal text stay out of the log. */
    private fun dump(nodes: List<Node>) {
        val text = nodes.filter { Tab.of(it.label) != null }
            .joinToString { "${it.label}[${it.left},${it.top},${it.right},${it.bottom}]${if (it.selected) "*" else ""}" }
        if (text != lastDump) Log.i(TAG, "tabs: $text")
        lastDump = text
    }

    override fun onInterrupt() { if (::voice.isInitialized) voice.stop() }

    override fun onDestroy() {
        running = null
        handler.removeCallbacksAndMessages(null)
        if (::ring.isInitialized) ring.hide()
        if (::voice.isInitialized) voice.close()
        super.onDestroy()
    }

    companion object {
        const val TAG = "DIKHAO"
        var running: GuideService? = null
            private set
    }
}
