package app.zancada.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.zancada.R

/** Flat fields of the Mediterranean shore: no gradients, no tints in between. */
object Palette {
    val Sea = Color(0xFF0B4F8A)
    val Sand = Color(0xFFF4F1EA)
    val Coral = Color(0xFFE8452C)
    val Sun = Color(0xFFF2C230)
    val Seaweed = Color(0xFF2E9D62)
    val Foam = Color(0xFFFFFFFF)
}

/**
 * A profile's disc colour, stored in the database by [name]. [stripe] alternates with it
 * on the awning, the way a beach awning alternates with white.
 */
enum class ProfileColor(val color: Color, val stripe: Color = Palette.Foam) {
    SUN(Palette.Sun),
    CORAL(Palette.Coral),
    SEAWEED(Palette.Seaweed),
    FOAM(Palette.Foam, stripe = Palette.Coral),
    SHALLOWS(Color(0xFF36B9C4)),
    BOUGAINVILLEA(Color(0xFFC93F8E));

    companion object {
        /** Unknown names fall back to [SUN] rather than failing on old or edited data. */
        fun of(name: String): ProfileColor = entries.firstOrNull { it.name == name } ?: SUN
    }
}

val ANIMALS = listOf("🦊", "🐬", "🐢", "🐙", "🦀", "🐳", "🦭", "🐧", "🦩", "🐐", "🐎", "🦔")

/** One [Font] per hundred weight of a variable font, so each weight renders at its true axis value. */
@OptIn(ExperimentalTextApi::class)
private fun FontFamily.Companion.variable(resId: Int, weights: IntRange, opticalSize: Float? = null) = FontFamily(
    (weights step 100).map { weight ->
        val axes = listOfNotNull(FontVariation.weight(weight), opticalSize?.let { FontVariation.Setting("opsz", it) })
        Font(resId, FontWeight(weight), variationSettings = FontVariation.Settings(*axes.toTypedArray()))
    },
)

/** The display voice, set at a display optical size. */
val Bricolage = FontFamily.variable(R.font.bricolage, 500..800, opticalSize = 48f)

/** Body, labels and controls. Bundled so every console renders the same face. */
val Roboto = FontFamily.variable(R.font.roboto, 400..700)

private val ZancadaTypography = Typography(
    displayLarge = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.Bold, fontSize = 56.sp, lineHeight = 64.sp, letterSpacing = (-0.025).em),
    displayMedium = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = 46.sp, lineHeight = 46.sp),
    headlineLarge = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.02).em),
    headlineMedium = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.01).em),
    titleLarge = TextStyle(fontFamily = Roboto, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 34.sp),
    titleMedium = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, lineHeight = 24.sp),
    bodyLarge = TextStyle(fontFamily = Roboto, fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Roboto, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = Roboto, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Roboto, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Roboto, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp, letterSpacing = 0.08.em),
    labelSmall = TextStyle(fontFamily = Roboto, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
)

private val ZancadaColors = lightColorScheme(
    primary = Palette.Sea,
    onPrimary = Palette.Foam,
    secondary = Palette.Coral,
    onSecondary = Palette.Foam,
    tertiary = Palette.Sun,
    onTertiary = Palette.Sea,
    background = Palette.Sand,
    onBackground = Palette.Sea,
    surface = Palette.Sand,
    onSurface = Palette.Sea,
    error = Palette.Coral,
    onError = Palette.Foam,
)

@Composable
fun ZancadaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = ZancadaColors, typography = ZancadaTypography, content = content)
}
