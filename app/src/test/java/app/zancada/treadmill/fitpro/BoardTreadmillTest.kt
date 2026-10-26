package app.zancada.treadmill.fitpro

import app.zancada.treadmill.Button
import app.zancada.treadmill.Limits
import app.zancada.treadmill.Phase
import app.zancada.treadmill.TreadmillKind
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardTreadmillTest {
    private val paused = Feature.WORKOUT_STATE to 5f

    @Test
    fun `the limits are the board's own`() = runTest {
        val (_, treadmill) = treadmill()

        assertEquals(TreadmillKind.REAL, treadmill.kind)
        assertEquals(Limits(minKmh = 1.5f, maxKmh = 20f, minIncline = -3f, maxIncline = 12f), treadmill.limits)
    }

    @Test
    fun `limits the board reports the wrong way round still clamp`() = runTest {
        val (_, treadmill, _) = treadmillWithSession(
            Feature.MIN_KPH to 5f, Feature.MAX_KPH to 3f, Feature.MIN_GRADE to 2f, Feature.MAX_GRADE to -1f,
        )

        assertEquals(5f, treadmill.limits.clampKmh(4f))
        assertEquals(2f, treadmill.limits.clampIncline(0f))
    }

    @Test
    fun `starting runs the belt and the state follows the board`() = runTest {
        val (board, treadmill) = treadmill()

        treadmill.start(kmh = 3f, incline = 1f)
        board.push(Feature.RUNNING_TIME, 5f)
        board.push(Feature.RUNNING_DISTANCE, 4.2f)
        runCurrent()

        val state = treadmill.state.value
        assertEquals(Phase.RUNNING, state.phase)
        assertEquals(3f, state.kmh)
        assertEquals(1f, state.incline)
        assertEquals(5, state.seconds)
        assertEquals(4.2f, state.meters)
    }

    @Test
    fun `the physical STOP shows as a pause`() = runTest {
        val (board, treadmill) = treadmill()
        treadmill.start(kmh = 3f, incline = 0f)

        board.pressStop()
        runCurrent()
        assertEquals(Phase.PAUSED, treadmill.state.value.phase)
        assertEquals(0f, treadmill.state.value.kmh)
    }

    @Test
    fun `the physical START resumes at the workout's speed and incline, not the board's own`() = runTest {
        val (board, treadmill) = treadmill()
        treadmill.start(kmh = 3.5f, incline = 1f)
        board.pressStop()
        runCurrent()
        board.clearSent()

        board.pressStart()
        runCurrent()
        assertEquals(Phase.RUNNING, treadmill.state.value.phase)
        assertEquals(3.5f, treadmill.state.value.kmh)
        assertEquals(1f, treadmill.state.value.incline)
        // The board kept the incline, so only the speed goes back.
        assertEquals(listOf(Feature.TARGET_KPH to 3.5f), board.writes)
    }

    @Test
    fun `the physical START resumes at the last speed and incline set during the workout`() = runTest {
        val (board, treadmill) = treadmill()
        treadmill.start(kmh = 3f, incline = 0f)
        treadmill.setKmh(4.5f)
        treadmill.setIncline(2f)
        board.pressStop()
        runCurrent()

        board.pressStart()
        runCurrent()
        assertEquals(4.5f, treadmill.state.value.kmh)
        assertEquals(2f, treadmill.state.value.incline)
        assertEquals(Feature.TARGET_KPH to 4.5f, board.writes.last())
    }

    @Test
    fun `a run the app sends itself is not sent twice`() = runTest {
        val (board, treadmill) = treadmill()
        treadmill.start(kmh = 3f, incline = 1f)
        board.pressStop()
        runCurrent()
        board.clearSent()

        treadmill.resume(kmh = 3f, incline = 1f)
        runCurrent()
        // The incline the board kept is not sent again either.
        assertEquals(listOf(Feature.WORKOUT_STATE to 3f, Feature.TARGET_KPH to 3f), board.writes)
    }

    @Test
    fun `ready to start counts as a pause once the workout began`() = runTest {
        val (board, treadmill) = treadmill()
        board.push(Feature.WORKOUT_STATE, BoardPhase.READY_TO_START.code.toFloat())
        runCurrent()
        assertEquals(Phase.IDLE, treadmill.state.value.phase)

        treadmill.start(kmh = 3f, incline = 0f)
        board.push(Feature.WORKOUT_STATE, BoardPhase.READY_TO_START.code.toFloat())
        runCurrent()
        assertEquals(Phase.PAUSED, treadmill.state.value.phase)
    }

    @Test
    fun `a workout started with the safety key out waits for it, paused`() = runTest {
        val (board, treadmill) = treadmillWithSession(Feature.SYSTEM_MODE to SystemMode.KEY_OUT.toFloat())

        treadmill.start(kmh = 3f, incline = 0f)
        treadmill.resume(kmh = 3f, incline = 0f)
        runCurrent()
        assertEquals(Phase.PAUSED, treadmill.state.value.phase)
        assertTrue(treadmill.state.value.keyOut)
        assertEquals(emptyList<Pair<Int, Float>>(), board.writes)

        board.push(Feature.SYSTEM_MODE, SystemMode.IDLE.toFloat())
        runCurrent()
        assertFalse(treadmill.state.value.keyOut)
        treadmill.resume(kmh = 3f, incline = 0f)
        runCurrent()
        assertEquals(Phase.RUNNING, treadmill.state.value.phase)
    }

    @Test
    fun `the safety key pulled while the belt starts holds the workout, paused`() = runTest {
        // Opened with the key out, so the idle lock is still on and the start lifts it.
        val (board, treadmill) = treadmillWithSession(
            Feature.SYSTEM_MODE to SystemMode.KEY_OUT.toFloat(),
            Feature.IDLE_SYSTEM_MODE_LOCK to 1f,
        )
        board.push(Feature.SYSTEM_MODE, SystemMode.IDLE.toFloat())
        runCurrent()
        // The key comes out again once the board is unlocked, before the run goes out.
        board.afterWrite = { feature, _ ->
            if (feature == Feature.IDLE_SYSTEM_MODE_LOCK) board.push(Feature.SYSTEM_MODE, SystemMode.KEY_OUT.toFloat())
        }

        treadmill.start(kmh = 3f, incline = 0f)
        runCurrent()
        assertEquals(listOf(Feature.IDLE_SYSTEM_MODE_LOCK to 0f), board.writes)
        assertEquals(Phase.PAUSED, treadmill.state.value.phase)
        assertTrue(treadmill.state.value.keyOut)

        board.push(Feature.SYSTEM_MODE, SystemMode.IDLE.toFloat())
        runCurrent()
        treadmill.resume(kmh = 3f, incline = 0f)
        runCurrent()
        assertEquals(Phase.RUNNING, treadmill.state.value.phase)
    }

    @Test
    fun `a fault shows as an error with its reason`() = runTest {
        val (board, treadmill) = treadmill()
        treadmill.start(kmh = 3f, incline = 0f)

        board.push(Feature.CONTROLLER_ERROR, 4f)
        runCurrent()
        assertEquals(Phase.ERROR, treadmill.state.value.phase)
        assertNotNull(treadmill.state.value.error)
    }

    @Test
    fun `a board that never answered is an error`() = runTest {
        val board = FakeBoard().apply { silent = true }
        val session = BoardSession(board, backgroundScope).also { board.session = it }
        session.open()
        val treadmill = BoardTreadmill(session, backgroundScope)
        runCurrent()

        assertEquals(Phase.ERROR, treadmill.state.value.phase)
    }

    @Test
    fun `pausing is sent even after a fault`() = runTest {
        val (board, treadmill) = treadmill()
        treadmill.start(kmh = 3f, incline = 0f)
        board.push(Feature.CONTROLLER_ERROR, 4f)
        runCurrent()
        board.clearSent()

        treadmill.pause()
        assertEquals(listOf(paused), board.writes)
    }

    @Test
    fun `finishing closes the board's session and resets the counters`() = runTest {
        val (board, treadmill) = treadmill()
        treadmill.start(kmh = 3f, incline = 0f)
        board.push(Feature.RUNNING_TIME, 30f)
        runCurrent()

        treadmill.finish()
        runCurrent()
        assertEquals(listOf(Feature.WORKOUT_STATE to 6f, Feature.WORKOUT_STATE to 0f), board.writes.takeLast(2))
        assertEquals(Phase.IDLE, treadmill.state.value.phase)
        assertEquals(0, treadmill.state.value.seconds)
    }

    @Test
    fun `a pause before the board runs keeps it still, reads as paused and resumes`() = runTest {
        val (board, treadmill, session) = treadmillWithSession(
            Feature.SYSTEM_MODE to 2f,
            Feature.IDLE_SYSTEM_MODE_LOCK to 1f,
        )
        board.push(Feature.SYSTEM_MODE, 1f)
        runCurrent()

        // The unlock is still on its way when the pause comes.
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { treadmill.start(kmh = 3f, incline = 0f) }
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { treadmill.pause() }
        runCurrent()
        assertEquals(listOf(Feature.IDLE_SYSTEM_MODE_LOCK to 0f), board.writes)
        assertEquals(Phase.PAUSED, treadmill.state.value.phase)
        assertNull(session.state.value.fault)

        treadmill.resume(kmh = 3f, incline = 0f)
        runCurrent()
        assertEquals(Phase.RUNNING, treadmill.state.value.phase)
        assertEquals(3f, treadmill.state.value.kmh)
    }

    @Test
    fun `a pause while the board reopens keeps the belt still`() = runTest {
        val (board, treadmill, session) = treadmillWithSession()
        session.fail("test")
        runCurrent()
        board.clearSent()

        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { treadmill.start(kmh = 3f, incline = 0f) }
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { treadmill.pause() }
        runCurrent()
        assertTrue((Feature.WORKOUT_STATE to 3f) !in board.writes)
        assertEquals(Phase.PAUSED, treadmill.state.value.phase)
    }

    @Test
    fun `a start called off with its run already sent is still paused`() = runTest {
        val (board, treadmill, session) = treadmillWithSession()
        board.silent = true

        // The screen goes away while the board has not answered the run yet.
        val start = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { treadmill.start(kmh = 3f, incline = 0f) }
        runCurrent()
        assertTrue((Feature.WORKOUT_STATE to 3f) in board.writes)
        start.cancel()
        runCurrent()
        board.silent = false
        board.clearSent()

        treadmill.pause()
        treadmill.finish()
        assertEquals(paused, board.writes.firstOrNull())
        assertNull(session.state.value.fault)
    }

    @Test
    fun `a new workout reopens a board left with a fault`() = runTest {
        val (_, treadmill, session) = treadmillWithSession()
        session.fail("test")
        runCurrent()

        treadmill.start(kmh = 3f, incline = 0f)
        runCurrent()
        assertEquals(Phase.RUNNING, treadmill.state.value.phase)
    }

    @Test
    fun `the console's buttons arrive as buttons, but STOP and the fan stay with the board`() = runTest {
        val (board, treadmill) = treadmill()
        val pressed = backgroundScope.async { treadmill.buttons.first() }
        runCurrent()

        board.push(Feature.KEY_COOKED, Key.STOP.toFloat())
        board.push(Feature.KEY_COOKED, Key.FAN_DOWN.toFloat())
        board.push(Feature.KEY_COOKED, Key.SPEED_UP.toFloat())
        runCurrent()
        assertTrue(pressed.isCompleted)
        assertEquals(Button.SPEED_UP, pressed.await())
    }

    private suspend fun TestScope.treadmill(): Pair<FakeBoard, BoardTreadmill> =
        treadmillWithSession().let { (board, treadmill) -> board to treadmill }

    private suspend fun TestScope.treadmillWithSession(
        vararg initial: Pair<Int, Float>,
    ): Triple<FakeBoard, BoardTreadmill, BoardSession> {
        val board = FakeBoard(initial.toMap())
        val session = BoardSession(board, backgroundScope).also { board.session = it }
        check(session.open())
        return Triple(board, BoardTreadmill(session, backgroundScope), session)
    }
}
