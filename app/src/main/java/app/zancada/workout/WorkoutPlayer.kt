package app.zancada.workout

import app.zancada.programs.Caps
import app.zancada.programs.Program
import app.zancada.programs.Segment
import app.zancada.treadmill.Button
import app.zancada.treadmill.Phase
import app.zancada.treadmill.Treadmill
import app.zancada.treadmill.TreadmillKind
import app.zancada.treadmill.TreadmillState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import kotlin.math.roundToInt

/** The program id stored for a workout without a program. */
const val QUICK_START = "quick"

enum class PauseReason { USER, BOARD, TIME_LIMIT, SAFETY_KEY }

/** The next segment's settings, announced [inSeconds] before they are sent. */
data class Notice(val kmh: Float, val incline: Float, val inSeconds: Int)

data class WorkoutState(
    val treadmill: TreadmillState,
    val segment: Int? = null,
    val segmentRemainingS: Int? = null,
    val totalRemainingS: Int? = null,
    val notice: Notice? = null,
    val pause: PauseReason? = null,
    val summary: Summary? = null,
    /** Active kcal so far; null without a weight. */
    val kcal: Float? = null,
    /** The speed last sent to the belt, shown as chosen before the belt gets there; null before the start. */
    val kmhTarget: Float? = null,
    /** The incline last sent to the belt; null before the start. */
    val inclineTarget: Float? = null,
)

/**
 * Plays a [program] on a [treadmill], or a quick start when [program] is null.
 * The program advances with the belt's own seconds, so it freezes whenever the belt stops.
 */
