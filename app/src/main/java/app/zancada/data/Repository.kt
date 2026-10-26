package app.zancada.data

import app.zancada.progress.LevelInfo
import app.zancada.progress.SessionBrief
import app.zancada.progress.householdWeek
import app.zancada.progress.levelFor
import app.zancada.progress.localDate
import app.zancada.progress.ranking
import app.zancada.progress.sessionXp
import app.zancada.progress.streak
import app.zancada.progress.weekSeconds
import app.zancada.workout.Summary
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

/** Sessions shorter than this are not worth keeping. */
const val MIN_SAVED_SECONDS = 60

/** A profile name has 1 to this many characters once trimmed. */
const val MAX_NAME_LENGTH = 16

data class ProfileCard(
    val profile: Profile,
    val level: LevelInfo,
    val streak: Int,
    val rank: Int?,
    val weekSeconds: Int,
)

data class Household(val cards: List<ProfileCard>, val weekDays: Set<DayOfWeek>)

data class SaveResult(
    val sessionId: Long,
    val xp: Int,
    val before: LevelInfo,
    val after: LevelInfo,
    val rankBefore: Int?,
    val rankAfter: Int?,
)

class Repository(
    db: ZancadaDatabase,
    private val clock: Clock,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private val profileDao = db.profiles()
    private val sessionDao = db.sessions()

    fun profiles(): Flow<List<Profile>> = profileDao.observeAll()

    /** Null when no profile has [id]. */
    suspend fun profile(id: Long): Profile? = profileDao.get(id)

    /** @throws IllegalArgumentException when the trimmed [name] is empty or too long. */
    suspend fun createProfile(name: String, animal: String, color: String, maxKmh: Float?, weightKg: Int? = null): Long =
        profileDao.insert(
            Profile(name = validName(name), animal = animal, color = color, maxKmh = maxKmh, createdAt = clock.millis(), weightKg = weightKg),
        )

    /** @throws IllegalArgumentException when the trimmed name is empty or too long. */
    suspend fun updateProfile(profile: Profile) = profileDao.update(profile.copy(name = validName(profile.name)))

    suspend fun deleteProfile(id: Long) = profileDao.delete(id)

    suspend fun countSessions(profileId: Long): Int = sessionDao.count(profileId)

    /** A snapshot, not a Flow: the picker asks again each time it opens, so a new week shows up. */
    suspend fun household(): Household {
        val zone = zone()
        val today = localDate(clock.instant(), zone)
        val sessions = sessionDao.all()
        val briefs = sessions.map { it.brief() }
        val places = ranking(briefs, today, zone)
        val cards = profileDao.all().map { profile ->
            val own = briefs.filter { it.profileId == profile.id }
            ProfileCard(
                profile = profile,
                level = levelFor(sessions.totalXp(profile.id)),
                streak = streak(own, today, zone),
                rank = places[profile.id],
                weekSeconds = weekSeconds(own, today, zone),
            )
        }
        return Household(cards, householdWeek(briefs, today, zone))
    }

    /** Stores [summary] for [profileId], or returns null without writing when it is under a minute. */
    suspend fun saveSession(profileId: Long, summary: Summary): SaveResult? {
        if (summary.seconds < MIN_SAVED_SECONDS) return null
        val zone = zone()
        val today = localDate(clock.instant(), zone)
        val day = localDate(summary.start, zone)
        val sessions = sessionDao.all()
        val earlierToday = sessions
            .filter { it.profileId == profileId && localDate(Instant.ofEpochMilli(it.startedAt), zone) == day }
            .sumOf { it.seconds }
        val xp = sessionXp(summary.seconds, earlierToday)
        val xpBefore = sessions.totalXp(profileId)

        val sessionId = sessionDao.insertWithSamples(summary.toSession(profileId, xp), summary.toSampleRows())

        val briefsBefore = sessions.map { it.brief() }
        val briefsAfter = briefsBefore + SessionBrief(profileId, summary.start, summary.seconds)
        return SaveResult(
            sessionId = sessionId,
            xp = xp,
            before = levelFor(xpBefore),
            after = levelFor(xpBefore + xp),
            rankBefore = ranking(briefsBefore, today, zone)[profileId],
            rankAfter = ranking(briefsAfter, today, zone)[profileId],
        )
    }

    /** Newest first. */
    fun history(profileId: Long): Flow<List<Session>> = sessionDao.observeHistory(profileId)

    suspend fun samples(sessionId: Long): List<SampleRow> = sessionDao.samples(sessionId)

    private fun validName(name: String): String {
        val trimmed = name.trim()
        require(trimmed.codePointCount(0, trimmed.length) in 1..MAX_NAME_LENGTH) {
            "A profile name has 1 to $MAX_NAME_LENGTH characters"
        }
        return trimmed
    }
}

private fun Session.brief() = SessionBrief(profileId, Instant.ofEpochMilli(startedAt), seconds)

private fun List<Session>.totalXp(profileId: Long) = filter { it.profileId == profileId }.sumOf { it.xp }

private fun Summary.toSession(profileId: Long, xp: Int) = Session(
    profileId = profileId,
    startedAt = start.toEpochMilli(),
    endedAt = end.toEpochMilli(),
    programId = programId,
    seconds = seconds,
    meters = meters,
    estimated = estimated,
    ascentM = ascentM,
    averageKmh = averageKmh,
    maxKmh = maxKmh,
    xp = xp,
    kcal = kcal,
    averageBpm = averageBpm,
    maxBpm = maxBpm,
)

private fun Summary.toSampleRows() =
    samples.map { SampleRow(sessionId = 0, second = it.second, kmh = it.kmh, incline = it.incline, bpm = it.bpm) }
