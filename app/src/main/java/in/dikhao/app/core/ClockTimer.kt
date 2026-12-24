package `in`.dikhao.app.core

/**
 * Evidence for the numeric keypad in Google Clock. The demonstration supplies the duration.
 * Never infer completion from a familiar group of buttons, or from a timer already running.
 */
internal class ClockTimer private constructor(
    val digits: String,
    private val firstKey: Int,
    private val startStep: Int,
) {
    private val seconds = digits.toInt().let { it / 10000 * 3600 + it / 100 % 100 * 60 + it % 100 }
    private var readyToStart = false
    private var startedAt: Long? = null
    private var readings = emptyList<Int>()
    private var readAt = 0L
    private var changedAt: Long? = null
    private var seenTimer = false
    private var correcting = false
    var wrongTurns = 0; private set

    fun interrupt() {
        readyToStart = false
        startedAt = null
        readings = emptyList()
    }

    fun press(target: Target, now: Long) {
        if (readyToStart && target.id == "fab") startedAt = now
        else interrupt()
        readyToStart = false
        changedAt = now
    }

    fun look(screen: Screen, now: Long, language: String): Cue? {
        fun t(hi: String, en: String) = if (language == "hi") hi else en
        fun control(id: String) = screen.controls.singleOrNull { it.id == id }
        fun point(c: Control?, say: String, step: Int?): Cue {
            if (step == null && !correcting) wrongTurns++
            correcting = step == null
            return c?.let { Cue.Point(it, say, step) } ?: Cue.Say(t("बटन नहीं मिल रहा। घर में किसी से मदद लीजिए।", "I can’t find that button. Please ask for help."))
        }
        val tab = control("tab_menu_timer")
        val entry = screen.timerEntry
        if (changedAt?.let { now - it < 180 } == true) return Cue.Wait
        if (entry != null) {
            seenTimer = true
            val entered = entry.trimStart('0')
            if (startedAt?.let { now - it < 1500 } == true) return Cue.Wait
            interrupt()
            if (!digits.startsWith(entered)) return point(control("timer_setup_delete"),
                t("कोई बात नहीं। एक अंक मिटाइए।", "That’s okay. Erase one digit."), null)
            if (entered == digits) {
                val start = control("fab")
                readyToStart = start != null
                return point(start, t("टाइमर शुरू करने के लिए ▶ दबाइए।", "Press ▶ to start the timer."), startStep)
            }
            val rest = digits.drop(entered.length)
            val key = if (rest.startsWith("00") && control("timer_setup_digit_00") != null) "00" else rest.take(1)
            return point(control("timer_setup_digit_$key"), t("'$key' दबाइए।", "Press '$key'."), firstKey)
        }
        readyToStart = false
        if (tab?.on != false && screen.controls.any { it.id == "play_pause" }) {
            seenTimer = true
            val start = startedAt
            if (start != null && now - start < 30_000) {
                val elapsed = ((now - start) / 1000).toInt()
                val expected = (seconds - elapsed).coerceAtLeast(0)
                val candidates = screen.timerReadings.filter { it in expected - 2..minOf(seconds, expected + 1) }
                // Compare like-for-like readings across frames, never one row against a different duration.
                if (candidates.isNotEmpty()) {
                    val maxTick = ((now - readAt) / 1000 + 1).toInt()
                    if (readings.any { before -> candidates.any { before - it in 1..maxTick && it !in readings } }) return Cue.Done
                    readings = candidates
                    readAt = now
                } else if (screen.canScroll && now - start >= 2000) {
                    return Cue.Scroll
                }
                return Cue.Wait
            }
            interrupt()
            return point(control("fab")?.takeIf { it.label in setOf("Add timer", "टाइमर जोड़ें", "नया टाइमर जोड़ें") },
                t("पहले वाला टाइमर रहने दें। नया टाइमर जोड़ने के लिए + दबाइए।", "Keep the old timer. Press + to add a new one."), 0)
        }
        if (tab != null && !tab.on) {
            interrupt()
            return point(tab, t("'${tab.label}' दबाइए।", "Press '${tab.label}'."), if (seenTimer) null else 0)
        }
        if (startedAt?.let { now - it < 6000 } == true) return Cue.Wait
        // An unrecognised dialog may need the general rescue flow.
        return null
    }

    companion object {
        const val APP = "com.google.android.deskclock"
        const val SAMPLE = "sample-clock-2"

        fun from(lesson: Lesson): ClockTimer? {
            if (lesson.app != APP || lesson.borrowed) return null
            val taps = lesson.steps.flatMapIndexed { i, step -> step.actions.map { i to it.target.id } }
            if (taps.lastOrNull()?.second != "fab") return null
            val keys = taps.dropLast(1).takeLastWhile { it.second.startsWith("timer_setup_digit_") }
            val value = keys.joinToString("") { it.second.removePrefix("timer_setup_digit_") }.trimStart('0')
            if (value.length !in 1..6 || !value.all { it in '0'..'9' }) return null
            return ClockTimer(value, keys.first().first, taps.last().first)
        }

        /** Read Clock's visible value, including Devanagari digits. Unknown formats stay unknown. */
        private val numbers = Regex("\\p{Nd}+")
        private fun parts(text: String): List<Int> = numbers.findAll(text).toList().map {
            if (it.value.length > 2) return emptyList()
            it.value.toInt()
        }

        fun entry(text: String): String? = parts(text).takeIf { it.size == 3 }?.joinToString("") { it.toString().padStart(2, '0') }
        fun remaining(text: String): Int? {
            if ('-' in text || '−' in text) return null
            val values = parts(text)
            if (values.size == 1) return values.single().takeIf { it < 60 }
            return values.takeIf { it.size in 2..3 && it.drop(1).all { n -> n < 60 } }?.fold(0) { t, n -> t * 60 + n }
        }

        /** A visibly labelled, hand-written example. Never saved or attributed to the model. */
        fun sample(): Lesson {
            fun words(hi: String, en: String) = mapOf("hi" to hi, "en" to en)
            fun tap(label: String, id: String, role: Role) = Action(false, Target(label, id, role))
            return Lesson(SAMPLE, APP, "Google Clock", words("दो मिनट का टाइमर लगाना", "Start a two-minute timer"),
                words("टाइमर चल रहा है।", "The timer is running."), listOf(
                    Step(words("Timer खोलिए।", "Open Timer."), emptyMap(), listOf(tap("Timer", "tab_menu_timer", Role.TAB))),
                    Step(words("2 और फिर 00 दबाइए।", "Press 2, then 00."), emptyMap(), listOf(tap("2", "timer_setup_digit_2", Role.KEY), tap("00", "timer_setup_digit_00", Role.KEY))),
                    Step(words("▶ दबाइए।", "Press ▶."), emptyMap(), listOf(tap("Start", "fab", Role.BUTTON))),
                ), emptyList(), emptySet())
        }
    }
}
