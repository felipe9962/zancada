package app.zancada.treadmill.fitpro

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardSessionTest {
    private val paused = Feature.WORKOUT_STATE to 5f

    @Test
    fun `open reads the board and reports it ready`() = runTest {
        val (board, session) = connect()

        assertTrue(session.open())
        assertEquals(LinkState.READY, session.state.value.link)
        assertEquals(BoardPhase.NONE, session.state.value.phase)
        assertEquals(20f, session.state.value.values[Feature.MAX_KPH])
        assertTrue(board.writes.isEmpty())
    }

    @Test
    fun `open fails when the board does not answer`() = runTest {
        val (board, session) = connect()
        board.silent = true

        assertFalse(session.open())
        assertEquals(LinkState.OFFLINE, session.state.value.link)
    }

    @Test
    fun `open pauses a belt that is already running and closes its session`() = runTest {
        val (board, session) = connect(Feature.WORKOUT_STATE to 3f, Feature.TARGET_KPH to 1.5f)

        assertTrue(session.open())
        assertEquals(paused, board.writes.first())
        assertEquals(listOf(Feature.WORKOUT_STATE to 6f, Feature.WORKOUT_STATE to 0f), board.writes.takeLast(2))
        assertEquals(BoardPhase.NONE, session.state.value.phase)
    }

    @Test
    fun `open closes a paused session left on the board without starting it`() = runTest {
        val (board, session) = connect(Feature.WORKOUT_STATE to 5f, Feature.RUNNING_TIME to 17f)

        assertTrue(session.open())
        assertEquals(listOf(Feature.WORKOUT_STATE to 6f, Feature.WORKOUT_STATE to 0f), board.writes)
    }

    @Test
    fun `open unlocks a board that powered up locked, the way iFit did`() = runTest {
        val (board, session) = connect(Feature.IDLE_SYSTEM_MODE_LOCK to 1f)

        assertTrue(session.open())
        assertEquals(listOf(Feature.IDLE_SYSTEM_MODE_LOCK to 0f), board.writes)
        assertTrue(session.run(kph = 3f, grade = 0f))
        assertEquals(BoardPhase.RUNNING, session.state.value.phase)
    }

    @Test
    fun `a board locked with the safety key out is unlocked when the run starts`() = runTest {
        val (board, session) = connect(Feature.SYSTEM_MODE to 2f, Feature.IDLE_SYSTEM_MODE_LOCK to 1f)
        assertTrue(session.open())
        assertTrue(board.writes.isEmpty())
        board.push(Feature.SYSTEM_MODE, 1f)
        runCurrent()

        assertTrue(session.run(kph = 3f, grade = 1f))
        assertEquals(
            listOf(
                Feature.IDLE_SYSTEM_MODE_LOCK to 0f, Feature.WORKOUT_STATE to 3f,
                Feature.TARGET_KPH to 3f, Feature.TARGET_GRADE to 1f,
            ),
            board.writes,
        )
    }

    @Test
    fun `ensureOpen leaves a ready board alone`() = runTest {
        val (board, session) = opened()
        board.clearSent()

        assertTrue(session.ensureOpen())
        assertTrue(board.sent.isEmpty())
    }

    @Test
    fun `ensureOpen reads the board again after a fault`() = runTest {
        val (_, session) = opened()
        session.fail("test")
        runCurrent()

        assertTrue(session.ensureOpen())
        assertNull(session.state.value.fault)
        assertEquals(LinkState.READY, session.state.value.link)
    }

    @Test
    fun `run sends running then the speed then the grade`() = runTest {
        val (board, session) = opened()

        assertTrue(session.run(kph = 3f, grade = 1f))
        assertEquals(
            listOf(Feature.WORKOUT_STATE to 3f, Feature.TARGET_KPH to 3f, Feature.TARGET_GRADE to 1f),
            board.writes,
        )
        assertEquals(BoardPhase.RUNNING, session.state.value.phase)
        assertEquals(3f, session.state.value.targetKph)
    }

    @Test
    fun `with the safety key out nothing is sent to move the belt`() = runTest {
        val (board, session) = connect(Feature.SYSTEM_MODE to SystemMode.KEY_OUT.toFloat())
        check(session.open())
        board.clearSent()

        assertFalse(session.run(kph = 3f, grade = 0f))
        assertEquals(emptyList<Pair<Int, Float>>(), board.writes)
        assertNull(session.state.value.fault)
    }

    @Test
    fun `a write with no reply in one second pauses the belt once and reports a fault`() = runTest {
        val (board, session) = opened()
        board.silent = true

        assertFalse(session.run(kph = 3f, grade = 0f))
        assertEquals(listOf(Feature.WORKOUT_STATE to 3f, paused), board.writes)
        assertEquals(1000L, currentTime)
        assertNotNull(session.state.value.fault)
    }

    @Test
    fun `an error frame pauses the belt and reports a fault`() = runTest {
        val (board, session) = opened()
        board.refuseWritesTo = Feature.TARGET_KPH

        assertFalse(session.run(kph = 3f, grade = 0f))
        assertEquals(paused, board.writes.last())
        assertNotNull(session.state.value.fault)
    }

    @Test
    fun `a controller error pauses the belt`() = runTest {
        val (board, session) = running()

        board.push(Feature.CONTROLLER_ERROR, 4f)
        runCurrent()
        assertEquals(paused, board.writes.last())
        assertNotNull(session.state.value.fault)
    }

    @Test
    fun `a system mode error pauses the belt`() = runTest {
        val (board, session) = running()

        board.push(Feature.SYSTEM_MODE, SystemMode.ERROR.toFloat())
        runCurrent()
        assertEquals(paused, board.writes.last())
        assertNotNull(session.state.value.fault)
    }

    @Test
    fun `the running time stalling for three seconds pauses the belt`() = runTest {
        val (board, session) = running()

        advanceTimeBy(2_900)
        assertNull(session.state.value.fault)
        advanceTimeBy(200)
        assertEquals(paused, board.writes.last())
        assertNotNull(session.state.value.fault)
    }

    @Test
    fun `a running time that keeps counting never trips the watchdog`() = runTest {
        val (board, session) = running()

        repeat(10) { second ->
            advanceTimeBy(1_000)
            board.push(Feature.RUNNING_TIME, second + 1f)
        }
        runCurrent()
        assertNull(session.state.value.fault)
        assertFalse(paused in board.writes)
    }

    @Test
    fun `a physical stop is reflected without sending anything`() = runTest {
        val (board, session) = running()
        board.clearSent()

        board.pressStop()
        advanceTimeBy(5_000)
        assertTrue(board.sent.isEmpty())
        assertEquals(BoardPhase.PAUSED, session.state.value.phase)
        assertNull(session.state.value.fault)
    }

    @Test
    fun `restore puts the speed and grade back on a running belt`() = runTest {
        val (board, session) = running()
        board.pressStop()
        board.pressStart()
        runCurrent()
        board.clearSent()

        assertTrue(session.restore(kph = 3.5f, grade = 1f))
        assertEquals(listOf(Feature.TARGET_KPH to 3.5f, Feature.TARGET_GRADE to 1f), board.writes)
    }

    @Test
    fun `restore sends nothing to a paused belt`() = runTest {
        val (board, session) = running()
        board.pressStop()
        runCurrent()
        board.clearSent()

        assertFalse(session.restore(kph = 3.5f, grade = 1f))
        assertTrue(board.sent.isEmpty())
    }

    @Test
    fun `pressed buttons are published and releases are not`() = runTest {
        val (board, session) = opened()
        val key = backgroundScope.async { session.keys.first() }
        runCurrent()

        board.push(Feature.KEY_COOKED, Key.SPEED_UP.toFloat())
        board.push(Feature.KEY_COOKED, 0f)
        runCurrent()
        assertEquals(Key.SPEED_UP, key.await())
    }

    @Test
    fun `speed and grade are clamped to the board's own limits`() = runTest {
        val (board, session) = running()

        session.setSpeed(25f)
        session.setGrade(-9f)
        assertEquals(listOf(Feature.TARGET_KPH to 20f, Feature.TARGET_GRADE to -3f), board.writes.takeLast(2))
    }

    @Test
    fun `limits the board reports the wrong way round clamp instead of throwing`() = runTest {
        val (board, session) = connect(
            Feature.MIN_KPH to 5f, Feature.MAX_KPH to 3f, Feature.MIN_GRADE to 2f, Feature.MAX_GRADE to -1f,
        )
        check(session.open())

        assertTrue(session.run(kph = 4f, grade = 0f))
        assertEquals(listOf(Feature.TARGET_KPH to 5f, Feature.TARGET_GRADE to 2f), board.writes.takeLast(2))
    }

    @Test
    fun `pause stops the run sequence it interrupts`() = runTest {
        val (board, session) = opened()
        val start = backgroundScope.launch { session.run(kph = 3f, grade = 2f) }
        val stop = backgroundScope.launch { session.pause() }
        start.join()
        stop.join()

        assertEquals(listOf(Feature.WORKOUT_STATE to 3f, paused), board.writes)
    }

    @Test
    fun `close goes through results to none and clears a fault`() = runTest {
        val (board, session) = running()
        board.push(Feature.CONTROLLER_ERROR, 4f)
        runCurrent()
        board.push(Feature.CONTROLLER_ERROR, 0f)
        board.clearSent()

        assertTrue(session.close())
        assertEquals(listOf(Feature.WORKOUT_STATE to 6f, Feature.WORKOUT_STATE to 0f), board.writes)
        assertNull(session.state.value.fault)
        assertEquals(0, session.state.value.runningSeconds)
    }

    @Test
    fun `commands other than pausing are refused while faulted`() = runTest {
        val (board, session) = running()
        session.fail("test")
        runCurrent()
        board.clearSent()

        assertFalse(session.setSpeed(5f))
        assertFalse(session.run(kph = 3f, grade = 0f))
        assertTrue(board.sent.isEmpty())
    }

    @Test
    fun `an event with another value does not answer a write`() = runTest {
        val (board, session) = running()
        board.eventBeforeAnswer = Feature.TARGET_KPH to 3f
        board.refuseWritesTo = Feature.TARGET_KPH

        assertFalse(session.setSpeed(3.5f))
        assertNotNull(session.state.value.fault)
        assertEquals(paused, board.writes.last())
    }

    @Test
    fun `a speed or grade the board already has is not sent again`() = runTest {
        // The board answers such a write with a bare ACK and no event, and two bare ACKs in a row
        // look like one repeated packet, so the second write would never be answered.
        val (board, session) = running()

        assertTrue(session.setSpeed(3f))
        assertTrue(session.setSpeed(3f))
        assertTrue(session.setGrade(0f))
        assertTrue(board.writes.isEmpty())
        assertNull(session.state.value.fault)
    }

    @Test
    fun `quick taps on + at the top of the incline send the top once and raise no fault`() = runTest {
        // Seen on the console on 2026-12-08 with b653861: taps queued past 12 % sent 12 again,
        // the board answered with bare ACKs, one was filtered as a repeat and the belt stopped.
        val (board, session) = running()
        assertTrue(session.setGrade(11f))

        val taps = List(3) { backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { session.setGrade(12f) } }
        joinAll(*taps.toTypedArray())

        assertEquals(listOf(Feature.TARGET_GRADE to 11f, Feature.TARGET_GRADE to 12f), board.writes)
        assertNull(session.state.value.fault)
    }

    @Test
    fun `open closes a session left in results although both writes get the same answer`() = runTest {
        val (board, session) = connect(Feature.WORKOUT_STATE to 6f)

        assertTrue(session.open())
        assertEquals(listOf(Feature.WORKOUT_STATE to 6f, Feature.WORKOUT_STATE to 0f), board.writes)
        assertNull(session.state.value.fault)
    }

    @Test
    fun `an error frame nobody asked for pauses a moving belt once`() = runTest {
        val (board, session) = running()
        board.refuseWritesTo = Feature.WORKOUT_STATE

        board.reportError(code = 2)
        runCurrent()
        assertNotNull(session.state.value.fault)
        assertEquals(listOf(paused), board.writes)
    }

    @Test
    fun `a speed change queued behind a pause is not sent`() = runTest {
        val (board, session) = running()

        val incline = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { session.setGrade(2f) }
        val speed = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { session.setSpeed(4f) }
        val stop = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { session.pause() }
        joinAll(incline, speed, stop)

        assertEquals(listOf(Feature.TARGET_GRADE to 2f, paused), board.writes)
        assertNull(session.state.value.fault)
    }

    @Test
    fun `a speed change queued behind the safety key coming out is not sent`() = runTest {
        val (board, session) = running()

        val incline = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { session.setGrade(2f) }
        val speed = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { session.setSpeed(4f) }
        board.push(Feature.SYSTEM_MODE, SystemMode.KEY_OUT.toFloat())
        joinAll(incline, speed)

        assertEquals(listOf(Feature.TARGET_GRADE to 2f), board.writes)
        assertNull(session.state.value.fault)
    }

    @Test
    fun `a physical stop right after running keeps the speed and grade from being sent`() = runTest {
        val (board, session) = opened()
        board.afterWrite = { feature, value ->
            if (feature == Feature.WORKOUT_STATE && value == 3f) board.pressStop()
        }

        assertFalse(session.run(kph = 3f, grade = 1f))
        assertEquals(listOf(Feature.WORKOUT_STATE to 3f), board.writes)
        assertEquals(BoardPhase.PAUSED, session.state.value.phase)
        assertNull(session.state.value.fault)
    }

    @Test
    fun `a pause that comes before running is sent keeps the belt still`() = runTest {
        val (board, session) = connect(Feature.SYSTEM_MODE to 2f, Feature.IDLE_SYSTEM_MODE_LOCK to 1f)
        assertTrue(session.open())
        board.push(Feature.SYSTEM_MODE, 1f)
        runCurrent()

        // The unlock is still on its way when the pause comes, so the pause goes before RUNNING.
        val start = backgroundScope.async(start = CoroutineStart.UNDISPATCHED) { session.run(kph = 3f, grade = 1f) }
        val pause = backgroundScope.async(start = CoroutineStart.UNDISPATCHED) { session.pause() }

        assertFalse(start.await())
        assertTrue(pause.await())
        // Nothing ran, so no PAUSED goes out either: a board at rest refuses it.
        assertEquals(listOf(Feature.IDLE_SYSTEM_MODE_LOCK to 0f), board.writes)
        assertNull(session.state.value.fault)
    }

    @Test
    fun `a pause after reopening a board found at rest is not sent`() = runTest {
        val (board, session) = opened()
        assertTrue(session.run(kph = 3f, grade = 0f))
        // Power-cycled: the board comes back at rest, so the RUNNING sent before no longer counts.
        board.push(Feature.WORKOUT_STATE, BoardPhase.NONE.code.toFloat())
        runCurrent()
        assertTrue(session.open())
        board.clearSent()

        assertTrue(session.pause())
        assertEquals(emptyList<Pair<Int, Float>>(), board.writes)
        assertNull(session.state.value.fault)
    }

    @Test
    fun `a pause right after running is sent although the board has not reported it runs`() = runTest {
        val (board, session) = opened()
        board.slowToReport = Feature.WORKOUT_STATE

        assertTrue(session.run(kph = 3f, grade = 0f))
        assertTrue(session.pause())
        assertEquals(paused, board.writes.last())
    }

    @Test
    fun `a pause after the physical STOP is not sent`() = runTest {
        val (board, session) = running()
        // The board reported it ran, then paused itself: nothing the app sent is still on its way.
        board.pressStop()
        runCurrent()
        board.clearSent()

        assertTrue(session.pause())
        assertEquals(emptyList<Pair<Int, Float>>(), board.writes)
        assertNull(session.state.value.fault)
    }

    @Test
    fun `a belt that resumes while faulted is paused again`() = runTest {
        val (board, session) = running()
        // The board takes the pause, then refuses to close the session.
        board.afterWrite = { feature, value ->
            if (feature == Feature.WORKOUT_STATE && value == 5f) board.refuseWritesTo = Feature.WORKOUT_STATE
        }
        assertFalse(session.close())
        board.afterWrite = null
        board.refuseWritesTo = null
        board.clearSent()

        board.pressStart()
        runCurrent()
        assertEquals(listOf(paused), board.writes)
        assertEquals(BoardPhase.PAUSED, session.state.value.phase)
    }

    @Test
    fun `open fails when a belt left moving will not pause`() = runTest {
        val (board, session) = connect(Feature.WORKOUT_STATE to 3f, Feature.TARGET_KPH to 1.5f)
        board.refuseWritesTo = Feature.WORKOUT_STATE

        assertFalse(session.open())
        assertNotNull(session.state.value.fault)
    }

    private fun TestScope.connect(vararg initial: Pair<Int, Float>): Pair<FakeBoard, BoardSession> {
        val board = FakeBoard(initial.toMap())
        val session = BoardSession(board, backgroundScope)
        board.session = session
        return board to session
    }

    private suspend fun TestScope.opened(): Pair<FakeBoard, BoardSession> =
        connect().also { (_, session) -> check(session.open()) }

    private suspend fun TestScope.running(): Pair<FakeBoard, BoardSession> =
        opened().also { (board, session) ->
            check(session.run(kph = 3f, grade = 0f))
            board.clearSent()
        }
}
