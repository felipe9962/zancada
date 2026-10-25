package app.zancada.programs

import app.zancada.treadmill.Limits
import org.junit.Assert.assertEquals
import org.junit.Test

class CapsTest {
    private val limits = Limits.LARGE_X

    @Test
    fun `a profile without a cap gets the board limits`() {
        val caps = Caps.forProfile(limits, profileMaxKmh = null, guest = false)
        assertEquals(20f, caps.clampKmh(25f))
        assertEquals(1.5f, caps.clampKmh(1f))
        assertEquals(-2f, caps.clampIncline(-2f))
    }

    @Test
    fun `a guest is capped at 10 kmh and 10 percent`() {
        val caps = Caps.forProfile(limits, profileMaxKmh = null, guest = true)
        assertEquals(10f, caps.clampKmh(12f))
        assertEquals(10f, caps.clampIncline(11f))
    }

    @Test
    fun `a profile cap lowers the top speed`() {
        assertEquals(8f, Caps.forProfile(limits, profileMaxKmh = 8f, guest = false).clampKmh(9f))
    }

    @Test
    fun `a board without declines never goes below zero`() {
        val flatBoard = limits.copy(minIncline = 0f)
        assertEquals(0f, Caps.forProfile(flatBoard, profileMaxKmh = null, guest = false).clampIncline(-2f))
    }
}
