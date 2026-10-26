package app.zancada.ui.workout

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.zancada.R
import app.zancada.heartrate.MonitorStatus
import app.zancada.programs.Program
import app.zancada.treadmill.Phase
import app.zancada.treadmill.TreadmillKind
import app.zancada.treadmill.TreadmillState
import app.zancada.ui.clockTime
import app.zancada.ui.compact
import app.zancada.ui.components.IntensityFlag
import app.zancada.ui.distance
import app.zancada.ui.programName
import app.zancada.ui.programTagline
import app.zancada.ui.theme.Palette
import app.zancada.workout.PauseReason
import app.zancada.workout.QUICK_START
import app.zancada.workout.WorkoutPlayer
import app.zancada.workout.WorkoutState
import java.util.Locale
import kotlin.math.roundToInt

private val SideMargin = 56.dp
private val SandHeight = 232.dp
private val BannerHeight = 72.dp
private val FoamMuted = Palette.Foam.copy(alpha = 0.8f)
private val FoamTint = Palette.Foam.copy(alpha = 0.14f)
private val SeaMuted = Palette.Sea.copy(alpha = 0.72f)

/**
 * The workout, readable at arm's length from the belt: time in the middle, speed and incline on
 * either side with their buttons, the route on the sand. STOP never moves, and the pause keeps
 * its buttons far from it, so a second press on STOP cannot resume. [monitorPicker], when given,
 * takes the readouts' place while the belt runs, below the notice of a coming change; a pause
 * takes over from it.
 */
@Composable
fun WorkoutScreen(
    state: WorkoutState,
    program: Program?,
    kind: TreadmillKind,
    stopHint: Boolean,
    onStop: () -> Unit,
    onResume: () -> Unit,
    onFinish: () -> Unit,
    onKmh: (Float) -> Unit,
    onIncline: (Float) -> Unit,
    bpm: Int?,
    monitor: MonitorStatus,
    onPulse: () -> Unit,
    monitorPicker: (@Composable () -> Unit)?,
) {
    val paused = state.pause != null || state.treadmill.phase == Phase.PAUSED
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Palette.Sea)
                    .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(horizontal = SideMargin, vertical = 24.dp),
            ) {
                if (paused) {
                    PausedPanel(state.pause ?: PauseReason.USER, state.treadmill, state.kcal, kind, onResume, onFinish)
                } else if (monitorPicker != null) {
                    Column(Modifier.fillMaxSize()) {
                        Banners(state, kind)
                        Box(Modifier.weight(1f).fillMaxWidth()) { monitorPicker() }
                    }
                } else {
                    RunningPanel(state, kind, bpm, monitor, onKmh, onIncline, onPulse)
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Palette.Sand)
                    .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .height(SandHeight)
                    .padding(horizontal = SideMargin, vertical = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Route(state, program, Modifier.weight(1f))
                if (!paused) {
                    Spacer(Modifier.width(48.dp))
                    StopButton(onStop)
                }
            }
        }
        AnimatedVisibility(
            visible = stopHint && !paused,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(300)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.End))
                .padding(end = SideMargin, bottom = SandHeight + 12.dp),
        ) {
            Text(
                stringResource(R.string.stop_hint),
                style = MaterialTheme.typography.headlineMedium,
                color = Palette.Sea,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Palette.Foam)
                    .padding(horizontal = 28.dp, vertical = 14.dp),
            )
        }
    }
}

