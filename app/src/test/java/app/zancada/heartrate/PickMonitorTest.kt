package app.zancada.heartrate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PickMonitorTest {
    private val wanted = MonitorDevice(name = "HeartCast", address = "AA:AA:AA:AA:AA:01")

    @Test
    fun `the remembered address wins over a stronger device with the same name`() {
        val ownWatch = NearbyMonitor(wanted, rssi = -80)
        val otherWatch = NearbyMonitor(MonitorDevice("HeartCast", "BB:BB:BB:BB:BB:02"), rssi = -40)

        assertEquals(ownWatch, pickMonitor(wanted, listOf(otherWatch, ownWatch)))
    }

    @Test
    fun `a new address with the remembered name picks the strongest signal`() {
        val near = NearbyMonitor(MonitorDevice("HeartCast", "CC:CC:CC:CC:CC:03"), rssi = -45)
        val far = NearbyMonitor(MonitorDevice("HeartCast", "DD:DD:DD:DD:DD:04"), rssi = -85)
        val strap = NearbyMonitor(MonitorDevice("Polar H10 1A2B3C4D", "EE:EE:EE:EE:EE:05"), rssi = -30)

        assertEquals(near, pickMonitor(wanted, listOf(far, strap, near)))
    }

    @Test
    fun `nothing with the address or the name is no pick`() {
        val strap = NearbyMonitor(MonitorDevice("Polar H10 1A2B3C4D", "EE:EE:EE:EE:EE:05"), rssi = -30)

        assertNull(pickMonitor(wanted, listOf(strap)))
    }
}
