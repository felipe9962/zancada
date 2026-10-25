package app.zancada.ui

import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class KeepScreenOnTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `the screen stays on only while composed`() {
        var shown by mutableStateOf(true)
        lateinit var view: View
        composeRule.setContent {
            view = LocalView.current
            if (shown) KeepScreenOn()
        }

        composeRule.runOnIdle { assertTrue(view.keepScreenOn) }
        shown = false
        composeRule.runOnIdle { assertFalse(view.keepScreenOn) }
    }
}
