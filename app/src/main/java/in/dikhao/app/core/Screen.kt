package `in`.dikhao.app.core

enum class Role(val wire: String) { BUTTON("button"), TAB("tab"), FIELD("field"), SWITCH("switch"), ITEM("item"), KEY("key") }

/** Something the person can press or type in. [id] is the app's own name for it, when it has one. */
data class Control(
    val label: String,
    val id: String = "",
    val role: Role = Role.BUTTON,
    val left: Int = 0, val top: Int = 0, val right: Int = 0, val bottom: Int = 0,
    val on: Boolean = false,
    val filled: Boolean = false,
    /** Shows only a picture, so the person cannot see its name. */
    val symbol: Boolean = false,
    /** The name with anything private hidden. Only this may leave the phone. */
    val forAi: String = label,
)

/** What is on the phone right now, with private text already removed. */
data class Screen(
    val app: String,
    val title: String,
    val controls: List<Control>,
    val texts: List<String> = emptyList(),
    val canScroll: Boolean = false,
    val titleForAi: String = title,
    val textsForAi: List<String> = texts,
) {
    /** Changes when the person reaches a different screen, but not when a clock ticks. */
    val shape: String get() = steady(titleForAi) + controls.joinToString("|") { it.id + (if (it.role == Role.KEY) it.label else steady(it.forAi)) + it.on }

    val labels: Set<String> get() = controls.map { it.forAi }.toSet()
    val chosen: Set<String> get() = controls.filter { it.on }.map { it.forAi }.toSet()

    private fun steady(text: String) = text.replace(NUMBERS, "#")
    private companion object { val NUMBERS = Regex("\\d+") }
}

/** How alike two sets of buttons are, from 0 to 1. */
fun alike(a: Set<String>, b: Set<String>) = if (a.isEmpty() && b.isEmpty()) 1.0 else (a intersect b).size.toDouble() / (a union b).size

/** How to find a control again on another day, without using its old position. */
data class Target(val label: String, val id: String, val role: Role, val nth: Int = 0, val symbol: Boolean = false, val forAi: String = label) {
    fun matches(c: Control) =
        if (label == NO_NAME) id.isNotEmpty() && id == c.id else label.equals(c.label, ignoreCase = true) && (id.isEmpty() || c.id.isEmpty() || id == c.id)

    /** Null when it is missing, or when it is no longer clear which one is meant. */
    fun find(screen: Screen): Control? {
        val same = screen.controls.filter(::matches)
        return if (same.size == 1) same[0] else same.getOrNull(nth)
    }

    companion object {
        const val NO_NAME = "[no name]"
        fun of(c: Control, screen: Screen): Target {
            val plain = Target(c.label, c.id, c.role, symbol = c.symbol, forAi = c.forAi)
            return plain.copy(nth = screen.controls.filter(plain::matches).indexOfFirst { it == c }.coerceAtLeast(0))
        }
    }
}

object Private {
    const val TYPED = "[typed text]"
    private val hidden = listOf(
        Regex("\\S+@\\S+") to "[email]",
        Regex("(?:\\d[ -]?){6,}") to "[number]",
    )

    /** Removes anything the person typed, long numbers and email addresses. */
    fun clean(text: String, typed: Collection<String>): String {
        var out = text.replace(Regex("\\s+"), " ").trim()
        for (t in typed) if (t.length >= 2) out = out.replace(t, TYPED, ignoreCase = true)
        for ((pattern, name) in hidden) out = out.replace(pattern, name)
        return out.take(60)
    }

    private val blocked = listOf("bank", "upi", "wallet", "paytm", "phonepe", "paisa", "bhim", "cred.", "razorpay", "authenticator", "password", "digilocker", "aadhaar", "vending", "packageinstaller")

    /** Dikhao never watches money, identity, password or install screens. */
    fun isBlocked(app: String) = blocked.any { it in app.lowercase() }
}
