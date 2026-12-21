package dev.nostafobic.qefto.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * QEFTO's colours by role (beta08, decision N-37). Light is warm paper with white cards and ink; dark is near-black
 * with charcoal cards. The accent is a solid pill: black on light, white on dark. Colour is used sparingly, as dots,
 * icons and one hero card, never as large fills.
 */
@Immutable
data class QeftoPalette(
    val dark: Boolean,
    /** Page background. */
    val background: Color,
    /** Cards, sheets, fields, the tab bar. */
    val surface: Color,
    /** Icon wells, tracks, selected rows, segmented backgrounds. */
    val well: Color,
    /** Hairlines and inset dividers. */
    val line: Color,
    /** Primary text and icons. */
    val ink: Color,
    val secondary: Color,
    val muted: Color,
    val faint: Color,
    /** The solid pill (primary buttons, the active tab, selected chips) and what sits on it. */
    val accent: Color,
    val onAccent: Color,
    /** The black hero card (in both themes) and its text. */
    val hero: Color,
    val heroRaised: Color,
    val onHero: Color,
    val success: Color,
    val fault: Color,
    val caution: Color,
    val blue: Color,
    val violet: Color,
    val green: Color,
    val orange: Color,
    val rose: Color,
    /** A filled "something's wrong" mark (beta28): the same strong red in both themes, so white reads on it. */
    val critical: Color = Color(0xFFE5484D),
    /**
     * The theme's second colour (beta65: its page titles). 2.1.0 part 3 (N4, N-330): page titles are the text colour, [ink], in
     * every theme; this stays for the opening's tile and lettering, which end on the app icon (tools/logo/icons.py), and a
     * few decorations. The night themes' is their text colour (N-327).
     */
    val title: Color = ink,
    /**
     * The main action's fill and its words (the calmer night plan, N-359/N-361): [ButtonKind.Primary], the floating
     * button, a dialog's main answer. By day the bold colour ([accent], [onAccent]); at night off-white with dark words
     * (unslop: on dark, the main button may be the words' colour), so the toned [accent] is left to the selection (the tab
     * pill, a toggle that's on, a chosen chip, the segmented pill) and one key figure.
     */
    val primaryFill: Color = accent,
    val onPrimaryFill: Color = onAccent,
    /**
     * 2.1.0 rc3 list part 7 (N-339): set where the bold fill alone doesn't stand 3:1 from what's under it (the owner's bold
     * colours on light cards, Q8 A, N-332). It was drawn as a thin edge round the main button, the chosen tab and a toggle
     * that's on; since the owner's rc5 list (item 4, N-343) nothing draws it, and it only says that a mark that is only a
     * colour takes the readable shade ([mark], `safeKey`). Null: the bold colour reads on its own. Since the calmer night
     * plan (N-361) no theme sets it: every toned night accent reads on its page and cards.
     */
    val accentEdge: Color? = null,
    /**
     * 2.1.0 rc3 list part 7 (N-339): a theme whose cards are light on a dark page (the owner's night sets: "cards and
     * others" 30 %). This palette is the page's ([surface] is the card colour, so every card, pop-up, menu, chip and field
     * is drawn in it); what's drawn on a card takes [cards] ([OnCard], [onCard]). Null: one palette serves both. Since the
     * calmer night plan (N-361) no theme sets it (the night sets' cards are a step of the page, not light); the machinery
     * stays, a no-op, so the screens that put their content in [OnCard] need no change.
     */
    val cards: QeftoPalette? = null,
)

/**
 * 2.1.0 rc3 list part 7 (N-339): the bold colour as a mark that is only a colour (a progress bar's or a slider's fill):
 * the bold colour, or where it doesn't stand out on its own ([QeftoPalette.accentEdge] set), [QeftoPalette.blue], the
 * shade of it that reads.
 */
val QeftoPalette.mark: Color get() = if (accentEdge != null) blue else accent

/** 2.1.0 rc3 list part 7: the colours of what's drawn on a card in this theme (its [QeftoPalette.cards], or itself). */
val QeftoPalette.card: QeftoPalette get() = cards ?: this

/**
 * 2.1.0 rc3 list part 7 (N-339): [c], a colour of this (page's) palette, as the same role on its light cards: a tint
 * worked out on the page and handed to a control drawn on a card (an icon button's, a chip's words). Colours that are no
 * role of the page's, and every colour in a theme without [QeftoPalette.cards], come back as they are. The bold colour as
 * a mark becomes the cards' [QeftoPalette.blue] (a shade that reads on them); as a fill it isn't passed through here.
 */
fun QeftoPalette.onCard(c: Color): Color {
    val k = cards ?: return c
    return when (c) {
        ink -> k.ink
        secondary -> k.secondary
        muted -> k.muted
        faint -> k.faint
        blue, accent -> k.blue
        success -> k.success
        fault -> k.fault
        caution -> k.caution
        line -> k.line
        well -> k.well
        else -> c
    }
}

