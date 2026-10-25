package app.zancada.ui.apps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.zancada.R
import app.zancada.apps.LaunchableApp
import app.zancada.ui.theme.Palette

private const val COLUMNS = 8
private val SideMargin = 64.dp

/** Every installed app on the sand, under a strip of sea with the way back. */
@Composable
fun AllApps(apps: List<LaunchableApp>, onOpenApp: (String) -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Palette.Sand)) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(Palette.Sea)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = SideMargin - 8.dp, end = SideMargin, top = 24.dp, bottom = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(64.dp),
                colors = IconButtonDefaults.iconButtonColors(containerColor = Palette.Foam.copy(alpha = 0.12f), contentColor = Palette.Foam),
            ) {
                Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back), modifier = Modifier.size(32.dp))
            }
            Text(
                stringResource(R.string.all_apps),
                style = MaterialTheme.typography.displayLarge,
                color = Palette.Foam,
                modifier = Modifier.padding(start = 24.dp),
            )
        }
        val navigationBar = WindowInsets.navigationBars.asPaddingValues()
        LazyVerticalGrid(
            columns = GridCells.Fixed(COLUMNS),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = SideMargin,
                end = SideMargin,
                top = 32.dp,
                bottom = 32.dp + navigationBar.calculateBottomPadding(),
            ),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            items(apps, key = { it.packageName }) { app ->
                Box(contentAlignment = Alignment.TopCenter) {
                    AppTile(app, onClick = { onOpenApp(app.packageName) })
                }
            }
        }
    }
}
