package app.zancada

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import app.zancada.treadmill.usb.TreadmillService
import app.zancada.ui.ZancadaRoot
import app.zancada.ui.ZancadaViewModel
import app.zancada.ui.theme.ZancadaTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: ZancadaViewModel by viewModels { ZancadaViewModel.factory(application as ZancadaApp) }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Light icons over the sea at the top, dark icons over the sand at the bottom.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        if (BuildConfig.DEBUG && intent.getBooleanExtra(EXTRA_DEMO, false)) {
            lifecycleScope.launch {
                DemoData.seed((application as ZancadaApp).repository)
                viewModel.refreshHousehold()
            }
        }

        setContent {
            ZancadaTheme { ZancadaRoot(viewModel) }
        }
    }

    override fun onStart() {
        super.onStart()
        if ((application as ZancadaApp).board.present) TreadmillService.start(this)
    }

    private companion object {
        /** Debug builds only: seeds [DemoData] into an empty database. */
        const val EXTRA_DEMO = "demo"
    }
}
