package app.zancada

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.zancada.heartrate.MonitorStatus
import app.zancada.programs.Caps
import app.zancada.programs.WalkVideos
import app.zancada.programs.parsePrograms
import app.zancada.treadmill.Phase
import app.zancada.treadmill.TreadmillKind
import app.zancada.treadmill.TreadmillState
import app.zancada.ui.theme.ZancadaTheme
import app.zancada.ui.workout.ProgramVideo
import app.zancada.ui.workout.rememberWalkPlayer
import app.zancada.ui.workout.WorkoutScreen
import app.zancada.workout.WorkoutState

/**
 * Debug only: a program's workout screen with its walk, fed made-up readings and never the belt.
 * `am start -n app.zancada/.WalkPreviewActivity --es program beach --ef kmh 4.5 --ez paused false`
 */
class WalkPreviewActivity : ComponentActivity() {
    private val kmh = mutableFloatStateOf(4.5f)
    private val paused = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        apply(intent)
        val programId = intent.getStringExtra("program") ?: "beach"
        val program = parsePrograms(assets.open("programs.json").bufferedReader().readText()).first { it.id == programId }
        setContent {
            val speed by kmh
            val stopped by paused
            var gone by remember { mutableStateOf(false) }
            val walk = rememberWalkPlayer(WalkVideos.idFor(program.id)?.takeUnless { gone }, onUnavailable = { gone = true })
            val walking = !stopped && WalkVideos.moving(speed)
            LaunchedEffect(walk, walking, speed) { walk?.want(walking, WalkVideos.rate(speed)) }
            val state = WorkoutState(
                treadmill = TreadmillState(if (stopped) Phase.PAUSED else Phase.RUNNING, speed, 0.5f, 1082, 1310f),
                segment = 1,
                segmentRemainingS = 418,
                totalRemainingS = 418 + 720 + 240,
                kcal = 71f,
                kmhTarget = speed,
                inclineTarget = 0.5f,
            )
            ZancadaTheme {
                WorkoutScreen(
                    state = state, program = program, kind = TreadmillKind.REAL, caps = Caps(1.5f, 20f, -3f, 12f),
                    stopHint = false, onStop = { paused.value = true }, onResume = { paused.value = false }, onFinish = ::finish,
                    onKmh = { kmh.floatValue += it }, onIncline = {}, onSetKmh = { kmh.floatValue = it }, onSetIncline = {},
                    bpm = 112, monitor = MonitorStatus.None, onPulse = {}, monitorPicker = null,
                    video = walk?.let { player -> { ProgramVideo(player, Modifier.fillMaxSize()) } },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        apply(intent)
    }

    private fun apply(intent: Intent) {
        kmh.floatValue = intent.getFloatExtra("kmh", kmh.floatValue)
        paused.value = intent.getBooleanExtra("paused", paused.value)
    }
}
