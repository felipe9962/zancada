package app.zancada.heartrate

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val CONNECT_MS = 2_000L
private const val READING_MS = 1_000L
private const val RESTING_BPM = 92
private val WOBBLE = intArrayOf(0, 2, 3, 2, 0, -1, -2, -1)

/** A chest strap that only exists in memory, for the emulator, which has no Bluetooth. */
class SimulatedHeartRateMonitor(private val scope: CoroutineScope) : HeartRateMonitor {
    private val reading = LatestReading(scope)
    override val bpm: StateFlow<Int?> = reading.bpm

    private val _status = MutableStateFlow<MonitorStatus>(MonitorStatus.None)
    override val status: StateFlow<MonitorStatus> = _status.asStateFlow()

    private val _nearby = MutableStateFlow<List<NearbyMonitor>>(emptyList())
    override val nearby: StateFlow<List<NearbyMonitor>> = _nearby.asStateFlow()

    private var strapJob: Job? = null

    override fun startScan() {
        _nearby.value = listOf(NearbyMonitor(STRAP, rssi = -50))
    }

    override fun stopScan() {
        _nearby.value = emptyList()
    }

    override fun follow(device: MonitorDevice) {
        strapJob?.cancel()
        _status.value = MonitorStatus.Searching(device)
        strapJob = scope.launch {
            delay(CONNECT_MS)
            _status.value = MonitorStatus.Connected(device)
            var beat = 0
            while (isActive) {
                reading.put(RESTING_BPM + WOBBLE[beat++ % WOBBLE.size])
                delay(READING_MS)
            }
        }
    }

    override fun release() {
        strapJob?.cancel()
        strapJob = null
        reading.clear()
        _status.value = MonitorStatus.None
    }

    companion object {
        val STRAP = MonitorDevice(name = "Simulated strap", address = "00:00:00:00:00:01")
    }
}
