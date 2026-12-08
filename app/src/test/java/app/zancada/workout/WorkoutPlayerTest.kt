package app.zancada.workout

import app.zancada.programs.Caps
import app.zancada.programs.Program
import app.zancada.programs.Segment
import app.zancada.treadmill.Button
import app.zancada.treadmill.GuideTreadmill
import app.zancada.treadmill.Phase
import app.zancada.treadmill.SimulatedTreadmill
import app.zancada.treadmill.Treadmill
import app.zancada.treadmill.fitpro.BoardPhase
import app.zancada.treadmill.fitpro.BoardSession
import app.zancada.treadmill.fitpro.BoardTreadmill
import app.zancada.treadmill.fitpro.FakeBoard
import app.zancada.treadmill.fitpro.Feature
import app.zancada.treadmill.fitpro.SystemMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class WorkoutPlayerTest {
    private val twoSegments = listOf(Segment(10, 4f, 0f), Segment(10, 6f, 2f))
    private val clock = Clock.fixed(Instant.parse("2026-10-25T17:00:00Z"), ZoneOffset.UTC)

    private fun TestScope.player(
        segments: List<Segment>?,
        guest: Boolean = false,
        weightKg: Int? = null,
        bpm: StateFlow<Int?> = MutableStateFlow(null),
    ) = playerOn(SimulatedTreadmill(backgroundScope), segments, guest, weightKg, bpm)

    private fun <T : Treadmill> TestScope.playerOn(
        treadmill: T,
        segments: List<Segment>?,
        guest: Boolean = false,
        weightKg: Int? = null,
        bpm: StateFlow<Int?> = MutableStateFlow(null),
    ): Pair<T, WorkoutPlayer> {
        val program = segments?.let { Program("test", it) }
        val caps = Caps.forProfile(treadmill.limits, profileMaxKmh = null, guest = guest)
        return treadmill to WorkoutPlayer(treadmill, program, caps, clock, backgroundScope, weightKg, bpm)
    }

    /** A quick start on the real belt's code, driving [board] through an open session. */
    private suspend fun TestScope.playerOnBoard(board: FakeBoard): Pair<BoardTreadmill, WorkoutPlayer> {
        val session = BoardSession(board, backgroundScope).also { board.session = it }
        check(session.open())
        return playerOn(BoardTreadmill(session, backgroundScope), null)
    }

    @Test
    fun `quick start walks at 3 kmh on the flat`() = runTest {
        val (treadmill, player) = player(null)
        player.begin()
        advanceTimeBy(400)

        assertEquals(3f, treadmill.state.value.kmh)
        assertEquals(0f, treadmill.state.value.incline)
    }

    @Test
    fun `a notice comes five seconds before the next segment`() = runTest {
        val (treadmill, player) = player(twoSegments)
        player.begin()

        advanceTimeBy(4_050)
        assertNull(player.state.value.notice)
        advanceTimeBy(1_000)
        assertEquals(Notice(kmh = 6f, incline = 2f, inSeconds = 5), player.state.value.notice)
        advanceTimeBy(5_000)
        assertEquals(1, player.state.value.segment)
        assertEquals(6f, treadmill.state.value.kmh)
    }

    @Test
    fun `adjusting the pace carries into the next segment`() = runTest {
        val (treadmill, player) = player(twoSegments)
        player.begin()
        advanceTimeBy(3_050)
        player.adjustKmh(+0.5f)

        assertEquals(4.5f, treadmill.state.value.kmh)
        advanceTimeBy(7_000)
        assertEquals(6.5f, treadmill.state.value.kmh)
    }

    @Test
    fun `a chosen speed is sent as is and carries into the next segment`() = runTest {
        val (treadmill, player) = player(twoSegments)
        player.begin()
        advanceTimeBy(3_050)
        player.setKmh(5f)

        assertEquals(5f, treadmill.state.value.kmh)
        advanceTimeBy(7_000)
        assertEquals(7f, treadmill.state.value.kmh)
    }

    @Test
    fun `a chosen incline is sent as is and carries into the next segment`() = runTest {
        val (treadmill, player) = playerOn(SimulatedTreadmill(backgroundScope, realistic = false), twoSegments)
        player.begin()
        advanceTimeBy(3_050)
        player.setIncline(3f)
        runCurrent()

        assertEquals(3f, treadmill.state.value.incline)
        advanceTimeBy(7_000)
        assertEquals(5f, treadmill.state.value.incline)
    }

    @Test
    fun `the chosen settings show at once, before the belt gets there`() = runTest {
        val (_, player) = player(null)
        player.begin()
        advanceTimeBy(400)
        assertEquals(3f, player.state.value.kmhTarget)
        assertEquals(0f, player.state.value.inclineTarget)

        player.setKmh(6f)
        player.setIncline(7f)

        assertEquals(6f, player.state.value.kmhTarget)
        assertEquals(7f, player.state.value.inclineTarget)
    }

    @Test
    fun `a chosen speed past the cap is held to it`() = runTest {
        val (treadmill, player) = player(null, guest = true)
        player.begin()
        advanceTimeBy(400)
        player.setKmh(14f)
        advanceTimeBy(400)

        assertEquals(10f, treadmill.state.value.kmh)
        assertEquals(10f, player.state.value.kmhTarget)
        assertEquals(10f, player.caps.maxKmh)
    }

    @Test
    fun `a guest is held to the guest cap`() = runTest {
        val (treadmill, player) = player(listOf(Segment(60, 12f, 0f)), guest = true)
        player.begin()
        advanceTimeBy(400)

        assertEquals(10f, treadmill.state.value.kmh)
    }

    @Test
    fun `the physical STOP freezes the program`() = runTest {
        val (treadmill, player) = player(twoSegments)
        player.begin()
        advanceTimeBy(3_050)
        treadmill.pressStop()
        advanceTimeBy(5_000)

        assertEquals(PauseReason.BOARD, player.state.value.pause)
        assertEquals(17, player.state.value.totalRemainingS)
    }

    @Test
    fun `pausing by hand is not mistaken for the board`() = runTest {
        val (treadmill, player) = player(twoSegments)
        player.begin()
        advanceTimeBy(3_050)
        player.pause()
        runCurrent()
        assertEquals(PauseReason.USER, player.state.value.pause)

        player.resume()
        advanceTimeBy(400)
        assertEquals(Phase.RUNNING, treadmill.state.value.phase)
        assertEquals(4f, treadmill.state.value.kmh)
        assertNull(player.state.value.pause)
    }

    @Test
    fun `three hours of running pauses for good`() = runTest {
        val (treadmill, player) = player(null)
        player.begin()
        advanceTimeBy(10_800_050)

        assertEquals(Phase.PAUSED, treadmill.state.value.phase)
        assertEquals(PauseReason.TIME_LIMIT, player.state.value.pause)
        player.resume()
        assertEquals(Phase.PAUSED, treadmill.state.value.phase)
    }

    @Test
    fun `the time limit holds through the safety key coming out and back`() = runTest {
        val board = FakeBoard()
        val (_, player) = playerOnBoard(board)
        player.begin()
        runCurrent()

        board.push(Feature.RUNNING_TIME, WorkoutPlayer.TIME_LIMIT_SECONDS.toFloat())
        runCurrent()
        // The board keeps reporting while paused.
        board.push(Feature.RUNNING_DISTANCE, 1f)
        runCurrent()
        assertEquals(PauseReason.TIME_LIMIT, player.state.value.pause)

        board.push(Feature.SYSTEM_MODE, SystemMode.KEY_OUT.toFloat())
        runCurrent()
        board.push(Feature.SYSTEM_MODE, SystemMode.IDLE.toFloat())
        runCurrent()
        assertEquals(PauseReason.TIME_LIMIT, player.state.value.pause)
        board.clearSent()
        player.resume()
        runCurrent()
        assertEquals(emptyList<Pair<Int, Float>>(), board.writes)
    }

    @Test
    fun `a pause by hand stays the user's while the board keeps reporting`() = runTest {
        val board = FakeBoard()
        val (_, player) = playerOnBoard(board)
        player.begin()
        runCurrent()

        player.pause()
        runCurrent()
        board.push(Feature.RUNNING_DISTANCE, 1f)
        runCurrent()
        assertEquals(PauseReason.USER, player.state.value.pause)
    }

    @Test
    fun `the program ends on its own and returns the belt to idle`() = runTest {
        val (treadmill, player) = player(twoSegments)
        player.begin()
        advanceTimeBy(20_100)

        val summary = player.state.value.summary!!
        assertEquals(20, summary.seconds)
        assertEquals(Phase.IDLE, treadmill.state.value.phase)
        assertEquals(true, summary.estimated)
    }

    @Test
    fun `metrics follow the belt`() = runTest {
        val (_, player) = player(listOf(Segment(10, 3.6f, 10f)))
        player.begin()
        advanceTimeBy(10_100)

        val summary = player.state.value.summary!!
        assertEquals(10f, summary.meters, 0.05f)
        assertEquals(3.6f, summary.averageKmh, 0.01f)
        assertEquals(listOf(5, 10), summary.samples.map { it.second })
        assertTrue(summary.ascentM > 0f)
    }

    @Test
    fun `kcal add up second by second with a weight`() = runTest {
        // 4.8 km/h on the flat is 8 ml/kg/min: 3 kcal a minute for 75 kg.
        val (_, player) = player(listOf(Segment(60, 4.8f, 0f)), weightKg = 75)
        player.begin()
        advanceTimeBy(30_100)
        assertEquals(1.5f, player.state.value.kcal!!, 0.01f)

        advanceTimeBy(30_000)
        assertEquals(3, player.state.value.summary!!.kcal)
    }

    @Test
    fun `without a weight there are no kcal`() = runTest {
        val (_, player) = player(listOf(Segment(10, 4.8f, 0f)))
        player.begin()
        advanceTimeBy(5_100)
        assertNull(player.state.value.kcal)

        advanceTimeBy(5_000)
        assertNull(player.state.value.summary!!.kcal)
    }

    @Test
    fun `the pulse average leaves out the seconds without a reading`() = runTest {
        val bpm = MutableStateFlow<Int?>(100)
        val (_, player) = player(listOf(Segment(30, 4f, 0f)), bpm = bpm)
        player.begin()
        advanceTimeBy(10_100)
        bpm.value = null
        advanceTimeBy(10_000)
        bpm.value = 130
        advanceTimeBy(10_000)

        val summary = player.state.value.summary!!
        assertEquals(115, summary.averageBpm)
        assertEquals(130, summary.maxBpm)
        assertEquals(listOf(100, 100, null, null, 130, 130), summary.samples.map { it.bpm })
    }

    @Test
    fun `without a monitor there is no pulse`() = runTest {
        val (_, player) = player(listOf(Segment(10, 4f, 0f)))
        player.begin()
        advanceTimeBy(10_100)

        val summary = player.state.value.summary!!
        assertNull(summary.averageBpm)
        assertNull(summary.maxBpm)
        assertEquals(listOf(null, null), summary.samples.map { it.bpm })
    }

    @Test
    fun `a pulse read while paused does not count`() = runTest {
        val bpm = MutableStateFlow<Int?>(90)
        val (treadmill, player) = player(listOf(Segment(20, 4f, 0f)), bpm = bpm)
        player.begin()
        advanceTimeBy(10_100)
        player.pause()
        bpm.value = 180
        advanceTimeBy(5_000)
        bpm.value = 90
        player.resume()
        advanceTimeBy(10_100)

        assertEquals(Phase.IDLE, treadmill.state.value.phase)
        assertEquals(90, player.state.value.summary!!.maxBpm)
    }

    @Test
    fun `guide mode counts the ascent from the set incline`() = runTest {
        val (_, player) = playerOn(GuideTreadmill(backgroundScope), listOf(Segment(10, 3.6f, 10f)))
        player.begin()
        advanceTimeBy(10_100)

        assertEquals(1f, player.state.value.summary!!.ascentM, 0.05f)
    }

    @Test
    fun `a board error closes the workout with its message`() = runTest {
        val (treadmill, player) = player(twoSegments)
        player.begin()
        advanceTimeBy(2_050)
        treadmill.forceError("no reply")
        runCurrent()

        assertEquals("no reply", player.state.value.summary?.error)
    }

    @Test
    fun `the console's speed buttons move the pace`() = runTest {
        val (treadmill, player) = player(null)
        player.begin()
        advanceTimeBy(400)

        treadmill.press(Button.SPEED_UP)
        runCurrent()
        assertEquals(3.5f, treadmill.state.value.kmh)
        treadmill.press(Button.SPEED_DOWN)
        treadmill.press(Button.SPEED_DOWN)
        runCurrent()
        assertEquals(2.5f, treadmill.state.value.kmh)
    }

    @Test
    fun `the console's incline buttons move the incline`() = runTest {
        val (treadmill, player) = playerOn(SimulatedTreadmill(backgroundScope, realistic = false), null)
        player.begin()
        runCurrent()

        treadmill.press(Button.INCLINE_UP)
        runCurrent()
        assertEquals(1f, treadmill.state.value.incline)
    }

    @Test
    fun `the console's START resumes a workout the board paused`() = runTest {
        val (treadmill, player) = player(null)
        player.begin()
        advanceTimeBy(2_050)
        treadmill.pressStop()
        runCurrent()

        treadmill.press(Button.START)
        advanceTimeBy(400)
        assertEquals(Phase.RUNNING, treadmill.state.value.phase)
    }

    @Test
    fun `STOP while the console's belt is starting pauses it`() = runTest {
        val board = FakeBoard()
        val (treadmill, player) = playerOnBoard(board)
        runCurrent()

        // RUNNING is on its way to the board when STOP is tapped.
        player.begin()
        player.pause()
        runCurrent()
        assertEquals(Phase.PAUSED, treadmill.state.value.phase)
        assertEquals(PauseReason.USER, player.state.value.pause)
        assertEquals(listOf(3f, 5f), board.writes.filter { it.first == Feature.WORKOUT_STATE }.map { it.second })
        assertTrue((Feature.TARGET_KPH to 3f) !in board.writes)
        assertNull(board.session.state.value.fault)

        player.resume()
        runCurrent()
        assertEquals(Phase.RUNNING, treadmill.state.value.phase)
        assertEquals(3f, treadmill.state.value.kmh)
    }

    @Test
    fun `the safety key pulled mid-run pauses until it is back`() = runTest {
        val board = FakeBoard()
        val (treadmill, player) = playerOnBoard(board)
        player.begin()
        runCurrent()

        board.push(Feature.SYSTEM_MODE, SystemMode.KEY_OUT.toFloat())
        board.push(Feature.WORKOUT_STATE, BoardPhase.PAUSED.code.toFloat())
        runCurrent()
        assertEquals(PauseReason.SAFETY_KEY, player.state.value.pause)
        board.clearSent()
        player.resume()
        runCurrent()
        assertEquals(emptyList<Pair<Int, Float>>(), board.writes)

        board.push(Feature.SYSTEM_MODE, SystemMode.IDLE.toFloat())
        runCurrent()
        assertEquals(PauseReason.BOARD, player.state.value.pause)
        player.resume()
        runCurrent()
        assertEquals(Phase.RUNNING, treadmill.state.value.phase)
    }
}
