package app.zancada.heartrate

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_SCAN
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanRecord
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Intent
import android.os.Looper
import android.os.ParcelUuid
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class BleHeartRateMonitorTest {
    private val context: Application = RuntimeEnvironment.getApplication()
    private val adapter: BluetoothAdapter = context.getSystemService(BluetoothManager::class.java).adapter
    private val strap = MonitorDevice(name = "Polar H10 1A2B3C4D", address = "00:11:22:33:44:55")

    /** Robolectric starts with Bluetooth off; the console has it on. */
    @Before
    fun bluetoothOn() = shadowOf(adapter).setEnabled(true)

    @Test
    fun `without the permissions nothing is scanned and the status says so`() = runTest {
        val monitor = monitor()

        monitor.startScan()
        runCurrent()
        assertEquals(MonitorStatus.NoPermission, monitor.status.value)
        assertTrue(scanner().activeScans.isEmpty())
    }

    @Test
    fun `a scan looks only for heart rate monitors and lists them strongest first`() = runTest {
        grant()
        val monitor = monitor()
        val watch = MonitorDevice(name = "HeartCast", address = "66:77:88:99:AA:BB")

        monitor.startScan()
        runCurrent()
        val filter = scanner().activeScans.single().scanFilters().single()
        assertEquals(ParcelUuid(HEART_RATE_SERVICE), filter.serviceUuid)

        advertise(watch, rssi = -80)
        advertise(strap, rssi = -45)
        runCurrent()
        assertEquals(listOf(strap, watch), monitor.nearby.value.map { it.device })

        monitor.stopScan()
        runCurrent()
        assertTrue(scanner().activeScans.isEmpty())
        assertTrue(monitor.nearby.value.isEmpty())
    }

    @Test
    fun `following connects to the remembered strap and reads its pulse`() = runTest {
        grant()
        val monitor = monitor()

        monitor.follow(strap)
        runCurrent()
        assertEquals(MonitorStatus.Searching(strap), monitor.status.value)

        val gatt = connect(advertise(strap))
        assertEquals(MonitorStatus.Connected(strap), monitor.status.value)
        assertArrayEquals(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE, shadowOf(gatt).latestWrittenBytes)
        assertTrue(scanner().activeScans.isEmpty())

        notify(gatt, byteArrayOf(0x00, 128.toByte()))
        assertEquals(128, monitor.bpm.value)
    }

    @Test
    fun `a watch with the remembered name is found at a new address after the wait`() = runTest {
        grant()
        val monitor = monitor()
        val remembered = MonitorDevice(name = "HeartCast", address = "66:77:88:99:AA:BB")
        val today = remembered.copy(address = "C0:FF:EE:00:00:01")

        monitor.follow(remembered)
        runCurrent()
        val device = advertise(today)
        runCurrent()
        assertTrue(shadowOf(device).bluetoothGatts.isEmpty())

        advanceTimeBy(NAME_SEARCH_WINDOW_MS + 1_000)
        connect(device)
        assertEquals(MonitorStatus.Connected(today), monitor.status.value)
    }

    @Test
    fun `a lost strap is looked for again`() = runTest {
        grant()
        val monitor = monitor()
        monitor.follow(strap)
        runCurrent()
        val gatt = connect(advertise(strap))
        notify(gatt, byteArrayOf(0x00, 100))

        shadowOf(gatt).notifyDisconnection(strap.address)
        runCurrent()
        assertEquals(MonitorStatus.Searching(strap), monitor.status.value)
        assertNull(monitor.bpm.value)
        assertTrue(shadowOf(gatt).isClosed)
        assertEquals(1, scanner().activeScans.size)
    }

    @Test
    fun `with Bluetooth off, following waits and looks again once it is back`() = runTest {
        grant()
        shadowOf(adapter).setEnabled(false)
        val monitor = monitor()

        monitor.follow(strap)
        runCurrent()
        assertEquals(MonitorStatus.BluetoothOff, monitor.status.value)

        shadowOf(adapter).setEnabled(true)
        context.sendBroadcast(
            Intent(BluetoothAdapter.ACTION_STATE_CHANGED).putExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_ON),
        )
        shadowOf(Looper.getMainLooper()).idle()
        runCurrent()
        assertEquals(MonitorStatus.Searching(strap), monitor.status.value)
    }

    @Test
    fun `releasing disconnects and stops looking`() = runTest {
        grant()
        val monitor = monitor()
        monitor.follow(strap)
        runCurrent()
        val gatt = connect(advertise(strap))
        notify(gatt, byteArrayOf(0x00, 100))

        monitor.release()
        runCurrent()
        assertEquals(MonitorStatus.None, monitor.status.value)
        assertNull(monitor.bpm.value)
        assertTrue(shadowOf(gatt).isClosed)
        assertTrue(scanner().activeScans.isEmpty())
    }

    private fun TestScope.monitor() = BleHeartRateMonitor(
        context,
        backgroundScope,
        dispatcher = StandardTestDispatcher(testScheduler),
        now = { testScheduler.currentTime },
    )

    private fun grant() = shadowOf(context).grantPermissions(BLUETOOTH_SCAN, BLUETOOTH_CONNECT)

    private fun scanner() = shadowOf(adapter.bluetoothLeScanner)

    /** Delivers an advertisement from [monitor] to the running scan, as the system would. */
    private fun advertise(monitor: MonitorDevice, rssi: Int = -60): BluetoothDevice {
        val device = adapter.getRemoteDevice(monitor.address)
        val result = ScanResult(device, advertisement(monitor.name), rssi, 0L)
        scanner().scanCallbacks.forEach { it.onScanResult(ScanSettings.CALLBACK_TYPE_ALL_MATCHES, result) }
        return device
    }

    /** Lets the GATT connection to [device] go through and returns it. */
    private fun TestScope.connect(device: BluetoothDevice): BluetoothGatt {
        runCurrent()
        val gatt = shadowOf(device).bluetoothGatts.single()
        val measurement = BluetoothGattCharacteristic(
            HEART_RATE_MEASUREMENT,
            BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_READ,
        )
        measurement.addDescriptor(
            BluetoothGattDescriptor(CLIENT_CHARACTERISTIC_CONFIG, BluetoothGattDescriptor.PERMISSION_WRITE),
        )
        val service = BluetoothGattService(HEART_RATE_SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        service.addCharacteristic(measurement)
        shadowOf(gatt).addDiscoverableService(service)
        shadowOf(gatt).allowCharacteristicNotification(measurement)
        shadowOf(gatt).notifyConnection(device.address)
        repeat(3) { runCurrent() }
        return gatt
    }

    private fun TestScope.notify(gatt: BluetoothGatt, value: ByteArray) {
        val measurement = gatt.getService(HEART_RATE_SERVICE).getCharacteristic(HEART_RATE_MEASUREMENT)
        shadowOf(gatt).gattCallback.onCharacteristicChanged(gatt, measurement, value)
        runCurrent()
    }

    /** Flags, the Heart Rate Service and the local name, as a strap advertises them. */
    private fun advertisement(name: String): ScanRecord {
        val nameBytes = name.toByteArray()
        val bytes = byteArrayOf(0x02, 0x01, 0x06, 0x03, 0x03, 0x0D, 0x18, (nameBytes.size + 1).toByte(), 0x09) + nameBytes
        val parse = ScanRecord::class.java.getDeclaredMethod("parseFromBytes", ByteArray::class.java)
        return parse.invoke(null, bytes) as ScanRecord
    }
}
