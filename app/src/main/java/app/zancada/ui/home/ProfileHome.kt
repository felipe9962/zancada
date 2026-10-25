package app.zancada.ui.home

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.zancada.R
import app.zancada.data.ProfileCard
import app.zancada.data.Session
import app.zancada.programs.Caps
import app.zancada.programs.Program
import app.zancada.ui.components.Awning
import app.zancada.ui.components.IntensityFlag
import app.zancada.ui.components.ProfileDisc
import app.zancada.ui.programName
import app.zancada.ui.programTagline
import app.zancada.ui.sessionProgramName
import app.zancada.ui.theme.Palette
import app.zancada.ui.theme.ProfileColor
import app.zancada.workout.QUICK_START
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private val SeaWidth = 440.dp
private val SideMargin = 56.dp
private val DiscSize = 112.dp
private val FoamMuted = Palette.Foam.copy(alpha = 0.8f)
private val SeaMuted = Palette.Sea.copy(alpha = 0.72f)

/**
 * A profile's home, or the guest's when [card] is null: who is training on the sea side,
 * what to train on the sand side, quick start first.
 */
@Composable
fun ProfileHome(
    card: ProfileCard?,
    recent: List<Session>,
    programs: List<Program>,
    onQuickStart: () -> Unit,
    onProgram: (Program) -> Unit,
    onProgress: () -> Unit,
    onBack: () -> Unit,
) {
    Row(Modifier.fillMaxSize()) {
        SeaPanel(onBack) {
            if (card == null) GuestSummary() else ProfileSummary(card, recent, onProgress)
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(Palette.Sand)
                .windowInsetsPadding(WindowInsets.systemBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SideMargin, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            QuickStartCard(onQuickStart)
            Spacer(Modifier.height(12.dp))
            programs.forEach { program -> ProgramRow(program, onClick = { onProgram(program) }) }
        }
    }
}

/** Scrolls only when a large font scale no longer fits; otherwise the content sits centred. */
@Composable
private fun SeaPanel(onBack: () -> Unit, content: @Composable () -> Unit) {
    BoxWithConstraints(
        Modifier
            .width(SeaWidth)
            .fillMaxHeight()
            .background(Palette.Sea)
            .windowInsetsPadding(WindowInsets.systemBars),
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(start = SideMargin - 8.dp, end = 40.dp, top = 24.dp, bottom = 24.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(64.dp),
                colors = IconButtonDefaults.iconButtonColors(containerColor = Palette.Foam.copy(alpha = 0.12f), contentColor = Palette.Foam),
            ) {
                Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back), modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.weight(1f))
            Column(Modifier.padding(start = 8.dp)) { content() }
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun ProfileSummary(card: ProfileCard, recent: List<Session>, onProgress: () -> Unit) {
    val color = ProfileColor.of(card.profile.color)
    ProfileDisc(card.profile.animal, color.color, card.rank, size = DiscSize)
    Hello(stringResource(R.string.home_hello, card.profile.name))
    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val locale = LocalConfiguration.current.locales[0]
        Text(
            stringResource(R.string.level).uppercase(locale),
            style = MaterialTheme.typography.labelMedium,
            color = FoamMuted,
            modifier = Modifier.alignByBaseline(),
        )
        Text(
            card.level.level.toString(),
            style = MaterialTheme.typography.displayMedium,
            color = Palette.Foam,
            modifier = Modifier.alignByBaseline(),
        )
    }
    // Entering the profile is the moment its awning unfolds.
    Awning(
        segments = 10,
        filled = card.level.filledSegments,
        color = color.color,
        stripe = color.stripe,
        unfold = true,
        segmentSize = DpSize(24.dp, 34.dp),
        gap = 4.dp,
        modifier = Modifier.padding(top = 12.dp),
    )
    Text(
        stringResource(R.string.xp_to_next_level, card.level.xpToNext - card.level.xpInLevel, card.level.level + 1),
        style = MaterialTheme.typography.bodyMedium,
        color = FoamMuted,
        modifier = Modifier.padding(top = 10.dp),
    )
    if (card.streak > 0) {
        Text(
            pluralStringResource(R.plurals.streak_weeks, card.streak, card.streak),
            style = MaterialTheme.typography.bodyLarge,
            color = Palette.Foam,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
    Progress(card.weekSeconds, recent, onProgress, Modifier.padding(top = 28.dp))
}

@Composable
private fun GuestSummary() {
    Box(Modifier.size(DiscSize), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = 3.dp.toPx()
            drawCircle(
                color = FoamMuted,
                radius = (size.minDimension - stroke) / 2,
                style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12.dp.toPx(), 8.dp.toPx()))),
            )
        }
        Icon(painterResource(R.drawable.ic_directions_walk), contentDescription = null, tint = Palette.Foam, modifier = Modifier.size(56.dp))
    }
    Hello(stringResource(R.string.home_hello_guest))
    Text(
        stringResource(R.string.home_guest_caps, Caps.GUEST_MAX_KMH.toInt(), Caps.GUEST_MAX_INCLINE.toInt()),
        style = MaterialTheme.typography.bodyLarge,
        color = FoamMuted,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun Hello(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.displayMedium,
        color = Palette.Foam,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 20.dp),
    )
}

