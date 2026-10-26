package app.zancada.heartrate

import kotlinx.coroutines.flow.MutableStateFlow

/** Does what it is told at once and remembers it; a test sets what it reports. */
class FakeHeartRateMonitor : HeartRateMonitor {
    override val bpm = MutableStateFlow<Int?>(null)
    override val status = MutableStateFlow<MonitorStatus>(MonitorStatus.None)
    override val nearby = MutableStateFlow<List<NearbyMonitor>>(emptyList())

    var scanning = false
        private set

    /** How many times a scan was asked for, including while one was already running. */
    var scanStarts = 0
        private set

    /** The monitor being followed; null after [release]. */
    var following: MonitorDevice? = null
        private set

    override fun startScan() {
        scanning = true
        scanStarts++
    }

    override fun stopScan() {
        scanning = false
    }

    override fun follow(device: MonitorDevice) {
        following = device
        status.value = MonitorStatus.Searching(device)
    }

    override fun release() {
        following = null
        bpm.value = null
        status.value = MonitorStatus.None
    }
}
