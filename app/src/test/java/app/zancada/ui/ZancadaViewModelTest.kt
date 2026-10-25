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
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), ZancadaDatabase::class.java).build()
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
    fun `refreshing loads the household`() = runTest {
        repository.createProfile("Ana", "🐬", "CORAL", maxKmh = null)

        viewModel.refreshHousehold()
        val household = withContext(Dispatchers.Default) {
            withTimeout(5_000) { viewModel.household.filterNotNull().first() }
        }

        assertEquals(listOf("Ana"), household.cards.map { it.profile.name })
    }
}
