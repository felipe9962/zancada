package app.zancada.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.zancada.R
import app.zancada.data.SampleRow
import app.zancada.data.Session
import app.zancada.ui.distance
import app.zancada.ui.sessionProgramName
import app.zancada.ui.theme.Palette
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val SideMargin = 56.dp
private val SeaMuted = Palette.Sea.copy(alpha = 0.72f)

/**
 * Every workout of a profile, newest first. Tapping one opens how it went: [samples] belong to
 * [openId] and are null while they load.
 */
@Composable
fun HistoryScreen(
    sessions: List<Session>,
    openId: Long?,
    samples: List<SampleRow>?,
    onToggle: (Long) -> Unit,
    onBack: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Palette.Sand)) {
        Header(onBack)
        if (sessions.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(SideMargin), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.no_sessions_yet), style = MaterialTheme.typography.headlineMedium, color = SeaMuted)
            }
        } else {
            val locale = LocalConfiguration.current.locales[0]
            val dayFormat = DateTimeFormatter.ofPattern("EEE d MMM", locale)
            LazyColumn(
                Modifier.windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)),
                contentPadding = PaddingValues(horizontal = SideMargin, vertical = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(sessions, key = { it.id }) { session ->
                    val open = session.id == openId
                    SessionCard(
                        session = session,
                        day = dayFormat.format(Instant.ofEpochMilli(session.startedAt).atZone(ZoneId.systemDefault())),
                        locale = locale,
                        open = open,
                        samples = if (open) samples else null,
                        onToggle = { onToggle(session.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun Header(onBack: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Palette.Sea)
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = SideMargin - 8.dp, end = SideMargin, top = 24.dp, bottom = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.size(64.dp),
            colors = IconButtonDefaults.iconButtonColors(containerColor = Palette.Foam.copy(alpha = 0.12f), contentColor = Palette.Foam),
        ) {
            Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back), modifier = Modifier.size(32.dp))
        }
        Text(
            stringResource(R.string.history_title),
            style = MaterialTheme.typography.displayMedium,
            color = Palette.Foam,
            modifier = Modifier.padding(start = 24.dp),
        )
    }
}

@Composable
private fun SessionCard(
    session: Session,
    day: String,
    locale: Locale,
    open: Boolean,
    samples: List<SampleRow>?,
    onToggle: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Palette.Foam),
    ) {
        Row(
            Modifier
                .testTag("session-row")
                .fillMaxWidth()
                .heightIn(min = 112.dp)
                .clickable(
                    onClickLabel = stringResource(if (open) R.string.action_hide_route else R.string.action_show_route),
                    onClick = onToggle,
                )
                .padding(start = 28.dp, end = 20.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(40.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(day, style = MaterialTheme.typography.headlineMedium, color = Palette.Sea, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    stringResource(sessionProgramName(session.programId)),
                    style = MaterialTheme.typography.bodyLarge,
                    color = SeaMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val figures = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum")
            Text(stringResource(R.string.duration_minutes, session.seconds / 60), style = figures, color = Palette.Sea)
            Text(distance(session.meters, session.estimated, locale), style = figures, color = Palette.Sea)
            Text(stringResource(R.string.ascent_meters, session.ascentM.roundToInt()), style = figures, color = SeaMuted)
            session.kcal?.let { Text(stringResource(R.string.kcal_amount, it), style = figures, color = SeaMuted) }
            Icon(
                painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = SeaMuted,
                modifier = Modifier
                    .size(28.dp)
                    .rotate(if (open) 90f else 0f),
            )
        }
        if (open && samples != null && samples.size >= 2) {
            Column(Modifier.padding(start = 28.dp, end = 28.dp, bottom = 24.dp)) {
                SessionRoute(samples, Modifier.fillMaxWidth().height(160.dp))
                Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    Legend(stringResource(R.string.history_speed), Palette.Coral, line = true)
                    Legend(stringResource(R.string.history_incline), Palette.Sea.copy(alpha = 0.25f), line = false)
                }
            }
        }
    }
}

/** A swatch drawn the way its series is: a line for the speed, a filled patch for the incline. */
@Composable
private fun Legend(label: String, color: Color, line: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(DpSize(28.dp, 16.dp))) {
            if (line) {
                drawLine(color, start = center.copy(x = 0f), end = center.copy(x = size.width), strokeWidth = 3.dp.toPx())
            } else {
                drawRect(color)
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = SeaMuted)
    }
}
