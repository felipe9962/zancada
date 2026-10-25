package app.zancada.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import app.zancada.data.Household
import app.zancada.data.Profile
import app.zancada.data.ProfileCard
import app.zancada.progress.levelFor
import app.zancada.ui.picker.ProfilePicker
import app.zancada.ui.theme.ZancadaTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "+es")
class PickerTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun householdWith(count: Int, ranks: List<Int?> = List(count) { null }) = Household(
        cards = List(count) { index ->
            ProfileCard(
                profile = Profile(id = index + 1L, name = "Perfil ${index + 1}", animal = "🦊", color = "SUN", maxKmh = null, createdAt = 0),
                level = levelFor(0),
                streak = 0,
                rank = ranks[index],
                weekSeconds = 0,
            )
        },
        weekDays = emptySet(),
    )

    private fun paint(household: Household) = composeRule.setContent {
        ZancadaTheme {
            ProfilePicker(
                household = household,
                apps = emptyList(),
                onProfileTap = {},
                onProfileLongPress = {},
                onGuest = {},
                onNewProfile = {},
                onOpenApp = {},
                onAllApps = {},
                onSettings = {},
            )
        }
    }

    @Test
    fun `new profile goes last`() {
        paint(householdWith(6))
        val row = composeRule.onNodeWithTag("profile-row")
        row.performScrollToNode(hasText("Nuevo perfil", substring = true))

        // A lazy row composes only what is on screen, so the last item is the one furthest right.
        val items = row.onChildren().fetchSemanticsNodes()
        val last = items.maxBy { it.boundsInRoot.left }
        assertTrue(hasText("Nuevo perfil", substring = true).matches(last))
    }

    @Test
    fun `a profile without a rank has no chip`() {
        paint(householdWith(2, ranks = listOf(1, null)))
        composeRule.onAllNodesWithText("1º").assertCountEquals(1)
        composeRule.onAllNodesWithText("2º").assertCountEquals(0)
    }

    @Test
    fun `guest and new profile are always there`() {
        paint(householdWith(0))
        composeRule.onNodeWithText("Invitado").assertExists()
        composeRule.onNodeWithText("Nuevo perfil").assertExists()
    }

    @Test
    @Config(qualifiers = "+en")
    fun `speaks English`() {
        paint(householdWith(1, ranks = listOf(1)))
        composeRule.onNodeWithText("Guest").assertExists()
        composeRule.onNodeWithText("New profile").assertExists()
        composeRule.onNodeWithText("#1").assertExists()
    }
}
