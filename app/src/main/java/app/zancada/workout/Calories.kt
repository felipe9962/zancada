package app.zancada.workout

// ACSM metabolic equations, net of the 3.5 ml/kg/min spent at rest: what the watches and the
// health apps call active energy.
private const val WALKING_ML_PER_METRE = 0.1f
private const val WALKING_ML_PER_METRE_CLIMBED = 1.8f
private const val RUNNING_ML_PER_METRE = 0.2f
private const val RUNNING_ML_PER_METRE_CLIMBED = 0.9f
private const val KCAL_PER_LITRE_OF_OXYGEN = 5f

// The belt cannot tell walking from running, so the equations blend across this band.
private const val WALKING_UP_TO_KMH = 6f
private const val RUNNING_FROM_KMH = 8f

/** Active kilocalories a minute at [kmh] and [inclinePercent], or null without a weight. Downhill counts as flat. */
fun activeKcalPerMinute(kmh: Float, inclinePercent: Float, weightKg: Int?): Float? {
    if (weightKg == null) return null
    val metresPerMinute = kmh * 1000 / 60
    val grade = inclinePercent.coerceAtLeast(0f) / 100
    val walking = metresPerMinute * (WALKING_ML_PER_METRE + WALKING_ML_PER_METRE_CLIMBED * grade)
    val running = metresPerMinute * (RUNNING_ML_PER_METRE + RUNNING_ML_PER_METRE_CLIMBED * grade)
    val runningShare = ((kmh - WALKING_UP_TO_KMH) / (RUNNING_FROM_KMH - WALKING_UP_TO_KMH)).coerceIn(0f, 1f)
    val mlPerKgPerMinute = walking + (running - walking) * runningShare
    return mlPerKgPerMinute * weightKg / 1000 * KCAL_PER_LITRE_OF_OXYGEN
}
