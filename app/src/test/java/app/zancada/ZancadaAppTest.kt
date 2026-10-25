package app.zancada

import app.zancada.treadmill.usb.PauseOnCrash
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ZancadaAppTest {
    @Test
    fun `a crash is guarded from the moment the app starts`() {
        // Not only once the service starts: a workout can open the board before it does.
        assertTrue(Thread.getDefaultUncaughtExceptionHandler() is PauseOnCrash)
    }
}
