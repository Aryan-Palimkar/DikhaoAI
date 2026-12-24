package `in`.dikhao.app.phone

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.FileProvider
import `in`.dikhao.app.core.Lesson
import `in`.dikhao.app.core.Shared
import `in`.dikhao.app.core.inLanguage
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

/** Sends a lesson as a file, and opens one that was sent. */
object OtherPhones {
    /** Phone makers ship their own Contacts, Clock and so on. These ask Android which app does that job here. */
    private val kinds = mapOf(
        "contacts" to main(Intent.CATEGORY_APP_CONTACTS),
        "messages" to main(Intent.CATEGORY_APP_MESSAGING),
        "calendar" to main(Intent.CATEGORY_APP_CALENDAR),
        "phone" to Intent(Intent.ACTION_DIAL),
        "clock" to Intent(AlarmClock.ACTION_SHOW_ALARMS),
        "camera" to Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        "settings" to Intent(Settings.ACTION_SETTINGS),
    )
    private fun main(category: String) = Intent(Intent.ACTION_MAIN).addCategory(category)

    private fun appsFor(context: Context, kind: String) = kinds[kind]?.let { context.packageManager.queryIntentActivities(it, 0) }.orEmpty().map { it.activityInfo.packageName }.distinct()

    /** An intent for the share menu, or null when the lesson points at one person or chat. */
    fun send(context: Context, lesson: Lesson, language: String): Intent? {
        val kind = kinds.keys.firstOrNull { lesson.app in appsFor(context, it) } ?: ""
        val text = Shared.write(lesson, kind) ?: return null
        val folder = File(context.cacheDir, "shared").apply { deleteRecursively(); mkdirs() }
        val name = lesson.goal.inLanguage(language).replace(Regex("[^\\p{L}\\p{M}\\p{N} ]"), "").trim().take(40).ifEmpty { "lesson" }
        val file = File(folder, "Dikhao $name.json").apply { writeText(text) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        return Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri("", uri) }, null)
    }

    sealed interface Opened {
        data class Ready(val lesson: Lesson) : Opened
        data class NoSuchApp(val name: String) : Opened
        data object NotALesson : Opened
    }

    private val files = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())

    /** The provider can be slow or remote. Returning to the library cancels its pending review. */
    fun open(context: Context, uri: Uri, done: (Opened) -> Unit): () -> Unit {
        val signal = CancellationSignal()
        var active = true // main thread only
        lateinit var timeout: Runnable
        val task = files.submit {
            val result = runCatching { read(context, uri, signal) }.getOrDefault(Opened.NotALesson)
            main.post {
                if (active) {
                    active = false
                    main.removeCallbacks(timeout)
                    done(result)
                }
            }
        }
        fun cancel() {
            active = false
            main.removeCallbacks(timeout)
            task.cancel(true)
            signal.cancel()
        }
        timeout = Runnable { cancel(); done(Opened.NotALesson) }
        main.postDelayed(timeout, 12_000)
        return ::cancel
    }

    private fun read(context: Context, uri: Uri, signal: CancellationSignal): Opened {
        // Only files another app hands over. A plain path could point at our own.
        if (uri.scheme != "content" || uri.authority.isNullOrBlank()) return Opened.NotALesson
        val text = context.contentResolver.openAssetFileDescriptor(uri, "r", signal)?.use { file ->
            if (file.length > Shared.MAX_BYTES) return Opened.NotALesson
            file.createInputStream().use { stream ->
                val bytes = ByteArray(Shared.MAX_BYTES + 1)
                var n = 0
                while (n < bytes.size) {
                    signal.throwIfCanceled()
                    val count = stream.read(bytes, n, bytes.size - n)
                    if (count < 0) break
                    if (count == 0) return Opened.NotALesson
                    n += count
                }
                if (n > Shared.MAX_BYTES) return Opened.NotALesson
                bytes.decodeToString(0, n, throwOnInvalidSequence = true)
            }
        } ?: return Opened.NotALesson
        val got = Shared.read(text, UUID.randomUUID().toString()) ?: return Opened.NotALesson
        val pm = context.packageManager
        val here = if (pm.getLaunchIntentForPackage(got.lesson.app) != null) got.lesson.app
        else appsFor(context, got.kind).filter { pm.getLaunchIntentForPackage(it) != null }
            .let { all -> all.firstOrNull { runCatching { pm.getApplicationInfo(it, 0).flags and ApplicationInfo.FLAG_SYSTEM != 0 }.getOrDefault(false) } ?: all.firstOrNull() }
            ?: return Opened.NoSuchApp(got.lesson.appName)
        if (here == context.packageName || `in`.dikhao.app.core.Private.isBlocked(here)) return Opened.NotALesson
        return Opened.Ready(got.lesson.copy(app = here, appName = pm.getApplicationLabel(pm.getApplicationInfo(here, 0)).toString()))
    }
}
