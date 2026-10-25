package app.zancada.heartrate

import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimulatedHeartRateMonitorTest {
    @Test
    fun `a scan finds the simulated strap and stopping it clears the list`() = runTest {
        val monitor = SimulatedHeartRateMonitor(backgroundScope)

        monitor.startScan()
        runCurrent()
        assertEquals(listOf(SimulatedHeartRateMonitor.STRAP), monitor.nearby.value.map { it.device })

        monitor.stopScan()
        assertTrue(monitor.nearby.value.isEmpty())
    }

    @Test
    fun `following the strap connects and reads a pulse every second`() = runTest {
        val monitor = SimulatedHeartRateMonitor(backgroundScope)

        monitor.follow(SimulatedHeartRateMonitor.STRAP)
        runCurrent()
        assertEquals(MonitorStatus.Searching(SimulatedHeartRateMonitor.STRAP), monitor.status.value)

        advanceTimeBy(2_001)
        assertEquals(MonitorStatus.Connected(SimulatedHeartRateMonitor.STRAP), monitor.status.value)
        assertNotNull(monitor.bpm.value)
    }

    @Test
    fun `releasing the strap drops the pulse`() = runTest {
        val monitor = SimulatedHeartRateMonitor(backgroundScope)
        monitor.follow(SimulatedHeartRateMonitor.STRAP)
        advanceTimeBy(2_001)

        monitor.release()
        runCurrent()
        assertEquals(MonitorStatus.None, monitor.status.value)
        assertNull(monitor.bpm.value)
        advanceTimeBy(5_000)
        assertNull(monitor.bpm.value)
    }
}
