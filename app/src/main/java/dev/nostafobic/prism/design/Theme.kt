package dev.nostafobic.prism.design

import androidx.compose.foundation.LocalIndication
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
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
    /** Dark theme. Null follows the phone's setting. */
    dark: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val typography = remember { PrismTypography.default() }
    val palette = if (dark ?: androidx.compose.foundation.isSystemInDarkTheme()) DarkPalette else LightPalette
    CompositionLocalProvider(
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
