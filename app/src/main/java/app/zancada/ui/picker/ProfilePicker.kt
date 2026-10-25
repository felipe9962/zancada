package app.zancada.ui.picker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.zancada.R
import app.zancada.apps.LaunchableApp
import app.zancada.data.Household
import app.zancada.data.Profile
import app.zancada.data.ProfileCard
import app.zancada.ui.apps.AllAppsTile
import app.zancada.ui.apps.AppTile
import app.zancada.ui.apps.AppTileSize
import app.zancada.ui.components.Awning
import app.zancada.ui.components.ProfileDisc
import app.zancada.ui.components.WeekAwning
import app.zancada.ui.theme.Palette
import app.zancada.ui.theme.ProfileColor
import java.util.Date

private val SideMargin = 64.dp
private val ColumnWidth = 196.dp
private val DiscSize = 156.dp
private val SandHeight = 248.dp

/** Secondary text on the sea: foam, held back, still above 4.5:1. */
private val FoamMuted = Palette.Foam.copy(alpha = 0.8f)

/**
 * "Who's training?": the sea holds the household's discs, the sand below holds the apps for
 * just watching something.
 */
@Composable
fun ProfilePicker(
    household: Household,
    apps: List<LaunchableApp>,
    onProfileTap: (Long) -> Unit,
    onProfileLongPress: (Profile) -> Unit,
    onGuest: () -> Unit,
    onNewProfile: () -> Unit,
    onOpenApp: (String) -> Unit,
    onAllApps: () -> Unit,
    onSettings: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Sea(household, onProfileTap, onProfileLongPress, onGuest, onNewProfile, Modifier.weight(1f))
        Sand(apps, onOpenApp, onAllApps, onSettings)
    }
}

@Composable
private fun Sea(
    household: Household,
    onProfileTap: (Long) -> Unit,
    onProfileLongPress: (Profile) -> Unit,
    onGuest: () -> Unit,
    onNewProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(Palette.Sea)
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(top = 32.dp),
    ) {
        TopBar(household)
        // The gaps share whatever height the system bars leave, keeping the mock's 44:40:29 rhythm.
        Spacer(Modifier.weight(44f))
        Text(
            stringResource(R.string.picker_title),
            style = MaterialTheme.typography.displayLarge,
            color = Palette.Foam,
            modifier = Modifier.padding(horizontal = SideMargin),
        )
        Spacer(Modifier.weight(40f))
        LazyRow(
            modifier = Modifier.testTag("profile-row"),
            contentPadding = PaddingValues(horizontal = SideMargin),
            horizontalArrangement = Arrangement.spacedBy(40.dp),
        ) {
            items(household.cards, key = { it.profile.id }) { card ->
                ProfileItem(card, onTap = { onProfileTap(card.profile.id) }, onLongPress = { onProfileLongPress(card.profile) })
            }
            item(key = "guest") { GuestItem(onGuest) }
            item(key = "new") { NewProfileItem(onNewProfile) }
        }
        Spacer(Modifier.weight(29f))
    }
}

@Composable
private fun TopBar(household: Household) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = SideMargin),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge, color = Palette.Foam)
        Spacer(Modifier.weight(1f))
        val trained = household.weekDays.size
        val weekDescription = pluralStringResource(R.plurals.week_days_trained, trained, trained)
        Row(
            // One sentence for the whole week instead of seven loose day letters.
            Modifier.clearAndSetSemantics { contentDescription = weekDescription },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.week_at_home), style = MaterialTheme.typography.bodySmall, color = FoamMuted)
            WeekAwning(household.weekDays)
        }
        Spacer(Modifier.width(32.dp))
        Text(
            rememberTimeOfDay(),
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            color = Palette.Foam,
        )
    }
}

@Composable
private fun ProfileItem(card: ProfileCard, onTap: () -> Unit, onLongPress: () -> Unit) {
    val color = ProfileColor.of(card.profile.color)
    Column(
        Modifier
            .width(ColumnWidth)
            .combinedClickable(
                onClickLabel = stringResource(R.string.action_train),
                onLongClickLabel = stringResource(R.string.action_edit_profile),
                onLongClick = onLongPress,
                onClick = onTap,
            ),
    ) {
        ProfileDisc(card.profile.animal, color.color, card.rank, size = DiscSize)
        Name(card.profile.name)
        Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
        Awning(
            segments = 10,
            filled = card.level.filledSegments,
            color = color.color,
            stripe = color.stripe,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun GuestItem(onGuest: () -> Unit) {
    PlaceholderItem(
        name = stringResource(R.string.guest),
        hint = stringResource(R.string.guest_hint),
        icon = R.drawable.ic_directions_walk,
        iconSize = 64.dp,
        onClick = onGuest,
        drawDisc = {
            val stroke = 3.dp.toPx()
            drawCircle(
                color = FoamMuted,
                radius = (size.minDimension - stroke) / 2,
                style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12.dp.toPx(), 8.dp.toPx()))),
            )
        },
    )
}

@Composable
private fun NewProfileItem(onNewProfile: () -> Unit) {
    PlaceholderItem(
        name = stringResource(R.string.profile_new),
        hint = stringResource(R.string.profile_new_hint),
        icon = R.drawable.ic_add,
        iconSize = 72.dp,
        onClick = onNewProfile,
        drawDisc = { drawCircle(Palette.Foam.copy(alpha = 0.12f)) },
    )
}

@Composable
private fun PlaceholderItem(name: String, hint: String, icon: Int, iconSize: Dp, onClick: () -> Unit, drawDisc: DrawScope.() -> Unit) {
    Column(Modifier.width(ColumnWidth).clickable(onClick = onClick)) {
        Box(Modifier.size(DiscSize).drawBehind(drawDisc), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, tint = Palette.Foam, modifier = Modifier.size(iconSize))
        }
        Name(name)
        Text(hint, style = MaterialTheme.typography.bodyMedium, color = FoamMuted, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun Name(name: String) {
    Text(
        name,
        style = MaterialTheme.typography.titleLarge,
        color = Palette.Foam,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 16.dp),
    )
}

@Composable
private fun Sand(apps: List<LaunchableApp>, onOpenApp: (String) -> Unit, onAllApps: () -> Unit, onSettings: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Palette.Sand)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .height(SandHeight)
            .padding(start = SideMargin, end = SideMargin, top = 30.dp),
    ) {
        Text(stringResource(R.string.just_watching), style = MaterialTheme.typography.headlineMedium, color = Palette.Sea)
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            // The apps scroll sideways when there are more than fit, so the settings button keeps its place.
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                apps.forEach { app -> AppTile(app, onClick = { onOpenApp(app.packageName) }) }
                AllAppsTile(onAllApps)
            }
            Button(
                onClick = onSettings,
                // Centred on the icons rather than on the labels under them.
                modifier = Modifier.padding(top = (AppTileSize - 64.dp) / 2).height(64.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Sea, contentColor = Palette.Sand),
                contentPadding = PaddingValues(horizontal = 28.dp),
            ) {
                Icon(painterResource(R.drawable.ic_settings), contentDescription = null, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.android_settings), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** The time of day in the system's 12 or 24 hour format, kept current by the system's minute tick. */
@Composable
private fun rememberTimeOfDay(): String {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                now = System.currentTimeMillis()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        now = System.currentTimeMillis()
        onDispose { context.unregisterReceiver(receiver) }
    }
    return DateFormat.getTimeFormat(context).format(Date(now))
}
