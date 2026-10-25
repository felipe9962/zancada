package app.zancada.ui

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import app.zancada.data.Profile
import app.zancada.data.ProfileCard
import app.zancada.programs.Program
import app.zancada.programs.parsePrograms
import app.zancada.progress.levelFor
import app.zancada.ui.home.ProfileHome
import app.zancada.ui.theme.ZancadaTheme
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
class ProfileHomeTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val programs = parsePrograms(File("src/main/assets/programs.json").readText())

    private val ana = ProfileCard(
        profile = Profile(id = 1, name = "Ana", animal = "🐬", color = "CORAL", maxKmh = null, createdAt = 0),
        level = levelFor(150),
        streak = 3,
        rank = 1,
        weekSeconds = 45 * 60,
    )

    private var picked: Program? = null
    private var progressOpened = false

    private fun paint(card: ProfileCard?) = composeRule.setContent {
        ZancadaTheme {
            ProfileHome(
                card = card,
                recent = emptyList(),
                programs = programs,
                onQuickStart = {},
                onProgram = { picked = it },
                onProgress = { progressOpened = true },
                onBack = {},
            )
        }
    }

    @Test
    fun `quick start comes first and biggest`() {
        paint(ana)

        val quick = composeRule.onNodeWithTag("quick-start").getBoundsInRoot()
        val beach = composeRule.onNodeWithText("Paseo por la playa").getBoundsInRoot()

        assertTrue(quick.left <= beach.left && quick.top <= beach.top)
        assertTrue(quick.width.value * quick.height.value > beach.width.value * beach.height.value)
    }

    @Test
    fun `the guest has no progress`() {
        paint(card = null)

        composeRule.onNodeWithText("Tu progreso").assertDoesNotExist()
        composeRule.onNodeWithText("Entrenas sin guardar", substring = true).assertExists()
    }

    @Test
    fun `a streak counts its weeks`() {
        paint(ana)

        composeRule.onNodeWithText("3 semanas seguidas").assertExists()
    }

    @Test
    fun `a zero streak says nothing`() {
        paint(ana.copy(streak = 0))

        composeRule.onNodeWithText("semanas seguidas", substring = true).assertDoesNotExist()
    }

    @Test
    fun `tapping a program picks it`() {
        paint(ana)

        composeRule.onNodeWithText("Paseo por la montaña").performClick()

        assertEquals("mountain", picked?.id)
    }

    @Test
    fun `tapping the progress opens it`() {
        paint(ana)

        composeRule.onNodeWithText("Tu progreso").performClick()

        assertTrue(progressOpened)
    }
}
