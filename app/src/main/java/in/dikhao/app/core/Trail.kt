package `in`.dikhao.app.core

/** Two looks at the same page, whatever is typed, chosen or added on it. */
internal fun samePage(a: Screen, b: Screen) = likeness(pageOf(a), pageOf(b))?.let { it >= 0.6 } ?: (alike(a.labels, b.labels) >= 0.6)

/**
 * The pages the learner can still go back to, each with the most it has shown in this run. Going back brings up a page from here, so what
 * was there before proves nothing. Only something more than that does.
 */
internal class Trail {
    class Visit(var page: Screen) {
        private val most = HashMap<String, Int>()
        private var status = NONE
        init { add(page) }

        fun add(screen: Screen) {
            page = screen
            tally(screen).forEach { (k, n) -> most[k] = maxOf(n, most[k] ?: 0) }
            status = minOf(status, statusOf(screen))
        }

        /**
         * A result that was not here before: "Sending…" or "Sent" with nothing earlier that could have turned into it, or one more of what the
         * demonstration ended with. [before] is what the teacher's pages showed before the end.
         * Assumed: nobody else causes just that within the seconds she is on the last page, such as by sending a photo of the same kind.
         */
        fun shows(now: Screen, finish: Set<String>, before: Set<String>, sending: Boolean): Boolean {
            if (sending && statusOf(now).let { it < READ && it < status }) return true
            // An older photo can come back into view when the keyboard closes or the list moves down.
            val uncovered = now.keyboard != page.keyboard || wentDown(page, now)
            val counts = tally(now)
            return finish.any { l ->
                val had = most["a $l"] ?: 0
                Vocabulary.HIDDEN !in l && l != Target.NO_NAME && (counts["a $l"] ?: 0) > had &&
                    if (had > 0) !uncovered else before.isNotEmpty() && l !in before && !(sending && uncovered)
            }
        }

        /** Something is new here, but it may just as well be a message that came in. */
        fun changed(now: Screen) = tally(now).any { (k, n) -> k.startsWith("r ") && n > (most[k] ?: 0) } || (movedBy(page, now) ?: 0) < 0
    }

    private val visits = ArrayList<Visit>()
    fun follow(screen: Screen) {
        if (screen.controls.size < 2) return
        val i = visits.indexOf(find(screen))
        if (i < 0) { visits += Visit(screen); return }
        while (visits.size > i + 1) visits.removeAt(visits.lastIndex)
        visits[i].add(screen)
    }
    fun find(screen: Screen): Visit? = visits.filter { samePage(it.page, screen) }.maxByOrNull { alike(it.page.labels, screen.labels) }
    fun placeOf(visit: Visit?) = visits.indexOf(visit)

    private companion object {
        const val READ = 4
        const val NONE = 9
        val NUMBERS = Regex("\\d+")
        /** How far a message has got. An older one only moves down this list, so a step up means a new one. */
        val STATUS = listOf(
            Regex("(sending|pending|uploading|posting)\\b.*|(भेज|अपलोड).*रह[ेीा].*"),
            Regex("((photo|video|message) )?sent just now|(अभी|अभी-अभी) भेजा( गया)?"),
            Regex("((photo|video|message) )?sent( # ?\\w+ ago)?|भेजा गया|भेज दिया( गया)?"),
            Regex("delivered( # ?\\w+ ago)?|पहुँच गया|डिलीवर.*"),
            Regex("(seen|read|opened)( .*)?|देखा गया|पढ़ा गया"),
        )
        fun statusOf(s: Screen): Int = (s.texts + s.controls.flatMap { it.within + it.label }).minOfOrNull { t ->
            val said = t.trim().trimEnd('.', '…').replace(NUMBERS, "#").lowercase()
            if (said.length > 30) NONE else STATUS.indexOfFirst { it.matches(said) }.let { if (it < 0) NONE else it }
        } ?: NONE

        /** The name that may be sent, as lessons hold it, and the real one, which never leaves this class. */
        fun tally(s: Screen) = (s.controls.map { "a ${it.forAi}" } + s.controls.map { "r ${it.role} ${it.id} ${it.label.replace(NUMBERS, "#")}" }).groupingBy { it }.eachCount()

        fun wentDown(from: Screen, to: Screen): Boolean {
            fun once(s: Screen) = s.controls.filter { it.label != Target.NO_NAME }.groupBy { Triple(it.label, it.id, it.role) }.filterValues { it.size == 1 }.mapValues { it.value[0].top }
            val now = once(to)
            return once(from).any { (k, top) -> (now[k] ?: top) > top + 12 }
        }
    }
}
