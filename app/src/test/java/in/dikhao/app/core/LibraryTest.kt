package `in`.dikhao.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryTest {
    private val lessons = (1..18).map { i ->
        val lesson = ClockTimer.sample().copy(id = "task-$i", appName = "Clock",
            goal = mapOf("en" to "Set a timer", "hi" to "टाइमर लगाएँ"), timesAlone = i % 3)
        Lesson.fromJson(lesson.toJson())
    }
    private val stars = setOf("task-1", "task-18")

    @Test fun allKeepsEveryIdInOrderAfterReload() {
        assertEquals((1..18).map { "task-$it" }, lessons.onShelf(Shelf.All, "", stars).map { it.id })
    }

    @Test fun searchesAcrossLanguagesAndAppNamesInsideFilter() {
        assertEquals(stars.toList(), lessons.onShelf(Shelf.Starred, "  cLoCk   टाइमर ", stars).map { it.id })
        assertEquals(6, lessons.onShelf(Shelf.Practising, "timer", stars).size)
        assertEquals(12, lessons.onShelf(Shelf.Independent, "   ", stars).size)
        assertEquals(0, lessons.onShelf(Shelf.All, "calendar", stars).size)
    }
}
