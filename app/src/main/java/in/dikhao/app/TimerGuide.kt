package `in`.dikhao.app

/** One labelled thing on the screen, in screen pixels. */
data class Node(
    val label: String,
    val left: Int, val top: Int, val right: Int, val bottom: Int,
    val selected: Boolean = false,
    val clickable: Boolean = true,
)

enum class Tab(val hindi: String, private vararg val names: String) {
    TIMER("टाइमर", "timer", "timers", "टाइमर"),
    STOPWATCH("स्टॉपवॉच", "stopwatch", "स्टॉपवॉच", "स्टॉप वॉच", "विराम घड़ी"),
    ALARM("अलार्म", "alarm", "alarms", "अलार्म"),
    CLOCK("घड़ी", "clock", "world clock", "घड़ी", "विश्व घड़ी", "दुनिया की घड़ी"),
    BEDTIME("सोने का समय", "bedtime", "सोने का समय");

    companion object {
        /** Understands "Timer", "Timer tab" and "Timer, tab 4 of 5", but not "Add timer". */
        fun of(label: String): Tab? {
            val name = label.substringBefore(',').trim().lowercase().removeSuffix(" tab").removeSuffix(" टैब").trim()
            return entries.firstOrNull { name in it.names }
        }
    }
}

sealed interface Cue {
    val say: String

    data class Point(val target: Node, override val say: String, val wrong: Tab? = null) : Cue
    data class Done(override val say: String) : Cue
    data class NotSure(override val say: String) : Cue
    data object Wait : Cue { override val say = "" }
}

/** Guides someone to the Timer tab and notices when they open a different one. No Android code here. */
class TimerGuide(private val unsureAfterMs: Long = 3000) {
    private var started = false
    private var startTab: Tab? = null
    private var clicked: Tab? = null
    private var wrong: Tab? = null
    private var missingSince: Long? = null

    fun onClick(label: String) { Tab.of(label)?.let { clicked = it } }

    fun onScreen(nodes: List<Node>, nowMs: Long): Cue {
        val tabs = findTabs(nodes)
        val timer = tabs[Tab.TIMER] ?: return missing(nowMs)
        missingSince = null

        // Some clock apps do not report which tab is selected, so fall back to the last tap.
        val current = tabs.entries.firstOrNull { it.value.selected }?.key ?: clicked

        if (current == Tab.TIMER) {
            if (started || clicked == Tab.TIMER) return Cue.Done("शाबाश! आपने टाइमर खोल लिया।")
            // The clock reopened on Timer, so there is nothing to practise yet.
            val away = tabs[Tab.STOPWATCH] ?: return Cue.Done("टाइमर पहले से खुला है।")
            return Cue.Point(away, "टाइमर पहले से खुला है। अभ्यास के लिए पहले स्टॉपवॉच दबाइए।")
        }

        if (!started) {
            started = true
            startTab = current
        } else if (current != null && (current != startTab || wrong != null)) {
            wrong = current
        }
        val mistake = wrong ?: return Cue.Point(timer, "गोले वाला टाइमर बटन दबाइए।")
        return Cue.Point(timer, "कोई बात नहीं। यह ${mistake.hindi} है। अब गोले वाला टाइमर बटन दबाइए।", mistake)
    }

    private fun missing(nowMs: Long): Cue {
        val since = missingSince ?: nowMs.also { missingSince = it }
        return if (nowMs - since < unsureAfterMs) Cue.Wait
        else Cue.NotSure("मुझे टाइमर बटन नहीं दिख रहा। पीछे जाकर देखिए।")
    }

    /** Picks the row holding the most different tabs, so a "Timer" page title is not mistaken for the button. */
    private fun findTabs(nodes: List<Node>): Map<Tab, Node> {
        val named = nodes.mapNotNull { n -> Tab.of(n.label)?.let { it to n } }
        var best = emptyMap<Tab, Node>()
        for ((_, anchor) in named) {
            val middle = (anchor.top + anchor.bottom) / 2
            val row = LinkedHashMap<Tab, Node>()
            for ((tab, n) in named) {
                if (middle !in n.top..n.bottom) continue
                val old = row[tab]
                if (old == null || (n.selected && !old.selected) || (n.clickable && !old.clickable)) row[tab] = n
            }
            if (row.size > best.size) best = row
        }
        return if (best.size >= 2) best else emptyMap()
    }
}
