package app.zancada.ui

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_SCAN
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import app.zancada.heartrate.FakeHeartRateMonitor
import app.zancada.heartrate.MonitorDevice
import app.zancada.heartrate.MonitorStatus
import app.zancada.heartrate.NearbyMonitor
import app.zancada.ui.theme.ZancadaTheme
import app.zancada.ui.workout.BluetoothAccess
import app.zancada.ui.workout.MonitorPicker
import app.zancada.ui.workout.rememberBluetoothAccess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "+es")
class MonitorPickerTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val application = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val heartRate = FakeHeartRateMonitor()
    private val strap = MonitorDevice("Polar H10 7A21", "C4:7A:21:00:00:01")
    private val watch = MonitorDevice("Forerunner 265", "D1:22:33:44:55:66")

    private var picked: MonitorDevice? = null
    private var open by mutableStateOf(true)

    /** What the picker did to the belt and the system, in order. */
    private val events = mutableListOf<String>()
    private val access = BluetoothAccess(allow = { events += "allow" }, turnOn = { events += "turn on" })

    /** What the picker asked the system for; the answer is [granting]. */
    private val requested = mutableListOf<String>()
    private var granting = true
    private val registry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
            @Suppress("UNCHECKED_CAST")
            val permissions = (input as Array<String>).toList()
            requested += permissions
            if (granting) shadowOf(application).grantPermissions(*permissions.toTypedArray())
            dispatchResult(requestCode, permissions.associateWith { granting })
        }
    }

    private fun grant() = shadowOf(application).grantPermissions(BLUETOOTH_SCAN, BLUETOOTH_CONNECT)

    private fun host(content: @Composable () -> Unit) = composeRule.setContent {
        CompositionLocalProvider(
            LocalActivityResultRegistryOwner provides object : ActivityResultRegistryOwner {
                override val activityResultRegistry = registry
            },
        ) {
            ZancadaTheme(content = content)
        }
    }

    private fun show() = host {
        if (open) {
            MonitorPicker(
                heartRate,
                access,
                onPause = { events += "pause" },
                onPick = { picked = it },
                onClose = { open = false },
            )
        }
    }

    /** The real access, as the workout screen keeps it. */
    private fun realAccess(): BluetoothAccess {
        lateinit var remembered: BluetoothAccess
        host { remembered = rememberBluetoothAccess() }
        composeRule.waitForIdle()
        return remembered
    }

    @Test
    fun `it lists the monitors around with their signal`() {
        grant()
        heartRate.nearby.value = listOf(NearbyMonitor(strap, rssi = -52), NearbyMonitor(watch, rssi = -84))
        show()

        composeRule.onNodeWithText("Polar H10 7A21").assertExists()
        composeRule.onNodeWithText("Señal fuerte").assertExists()
        composeRule.onNodeWithText("Forerunner 265").assertExists()
        composeRule.onNodeWithText("Señal débil").assertExists()
    }

    @Test
    fun `picking one hands it over`() {
        grant()
        heartRate.nearby.value = listOf(NearbyMonitor(strap, rssi = -52), NearbyMonitor(watch, rssi = -70))
        show()

        composeRule.onNodeWithText("Forerunner 265").performClick()

        assertEquals(watch, picked)
    }

    @Test
    fun `the followed monitor says it is connected`() {
        grant()
        heartRate.nearby.value = listOf(NearbyMonitor(strap, rssi = -52))
        heartRate.status.value = MonitorStatus.Connected(strap)
        show()

        composeRule.onNodeWithText("Conectado").assertExists()
    }

    @Test
    fun `a monitor still being looked for says it is connecting`() {
        grant()
        heartRate.nearby.value = listOf(NearbyMonitor(strap, rssi = -52))
        heartRate.status.value = MonitorStatus.Searching(strap)
        show()

        composeRule.onNodeWithText("Conectando…").assertExists()
    }

    @Test
    fun `with nothing around it says it is searching`() {
        grant()
        show()

        composeRule.onNodeWithText("Buscando…").assertExists()
    }

    @Test
    fun `with Bluetooth off it pauses the belt before turning it on`() {
        grant()
        heartRate.status.value = MonitorStatus.BluetoothOff
        show()

        composeRule.onNodeWithText("Pausar y activarlo").performClick()

        assertEquals(listOf("pause", "turn on"), events)
    }

    @Test
    fun `without the permission it pauses the belt before asking`() {
        heartRate.status.value = MonitorStatus.NoPermission
        show()

        composeRule.onNodeWithText("Pausar y permitir").performClick()

        assertEquals(listOf("pause", "allow"), events)
    }

    @Test
    fun `without Bluetooth at all it says so`() {
        grant()
        heartRate.status.value = MonitorStatus.Unavailable
        show()

        composeRule.onNodeWithText("Esta consola no tiene Bluetooth.").assertExists()
    }

    @Test
    fun `opening it never puts the permission question over STOP`() {
        show()

        assertEquals(emptyList<String>(), requested)
        assertEquals(1, heartRate.scanStarts)
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun `with the permission already granted it scans without asking`() {
        grant()
        show()

        assertEquals(emptyList<String>(), requested)
        assertEquals(1, heartRate.scanStarts)
    }

    @Test
    fun `closing stops the scan`() {
        grant()
        show()

        composeRule.onNodeWithText("Cerrar").performClick()
        composeRule.waitForIdle()

        assertFalse(open)
        assertFalse(heartRate.scanning)
        assertNull(picked)
    }

    @Test
    fun `back closes it`() {
        grant()
        show()

        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()

        assertFalse(open)
    }

    @Test
    fun `allowing asks for both permissions`() {
        val access = realAccess()

        composeRule.runOnUiThread { access.allow() }

        assertEquals(listOf(BLUETOOTH_SCAN, BLUETOOTH_CONNECT), requested)
        assertNull(shadowOf(application).nextStartedActivity)
    }

    @Test
    fun `a first no leaves the settings closed`() {
        granting = false
        shadowOf(application.packageManager).setShouldShowRequestPermissionRationale(BLUETOOTH_SCAN, true)
        val access = realAccess()

        composeRule.runOnUiThread { access.allow() }

        assertNull(shadowOf(application).nextStartedActivity)
    }

    @Test
    fun `once Android no longer asks, allowing opens Zancada's settings`() {
        granting = false
        shadowOf(application.packageManager).setShouldShowRequestPermissionRationale(BLUETOOTH_SCAN, false)
        val access = realAccess()

        composeRule.runOnUiThread { access.allow() }

        val settings = shadowOf(application).nextStartedActivity
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, settings.action)
        assertEquals("package:${application.packageName}", settings.dataString)
    }

    @Test
    fun `turning Bluetooth on opens its settings`() {
        val access = realAccess()

        composeRule.runOnUiThread { access.turnOn() }

        assertEquals(Settings.ACTION_BLUETOOTH_SETTINGS, shadowOf(application).nextStartedActivity.action)
    }
}