@Composable
private fun Progress(weekSeconds: Int, recent: List<Session>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Palette.Foam.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.your_progress),
                style = MaterialTheme.typography.titleMedium,
                color = Palette.Foam,
                modifier = Modifier.weight(1f),
            )
            Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = Palette.Foam, modifier = Modifier.size(28.dp))
        }
        Text(
            stringResource(R.string.week_minutes, weekSeconds / 60),
            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
            color = Palette.Foam,
            modifier = Modifier.padding(top = 4.dp),
        )
        if (recent.isEmpty()) {
            Text(
                stringResource(R.string.no_sessions_yet),
                style = MaterialTheme.typography.bodyMedium,
                color = FoamMuted,
                modifier = Modifier.padding(top = 8.dp),
            )
        } else {
            val context = LocalContext.current
            recent.forEach { session ->
                Text(
                    stringResource(
                        R.string.session_line,
                        context.dayLabel(session.startedAt),
                        stringResource(sessionProgramName(session.programId)),
                        stringResource(R.string.duration_minutes, session.seconds / 60),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = FoamMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun QuickStartCard(onClick: () -> Unit) {
    Row(
        Modifier
            .testTag("quick-start")
            .fillMaxWidth()
            .height(176.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(Palette.Sea)
            .clickable(onClickLabel = stringResource(R.string.action_train), onClick = onClick)
            .padding(horizontal = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(programName(QUICK_START)),
                style = MaterialTheme.typography.displayMedium,
                color = Palette.Foam,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(programTagline(QUICK_START)),
                style = MaterialTheme.typography.bodyLarge,
                color = FoamMuted,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Box(Modifier.size(104.dp).background(Palette.Sun, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_play_arrow), contentDescription = null, tint = Palette.Sea, modifier = Modifier.size(56.dp))
        }
    }
}

@Composable
private fun ProgramRow(program: Program, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 96.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Palette.Foam)
            .clickable(onClickLabel = stringResource(R.string.action_train), onClick = onClick)
            .padding(start = 28.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IntensityFlag(program.intensity, size = 40.dp, pole = Palette.Sea)
        Column(
            Modifier
                .weight(1f)
                .padding(start = 24.dp, end = 16.dp),
        ) {
            Text(
                stringResource(programName(program.id)),
                style = MaterialTheme.typography.headlineMedium,
                color = Palette.Sea,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(programTagline(program.id)),
                style = MaterialTheme.typography.bodyMedium,
                color = SeaMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            stringResource(R.string.duration_minutes, program.durationS / 60),
            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
            color = Palette.Sea,
        )
        Icon(
            painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = SeaMuted,
            modifier = Modifier
                .padding(start = 12.dp)
                .size(28.dp),
        )
    }
}

/** "Today", "Yesterday", or a short date with its weekday. */
private fun Context.dayLabel(epochMillis: Long): String {
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when (day) {
        today -> getString(R.string.today)
        today.minusDays(1) -> getString(R.string.yesterday)
        else -> DateUtils.formatDateTime(
            this,
            epochMillis,
            DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL or DateUtils.FORMAT_NO_YEAR,
        )
    }
}
