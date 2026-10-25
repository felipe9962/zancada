package app.zancada.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.zancada.R
import app.zancada.programs.Intensity
import app.zancada.ui.theme.Palette

/** A lifeguard flag on its pole: green is easy going, yellow is a workout, red is hard. */
@Composable
fun IntensityFlag(
    intensity: Intensity,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    pole: Color = LocalContentColor.current,
) {
    val label = stringResource(
        when (intensity) {
            Intensity.GREEN -> R.string.intensity_green
            Intensity.YELLOW -> R.string.intensity_yellow
            Intensity.RED -> R.string.intensity_red
        },
    )
    val cloth = when (intensity) {
        Intensity.GREEN -> Palette.Seaweed
        Intensity.YELLOW -> Palette.Sun
        Intensity.RED -> Palette.Coral
    }
    Canvas(modifier.size(size).semantics { contentDescription = label }) {
        val poleWidth = this.size.width * 0.08f
        drawLine(pole, Offset(poleWidth / 2, 0f), Offset(poleWidth / 2, this.size.height), strokeWidth = poleWidth)

        // The cloth hangs from the top of the pole, its free edge rippling once.
        val top = this.size.height * 0.04f
        val bottom = this.size.height * 0.62f
        val right = this.size.width
        val dip = this.size.height * 0.06f
        val flag = Path().apply {
            moveTo(poleWidth, top)
            quadraticTo(right * 0.55f, top - dip, right, top + dip)
            lineTo(right, bottom + dip)
            quadraticTo(right * 0.55f, bottom - dip, poleWidth, bottom)
            close()
        }
        drawPath(flag, cloth)
    }
}
