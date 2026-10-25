package app.zancada.ui.apps

import android.graphics.drawable.Drawable

/** An installed app the launcher can open. */
data class LaunchableApp(val packageName: String, val label: String, val icon: Drawable?)
