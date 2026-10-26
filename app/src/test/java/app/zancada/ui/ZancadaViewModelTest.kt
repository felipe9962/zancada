package app.zancada.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.zancada.data.Repository
import app.zancada.data.Profile
import app.zancada.data.ZancadaDatabase
import app.zancada.heartrate.FakeHeartRateMonitor
import app.zancada.heartrate.MonitorDevice
import app.zancada.heartrate.MonitorStatus
import app.zancada.programs.Program
import app.zancada.programs.Segment
import app.zancada.treadmill.Phase
import app.zancada.treadmill.SimulatedTreadmill
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ZancadaViewModelTest {
    private lateinit var db: ZancadaDatabase
    private lateinit var repository: Repository
    private lateinit var viewModel: ZancadaViewModel
    private val heartRate = FakeHeartRateMonitor()
    private val strap = MonitorDevice("Polar H10 7A21", "C4:7A:21:00:00:01")

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        // Queries run on the calling thread, so every coroutine stays on the test scheduler.
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), ZancadaDatabase::class.java)
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .allowMainThreadQueries()
            .build()
        repository = Repository(db, Clock.systemDefaultZone())
        viewModel = ZancadaViewModel(
            repository,
            programs = emptyList(),
            createTreadmill = { SimulatedTreadmill(it) },
            Clock.systemDefaultZone(),
            background = CoroutineScope(Dispatchers.Main),
            heartRate = heartRate,
        )
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `starts on the picker and back there does nothing`() {
        assertEquals(Screen.Picker, viewModel.screen.value)
        assertFalse(viewModel.back())
        assertEquals(Screen.Picker, viewModel.screen.value)
    }

    @Test
    fun `back returns to the previous screen`() {
        viewModel.navigate(Screen.Home(profileId = null))
        viewModel.navigate(Screen.History(profileId = 3))

        assertTrue(viewModel.back())
        assertEquals(Screen.Home(profileId = null), viewModel.screen.value)
        assertTrue(viewModel.back())
        assertEquals(Screen.Picker, viewModel.screen.value)
    }

    @Test
    fun `back from all apps returns to the picker`() {
        viewModel.navigate(Screen.AllApps)

        assertTrue(viewModel.back())
        assertEquals(Screen.Picker, viewModel.screen.value)
    }

    @Test
    fun `saving a new profile adds it and returns to the picker`() = runTest {
        viewModel.navigate(Screen.Editor(profile = null))

        viewModel.saveProfile(existing = null, name = "Bea", animal = "🐙", color = "SEAWEED", maxKmh = null, weightKg = null)
        val household = withContext(Dispatchers.Default) {
            withTimeout(5_000) { viewModel.household.filterNotNull().first() }
        }

        assertEquals(listOf("Bea"), household.cards.map { it.profile.name })
        assertEquals(Screen.Picker, viewModel.screen.value)
    }

    @Test
    fun `saving an edited profile keeps its id`() = runTest {
        val id = repository.createProfile("Ana", "🐬", "CORAL", maxKmh = null)
        val ana = repository.household().cards.single().profile
        viewModel.navigate(Screen.Editor(ana))

        viewModel.saveProfile(existing = ana, name = "Anita", animal = "🐬", color = "CORAL", maxKmh = 9f, weightKg = 64)
        val household = withContext(Dispatchers.Default) {
            withTimeout(5_000) { viewModel.household.filterNotNull().first() }
        }

        val edited = household.cards.single().profile
        assertEquals(id, edited.id)
        assertEquals("Anita", edited.name)
        assertEquals(9f, edited.maxKmh)
        assertEquals(64, edited.weightKg)
        assertEquals(Screen.Picker, viewModel.screen.value)
    }

    @Test
    fun `deleting a profile removes it and returns to the picker`() = runTest {
        repository.createProfile("Ana", "🐬", "CORAL", maxKmh = null)
        val ana = repository.household().cards.single().profile
        viewModel.navigate(Screen.Editor(ana))

        viewModel.deleteProfile(ana)
        val household = withContext(Dispatchers.Default) {
            withTimeout(5_000) { viewModel.household.filterNotNull().first() }
        }

        assertTrue(household.cards.isEmpty())
        assertEquals(Screen.Picker, viewModel.screen.value)
    }

    @Test
    fun `refreshing loads the household`() = runTest {
        repository.createProfile("Ana", "🐬", "CORAL", maxKmh = null)

        viewModel.refreshHousehold()
        val household = withContext(Dispatchers.Default) {
            withTimeout(5_000) { viewModel.household.filterNotNull().first() }
        }

        assertEquals(listOf("Ana"), household.cards.map { it.profile.name })
    }

    @Test
    fun `a profile workout keeps under the profile's top speed`() = runTest {
        val id = repository.createProfile("Ana", "🐬", "CORAL", maxKmh = 6f)

        viewModel.startWorkout(id, program = null)
        withContext(Dispatchers.Default) {
            withTimeout(5_000) { viewModel.screen.first { it == Screen.Workout } }
        }
        viewModel.player!!.adjustKmh(10f)
        advanceTimeBy(10_000)

        assertEquals(6f, viewModel.treadmill!!.state.value.kmh)
    }

    @Test
    fun `a guest workout keeps under the guest caps`() = runTest {
        viewModel.startWorkout(profileId = null, program = null)
        withContext(Dispatchers.Default) {
            withTimeout(5_000) { viewModel.screen.first { it == Screen.Workout } }
        }
        viewModel.player!!.adjustKmh(15f)
        viewModel.player!!.adjustIncline(15f)
        advanceTimeBy(30_000)

        assertEquals(10f, viewModel.treadmill!!.state.value.kmh)
        assertEquals(10f, viewModel.treadmill!!.state.value.incline)
    }

    @Test
    fun `a second start while one is running is ignored`() = runTest {
        viewModel.startWorkout(profileId = null, program = null)
        withContext(Dispatchers.Default) {
            withTimeout(5_000) { viewModel.screen.first { it == Screen.Workout } }
        }
        val first = viewModel.treadmill

        viewModel.startWorkout(profileId = null, program = null)

        assertTrue(first === viewModel.treadmill)
    }

    @Test
    fun `back during a workout stays on it`() = runTest {
        startAndWait(profileId = null)
        advanceTimeBy(5_000)

        assertTrue(viewModel.back())
        assertEquals(Screen.Workout, viewModel.screen.value)
        assertEquals(Phase.RUNNING, viewModel.treadmill!!.state.value.phase)
    }

    @Test
    fun `back during a workout hints at stop for three seconds`() = runTest {
        startAndWait(profileId = null)
        advanceTimeBy(5_000)

        viewModel.back()
        assertTrue(viewModel.stopHint.value)
        advanceTimeBy(2_900)
        assertTrue(viewModel.stopHint.value)
        advanceTimeBy(200)
        assertFalse(viewModel.stopHint.value)
    }

    @Test
    fun `a workout whose screen goes away for good stops the belt`() = runTest {
        val store = ViewModelStore()
        ViewModelProvider.create(store, viewModelFactory { initializer { viewModel } })[ZancadaViewModel::class]
        startAndWait(profileId = null)
        advanceTimeBy(5_000)
        val belt = viewModel.treadmill!!
        assertEquals(Phase.RUNNING, belt.state.value.phase)

        store.clear()

        assertEquals(Phase.IDLE, belt.state.value.phase)
    }

    @Test
    fun `a guest workout saves nothing`() = runTest {
        startAndWait(profileId = null)
        advanceTimeBy(70_000)

        viewModel.finishWorkout()
        val results = awaitResults()

        assertNull(results.profileId)
        assertNull(results.saved)
        assertEquals(0, countSessions())
    }

    @Test
    fun `a profile workout is saved`() = runTest {
        val id = repository.createProfile("Ana", "🐬", "CORAL", maxKmh = null)
        startAndWait(profileId = id)
        advanceTimeBy(70_000)

        viewModel.finishWorkout()
        val results = awaitResults()

        assertEquals(id, results.profileId)
        assertNotNull(results.saved)
        assertTrue(results.summary.seconds >= 60)
        assertEquals(1, countSessions())
        assertNull(viewModel.player)
        assertNull(viewModel.treadmill)
    }

    @Test
    fun `the end of a program shows the results`() = runTest {
        startAndWait(profileId = null, program = Program("beach", listOf(Segment(90, 4f, 0f))))
        advanceTimeBy(95_000)

        val results = awaitResults()

        assertEquals("beach", results.summary.programId)
        assertNull(viewModel.player)
    }

    @Test
    fun `results go back to the profile home`() = runTest {
        val id = repository.createProfile("Ana", "🐬", "CORAL", maxKmh = null)
        viewModel.navigate(Screen.Home(id))
        startAndWait(profileId = id)
        advanceTimeBy(70_000)

        viewModel.finishWorkout()
        awaitResults()

        assertTrue(viewModel.back())
        assertEquals(Screen.Home(id), viewModel.screen.value)
    }

    @Test
    fun `a saved workout refreshes the household before the results`() = runTest {
        val id = repository.createProfile("Ana", "🐬", "CORAL", maxKmh = null)
        viewModel.refreshHousehold()
        startAndWait(profileId = id)
        advanceTimeBy(70_000)

        viewModel.finishWorkout()
        awaitResults()

        val card = viewModel.household.value!!.cards.single()
        assertTrue(card.weekSeconds >= 60)
        assertEquals(1, card.rank)
    }

    @Test
    fun `the history lists every workout with its samples`() = runTest {
        val id = repository.createProfile("Ana", "🐬", "CORAL", maxKmh = null)
        startAndWait(profileId = id)
        advanceTimeBy(70_000)
        viewModel.finishWorkout()
        val results = awaitResults()

        val history = withContext(Dispatchers.Default) {
            withTimeout(5_000) { viewModel.history(id).first { it.isNotEmpty() } }
        }
        val samples = viewModel.samples(history.single().id)

        assertEquals(results.saved!!.sessionId, history.single().id)
        assertTrue(samples.isNotEmpty())
    }

    @Test
    fun `a profile workout follows the profile's monitor`() = runTest {
        val id = profileWithMonitor()

        startAndWait(profileId = id)

        assertEquals(strap, heartRate.following)
    }

    @Test
    fun `a guest workout lets go of the last monitor`() = runTest {
        heartRate.follow(strap)

        startAndWait(profileId = null)

        assertNull(heartRate.following)
    }

    @Test
    fun `a profile without a monitor lets go of the last one`() = runTest {
        heartRate.follow(strap)
        val id = repository.createProfile("Bea", "🐙", "SEAWEED", maxKmh = null)

        startAndWait(profileId = id)

        assertNull(heartRate.following)
    }

    @Test
    fun `the monitor is let go when the workout ends`() = runTest {
        startAndWait(profileId = profileWithMonitor())
        advanceTimeBy(70_000)

        viewModel.finishWorkout()
        awaitResults()

        assertNull(heartRate.following)
    }

    @Test
    fun `a workout whose screen goes away for good lets go of the monitor`() = runTest {
        val store = ViewModelStore()
        ViewModelProvider.create(store, viewModelFactory { initializer { viewModel } })[ZancadaViewModel::class]
        startAndWait(profileId = profileWithMonitor())

        store.clear()

        assertNull(heartRate.following)
    }

    @Test
    fun `the workout counts the pulse and the kcal for the profile's weight`() = runTest {
        startAndWait(profileId = profileWithMonitor())
        heartRate.bpm.value = 120
        advanceTimeBy(70_000)

        viewModel.finishWorkout()
        val results = awaitResults()

        assertEquals(120, results.summary.averageBpm)
        assertTrue((results.summary.kcal ?: 0) > 0)
    }

    @Test
    fun `a monitor picked during a workout is followed and remembered`() = runTest {
        val id = repository.createProfile("Bea", "🐙", "SEAWEED", maxKmh = null)
        startAndWait(profileId = id)

        viewModel.useMonitor(strap)

        assertEquals(strap, heartRate.following)
        val bea = awaitProfile(id) { it.heartRateMonitorAddress != null }
        assertEquals(strap.name, bea.heartRateMonitorName)
        assertEquals(strap.address, bea.heartRateMonitorAddress)
    }

    @Test
    fun `a guest's monitor lasts that workout only`() = runTest {
        startAndWait(profileId = null)

        viewModel.useMonitor(strap)
        assertEquals(strap, heartRate.following)
        advanceTimeBy(70_000)
        viewModel.finishWorkout()
        awaitResults()

        assertNull(heartRate.following)
    }

    @Test
    fun `a monitor found at a new address is remembered there`() = runTest {
        val id = profileWithMonitor()
        startAndWait(profileId = id)

        heartRate.status.value = MonitorStatus.Connected(strap.copy(address = "C4:7A:21:00:00:02"))

        awaitProfile(id) { it.heartRateMonitorAddress == "C4:7A:21:00:00:02" }
    }

    @Test
    fun `another monitor connecting does not replace the profile's`() = runTest {
        val id = profileWithMonitor()
        startAndWait(profileId = id)

        heartRate.status.value = MonitorStatus.Connected(MonitorDevice("Apple Watch", "11:22:33:44:55:66"))
        advanceTimeBy(1_000)

        assertEquals(strap.address, repository.profile(id)!!.heartRateMonitorAddress)
    }

    /** Ana weighs 70 kg and wears [strap]. */
    private suspend fun profileWithMonitor(): Long {
        val id = repository.createProfile("Ana", "🐬", "CORAL", maxKmh = null, weightKg = 70)
        repository.updateProfile(repository.profile(id)!!.copy(heartRateMonitorName = strap.name, heartRateMonitorAddress = strap.address))
        return id
    }

    private suspend fun awaitProfile(id: Long, until: (Profile) -> Boolean): Profile = withContext(Dispatchers.Default) {
        withTimeout(5_000) {
            var profile = repository.profile(id)!!
            while (!until(profile)) {
                delay(10)
                profile = repository.profile(id)!!
            }
            profile
        }
    }

    private suspend fun startAndWait(profileId: Long?, program: Program? = null) {
        viewModel.startWorkout(profileId, program)
        withContext(Dispatchers.Default) {
            withTimeout(5_000) { viewModel.screen.first { it == Screen.Workout } }
        }
    }

    private suspend fun awaitResults(): Screen.Results = withContext(Dispatchers.Default) {
        withTimeout(5_000) { viewModel.screen.first { it is Screen.Results } as Screen.Results }
    }

    private fun countSessions(): Int =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM sessions").use { it.moveToFirst(); it.getInt(0) }
}
