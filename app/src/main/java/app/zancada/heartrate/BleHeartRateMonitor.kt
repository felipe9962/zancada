package app.zancada.heartrate

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_SCAN
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.ParcelUuid
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

internal val HEART_RATE_SERVICE: UUID = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
internal val HEART_RATE_MEASUREMENT: UUID = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
internal val CLIENT_CHARACTERISTIC_CONFIG: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

/** How long a search waits for the remembered address before it settles for the name. */
internal const val NAME_SEARCH_WINDOW_MS = 3_000L

private const val SCAN_RETRY_MS = 10_000L
private const val TAG = "HeartRate"

/**
 * The monitor to connect to while looking for [wanted]: the one at its remembered address at
 * once, or else one with its name, but only after [NAME_SEARCH_WINDOW_MS], in case the address
 * shows up.
 */
internal fun monitorToConnect(wanted: MonitorDevice, found: List<NearbyMonitor>, searchingForMs: Long): NearbyMonitor? =
    found.firstOrNull { it.device.address == wanted.address }
        ?: pickMonitor(wanted, found).takeIf { searchingForMs >= NAME_SEARCH_WINDOW_MS }

/**
 * [HeartRateMonitor] over the console's own Bluetooth LE. Its state is only touched on
 * [dispatcher], a single thread: the commands and the system's callbacks hop there first.
 */