class WorkoutPlayer(
    private val treadmill: Treadmill,
    /** Null for a quick start. */
    val program: Program?,
    /** The range the screen offers, already narrowed to the profile. */
    val caps: Caps,
    private val clock: Clock,
    private val scope: CoroutineScope,
    /** Null for no kcal. */
    private val weightKg: Int? = null,
    /** The latest pulse, read at each second of belt. */
    private val bpm: StateFlow<Int?> = MutableStateFlow(null),
) {
    private val segmentEnds: List<Int> =
        program?.segments?.runningFold(0) { end, segment -> end + segment.durationS }?.drop(1).orEmpty()

    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<WorkoutState> = _state.asStateFlow()

    private val metrics = Metrics(weightKg)
    private var startedAt: Instant? = null
    private var closing = false
    private var pauseRequested = false
    private var pauseReason: PauseReason? = null

    /** The belt's phase at the last report: a reason is given once, when the belt comes to a pause. */
    private var lastPhase: Phase? = null
    private var segmentIndex = 0
    private var commandedKmh = 0f
    private var commandedIncline = 0f
    private var kmhOffset = 0f
    private var inclineOffset = 0f

    init {
        scope.launch { treadmill.state.collect(::onState) }
        scope.launch { treadmill.buttons.collect(::onButton) }
    }

    fun begin() {
        if (startedAt != null) return
        startedAt = clock.instant()
        val first = program?.segments?.firstOrNull()
        commandedKmh = caps.clampKmh(first?.kmh ?: QUICK_START_KMH)
        commandedIncline = caps.clampIncline(first?.incline ?: QUICK_START_INCLINE)
        publishTargets()
        command { treadmill.start(commandedKmh, commandedIncline) }
    }

    /** Also while the belt is still starting: the tap must not be lost before it shows as running. */
    fun pause() {
        if (isRunning() || isStarting()) requestPause(PauseReason.USER)
    }

    fun resume() {
        if (startedAt == null || closing || pauseReason == PauseReason.TIME_LIMIT) return
        if (treadmill.state.value.phase != Phase.PAUSED) return
        command { treadmill.resume(commandedKmh, commandedIncline) }
    }

    fun finish() {
        if (startedAt != null) close(error = null)
    }

    /** Moves the speed "at my pace"; the change carries into every later segment. */
    fun adjustKmh(delta: Float) = setKmh(commandedKmh + delta)

    /** Moves the incline "at my pace"; the change carries into every later segment. */
    fun adjustIncline(delta: Float) = setIncline(commandedIncline + delta)

    /** Goes straight to [target] km/h; like a step, the change carries into every later segment. */
    fun setKmh(target: Float) {
        if (!isRunning()) return
        val kmh = caps.clampKmh(target)
        kmhOffset += kmh - commandedKmh
        commandedKmh = kmh
        publishTargets()
        command { treadmill.setKmh(kmh) }
    }

    /** Goes straight to [target] %; like a step, the change carries into every later segment. */
    fun setIncline(target: Float) {
        if (!isRunning()) return
        val incline = caps.clampIncline(target)
        inclineOffset += incline - commandedIncline
        commandedIncline = incline
        publishTargets()
        command { treadmill.setIncline(incline) }
    }

    /** The console's own buttons do what the screen's do. */
    private fun onButton(button: Button) {
        when (button) {
            Button.START -> resume()
            Button.SPEED_UP -> adjustKmh(KMH_STEP)
            Button.SPEED_DOWN -> adjustKmh(-KMH_STEP)
            Button.INCLINE_UP -> adjustIncline(INCLINE_STEP)
            Button.INCLINE_DOWN -> adjustIncline(-INCLINE_STEP)
        }
    }

    private fun onState(belt: TreadmillState) {
        val previousPhase = lastPhase
        lastPhase = belt.phase
        if (startedAt == null || closing) {
            _state.update { it.copy(treadmill = belt) }
            return
        }
        metrics.add(belt, bpm.value)
        when (belt.phase) {
            Phase.RUNNING -> if (!pauseRequested) pauseReason = null
            // A paused board keeps reporting, and none of that is a new pause.
            Phase.PAUSED -> if (previousPhase != Phase.PAUSED) {
                if (!pauseRequested) pauseReason = PauseReason.BOARD
                pauseRequested = false
            }
            Phase.ERROR -> return close(belt.error ?: "board error")
            Phase.IDLE -> if (metrics.seconds > 0) return close(error = null)
        }
        publish(belt)

        if (program != null && belt.seconds >= program.durationS) return close(error = null)
        if (belt.phase == Phase.RUNNING && belt.seconds >= TIME_LIMIT_SECONDS) {
            requestPause(PauseReason.TIME_LIMIT)
        }
        val index = segmentAt(belt.seconds)
        if (program != null && index != segmentIndex) {
            segmentIndex = index
            commandedKmh = targetKmh(program.segments[index])
            commandedIncline = targetIncline(program.segments[index])
            publishTargets()
            command {
                treadmill.setKmh(commandedKmh)
                treadmill.setIncline(commandedIncline)
            }
        }
    }

    private fun publish(belt: TreadmillState) {
        val pause = when {
            belt.phase != Phase.PAUSED -> null
            pauseReason == PauseReason.TIME_LIMIT -> PauseReason.TIME_LIMIT
            belt.keyOut -> PauseReason.SAFETY_KEY
            else -> pauseReason
        }
        if (program == null) {
            _state.update { it.copy(treadmill = belt, pause = pause, kcal = metrics.kcal) }
            return
        }
        val index = segmentAt(belt.seconds)
        val segmentRemaining = (segmentEnds[index] - belt.seconds).coerceAtLeast(0)
        val notice = program.segments.getOrNull(index + 1)
            ?.takeIf { segmentRemaining <= NOTICE_SECONDS }
            ?.let { Notice(targetKmh(it), targetIncline(it), segmentRemaining) }
        _state.update {
            it.copy(
                treadmill = belt,
                segment = index,
                segmentRemainingS = segmentRemaining,
                totalRemainingS = (program.durationS - belt.seconds).coerceAtLeast(0),
                notice = notice,
                pause = pause,
                kcal = metrics.kcal,
            )
        }
    }

    private fun publishTargets() {
        _state.update { it.copy(kmhTarget = commandedKmh, inclineTarget = commandedIncline) }
    }

    private fun requestPause(reason: PauseReason) {
        pauseRequested = true
        pauseReason = reason
        command { treadmill.pause() }
    }

    /** Stops the belt, writes the [Summary] and hands the belt back idle. Runs once. */
    private fun close(error: String?) {
        if (closing) return
        closing = true
        pauseRequested = true
        command {
            metrics.add(treadmill.state.value, bpm.value)
            treadmill.pause()
            metrics.add(treadmill.state.value, bpm.value)
            val summary = summarize(error)
            treadmill.finish()
            _state.update {
                it.copy(treadmill = treadmill.state.value, notice = null, pause = null, summary = summary, kcal = metrics.kcal)
            }
        }
    }

    private fun summarize(error: String?) = Summary(
        programId = program?.id ?: QUICK_START,
        start = checkNotNull(startedAt),
        end = clock.instant(),
        seconds = metrics.seconds,
        meters = metrics.meters,
        estimated = treadmill.kind != TreadmillKind.REAL,
        ascentM = metrics.ascentM,
        averageKmh = metrics.averageKmh,
        maxKmh = metrics.maxKmh,
        samples = metrics.samples.toList(),
        error = error,
        kcal = metrics.kcal?.roundToInt(),
        averageBpm = metrics.averageBpm,
        maxBpm = metrics.maxBpm,
    )

    private fun isRunning() = startedAt != null && !closing && treadmill.state.value.phase == Phase.RUNNING

    private fun isStarting() = startedAt != null && !closing && treadmill.state.value.phase == Phase.IDLE

    private fun segmentAt(second: Int): Int =
        segmentEnds.indexOfFirst { second < it }.let { if (it < 0) segmentEnds.lastIndex.coerceAtLeast(0) else it }

    private fun targetKmh(segment: Segment) = caps.clampKmh(segment.kmh + kmhOffset)

    private fun targetIncline(segment: Segment) = caps.clampIncline(segment.incline + inclineOffset)

    private fun initialState(): WorkoutState {
        val belt = treadmill.state.value
        val kcal = weightKg?.let { 0f }
        if (program == null) return WorkoutState(belt, kcal = kcal)
        return WorkoutState(
            treadmill = belt,
            segment = 0,
            segmentRemainingS = segmentEnds.firstOrNull() ?: 0,
            totalRemainingS = program.durationS,
            kcal = kcal,
        )
    }

    /** Runs a belt command right away, so a tap reaches the belt before the next frame. */
    private fun command(block: suspend () -> Unit) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { block() }
    }

    companion object {
        const val KMH_STEP = 0.5f
        const val INCLINE_STEP = 1f
        const val NOTICE_SECONDS = 5
        const val TIME_LIMIT_SECONDS = 10_800
        const val SAMPLE_SECONDS = 5
        const val QUICK_START_KMH = 3f
        const val QUICK_START_INCLINE = 0f
    }
}

