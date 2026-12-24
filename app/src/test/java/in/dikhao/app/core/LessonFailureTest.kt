package `in`.dikhao.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class LessonFailureTest {
    @Test fun distinguishUnreachableUsbFromProviderAndPhoneFailures() {
        assertEquals(LessonFailure.Usb, LessonFailure.from(0, true))
        assertEquals(LessonFailure.Network, LessonFailure.from(0, false))
        assertEquals(LessonFailure.Limit, LessonFailure.from(429, true))
        assertEquals(LessonFailure.Busy, LessonFailure.from(503, true))
        assertEquals(LessonFailure.Unclear, LessonFailure.from(200, false))
    }

    @Test fun rejectedPayloadsNeedANewDemonstration() {
        for (code in listOf(400, 413, 422)) assertEquals(LessonFailure.Shorter, LessonFailure.from(code, false))
    }
}
