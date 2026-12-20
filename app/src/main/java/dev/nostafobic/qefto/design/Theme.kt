package dev.nostafobic.qefto.design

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
val LocalQeftoTypography = staticCompositionLocalOf { QeftoTypography.default() }
val LocalGlassStyle = compositionLocalOf { GlassStyle.Default }
val LocalSpectrum = compositionLocalOf { true }

/**
 * Root of QEFTO's design system. There is no Material theme underneath: every control is drawn
 * by components in this package (see docs/DESIGN.md).
 */
@Composable
fun QeftoTheme(
    spectrum: Boolean = true,
    glass: GlassStyle = GlassStyle.Default,
    /** Dark theme. Null follows the phone's setting. Used when no [look] is given. */
    dark: Boolean? = null,
    /** beta65: the theme to show (its colours, type, surfaces); null means Light or Dark by [dark]. */
    look: QeftoLook? = null,
    content: @Composable () -> Unit,
) {
    val shown = look ?: if (dark ?: androidx.compose.foundation.isSystemInDarkTheme()) QeftoLooks.Dark else QeftoLooks.Light
    val typography = remember(shown.type) { shown.type.typography() }
    // beta70: the motion, icon and tab bar styles chosen in You → Style.
    val styles by QeftoStyle.current.collectAsState()
    // 2.1.0 (N-341): the effect level the engine picked or You → Style → Effects locked. Basic draws the whole app
    // without live blur, as Android 11 and low-RAM phones always have ([GlassQuality.Static]'s solid glass).
    val level by QeftoEffects.current.collectAsState()
    val effects = Effects.of(level)
    val shownGlass = if (!effects.liveBlur && glass.quality == GlassQuality.Backdrop) glass.copy(quality = GlassQuality.Static) else glass
    val palette = shown.palette
    CompositionLocalProvider(
        LocalLook provides shown,
        LocalMotionStyle provides styles.motion,
        LocalIconStyle provides styles.icons,
        LocalBarStyle provides styles.bar,
        LocalPalette provides palette,
        LocalQeftoTypography provides typography,
        LocalTextStyle provides typography.body.copy(color = palette.ink),
        LocalContentColor provides palette.ink,
        LocalGlassStyle provides shownGlass,
        LocalEffects provides effects,
        LocalSpectrum provides spectrum,
        LocalIndication provides PressIndication,
        // QEFTO's own pull at the top of pages instead of Android's stretch.
        androidx.compose.foundation.LocalOverscrollFactory provides QeftoOverscrollFactory,
        content = content,
    )
}

/**
 * 2.1.0 rc3 list part 7 (N-339): [content] drawn on a card. In a theme whose cards are light on a dark page
 * ([QeftoPalette.cards]) it takes the cards' colours: dark words, the cards' wells and lines and status colours; the
 * colour words were given in (the content colour, the text style's) becomes the same role on the card ([onCard]).
 * Anywhere else, and inside a card already, it changes nothing. Cards, pop-ups, menus, the tab bar, chips and fields
 * put their content in it; a [glass] surface only draws the card.
 */
@Composable
fun OnCard(content: @Composable () -> Unit) {
    val page = LocalPalette.current
    val cards = page.cards
    if (cards == null) content() else {
        val text = LocalTextStyle.current
        CompositionLocalProvider(
            LocalPalette provides cards,
            LocalContentColor provides page.onCard(LocalContentColor.current),
            LocalTextStyle provides text.copy(color = page.onCard(text.color)),
            content = content,
        )
    }
}

/** Shorthand accessors: `Qefto.type.title`, `Qefto.glass`. */
object Qefto {
    val type: QeftoTypography
        @Composable @ReadOnlyComposable get() = LocalQeftoTypography.current
    val glass: GlassStyle
        @Composable @ReadOnlyComposable get() = LocalGlassStyle.current
    val spectrum: Boolean
        @Composable @ReadOnlyComposable get() = LocalSpectrum.current
    val content: Color
        @Composable @ReadOnlyComposable get() = LocalContentColor.current
    val palette: QeftoPalette
        @Composable @ReadOnlyComposable get() = LocalPalette.current
}

/**
 * The theme the user chose for now (beta65): their day theme or night theme, by the top bar's Day / Night / Auto
 * ([dark], null following the phone).
 */
@Composable
fun rememberLook(dark: Boolean?, dayLook: String, nightLook: String): QeftoLook {
    val night = dark ?: androidx.compose.foundation.isSystemInDarkTheme()
    return remember(night, dayLook, nightLook) { QeftoLooks.of(if (night) nightLook else dayLook) }
}

/** Matches the status and navigation bar icons to the theme (dark icons on the light theme). */
@Composable
fun QeftoSystemBars() {
    val dark = Qefto.palette.dark
    val activity = androidx.compose.ui.platform.LocalContext.current as? androidx.activity.ComponentActivity ?: return
    androidx.compose.runtime.LaunchedEffect(dark) {
        val clear = android.graphics.Color.TRANSPARENT
        val style = if (dark) androidx.activity.SystemBarStyle.dark(clear) else androidx.activity.SystemBarStyle.light(clear, clear)
        activity.enableEdgeToEdge(style, style)
    }
}