val LightPalette = QeftoPalette(
    dark = false,
    background = Color(0xFFF2F1EE), surface = Color(0xFFFFFFFF), well = Color(0xFFECEBE7), line = Color(0xFFE6E5E0),
    ink = Color(0xFF0E0E10), secondary = Color(0xFF55544F), muted = Color(0xFF7A7974), faint = Color(0xFFA6A5A0),
    accent = Color(0xFF0E0E10), onAccent = Color(0xFFFFFFFF),
    hero = Color(0xFF0E0E10), heroRaised = Color(0xFF232326), onHero = Color(0xFFFFFFFF),
    success = Color(0xFF047B0C), fault = Color(0xFFD40518), caution = Color(0xFF945D01),
    blue = Color(0xFF4F7CF7), violet = Color(0xFF6D5BF6), green = Color(0xFF3FAE5A), orange = Color(0xFFE07A3F), rose = Color(0xFFE0507C),
)

val DarkPalette = QeftoPalette(
    dark = true,
    background = Color(0xFF0B0B0D), surface = Color(0xFF17171A), well = Color(0xFF242428), line = Color(0xFF2A2A2F),
    ink = Color(0xFFF4F4F7), secondary = Color(0xFFC9C9CF), muted = Color(0xFF9A9AA2), faint = Color(0xFF6E6E76),
    accent = Color(0xFFF4F4F7), onAccent = Color(0xFF0E0E10),
    hero = Color(0xFF1F1F23), heroRaised = Color(0xFF2C2C31), onHero = Color(0xFFFFFFFF),
    // 2.1.0 part 1 (N-327): the night themes' one toned set of status colours (docs/redesign/tools/night_palettes.py);
    // Dark's own colours stay neutral, as it pairs with Light.
    success = Color(0xFF65D68A), fault = Color(0xFFF9736F), caution = Color(0xFFFAAF58),
    blue = Color(0xFF7B9BFF), violet = Color(0xFF9B8CFF), green = Color(0xFF6FD39A), orange = Color(0xFFFFA36B), rose = Color(0xFFFF80AB),
)

val LocalPalette = staticCompositionLocalOf { LightPalette }

/**
 * Colour roles for the current theme. The older names (White, Silver, Muted…) map to roles so every screen follows
 * the theme: White = primary ink, Silver = secondary text, Black = page background.
 */
object QeftoColors {
    val Background: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.background
    val Surface: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.surface
    val Well: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.well
    val Line: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.line
    val Accent: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.accent
    val OnAccent: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.onAccent
    /** The main action's fill and words ([QeftoPalette.primaryFill]): the accent by day, off-white at night. */
    val PrimaryFill: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.primaryFill
    val OnPrimaryFill: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.onPrimaryFill

    val Black: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.background
    val White: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.ink
    val Silver: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.secondary
    val Muted: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.muted
    val Faint: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.faint
    val Success: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.success
    val Fault: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.fault
    val Caution: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.caution
    val Critical: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.critical

    /** The highlight colour (selected checks, live dots, progress accents). */
    val Cyan: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.blue
    /** Running, live, sent and saved (beta67: the theme's success colour, so it reads in every theme). */
    val Mint: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.success

    /**
     * rc33 (owner's suggestion 3, N-307): the Telegram accounts' colours, a ring round each account's photo. The same
     * in every theme, so an account keeps its colour; each is at least 3:1 on light and dark pages (blue, green, amber,
     * violet, pink, teal; never the fault red, which means a problem).
     */
    fun account(index: Int): Color = AccountColours[Math.floorMod(index, AccountColours.size)]
}

private val AccountColours = listOf(Color(0xFF3A7FE6), Color(0xFF1E9E5E), Color(0xFFC47A0A), Color(0xFF8B5CF0), Color(0xFFD64F92), Color(0xFF14899C))

/** 4 dp spacing scale. Layouts use these steps only. */
object QeftoSpace {
    val xxs = 2.dp
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 20.dp
    val xxl = 28.dp
    val xxxl = 40.dp
}

/** Corner radii: generous and continuous, like the cards in the owner's references. */
object QeftoRadius {
    val chip = 999.dp
    val control = 999.dp
    val tile = 24.dp
    val card = 28.dp
    /** beta47: video cards and the floating video box: rounded, but still a picture. */
    val media = 16.dp
    val sheet = 32.dp
    /**
     * Buttons' corners. 2.1.0 (N-340) made them rounded rectangles; the owner's rc5 list (item 1, 2026-12-20) brought the
     * old shapes back with N-340's glass and press kept: fully round, so a button with words or a chip is a pill and a
     * square one (an icon button, the FAB, a call button, the player's) a circle. [control] stays for fields, selects and
     * menus. A button with words: [button]; a chip, a link, a notice's answer: [buttonCompact]; an icon button (icon
     * buttons, the player's, the top bar's): [iconButton]; the floating action button and a call button: [fab].
     */
    val button = 999.dp
    val buttonCompact = 999.dp
    val iconButton = 999.dp
    val fab = 999.dp
}

/** Minimum touch target for every interactive element. */
val MinTouch = 48.dp
