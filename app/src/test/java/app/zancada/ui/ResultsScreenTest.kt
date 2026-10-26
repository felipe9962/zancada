package app.zancada.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.zancada.data.Profile
import app.zancada.data.SaveResult
import app.zancada.progress.LevelInfo
import app.zancada.ui.results.RankMessage
import app.zancada.ui.results.ResultsScreen
import app.zancada.ui.results.rankMessage
import app.zancada.ui.theme.ZancadaTheme
import app.zancada.workout.Summary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "+es")
class ResultsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val ana = Profile(id = 1, name = "Ana", animal = "🐬", color = "CORAL", maxKmh = null, createdAt = 0)
    private var continued = false

    private fun summary(
        seconds: Int,
        estimated: Boolean = false,
        error: String? = null,
        kcal: Int? = null,
        averageBpm: Int? = null,
        maxBpm: Int? = null,
    ) = Summary(
        programId = "beach",
        start = Instant.parse("2026-10-25T10:00:00Z"),
        end = Instant.parse("2026-10-25T10:00:00Z").plusSeconds(seconds.toLong()),
        seconds = seconds,
        meters = 2100f,
        estimated = estimated,
        ascentM = 12f,
        averageKmh = 5f,
        maxKmh = 5.5f,
        samples = emptyList(),
        error = error,
        kcal = kcal,
        averageBpm = averageBpm,
        maxBpm = maxBpm,
    )

    private fun saved(
        before: LevelInfo = LevelInfo(1, 20, 60),
        after: LevelInfo = LevelInfo(1, 45, 60),
        rankBefore: Int? = 1,
        rankAfter: Int? = 1,
    ) = SaveResult(sessionId = 1, xp = 25, before = before, after = after, rankBefore = rankBefore, rankAfter = rankAfter)

    private fun paint(summary: Summary, saved: SaveResult?, guest: Boolean = false) = composeRule.setContent {
        ZancadaTheme {
            ResultsScreen(
                summary = summary,
                saved = saved,
                guest = guest,
                profile = if (guest) null else ana,
                onContinue = { continued = true },
            )
        }
    }

    @Test
    fun `rank message`() {
        assertEquals(RankMessage.Position(1), rankMessage(before = null, after = 1))
        assertEquals(RankMessage.Climb(2), rankMessage(before = 3, after = 2))
        assertNull(rankMessage(before = 2, after = 2))
        assertNull(rankMessage(before = 2, after = 3))
        assertNull(rankMessage(before = 2, after = null))
        assertNull(rankMessage(before = null, after = null))
    }

    @Test
    fun `climbing the ranking says so`() {
        paint(summary(1500), saved(rankBefore = 3, rankAfter = 2))

        composeRule.onNodeWithText("¡Subes a 2º esta semana!").assertExists()
    }

    @Test
    fun `a first place this week says where you are`() {
        paint(summary(1500), saved(rankBefore = null, rankAfter = 1))

        composeRule.onNodeWithText("Esta semana vas 1º").assertExists()
    }

    @Test
    fun `a level up names the new level`() {
        paint(summary(1500), saved(before = LevelInfo(1, 50, 60), after = LevelInfo(2, 30, 90)))

        composeRule.onNodeWithText("¡Nivel 2!").assertExists()
    }

    @Test
    fun `the xp earned shows`() {
        paint(summary(1500), saved())

        composeRule.onNodeWithText("+25 XP").assertExists()
    }

    @Test
    fun `a guest workout is not saved`() {
        paint(summary(1500), saved = null, guest = true)

        composeRule.onNodeWithText("No se ha guardado", substring = true).assertExists()
        composeRule.onNodeWithText("XP", substring = true).assertDoesNotExist()
    }

    @Test
    fun `a short workout is not saved`() {
        paint(summary(40), saved = null)

        composeRule.onNodeWithText("Menos de un minuto: no se guarda").assertExists()
    }

    @Test
    fun `an estimated distance is marked`() {
        paint(summary(1500, estimated = true), saved())

        composeRule.onNodeWithText("≈", substring = true).assertExists()
    }

    @Test
    fun `a treadmill error is told`() {
        paint(summary(1500, error = "E7"), saved())

        composeRule.onNodeWithText("La cinta se ha parado por un error").assertExists()
    }

    @Test
    fun `the kcal join the totals`() {
        paint(summary(1500, kcal = 210), saved())

        composeRule.onNodeWithText("210").assertExists()
        composeRule.onNodeWithText("kcal").assertExists()
    }

    @Test
    fun `no kcal without a weight`() {
        paint(summary(1500), saved())

        composeRule.onNodeWithText("kcal", substring = true).assertDoesNotExist()
    }

    @Test
    fun `the pulse shows its average and maximum`() {
        paint(summary(1500, averageBpm = 128, maxBpm = 162), saved())

        composeRule.onNodeWithText("Pulso: 128 ppm de media, 162 de máximo").assertExists()
    }

    @Test
    fun `no pulse without a reading`() {
        paint(summary(1500), saved())

        composeRule.onNodeWithText("Pulso", substring = true).assertDoesNotExist()
    }

    @Test
    fun `a guest sees the kcal and pulse too`() {
        paint(summary(1500, kcal = 210, averageBpm = 128, maxBpm = 162), saved = null, guest = true)

        composeRule.onNodeWithText("210").assertExists()
        composeRule.onNodeWithText("Pulso: 128 ppm de media, 162 de máximo").assertExists()
    }

    @Test
    fun `continue leaves the results`() {
        paint(summary(1500), saved())

        composeRule.onNodeWithText("Seguir").performClick()

        assertTrue(continued)
    }
}
