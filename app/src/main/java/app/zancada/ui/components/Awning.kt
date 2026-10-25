package app.zancada.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.zancada.ui.theme.Palette
import java.time.DayOfWeek
import java.time.format.TextStyle

/** How long a whole awning takes to unfold, whatever its number of filled segments. */
private const val UNFOLD_MILLIS = 250

/**
 * A row of awning segments with a scalloped bottom edge. Filled segments alternate [color]
 * and [stripe]; with [unfold] they open one after another, top down.
 */
@Composable
fun Awning(
    segments: Int,
    filled: Int,
    color: Color,
    modifier: Modifier = Modifier,
    stripe: Color = Palette.Foam,
    unfold: Boolean = false,
    segmentSize: DpSize = DpSize(14.dp, 20.dp),
    gap: Dp = 3.dp,
) {
    val opened = remember(filled, unfold) { Animatable(if (unfold) 0f else filled.toFloat()) }
    LaunchedEffect(opened) {
        opened.animateTo(filled.toFloat(), tween(UNFOLD_MILLIS, easing = LinearEasing))
    }
    val scallop = RoundedCornerShape(bottomStart = segmentSize.width / 2, bottomEnd = segmentSize.width / 2)

    Row(modifier, horizontalArrangement = Arrangement.spacedBy(gap)) {
        repeat(segments) { index ->
            Box(Modifier.size(segmentSize).background(Palette.Foam.copy(alpha = 0.16f), scallop)) {
                if (index < filled) {
                    Box(
                        Modifier
                            .size(segmentSize)
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(0.5f, 0f)
                                scaleY = (opened.value - index).coerceIn(0f, 1f)
                            }
                            .background(if (index % 2 == 0) color else stripe, scallop),
                    )
                }
            }
        }
    }
}

/** The household's week, Monday to Sunday: a segment fills for each day someone trained. */
@Composable
fun WeekAwning(days: Set<DayOfWeek>, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val scallop = RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DayOfWeek.entries.forEach { day ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val fill = if (day in days) Palette.Foam else Palette.Foam.copy(alpha = 0.18f)
                Box(Modifier.size(24.dp, 40.dp).background(fill, scallop))
                Text(
                    day.getDisplayName(TextStyle.NARROW, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = Palette.Foam,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
