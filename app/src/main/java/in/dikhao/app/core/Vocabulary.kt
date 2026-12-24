package `in`.dikhao.app.core

/**
 * The fixed words an app was built with, such as "Save" or "Quick contact for %s".
 * In personal apps only these may leave the phone, so a name or a message is hidden without having to recognise it.
 */
class Vocabulary(strings: Collection<String>) {
    private val fixed = HashSet<String>()
    private val templates = ArrayList<Regex>()

    init {
        for (s in strings) {
            val text = tidy(s)
            if (text.isEmpty()) continue
            if (!HOLE.containsMatchIn(text)) fixed += text.lowercase()
            // A template needs a real word of its own, or "%s %s" would let everything through.
            else if (HOLE.replace(text, " ").split(' ').any { w -> w.count(Char::isLetter) >= 3 })
                templates += Regex(text.split(HOLE).joinToString("(.+?)") { Regex.escape(it) }, RegexOption.IGNORE_CASE)
        }
    }

    fun safe(text: String): String {
        val t = tidy(text)
        if (t.isEmpty() || t.lowercase() in fixed) return t
        for (r in templates) {
            val m = r.matchEntire(t) ?: continue
            var out = t
            for (g in m.groups.drop(1).reversed()) if (g != null && g.value.lowercase() !in fixed) out = out.replaceRange(g.range, HIDDEN)
            return out
        }
        return HIDDEN
    }

    companion object {
        const val HIDDEN = "[private]"
        private val HOLE = Regex("%(\\d+\\$)?[-#+ 0,(]*\\d*(\\.\\d+)?[a-zA-Z]|\\{[^}]*\\}|\\^\\d")
        private fun tidy(s: String) = s.replace(Regex("[\\s\\u200e\\u200f\\u2068\\u2069]+"), " ").trim()
    }
}
