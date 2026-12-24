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

/**
 * Things of the same size, one under another or in a grid, are a list to a person, whatever the app calls them.
 * Many newer apps draw their lists themselves and do not say that they are lists.
 */
fun rowsIn(controls: List<Control>): Set<Control> {
    val plain = controls.filter { it.role == Role.BUTTON && it.right > it.left && it.bottom > it.top }
    fun near(a: Int, b: Int, size: Int) = abs(a - b) <= size * 0.02 + 4
    val rows = HashSet<Control>()
    for (c in plain) {
        val w = c.right - c.left; val h = c.bottom - c.top
        val alike = plain.filter { near(it.right - it.left, w, w) && abs((it.bottom - it.top) - h) <= h * 0.3 + 4 }
        val column = alike.filter { near(it.left, c.left, w) }.sortedBy { it.top }
        val stacked = column.zipWithNext().count { (a, b) -> b.top >= a.bottom - h * 0.2 && b.top - a.bottom <= h }
        if (stacked >= 2 && w > h * 1.5) rows += column
        if (alike.size >= 6 && alike.map { it.top }.distinct().size >= 2 && alike.map { it.left }.distinct().size >= 2) rows += alike
    }
    return rows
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
