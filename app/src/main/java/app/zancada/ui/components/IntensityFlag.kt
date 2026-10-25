package app.zancada.ui.components

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
    Flag(cloth, modifier.semantics { contentDescription = label }, size, pole)
}
