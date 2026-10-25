package app.zancada.apps

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class AppsTest {
    private val pm: PackageManager = ApplicationProvider.getApplicationContext<Context>().packageManager

    @Test
    fun `hides iFit, Ergatta and Zancada itself`() {
        assertTrue(isHidden("com.ifit.launcher", "app.zancada"))
        assertTrue(isHidden("com.ergatta.app", "app.zancada"))
        assertTrue(isHidden("app.zancada", "app.zancada"))
        assertFalse(isHidden("org.smarttube.stable", "app.zancada"))
    }

    @Test
    fun `featured apps are only the installed ones, under our labels`() {
        install("org.smarttube.stable", label = "SmartTube")
        install("com.netflix.mediaclient", label = "Netflix")

        assertEquals(listOf("YouTube", "Netflix"), featuredApps(pm).map { it.label })
    }

    @Test
    fun `YouTube opens the patched build when it is installed, and SmartTube otherwise`() {
        install("org.smarttube.stable", label = "SmartTube")
        install("app.morphe.android.youtube", label = "YouTube")

        assertEquals(listOf("app.morphe.android.youtube"), featuredApps(pm).map { it.packageName })
    }

    @Test
    fun `the music apps come after the video ones`() {
        install("com.spotify.music", label = "Spotify")
        install("app.morphe.android.apps.youtube.music", label = "YouTube Music")
        install("com.netflix.mediaclient", label = "Netflix")

        assertEquals(listOf("Netflix", "YouTube Music", "Spotify"), featuredApps(pm).map { it.label })
    }

    @Test
    fun `TikTok shows once even with both builds installed`() {
        install("com.zhiliaoapp.musically", label = "TikTok")
        install("com.ss.android.ugc.trill", label = "TikTok")

        assertEquals(listOf("TikTok"), featuredApps(pm).map { it.label })
    }

    @Test
    fun `all apps leaves out hidden ones and sorts by name`() {
        install("org.smarttube.stable", label = "SmartTube")
        install("com.example.camera", label = "Cámara")
        install("com.example.chrome", label = "Chrome")
        install("com.ifit.launcher", label = "iFit")
        install("app.zancada.other", label = "ábaco")

        val names = allApps(pm, ownPackage = "app.zancada", locale = Locale.forLanguageTag("es")).map { it.label }

        assertEquals(listOf("ábaco", "Cámara", "Chrome", "SmartTube"), names)
    }

    /** Installs a package whose only activity is a launcher entry. */
    private fun install(packageName: String, label: String) {
        val shadow = shadowOf(pm)
        shadow.installPackage(
            PackageInfo().apply {
                this.packageName = packageName
                applicationInfo = ApplicationInfo().apply {
                    this.packageName = packageName
                    nonLocalizedLabel = label
                }
            },
        )
        val activity = ComponentName(packageName, "$packageName.MainActivity")
        shadow.addActivityIfNotPresent(activity)
        shadow.addIntentFilterForActivity(
            activity,
            IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
        )
    }
}
