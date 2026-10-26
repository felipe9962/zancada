package app.zancada.treadmill.fitpro

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger

/** The wire to the board. */
fun interface BoardLink {
    /** Writes one request frame; false when it could not be written. */
    suspend fun send(frame: ByteArray): Boolean
}

enum class LinkState { CONNECTING, READY, OFFLINE }

/** What the board last reported. [fault] is set when the app had to pause the belt for safety. */
data class BoardState(
    val link: LinkState = LinkState.CONNECTING,
    val values: Map<Int, Float> = emptyMap(),
    val fault: String? = null,
) {
    val phase: BoardPhase? get() = BoardPhase.of(values[Feature.WORKOUT_STATE])
    val targetKph: Float get() = values[Feature.TARGET_KPH] ?: 0f
    val grade: Float get() = values[Feature.CURRENT_GRADE] ?: values[Feature.TARGET_GRADE] ?: 0f
    val runningSeconds: Int get() = values[Feature.RUNNING_TIME]?.toInt() ?: 0
    val runningMeters: Float get() = values[Feature.RUNNING_DISTANCE] ?: 0f

    /** The belt is moving or about to: anything that must be paused before the app lets go. */
    val moving: Boolean get() = phase in MOVING

    /** The safety key is out; what the board then does to the belt is not measured yet. */
    val keyOut: Boolean get() = values[Feature.SYSTEM_MODE] == SystemMode.KEY_OUT.toFloat()

    companion object {
        val MOVING = setOf(BoardPhase.WARM_UP, BoardPhase.RUNNING, BoardPhase.COOL_DOWN)
    }
}

/**
 * The app's side of the board's protocol, with the safety rules that keep the belt under control:
 * one request in flight; a control write with no answer in one second, any error frame, a motor
 * controller error or a running time that stops counting all pause the belt and set a fault, and
 * a belt that starts moving while faulted is paused again.
 * The physical STOP pauses the belt by itself, so it is only reflected, never answered.
 */
