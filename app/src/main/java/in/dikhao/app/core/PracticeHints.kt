package `in`.dikhao.app.core

/** In solo practice each new action gets a fresh chance, even within one spoken step. */
internal class PracticeHints(private val alone: Boolean) {
    private var current: Cue? = null
    private var since = 0L
    private var requested = false
    private var shown = false
    var count = 0
        private set

    fun request() { requested = true }

    fun moved() {
        current = null
        requested = false
        shown = false
    }

    /** Called only for visible guidance. Waiting and re-reading the same screen cost no hints. */
    fun show(cue: Cue, now: Long, safety: Boolean = false): Boolean {
        if (!alone) return true
        if (cue != current) {
            current = cue
            since = now
            shown = false
        }
        if (!shown && !requested && !safety && now - since < 15_000) return false
        if (!shown) count++
        shown = true
        requested = false
        return true
    }
}
