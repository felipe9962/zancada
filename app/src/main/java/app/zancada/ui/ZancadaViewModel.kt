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
import app.zancada.data.SampleRow
import app.zancada.data.Session
import app.zancada.heartrate.HeartRateMonitor
import app.zancada.heartrate.MonitorDevice
import app.zancada.heartrate.MonitorStatus
import app.zancada.programs.Caps
import app.zancada.programs.Program
import app.zancada.treadmill.Phase
import app.zancada.treadmill.Treadmill
import app.zancada.workout.WorkoutPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import java.time.Clock

class ZancadaViewModel(
    private val repository: Repository,
    val programs: List<Program>,
    private val createTreadmill: suspend (CoroutineScope) -> Treadmill,
    private val clock: Clock,
    /** Outlives this ViewModel, to stop the belt of a workout it leaves behind. */
    private val background: CoroutineScope,
    /** Outlives every workout, so each one says whose monitor to follow. */
    val heartRate: HeartRateMonitor,
) : ViewModel() {
    private val backStack = ArrayDeque<Screen>(listOf(Screen.Picker))
    private val _screen = MutableStateFlow<Screen>(Screen.Picker)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    private val _household = MutableStateFlow<Household?>(null)

    /** Null until the first load finishes. */
    val household: StateFlow<Household?> = _household.asStateFlow()

    /** The belt of the workout in progress; null between workouts. */
    var treadmill: Treadmill? = null
        private set

    /** The workout in progress; null between workouts. */
    var player: WorkoutPlayer? = null
        private set

    /** Owns the belt and the player, so ending a workout stops everything it started. */
    private var workoutScope: CoroutineScope? = null

    /** Whose workout is in progress; null for a guest and between workouts. */
    private var workoutProfileId: Long? = null

    private val _stopHint = MutableStateFlow(false)

    /** True for a moment after Back is pressed while the belt runs. */
    val stopHint: StateFlow<Boolean> = _stopHint.asStateFlow()
    private var stopHintJob: Job? = null

    fun navigate(screen: Screen) {
        backStack.addLast(screen)
        _screen.value = screen
    }

    /** @return false on the picker, where there is nothing to go back to. */
    fun back(): Boolean {
        // A workout ends only with STOP and Finish; Back must not leave the belt running unseen.
        if (_screen.value == Screen.Workout) {
            if (treadmill?.state?.value?.phase == Phase.RUNNING) showStopHint()
            return true
        }
        if (backStack.size <= 1) return false
        backStack.removeLast()
        _screen.value = backStack.last()
        return true
    }

    fun refreshHousehold() {
        viewModelScope.launch { _household.value = repository.household() }
    }

    /** Creates a profile when [existing] is null, otherwise updates it, then returns to the picker. */
    fun saveProfile(existing: Profile?, name: String, animal: String, color: String, maxKmh: Float?, weightKg: Int?) {
        viewModelScope.launch {
            if (existing == null) {
                repository.createProfile(name, animal, color, maxKmh, weightKg)
            } else {
                repository.updateProfile(existing.copy(name = name, animal = animal, color = color, maxKmh = maxKmh, weightKg = weightKg))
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

    /** Every workout of the profile, newest first. */
    fun history(profileId: Long): Flow<List<Session>> = repository.history(profileId)

    /** The profile's latest workouts, newest first. */
    fun recentSessions(profileId: Long): Flow<List<Session>> =
        history(profileId).map { it.take(RECENT_SESSIONS) }

    /** How a workout went, second by second. */
    suspend fun samples(sessionId: Long): List<SampleRow> = repository.samples(sessionId)

    /**
     * Starts [program] for the profile, or for a guest when [profileId] is null, and shows the
     * workout. A quick start when [program] is null. Ignored while a workout is in progress.
     * However the workout ends, its results replace it, saved under the profile.
     */
    fun startWorkout(profileId: Long?, program: Program?) {
        if (workoutScope != null) return
        val scope = CoroutineScope(viewModelScope.coroutineContext + SupervisorJob(viewModelScope.coroutineContext.job))
        workoutScope = scope
        // Outside the workout's scope, so ending the workout cannot cancel saving it.
        viewModelScope.launch {
            // Read from the database rather than the screen, so a cap saved a moment ago applies.
            val profile = profileId?.let { repository.profile(it) }
            if (profileId != null && profile == null) {
                // Deleted from another screen in the meantime.
                workoutScope = null
                scope.cancel()
                returnToPicker()
                return@launch
            }
            val belt = createTreadmill(scope)
            val caps = Caps.forProfile(belt.limits, profile?.maxKmh, guest = profileId == null)
            // The last workout's monitor may still be followed; only this profile's own one goes on.
            val monitor = profile?.heartRateMonitor
            if (monitor != null) heartRate.follow(monitor) else heartRate.release()
            val workout = WorkoutPlayer(belt, program, caps, clock, scope, profile?.weightKg, heartRate.bpm)
            treadmill = belt
            player = workout
            workoutProfileId = profileId
            if (profileId != null) scope.launch { rememberWhereMonitorIs(profileId) }
            workout.begin()
            navigate(Screen.Workout)

            val summary = workout.state.mapNotNull { it.summary }.first()
            val saved = profileId?.let { repository.saveSession(it, summary) }
            // The home behind the results shows the XP and place just earned.
            val household = repository.household()
            treadmill = null
            player = null
            workoutProfileId = null
            workoutScope = null
            scope.cancel()
            // Otherwise the next one to train, or a guest, would record this monitor's pulse.
            heartRate.release()
            stopHintJob?.cancel()
            _stopHint.value = false
            // Back from the results returns to where the workout started, not to the workout.
            backStack.remove(Screen.Workout)
            _household.value = household
            navigate(Screen.Results(summary, saved, profileId))
        }
    }

    /** Ends the workout in progress; its results follow. */
    fun finishWorkout() {
        player?.finish()
    }

    /** Gone for good mid-workout, swiped away say: nothing else would ever stop the belt. */
    override fun onCleared() {
        heartRate.release()
        // The workout's scope went with viewModelScope, so the belt is stopped from outside both.
        val belt = treadmill ?: return
        background.launch {
            belt.pause()
            belt.finish()
        }
    }

    private fun showStopHint() {
        stopHintJob?.cancel()
        _stopHint.value = true
        stopHintJob = viewModelScope.launch {
            delay(STOP_HINT_MS)
            _stopHint.value = false
        }
    }

    /** Loads first and switches after, so the picker never shows the household as it was. */
    private suspend fun returnToPicker() {
        val household = repository.household()
        backStack.clear()
        backStack.addLast(Screen.Picker)
        _screen.value = Screen.Picker
        _household.value = household
    }

    /** Follows [device] for the workout in progress, and from then on for its profile; a guest's lasts that workout. */
    fun useMonitor(device: MonitorDevice) {
        if (player == null) return
        heartRate.follow(device)
        val profileId = workoutProfileId ?: return
        viewModelScope.launch {
            val profile = repository.profile(profileId) ?: return@launch
            repository.updateProfile(profile.copy(heartRateMonitorName = device.name, heartRateMonitorAddress = device.address))
        }
    }

    /** A watch can come back at a new address each time: the next workout tries the one it has today first. */
    private suspend fun rememberWhereMonitorIs(profileId: Long) {
        heartRate.status.collect { status ->
            val device = (status as? MonitorStatus.Connected)?.device ?: return@collect
            val profile = repository.profile(profileId) ?: return@collect
            // Another name is not this profile's monitor, whatever the last workout left connected.
            if (profile.heartRateMonitorName == device.name && profile.heartRateMonitorAddress != device.address) {
                repository.updateProfile(profile.copy(heartRateMonitorAddress = device.address))
            }
        }
    }

    companion object {
        private const val RECENT_SESSIONS = 3
        private const val STOP_HINT_MS = 3_000L

        private val Profile.heartRateMonitor: MonitorDevice?
            get() {
                val name = heartRateMonitorName ?: return null
                val address = heartRateMonitorAddress ?: return null
                return MonitorDevice(name, address)
            }

        fun factory(app: ZancadaApp): ViewModelProvider.Factory = viewModelFactory {
            initializer { ZancadaViewModel(app.repository, app.programs, app.createTreadmill, Clock.systemDefaultZone(), app.appScope, app.heartRate) }
        }
    }
}