class BoardSession(
    private val link: BoardLink,
    private val scope: CoroutineScope,
    private val log: (String) -> Unit = {},
) {
    private val packets = Channel<ByteArray>(Channel.UNLIMITED)
    private val frames = MutableSharedFlow<Frame>(extraBufferCapacity = 64)
    private val requests = Mutex()
    private val opening = Mutex()
    private val reader = PacketReader()

    /**
     * Bumped by every pause, the app's, the physical STOP or the safety key coming out, so the
     * writes it interrupts are not sent. Read before [usable], so a pause between the two still counts.
     */
    private val pauses = AtomicInteger()

    /** A request is waiting for its answer, so an error frame now is that answer. */
    @Volatile private var awaiting = false

    /** The app sent RUNNING and the board has not reported moving since, so the belt may be starting. */
    @Volatile private var runningUnreported = false

    private val _state = MutableStateFlow(BoardState())
    val state: StateFlow<BoardState> = _state.asStateFlow()

    private val _keys = MutableSharedFlow<Int>(extraBufferCapacity = 16)

    /** The physical buttons as they are pressed ([Key] codes). */
    val keys: SharedFlow<Int> = _keys.asSharedFlow()

    init {
        scope.launch { for (packet in packets) reader.read(packet).forEach { onFrame(it) } }
        scope.launch { watchRunningTime() }
    }

    /** Hands over a packet read from the board. Safe to call from any thread. */
    fun receive(packet: ByteArray) {
        packets.trySend(packet)
    }

    /**
     * Reads the board from scratch: features, subscriptions, then a belt left moving is paused,
     * a session left open is closed and an idle lock is lifted. False when the board does not
     * answer, or will not settle; then the fault says why.
     */
    suspend fun open(): Boolean = opening.withLock { read() }

    /** Opens the board unless it is already ready with no fault, e.g. before a new workout. */
    suspend fun ensureOpen(): Boolean = opening.withLock {
        val current = state.value
        (current.link == LinkState.READY && current.fault == null) || read()
    }

    private suspend fun read(): Boolean {
        _state.value = BoardState(link = LinkState.CONNECTING)
        // The board may have been power-cycled since: what it was last sent is read again below.
        runningUnreported = false
        val supported = mutableSetOf<Int>()
        val answered = transact(FitPro.unsubscribeAll(), SETUP_TIMEOUT_MS) {
            it is Frame.Ack && it.requestType == RequestType.UNSUBSCRIBE
        } == Outcome.OK &&
            transact(FitPro.supportedFeatures(), SETUP_TIMEOUT_MS) { frame ->
                if (frame is Frame.Features) supported += frame.ids
                frame is Frame.Features && frame.ids.isEmpty()
            } == Outcome.OK &&
            transact(FitPro.productInfo(), SETUP_TIMEOUT_MS) { it is Frame.Extended } == Outcome.OK
        if (!answered || !subscribe(SUBSCRIBED.filter { it in supported })) {
            _state.update { it.copy(link = LinkState.OFFLINE) }
            log("open: the board did not answer")
            return false
        }
        val settled = (!state.value.moving || control(Feature.WORKOUT_STATE, BoardPhase.PAUSED)) &&
            (state.value.phase !in OPEN_SESSION || closeSession()) &&
            unlockIdle()
        _state.update { it.copy(link = LinkState.READY) }
        if (!settled) log("open: the board would not settle")
        return settled
    }

    /**
     * Starts or resumes the belt: RUNNING first (the board then picks 2 km/h), then the speed and grade.
     * A pause that comes on the way stops what is not sent yet, RUNNING included.
     */
    suspend fun run(kph: Float, grade: Float): Boolean {
        val generation = pauses.get()
        if (!usable()) return false
        return unlockIdle() && control(Feature.WORKOUT_STATE, BoardPhase.RUNNING, generation) &&
            control(Feature.TARGET_KPH, clampKph(kph), generation) &&
            control(Feature.TARGET_GRADE, clampGrade(grade), generation)
    }

    /**
     * Puts the speed and grade back after the physical START resumed the belt at the board's own
     * 2 km/h. Like [run], it stops sending once the belt is paused.
     */
    suspend fun restore(kph: Float, grade: Float): Boolean {
        val generation = pauses.get()
        if (!usable() || state.value.phase != BoardPhase.RUNNING) return false
        return control(Feature.TARGET_KPH, clampKph(kph), generation) &&
            control(Feature.TARGET_GRADE, clampGrade(grade), generation)
    }

    /** False, with nothing sent, when a pause comes before the write goes out. */
    suspend fun setSpeed(kph: Float): Boolean {
        val generation = pauses.get()
        return usable() && control(Feature.TARGET_KPH, clampKph(kph), generation)
    }

    /** False, with nothing sent, when a pause comes before the write goes out. */
    suspend fun setGrade(grade: Float): Boolean {
        val generation = pauses.get()
        return usable() && control(Feature.TARGET_GRADE, clampGrade(grade), generation)
    }

    /**
     * Pauses the belt. Sent whenever it could be moving: the board says so, a RUNNING went out
     * that it has not reported yet, or there is a fault. A board at rest may refuse it, which
     * would read as a fault, so then nothing is sent.
     */
    suspend fun pause(): Boolean {
        pauses.incrementAndGet()
        return control(Feature.WORKOUT_STATE, BoardPhase.PAUSED)
    }

    /** Ends the board's session (RESULTS, then NONE), pausing first if needed; clears a fault on success. */
    suspend fun close(): Boolean {
        if (state.value.moving && !pause()) return false
        if (!closeSession()) return false
        _state.update { it.copy(fault = null) }
        return true
    }

    /** Pauses the belt right away without waiting for an answer, and keeps [reason] as the fault. */
    fun fail(reason: String) {
        log("fault: $reason")
        pauses.incrementAndGet()
        _state.update { it.copy(fault = reason) }
        scope.launch(start = CoroutineStart.UNDISPATCHED) { send(FitPro.pause()) }
    }

    /** The wire is gone (unplugged, or the app is letting go of it). */
    fun disconnect(reason: String) {
        _state.update { it.copy(link = LinkState.OFFLINE, fault = it.fault ?: reason.takeIf { _ -> it.moving }) }
    }

    /**
     * The board powers up locked in idle and refuses to run until told otherwise, which iFit did
     * at every start. It only takes the unlock in idle, so a lock found with the key out waits for the run.
     */
    private fun nothingToPause(): Boolean =
        !state.value.moving && state.value.fault == null && !runningUnreported

    private suspend fun unlockIdle(): Boolean {
        val values = state.value.values
        val locked = values[Feature.IDLE_SYSTEM_MODE_LOCK].let { it != null && it != 0f }
        if (!locked || values[Feature.SYSTEM_MODE] != SystemMode.IDLE.toFloat()) return true
        return control(Feature.IDLE_SYSTEM_MODE_LOCK, 0f)
    }

    private suspend fun closeSession(): Boolean {
        if (state.value.phase == BoardPhase.NONE) return true
        return control(Feature.WORKOUT_STATE, BoardPhase.RESULTS) && control(Feature.WORKOUT_STATE, BoardPhase.NONE)
    }

    /** Subscribes in groups the board accepts; only the features the app cannot run without must answer. */
    private suspend fun subscribe(features: List<Int>): Boolean {
        val missing = mutableSetOf<Int>()
        for (group in features.chunked(FitPro.MAX_SUBSCRIBE_IDS)) {
            val pending = group.toMutableSet()
            transact(FitPro.subscribe(group), SETUP_TIMEOUT_MS) {
                if (it is Frame.Event) pending -= it.feature
                pending.isEmpty()
            }
            missing += pending
        }
        if (missing.isNotEmpty()) log("subscribe: no value for $missing")
        return missing.none { it in REQUIRED }
    }

    private suspend fun control(feature: Int, phase: BoardPhase, generation: Int? = null) =
        control(feature, phase.code.toFloat(), generation)

    /**
     * A write that moves the belt: anything but a prompt answer pauses it and sets a fault. No retries.
     * With a [generation] it is dropped, with no fault, if a pause came since; a speed or grade the
     * board already has is not sent at all, nor a pause with nothing to pause. All of it is decided
     * once it is this write's turn.
     *
     * The answer is the write ACK, or the event with the value written: the board repeats its last
     * packet, so a second bare ACK in a row is filtered out as a repeat and only the event is left.
     */
    private suspend fun control(feature: Int, value: Float, generation: Int? = null): Boolean {
        val outcome = transact(
            FitPro.write(feature, value),
            CONTROL_TIMEOUT_MS,
            skip = {
                when {
                    generation != null && pauses.get() != generation -> Outcome.INTERRUPTED
                    feature != Feature.WORKOUT_STATE && state.value.values[feature] == value -> Outcome.OK
                    feature == Feature.WORKOUT_STATE && value == BoardPhase.PAUSED.code.toFloat() &&
                        nothingToPause() -> Outcome.OK
                    else -> null.also {
                        if (feature == Feature.WORKOUT_STATE) runningUnreported = value == BoardPhase.RUNNING.code.toFloat()
                    }
                }
            },
        ) {
            (it is Frame.Ack && it.requestType == RequestType.WRITE) ||
                (it is Frame.Event && it.feature == feature && it.value == value)
        }
        return when (outcome) {
            Outcome.OK -> true
            Outcome.INTERRUPTED -> false.also { log("write $feature = $value: dropped, the belt was paused") }
            else -> false.also { fail("write $feature = $value: $outcome") }
        }
    }

    /**
     * Sends [request] and waits until [done] accepts a frame. One request in flight at a time.
     * [skip] runs once it is this request's turn: an outcome there means it is not sent.
     */
    private suspend fun transact(
        request: ByteArray,
        timeoutMs: Long,
        skip: () -> Outcome? = { null },
        done: (Frame) -> Boolean,
    ): Outcome = requests.withLock {
        skip()?.let { return@withLock it }
        coroutineScope {
            val reply = async(start = CoroutineStart.UNDISPATCHED) { frames.first { it is Frame.Error || done(it) } }
            awaiting = true
            try {
                if (!send(request)) return@coroutineScope Outcome.NOT_SENT
                when (withTimeoutOrNull(timeoutMs) { reply.await() }) {
                    null -> Outcome.TIMEOUT
                    is Frame.Error -> Outcome.ERROR
                    else -> Outcome.OK
                }
            } finally {
                awaiting = false
                reply.cancel()
            }
        }
    }

    private suspend fun send(frame: ByteArray): Boolean {
        log("TX ${FitPro.hex(frame)}")
        return runCatching { link.send(frame) }.getOrDefault(false)
    }

    private suspend fun onFrame(frame: Frame) {
        log("RX $frame")
        when (frame) {
            is Frame.Event -> {
                val before = state.value
                _state.update { it.copy(values = it.values + (frame.feature to frame.value)) }
                onEvent(frame, before)
            }
            // An error with no request waiting may be the board refusing what it was doing on its own.
            is Frame.Error -> if (!awaiting && state.value.moving && state.value.fault == null) {
                fail("unrequested error $frame")
            }
            else -> Unit
        }
        frames.emit(frame)
    }

    private fun onEvent(event: Frame.Event, before: BoardState) {
        val current = state.value
        if (event.feature == Feature.WORKOUT_STATE && current.moving) runningUnreported = false
        when (event.feature) {
            Feature.KEY_COOKED -> if (event.value != 0f) _keys.tryEmit(event.value.toInt())
            Feature.CONTROLLER_ERROR -> if (event.value != 0f) fail("motor controller error ${event.value}")
            Feature.SYSTEM_MODE -> when {
                event.value == SystemMode.ERROR.toFloat() -> fail("board in error mode")
                // The key coming out stops the belt like a pause: the writes it interrupts must not go out.
                current.keyOut && !before.keyOut -> pauses.incrementAndGet()
            }
            Feature.WORKOUT_STATE -> when {
                // The physical STOP is a pause too: the writes it interrupts must not go out.
                before.moving && !current.moving -> pauses.incrementAndGet()
                // A belt found moving while connecting, or started (the physical START) while
                // faulted, is paused at once: nothing is watching it.
                current.moving && (current.link == LinkState.CONNECTING || current.fault != null) -> {
                    log("the belt moved while ${if (current.fault != null) "faulted" else "connecting"}, pausing it")
                    scope.launch(start = CoroutineStart.UNDISPATCHED) { send(FitPro.pause()) }
                }
            }
        }
    }

    /** Without a link the board keeps the belt going, so a running time that stops counting is a lost link. */
    private suspend fun watchRunningTime() {
        state.map { (it.phase == BoardPhase.RUNNING && it.fault == null) to it.runningSeconds }
            .distinctUntilChanged()
            .collectLatest { (running, _) ->
                if (running) {
                    delay(STALL_TIMEOUT_MS)
                    fail("the board stopped counting")
                }
            }
    }

    /** Nothing that moves the belt is sent with a fault, without the board or without the safety key. */
    private fun usable() = state.value.run { fault == null && link != LinkState.OFFLINE && !keyOut }

    private fun clampKph(kph: Float): Float =
        kph.clampTo(state.value.values[Feature.MIN_KPH] ?: 0f, state.value.values[Feature.MAX_KPH] ?: FALLBACK_MAX_KPH)

    private fun clampGrade(grade: Float): Float =
        grade.clampTo(state.value.values[Feature.MIN_GRADE] ?: 0f, state.value.values[Feature.MAX_GRADE] ?: 0f)

    /** A board that reports its limits the wrong way round gets its minimum, rather than a crash. */
    private fun Float.clampTo(min: Float, max: Float): Float = coerceIn(min, max.coerceAtLeast(min))

    private enum class Outcome { OK, TIMEOUT, ERROR, NOT_SENT, INTERRUPTED }

    companion object {
        const val CONTROL_TIMEOUT_MS = 1_000L
        const val SETUP_TIMEOUT_MS = 5_000L
        const val STALL_TIMEOUT_MS = 3_000L

        /** Used only if the board never reported its maximum. */
        private const val FALLBACK_MAX_KPH = 10f

        private val OPEN_SESSION = setOf(BoardPhase.PAUSED, BoardPhase.RESULTS)

        /** What the app cannot drive the belt without. */
        private val REQUIRED = setOf(Feature.WORKOUT_STATE, Feature.RUNNING_TIME, Feature.TARGET_KPH)

        val SUBSCRIBED = listOf(
            Feature.SYSTEM_MODE, Feature.IDLE_SYSTEM_MODE_LOCK, Feature.WORKOUT_STATE, Feature.KEY_COOKED, Feature.TARGET_KPH,
            Feature.TARGET_GRADE, Feature.CURRENT_GRADE, Feature.RUNNING_TIME, Feature.RUNNING_DISTANCE,
            Feature.MIN_KPH, Feature.MAX_KPH, Feature.MIN_GRADE, Feature.MAX_GRADE,
            Feature.CONTROLLER_ERROR, Feature.PULSE, Feature.CURRENT_CALORIES, Feature.VOLUME_PERCENT,
            Feature.FAN_STATE,
        )
    }
}
