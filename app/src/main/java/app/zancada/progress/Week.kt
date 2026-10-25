package app.zancada.progress

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.EnumSet

/** Trained days a week needs to keep the streak going. */
private const val STREAK_DAYS_PER_WEEK = 2

/** What weekly progress needs to know about a session. */
data class SessionBrief(val profileId: Long, val start: Instant, val seconds: Int)

/** A session counts for the local date it starts on. */
fun localDate(start: Instant, zone: ZoneId): LocalDate = start.atZone(zone).toLocalDate()

fun mondayOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/** Days on which a single profile adds up to [TRAINED_DAY_SECONDS] or more. */
fun trainedDays(sessions: List<SessionBrief>, zone: ZoneId): Set<LocalDate> =
    sessions
        .groupBy { it.profileId to localDate(it.start, zone) }
        .filterValues { sameDay -> sameDay.sumOf { it.seconds } >= TRAINED_DAY_SECONDS }
        .keys
        .mapTo(mutableSetOf()) { (_, date) -> date }

fun weekSeconds(sessions: List<SessionBrief>, today: LocalDate, zone: ZoneId): Int =
    sessions.thisWeek(today, zone).sumOf { it.seconds }

/**
 * Consecutive weeks with at least two trained days. The current week adds to the streak
 * once it qualifies, but never breaks it while it is still running.
 */
fun streak(sessions: List<SessionBrief>, today: LocalDate, zone: ZoneId): Int {
    val daysPerWeek = trainedDays(sessions.upTo(today, zone), zone).groupingBy(::mondayOf).eachCount()
    fun qualifies(monday: LocalDate) = (daysPerWeek[monday] ?: 0) >= STREAK_DAYS_PER_WEEK

    var monday = mondayOf(today)
    var weeks = if (qualifies(monday)) 1 else 0
    monday = monday.minusWeeks(1)
    while (qualifies(monday)) {
        weeks++
        monday = monday.minusWeeks(1)
    }
    return weeks
}

/**
 * This week's places by profile id, best first. Only profiles with a full minute this week
 * take part. More minutes rank higher, then more trained days; a full tie shares the place
 * (1, 1, 3).
 */
fun ranking(sessions: List<SessionBrief>, today: LocalDate, zone: ZoneId): Map<Long, Int> {
    val standings = sessions.thisWeek(today, zone)
        .groupBy { it.profileId }
        .map { (profileId, own) -> Standing(profileId, own.sumOf { it.seconds } / 60, trainedDays(own, zone).size) }
        .filter { it.minutes >= 1 }
        .sortedWith(compareByDescending(Standing::minutes).thenByDescending(Standing::trainedDays))

    val places = LinkedHashMap<Long, Int>()
    standings.forEachIndexed { index, standing ->
        val previous = standings.getOrNull(index - 1)
        places[standing.profileId] =
            if (previous != null && previous.ties(standing)) places.getValue(previous.profileId) else index + 1
    }
    return places
}

/** Days of this week on which at least one profile trained a full day on their own. */
fun householdWeek(sessions: List<SessionBrief>, today: LocalDate, zone: ZoneId): Set<DayOfWeek> =
    trainedDays(sessions.thisWeek(today, zone), zone).mapTo(EnumSet.noneOf(DayOfWeek::class.java)) { it.dayOfWeek }

private data class Standing(val profileId: Long, val minutes: Int, val trainedDays: Int) {
    fun ties(other: Standing) = minutes == other.minutes && trainedDays == other.trainedDays
}

/** Sessions dated after [today] come from a wrong clock and never count. */
private fun List<SessionBrief>.upTo(today: LocalDate, zone: ZoneId) =
    filter { localDate(it.start, zone) <= today }

private fun List<SessionBrief>.thisWeek(today: LocalDate, zone: ZoneId): List<SessionBrief> {
    val monday = mondayOf(today)
    return filter { localDate(it.start, zone) in monday..today }
}
