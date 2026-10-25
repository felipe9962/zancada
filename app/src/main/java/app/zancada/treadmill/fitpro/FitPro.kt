package app.zancada.treadmill.fitpro

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Feature ids the console's board (FitPro2, "iFIT-LargeX") reads and writes. Values always travel as float32. */
object Feature {
    const val SYSTEM_MODE = 102

    /** 1 while the board refuses to leave idle; it powers up locked and iFit unlocked it at every start. */
    const val IDLE_SYSTEM_MODE_LOCK = 103
    const val USER_WEIGHT_KG = 105
    const val KEY_COOKED = 109
    const val VOLUME_PERCENT = 111
    const val FAN_STATE = 129
    const val CURRENT_CALORIES = 202
    const val PULSE = 222
    const val AVERAGE_PULSE = 227
    const val MAX_PULSE = 228
    const val RUNNING_DISTANCE = 254
    const val TARGET_KPH = 301
    const val MIN_KPH = 303
    const val MAX_KPH = 304
    const val TARGET_GRADE = 401
    const val CURRENT_GRADE = 402
    const val MIN_GRADE = 403
    const val MAX_GRADE = 404
    const val WORKOUT_STATE = 602
    const val RUNNING_TIME = 604
    const val CONTROLLER_ERROR = 2108
}

/** Values of [Feature.WORKOUT_STATE]. */
enum class BoardPhase(val code: Int) {
    NONE(0),
    READY_TO_START(1),
    WARM_UP(2),
    RUNNING(3),
    COOL_DOWN(4),
    PAUSED(5),
    RESULTS(6),
    OFF_MACHINE(7),
    ;

    companion object {
        fun of(value: Float?): BoardPhase? = entries.firstOrNull { it.code.toFloat() == value }
    }
}

/** Values of [Feature.SYSTEM_MODE]. */
object SystemMode {
    const val IDLE = 1

    /** The safety key is out. */
    const val KEY_OUT = 2
    const val WORKOUT = 3
    const val ERROR = 5
}

/** Values of [Feature.KEY_COOKED], the console's physical buttons. */
object Key {
    const val STOP = 1
    const val START = 2
    const val SPEED_UP = 3
    const val SPEED_DOWN = 4
    const val INCLINE_UP = 5
    const val INCLINE_DOWN = 6
    const val FAN_UP = 50
    const val FAN_DOWN = 51
}

/** Request types; acks and errors name the request they answer with the same code. */
object RequestType {
    const val SUBSCRIBE = 0x01
    const val WRITE = 0x02
    const val SUPPORTED_FEATURES = 0x06
    const val UNSUBSCRIBE = 0x07
    const val EXTENDED = 0x0E
}

/** A frame the board sent. */
sealed interface Frame {
    /** One page of supported feature ids; an empty page ends the list. */
    data class Features(val ids: List<Int>) : Frame

    data class Ack(val requestType: Int) : Frame

    data class Error(val requestType: Int, val code: Int) : Frame

    data class Event(val feature: Int, val value: Float) : Frame

    /** The answer to an extended request such as the product info; its contents are not used. */
    data object Extended : Frame
}

/** Encodes requests and decodes responses. Requests are `02 type length payload 00`. */
object FitPro {
    private const val CHANNEL = 0x02
    private const val RESPONSE_FEATURES = 1
    private const val RESPONSE_ACK = 3
    private const val RESPONSE_ERROR = 4
    private const val RESPONSE_EVENT = 5
    private const val RESPONSE_EXTENDED = 14
    private const val PRODUCT_INFO = 0x02

    /** The board takes at most this many ids in one subscribe request. */
    const val MAX_SUBSCRIBE_IDS = 8

    fun write(feature: Int, value: Float): ByteArray {
        val payload = ByteBuffer.allocate(6).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(feature.toShort())
            .putFloat(value)
            .array()
        return request(RequestType.WRITE, payload)
    }

    fun pause(): ByteArray = write(Feature.WORKOUT_STATE, BoardPhase.PAUSED.code.toFloat())

    fun subscribe(features: List<Int>): ByteArray {
        require(features.size in 1..MAX_SUBSCRIBE_IDS) { "subscribe takes 1 to $MAX_SUBSCRIBE_IDS ids" }
        val payload = ByteBuffer.allocate(2 * features.size).order(ByteOrder.LITTLE_ENDIAN)
        features.forEach { payload.putShort(it.toShort()) }
        return request(RequestType.SUBSCRIBE, payload.array())
    }

    fun unsubscribeAll(): ByteArray = request(RequestType.UNSUBSCRIBE, ByteArray(0))

    fun supportedFeatures(): ByteArray = byteArrayOf(CHANNEL.toByte(), RequestType.SUPPORTED_FEATURES.toByte(), 0)

    fun productInfo(): ByteArray = request(RequestType.EXTENDED, byteArrayOf(PRODUCT_INFO.toByte()))

    /** Decodes one whole frame; null for other channels and frames this app does not use. */
    fun parse(frame: ByteArray): Frame? {
        if (frame.size < 3 || frame[0].toInt() != CHANNEL) return null
        val length = frame[2].toInt() and 0xFF
        if (frame.size < 3 + length) return null
        return when (frame[1].toInt() and 0x0F) {
            RESPONSE_FEATURES -> Frame.Features((0 until length / 2).map { u16(frame, 3 + 2 * it) })
            RESPONSE_ACK -> if (length >= 1) Frame.Ack(frame[3].toInt() and 0x0F) else null
            RESPONSE_ERROR -> if (length >= 2) Frame.Error(frame[3].toInt() and 0x0F, frame[4].toInt() and 0xFF) else null
            RESPONSE_EVENT -> if (length >= 6) Frame.Event(u16(frame, 3), f32(frame, 5)) else null
            RESPONSE_EXTENDED -> Frame.Extended
            else -> null
        }
    }

    fun hex(bytes: ByteArray): String = bytes.joinToString(" ") { "%02X".format(it) }

    private fun request(type: Int, payload: ByteArray): ByteArray =
        byteArrayOf(CHANNEL.toByte(), type.toByte(), payload.size.toByte()) + payload + 0

    private fun u16(bytes: ByteArray, at: Int): Int = (bytes[at].toInt() and 0xFF) or ((bytes[at + 1].toInt() and 0xFF) shl 8)

    private fun f32(bytes: ByteArray, at: Int): Float = ByteBuffer.wrap(bytes, at, 4).order(ByteOrder.LITTLE_ENDIAN).float
}

/**
 * Splits the packets read from the board into frames. The board repeats its last packet on every
 * read while it has nothing new, so a packet identical to the previous one is dropped.
 */
class PacketReader {
    private var previous: ByteArray? = null

    fun read(packet: ByteArray): List<Frame> {
        if (previous.contentEquals(packet)) return emptyList()
        previous = packet.copyOf()
        val frames = mutableListOf<Frame>()
        var offset = 0
        while (offset + 3 <= packet.size && packet[offset].toInt() != 0) {
            val end = offset + 3 + (packet[offset + 2].toInt() and 0xFF)
            if (end > packet.size) break
            FitPro.parse(packet.copyOfRange(offset, end))?.let(frames::add)
            offset = end
        }
        return frames
    }
}
