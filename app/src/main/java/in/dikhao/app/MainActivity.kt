package `in`.dikhao.app

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import `in`.dikhao.app.ui.DikhaoApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Our screens are always light, so the clock and battery must stay dark even when the phone is in dark mode.
        val light = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(light, light)
        super.onCreate(savedInstanceState)
        Dikhao.start(this)
        setContent { DikhaoApp() }
        if (savedInstanceState == null) receive(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receive(intent)
    }

    private fun receive(intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_VIEW && action != Intent.ACTION_SEND) return
        val file = runCatching {
            if (intent.type?.substringBefore(';') != "application/json") return@runCatching null
            if (action == Intent.ACTION_VIEW) intent.data
            else IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        }.getOrNull()
        // Pass only the URI. Never forward the incoming intent, its extras or its grant flags.
        Dikhao.open(file ?: Uri.EMPTY)
    }
}
