package app.zancada.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.zancada.ZancadaApp
import app.zancada.data.Household
import app.zancada.data.Profile
import app.zancada.data.Repository
import app.zancada.programs.Program
import app.zancada.treadmill.Treadmill
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Clock

class ZancadaViewModel(
    private val repository: Repository,
    val programs: List<Program>,
    private val createTreadmill: (CoroutineScope) -> Treadmill,
    private val clock: Clock,
) : ViewModel() {
    private val backStack = ArrayDeque<Screen>(listOf(Screen.Picker))
    private val _screen = MutableStateFlow<Screen>(Screen.Picker)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    private val _household = MutableStateFlow<Household?>(null)

    /** Null until the first load finishes. */
    val household: StateFlow<Household?> = _household.asStateFlow()

    fun navigate(screen: Screen) {
        backStack.addLast(screen)
        _screen.value = screen
    }

    /** @return false on the picker, where there is nothing to go back to. */
    fun back(): Boolean {
        if (backStack.size <= 1) return false
        backStack.removeLast()
        _screen.value = backStack.last()
        return true
    }

    fun refreshHousehold() {
        viewModelScope.launch { _household.value = repository.household() }
    }

    /** Creates a profile when [existing] is null, otherwise updates it, then returns to the picker. */
    fun saveProfile(existing: Profile?, name: String, animal: String, color: String, maxKmh: Float?) {
        viewModelScope.launch {
            if (existing == null) {
                repository.createProfile(name, animal, color, maxKmh)
            } else {
                repository.updateProfile(existing.copy(name = name, animal = animal, color = color, maxKmh = maxKmh))
            }
            returnToPicker()
        }
    }

    /** Deletes the profile and its workouts, then returns to the picker. */
    fun deleteProfile(profile: Profile) {
        viewModelScope.launch {
            repository.deleteProfile(profile.id)
            returnToPicker()
        }
    }

    suspend fun countSessions(profileId: Long): Int = repository.countSessions(profileId)

    /** Loads first and switches after, so the picker never shows the household as it was. */
    private suspend fun returnToPicker() {
        val household = repository.household()
        backStack.clear()
        backStack.addLast(Screen.Picker)
        _screen.value = Screen.Picker
        _household.value = household
    }

    companion object {
        fun factory(app: ZancadaApp): ViewModelProvider.Factory = viewModelFactory {
            initializer { ZancadaViewModel(app.repository, app.programs, app.createTreadmill, Clock.systemDefaultZone()) }
        }
    }
}
