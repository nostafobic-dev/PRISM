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

val LocalContentColor = compositionLocalOf { PrismColors.White }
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
    content: @Composable () -> Unit,
) {
    val typography = remember { PrismTypography.default() }
    CompositionLocalProvider(
        LocalPrismTypography provides typography,
        LocalTextStyle provides typography.body,
        LocalContentColor provides PrismColors.White,
        LocalGlassStyle provides glass,
        LocalSpectrum provides spectrum,
        LocalIndication provides PressIndication,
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
}
