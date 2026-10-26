package app.zancada.ui

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import app.zancada.data.Profile
import app.zancada.ui.profile.ProfileEditor
import app.zancada.ui.theme.ZancadaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "+es")
class ProfileEditorTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val ana = Profile(id = 1, name = "Ana", animal = "🐬", color = "CORAL", maxKmh = null, createdAt = 0)

    private data class Saved(val name: String, val animal: String, val color: String, val maxKmh: Float?, val weightKg: Int? = null)

    private var saved: Saved? = null
    private var deleted = false

    private fun paint(initial: Profile?, sessions: Int? = 0, others: List<Profile> = emptyList()) {
        composeRule.setContent {
            ZancadaTheme {
                ProfileEditor(
                    initial = initial,
                    sessions = sessions,
                    others = others,
                    onSave = { name, animal, color, maxKmh, weightKg -> saved = Saved(name, animal, color, maxKmh, weightKg) },
                    onDelete = { deleted = true },
                    onCancel = {},
                )
            }
        }
    }

    @Test
    fun `the name stops at 16 characters`() {
        paint(initial = null)

        composeRule.onNodeWithTag("name").performTextInput("Maximiliano José Antonio")

        composeRule.onNodeWithTag("name").assert(hasText("Maximiliano José"))
    }

    @Test
    fun `save is off without a name`() {
        paint(initial = null)

        composeRule.onNodeWithText("Guardar").assertIsNotEnabled()
    }

    @Test
    fun `a new profile starts on the first animal and colour nobody uses`() {
        paint(initial = null, others = listOf(ana.copy(animal = "🦊", color = "SUN")))

        composeRule.onNodeWithTag("name").performTextInput("Bea")
        composeRule.onNodeWithText("Guardar").performClick()

        assertEquals(Saved("Bea", "🐬", "CORAL", maxKmh = null), saved)
    }

    @Test
    fun `a new profile has no speed limit to set`() {
        paint(initial = null)

        composeRule.onNodeWithText("Sin tope").assertDoesNotExist()
    }

    @Test
    fun `editing saves the profile as it was when nothing changes`() {
        paint(initial = ana.copy(maxKmh = 12f))

        composeRule.onNodeWithText("Guardar").performClick()

        assertEquals(Saved("Ana", "🐬", "CORAL", 12f), saved)
    }

    @Test
    fun `lowering the limit from none starts at 20 km per hour`() {
        paint(initial = ana)

        composeRule.onNodeWithText("Sin tope").assertExists()
        composeRule.onNodeWithContentDescription("Bajar tope").performClick()
        composeRule.onNodeWithText("Guardar").performClick()

        assertEquals(20f, saved?.maxKmh)
    }

    @Test
    fun `a new profile has no weight to set`() {
        paint(initial = null)

        composeRule.onNodeWithTag("weight").assertDoesNotExist()
    }

    @Test
    fun `editing keeps the weight the profile had`() {
        paint(initial = ana.copy(weightKg = 72))

        composeRule.onNodeWithTag("weight").assert(hasText("72"))
        composeRule.onNodeWithText("Guardar").performClick()

        assertEquals(Saved("Ana", "🐬", "CORAL", maxKmh = null, weightKg = 72), saved)
    }

    @Test
    fun `a typed weight is saved`() {
        paint(initial = ana)

        composeRule.onNodeWithTag("weight").performTextInput("68")
        composeRule.onNodeWithText("Guardar").performClick()

        assertEquals(68, saved?.weightKg)
    }

    @Test
    fun `the weight keeps only digits, three at most`() {
        paint(initial = ana)

        composeRule.onNodeWithTag("weight").performTextInput("7a,5 kg1")

        composeRule.onNodeWithTag("weight").assert(hasText("751"))
    }

    @Test
    fun `a weight out of range turns save off and says why`() {
        paint(initial = ana)

        composeRule.onNodeWithTag("weight").performTextInput("25")

        composeRule.onNodeWithText("Guardar").assertIsNotEnabled()
        composeRule.onNodeWithText("Entre 30 y 250 kg", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `clearing the weight saves none`() {
        paint(initial = ana.copy(weightKg = 72))

        composeRule.onNodeWithTag("weight").performTextClearance()
        composeRule.onNodeWithText("Guardar").performClick()

        assertEquals(Saved("Ana", "🐬", "CORAL", maxKmh = null, weightKg = null), saved)
    }

    @Test
    fun `the name limit counts an emoji as one character, as saving does`() {
        paint(initial = null)
        val name = "Ana" + "🐬".repeat(13)

        composeRule.onNodeWithTag("name").performTextInput(name + "🐬")

        composeRule.onNodeWithTag("name").assert(hasText(name))
        composeRule.onNodeWithText("16/16", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `the limit stops at 6 km per hour`() {
        paint(initial = ana.copy(maxKmh = 6f))

        composeRule.onNodeWithContentDescription("Bajar tope").assertIsNotEnabled()
    }

    @Test
    fun `deleting asks first and says how many workouts go`() {
        paint(initial = ana, sessions = 12)

        composeRule.onNodeWithText("Borrar perfil").performClick()

        composeRule.onNodeWithText("Se borrarán sus 12 entrenos", substring = true).assertExists()
        assertFalse(deleted)
    }

    @Test
    fun `the delete dialog makes no claim about workouts it has not counted yet`() {
        paint(initial = ana, sessions = null)

        composeRule.onNodeWithText("Borrar perfil").performClick()

        composeRule.onNodeWithText("Todavía no tiene entrenos", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("No se puede deshacer", substring = true).assertExists()
    }

    @Test
    fun `confirming the delete deletes`() {
        paint(initial = ana, sessions = 12)

        composeRule.onNodeWithText("Borrar perfil").performClick()
        composeRule.onNodeWithText("Borrar").performClick()

        assertTrue(deleted)
    }

    @Test
    fun `a new profile cannot be deleted`() {
        paint(initial = null)

        composeRule.onNodeWithText("Borrar perfil").assertDoesNotExist()
    }
}