@Composable
private fun RunningPanel(
    state: WorkoutState,
    kind: TreadmillKind,
    bpm: Int?,
    monitor: MonitorStatus,
    onKmh: (Float) -> Unit,
    onIncline: (Float) -> Unit,
    onPulse: () -> Unit,
) {
    val belt = state.treadmill
    val locale = LocalConfiguration.current.locales[0]
    Column(Modifier.fillMaxSize()) {
        Banners(state, kind)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Row(Modifier.fillMaxWidth()) {
                Setting(
                    value = decimal(belt.kmh, locale),
                    unit = stringResource(R.string.unit_kmh),
                    lowerDescription = stringResource(R.string.speed_down),
                    raiseDescription = stringResource(R.string.speed_up),
                    onLower = { onKmh(-WorkoutPlayer.KMH_STEP) },
                    onRaise = { onKmh(WorkoutPlayer.KMH_STEP) },
                    modifier = Modifier.weight(1f).alignByBaseline(),
                )
                Column(Modifier.weight(1.4f).alignByBaseline(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Reading(clockTime(belt.seconds), unit = null, maxSize = 152.sp)
                    Text(
                        withKcal(distance(belt.meters, estimated = kind != TreadmillKind.REAL, locale), state.kcal),
                        style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                        color = FoamMuted,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    PulsePill(bpm, monitor, onPulse, Modifier.padding(top = 20.dp))
                }
                Setting(
                    value = decimal(belt.incline, locale),
                    unit = stringResource(R.string.unit_percent),
                    lowerDescription = stringResource(R.string.incline_down),
                    raiseDescription = stringResource(R.string.incline_up),
                    onLower = { onIncline(-WorkoutPlayer.INCLINE_STEP) },
                    onRaise = { onIncline(WorkoutPlayer.INCLINE_STEP) },
                    modifier = Modifier.weight(1f).alignByBaseline(),
                )
            }
        }
    }
}

/**
 * The notice of a coming change, or in guide mode what to set: whatever else fills the blue zone,
 * this row stays above it, so nobody is surprised by the belt.
 */
@Composable
private fun Banners(state: WorkoutState, kind: TreadmillKind) {
    val belt = state.treadmill
    val locale = LocalConfiguration.current.locales[0]
    Row(Modifier.fillMaxWidth().height(BannerHeight), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            val notice = state.notice
            // The coming change matters more than the current one, which is already on the readouts.
            if (notice != null) {
                Banner(
                    stringResource(R.string.notice_in, notice.inSeconds, compact(notice.kmh, locale), compact(notice.incline, locale)),
                    Palette.Sun,
                )
            } else if (kind == TreadmillKind.GUIDE) {
                Banner(stringResource(R.string.guide_set, compact(belt.kmh, locale), compact(belt.incline, locale)), Palette.Foam)
            }
        }
        if (kind == TreadmillKind.SIMULATED) {
            Text(
                stringResource(R.string.simulation_chip),
                style = MaterialTheme.typography.bodyLarge,
                color = FoamMuted,
                modifier = Modifier
                    .padding(start = 24.dp)
                    .border(1.5.dp, FoamMuted, CircleShape)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }
    }
}

/** The pulse, or what stands in its way. A tap always opens the list of monitors, to pick or to change one. */
@Composable
private fun PulsePill(bpm: Int?, monitor: MonitorStatus, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val following = monitor is MonitorStatus.Searching || monitor is MonitorStatus.Connected
    val text = when (monitor) {
        MonitorStatus.None, MonitorStatus.NoPermission -> stringResource(R.string.pulse)
        is MonitorStatus.Searching, is MonitorStatus.Connected -> bpm?.toString() ?: stringResource(R.string.pulse_no_reading)
        MonitorStatus.BluetoothOff -> stringResource(R.string.pulse_bluetooth_off)
        MonitorStatus.Unavailable -> stringResource(R.string.pulse_no_bluetooth)
    }
    Row(
        modifier
            .heightIn(min = 64.dp)
            .clip(CircleShape)
            .background(FoamTint)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(R.drawable.ic_favorite),
            // Beside a bare number, the heart is what says it is the pulse.
            contentDescription = if (following) stringResource(R.string.pulse) else null,
            tint = if (bpm != null && following) Palette.Foam else FoamMuted,
            modifier = Modifier.size(32.dp),
        )
        Text(
            text,
            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
            color = Palette.Foam,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

@Composable
private fun Banner(text: String, color: Color) {
    Text(
        text,
        style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
        color = Palette.Sea,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(CircleShape)
            .background(color)
            .padding(horizontal = 28.dp, vertical = 10.dp),
    )
}

@Composable
private fun Setting(
    value: String,
    unit: String,
    lowerDescription: String,
    raiseDescription: String,
    onLower: () -> Unit,
    onRaise: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Reading(value, unit, maxSize = 112.sp)
        Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StepButton(R.drawable.ic_remove, lowerDescription, onLower)
            StepButton(R.drawable.ic_add, raiseDescription, onRaise)
        }
    }
}

/** A big number that shrinks to fit its column rather than wrap, with its unit on the baseline. */
@Composable
private fun Reading(value: String, unit: String?, maxSize: TextUnit) {
    Row(Modifier.padding(horizontal = 8.dp)) {
        BasicText(
            value,
            style = MaterialTheme.typography.displayLarge.copy(color = Palette.Foam, fontFeatureSettings = "tnum", lineHeight = 1.1.em),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 40.sp, maxFontSize = maxSize),
            modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
        )
        if (unit != null) {
            Text(
                unit,
                style = MaterialTheme.typography.titleLarge,
                color = FoamMuted,
                modifier = Modifier.padding(start = 10.dp).alignByBaseline(),
            )
        }
    }
}

@Composable
private fun StepButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit) {
    FilledIconButton(
        onClick = onClick,
        modifier = Modifier.size(width = 120.dp, height = 96.dp),
        shape = RoundedCornerShape(28.dp),
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = FoamTint, contentColor = Palette.Foam),
    ) {
        Icon(painterResource(icon), contentDescription = description, modifier = Modifier.size(44.dp))
    }
}

