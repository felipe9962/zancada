package app.zancada.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.zancada.R
import java.util.Locale
import kotlin.math.roundToInt

/** One decimal only when there is one, for copy that is read as a sentence: "8", "4,5". */
internal fun compact(value: Float, locale: Locale): String {
    val tenths = (value * 10).roundToInt()
    return if (tenths % 10 == 0) (tenths / 10).toString() else "%.1f".format(locale, tenths / 10f)
}

/** "4:05" under an hour, "1:04:05" from then on. */
internal fun clockTime(seconds: Int): String {
    val hours = seconds / 3600
    val minutes = seconds / 60 % 60
    val secs = seconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(Locale.ROOT, hours, minutes, secs) else "%d:%02d".format(Locale.ROOT, minutes, secs)
}

/** Kilometres with two decimals and no unit: "2,10". */
internal fun kilometres(meters: Float, locale: Locale): String = "%.2f".format(locale, meters / 1000f)

/** Kilometres with their unit, marked as estimated when the belt does not report its own. */
@Composable
internal fun distance(meters: Float, estimated: Boolean, locale: Locale): String =
    stringResource(if (estimated) R.string.distance_estimated else R.string.distance, kilometres(meters, locale))
