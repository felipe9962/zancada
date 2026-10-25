package app.zancada.ui

import app.zancada.data.Profile

sealed interface Screen {
    data object Picker : Screen

    data object AllApps : Screen

    /** A null [profile] creates a new one. */
    data class Editor(val profile: Profile?) : Screen

    /** A null [profileId] is the guest. */
    data class Home(val profileId: Long?) : Screen

    data object Workout : Screen

    data object Results : Screen

    data class History(val profileId: Long) : Screen
}
