package app.zancada.ui

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.zancada.data.Repository
import app.zancada.data.ZancadaDatabase
import app.zancada.treadmill.SimulatedTreadmill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
        viewModel = ZancadaViewModel(repository, programs = emptyList(), createTreadmill = { SimulatedTreadmill(it) }, Clock.systemDefaultZone())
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

        viewModel.saveProfile(existing = null, name = "Bea", animal = "🐙", color = "SEAWEED", maxKmh = null)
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

        viewModel.saveProfile(existing = ana, name = "Anita", animal = "🐬", color = "CORAL", maxKmh = 9f)
        val household = withContext(Dispatchers.Default) {
            withTimeout(5_000) { viewModel.household.filterNotNull().first() }
        }

        val edited = household.cards.single().profile
        assertEquals(id, edited.id)
        assertEquals("Anita", edited.name)
        assertEquals(9f, edited.maxKmh)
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
}
