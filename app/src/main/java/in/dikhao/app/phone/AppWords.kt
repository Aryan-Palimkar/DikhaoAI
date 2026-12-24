package `in`.dikhao.app.phone

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.util.Log
import `in`.dikhao.app.BuildConfig
import `in`.dikhao.app.core.Vocabulary
import java.util.Locale

/** Reads the fixed on-screen words out of an installed app. Takes a moment, so call it away from the main thread. */
object AppWords {
    fun of(context: Context, app: String): Vocabulary {
        val started = System.currentTimeMillis()
        val words = HashSet<String>()
        // An app can be set to another language than the phone, so read its Hindi and English words as well.
        for (language in listOf(null, "hi", "en")) runCatching {
            val here = context.createPackageContext(app, 0)
            val there = if (language == null) here else here.createConfigurationContext(Configuration(here.resources.configuration).apply { setLocale(Locale.forLanguageTag("$language-IN")) })
            collect(there.resources, 0x7f, words)
        }
        val own = words.size
        runCatching { collect(Resources.getSystem(), 0x01, words) }
        if (BuildConfig.DEBUG) Log.i("DIKHAO", "$app has $own fixed words, read in ${System.currentTimeMillis() - started}ms")
        return Vocabulary(words)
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
