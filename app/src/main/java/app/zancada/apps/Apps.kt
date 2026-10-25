package app.zancada.apps

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import java.text.Collator
import java.util.Locale

data class LaunchableApp(val packageName: String, val label: String, val icon: Drawable?)

/**
 * The apps the sand offers first, in this order, under the name the family knows them by:
 * the patched YouTube (Morphe) or else SmartTube is "YouTube", either YouTube Music build is
 * "YouTube Music", and either TikTok build is "TikTok". Video first, then music.
 */
val FEATURED: List<Pair<String, String>> = listOf(
    "app.morphe.android.youtube" to "YouTube",
    "org.smarttube.stable" to "YouTube",
    "com.netflix.mediaclient" to "Netflix",
    "com.amazon.avod.thirdpartyclient" to "Prime Video",
    "com.zhiliaoapp.musically" to "TikTok",
    "com.ss.android.ugc.trill" to "TikTok",
    "app.morphe.android.apps.youtube.music" to "YouTube Music",
    "com.google.android.apps.youtube.music" to "YouTube Music",
    "com.spotify.music" to "Spotify",
)

private val HIDDEN_PREFIXES = listOf("com.ifit.", "com.ergatta.")

/** The featured apps that are installed and can be opened, one per label. */
fun featuredApps(pm: PackageManager): List<LaunchableApp> = FEATURED
    .filter { (packageName, _) -> pm.getLaunchIntentForPackage(packageName) != null }
    .distinctBy { (_, label) -> label }
    .map { (packageName, label) -> LaunchableApp(packageName, label, iconOf(pm, packageName)) }

/** Null when the app went away between the launch check and the icon load. */
private fun iconOf(pm: PackageManager, packageName: String): Drawable? = try {
    pm.getApplicationIcon(packageName)
} catch (e: PackageManager.NameNotFoundException) {
    null
}

/** Zancada itself and the treadmill maker's own apps never show in the app list. */
fun isHidden(packageName: String, ownPackage: String): Boolean =
    packageName == ownPackage || HIDDEN_PREFIXES.any { packageName.startsWith(it) }

/** Every app with a launcher entry, minus the hidden ones, sorted the way people read names. */
fun allApps(pm: PackageManager, ownPackage: String, locale: Locale = Locale.getDefault()): List<LaunchableApp> {
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val collator = Collator.getInstance(locale)
    return pm.queryIntentActivities(launcher, PackageManager.ResolveInfoFlags.of(0))
        .filterNot { isHidden(it.activityInfo.packageName, ownPackage) }
        .distinctBy { it.activityInfo.packageName }
        .map { LaunchableApp(it.activityInfo.packageName, it.loadLabel(pm).toString(), it.loadIcon(pm)) }
        .sortedWith(compareBy(collator) { it.label })
}
