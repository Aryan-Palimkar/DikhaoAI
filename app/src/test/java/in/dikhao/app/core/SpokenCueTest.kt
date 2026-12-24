package `in`.dikhao.app.core

import org.junit.Assert.*
import org.junit.Test

class SpokenCueTest {
    @Test fun speaksKeyNamesAndIconsInTheSelectedLanguage() {
        assertEquals("Press double zero.", SpokenCue.read("Press '00'.", "en"))
        assertEquals("दो शून्य वाला बटन दबाइए।", SpokenCue.read("'00' दबाइए।", "hi"))
        assertEquals("सात दबाइए।", SpokenCue.read("'७' दबाइए।", "hi"))
        assertEquals("Press the triangle button to start.", SpokenCue.read("Press ▶ to start.", "en"))
        assertTrue(SpokenCue.read("मदद चाहिए तो ? दबाइए।", "hi").contains("सवाल का निशान"))
    }

    @Test fun keepsMultiDigitTimesAndRealButtonNames() {
        assertEquals("Press 'Timer' for 12 minutes.", SpokenCue.read("Press 'Timer' for 12 minutes.", "en"))
        assertEquals("Set 10:30.", SpokenCue.read("Set 10:30.", "en"))
    }

    @Test fun longReviewsAreSplitAtSentencesAndKeepAllWords() {
        val words = "Start here. Now press the button. End the task."
        val pieces = SpokenCue.sections(words, 22)
        assertEquals(words, pieces.joinToString(" "))
        assertTrue(pieces.all { it.length <= 22 })
        assertEquals(emptyList<String>(), SpokenCue.sections(" ", 16))
        assertTrue(SpokenCue.sections("क".repeat(87), 20).all { it.length <= 20 })
    }
}
