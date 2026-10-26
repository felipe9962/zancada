package app.zancada.ui.results

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.zancada.R
import app.zancada.data.Profile
import app.zancada.data.SaveResult
import app.zancada.ui.clockTime
import app.zancada.ui.components.Awning
import app.zancada.ui.components.Flag
import app.zancada.ui.components.ProfileDisc
import app.zancada.ui.components.UNFOLD_MILLIS
import app.zancada.ui.kilometres
import app.zancada.ui.theme.Palette
import app.zancada.ui.theme.ProfileColor
import app.zancada.workout.Summary
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val SideMargin = 56.dp
private val SandHeight = 232.dp
private val FoamMuted = Palette.Foam.copy(alpha = 0.8f)
private val SeaMuted = Palette.Sea.copy(alpha = 0.72f)

/** On a level up, how long the full old awning and its waving flag hold before the new level opens. */
private const val LEVEL_UP_HOLD_MILLIS = 700L

private enum class LevelUpStage { FILLING, WAVING, NEW_LEVEL }

/**
 * What the workout earned, on the sea: the XP, the awning filling from where it was, a new level
 * or place when there is one. What was done, on the sand. A guest's workout, or one too short to
 * keep, says it was not saved instead.
 */
@Composable
fun ResultsScreen(
    summary: Summary,
    saved: SaveResult?,
    guest: Boolean,
    profile: Profile?,
    onContinue: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Palette.Sea)
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(horizontal = SideMargin, vertical = 32.dp),
        ) {
            if (summary.error != null) ErrorLine()
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (profile != null) {
                    ProfileDisc(profile.animal, ProfileColor.of(profile.color).color, saved?.rankAfter)
                    Spacer(Modifier.width(56.dp))
                }
                Column {
                    when {
                        saved != null -> Earned(saved, ProfileColor.of(profile?.color.orEmpty()))
                        guest -> NotSaved(R.string.results_guest)
                        else -> NotSaved(R.string.results_too_short)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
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
            Totals(summary, Modifier.weight(1f))
            ContinueButton(onContinue)
        }
    }
}

/**
 * The awning fills from the XP before the workout to the XP after. On a level up the old level's
 * last segment fills first, the flag waves, and then the new level's awning opens from empty.
 */
@Composable
private fun Earned(saved: SaveResult, color: ProfileColor) {
    val levelUp = saved.after.level > saved.before.level
    var stage by remember { mutableStateOf(if (levelUp) LevelUpStage.FILLING else LevelUpStage.NEW_LEVEL) }
    LaunchedEffect(levelUp) {
        if (levelUp) {
            delay(UNFOLD_MILLIS.toLong())
            stage = LevelUpStage.WAVING
            delay(LEVEL_UP_HOLD_MILLIS)
            stage = LevelUpStage.NEW_LEVEL
        }
    }
    val xp = stringResource(R.string.xp_gained, saved.xp)
    if (levelUp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.results_level_up, saved.after.level), style = MaterialTheme.typography.displayLarge, color = Palette.Foam)
            Flag(
                cloth = color.color,
                size = 64.dp,
                pole = Palette.Foam,
                waving = stage != LevelUpStage.FILLING,
                modifier = Modifier.padding(start = 20.dp),
            )
        }
        Text(xp, style = MaterialTheme.typography.headlineMedium, color = Palette.Foam, modifier = Modifier.padding(top = 4.dp))
    } else {
        Text(xp, style = MaterialTheme.typography.displayLarge, color = Palette.Foam)
    }
    val newLevel = stage == LevelUpStage.NEW_LEVEL
    Awning(
        segments = 10,
        filled = if (newLevel) saved.after.filledSegments else 10,
        from = if (newLevel && levelUp) 0 else saved.before.filledSegments,
        color = color.color,
        stripe = color.stripe,
        segmentSize = DpSize(40.dp, 56.dp),
        gap = 6.dp,
        modifier = Modifier.padding(top = 24.dp),
    )
    Text(
        stringResource(R.string.xp_to_next_level, saved.after.xpToNext - saved.after.xpInLevel, saved.after.level + 1),
        style = MaterialTheme.typography.bodyLarge,
        color = FoamMuted,
        modifier = Modifier.padding(top = 12.dp),
    )
    rankMessage(saved.rankBefore, saved.rankAfter)?.let { message ->
        Text(
            when (message) {
                is RankMessage.Position -> stringResource(R.string.results_rank_position, stringResource(R.string.rank, message.rank))
                is RankMessage.Climb -> stringResource(R.string.results_rank_climb, stringResource(R.string.rank, message.rank))
            },
            style = MaterialTheme.typography.headlineMedium,
            color = Palette.Sun,
            modifier = Modifier.padding(top = 20.dp),
        )
    }
}

@Composable
private fun NotSaved(@StringRes text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.displayMedium, color = Palette.Foam)
}

@Composable
private fun ErrorLine() {
    Text(
        stringResource(R.string.results_error),
        style = MaterialTheme.typography.titleMedium,
        color = Palette.Foam,
        modifier = Modifier
            .clip(CircleShape)
            .background(Palette.Coral)
            .padding(horizontal = 24.dp, vertical = 12.dp),
    )
}

/**
 * Time, distance, climb and the kcal when there is a weight, each number with its unit on the
 * baseline. The pulse goes under them when there was a reading.
 */
@Composable
private fun Totals(summary: Summary, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val km = kilometres(summary.meters, locale)
    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(56.dp)) {
            Total(clockTime(summary.seconds), unit = null)
            Total(if (summary.estimated) stringResource(R.string.approximately, km) else km, stringResource(R.string.unit_km))
            Total(summary.ascentM.roundToInt().toString(), stringResource(R.string.unit_ascent))
            summary.kcal?.let { Total(it.toString(), stringResource(R.string.unit_kcal)) }
        }
        if (summary.averageBpm != null && summary.maxBpm != null) {
            Text(
                stringResource(R.string.results_pulse, summary.averageBpm, summary.maxBpm),
                style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                color = SeaMuted,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Composable
private fun Total(value: String, unit: String?) {
    Row {
        Text(
            value,
            style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"),
            color = Palette.Sea,
            modifier = Modifier.alignByBaseline(),
        )
        if (unit != null) {
            Text(
                unit,
                style = MaterialTheme.typography.bodyLarge,
                color = SeaMuted,
                modifier = Modifier.padding(start = 8.dp).alignByBaseline(),
            )
        }
    }
}

@Composable
private fun ContinueButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 96.dp).widthIn(min = 240.dp),
        shape = RoundedCornerShape(28.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Palette.Sun, contentColor = Palette.Sea),
        contentPadding = PaddingValues(start = 40.dp, end = 28.dp, top = 16.dp, bottom = 16.dp),
    ) {
        Text(stringResource(R.string.action_continue), style = MaterialTheme.typography.headlineMedium)
        Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, modifier = Modifier.padding(start = 8.dp).size(36.dp))
    }
}
