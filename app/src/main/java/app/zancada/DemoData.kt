package app.zancada

import app.zancada.data.Repository
import app.zancada.workout.Summary
import java.time.Clock
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/**
 * A sample household for screenshots and the emulator, seeded only by debug builds started
 * with the `demo` extra and only into an empty database.
 */
object DemoData {
    private const val PROGRAM_ID = "beach"
    private val EVENING: LocalTime = LocalTime.of(18, 0)

    suspend fun seed(repository: Repository, clock: Clock = Clock.systemDefaultZone()) {
        if (repository.household().cards.isNotEmpty()) return

        val today = LocalDate.now(clock)
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val ana = repository.createProfile("Ana", "🐬", "CORAL", maxKmh = null)
        val javi = repository.createProfile("Javi", "🐢", "SEAWEED", maxKmh = null)
        val max = repository.createProfile("Maximiliano José", "🦊", "SUN", maxKmh = null)

        // This week: Ana leads, Maximiliano follows, Javi is third, so all three ranks show.
        val thisWeek = generateSequence(monday) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.toList()
        thisWeek.forEachIndexed { index, day ->
            when (index % 3) {
                0 -> repository.saveSession(ana, session(day, minutes = 40, clock))
                1 -> repository.saveSession(max, session(day, minutes = 30, clock))
                else -> repository.saveSession(javi, session(day, minutes = 20, clock))
            }
        }
        if (thisWeek.size < 3) {
            repository.saveSession(max, session(today, minutes = 25, clock))
            repository.saveSession(javi, session(today, minutes = 15, clock))
        }

        // Earlier weeks build streaks and levels.
        pastWeeks(repository, ana, monday, weeks = 6, daysPerWeek = 3, minutes = 45, clock)
        pastWeeks(repository, javi, monday, weeks = 2, daysPerWeek = 2, minutes = 25, clock)
        pastWeeks(repository, max, monday, weeks = 4, daysPerWeek = 1, minutes = 45, clock)
    }

    private suspend fun pastWeeks(
        repository: Repository,
        profileId: Long,
        monday: LocalDate,
        weeks: Int,
        daysPerWeek: Int,
        minutes: Int,
        clock: Clock,
    ) {
        for (week in 1..weeks) {
            val start = monday.minusWeeks(week.toLong())
            repeat(daysPerWeek) { day -> repository.saveSession(profileId, session(start.plusDays(day * 2L), minutes, clock)) }
        }
    }

    /** An evening walk on [day]; today's ends ten minutes ago so it is never in the future. */
    private fun session(day: LocalDate, minutes: Int, clock: Clock): Summary {
        val seconds = minutes * 60
        val start = if (day == LocalDate.now(clock)) {
            clock.instant().minus(Duration.ofSeconds(seconds + 600L))
        } else {
            day.atTime(EVENING).atZone(clock.zone).toInstant()
        }
        val averageKmh = 5.5f
        return Summary(
            programId = PROGRAM_ID,
            start = start,
            end = start.plusSeconds(seconds.toLong()),
            seconds = seconds,
            meters = averageKmh * seconds / 3.6f,
            estimated = true,
            ascentM = 0f,
            averageKmh = averageKmh,
            maxKmh = 6f,
            samples = emptyList(),
            error = null,
        )
    }
}
