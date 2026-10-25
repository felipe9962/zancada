package app.zancada.progress

/** Seconds of training a day needs to count as a trained day. */
const val TRAINED_DAY_SECONDS = 600

/** Extra XP for the session that first takes a day past [TRAINED_DAY_SECONDS]. */
const val DAILY_BONUS_XP = 15

private const val BASE_LEVEL_COST = 60
private const val LEVEL_COST_STEP = 30
private const val MAX_LEVEL_COST = 300
private const val SEGMENTS = 10

/** XP needed to go from [level] to the next one: 60, 90, 120… up to 300. */
fun xpToLevelUp(level: Int): Int =
    minOf(BASE_LEVEL_COST + LEVEL_COST_STEP * (level - 1), MAX_LEVEL_COST)

data class LevelInfo(val level: Int, val xpInLevel: Int, val xpToNext: Int) {
    /** How many of the ten progress segments are full. */
    val filledSegments: Int get() = xpInLevel * SEGMENTS / xpToNext
}

/** Level 1 starts at 0 XP; each level costs [xpToLevelUp]. */
fun levelFor(totalXp: Int): LevelInfo {
    var level = 1
    var xpInLevel = totalXp
    while (xpInLevel >= xpToLevelUp(level)) {
        xpInLevel -= xpToLevelUp(level)
        level++
    }
    return LevelInfo(level, xpInLevel, xpToLevelUp(level))
}

/** One XP per full minute, plus [DAILY_BONUS_XP] if this session completes the trained day. */
fun sessionXp(seconds: Int, earlierSecondsToday: Int): Int {
    val completesTrainedDay = earlierSecondsToday < TRAINED_DAY_SECONDS &&
        earlierSecondsToday + seconds >= TRAINED_DAY_SECONDS
    return seconds / 60 + if (completesTrainedDay) DAILY_BONUS_XP else 0
}
