package `in`.dikhao.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommonWordsTest {
    private val words = Vocabulary(CommonWords.all)

    @Test fun everydayButtonsAreUnderstoodInAnyApp() =
        listOf("View once", "Camera", "Send", "gallery", "Compose", "Your story", "एक बार देखें", "भेजें", "Camera button", "Inbox, tab").forEach { assertEquals(it, words.safe(it)) }

    @Test fun namesAndMessagesStayHidden() {
        for (x in listOf("Asha Patil", "See you at 6", "Send it to me now", "my camera is broken", "asha_1990", "Meeting with Ravi", "+91 98")) assertEquals(Vocabulary.HIDDEN, words.safe(x))
        assertEquals("[private] button", words.safe("Asha button"))
    }

    @Test fun makersNamesSayWhatAButtonDoes() {
        assertEquals("(thread composer camera)", makersName("row_thread_composer_button_camera", Role.BUTTON))
        assertEquals("(shutter)", makersName("shutter_button", Role.BUTTON))
        assertEquals("(compose)", makersName("composeButton", Role.BUTTON))
    }

    @Test fun makersNamesNeverStandInForAPerson() {
        assertNull(makersName("row_inbox_username", Role.BUTTON))
        assertNull(makersName("contact_photo", Role.BUTTON))
        assertNull(makersName("camera_button", Role.ITEM))
        assertNull(makersName("a1b2", Role.BUTTON))
        assertNull(makersName("", Role.BUTTON))
    }

    @Test fun aSendButtonWithOnlyAPictureIsStillASendButton() =
        assertEquals(1, Screen("i", "", listOf(Control(Target.NO_NAME, "composer_send_button"), Control(Target.NO_NAME, "camera"))).sendButtons.size)
}
