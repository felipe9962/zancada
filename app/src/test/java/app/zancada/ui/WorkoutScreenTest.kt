package app.zancada.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.zancada.heartrate.MonitorDevice
import app.zancada.heartrate.MonitorStatus
import app.zancada.programs.Program
import app.zancada.programs.parsePrograms
import app.zancada.treadmill.Phase
import app.zancada.treadmill.TreadmillKind
import app.zancada.treadmill.TreadmillState
import app.zancada.ui.theme.ZancadaTheme
import app.zancada.ui.workout.WorkoutScreen
import app.zancada.workout.Notice
import app.zancada.workout.PauseReason
import app.zancada.workout.WorkoutState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "+es")
class WorkoutScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val beach = parsePrograms(File("src/main/assets/programs.json").readText()).first { it.id == "beach" }

    private val running = WorkoutState(
        treadmill = TreadmillState(phase = Phase.RUNNING, kmh = 5f, incline = 0.5f, seconds = 300, meters = 410f),
        segment = 1,
        segmentRemainingS = 240,
        totalRemainingS = 1200,
    )

    private val strap = MonitorDevice("Polar H10 7A21", "C4:7A:21:00:00:01")

    private var stopped = false
    private var pulseTapped = false
    private var resumed = false
    private val kmhDeltas = mutableListOf<Float>()
    private val inclineDeltas = mutableListOf<Float>()

    private fun paused(reason: PauseReason) =
        running.copy(treadmill = running.treadmill.copy(phase = Phase.PAUSED, kmh = 0f), pause = reason)

    private fun paint(
        state: WorkoutState,
        program: Program? = beach,
        kind: TreadmillKind = TreadmillKind.REAL,
        stopHint: Boolean = false,
        bpm: Int? = null,
        monitor: MonitorStatus = MonitorStatus.None,
        monitorPicker: (@Composable () -> Unit)? = null,
    ) = composeRule.setContent {
        ZancadaTheme {
            WorkoutScreen(
                state = state,
                program = program,
                kind = kind,
                stopHint = stopHint,
                onStop = { stopped = true },
                onResume = { resumed = true },
                onFinish = {},
                onKmh = { kmhDeltas += it },
                onIncline = { inclineDeltas += it },
                bpm = bpm,
                monitor = monitor,
                onPulse = { pulseTapped = true },
                monitorPicker = monitorPicker,
            )
        }
    }

    @Test
    fun `stop is big while running`() {
        paint(running)

        composeRule.onNodeWithText("STOP").assertWidthIsAtLeast(96.dp).assertHeightIsAtLeast(96.dp)
    }

    @Test
    fun `stop pauses`() {
        paint(running)

        composeRule.onNodeWithText("STOP").performClick()

        assertTrue(stopped)
    }

    @Test
    fun `three hours cannot resume`() {
        paint(paused(PauseReason.TIME_LIMIT))

        composeRule.onNodeWithText("Llevas 3 horas: toca descansar").assertExists()
        composeRule.onNodeWithText("Reanudar").assertDoesNotExist()
        composeRule.onNodeWithText("Terminar").assertExists()
    }

    @Test
    fun `with the safety key out it asks for the key and cannot resume`() {
        paint(paused(PauseReason.SAFETY_KEY))

        composeRule.onNodeWithText("Vuelve a poner la llave de seguridad").assertExists()
        composeRule.onNodeWithText("Reanudar").assertDoesNotExist()
        composeRule.onNodeWithText("Terminar").assertExists()
    }

    @Test
    fun `the pause says why and resumes`() {
        paint(paused(PauseReason.BOARD))

        composeRule.onNodeWithText("Parada con el botón de la cinta").assertExists()
        composeRule.onNodeWithText("STOP").assertDoesNotExist()
        composeRule.onNodeWithText("Reanudar").performClick()

        assertTrue(resumed)
    }

    @Test
    fun `a simulation says the belt does not move`() {
        paint(running, kind = TreadmillKind.SIMULATED)

        composeRule.onNodeWithText("Simulación", substring = true).assertExists()
    }

    @Test
    fun `the notice announces the next segment`() {
        paint(running.copy(notice = Notice(kmh = 5.5f, incline = 1f, inSeconds = 5)))

        composeRule.onNodeWithText("En 5 s: 5,5 km/h · 1 %").assertExists()
    }

    @Test
    fun `the guide says what to set`() {
        paint(running, kind = TreadmillKind.GUIDE)

        composeRule.onNodeWithText("Pon 5 km/h y 0,5 %").assertExists()
    }

    @Test
    fun `the buttons step speed and incline`() {
        paint(running)

        composeRule.onNodeWithContentDescription("Más rápido").performClick()
        composeRule.onNodeWithContentDescription("Menos pendiente").performClick()

        assertEquals(listOf(0.5f), kmhDeltas)
        assertEquals(listOf(-1f), inclineDeltas)
    }

    @Test
    fun `a program shows its route and stage`() {
        paint(running)

        composeRule.onNodeWithTag("elevation-profile").assertExists()
        composeRule.onNodeWithText("Tramo 2 de 5", substring = true).assertExists()
    }

    @Test
    fun `a quick start has no route`() {
        paint(running.copy(segment = null, segmentRemainingS = null, totalRemainingS = null), program = null)

        composeRule.onNodeWithTag("elevation-profile").assertDoesNotExist()
        composeRule.onNodeWithText("Tramo", substring = true).assertDoesNotExist()
    }

    @Test
    fun `the kcal sit beside the distance`() {
        paint(running.copy(kcal = 12.4f))

        composeRule.onNodeWithText("12 kcal", substring = true).assertExists()
    }

    @Test
    fun `without a weight there are no kcal`() {
        paint(running)

        composeRule.onNodeWithText("kcal", substring = true).assertDoesNotExist()
    }

    @Test
    fun `the pause totals keep the kcal`() {
        paint(paused(PauseReason.USER).copy(kcal = 12.4f))

        composeRule.onNodeWithText("12 kcal", substring = true).assertExists()
    }

    @Test
    fun `without a monitor the pulse pill opens the picker`() {
        paint(running)

        composeRule.onNodeWithText("Pulso").assertHeightIsAtLeast(56.dp).performClick()

        assertTrue(pulseTapped)
    }

    @Test
    fun `the pill shows the pulse and still opens the picker`() {
        paint(running, bpm = 128, monitor = MonitorStatus.Connected(strap))

        composeRule.onNodeWithText("128").performClick()

        assertTrue(pulseTapped)
    }

    @Test
    fun `without a reading the pill shows a dash`() {
        paint(running, monitor = MonitorStatus.Searching(strap))

        composeRule.onNodeWithText("—").assertExists()
        composeRule.onNodeWithText("Pulso").assertDoesNotExist()
    }

    @Test
    fun `with Bluetooth off the pill says so`() {
        paint(running, monitor = MonitorStatus.BluetoothOff)

        composeRule.onNodeWithText("Bluetooth apagado").assertExists()
    }

    @Test
    fun `without Bluetooth at all the pill says so`() {
        paint(running, monitor = MonitorStatus.Unavailable)

        composeRule.onNodeWithText("Sin Bluetooth").assertExists()
    }

    @Test
    fun `the monitor list takes the readouts' place and leaves STOP where it is`() {
        paint(running, monitorPicker = { Text("Lista de pulsómetros") })

        composeRule.onNodeWithText("Lista de pulsómetros").assertExists()
        composeRule.onNodeWithText("Pulso").assertDoesNotExist()
        composeRule.onNodeWithText("STOP").assertExists()
    }

    @Test
    fun `a coming change shows over the monitor list`() {
        paint(running.copy(notice = Notice(kmh = 5.5f, incline = 1f, inSeconds = 5)), monitorPicker = { Text("Lista de pulsómetros") })

        composeRule.onNodeWithText("En 5 s: 5,5 km/h · 1 %").assertExists()
        composeRule.onNodeWithText("Lista de pulsómetros").assertExists()
    }

    @Test
    fun `the guide still says what to set over the monitor list`() {
        paint(running, kind = TreadmillKind.GUIDE, monitorPicker = { Text("Lista de pulsómetros") })

        composeRule.onNodeWithText("Pon 5 km/h y 0,5 %").assertExists()
        composeRule.onNodeWithText("Lista de pulsómetros").assertExists()
    }

    @Test
    fun `a pause takes over from the monitor list`() {
        paint(paused(PauseReason.BOARD), monitorPicker = { Text("Lista de pulsómetros") })

        composeRule.onNodeWithText("Reanudar").assertExists()
        composeRule.onNodeWithText("Lista de pulsómetros").assertDoesNotExist()
    }

    @Test
    fun `back hints at stop`() {
        paint(running, stopHint = true)

        composeRule.onNodeWithText("Para parar, pulsa STOP").assertExists()
    }
}
