package `in`.dikhao.app.core

import kotlin.math.abs

// Ways to understand a page from its shape and words alone. Nothing here knows any particular app.

/** Every short text that could be the name of this row: what it says as a whole, up to the first comma, and each text inside it. */
fun Control.names(): List<String> = (listOf(label, label.substringBefore(',')) + within).map { it.trim() }.filter { it.length in 2..60 && it != Target.NO_NAME && it.lowercase() !in EVERYDAY }.distinct()

private val EVERYDAY = CommonWords.all.map { it.lowercase() }.toHashSet()

/** Whether this row is that person's or group's, even if it also shows a message, a time or a status. */
fun Control.isAbout(name: String): Boolean {
    val n = name.trim()
    return n.isNotEmpty() && (label.trim().equals(n, true) || label.substringBefore(',').trim().equals(n, true) || within.any { it.trim().equals(n, true) })
}

/** The bar along the bottom that leads to the main pages. It is the same on all of them, so it says nothing about which page this is. */
fun barOf(screen: Screen): Set<Control> {
    val low = screen.controls.filter { it.role != Role.ITEM && screen.height > 0 && it.top >= screen.height * 0.8 && it.right > it.left }
    val wide = screen.controls.maxOfOrNull { it.right } ?: return emptySet()
    for (c in low) {
        val w = c.right - c.left
        val beside = low.filter { abs(it.top - c.top) <= 12 && abs((it.right - it.left) - w) <= w * 0.15 + 4 }
        if (beside.size in 3..7 && beside.sumOf { it.right - it.left } >= wide * 0.75) return beside.toSet()
    }
    return emptySet()
}

/** What makes a page that page: its heading, its open tab and its buttons. Names, messages and the other tabs are left out. */
fun pageOf(screen: Screen, rows: Boolean = true): Set<String> {
    val out = LinkedHashSet<String>()
    val bar = barOf(screen)
    screen.titleForAi.takeIf { it.isNotEmpty() && Vocabulary.HIDDEN !in it }?.let { out += "heading:$it" }
    for (c in screen.controls) when {
        Vocabulary.HIDDEN in c.forAi || c.forAi == Target.NO_NAME || c.role == Role.KEY || !rows && c.role == Role.ITEM -> {}
        c.role == Role.TAB || c in bar -> if (c.on) out += "tab:${c.forAi}"
        else -> out += c.forAi
    }
    return out
}

/** How much a screen is like a page seen before, from 0 to 1. Null when there is too little to tell. */
fun likeness(page: Set<String>, screen: Screen): Double? = likeness(page, pageOf(screen))

fun likeness(a: Set<String>, b: Set<String>): Double? = if (a.size < 2 || b.size < 2) null else (a intersect b).size.toDouble() / minOf(a.size, b.size)

/** The button that fits what came next: a menu shows it as the present choice, or the next page speaks of it, as "Sending…" does after Send. A guess to offer, never to act on. */
fun likelyPress(before: Screen, next: Screen): Control? {
    val named = before.controls.filter { it.label != Target.NO_NAME && it.role != Role.KEY }
    val labels = named.map { it.label.lowercase() }.toSet()
    if (next.controls.size <= 6) next.controls.filter { it.on && it.label.lowercase() in labels }.singleOrNull()?.let { on -> return named.first { it.label.equals(on.label, true) } }
    fun words(text: String) = text.lowercase().split(Regex("[^\\p{L}\\p{M}]+")).filter { it.length >= 4 }
    fun same(a: String, b: String) = a.startsWith(b) || b.startsWith(a)
    val all = (listOf(next.title) + next.controls.map { it.label } + next.texts).filter { it.isNotEmpty() && it.lowercase() !in labels && it !in before.texts }.flatMap(::words)
    // A word that is all over the next page, such as "minutes" on a clock, says nothing about what was pressed.
    val fresh = all.filter { w -> all.count { it == w } <= 3 }
    fun score(c: Control): Double {
        val own = words(c.label)
        return if (own.isEmpty() || c.label.any(Char::isDigit)) 0.0 else fresh.count { w -> own.any { same(w, it) } } * own.count { o -> fresh.any { same(it, o) } }.toDouble() / own.size
    }
    val best = named.map { it to score(it) }.filter { it.second > 0 }.sortedByDescending { it.second }
    return best.firstOrNull()?.takeIf { best.size == 1 || it.second > best[1].second }?.first
}
