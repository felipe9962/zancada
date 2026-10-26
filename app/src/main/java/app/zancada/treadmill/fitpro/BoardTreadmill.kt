package app.zancada.treadmill.fitpro

import app.zancada.treadmill.Button
import app.zancada.treadmill.Limits
import app.zancada.treadmill.Phase
import app.zancada.treadmill.Treadmill
import app.zancada.treadmill.TreadmillKind
import app.zancada.treadmill.TreadmillState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The console's real belt for one workout. The [session] outlives the workout; this only
 * translates between the two, so ending the workout's [scope] never lets go of the board.
 */
class BoardTreadmill(
    private val session: BoardSession,
    scope: CoroutineScope,
) : Treadmill {
    override val kind = TreadmillKind.REAL
    override val limits: Limits = limitsOf(session.state.value)

    /** From the first start on, a board waiting to start is a paused workout, not an idle one. */
    private val began = MutableStateFlow(false)

    /** A start or run sequence is on its way to the board, whose state may not show it yet. */
    @Volatile private var starting = false

    /** A pause came while starting: what is left of the run is not sent. */
    @Volatile private var stopped = false

    /** That pause left the board at rest, which is still a paused workout, not an idle one. */
    private val held = MutableStateFlow(false)

    override val state: StateFlow<TreadmillState> =
        combine(session.state, began, held, ::stateOf).stateIn(scope, SharingStarted.Eagerly, current())

    override val buttons: Flow<Button> = session.keys.mapNotNull(::buttonOf)

    /** What the workout last asked of the belt, which the board forgets when it resumes by itself. */
    @Volatile private var wantedKmh = 0f
    @Volatile private var wantedIncline = 0f

    init {
        // The physical START resumes a paused belt without asking us, at the board's own 2 km/h.
        scope.launch {
            var previous: BoardPhase? = null
            session.state.map { it.phase }.distinctUntilChanged().collect { phase ->
                if (phase == BoardPhase.RUNNING && previous in AT_REST && began.value && !starting) {
                    session.restore(wantedKmh, wantedIncline)
                }
                previous = phase
            }
        }
    }

    override suspend fun start(kmh: Float, incline: Float) {
        if (began.value) return
        // Reopening the board is part of starting: a pause then keeps the belt still too.
        starting = true
        try {
            if (!session.ensureOpen()) return
            began.value = true
            when {
                stopped -> Unit
                // The workout waits, paused, for the key.
                session.state.value.keyOut -> held.value = true
                else -> run(kmh, incline)
            }
        } finally {
            starting = false
        }
    }

    override suspend fun setKmh(kmh: Float) {
        if (current().phase != Phase.RUNNING) return
        wantedKmh = limits.clampKmh(kmh)
        session.setSpeed(wantedKmh)
    }

    override suspend fun setIncline(incline: Float) {
        if (current().phase != Phase.RUNNING) return
        wantedIncline = limits.clampIncline(incline)
        session.setGrade(wantedIncline)
    }

    override suspend fun pause() {
        // A board at rest is left alone by the session, unless a run it has not reported went out.
        val duringStart = starting
        if (duringStart) stopped = true
        session.pause()
        // Only now: a RUNNING already on its way would show as running in between.
        if (duringStart && stopped) held.value = true
    }

    override suspend fun resume(kmh: Float, incline: Float) {
        // With the key out the run would be refused, and the pause must hold until it is back.
        if (current().phase == Phase.PAUSED && !session.state.value.keyOut) run(kmh, incline)
    }

    override suspend fun finish() {
        began.value = false
        stopped = false
        held.value = false
        session.close()
    }

    private suspend fun run(kmh: Float, incline: Float) {
        starting = true
        stopped = false
        held.value = false
        wantedKmh = limits.clampKmh(kmh)
        wantedIncline = limits.clampIncline(incline)
        try {
            // The key coming out on the way stops the run, maybe before the belt moved: it waits, paused.
            if (!session.run(wantedKmh, wantedIncline) && session.state.value.keyOut) held.value = true
        } finally {
            starting = false
        }
    }

    private fun current() = stateOf(session.state.value, began.value, held.value)

    private fun stateOf(board: BoardState, began: Boolean, held: Boolean): TreadmillState {
        val failure = board.fault ?: NO_BOARD.takeIf { board.link == LinkState.OFFLINE }
        return TreadmillState(
            phase = if (failure != null) Phase.ERROR else phaseOf(board.phase, began, held),
            kmh = board.targetKph,
            incline = board.grade,
            seconds = board.runningSeconds,
            meters = board.runningMeters,
            error = failure,
            keyOut = board.keyOut,
        )
    }

    private fun phaseOf(phase: BoardPhase?, began: Boolean, held: Boolean): Phase = when (phase) {
        BoardPhase.WARM_UP, BoardPhase.RUNNING, BoardPhase.COOL_DOWN -> Phase.RUNNING
        BoardPhase.PAUSED -> Phase.PAUSED
        BoardPhase.READY_TO_START, BoardPhase.OFF_MACHINE -> if (began) Phase.PAUSED else Phase.IDLE
        BoardPhase.NONE, BoardPhase.RESULTS, null -> if (held) Phase.PAUSED else Phase.IDLE
    }

    private fun buttonOf(key: Int): Button? = when (key) {
        Key.START -> Button.START
        Key.SPEED_UP -> Button.SPEED_UP
        Key.SPEED_DOWN -> Button.SPEED_DOWN
        Key.INCLINE_UP -> Button.INCLINE_UP
        Key.INCLINE_DOWN -> Button.INCLINE_DOWN
        else -> null
    }

    private companion object {
        const val NO_BOARD = "the board does not answer"

        val AT_REST = setOf(BoardPhase.NONE, BoardPhase.READY_TO_START, BoardPhase.PAUSED, BoardPhase.RESULTS)

        /**
         * The board's limits, rounded to the tenths the screen shows; the board reports 1.499 km/h.
         * A maximum below its minimum is raised to it, so clamping never throws.
         */
        fun limitsOf(board: BoardState): Limits {
            val fallback = Limits.LARGE_X
            fun read(feature: Int, default: Float) = board.values[feature]?.let { (it * 10).roundToInt() / 10f } ?: default
            val minKmh = read(Feature.MIN_KPH, fallback.minKmh)
            val minIncline = read(Feature.MIN_GRADE, fallback.minIncline)
            return Limits(
                minKmh = minKmh,
                maxKmh = read(Feature.MAX_KPH, fallback.maxKmh).coerceAtLeast(minKmh),
                minIncline = minIncline,
                maxIncline = read(Feature.MAX_GRADE, fallback.maxIncline).coerceAtLeast(minIncline),
            )
        }
    }
}
