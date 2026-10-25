package app.zancada.workout

import java.time.Instant

/** The belt's speed and incline at [second] of a workout. */
data class Sample(val second: Int, val kmh: Float, val incline: Float)

/**
 * What a finished workout leaves behind. [estimated] is true when no real belt was driven,
 * and [error] holds the board's message when the workout ended on a failure.
 */
data class Summary(
    val programId: String,
    val start: Instant,
    val end: Instant,
    val seconds: Int,
    val meters: Float,
    val estimated: Boolean,
    val ascentM: Float,
    val averageKmh: Float,
    val maxKmh: Float,
    val samples: List<Sample>,
    val error: String?,
)
