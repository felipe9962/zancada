package app.zancada.programs

import kotlin.math.roundToInt

/** A walk filmed at eye level on YouTube for each themed program, played at the belt's pace. */
object WalkVideos {
    private val byProgram = mapOf(
        "beach" to "4y6Q8zGhIew",
        "mountain" to "2Tec_p1tXAs",
        "lighthouse" to "oJWtg2hMC20",
        "seafront" to "FwnJ6kgMpL8",
    )

    /** The pace these walks were filmed at, near enough. */
    private const val FILMED_KMH = 5f

    fun idFor(programId: String): String? = byProgram[programId]

    /** The belt's speed against the filmed pace, in the quarter steps YouTube offers, from 0.25 to 2. */
    fun rate(kmh: Float): Float = ((kmh / FILMED_KMH) * 4).roundToInt().coerceIn(1, 8) / 4f

    /** Below this the belt is starting or stopping, and the walk waits for it. */
    fun moving(kmh: Float): Boolean = kmh >= 1f
}
