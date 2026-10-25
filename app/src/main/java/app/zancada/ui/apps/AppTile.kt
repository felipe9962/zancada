package app.zancada.ui.apps

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.zancada.R
import app.zancada.apps.LaunchableApp
import app.zancada.ui.theme.Palette
import kotlin.math.roundToInt

val AppTileSize = 112.dp
private val TileShape = RoundedCornerShape(28.dp)

/** An app's own icon with the name we give it underneath. */
@Composable
fun AppTile(app: LaunchableApp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Tile(label = app.label, onClick = onClick, modifier = modifier) {
        val icon = app.icon
        if (icon != null) {
            val painter = remember(icon) { DrawablePainter(icon) }
            Image(painter, contentDescription = null, modifier = Modifier.size(AppTileSize))
        } else {
            // No icon to show: the app's initial on a sea tile still tells the apps apart.
            Box(Modifier.size(AppTileSize).background(Palette.Sea, TileShape), contentAlignment = Alignment.Center) {
                Text(app.label.take(1), style = MaterialTheme.typography.displayMedium, color = Palette.Foam)
            }
        }
    }
}

/** The way into every installed app, drawn as an outline so it never competes with a real icon. */
@Composable
fun AllAppsTile(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Tile(label = stringResource(R.string.all_apps), onClick = onClick, modifier = modifier) {
        Box(Modifier.size(AppTileSize).border(3.dp, Palette.Sea, TileShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_apps), contentDescription = null, tint = Palette.Sea, modifier = Modifier.size(48.dp))
        }
    }
}

@Composable
private fun Tile(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: @Composable () -> Unit) {
    Column(
        modifier.width(AppTileSize).clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        icon()
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = Palette.Sea,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Draws a platform [Drawable], such as an adaptive launcher icon, at whatever size it is given. */
private class DrawablePainter(private val drawable: Drawable) : Painter() {
    override val intrinsicSize: Size = Size.Unspecified

    override fun DrawScope.onDraw() {
        drawIntoCanvas { canvas ->
            drawable.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt())
            drawable.draw(canvas.nativeCanvas)
        }
    }
}
