package app.zancada.heartrate

// The Heart Rate Measurement characteristic (0x2A37): a flags byte, then the reading.
private const val TWO_BYTE_READING = 0x01
private const val CONTACT_DETECTED = 0x02
private const val CONTACT_SUPPORTED = 0x04

/**
 * Beats per minute in a Heart Rate Measurement, or null when there is no reading to trust: cut
 * short, zero, or from a sensor that says it is not touching the skin.
 */
fun parseHeartRateMeasurement(value: ByteArray): Int? {
    val flags = value.firstOrNull()?.toInt() ?: return null
    if (flags and CONTACT_SUPPORTED != 0 && flags and CONTACT_DETECTED == 0) return null
    val bpm = if (flags and TWO_BYTE_READING != 0) {
        if (value.size < 3) return null
        value.unsigned(1) or (value.unsigned(2) shl 8)
    } else {
        if (value.size < 2) return null
        value.unsigned(1)
    }
    return bpm.takeIf { it > 0 }
}

private fun ByteArray.unsigned(index: Int) = this[index].toInt() and 0xFF
