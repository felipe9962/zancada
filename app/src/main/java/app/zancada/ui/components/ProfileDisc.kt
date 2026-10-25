package app.zancada.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.zancada.R
import app.zancada.ui.theme.Palette

/** A person's colour disc with their animal, and their place this week when they have one. */
@Composable
fun ProfileDisc(animal: String, color: Color, rank: Int?, modifier: Modifier = Modifier, size: Dp = 156.dp) {
    Box(modifier.size(size)) {
        Box(Modifier.matchParentSize().background(color, CircleShape), contentAlignment = Alignment.Center) {
            // Sized from the disc, not the font scale, so the animal always fits its disc.
            val glyph = with(LocalDensity.current) { (size * 0.49f).toSp() }
            Text(animal, fontSize = glyph)
        }
        if (rank != null) RankChip(rank, Modifier.align(Alignment.TopStart).offset((-4).dp, (-4).dp))
    }
}

@Composable
private fun RankChip(rank: Int, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(48.dp)
            .background(Palette.Foam, CircleShape)
            .border(3.dp, Palette.Sea, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(R.string.rank, rank), style = MaterialTheme.typography.titleMedium, color = Palette.Sea)
    }
}
