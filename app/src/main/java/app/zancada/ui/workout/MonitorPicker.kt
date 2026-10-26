package app.zancada.ui.workout

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_SCAN
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zancada.R
import app.zancada.heartrate.HeartRateMonitor
import app.zancada.heartrate.MonitorDevice
import app.zancada.heartrate.MonitorStatus
import app.zancada.heartrate.NearbyMonitor
import app.zancada.heartrate.pickMonitor
import app.zancada.ui.theme.Palette

private val BLUETOOTH_PERMISSIONS = arrayOf(BLUETOOTH_SCAN, BLUETOOTH_CONNECT)

/** Signal at or above which a monitor is close, and at or above which it is still in reach, in dBm. */
private const val STRONG_RSSI = -60
private const val FAIR_RSSI = -75

private val FoamMuted = Palette.Foam.copy(alpha = 0.8f)
private val FoamTint = Palette.Foam.copy(alpha = 0.14f)

/**
 * The heart rate monitors around, to pick the one to follow. It scans while shown. It takes the
 * readouts' place on the workout screen, so STOP stays where it was, and it puts nothing over the
 * running belt: a permission or Bluetooth that is missing comes through [access] once [onPause]
 * has stopped the belt.
 */
@Composable
fun MonitorPicker(
    heartRate: HeartRateMonitor,
    access: BluetoothAccess,
    onPause: () -> Unit,
    onPick: (MonitorDevice) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val status by heartRate.status.collectAsStateWithLifecycle()
    val nearby by heartRate.nearby.collectAsStateWithLifecycle()
    DisposableEffect(heartRate) {
        heartRate.startScan()
        onDispose { heartRate.stopScan() }
    }
    BackHandler(onBack = onClose)

    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.monitor_title), style = MaterialTheme.typography.headlineLarge, color = Palette.Foam)
                Text(
                    stringResource(R.string.monitor_hint),
                    style = MaterialTheme.typography.bodyLarge,
                    color = FoamMuted,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            PanelButton(R.string.action_close, FoamTint, Palette.Foam, onClose)
        }
        Column(Modifier.fillMaxWidth().weight(1f).padding(top = 24.dp)) {
            when (status) {
                MonitorStatus.BluetoothOff -> Blocked(R.string.monitor_bluetooth_off, R.string.monitor_pause_and_turn_on) {
                    onPause()
                    access.turnOn()
                }
                MonitorStatus.NoPermission -> Blocked(R.string.monitor_no_permission, R.string.monitor_pause_and_allow) {
                    onPause()
                    access.allow()
                }
                MonitorStatus.Unavailable -> Blocked(R.string.monitor_no_bluetooth, action = null, onAction = {})
                else -> Nearby(status, nearby, onPick)
            }
        }
    }
}

@Composable
private fun Nearby(status: MonitorStatus, nearby: List<NearbyMonitor>, onPick: (MonitorDevice) -> Unit) {
    if (nearby.isEmpty()) {
        Text(stringResource(R.string.monitor_searching), style = MaterialTheme.typography.headlineMedium, color = FoamMuted)
        return
    }
    val followed = when (status) {
        is MonitorStatus.Connected -> status.device
        is MonitorStatus.Searching -> status.device
        else -> null
    }
    // The one the monitor would connect to, which may be under a new address since last time.
    val followedAddress = followed?.let { pickMonitor(it, nearby)?.device?.address }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(nearby, key = { it.device.address }) { monitor ->
            val state = when {
                monitor.device.address != followedAddress -> null
                status is MonitorStatus.Connected -> R.string.monitor_connected
                else -> R.string.monitor_connecting
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 88.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(FoamTint)
                    .clickable(role = Role.Button) { onPick(monitor.device) }
                    .padding(horizontal = 28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    monitor.device.name,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Palette.Foam,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 24.dp),
                )
                Text(
                    stringResource(state ?: signal(monitor.rssi)),
                    style = MaterialTheme.typography.titleLarge,
                    color = if (state == null) FoamMuted else Palette.Sun,
                )
            }
        }
    }
}

/** Why there is no list, and the way out when there is one. */
@Composable
private fun Blocked(@StringRes message: Int, @StringRes action: Int?, onAction: () -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(message),
            style = MaterialTheme.typography.headlineMedium,
            color = Palette.Foam,
            textAlign = TextAlign.Center,
        )
        if (action != null) {
            PanelButton(action, Palette.Sun, Palette.Sea, onAction, Modifier.padding(top = 32.dp))
        }
    }
}

@Composable
private fun PanelButton(@StringRes text: Int, container: Color, content: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 80.dp).widthIn(min = 200.dp),
        shape = RoundedCornerShape(28.dp),
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
        contentPadding = PaddingValues(horizontal = 36.dp, vertical = 12.dp),
    ) {
        Text(stringResource(text), style = MaterialTheme.typography.headlineMedium)
    }
}

@StringRes
private fun signal(rssi: Int): Int = when {
    rssi >= STRONG_RSSI -> R.string.signal_strong
    rssi >= FAIR_RSSI -> R.string.signal_fair
    else -> R.string.signal_weak
}

/** The way to the Bluetooth permissions and to Bluetooth itself; both take the screen for a moment. */
class BluetoothAccess(val allow: () -> Unit, val turnOn: () -> Unit)

/**
 * Asks for the Bluetooth permissions, or opens Zancada's settings once Android no longer asks.
 * It belongs above the picker, which the pause takes away while the answer is on its way. The
 * monitor sees a yes the next time the picker opens.
 */
@Composable
fun rememberBluetoothAccess(): BluetoothAccess {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val permissions = rememberLauncherForActivityResult(RequestMultiplePermissions()) { answers ->
        // After a second no, Android answers for the user without asking, and only the settings can change it.
        val refused = answers.values.any { !it }
        if (refused && activity?.shouldShowRequestPermissionRationale(BLUETOOTH_SCAN) == false) {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
            )
        }
    }
    return remember(context, permissions) {
        BluetoothAccess(
            allow = { permissions.launch(BLUETOOTH_PERMISSIONS) },
            turnOn = { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
        )
    }
}
