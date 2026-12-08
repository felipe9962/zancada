package app.zancada.ui.workout

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.zancada.R
import app.zancada.programs.Program
import app.zancada.ui.theme.Palette
import kotlin.math.max
import kotlin.math.min

/** Inclines span at least this many points, so a flat walk is drawn as flat as it is. */
private const val MIN_SPAN = 8f

/** A change of incline ramps over this share of the route instead of stepping. */
private const val RAMP_SHARE = 0.015f

/** The ground under the lowest incline, as a share of the height, so a flat stretch still shows. */
private const val GROUND_SHARE = 0.12f

/** The route as a hill seen from the side: walked in solid [color], still ahead in a pale one. */
@Composable
fun ElevationProfile(program: Program, elapsedS: Int, modifier: Modifier = Modifier, color: Color = Palette.Sea) {
    val outline = remember(program) { elevationOutline(program) }
    val progress = if (program.durationS > 0) (elapsedS.toFloat() / program.durationS).coerceIn(0f, 1f) else 0f
    Canvas(modifier.testTag("elevation-profile"), contentDescription = stringResource(R.string.route_description)) {
        val walker = 9.dp.toPx()
        val ring = 3.dp.toPx()
        val ground = size.height * GROUND_SHARE
        val top = walker + ring
        fun point(x: Float, y: Float) = Offset(x * size.width, size.height - ground - y * (size.height - ground - top))

        val hill = Path().apply {
            moveTo(0f, size.height)
            outline.forEach { (x, y) -> point(x, y).let { lineTo(it.x, it.y) } }
            lineTo(size.width, size.height)
            close()
        }
        drawPath(hill, color.copy(alpha = 0.25f))
        clipRect(right = progress * size.width) { drawPath(hill, color) }

        val here = point(progress, heightAt(outline, progress))
        drawCircle(Palette.Foam, radius = walker + ring, center = here)
        drawCircle(Palette.Coral, radius = walker, center = here)
        drawCircle(Palette.Sea, radius = walker + ring, center = here, style = Stroke(width = 1.dp.toPx()))
    }
}

/**
 * The route's silhouette, normalised to 0..1 on both axes: x is the share of the program's time
 * and y the incline within the range drawn. The range always includes 0 %.
 */
internal fun elevationOutline(program: Program): List<Offset> {
    val segments = program.segments
    val total = program.durationS.toFloat()
    if (segments.isEmpty() || total <= 0f) return listOf(Offset(0f, 0f), Offset(1f, 0f))
    val low = min(0f, segments.minOf { it.incline })
    val high = max(segments.maxOf { it.incline }, low + MIN_SPAN)
    fun y(incline: Float) = (incline - low) / (high - low)

    val points = mutableListOf(Offset(0f, y(segments.first().incline)))
    var boundary = 0f
    segments.zipWithNext { current, next ->
        boundary += current.durationS
        val ramp = min(total * RAMP_SHARE, min(current.durationS, next.durationS) / 2f)
        points += Offset((boundary - ramp / 2) / total, y(current.incline))
        points += Offset((boundary + ramp / 2) / total, y(next.incline))
    }
    points += Offset(1f, y(segments.last().incline))
    return points
}

/** The [outline]'s height at [x], interpolated between its points. */
internal fun heightAt(outline: List<Offset>, x: Float): Float {
    val after = outline.indexOfFirst { it.x >= x }
    return when (after) {
        -1 -> outline.last().y
        0 -> outline.first().y
        else -> {
            val a = outline[after - 1]
            val b = outline[after]
            if (b.x == a.x) b.y else a.y + (b.y - a.y) * (x - a.x) / (b.x - a.x)
        }
    }
}
