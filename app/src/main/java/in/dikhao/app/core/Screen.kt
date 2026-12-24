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
    /** Each text inside it, such as a name, a message and a time. Never leaves the phone. */
    val within: List<String> = emptyList(),
)

data class Word(val text: String, val top: Int, val bottom: Int)

/** What is on the phone right now, with private text already removed. */
data class Screen(
    val app: String,
    val title: String,
    val controls: List<Control>,
    val texts: List<String> = emptyList(),
    val canScroll: Boolean = false,
    val titleForAi: String = title,
    val textsForAi: List<String> = texts,
    /** Words outside any list, with where they are. Used to see whose chat this is. Never leaves the phone. */
    val words: List<Word> = emptyList(),
    val height: Int = 0,
    val timerEntry: String? = null,
    val timerReadings: List<Int> = emptyList(),
    /** Something of the app, such as a list, lies over this page. What it covers is not in [controls]. */
    val floating: Boolean = false,
    /** Send buttons that are partly covered. They can still be pressed at the edge, so they still count. */
    val halfHiddenSend: List<Control> = emptyList(),
    /** The keyboard is open. It hides and shows parts of a page without anybody pressing them. */
    val keyboard: Boolean = false,
) {
    /** Changes when the person reaches a different screen, but not when a clock ticks. */
    val shape: String get() = steady(titleForAi) + controls.joinToString("|") { it.id + (if (it.role == Role.KEY) it.label else steady(it.forAi)) + it.on }

    val sendButtons: List<Control> get() = controls.filter(::sends) + halfHiddenSend
    /** A send button with only a picture is known by what the app's makers called it. */
    fun sends(c: Control): Boolean {
        if (c.role == Role.FIELD) return false
        if (c.role != Role.ITEM && SEND.containsMatchIn(c.label)) return true
        // Nested composer icons can look like list items and have only a drawable or a localised label.
        return (c.role != Role.ITEM || c.symbol) && SEND_ID.containsMatchIn(c.id)
    }

    /** A row in Settings is pressed as a whole, but its state is on the switch inside it. */
    fun isOn(c: Control) = c.on || c.right > c.left && controls.any { it !== c && it.role == Role.SWITCH && it.on && it.left >= c.left && it.right <= c.right && it.top >= c.top && it.bottom <= c.bottom }

    /** Apps where names are shown apart from each other, so a name alone does not prove that nobody else is chosen. */
    val requiresRecipientOnScreen get() = app in SOCIAL_APPS

    /**
     * Whether something sent from here goes to [name] and to nobody else. True or false when the screen says so, null when it does not.
     * Looks only at the heading, beside the send button, at ticked names and at small questions, never at messages.
     */
    fun isOnlyFor(name: String): Boolean? {
        val ticked = controls.filter { it.role == Role.ITEM && it.on }
        if (ticked.isNotEmpty()) return ticked.size == 1 && same(ticked[0].label, name)
        val send = sendButtons.map { (it.top + it.bottom) / 2 }
        val near = nearSend()
        if (near.any { w -> !same(w.text, name) && holds(w.text, name) && MORE.containsMatchIn(w.text) }) return false
        if (requiresRecipientOnScreen && send.isNotEmpty()) {
            // Separate recipient chips are separate nodes, even for “Name” and “+1”.
            val chips = near.filter { w -> send.any { kotlin.math.abs(it - (w.top + w.bottom) / 2) <= height * 0.08 } }
            if (chips.any { same(it.text, name) } && chips.any { !same(it.text, name) && !ownWords(it.text) }) return false
        }
        if (near.any { same(it.text, name) }) return true
        if (requiresRecipientOnScreen) return null
        if (controls.size in 1..4) texts.firstOrNull { holds(it, name) && '?' in it }?.let { return !MORE.containsMatchIn(it) }
        return null
    }

    private fun nearSend(): List<Word> {
        val send = sendButtons.map { (it.top + it.bottom) / 2 }
        return words.filter { w -> w.bottom <= height * 0.2 || send.any { kotlin.math.abs(it - (w.top + w.bottom) / 2) <= height * 0.08 } }
    }

    /** Words of the app itself, such as "View once", are never a name. */
    private fun ownWords(text: String): Boolean {
        fun own(shown: String, sent: String) = Vocabulary.HIDDEN !in sent && same(shown, text)
        return textsForAi.any { own(it, it) } || controls.any { c -> own(c.label, c.forAi) || c.within.any { own(it, c.forAi) } }
    }

    /** Somebody else is named in the heading or beside the send button: one of [others], a number of people, or a phone number. */
    fun namesSomeoneElse(name: String, others: Set<String>) = nearSend().any { w ->
        val text = w.text.trim()
        !same(text, name) && !ownWords(text) && (others.any { same(it, text) } || OTHERS.containsMatchIn(text) || text.none(Char::isLetter) && text.count(Char::isDigit) >= 6)
    }
    /** A short text beside the send button that may be a name, such as this person's other name. It is read out, so that she can judge. */
    fun unknownBesideSend(name: String, known: Set<String>): String? {
        val send = sendButtons.map { (it.top + it.bottom) / 2 }
        return words.filter { w -> send.any { kotlin.math.abs(it - (w.top + w.bottom) / 2) <= height * 0.08 } }.map { it.text.trim() }
            .firstOrNull { t -> t.length in 3..40 && t.any(Char::isLetter) && t.split(' ').size <= 3 && !same(t, name) && known.none { same(it, t) } && !ownWords(t) }
    }
    val heading: Set<String> get() = words.filter { it.bottom <= height * 0.2 }.map { it.text.trim() }.toSet()

    /** The page is about [name]. Text beside a send button does not count here, because it can also be a setting such as "View twice". */
    fun isHeadedBy(name: String) = words.any { it.bottom <= height * 0.2 && same(it.text, name) }
    private fun same(a: String, b: String) = a.trim().equals(b.trim(), ignoreCase = true)
    private fun holds(text: String, name: String) = Regex("(^|[^\\p{L}\\p{N}])" + Regex.escape(name.trim()) + "($|[^\\p{L}\\p{N}])", RegexOption.IGNORE_CASE).containsMatchIn(text)

    val labels: Set<String> get() = controls.map { it.forAi }.toSet()
    val chosen: Set<String> get() = controls.filter { it.on }.map { it.forAi }.toSet()

    private fun steady(text: String) = text.replace(NUMBERS, "#")
    private companion object {
        val NUMBERS = Regex("\\d+")
        val SOCIAL_APPS = setOf("com.whatsapp", "com.whatsapp.w4b", "com.instagram.android", "com.instagram.lite")
        val SEND_ID = Regex("(^|[_-]|(?<=[a-z])(?=S))[sS]end($|[_-]|[A-Z])")
        val SEND = Regex("\\bsend\\b|भेज|पाठव", RegexOption.IGNORE_CASE)
        val OTHERS = Regex("\\+ ?\\d|(,|&|\\band\\b|और) ?\\d+|\\d+ (others?|more|people|लोग|अन्य)", RegexOption.IGNORE_CASE)
        val MORE = Regex(",|&|\\+|\\band\\b|\\bothers?\\b|और|अन्य", RegexOption.IGNORE_CASE)
    }
}

