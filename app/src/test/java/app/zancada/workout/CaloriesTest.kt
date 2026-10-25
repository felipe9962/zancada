package app.zancada.workout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CaloriesTest {
    private val delta = 0.01f

    @Test
    fun `walking an hour at 5 kmh on the flat burns about 175 active kcal at 70 kg`() {
        assertEquals(175f, activeKcalPerMinute(kmh = 5f, inclinePercent = 0f, weightKg = 70)!! * 60, 0.5f)
    }

    @Test
    fun `without a weight there are no kcal`() {
        assertNull(activeKcalPerMinute(kmh = 5f, inclinePercent = 0f, weightKg = null))
    }

    @Test
    fun `running at 10 kmh uses the running equation`() {
        // 166.7 m/min × 0.2 ml/kg per metre = 33.3 ml/kg/min.
        assertEquals(11.67f, activeKcalPerMinute(kmh = 10f, inclinePercent = 0f, weightKg = 70)!!, delta)
    }

    @Test
    fun `between 6 and 8 kmh walking blends into running`() {
        assertEquals(walking(6f), activeKcalPerMinute(kmh = 6f, inclinePercent = 0f, weightKg = 70)!!, delta)
        assertEquals(6.13f, activeKcalPerMinute(kmh = 7f, inclinePercent = 0f, weightKg = 70)!!, delta)
        assertEquals(running(8f), activeKcalPerMinute(kmh = 8f, inclinePercent = 0f, weightKg = 70)!!, delta)
    }

    @Test
    fun `climbing adds the cost of going up`() {
        // 83.3 m/min × (0.1 + 1.8 × 0.10) = 23.3 ml/kg/min.
        assertEquals(8.17f, activeKcalPerMinute(kmh = 5f, inclinePercent = 10f, weightKg = 70)!!, delta)
    }

    @Test
    fun `going downhill counts as flat`() {
        assertEquals(
            activeKcalPerMinute(kmh = 5f, inclinePercent = 0f, weightKg = 70),
            activeKcalPerMinute(kmh = 5f, inclinePercent = -3f, weightKg = 70),
        )
    }

    @Test
    fun `a belt that is not moving burns nothing`() {
        assertEquals(0f, activeKcalPerMinute(kmh = 0f, inclinePercent = 5f, weightKg = 70)!!, delta)
    }

    private fun walking(kmh: Float) = kmh * 1000 / 60 * 0.1f * 70 / 1000 * 5
    private fun running(kmh: Float) = kmh * 1000 / 60 * 0.2f * 70 / 1000 * 5
}