@Composable
private fun StopButton(onClick: () -> Unit) {
    Box(
        Modifier
            .size(width = 280.dp, height = 136.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(Palette.Coral)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(R.string.stop),
            style = MaterialTheme.typography.displayMedium.copy(fontSize = 64.sp, lineHeight = 64.sp, letterSpacing = 0.04.em),
            color = Palette.Foam,
        )
    }
}

@Composable
private fun PausedPanel(
    reason: PauseReason,
    belt: TreadmillState,
    kcal: Float?,
    kind: TreadmillKind,
    onResume: () -> Unit,
    onFinish: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(reason.text),
            style = MaterialTheme.typography.displayLarge,
            color = Palette.Foam,
            textAlign = TextAlign.Center,
        )
        Text(
            withKcal(
                stringResource(R.string.pause_totals, clockTime(belt.seconds), distance(belt.meters, estimated = kind != TreadmillKind.REAL, locale)),
                kcal,
            ),
            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
            color = FoamMuted,
            modifier = Modifier.padding(top = 12.dp),
        )
        Row(Modifier.padding(top = 48.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            // Three hours is the limit: the only way on is to finish. Without the key the belt cannot run.
            if (reason != PauseReason.TIME_LIMIT && reason != PauseReason.SAFETY_KEY) {
                PauseButton(R.string.action_resume, R.drawable.ic_play_arrow, Palette.Sun, Palette.Sea, onResume)
            }
            PauseButton(R.string.action_finish, icon = null, FoamTint, Palette.Foam, onFinish)
        }
    }
}

@Composable
private fun PauseButton(@StringRes text: Int, @DrawableRes icon: Int?, container: Color, content: Color, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 96.dp).widthIn(min = 240.dp),
        shape = RoundedCornerShape(28.dp),
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
        contentPadding = PaddingValues(horizontal = 40.dp, vertical = 16.dp),
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.padding(end = 12.dp).size(36.dp))
        }
        Text(stringResource(text), style = MaterialTheme.typography.headlineMedium)
    }
}

/** The program's route on the sand, or the quick start's name when there is no route. */
@Composable
private fun Route(state: WorkoutState, program: Program?, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxHeight(), verticalArrangement = Arrangement.Center) {
        if (program == null) {
            Text(stringResource(programName(QUICK_START)), style = MaterialTheme.typography.headlineLarge, color = Palette.Sea)
            Text(
                stringResource(programTagline(QUICK_START)),
                style = MaterialTheme.typography.bodyLarge,
                color = SeaMuted,
                modifier = Modifier.padding(top = 4.dp),
            )
        } else {
            val locale = LocalConfiguration.current.locales[0]
            val segment = state.segment
            Row(verticalAlignment = Alignment.CenterVertically) {
                IntensityFlag(program.intensity, size = 32.dp, pole = Palette.Sea)
                Text(
                    stringResource(programName(program.id)),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Palette.Sea,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 16.dp, end = 16.dp),
                )
                if (segment != null) {
                    Text(
                        stringResource(
                            R.string.workout_stage,
                            stringResource(R.string.workout_segment, segment + 1, program.segments.size),
                            stringResource(R.string.workout_total_left, clockTime(state.totalRemainingS ?: 0)),
                        ),
                        style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                        color = Palette.Sea,
                    )
                }
            }
            ElevationProfile(
                program,
                elapsedS = state.treadmill.seconds,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 12.dp),
            )
            if (segment != null) {
                val next = program.segments.getOrNull(segment + 1)
                Text(
                    if (next == null) {
                        stringResource(R.string.workout_last_segment)
                    } else {
                        stringResource(
                            R.string.workout_next,
                            compact(next.kmh, locale),
                            compact(next.incline, locale),
                            clockTime(state.segmentRemainingS ?: 0),
                        )
                    },
                    style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                    color = SeaMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@get:StringRes
private val PauseReason.text: Int
    get() = when (this) {
        PauseReason.USER -> R.string.pause_user
        PauseReason.BOARD -> R.string.pause_board
        PauseReason.TIME_LIMIT -> R.string.pause_time_limit
        PauseReason.SAFETY_KEY -> R.string.pause_safety_key
    }

/** [text] followed by the kcal, when the profile has a weight to count them. */
@Composable
private fun withKcal(text: String, kcal: Float?): String =
    if (kcal == null) text else stringResource(R.string.with_kcal, text, kcal.roundToInt())

/** Always one decimal, so a readout keeps its width as it changes: "5,0". */
private fun decimal(value: Float, locale: Locale): String = "%.1f".format(locale, value)