// Every call that needs a Bluetooth permission comes after update() has checked both.
@SuppressLint("MissingPermission")
class BleHeartRateMonitor(
    private val context: Context,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Main,
    private val now: () -> Long = SystemClock::elapsedRealtime,
) : HeartRateMonitor {
    private val adapter: BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter

    private val reading = LatestReading(scope)
    override val bpm: StateFlow<Int?> = reading.bpm

    private val _status = MutableStateFlow<MonitorStatus>(MonitorStatus.None)
    override val status: StateFlow<MonitorStatus> = _status.asStateFlow()

    private val _nearby = MutableStateFlow<List<NearbyMonitor>>(emptyList())
    override val nearby: StateFlow<List<NearbyMonitor>> = _nearby.asStateFlow()

    /** The picker wants the list of monitors around. */
    private var listing = false
    private var followed: MonitorDevice? = null
    private var searchingSince = 0L
    private var nameWait: Job? = null
    private var scanning = false
    private val found = mutableMapOf<String, Pair<NearbyMonitor, BluetoothDevice>>()
    private var gatt: BluetoothGatt? = null
    private var subscribed = false

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) = confined { onFound(result) }

        override fun onScanFailed(errorCode: Int) = confined {
            Log.w(TAG, "scan failed with error $errorCode")
            scanning = false
            scope.launch(dispatcher) {
                delay(SCAN_RETRY_MS)
                update()
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) = from(gatt) {
            val up = status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED
            if (!up || !gatt.discoverServices()) lost()
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) = from(gatt) {
            val measurement = gatt.getService(HEART_RATE_SERVICE)?.getCharacteristic(HEART_RATE_MEASUREMENT)
            val config = measurement?.getDescriptor(CLIENT_CHARACTERISTIC_CONFIG)
            val subscribing = status == BluetoothGatt.GATT_SUCCESS && config != null &&
                gatt.setCharacteristicNotification(measurement, true) &&
                gatt.writeDescriptor(config, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS
            if (!subscribing) lost()
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) = from(gatt) {
            if (status != BluetoothGatt.GATT_SUCCESS) return@from lost()
            subscribed = true
            update()
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            if (characteristic.uuid != HEART_RATE_MEASUREMENT) return
            val bpm = parseHeartRateMeasurement(value)
            from(gatt) { reading.put(bpm) }
        }
    }

    private val bluetoothState = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
            if (state != BluetoothAdapter.STATE_ON && state != BluetoothAdapter.STATE_OFF) return
            confined {
                if (state == BluetoothAdapter.STATE_ON && followed != null) startSearch()
                update()
            }
        }
    }

    init {
        context.registerReceiver(bluetoothState, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), Context.RECEIVER_NOT_EXPORTED)
    }

    override fun startScan() = confined {
        listing = true
        update()
    }

    override fun stopScan() = confined {
        listing = false
        update()
    }

    override fun follow(device: MonitorDevice) = confined {
        disconnect()
        followed = device
        startSearch()
        update()
    }

    override fun release() = confined {
        followed = null
        nameWait?.cancel()
        disconnect()
        update()
    }

    /** Brings the scan and [status] in line with what is wanted and what Bluetooth allows. */
    private fun update() {
        val adapter = adapter
        val blocked = when {
            adapter == null -> MonitorStatus.Unavailable
            !permitted() -> MonitorStatus.NoPermission
            !adapter.isEnabled -> MonitorStatus.BluetoothOff
            else -> null
        }
        if (blocked != null) {
            disconnect()
            scan(false)
            _status.value = if (listing || followed != null) blocked else MonitorStatus.None
            return
        }
        val device = followed
        scan(listing || (device != null && gatt == null))
        _status.value = when {
            device == null -> MonitorStatus.None
            subscribed -> MonitorStatus.Connected(device)
            else -> MonitorStatus.Searching(device)
        }
    }

    private fun permitted() =
        context.checkSelfPermission(BLUETOOTH_SCAN) == PERMISSION_GRANTED &&
            context.checkSelfPermission(BLUETOOTH_CONNECT) == PERMISSION_GRANTED

    private fun scan(wanted: Boolean) {
        if (wanted == scanning) return
        scanning = wanted
        found.clear()
        _nearby.value = emptyList()
        // Null while Bluetooth is off, and then there is no scan to start or stop.
        val scanner = adapter?.bluetoothLeScanner ?: return
        try {
            if (wanted) scanner.startScan(listOf(HEART_RATE_FILTER), SCAN_SETTINGS, scanCallback) else scanner.stopScan(scanCallback)
        } catch (e: IllegalStateException) {
            // Bluetooth went off on the way: its broadcast brings the scan back in line.
            Log.w(TAG, "scan not ${if (wanted) "started" else "stopped"}", e)
        }
    }

    private fun onFound(result: ScanResult) {
        if (!scanning) return
        val address = result.device.address
        // A monitor without a name goes by its address, so the name fallback never mistakes it for another.
        val name = result.scanRecord?.deviceName ?: result.device.name ?: address
        found[address] = NearbyMonitor(MonitorDevice(name, address), result.rssi) to result.device
        _nearby.value = found.values.map { it.first }.sortedByDescending { it.rssi }
        connectIfFound()
    }

    private fun startSearch() {
        searchingSince = now()
        nameWait?.cancel()
        nameWait = scope.launch(dispatcher) {
            delay(NAME_SEARCH_WINDOW_MS)
            connectIfFound()
        }
    }

    private fun connectIfFound() {
        val wanted = followed ?: return
        if (gatt != null || !scanning) return
        val match = monitorToConnect(wanted, found.values.map { it.first }, now() - searchingSince) ?: return
        nameWait?.cancel()
        // Followed at the address it has today, which is the one to try first next time.
        followed = match.device
        Log.i(TAG, "connecting to ${match.device}")
        gatt = found.getValue(match.device.address).second.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        update()
    }

    /** The followed monitor went away: forget the link and look for it again. */
    private fun lost() {
        Log.i(TAG, "lost $followed")
        disconnect()
        startSearch()
        update()
    }

    private fun disconnect() {
        gatt?.close()
        gatt = null
        subscribed = false
        reading.clear()
    }

    private fun confined(block: () -> Unit) {
        scope.launch(dispatcher) { block() }
    }

    /** Runs [block] for a callback from [source], unless that link has been replaced or closed since. */
    private fun from(source: BluetoothGatt, block: () -> Unit) = confined { if (source === gatt) block() }

    private companion object {
        val HEART_RATE_FILTER: ScanFilter = ScanFilter.Builder().setServiceUuid(ParcelUuid(HEART_RATE_SERVICE)).build()
        val SCAN_SETTINGS: ScanSettings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
    }
}
