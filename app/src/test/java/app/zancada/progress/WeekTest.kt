package app.zancada.progress

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class WeekTest {
    private val zone = ZoneId.of("Europe/Madrid")

    // Sunday, and the day clocks go back (02:00 CET).
    private val today = LocalDate.of(2026, 10, 25)

    private fun instant(localDateTime: String): Instant =
        LocalDateTime.parse(localDateTime).atZone(zone).toInstant()

    private fun session(profileId: Long, localDateTime: String, minutes: Int) =
        SessionBrief(profileId, instant(localDateTime), minutes * 60)

    /** Two 12-minute sessions on the Monday and Tuesday of the week starting [monday]. */
    private fun twoDays(monday: String): List<SessionBrief> {
        val date = LocalDate.parse(monday)
        return listOf(session(1, "${date}T09:00", 12), session(1, "${date.plusDays(1)}T09:00", 12))
    }

    private fun oneDay(monday: String) = listOf(session(1, "${monday}T09:00", 12))

    @Test
    fun `sunday night belongs to the current week`() {
        assertEquals(LocalDate.of(2026, 10, 19), mondayOf(localDate(instant("2026-10-25T23:30"), zone)))
    }

    @Test
    fun `just after midnight on monday belongs to the next week`() {
        assertEquals(LocalDate.of(2026, 10, 26), mondayOf(localDate(instant("2026-10-26T00:10"), zone)))
    }

    @Test
    fun `sessions on the same day add up to a trained day`() {
        val sessions = listOf(session(1, "2026-10-20T08:00", 6), session(1, "2026-10-20T20:00", 6))
        assertEquals(setOf(LocalDate.of(2026, 10, 20)), trainedDays(sessions, zone))
    }

    @Test
    fun `no sessions means no streak`() {
        assertEquals(0, streak(emptyList(), today, zone))
    }

    @Test
    fun `two trained days this week count as a one week streak`() {
        val sessions = listOf(session(1, "2026-10-19T09:00", 12), session(1, "2026-10-20T09:00", 12))
        assertEquals(1, streak(sessions, today, zone))
    }

    @Test
    fun `an unfinished week does not break the streak yet`() {
        assertEquals(1, streak(twoDays("2026-10-12"), today, zone))
    }

    @Test
    fun `a week with fewer than two trained days ends the streak`() {
        val sessions = twoDays("2026-10-19") + twoDays("2026-10-12") + oneDay("2026-10-05")
        assertEquals(2, streak(sessions, today, zone))
    }

    @Test
    fun `equal minutes and days share a place`() {
        val sessions = listOf(
            session(1, "2026-10-20T09:00", 30),
            session(2, "2026-10-21T09:00", 30),
            session(3, "2026-10-22T09:00", 12),
            session(4, "2026-10-05T09:00", 50), // not this week, so not ranked
        )
        assertEquals(mapOf(1L to 1, 2L to 1, 3L to 3), ranking(sessions, today, zone))
    }

    @Test
    fun `more trained days break a tie in minutes`() {
        val sessions = listOf(
            session(1, "2026-10-20T09:00", 30),
            session(2, "2026-10-20T09:00", 15),
            session(2, "2026-10-21T09:00", 15),
        )
        assertEquals(mapOf(2L to 1, 1L to 2), ranking(sessions, today, zone))
    }

    @Test
    fun `a household day lights up only when one profile trained it`() {
        val sessions = listOf(
            session(1, "2026-10-20T09:00", 10),
            session(1, "2026-10-21T09:00", 5),
            session(2, "2026-10-21T10:00", 5),
        )
        assertEquals(setOf(DayOfWeek.TUESDAY), householdWeek(sessions, today, zone))
    }

    @Test
    fun `sessions from a wrong clock never count this week`() {
        val odd = listOf(
            SessionBrief(1, Instant.parse("2030-01-01T10:00:00Z"), 1800),
            SessionBrief(1, Instant.EPOCH, 1800),
        )
        assertEquals(emptyMap<Long, Int>(), ranking(odd, today, zone))
        assertEquals(0, weekSeconds(odd, today, zone))
        assertEquals(0, streak(odd, today, zone))
    }
}
