package `in`.dikhao.app.core

/** The visible caption keeps the actual glyph. The spoken version describes how to find it. */
internal object SpokenCue {
    private val numbers = Regex("(?<![\\p{L}\\p{N}])['‘]?([0-9०-९]|00|००)['’]?(?![\\p{L}\\p{N}])")
    private val hindi = listOf("शून्य", "एक", "दो", "तीन", "चार", "पाँच", "छह", "सात", "आठ", "नौ")
    private val english = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine")

    fun read(caption: String, language: String): String {
        val hi = language == "hi"
        val words = if (hi) hindi else english
        val spoken = caption.replace("▶", if (hi) "त्रिकोण वाला बटन" else "the triangle button")
            .replace("Ⅱ", if (hi) "दो खड़ी लकीरों वाला बटन" else "the pause button")
            .replace("✕", if (hi) "क्रॉस का निशान" else "the close button")
            .replace("↻", if (hi) "गोल तीर" else "the circular arrow")
            .replace("✓", if (hi) "सही का निशान" else "the check mark")
            .replace(" + ", if (hi) " प्लस का निशान " else " the plus button ")
            .replace(" ? ", if (hi) " सवाल का निशान " else " the question mark ")
        return numbers.replace(spoken) {
            val digits = it.groupValues[1]
            if (digits.length == 2) { if (hi) "दो शून्य वाला बटन" else "double zero" }
            else words[digits.single().digitToInt()]
        }.trim()
    }

    /** Long reviews must stay below Android's per-utterance input limit without cutting a word in two. */
    fun sections(text: String, limit: Int): List<String> {
        require(limit > 1)
        val result = mutableListOf<String>()
        var rest = text.trim()
        while (rest.length > limit) {
            val split = rest.lastIndexOfAny(charArrayOf('.', '।', '!', '?', '\n'), limit - 1)
                .takeIf { it >= limit / 2 }?.plus(1)
                ?: rest.lastIndexOf(' ', limit - 1).takeIf { it > 0 }
                ?: if (rest[limit - 1].isHighSurrogate()) limit - 1 else limit
            result += rest.take(split).trim()
            rest = rest.drop(split).trimStart()
        }
        if (rest.isNotEmpty()) result += rest
        return result
    }
}
