package app.zancada.heartrate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MonitorToConnectTest {
    private val wanted = MonitorDevice(name = "HeartCast", address = "AA:AA:AA:AA:AA:01")
    private val sameName = NearbyMonitor(MonitorDevice("HeartCast", "BB:BB:BB:BB:BB:02"), rssi = -50)

    @Test
    fun `the remembered address connects at once`() {
        val own = NearbyMonitor(wanted, rssi = -70)

        assertEquals(own, monitorToConnect(wanted, listOf(sameName, own), searchingForMs = 0))
    }

    @Test
    fun `a name alone waits in case the remembered address shows up`() {
        assertNull(monitorToConnect(wanted, listOf(sameName), searchingForMs = NAME_SEARCH_WINDOW_MS - 1))
    }

    @Test
    fun `a name alone connects once the wait is over`() {
        assertEquals(sameName, monitorToConnect(wanted, listOf(sameName), searchingForMs = NAME_SEARCH_WINDOW_MS))
    }
}
