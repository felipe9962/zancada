package app.zancada.ui.apps

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.zancada.apps.LaunchableApp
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
class AllAppsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val apps = listOf(
        LaunchableApp("com.android.camera2", "Cámara", icon = null),
        LaunchableApp("com.android.chrome", "Chrome", icon = null),
    )

    @Test
    fun `tapping an app opens it by its package`() {
        var opened: String? = null
        composeRule.setContent { ZancadaTheme { AllApps(apps, onOpenApp = { opened = it }, onBack = {}) } }

        composeRule.onNodeWithText("Chrome").performClick()

        assertEquals("com.android.chrome", opened)
    }

    @Test
    fun `the back button goes back`() {
        var back = false
        composeRule.setContent { ZancadaTheme { AllApps(apps, onOpenApp = {}, onBack = { back = true }) } }

        composeRule.onNodeWithContentDescription("Atrás").performClick()

        assertTrue(back)
    }
}