/** Leaves out what lies under [over], because pressing there would press the thing on top. */
fun Screen.under(over: List<Control>): Screen {
    val hidden = controls.filter { c -> over.any { it.hides(c) } }
    return copy(controls = controls - hidden.toSet(), floating = true, halfHiddenSend = hidden.filter(::sends))
}

private fun Control.hides(c: Control): Boolean {
    val w = minOf(right, c.right) - maxOf(left, c.left)
    val h = minOf(bottom, c.bottom) - maxOf(top, c.top)
    return w > 0 && h > 0 && w.toLong() * h > (c.right - c.left).toLong() * (c.bottom - c.top) * 0.3
}

/** How alike two sets of buttons are, from 0 to 1. */
fun alike(a: Set<String>, b: Set<String>) = if (a.isEmpty() && b.isEmpty()) 1.0 else (a intersect b).size.toDouble() / (a union b).size

/** How to find a control again on another day, without using its old position. */
data class Target(val label: String, val id: String, val role: Role, val nth: Int = 0, val symbol: Boolean = false, val forAi: String = label) {
    fun matches(c: Control) =
        if (label == NO_NAME) id.isNotEmpty() && id == c.id else label.equals(c.label, ignoreCase = true) && (id.isEmpty() || c.id.isEmpty() || id == c.id)

    /** The same button with news added to its name, such as "Inbox" and "Inbox, 5 unread". */
    fun almost(c: Control) = role == c.role && role != Role.KEY && role != Role.ITEM && Vocabulary.HIDDEN !in forAi && label != NO_NAME && (',' in label || ',' in c.label) &&
        label.substringBefore(',').trim().let { it.length >= 3 && it.equals(c.label.substringBefore(',').trim(), true) }

    /** Null when it is missing, or when it is no longer clear which one is meant. */
    fun find(screen: Screen): Control? {
        val same = screen.controls.filter(::matches)
        if (same.isEmpty()) return screen.controls.singleOrNull(::almost)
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

    // Only a clock's keypad describes a lesson value. Other keypads may be entering a private number.
    private val clocks = setOf(ClockTimer.APP, "com.android.deskclock", "com.sec.android.app.clockpackage",
        "com.coloros.alarmclock", "com.oneplus.deskclock")

    fun privateKey(app: String, role: Role) = role == Role.KEY && app !in clocks

    private val blocked = listOf("bank", "upi", "wallet", "paytm", "phonepe", "paisa", "bhim", "cred.", "razorpay", "authenticator", "password", "digilocker", "aadhaar", "vending", "packageinstaller")

    /** Dikhao never watches money, identity, password or install screens. */
    fun isBlocked(app: String) = blocked.any { it in app.lowercase() }
}
