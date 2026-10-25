package app.zancada.ui

import app.zancada.data.Profile
import app.zancada.data.SaveResult
import app.zancada.workout.Summary

sealed interface Screen {
    data object Picker : Screen

    data object AllApps : Screen

    /** A null [profile] creates a new one. */
    data class Editor(val profile: Profile?) : Screen

    /** A null [profileId] is the guest. */
    data class Home(val profileId: Long?) : Screen

    data object Workout : Screen

    /**
     * A null [profileId] is the guest, whose workouts are never saved. With a profile, a null
     * [saved] means the workout was too short to keep.
     */
    data class Results(val summary: Summary, val saved: SaveResult?, val profileId: Long?) : Screen

    data class History(val profileId: Long) : Screen
}
