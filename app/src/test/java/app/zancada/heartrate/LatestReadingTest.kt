package app.zancada.heartrate

import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LatestReadingTest {
    @Test
    fun `a reading lasts until ten seconds pass without another`() = runTest {
        val reading = LatestReading(backgroundScope)

        reading.put(72)
        advanceTimeBy(9_999)
        assertEquals(72, reading.bpm.value)
        advanceTimeBy(2)
        assertNull(reading.bpm.value)
    }

    @Test
    fun `a new reading starts the ten seconds again`() = runTest {
        val reading = LatestReading(backgroundScope)

        reading.put(72)
        advanceTimeBy(8_000)
        reading.put(75)
        advanceTimeBy(8_000)
        assertEquals(75, reading.bpm.value)
    }

    @Test
    fun `a void reading clears the last one at once`() = runTest {
        val reading = LatestReading(backgroundScope)

        reading.put(72)
        reading.put(null)
        runCurrent()
        assertNull(reading.bpm.value)
    }

    @Test
    fun `clearing drops the reading`() = runTest {
        val reading = LatestReading(backgroundScope)

        reading.put(72)
        reading.clear()
        assertNull(reading.bpm.value)
        advanceTimeBy(20_000)
        assertNull(reading.bpm.value)
    }
}
