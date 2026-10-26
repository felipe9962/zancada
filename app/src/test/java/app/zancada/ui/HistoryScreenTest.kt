package app.zancada.ui

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.zancada.data.SampleRow
import app.zancada.data.Session
import app.zancada.ui.history.HistoryScreen
import app.zancada.ui.theme.ZancadaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "+es")
class HistoryScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val opened = mutableListOf<Long>()
    private var backed = false

    private fun session(id: Long, day: String, estimated: Boolean = false, kcal: Int? = null): Session {
        val start = LocalDate.parse(day).atTime(LocalTime.NOON).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return Session(
            id = id,
            profileId = 1,
            startedAt = start,
            endedAt = start + 1_500_000,
            programId = "beach",
            seconds = 1500,
            meters = 2100f,
            estimated = estimated,
            ascentM = 12f,
            averageKmh = 5f,
            maxKmh = 5.5f,
            xp = 25,
            kcal = kcal,
        )
    }

    private fun paint(sessions: List<Session>, openId: Long? = null, samples: List<SampleRow>? = null) =
        composeRule.setContent {
            ZancadaTheme {
                HistoryScreen(
                    sessions = sessions,
                    openId = openId,
                    samples = samples,
                    onToggle = { opened += it },
                    onBack = { backed = true },
                )
            }
        }

    @Test
    fun `newest first with the date`() {
        paint(listOf(session(2, "2026-10-25"), session(1, "2026-10-20")))

        composeRule.onAllNodesWithTag("session-row")[0].assert(hasText("25 oct", substring = true))
        composeRule.onAllNodesWithTag("session-row")[1].assert(hasText("20 oct", substring = true))
    }

    @Test
    fun `a row shows its kcal`() {
        paint(listOf(session(1, "2026-10-20", kcal = 210)))

        composeRule.onNodeWithTag("session-row").assert(hasText("210 kcal"))
    }

    @Test
    fun `a row without kcal shows none`() {
        paint(listOf(session(1, "2026-10-20")))

        composeRule.onNodeWithText("kcal", substring = true).assertDoesNotExist()
    }

    @Test
    fun `a row names its program`() {
        paint(listOf(session(1, "2026-10-20")))

        composeRule.onNodeWithText("Paseo por la playa").assertExists()
        composeRule.onNodeWithText("Todos los entrenos").assertExists()
    }

    @Test
    fun `an estimated distance is marked`() {
        paint(listOf(session(1, "2026-10-20", estimated = true)))

        composeRule.onNodeWithText("≈", substring = true).assertExists()
    }

    @Test
    fun `tapping a row opens it`() {
        paint(listOf(session(7, "2026-10-20")))

        composeRule.onNodeWithTag("session-row").performClick()

        assertEquals(listOf(7L), opened)
    }

    @Test
    fun `an open row shows its route`() {
        val samples = (0 until 120).map { SampleRow(sessionId = 7, second = it, kmh = 4f + it / 60f, incline = (it / 30).toFloat()) }
        paint(listOf(session(7, "2026-10-20"), session(6, "2026-10-19")), openId = 7, samples = samples)

        composeRule.onNodeWithTag("session-route").assertExists()
    }

    @Test
    fun `an open row without samples draws nothing`() {
        paint(listOf(session(7, "2026-10-20")), openId = 7, samples = emptyList())

        composeRule.onNodeWithTag("session-route").assertDoesNotExist()
    }

    @Test
    fun `an empty history says so`() {
        paint(emptyList())

        composeRule.onNodeWithText("Aquí verás tus entrenos.").assertExists()
    }

    @Test
    fun `back leaves`() {
        paint(emptyList())

        composeRule.onNodeWithContentDescription("Atrás").performClick()

        assertTrue(backed)
    }
}
