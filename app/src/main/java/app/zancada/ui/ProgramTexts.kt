package app.zancada.ui

import androidx.annotation.StringRes
import app.zancada.R
import app.zancada.workout.QUICK_START

/** @throws IllegalArgumentException for an id that is neither a program nor [QUICK_START]. */
@StringRes
fun programName(id: String): Int = requireNotNull(nameOrNull(id)) { "Unknown program: $id" }

/** @throws IllegalArgumentException for an id that is neither a program nor [QUICK_START]. */
@StringRes
fun programTagline(id: String): Int = requireNotNull(taglineOrNull(id)) { "Unknown program: $id" }

/** A stored session may come from a program a later version removed; it still needs a name. */
@StringRes
fun sessionProgramName(id: String): Int = nameOrNull(id) ?: R.string.program_unknown

@StringRes
private fun nameOrNull(id: String): Int? = when (id) {
    QUICK_START -> R.string.program_quick_name
    "beach" -> R.string.program_beach_name
    "mountain" -> R.string.program_mountain_name
    "lighthouse" -> R.string.program_lighthouse_name
    "seafront" -> R.string.program_seafront_name
    else -> null
}

@StringRes
private fun taglineOrNull(id: String): Int? = when (id) {
    QUICK_START -> R.string.program_quick_tagline
    "beach" -> R.string.program_beach_tagline
    "mountain" -> R.string.program_mountain_tagline
    "lighthouse" -> R.string.program_lighthouse_tagline
    "seafront" -> R.string.program_seafront_tagline
    else -> null
}
