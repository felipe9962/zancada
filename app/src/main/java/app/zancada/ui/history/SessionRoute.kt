package app.zancada.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.zancada.R
import app.zancada.data.SampleRow
import app.zancada.ui.theme.Palette
import kotlin.math.max
import kotlin.math.min

/** Inclines span at least this many points, so a flat walk is drawn as flat as it was. */
private const val MIN_INCLINE_SPAN = 8f

/** Speeds are drawn against at least this top, so a slow walk does not look like a sprint. */
private const val MIN_TOP_KMH = 6f

/**
 * A workout as it went: the incline as a pale sea hill and the speed as a coral line over it,
 * both against the workout's own time. Needs at least two [samples].
 */
@Composable
internal fun SessionRoute(samples: List<SampleRow>, modifier: Modifier = Modifier) {
    Canvas(modifier.testTag("session-route"), contentDescription = stringResource(R.string.history_route_description)) {
        val lastSecond = max(samples.last().second, 1).toFloat()
        val lowIncline = min(0f, samples.minOf { it.incline })
        val highIncline = max(samples.maxOf { it.incline }, lowIncline + MIN_INCLINE_SPAN)
        val topKmh = max(samples.maxOf { it.kmh }, MIN_TOP_KMH)
        val line = 3.dp.toPx()
        val drawn = size.height - line
        fun x(sample: SampleRow) = sample.second / lastSecond * size.width
        fun inclineY(sample: SampleRow) = size.height - (sample.incline - lowIncline) / (highIncline - lowIncline) * drawn
        fun speedY(sample: SampleRow) = size.height - sample.kmh / topKmh * drawn

        val hill = Path().apply {
            moveTo(0f, size.height)
            samples.forEach { lineTo(x(it), inclineY(it)) }
            lineTo(size.width, size.height)
            close()
        }
        drawPath(hill, Palette.Sea.copy(alpha = 0.25f))

        val speed = Path().apply {
            samples.forEachIndexed { index, sample ->
                val point = Offset(x(sample), speedY(sample))
                if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
            }
        }
        drawPath(speed, Palette.Coral, style = Stroke(width = line, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
