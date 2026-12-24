package `in`.dikhao.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Plain test screen: shows what works on this phone and starts the Timer lesson. */
class MainActivity : Activity() {
    private lateinit var status: TextView
    private var voice: HindiVoice? = null
    private var hindi: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (24 * resources.displayMetrics.density).toInt()
        status = TextView(this).apply { textSize = 18f; setTextColor(Color.BLACK) }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(pad, pad, pad, pad)
            addView(TextView(context).apply { text = "Dikhao · दिखाओ"; textSize = 30f; setTextColor(Color.BLACK) })
            addView(status)
            addView(button("1. Dikhao चालू करें (Accessibility)") {
                waitingForAccess = true
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            })
            addView(button("2. आवाज़ सुनें (Test voice)") { voice?.say("नमस्ते! मैं आपको टाइमर खोलना सिखाऊँगा।") })
            addView(button("3. टाइमर सीखें (Start lesson)") { startLesson() })
        })
        voice = HindiVoice(this) { ok -> hindi = ok; refresh() }
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 20f; isAllCaps = false
        setOnClickListener { action() }
    }

    override fun onResume() {
        super.onResume()
        GuideService.running?.stopLesson()
        refresh()
    }

    override fun onDestroy() {
        voice?.close()
        super.onDestroy()
    }

    private fun refresh() {
        val voiceText = when (hindi) { null -> "…"; true -> "✓"; false -> "✗ install a Hindi voice" }
        status.text = "Screen access: ${if (GuideService.running != null) "✓" else "✗ do step 1"}\n" +
            "Hindi voice: $voiceText\nClock app: ${clockPackage() ?: "✗ not found"}\n"
    }

    /** Phone makers ship different clock apps, so ask Android first and then try the known ones. */
    private fun clockPackage(): String? {
        val asked = Intent(AlarmClock.ACTION_SHOW_ALARMS).resolveActivity(packageManager)?.packageName
        return (listOfNotNull(asked) + KNOWN_CLOCKS).firstOrNull { packageManager.getLaunchIntentForPackage(it) != null }
    }

    private fun startLesson() {
        val service = GuideService.running
        val clock = clockPackage()
        if (service == null || clock == null) return refresh()
        service.startLesson(clock)
        startActivity(packageManager.getLaunchIntentForPackage(clock))
    }

    companion object {
        var waitingForAccess = false
        private val KNOWN_CLOCKS = listOf(
            "com.google.android.deskclock", "com.android.deskclock", "com.sec.android.app.clockpackage",
            "com.coloros.alarmclock", "com.oneplus.deskclock",
        )
    }
}
