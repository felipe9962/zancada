package app.zancada.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.zancada.workout.Sample
import app.zancada.workout.Summary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
class RepositoryTest {
    private val zone = ZoneId.of("Europe/Madrid")
    private val clock = Clock.fixed(ZonedDateTime.of(2026, 10, 25, 12, 0, 0, 0, zone).toInstant(), zone)
    private lateinit var db: ZancadaDatabase
    private lateinit var repository: Repository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), ZancadaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = Repository(db, clock) { zone }
    }

    @After
    fun tearDown() = db.close()

    private fun summary(seconds: Int, samples: Int = 0) = Summary(
        programId = "beach",
        start = clock.instant(),
        end = clock.instant().plusSeconds(seconds.toLong()),
        seconds = seconds,
        meters = seconds * 1.4f,
        estimated = true,
        ascentM = 0f,
        averageKmh = 5f,
        maxKmh = 5f,
        samples = List(samples) { Sample(second = (it + 1) * 5, kmh = 5f, incline = 0f) },
        error = null,
    )

    private fun count(table: String) = db.query("SELECT COUNT(*) FROM $table", null).use {
        it.moveToFirst()
        it.getInt(0)
    }

    @Test
    fun `a session earns minutes plus the daily bonus once`() = runTest {
        val ana = repository.createProfile("Ana", "🐬", "CORAL", maxKmh = null)

        val first = repository.saveSession(ana, summary(1500))!!
        assertEquals(40, first.xp)
        assertEquals(1, first.after.level)

        val second = repository.saveSession(ana, summary(1500))!!
        assertEquals(25, second.xp)
        assertEquals(2, second.after.level)
    }

    @Test
    fun `less than a minute is not saved`() = runTest {
        val ana = repository.createProfile("Ana", "🐬", "CORAL", maxKmh = null)

        assertNull(repository.saveSession(ana, summary(59)))
        assertEquals(0, repository.countSessions(ana))
    }

    @Test
    fun `saving reports the place before and after`() = runTest {
        val ana = repository.createProfile("Ana", "🐬", "CORAL", maxKmh = null)
        val javi = repository.createProfile("Javi", "🐢", "SEAWEED", maxKmh = null)
        repository.saveSession(javi, summary(1200))

        val saved = repository.saveSession(ana, summary(1500))!!
        assertNull(saved.rankBefore)
        assertEquals(1, saved.rankAfter)
        assertEquals(2, repository.household().cards.first { it.profile.id == javi }.rank)
    }

    @Test
    fun `deleting a profile deletes its sessions and samples`() = runTest {
        val ana = repository.createProfile("Ana", "🐬", "CORAL", maxKmh = null)
        repository.saveSession(ana, summary(600, samples = 2))

        repository.deleteProfile(ana)
        assertEquals(0, count("sessions"))
        assertEquals(0, count("samples"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a name longer than 16 characters is rejected`() = runTest {
        repository.createProfile("Maximiliano José A", "🦊", "SUN", maxKmh = null)
        Unit
    }

    @Test
    fun `the household week lights up the days trained`() = runTest {
        val ana = repository.createProfile("Ana", "🐬", "CORAL", maxKmh = null)
        repository.saveSession(ana, summary(700))

        assertEquals(setOf(DayOfWeek.SUNDAY), repository.household().weekDays)
    }

    @Test
    fun `samples are stored under their session`() = runTest {
        val ana = repository.createProfile("Ana", "🐬", "CORAL", maxKmh = null)
        val saved = repository.saveSession(ana, summary(600, samples = 2))!!

        assertEquals(listOf(saved.sessionId), repository.history(ana).first().map { it.id })
        assertEquals(listOf(5, 10), repository.samples(saved.sessionId).map { it.second })
    }

    @Test
    fun `kcal and pulse are stored with the session and its samples`() = runTest {
        val ana = repository.createProfile("Ana", "🐬", "CORAL", maxKmh = null)
        val summary = summary(600).copy(
            kcal = 42,
            averageBpm = 118,
            maxBpm = 141,
            samples = listOf(Sample(second = 5, kmh = 5f, incline = 0f, bpm = 117), Sample(second = 10, kmh = 5f, incline = 0f)),
        )
        val saved = repository.saveSession(ana, summary)!!

        val session = repository.history(ana).first().single()
        assertEquals(42, session.kcal)
        assertEquals(118, session.averageBpm)
        assertEquals(141, session.maxBpm)
        assertEquals(listOf(117, null), repository.samples(saved.sessionId).map { it.bpm })
    }

    @Test
    fun `a profile is found by its id`() = runTest {
        val ana = repository.createProfile("Ana", "🐬", "CORAL", maxKmh = 9f)

        assertEquals(9f, repository.profile(ana)?.maxKmh)
        assertNull(repository.profile(ana + 1))
    }
}