/**
 * Running totals, updated once per new belt second. A pulse [add]ed with that second counts for
 * every second the belt has run since the last one; seconds without a reading do not count.
 */
private class Metrics(private val weightKg: Int?) {
    var seconds = 0
        private set
    var meters = 0f
        private set
    var maxKmh = 0f
        private set
    var ascentM = 0f
        private set
    var maxBpm: Int? = null
        private set
    val samples = mutableListOf<Sample>()
    private var kmhSeconds = 0f
    private var kcalSum = 0f
    private var bpmSeconds = 0L
    private var secondsWithBpm = 0

    val averageKmh: Float get() = if (seconds == 0) 0f else kmhSeconds / seconds

    /** Null without a weight. */
    val kcal: Float? get() = kcalSum.takeIf { weightKg != null }

    val averageBpm: Int? get() = if (secondsWithBpm == 0) null else (bpmSeconds.toFloat() / secondsWithBpm).roundToInt()

    fun add(belt: TreadmillState, bpm: Int?) {
        if (belt.phase == Phase.RUNNING) maxKmh = maxOf(maxKmh, belt.kmh)
        if (belt.seconds <= seconds) return
        val elapsed = belt.seconds - seconds
        val distance = (belt.meters - meters).coerceAtLeast(0f)
        kmhSeconds += belt.kmh * elapsed
        ascentM += distance * belt.incline.coerceAtLeast(0f) / 100f
        activeKcalPerMinute(belt.kmh, belt.incline, weightKg)?.let { kcalSum += it * elapsed / 60 }
        if (bpm != null) {
            bpmSeconds += bpm.toLong() * elapsed
            secondsWithBpm += elapsed
            maxBpm = maxOf(maxBpm ?: bpm, bpm)
        }
        if (belt.seconds / WorkoutPlayer.SAMPLE_SECONDS > seconds / WorkoutPlayer.SAMPLE_SECONDS) {
            val second = belt.seconds - belt.seconds % WorkoutPlayer.SAMPLE_SECONDS
            samples += Sample(second, belt.kmh, belt.incline, bpm)
        }
        seconds = belt.seconds
        meters = belt.meters
    }
}
