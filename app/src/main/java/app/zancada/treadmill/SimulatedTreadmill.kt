package app.zancada.treadmill

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TICK_MS = 1_000L
private const val RAMP_MS = 300L
private const val RAMP_KMH = 2.0f
private const val INCLINE_PER_TICK = 0.5f

/**
 * A belt that only exists in memory, timed like the real board: with [realistic] it starts
 * at 2 km/h before reaching the target, and the incline moves half a point per second.
 */
class SimulatedTreadmill(
    private val scope: CoroutineScope,
    override val limits: Limits = Limits.LARGE_X,
    private val realistic: Boolean = true,
) : Treadmill {
    override val kind = TreadmillKind.SIMULATED

    private val _state = MutableStateFlow(TreadmillState())
    override val state: StateFlow<TreadmillState> = _state.asStateFlow()

    private val _buttons = MutableSharedFlow<Button>(extraBufferCapacity = 8)
    override val buttons: SharedFlow<Button> = _buttons.asSharedFlow()

    private var targetKmh = 0f
    private var targetIncline = 0f
    private var tickJob: Job? = null
    private var rampJob: Job? = null

    override suspend fun start(kmh: Float, incline: Float) {
        if (_state.value.phase != Phase.IDLE) return
        run(kmh, incline)
    }

    override suspend fun setKmh(kmh: Float) {
        if (_state.value.phase != Phase.RUNNING) return
        targetKmh = limits.clampKmh(kmh)
        if (rampJob?.isActive != true) _state.update { it.copy(kmh = targetKmh) }
    }

    override suspend fun setIncline(incline: Float) {
        if (_state.value.phase != Phase.RUNNING) return
        targetIncline = limits.clampIncline(incline)
        if (!realistic) _state.update { it.copy(incline = targetIncline) }
    }

    override suspend fun pause() {
        if (_state.value.phase != Phase.RUNNING) return
        stopBelt(Phase.PAUSED)
    }

    override suspend fun resume(kmh: Float, incline: Float) {
        if (_state.value.phase != Phase.PAUSED) return
        run(kmh, incline)
    }

    override suspend fun finish() {
        if (_state.value.phase == Phase.IDLE) return
        cancelJobs()
        _state.value = TreadmillState()
    }

    /** Simulates the board's own STOP button: the belt pauses without the app asking. */
    fun pressStop() {
        if (_state.value.phase != Phase.RUNNING) return
        stopBelt(Phase.PAUSED)
    }

    /** Simulates one of the console's buttons. */
    fun press(button: Button) {
        _buttons.tryEmit(button)
    }

    /** Simulates a board failure. */
    fun forceError(message: String) {
        cancelJobs()
        _state.update { it.copy(phase = Phase.ERROR, kmh = 0f, error = message) }
    }

    private fun run(kmh: Float, incline: Float) {
        targetKmh = limits.clampKmh(kmh)
        targetIncline = limits.clampIncline(incline)
        val startKmh = if (realistic) minOf(RAMP_KMH, targetKmh) else targetKmh
        val startIncline = if (realistic) _state.value.incline else targetIncline
        _state.update { it.copy(phase = Phase.RUNNING, kmh = startKmh, incline = startIncline, error = null) }

        cancelJobs()
        if (realistic) {
            rampJob = scope.launch {
                delay(RAMP_MS)
                _state.update { it.copy(kmh = targetKmh) }
            }
        }
        tickJob = scope.launch {
            while (isActive) {
                delay(TICK_MS)
                tick()
            }
        }
    }

    private fun tick() {
        _state.update {
            val inclineStep = (targetIncline - it.incline).coerceIn(-INCLINE_PER_TICK, INCLINE_PER_TICK)
            it.copy(
                seconds = it.seconds + 1,
                meters = it.meters + it.kmh / 3.6f,
                incline = it.incline + inclineStep,
            )
        }
    }

    private fun stopBelt(phase: Phase) {
        cancelJobs()
        _state.update { it.copy(phase = phase, kmh = 0f) }
    }

    private fun cancelJobs() {
        rampJob?.cancel()
        tickJob?.cancel()
        rampJob = null
        tickJob = null
    }
}

/** Guide mode: no belt is driven; the screen only tells you what to set by hand. */
class GuideTreadmill(scope: CoroutineScope) : Treadmill by SimulatedTreadmill(scope, realistic = false) {
    override val kind = TreadmillKind.GUIDE
}
