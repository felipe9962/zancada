package app.zancada.heartrate

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** How long a pulse reading stays on screen without a newer one. */
const val READING_LIFETIME_MS = 10_000L

/** The latest pulse, which goes back to null after [READING_LIFETIME_MS] without a newer reading. */
class LatestReading(private val scope: CoroutineScope) {
    private val latest = MutableStateFlow<Int?>(null)
    val bpm: StateFlow<Int?> = latest.asStateFlow()
    private var expiry: Job? = null

    /** Shows [bpm], or clears the reading at once when it is null (a reading without skin contact). */
    @Synchronized
    fun put(bpm: Int?) {
        expiry?.cancel()
        latest.value = bpm
        if (bpm != null) {
            expiry = scope.launch {
                delay(READING_LIFETIME_MS)
                latest.value = null
            }
        }
    }

    fun clear() = put(null)
}
