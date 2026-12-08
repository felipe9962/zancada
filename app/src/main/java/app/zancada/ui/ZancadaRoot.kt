package app.zancada.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zancada.apps.LaunchableApp
import app.zancada.apps.allApps
import app.zancada.apps.featuredApps
import app.zancada.data.SampleRow
import app.zancada.programs.WalkVideos
import app.zancada.treadmill.Phase
import app.zancada.ui.apps.AllApps
import app.zancada.ui.history.HistoryScreen
import app.zancada.ui.home.ProfileHome
import app.zancada.ui.picker.ProfilePicker
import app.zancada.ui.profile.ProfileEditor
import app.zancada.ui.results.ResultsScreen
import app.zancada.ui.theme.Palette
import app.zancada.ui.workout.MonitorPicker
import app.zancada.ui.workout.ProgramVideo
import app.zancada.ui.workout.rememberWalkPlayer
import app.zancada.ui.workout.rememberBluetoothAccess
import app.zancada.ui.workout.WorkoutScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext

/** Shows the current screen and routes system Back through the view model's back stack. */
@Composable
fun ZancadaRoot(viewModel: ZancadaViewModel) {
    val screen by viewModel.screen.collectAsStateWithLifecycle()
    val household by viewModel.household.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var resumes by remember { mutableIntStateOf(0) }

    // Someone may have trained, the day may have changed, or apps may have come and gone
    // while another app was in front.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshHousehold()
        resumes++
    }
    BackHandler(enabled = screen != Screen.Picker) { viewModel.back() }

    val openApp = { packageName: String -> context.openApp(packageName) }
    when (val current = screen) {
        Screen.Picker -> {
            val featured = rememberApps(resumes) { featuredApps(it) }
            household?.let {
                ProfilePicker(
                    household = it,
                    apps = featured,
                    onProfileTap = { id -> viewModel.navigate(Screen.Home(id)) },
                    onProfileLongPress = { profile -> viewModel.navigate(Screen.Editor(profile)) },
                    onGuest = { viewModel.navigate(Screen.Home(profileId = null)) },
                    onNewProfile = { viewModel.navigate(Screen.Editor(profile = null)) },
                    onOpenApp = openApp,
                    onAllApps = { viewModel.navigate(Screen.AllApps) },
                    onSettings = { context.startActivity(Intent(Settings.ACTION_SETTINGS)) },
                )
            } ?: Box(Modifier.fillMaxSize().background(Palette.Sea))
        }
        Screen.AllApps -> {
            val apps = rememberApps(resumes) { allApps(it, context.packageName) }
            AllApps(apps, onOpenApp = openApp, onBack = { viewModel.back() })
        }
        is Screen.Editor -> {
            val profile = current.profile
            // Null until counted, so the delete dialog never says "no workouts" before it knows.
            val sessions by produceState<Int?>(null, profile?.id) {
                value = profile?.let { viewModel.countSessions(it.id) } ?: 0
            }
            ProfileEditor(
                initial = profile,
                sessions = sessions,
                others = household?.cards.orEmpty().map { it.profile }.filter { it.id != profile?.id },
                onSave = { name, animal, color, maxKmh, weightKg -> viewModel.saveProfile(profile, name, animal, color, maxKmh, weightKg) },
                onDelete = { profile?.let(viewModel::deleteProfile) },
                onCancel = { viewModel.back() },
            )
        }
        is Screen.Home -> {
            val profileId = current.profileId
            val card = household?.cards?.firstOrNull { it.profile.id == profileId }
            val recent by remember(profileId) {
                profileId?.let(viewModel::recentSessions) ?: flowOf(emptyList())
            }.collectAsStateWithLifecycle(emptyList())
            if (profileId != null && card == null) {
                // The household is still loading.
                Box(Modifier.fillMaxSize().background(Palette.Sea))
            } else {
                ProfileHome(
                    card = card,
                    recent = recent,
                    programs = viewModel.programs,
                    onQuickStart = { viewModel.startWorkout(profileId, program = null) },
                    onProgram = { viewModel.startWorkout(profileId, it) },
                    onProgress = { profileId?.let { viewModel.navigate(Screen.History(it)) } },
                    onBack = { viewModel.back() },
                )
            }
        }
        Screen.Workout -> {
            val workout = viewModel.player
            val belt = viewModel.treadmill
            if (workout == null || belt == null) {
                // The workout has just ended; its results are on their way.
                Box(Modifier.fillMaxSize().background(Palette.Sea))
            } else {
                KeepScreenOn()
                val state by workout.state.collectAsStateWithLifecycle()
                val stopHint by viewModel.stopHint.collectAsStateWithLifecycle()
                val bpm by viewModel.heartRate.bpm.collectAsStateWithLifecycle()
                val monitor by viewModel.heartRate.status.collectAsStateWithLifecycle()
                var picking by remember { mutableStateOf(false) }
                // A walk YouTube refuses, or no connection, leaves the route in its place for the rest of the workout.
                var walkGone by remember(workout) { mutableStateOf(false) }
                val walkPlayer = rememberWalkPlayer(
                    workout.program?.let { WalkVideos.idFor(it.id) }?.takeUnless { walkGone },
                    onUnavailable = { walkGone = true },
                )
                val walking = state.pause == null && state.treadmill.phase == Phase.RUNNING && WalkVideos.moving(state.treadmill.kmh)
                val walkRate = WalkVideos.rate(state.treadmill.kmh)
                LaunchedEffect(walkPlayer, walking, walkRate) { walkPlayer?.want(walking, walkRate) }
                // Out here, the answer to the permission still lands after the pause has closed the picker.
                val bluetooth = rememberBluetoothAccess()
                WorkoutScreen(
                    state = state,
                    program = workout.program,
                    kind = belt.kind,
                    caps = workout.caps,
                    stopHint = stopHint,
                    onStop = workout::pause,
                    onResume = workout::resume,
                    onFinish = viewModel::finishWorkout,
                    onKmh = workout::adjustKmh,
                    onIncline = workout::adjustIncline,
                    onSetKmh = workout::setKmh,
                    onSetIncline = workout::setIncline,
                    bpm = bpm,
                    monitor = monitor,
                    onPulse = { picking = true },
                    video = walkPlayer?.let { player -> { ProgramVideo(player, Modifier.fillMaxSize()) } },
                    monitorPicker = if (picking) {
                        {
                            MonitorPicker(
                                viewModel.heartRate,
                                bluetooth,
                                onPause = workout::pause,
                                onPick = {
                                    viewModel.useMonitor(it)
                                    picking = false
                                },
                                onClose = { picking = false },
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        }
        is Screen.Results -> {
            ResultsScreen(
                summary = current.summary,
                saved = current.saved,
                guest = current.profileId == null,
                profile = household?.cards?.firstOrNull { it.profile.id == current.profileId }?.profile,
                onContinue = { viewModel.back() },
            )
        }
        is Screen.History -> {
            val profileId = current.profileId
            val sessions by remember(profileId) { viewModel.history(profileId) }.collectAsStateWithLifecycle(null)
            var openId by rememberSaveable(profileId) { mutableStateOf<Long?>(null) }
            // Keyed by the session they belong to, so a row never shows another one's samples.
            val loaded by produceState<Pair<Long, List<SampleRow>>?>(null, openId) {
                value = openId?.let { it to viewModel.samples(it) }
            }
            sessions?.let {
                HistoryScreen(
                    sessions = it,
                    openId = openId,
                    samples = loaded?.takeIf { (id, _) -> id == openId }?.second,
                    onToggle = { id -> openId = if (openId == id) null else id },
                    onBack = { viewModel.back() },
                )
            } ?: Box(Modifier.fillMaxSize().background(Palette.Sand))
        }
    }
}

/** Installed apps, read off the main thread: loading every icon takes a moment. */
@Composable
private fun rememberApps(refresh: Int, load: (PackageManager) -> List<LaunchableApp>): List<LaunchableApp> {
    val packageManager = LocalContext.current.packageManager
    val apps by produceState(emptyList(), packageManager, refresh) {
        value = withContext(Dispatchers.IO) { load(packageManager) }
    }
    return apps
}

/** Does nothing when the app was uninstalled since its tile was drawn. */
private fun Context.openApp(packageName: String) {
    packageManager.getLaunchIntentForPackage(packageName)?.let(::startActivity)
}
