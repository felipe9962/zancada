package app.zancada.treadmill

import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SimulatedTreadmillTest {
    @Test
    fun `start runs at 2 kmh first and reaches the target after the ramp`() = runTest {
        val treadmill = SimulatedTreadmill(backgroundScope)
        treadmill.start(kmh = 3f, incline = 0f)
        assertEquals(2.0f, treadmill.state.value.kmh)

        advanceTimeBy(400)
        assertEquals(3.0f, treadmill.state.value.kmh)
        assertEquals(Phase.RUNNING, treadmill.state.value.phase)
    }

    @Test
    fun `running counts seconds and meters every tick`() = runTest {
        val treadmill = SimulatedTreadmill(backgroundScope)
        treadmill.start(kmh = 3.6f, incline = 0f)
        advanceTimeBy(10_050)

        assertEquals(10, treadmill.state.value.seconds)
        assertEquals(10f, treadmill.state.value.meters, 0.01f)
    }

    @Test
    fun `incline moves half a point per tick`() = runTest {
        val treadmill = SimulatedTreadmill(backgroundScope)
        treadmill.start(kmh = 3f, incline = 0f)
        treadmill.setIncline(1f)

        advanceTimeBy(1_050)
        assertEquals(0.5f, treadmill.state.value.incline)
        advanceTimeBy(1_000)
        assertEquals(1f, treadmill.state.value.incline)
    }

    @Test
    fun `the board stop button pauses and freezes the clock`() = runTest {
        val treadmill = SimulatedTreadmill(backgroundScope)
        treadmill.start(kmh = 3f, incline = 0f)
        advanceTimeBy(3_050)
        treadmill.pressStop()
        advanceTimeBy(5_000)

        assertEquals(Phase.PAUSED, treadmill.state.value.phase)
        assertEquals(3, treadmill.state.value.seconds)
        assertEquals(0f, treadmill.state.value.kmh)
    }

    @Test
    fun `pausing during the start ramp never speeds the belt up again`() = runTest {
        val treadmill = SimulatedTreadmill(backgroundScope)
        treadmill.start(kmh = 8f, incline = 0f)
        advanceTimeBy(100)
        treadmill.pause()
        advanceTimeBy(1_000)

        assertEquals(Phase.PAUSED, treadmill.state.value.phase)
        assertEquals(0f, treadmill.state.value.kmh)
    }

    @Test
    fun `finish resets the session`() = runTest {
        val treadmill = SimulatedTreadmill(backgroundScope)
        treadmill.start(kmh = 3f, incline = 0f)
        advanceTimeBy(2_050)
        treadmill.pause()
        treadmill.finish()

        assertEquals(TreadmillState(), treadmill.state.value)
    }

    @Test
    fun `targets are clamped to the board limits`() = runTest {
        val treadmill = SimulatedTreadmill(backgroundScope)
        treadmill.start(kmh = 30f, incline = 20f)
        advanceTimeBy(400)

        assertEquals(20f, treadmill.state.value.kmh)
    }

    @Test
    fun `commands that do not fit the phase are ignored`() = runTest {
        val treadmill = SimulatedTreadmill(backgroundScope)
        treadmill.setKmh(8f)

        assertEquals(Phase.IDLE, treadmill.state.value.phase)
        assertEquals(0f, treadmill.state.value.kmh)
    }

    @Test
    fun `guide mode jumps straight to the targets`() = runTest {
        val treadmill = GuideTreadmill(backgroundScope)
        treadmill.start(kmh = 8f, incline = 6f)

        assertEquals(8f, treadmill.state.value.kmh)
        assertEquals(6f, treadmill.state.value.incline)
        assertEquals(TreadmillKind.GUIDE, treadmill.kind)
    }
}
