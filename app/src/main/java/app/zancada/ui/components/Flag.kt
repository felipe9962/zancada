package app.zancada.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/** One wave of the cloth, there and back. */
private const val WAVE_MILLIS = 300

/**
 * A flag on its pole, its cloth in [cloth]. When [waving] turns true the cloth waves once, unless
 * animations are off on the device.
 */
@Composable
fun Flag(
    cloth: Color,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    pole: Color = LocalContentColor.current,
    waving: Boolean = false,
) {
    // The wave starts and ends at rest, so skipping it leaves the flag as it would have ended.
    val wave = remember { Animatable(0f) }
    LaunchedEffect(waving) {
        if (waving && ValueAnimator.areAnimatorsEnabled()) {
            wave.snapTo(0f)
            wave.animateTo(1f, tween(WAVE_MILLIS, easing = FastOutSlowInEasing))
        }
    }
    Canvas(modifier.size(size)) {
        val poleWidth = this.size.width * 0.08f
        drawLine(pole, Offset(poleWidth / 2, 0f), Offset(poleWidth / 2, this.size.height), strokeWidth = poleWidth)

        // The cloth hangs from the top of the pole, its free edge rippling once; a wave lifts the
        // ripple and drops it back.
        val ripple = sin(wave.value * 2 * PI).toFloat() * this.size.height * 0.08f
        val top = this.size.height * 0.04f
        val bottom = this.size.height * 0.62f
        val right = this.size.width
        val dip = this.size.height * 0.06f
        val flag = Path().apply {
            moveTo(poleWidth, top)
            quadraticTo(right * 0.55f, top - dip - ripple, right, top + dip + ripple / 2)
            lineTo(right, bottom + dip + ripple / 2)
            quadraticTo(right * 0.55f, bottom - dip - ripple, poleWidth, bottom)
            close()
        }
        drawPath(flag, cloth)
    }
}
