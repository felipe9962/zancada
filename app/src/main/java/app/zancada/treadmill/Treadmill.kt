package app.zancada.treadmill

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

enum class Phase { IDLE, RUNNING, PAUSED, ERROR }

enum class TreadmillKind { REAL, SIMULATED, GUIDE }

/** The console's buttons the app answers; the board handles STOP and the fan by itself. */
enum class Button { START, SPEED_UP, SPEED_DOWN, INCLINE_UP, INCLINE_DOWN }

/** An immutable snapshot of the belt. [seconds] and [meters] belong to the current session. */
data class TreadmillState(
    val phase: Phase = Phase.IDLE,
    val kmh: Float = 0f,
    val incline: Float = 0f,
    val seconds: Int = 0,
    val meters: Float = 0f,
    val error: String? = null,
    /** The safety key is out: the belt cannot run until it is back. */
    val keyOut: Boolean = false,
)

data class Limits(val minKmh: Float, val maxKmh: Float, val minIncline: Float, val maxIncline: Float) {
    fun clampKmh(kmh: Float): Float = kmh.coerceIn(minKmh, maxKmh)

    fun clampIncline(incline: Float): Float = incline.coerceIn(minIncline, maxIncline)

    companion object {
        /** The console's board reports 1.499 km/h as its minimum; shown rounded to 1.5. */
        val LARGE_X = Limits(minKmh = 1.5f, maxKmh = 20f, minIncline = -3f, maxIncline = 12f)
    }
}

/**
 * The belt as the app sees it. Commands never throw: failures surface as [Phase.ERROR]
 * with a message in [TreadmillState.error]. A command that does not fit the current
 * phase is ignored, and every value is clamped to [limits] as a last line of defense.
 */
interface Treadmill {
    val kind: TreadmillKind
    val limits: Limits
    val state: StateFlow<TreadmillState>

    /** The console's buttons as they are pressed. */
    val buttons: Flow<Button> get() = emptyFlow()

    suspend fun start(kmh: Float, incline: Float)

    suspend fun setKmh(kmh: Float)

    suspend fun setIncline(incline: Float)

    suspend fun pause()

    suspend fun resume(kmh: Float, incline: Float)

    /** Ends the session and resets [TreadmillState.seconds] and [TreadmillState.meters]. */
    suspend fun finish()
}
