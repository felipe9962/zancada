package app.zancada.treadmill.usb

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PauseOnCrashTest {
    private val original = Thread.getDefaultUncaughtExceptionHandler()
    private val calls = mutableListOf<String>()
    private val previous = Thread.UncaughtExceptionHandler { _, error -> calls += "handed on ${error.message}" }

    @After
    fun restore() = Thread.setDefaultUncaughtExceptionHandler(original)

    @Test
    fun `a crash pauses the belt before handing the crash on`() {
        PauseOnCrash(previous) { calls += "paused" }.uncaughtException(Thread.currentThread(), Exception("boom"))

        assertEquals(listOf("paused", "handed on boom"), calls)
    }

    @Test
    fun `a pause that fails still hands the crash on`() {
        PauseOnCrash(previous) { error("the board is gone") }.uncaughtException(Thread.currentThread(), Exception("boom"))

        assertEquals(listOf("handed on boom"), calls)
    }

    @Test
    fun `installing it again replaces it rather than pausing twice`() {
        Thread.setDefaultUncaughtExceptionHandler(previous)

        PauseOnCrash.install { calls += "first" }
        PauseOnCrash.install { calls += "second" }
        Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), Exception("boom"))

        assertEquals(listOf("second", "handed on boom"), calls)
    }
}
