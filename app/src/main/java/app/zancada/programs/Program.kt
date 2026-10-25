package app.zancada.programs

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Segment(
    @SerialName("duration_s") val durationS: Int,
    val kmh: Float,
    val incline: Float,
)

/** A themed workout. Its name and tagline are string resources keyed by [id]. */
@Serializable
data class Program(val id: String, val segments: List<Segment>) {
    val durationS: Int get() = segments.sumOf { it.durationS }
    val averageKmh: Float get() = timeWeighted { it.kmh }
    val averageIncline: Float get() = timeWeighted { it.incline }
    val intensity: Intensity get() = intensityOf(averageKmh, averageIncline)

    private fun timeWeighted(value: (Segment) -> Float): Float {
        val total = durationS
        if (total == 0) return 0f
        return segments.sumOf { value(it).toDouble() * it.durationS }.toFloat() / total
    }
}

enum class Intensity { GREEN, YELLOW, RED }

fun intensityOf(averageKmh: Float, averageIncline: Float): Intensity = when {
    averageKmh >= 6.5f || averageIncline >= 3f -> Intensity.RED
    averageKmh >= 5.5f || averageIncline >= 1.5f -> Intensity.YELLOW
    else -> Intensity.GREEN
}

fun parsePrograms(json: String): List<Program> = Json.decodeFromString(json)
