package app.zancada.heartrate

import kotlinx.coroutines.flow.StateFlow

/** A pulse source as it advertises itself. The address can change between workouts: the Apple Watch rotates it. */
data class MonitorDevice(val name: String, val address: String)

/** A pulse source a scan found, with its signal strength in dBm. */
data class NearbyMonitor(val device: MonitorDevice, val rssi: Int)

sealed interface MonitorStatus {
    /** No monitor chosen. */
    data object None : MonitorStatus

    /** Looking for [device], at first or again after losing it. */
    data class Searching(val device: MonitorDevice) : MonitorStatus

    data class Connected(val device: MonitorDevice) : MonitorStatus

    /** Bluetooth is off. The chosen monitor is looked for again once it is back on. */
    data object BluetoothOff : MonitorStatus

    /** Bluetooth may not be used yet: the user has not granted the permission. */
    data object NoPermission : MonitorStatus

    /** This device has no Bluetooth LE. */
    data object Unavailable : MonitorStatus
}

/**
 * A heart rate monitor over the standard Bluetooth LE Heart Rate Service. Commands never
 * throw: what goes wrong shows in [status], and the app keeps running without a pulse.
 */
interface HeartRateMonitor {
    /** The latest pulse, or null without a reading in the last [READING_LIFETIME_MS]. */
    val bpm: StateFlow<Int?>

    val status: StateFlow<MonitorStatus>

    /** What the current scan found, strongest signal first; empty when not scanning. */
    val nearby: StateFlow<List<NearbyMonitor>>

    fun startScan()

    fun stopScan()

    /** Connects to [device], and looks for it again whenever it is lost, until [release]. */
    fun follow(device: MonitorDevice)

    /** Disconnects from the monitor being followed. */
    fun release()
}

/**
 * The monitor among [found] that is [wanted]: the one at its remembered address, or else the
 * strongest one with its name, which is the one on the treadmill when two watches share a name.
 */
fun pickMonitor(wanted: MonitorDevice, found: List<NearbyMonitor>): NearbyMonitor? =
    found.firstOrNull { it.device.address == wanted.address }
        ?: found.filter { it.device.name == wanted.name }.maxByOrNull { it.rssi }
