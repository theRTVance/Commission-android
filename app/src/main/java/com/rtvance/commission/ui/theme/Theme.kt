package com.rtvance.commission.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.em
import com.rtvance.commission.R
import com.rtvance.commission.data.settings.FontStyle

object CommissionColors {
    val Accent = Color(0xFF7C3AED)
    val Background = Color(0xFF0F0F1A)
    val Surface = Color(0xFF1A1A2E)
    val Overdue = Color(0xFFEF4444)
    val Money = Color(0xFF22C55E)
    val Pending = Color(0xFFF59E0B)
}

private val Scheme = darkColorScheme(
    primary = CommissionColors.Accent,
    onPrimary = Color.White,
    background = CommissionColors.Background,
    surface = CommissionColors.Surface,
    error = CommissionColors.Overdue,
)

private val OpenDyslexic = FontFamily(Font(R.font.opendyslexic_regular))
private val ComicNeue = FontFamily(Font(R.font.comicneue_regular))
private val Arimo = FontFamily(Font(R.font.arimo_regular))

fun fontFamilyFor(style: FontStyle): FontFamily? = when (style) {
    FontStyle.DEFAULT -> null
    FontStyle.OPEN_DYSLEXIC -> OpenDyslexic
    FontStyle.CURSIVE -> FontFamily.Cursive
    FontStyle.COMIC_SANS -> ComicNeue
    FontStyle.ARIAL -> Arimo
}

/** Applies one font family to every Material text style so the whole app switches together. */
private fun typographyWith(family: FontFamily?, tight: Boolean): Typography {
    val base = Typography()
    if (family == null) return base
    return Typography(
        displayLarge = base.displayLarge.tuned(family, tight), displayMedium = base.displayMedium.tuned(family, tight),
        displaySmall = base.displaySmall.tuned(family, tight), headlineLarge = base.headlineLarge.tuned(family, tight),
        headlineMedium = base.headlineMedium.tuned(family, tight), headlineSmall = base.headlineSmall.tuned(family, tight),
        titleLarge = base.titleLarge.tuned(family, tight), titleMedium = base.titleMedium.tuned(family, tight),
        titleSmall = base.titleSmall.tuned(family, tight), bodyLarge = base.bodyLarge.tuned(family, tight),
        bodyMedium = base.bodyMedium.tuned(family, tight), bodySmall = base.bodySmall.tuned(family, tight),
        labelLarge = base.labelLarge.tuned(family, tight), labelMedium = base.labelMedium.tuned(family, tight),
        labelSmall = base.labelSmall.tuned(family, tight),
    )
}

@Composable
fun CommissionTheme(fontStyle: FontStyle = FontStyle.DEFAULT, content: @Composable () -> Unit) {
    // OpenDyslexic renders visibly larger than its nominal size; shrink every sp (explicit or themed) to compensate.
    val base = androidx.compose.ui.platform.LocalDensity.current
    val density = if (fontStyle == FontStyle.OPEN_DYSLEXIC) androidx.compose.ui.unit.Density(base.density, base.fontScale * 0.88f) else base
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides density) {
        MaterialTheme(colorScheme = Scheme, typography = typographyWith(fontFamilyFor(fontStyle), tight = fontStyle == FontStyle.OPEN_DYSLEXIC), content = content)
    }
}

/** OpenDyslexic ships with very wide side bearings; tighten tracking so words don't fall apart and wrap early. */
private fun TextStyle.tuned(family: FontFamily, tight: Boolean) = if (tight) copy(fontFamily = family, letterSpacing = (-0.07).em) else copy(fontFamily = family)
