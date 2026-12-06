package dev.nostafobic.prism.design

import androidx.compose.foundation.LocalIndication
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.activity.enableEdgeToEdge

val LocalContentColor = compositionLocalOf { LightPalette.ink }
val LocalTextStyle = compositionLocalOf { TextStyle.Default }
val LocalPrismTypography = staticCompositionLocalOf { PrismTypography.default() }
val LocalGlassStyle = compositionLocalOf { GlassStyle.Default }
val LocalSpectrum = compositionLocalOf { true }

/**
 * Root of PRISM's design system. There is no Material theme underneath: every control is drawn
 * by components in this package (see docs/DESIGN.md).
 */
@Composable
fun PrismTheme(
    spectrum: Boolean = true,
    glass: GlassStyle = GlassStyle.Default,
    /** Dark theme. Null follows the phone's setting. Used when no [look] is given. */
    dark: Boolean? = null,
    /** beta65: the theme to show (its colours, type, surfaces); null means Light or Dark by [dark]. */
    look: PrismLook? = null,
    content: @Composable () -> Unit,
) {
    val shown = look ?: if (dark ?: androidx.compose.foundation.isSystemInDarkTheme()) PrismLooks.Dark else PrismLooks.Light
    val typography = remember(shown.type) { shown.type.typography() }
    // beta70: the motion, icon and tab bar styles chosen in You → Style.
    val styles by PrismStyle.current.collectAsState()
    val palette = shown.palette
    CompositionLocalProvider(
        LocalLook provides shown,
        LocalMotionStyle provides styles.motion,
        LocalIconStyle provides styles.icons,
        LocalBarStyle provides styles.bar,
        LocalPalette provides palette,
        LocalPrismTypography provides typography,
        LocalTextStyle provides typography.body.copy(color = palette.ink),
        LocalContentColor provides palette.ink,
        LocalGlassStyle provides glass,
        LocalSpectrum provides spectrum,
        LocalIndication provides PressIndication,
        // PRISM's own pull at the top of pages instead of Android's stretch.
        androidx.compose.foundation.LocalOverscrollFactory provides PrismOverscrollFactory,
        content = content,
    )
}

/** Shorthand accessors: `Prism.type.title`, `Prism.glass`. */
object Prism {
    val type: PrismTypography
        @Composable @ReadOnlyComposable get() = LocalPrismTypography.current
    val glass: GlassStyle
        @Composable @ReadOnlyComposable get() = LocalGlassStyle.current
    val spectrum: Boolean
        @Composable @ReadOnlyComposable get() = LocalSpectrum.current
    val content: Color
        @Composable @ReadOnlyComposable get() = LocalContentColor.current
    val palette: PrismPalette
        @Composable @ReadOnlyComposable get() = LocalPalette.current
}

/**
 * The theme the user chose for now (beta65): their day theme or night theme, by the top bar's Day / Night / Auto
 * ([dark], null following the phone).
 */
@Composable
fun rememberLook(dark: Boolean?, dayLook: String, nightLook: String): PrismLook {
    val night = dark ?: androidx.compose.foundation.isSystemInDarkTheme()
    return remember(night, dayLook, nightLook) { PrismLooks.of(if (night) nightLook else dayLook) }
}

/** Matches the status and navigation bar icons to the theme (dark icons on the light theme). */
@Composable
fun PrismSystemBars() {
    val dark = Prism.palette.dark
    val activity = androidx.compose.ui.platform.LocalContext.current as? androidx.activity.ComponentActivity ?: return
    androidx.compose.runtime.LaunchedEffect(dark) {
        val clear = android.graphics.Color.TRANSPARENT
        val style = if (dark) androidx.activity.SystemBarStyle.dark(clear) else androidx.activity.SystemBarStyle.light(clear, clear)
        activity.enableEdgeToEdge(style, style)
    }
}
