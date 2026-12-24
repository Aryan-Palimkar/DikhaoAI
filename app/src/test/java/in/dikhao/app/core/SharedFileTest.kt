package `in`.dikhao.app.core

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class SharedFileTest {
    private val encoded = Shared.write(ClockTimer.sample(), "clock")!!

    @Test fun safeFileStartsWithReviewableStepsAndNoDeviceIdentifiers() {
        val received = Shared.read(encoded, "new")!!.lesson
        assertTrue(received.borrowed)
        assertEquals("new", received.id)
        assertEquals(ClockTimer.APP, received.app)
        assertFalse(encoded.contains("timer_setup_digit"))
        assertEquals("Press '2'.", received.steps[1].say["en"])
        assertEquals("Press '00'.", received.steps[2].say["en"])
        assertEquals("'00' दबाइए।", received.steps[2].say["hi"])
    }

    @Test fun fileLimitIsMeasuredInBytesAcrossLanguages() {
        val large = JSONObject(encoded).put("extra", "घ".repeat(Shared.MAX_BYTES / 2)).toString()
        assertTrue(large.length < Shared.MAX_BYTES)
        assertNull(Shared.read(large, "new"))
    }

    @Test fun aFriendlyButtonCannotHideSensitiveInstructions() {
        for (cue in listOf("Enter your password", "अपना ओटीपी लिखें", "पैसे पाठवा", "Allow access", "Delete the account")) {
            val file = JSONObject(encoded)
            file.getJSONArray("steps").getJSONObject(0).getJSONObject("say").put("en", cue)
            assertNull(cue, Shared.read(file.toString(), "new"))
        }
    }

    @Test fun noLoopsOrUnknownTargets() {
        for (app in listOf("in.dikhao.app", "com..clock", "com.phonepe.app")) {
            assertNull(Shared.read(JSONObject(encoded).put("app", app).toString(), "new"))
        }
        val file = JSONObject(encoded)
        file.getJSONArray("steps").getJSONObject(0).put("label", Vocabulary.HIDDEN)
        assertNull(Shared.read(file.toString(), "new"))
    }
}
