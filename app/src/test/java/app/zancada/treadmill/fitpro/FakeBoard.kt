package app.zancada.treadmill.fitpro

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * A stand-in for the console's board: answers requests the way the real one did on the belt,
 * and records every frame it was sent.
 */
class FakeBoard(initial: Map<Int, Float> = emptyMap()) : BoardLink {
    lateinit var session: BoardSession

    val values = mutableMapOf(
        Feature.SYSTEM_MODE to 1f,
        Feature.WORKOUT_STATE to 0f,
        Feature.KEY_COOKED to 0f,
        Feature.TARGET_KPH to 0f,
        Feature.TARGET_GRADE to 0f,
        Feature.CURRENT_GRADE to 0f,
        Feature.RUNNING_TIME to 0f,
        Feature.RUNNING_DISTANCE to 0f,
        Feature.MIN_KPH to 1.499f,
        Feature.MAX_KPH to 20f,
        Feature.MIN_GRADE to -3f,
        Feature.MAX_GRADE to 12f,
        Feature.CONTROLLER_ERROR to 0f,
        Feature.PULSE to 0f,
        Feature.CURRENT_CALORIES to 0f,
        Feature.VOLUME_PERCENT to 30f,
        Feature.FAN_STATE to 0f,
        Feature.IDLE_SYSTEM_MODE_LOCK to 0f,
    ).apply { putAll(initial) }

    /** Every request the session sent, in order. */
    val sent = mutableListOf<ByteArray>()

    /** When true the board reads requests but never answers. */
    var silent = false

    /** A write to this feature is answered with WRITE_VALUE_NOT_ALLOWED. */
    var refuseWritesTo: Int? = null

    /** An event the board sends just before answering the next write, like the 2 km/h it picks on its own. */
    var eventBeforeAnswer: Pair<Int, Float>? = null

    /** Runs once the board has answered a write: someone at the console between two requests. */
    var afterWrite: ((feature: Int, value: Float) -> Unit)? = null

    /** The board changes this feature but is slow to report it: its events never arrive. */
    var slowToReport: Int? = null

    /** The (feature, value) pairs of every write request sent, in order. */
    val writes: List<Pair<Int, Float>>
        get() = sent.filter { it[1].toInt() == RequestType.WRITE }.map { frame ->
            val buffer = ByteBuffer.wrap(frame, 3, 6).order(ByteOrder.LITTLE_ENDIAN)
            buffer.short.toInt() to buffer.float
        }

    override suspend fun send(frame: ByteArray): Boolean {
        sent += frame
        if (silent) return true
        when (frame[1].toInt()) {
            RequestType.UNSUBSCRIBE -> reply(ack(RequestType.UNSUBSCRIBE))
            RequestType.SUPPORTED_FEATURES -> {
                values.keys.chunked(8).forEach { reply(features(it)) }
                reply(features(emptyList()))
            }
            RequestType.EXTENDED -> reply(byteArrayOf(2, 0x1E, 0))
            RequestType.SUBSCRIBE -> {
                reply(ack(RequestType.SUBSCRIBE))
                val ids = ByteBuffer.wrap(frame, 3, frame[2].toInt()).order(ByteOrder.LITTLE_ENDIAN)
                while (ids.hasRemaining()) {
                    val id = ids.short.toInt()
                    reply(event(id, values.getValue(id)))
                }
            }
            RequestType.WRITE -> {
                val (feature, value) = writes.last()
                eventBeforeAnswer?.let { (staleFeature, staleValue) -> push(staleFeature, staleValue) }
                eventBeforeAnswer = null
                if (feature == refuseWritesTo || startsLocked(feature, value)) {
                    reply(error(RequestType.WRITE, 7))
                    afterWrite?.invoke(feature, value)
                    return true
                }
                reply(ack(RequestType.WRITE))
                // Like the real board, a value it already has gets the answer and no event.
                if (values[feature] != value) {
                    push(feature, value)
                    // The incline motor is instant here.
                    if (feature == Feature.TARGET_GRADE) push(Feature.CURRENT_GRADE, value)
                }
                if (feature == Feature.WORKOUT_STATE && value == BoardPhase.RUNNING.code.toFloat()) {
                    push(Feature.TARGET_KPH, 2f)
                }
                if (feature == Feature.WORKOUT_STATE && value == BoardPhase.PAUSED.code.toFloat()) {
                    push(Feature.TARGET_KPH, 0f)
                }
                if (feature == Feature.WORKOUT_STATE && value == BoardPhase.NONE.code.toFloat()) {
                    push(Feature.RUNNING_TIME, 0f)
                    push(Feature.RUNNING_DISTANCE, 0f)
                }
                afterWrite?.invoke(feature, value)
            }
        }
        return true
    }

    /** An error frame that answers nothing the session is waiting for. */
    fun reportError(code: Int) = reply(error(RequestType.WRITE, code))

    /** The board announces a new value on its own, as it does every second while running. */
    fun push(feature: Int, value: Float) {
        values[feature] = value
        if (feature != slowToReport) reply(event(feature, value))
    }

    /** Someone pressed the physical STOP: the board pauses the belt by itself. */
    fun pressStop() {
        push(Feature.TARGET_GRADE, values.getValue(Feature.TARGET_GRADE))
        push(Feature.KEY_COOKED, Key.STOP.toFloat())
        push(Feature.WORKOUT_STATE, BoardPhase.PAUSED.code.toFloat())
        push(Feature.TARGET_KPH, 0f)
    }

    /** Someone pressed the physical START while paused: the board resumes the belt at its own 2 km/h. */
    fun pressStart() {
        push(Feature.WORKOUT_STATE, BoardPhase.RUNNING.code.toFloat())
        push(Feature.KEY_COOKED, Key.START.toFloat())
        push(Feature.TARGET_KPH, 2f)
        push(Feature.KEY_COOKED, 0f)
    }

    fun clearSent() = sent.clear()

    /** Fresh from a power cycle the board is locked in idle, and refuses to run until unlocked. */
    private fun startsLocked(feature: Int, value: Float) =
        feature == Feature.WORKOUT_STATE && value == BoardPhase.RUNNING.code.toFloat() &&
            values[Feature.IDLE_SYSTEM_MODE_LOCK] == 1f

    private fun reply(frame: ByteArray) = session.receive(frame)

    private fun ack(type: Int) = byteArrayOf(2, 0x13, 1, type.toByte())

    private fun error(type: Int, code: Int) = byteArrayOf(2, 0x14, 2, type.toByte(), code.toByte())

    private fun features(ids: List<Int>): ByteArray {
        val payload = ByteBuffer.allocate(2 * ids.size).order(ByteOrder.LITTLE_ENDIAN)
        ids.forEach { payload.putShort(it.toShort()) }
        return byteArrayOf(2, 0x11, (2 * ids.size).toByte()) + payload.array()
    }

    companion object {
        fun event(feature: Int, value: Float): ByteArray =
            byteArrayOf(2, 0x15, 6) + ByteBuffer.allocate(6).order(ByteOrder.LITTLE_ENDIAN)
                .putShort(feature.toShort()).putFloat(value).array()
    }
}
