package app.zancada.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import app.zancada.apps.LaunchableApp
import app.zancada.data.Household
import app.zancada.data.Profile
import app.zancada.data.ProfileCard
import app.zancada.progress.levelFor
import app.zancada.ui.picker.ProfilePicker
import app.zancada.ui.theme.ZancadaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "+es")
class ProfilePickerTest {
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

    private fun paint(
        household: Household,
        apps: List<LaunchableApp> = emptyList(),
        onOpenApp: (String) -> Unit = {},
        onAllApps: () -> Unit = {},
    ) = composeRule.setContent {
        ZancadaTheme {
            ProfilePicker(
                household = household,
                apps = apps,
                onProfileTap = {},
                onProfileLongPress = {},
                onGuest = {},
                onNewProfile = {},
                onOpenApp = onOpenApp,
                onAllApps = onAllApps,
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
    fun `the sand opens a featured app by its package`() {
        var opened: String? = null
        paint(householdWith(0), apps = listOf(LaunchableApp("org.smarttube.stable", "YouTube", icon = null)), onOpenApp = { opened = it })

        composeRule.onNodeWithText("YouTube").performClick()

        assertEquals("org.smarttube.stable", opened)
    }

    @Test
    @Config(qualifiers = "+w1280dp-h800dp-land-mdpi")
    fun `with many apps the settings stay on screen and the last app scrolls into view`() {
        var opened: String? = null
        val apps = List(8) { LaunchableApp("app.example.$it", "App $it", icon = null) }
        paint(householdWith(0), apps = apps, onOpenApp = { opened = it })

        composeRule.onNodeWithText("Ajustes de Android").assertIsDisplayed()
        composeRule.onNodeWithText("App 7").performScrollTo().performClick()

        assertEquals("app.example.7", opened)
    }

    @Test
    fun `all apps is there even with no featured app installed`() {
        var allApps = false
        paint(householdWith(0), onAllApps = { allApps = true })

        composeRule.onNodeWithText("Todas las apps").performClick()

        assertTrue(allApps)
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
