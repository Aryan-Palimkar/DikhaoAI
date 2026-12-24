package `in`.dikhao.app.phone

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.util.Log
import `in`.dikhao.app.BuildConfig
import `in`.dikhao.app.core.CommonWords
import `in`.dikhao.app.core.Vocabulary
import java.util.Locale

/** Reads the fixed on-screen words out of an installed app. Takes a moment, so call it away from the main thread. */
object AppWords {
    /** Android's own photo and file choosers, which open on top of apps. */
    val CHOOSERS = setOf(
        "com.google.android.documentsui", "com.android.documentsui", "com.google.android.providers.media.module", "com.android.providers.media.module",
        "com.google.android.photopicker", "com.android.photopicker", "com.android.intentresolver",
    )

    /** Calls [ready] at once with the words in the phone's language, and again when the rest are in. */
    fun load(context: Context, app: String, ready: (Vocabulary) -> Unit) {
        val started = System.currentTimeMillis()
        val words = HashSet<String>(CommonWords.all)
        fun add(from: String, language: String?) = runCatching {
            val here = context.createPackageContext(from, 0)
            val there = if (language == null) here else here.createConfigurationContext(Configuration(here.resources.configuration).apply { setLocale(Locale.forLanguageTag("$language-IN")) })
            collect(there.resources, 0x7f, words)
        }
        fun tell(step: String) {
            if (BuildConfig.DEBUG) Log.i("DIKHAO", "$app: ${words.size} fixed words, $step after ${System.currentTimeMillis() - started}ms")
            ready(Vocabulary(words))
        }
        runCatching { collect(Resources.getSystem(), 0x01, words) }
        add(app, null)
        tell("first")
        // An app can be set to another language than the phone.
        for (language in listOf("hi", "en")) add(app, language)
        for (chooser in CHOOSERS) add(chooser, null)
        tell("all")
    }

    private fun collect(from: Resources, pack: Int, into: MutableSet<String>) {
        for (type in 1..80) {
            val first = (pack shl 24) or (type shl 16)
            val isString = (0..20).any { runCatching { from.getResourceTypeName(first + it) }.getOrNull() == "string" }
            if (!isString) continue
            var missed = 0
            for (i in 0..0xffff) {
                val text = try { from.getText(first + i).toString() } catch (_: Resources.NotFoundException) { null }
                if (text == null) { if (++missed > 300) break } else { missed = 0; if (text.length <= 160) into += text }
            }
        }
    }
}
