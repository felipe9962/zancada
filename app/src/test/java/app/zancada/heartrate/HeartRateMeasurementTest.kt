package app.zancada.heartrate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeartRateMeasurementTest {
    @Test
    fun `a one-byte reading is the heart rate`() {
        assertEquals(72, parseHeartRateMeasurement(bytes(0x00, 72)))
    }

    @Test
    fun `a one-byte reading above 127 is not negative`() {
        assertEquals(180, parseHeartRateMeasurement(bytes(0x00, 0xB4)))
    }

    @Test
    fun `a two-byte reading is little-endian`() {
        assertEquals(260, parseHeartRateMeasurement(bytes(0x01, 0x04, 0x01)))
    }

    @Test
    fun `a sensor that reports no skin contact gives no reading`() {
        assertNull(parseHeartRateMeasurement(bytes(0x04, 72)))
    }

    @Test
    fun `a sensor that reports skin contact gives its reading`() {
        assertEquals(72, parseHeartRateMeasurement(bytes(0x06, 72)))
    }

    @Test
    fun `energy and RR intervals after the reading are ignored`() {
        assertEquals(72, parseHeartRateMeasurement(bytes(0x18, 72, 0x10, 0x00, 0x20, 0x03)))
    }

    @Test
    fun `an empty or cut-short reading gives nothing`() {
        assertNull(parseHeartRateMeasurement(bytes()))
        assertNull(parseHeartRateMeasurement(bytes(0x00)))
        assertNull(parseHeartRateMeasurement(bytes(0x01, 0x48)))
    }

    @Test
    fun `a zero reading gives nothing`() {
        assertNull(parseHeartRateMeasurement(bytes(0x00, 0)))
    }

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }
}
