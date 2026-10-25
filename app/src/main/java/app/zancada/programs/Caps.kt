package app.zancada.programs

import app.zancada.treadmill.Limits

/** The speed and incline range a workout may use. Clamping never throws. */
data class Caps(
    val minKmh: Float,
    val maxKmh: Float,
    val minIncline: Float,
    val maxIncline: Float,
) {
    fun clampKmh(value: Float): Float = value.coerceIn(minKmh, maxKmh)
    fun clampIncline(value: Float): Float = value.coerceIn(minIncline, maxIncline)

    companion object {
        const val GUEST_MAX_KMH = 10f
        const val GUEST_MAX_INCLINE = 10f

        /** Narrows the board [limits] with the profile's own cap, or the guest cap. */
        fun forProfile(limits: Limits, profileMaxKmh: Float?, guest: Boolean): Caps {
            var maxKmh = limits.maxKmh
            var maxIncline = limits.maxIncline
            if (profileMaxKmh != null) maxKmh = minOf(maxKmh, profileMaxKmh)
            if (guest) {
                maxKmh = minOf(maxKmh, GUEST_MAX_KMH)
                maxIncline = minOf(maxIncline, GUEST_MAX_INCLINE)
            }
            return Caps(
                minKmh = limits.minKmh,
                maxKmh = maxKmh.coerceAtLeast(limits.minKmh),
                minIncline = limits.minIncline,
                maxIncline = maxIncline.coerceAtLeast(limits.minIncline),
            )
        }
    }
}
