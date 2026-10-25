package app.zancada.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zancada.ui.picker.ProfilePicker
import app.zancada.ui.theme.Palette

/** Shows the current screen and routes system Back through the view model's back stack. */
@Composable
fun ZancadaRoot(viewModel: ZancadaViewModel) {
    val screen by viewModel.screen.collectAsStateWithLifecycle()
    val household by viewModel.household.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Someone may have trained, or the day may have changed, while another app was in front.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshHousehold() }
    BackHandler(enabled = screen != Screen.Picker) { viewModel.back() }

    when (screen) {
        Screen.Picker -> household?.let {
            ProfilePicker(
                household = it,
                apps = emptyList(),
                onProfileTap = { id -> viewModel.navigate(Screen.Home(id)) },
                onProfileLongPress = { profile -> viewModel.navigate(Screen.Editor(profile)) },
                onGuest = { viewModel.navigate(Screen.Home(profileId = null)) },
                onNewProfile = { viewModel.navigate(Screen.Editor(profile = null)) },
                onOpenApp = {},
                onAllApps = { viewModel.navigate(Screen.AllApps) },
                onSettings = { context.startActivity(Intent(Settings.ACTION_SETTINGS)) },
            )
        } ?: Box(Modifier.fillMaxSize().background(Palette.Sea))
        // The remaining screens arrive in later tasks.
        else -> Box(Modifier.fillMaxSize().background(Palette.Sea))
    }
}
