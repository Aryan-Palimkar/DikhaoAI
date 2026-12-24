package `in`.dikhao.app.core

enum class Shelf { All, Starred, Practising, Independent }

/** Keep creation order, including lessons with identical titles. A language change must not hide a match. */
fun List<Lesson>.onShelf(shelf: Shelf, query: String, stars: Set<String>): List<Lesson> {
    val terms = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return filter { lesson ->
        val include = when (shelf) {
            Shelf.All -> true
            Shelf.Starred -> lesson.id in stars
            Shelf.Practising -> lesson.timesAlone == 0
            Shelf.Independent -> lesson.timesAlone > 0
        }
        include && terms.all { word ->
            lesson.appName.contains(word, ignoreCase = true) ||
                lesson.goal.values.any { it.contains(word, ignoreCase = true) }
        }
    }
}
