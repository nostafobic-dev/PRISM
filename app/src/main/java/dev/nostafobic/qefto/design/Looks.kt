package dev.nostafobic.qefto.design

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import dev.nostafobic.qefto.R

/*
 * QEFTO's themes (beta65, owner: "a complete new themed ui/ux... they are theme presets, just like the default
 * light/dark... do not change the default themes"). Light and Dark stay exactly as they were. Nine more come from the
 * owner's reference palettes, each with its exact three colours (60 % main = the page, 30 % second = the text, 10 %
 * accent = buttons, the active tab and highlights), its own fonts, surfaces, backdrop, icons, motion and tab bar.
 * Light or dark follows the main colour: light pages carry dark text, the rest light text. rc12: Sorbet, Polar,
 * Afterhours and Signal went (removed_features/themes-rc11/); seven came from the owner's palette shots (N-276).
 * rc19: the five night themes other than Dark went (removed_features/themes-rc19/); seven night themes came (N-287), so
 * day and night have eight each. 2.1.0 rc3 list part 7 (N-339): those seven went too, the owner's five night sets came;
 * six by day and six by night.
 *
 * beta67 (owner: the green "connected" note "doesn't catch the eye" in some themes): success, caution and fault are
 * chosen per theme so they read on its cards (4.5:1 or better; Kiln's clay allows 4.5:1 only on its darker cards), stay
 * clearly green, amber and red, and keep away from the theme's own text, title and accent colours (Sorbet's errors lean
 * magenta, away from its cherry). Beta67Test checks the contrast.
 *
 * beta80 (owner: an error line "is normal colour… pick a colour that will catch the eyes, in that theme"): the errors of
 * the dark and saturated themes are no longer pale pinks. Dark, Polar, Afterhours and Signal use a strong red away from
 * their accent (orange-red beside Polar's coral, raspberry beside Afterhours' lava); on Kiln's clay and Voltage's cobalt,
 * where no red reads, errors are a vivid yellow. Error lines also carry a red mark ([ErrorNote]).
 */

/** How cards, fields and sheets are drawn. */
enum class SurfaceKind {
    /** Light and Dark: white or charcoal cards, as before. */
    Classic,
    /** Solid colour blocks, crisp and bold (Zest, Pitlane; the night sets Orchid, Cobalt, Espresso, Radar, Jade). */
    Flat,
    /**
     * Tinted glass: the backdrop's colour glows through, with a thin light edge (Linen, Matcha, Murano).
     */
    Glass,
}

/** How a theme moves (beta68 fills these in; owner: playful, calm, crisp, electric). */
enum class MotionKind { Classic, Playful, Calm, Crisp, Electric }

/** Which tab bar a theme uses (beta67). */
enum class BarKind { Glass, Meniscus }

private fun family(vararg fonts: Pair<Int, FontWeight>) = FontFamily(fonts.map { (res, weight) -> Font(res, weight) })

// Each theme's display face for its page and dialog titles, Google Fonts under the SIL OFL (licenses/ThemeFonts-OFL.txt).
// 2.1.0 part 4 (N9, N-331): their text faces gave way to Host Grotesk (Type.kt), the one text face of every theme; the
// files only they used are in removed_features/fonts-2.1.0/ (README there: what, why, how to restore).
// rc12: from the owner's palette shots (N-276).
private val Rubik = family(R.font.theme_rubik_900 to FontWeight.Black)
private val BarlowCondensed = family(R.font.theme_barlow_condensed_800 to FontWeight.ExtraBold)
// rc19: the night themes (N-287), from Fontsource; 2.1.0 rc3 list part 7 (N-339): the new night sets keep two of them.
private val Syne = family(R.font.theme_syne_700 to FontWeight.Bold)
private val Overpass = family(R.font.theme_overpass_800 to FontWeight.ExtraBold)
// rc30 (owner: Linen's and Velvet's fonts "looks cheap, use bold, modern fonts"; N-303).
private val BricolageGrotesque = family(R.font.theme_bricolage_grotesque_800 to FontWeight.ExtraBold)
// 2.0.1 part 5b (owner: the serif themes look "old-fashioned, change it to modern fonts"; N-322), sized so a page title
// stays as wide as before.
private val Outfit = family(R.font.theme_outfit_700 to FontWeight.Bold)
private val Sora = family(R.font.theme_sora_600 to FontWeight.SemiBold)
private val Unbounded = family(R.font.theme_unbounded_600 to FontWeight.SemiBold)
private val Lexend = family(R.font.theme_lexend_700 to FontWeight.Bold)
private val Epilogue = family(R.font.theme_epilogue_800 to FontWeight.ExtraBold)

/**
 * A theme's type: a display face for page titles and dialog titles, and Host Grotesk for everything else. 2.1.0 part 3
 * (N4, N-330): titles are in sentence case in every theme; the capitals Crema, Zest, Pitlane, Gallery, Obsidian and Slate
 * set (from the references' "RUN LOUDER") are gone. 2.1.0 part 4 (N9, N-331): one text face, Host Grotesk, in every
 * theme ([text]); each named theme keeps its display face, its weight and its tracking.
 */
enum class ThemeType(val display: FontFamily?, val weight: FontWeight,
    val large: TextUnit, val title: TextUnit, val tracking: TextUnit) {
    Classic(null, FontWeight.SemiBold, 34.sp, 22.sp, (-1.0).sp),
    LinenType(BricolageGrotesque, FontWeight.ExtraBold, 38.sp, 25.sp, (-1.0).sp),
    MatchaType(Outfit, FontWeight.Bold, 38.sp, 24.sp, (-1.0).sp),
    // rc12 (N-276): from the lettering in the owner's mock-ups.
    ZestType(Rubik, FontWeight.Black, 44.sp, 24.sp, (-1.0).sp),
    MuranoType(Sora, FontWeight.SemiBold, 36.sp, 23.sp, (-0.8).sp),
    PitlaneType(BarlowCondensed, FontWeight.ExtraBold, 48.sp, 26.sp, (-0.2).sp),
    // 2.1.0 rc3 list part 7 (N-339): the owner's five night sets, each in the display face (and size) of a night theme
    // it replaces: Syne (Aurora's), Unbounded (Obsidian's), Epilogue (Cognac's), Overpass (Slate's), Lexend (Indigo's).
    OrchidType(Syne, FontWeight.Bold, 36.sp, 23.sp, (-1.0).sp),
    CobaltType(Unbounded, FontWeight.SemiBold, 30.sp, 20.sp, 0.sp),
    EspressoType(Epilogue, FontWeight.ExtraBold, 36.sp, 23.sp, (-1.0).sp),
    RadarType(Overpass, FontWeight.ExtraBold, 38.sp, 23.sp, 0.2.sp),
    JadeType(Lexend, FontWeight.Bold, 36.sp, 23.sp, (-0.8).sp);

    /** The text face: Host Grotesk in every theme (2.1.0 part 4). */
    val text: FontFamily get() = HostGrotesk

    /** The full type set for this theme; Classic is QEFTO's own set (Type.kt), Host Grotesk throughout. */
    fun typography(): QeftoTypography {
        val classic = QeftoTypography.default()
        if (this == Classic || display == null) return classic
        val base = TextStyle(fontFamily = text, fontSize = 15.sp, lineHeight = 21.sp)
        val face = TextStyle(fontFamily = display, fontWeight = weight)
        return QeftoTypography(
            largeTitle = face.copy(fontSize = large, lineHeight = large * 1.1f, letterSpacing = tracking),
            title = face.copy(fontSize = title, lineHeight = title * 1.22f, letterSpacing = tracking * 0.5f),
            headline = base.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold),
            body = base,
            callout = base.copy(fontSize = 13.sp, lineHeight = 18.sp),
            label = base.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold),
            caption = base.copy(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp),
            wordmark = classic.wordmark,
        )
    }
}

/**
 * One theme: what it's called, its colours, type, surfaces, motion and tab bar. 2.1.0 part 4 (N8, N-331): no icon style
 * of its own; the icons are You → Style's choice in every theme (N-157), as they always were at runtime.
 */
@Immutable
data class QeftoLook(
    val key: String,
    val name: String,
    val mood: String,
    val palette: QeftoPalette,
    val type: ThemeType = ThemeType.Classic,
    val surface: SurfaceKind = SurfaceKind.Classic,
    val motion: MotionKind = MotionKind.Classic,
    val bar: BarKind = BarKind.Glass,
    /** The three colours, named, for the gallery (main, second, accent). */
    val swatches: List<Pair<String, Color>> = emptyList(),
) {
    val dark get() = palette.dark
    /** A new theme (not Light or Dark): it has its own fonts. (Its moving silk went in 2.1.0 part 2, N2.) */
    val themed get() = type != ThemeType.Classic
}

object QeftoLooks {
    val Light = QeftoLook("light", "Light", "Warm paper, white cards, ink", LightPalette,
        swatches = listOf("Paper" to LightPalette.background, "Ink" to LightPalette.ink, "White" to LightPalette.surface))
    val Dark = QeftoLook("dark", "Dark", "Near black, charcoal cards, white", DarkPalette,
        swatches = listOf("Near black" to DarkPalette.background, "White" to DarkPalette.ink, "Charcoal" to DarkPalette.surface))

    val Linen = QeftoLook(
        key = "linen", name = "Linen", mood = "Warm cream, charcoal, one blue line", surface = SurfaceKind.Glass,
        motion = MotionKind.Calm, bar = BarKind.Meniscus, type = ThemeType.LinenType,
        palette = QeftoPalette(
            dark = false,
            background = Color(0xFFF5EFE3), surface = Color(0xFFFBF9F4), well = Color(0xFFEAE8E3), line = Color(0xFFDFDDD9),
            ink = Color(0xFF222222), secondary = Color(0xFF484745), muted = Color(0xFF666460), faint = Color(0xFF8C8882),
            accent = Color(0xFF2346FF), onAccent = Color(0xFFFFFFFF),
            hero = Color(0xFF222222), heroRaised = Color(0xFF3D3D3D), onHero = Color(0xFFFFFFFF),
            success = Color(0xFF027A0A), fault = Color(0xFFD30117), caution = Color(0xFF915E04),
            blue = Color(0xFF2346FF), violet = Color(0xFF222222), green = Color(0xFF0F5130), orange = Color(0xFF394199), rose = Color(0xFF2346FF),
            title = Color(0xFF222222),
        ),
        swatches = listOf("Warm cream" to Color(0xFFF5EFE3), "Charcoal" to Color(0xFF222222), "Electric blue" to Color(0xFF2346FF)),
    )

    val Matcha = QeftoLook(
        key = "matcha", name = "Matcha", mood = "Cream, forest and a pink fizz", surface = SurfaceKind.Glass,
        motion = MotionKind.Calm, bar = BarKind.Meniscus, type = ThemeType.MatchaType,
        palette = QeftoPalette(
            dark = false,
            background = Color(0xFFF6F3ED), surface = Color(0xFFFEFDFC), well = Color(0xFFECE9E3), line = Color(0xFFDEDCD7),
            ink = Color(0xFF122F24), secondary = Color(0xFF47554E), muted = Color(0xFF5E6A64), faint = Color(0xFF888680),
            accent = Color(0xFFF3309B), onAccent = Color(0xFF0E0E10),
            hero = Color(0xFF1E3B2F), heroRaised = Color(0xFF395348), onHero = Color(0xFFFFFFFF),
            success = Color(0xFF01770A), fault = Color(0xFFCD0417), caution = Color(0xFF905A02),
            blue = Color(0xFF1E3B2F), violet = Color(0xFF1E3B2F), green = Color(0xFF0F5130), orange = Color(0xFFBD3C63), rose = Color(0xFFF3309B),
            title = Color(0xFF1E3B2F),
        ),
        swatches = listOf("Butter cream" to Color(0xFFF4EAD5), "Forest green" to Color(0xFF1E3B2F), "Hot pink" to Color(0xFFFF3EA5)),
    )

    /*
     * rc12 (owner: "remove these theme's: Afterhours, polar, signal, sorbet … add the theme added as screenshots"; N-276):
     * seven themes from the owner's palette shots, each with the exact three colours (page, text, accent) and the rest
     * of the palette worked out to read: text on cards 4.5:1 or better, button words 4.5:1, titles 3:1, status colours
     * as Beta67Test asks. The four removed ones are in removed_features/themes-rc11/.
     * rc25 (owner: "fix the four themes whose colours are hard to read (Matcha, Zest, Murano, Pitlane)"; N-295): their
     * page, cards, wells, lines, text, faint, accent and on-accent are docs/redesign/theme-roles.json's generated roles
     * (a calm tint of the main colour for the page; helper text 4.6:1 on the well; the accent's lightness moved until it
     * reads 3:1 on page, card and well; faint = the control outline, 3:1 on the well). Hero (the Meniscus bar), status
     * and decoration colours stay; the ones that were the old accent follow the new one.
     */
    val Zest = QeftoLook(
        key = "zest", name = "Zest", mood = "Lemon, charcoal and electric lavender", surface = SurfaceKind.Flat,
        motion = MotionKind.Playful, bar = BarKind.Meniscus, type = ThemeType.ZestType,
        palette = QeftoPalette(
            dark = false,
            background = Color(0xFFF8F4DF), surface = Color(0xFFFFFEF8), well = Color(0xFFEEEAD5), line = Color(0xFFE0DDCD),
            ink = Color(0xFF2A272C), secondary = Color(0xFF535254), muted = Color(0xFF69676A), faint = Color(0xFF8A8671),
            accent = Color(0xFF954BF6), onAccent = Color(0xFFFFFFFF),
            hero = Color(0xFF2A272C), heroRaised = Color(0xFF423E45), onHero = Color(0xFFFFF6D8),
            success = Color(0xFF0B6B2C), fault = Color(0xFFB3122E), caution = Color(0xFF7A4A00),
            blue = Color(0xFF6B2BD0), violet = Color(0xFF954BF6), green = Color(0xFF0B6B2C), orange = Color(0xFFC2410C), rose = Color(0xFF954BF6),
            title = Color(0xFF2A272C),
        ),
        swatches = listOf("Lemon yellow" to Color(0xFFFCDA25), "Charcoal" to Color(0xFF2A272C), "Electric lavender" to Color(0xFF954BF6)),
    )

    val Murano = QeftoLook(
        key = "murano", name = "Murano", mood = "Rose marble, oxblood and jade glass", surface = SurfaceKind.Glass,
        motion = MotionKind.Calm, bar = BarKind.Meniscus, type = ThemeType.MuranoType,
        palette = QeftoPalette(
            dark = false,
            background = Color(0xFFFFF0EB), surface = Color(0xFFFFFDFC), well = Color(0xFFF6E6E0), line = Color(0xFFE7D9D4),
            ink = Color(0xFF481B17), secondary = Color(0xFF654C49), muted = Color(0xFF79635F), faint = Color(0xFF92837E),
            accent = Color(0xFF0B9769), onAccent = Color(0xFF0E0E10),
            hero = Color(0xFF5C1310), heroRaised = Color(0xFF74261F), onHero = Color(0xFFF7E8E1),
            success = Color(0xFF0A4A2B), fault = Color(0xFF8A0057), caution = Color(0xFF4F4400),
            blue = Color(0xFF0E6B4A), violet = Color(0xFF5C1310), green = Color(0xFF0A4A2B), orange = Color(0xFF8A3B12), rose = Color(0xFF0B9769),
            title = Color(0xFF5C1310),
        ),
        swatches = listOf("Rose marble" to Color(0xFFDCA997), "Oxblood" to Color(0xFF5C1310), "Jade green" to Color(0xFF23B781)),
    )

    val Pitlane = QeftoLook(
        key = "pitlane", name = "Pitlane", mood = "Dove grey, carbon and electric violet", surface = SurfaceKind.Flat,
        motion = MotionKind.Crisp, bar = BarKind.Glass, type = ThemeType.PitlaneType,
        palette = QeftoPalette(
            dark = false,
            background = Color(0xFFF3F3F7), surface = Color(0xFFFDFDFE), well = Color(0xFFE9E9ED), line = Color(0xFFDCDCDF),
            ink = Color(0xFF121216), secondary = Color(0xFF525255), muted = Color(0xFF676769), faint = Color(0xFF858588),
            accent = Color(0xFF7C23EB), onAccent = Color(0xFFFFFFFF),
            hero = Color(0xFF121216), heroRaised = Color(0xFF2A2A31), onHero = Color(0xFFFFFFFF),
            success = Color(0xFF0B5E22), fault = Color(0xFFB00D25), caution = Color(0xFF6B4300),
            blue = Color(0xFF7C23EB), violet = Color(0xFF7C23EB), green = Color(0xFF0B5E22), orange = Color(0xFFB0410E), rose = Color(0xFF7C23EB),
            title = Color(0xFF7C23EB),
        ),
        swatches = listOf("Dove grey" to Color(0xFFC6C6D2), "Carbon black" to Color(0xFF121216), "Electric violet" to Color(0xFF7C23EB)),
    )

    /*
     * rc19 (N-287) brought seven night themes; 2.1.0 part 1 (N-327) rebuilt them by the owner's 60/30/10 rule. 2.1.0 rc3
     * list part 7 (owner, 2026-12-19: "as the day themes has 6 themes now, you don't need to add 7 night theme, only add
     * these … you name them"; N-332, N-339): Obsidian, Velvet, Tide, Aurora, Indigo, Cognac and Slate went
     * (removed_features/night-themes-2.1.0/); the owner's five sets came, so night has six like the day. Each set is three
     * exact colours: the page (60 %), "cards and others" (30 %) and the buttons (10 %). The cards are light on a dark or
     * deep page, so each theme has two palettes: the page's (light words; [QeftoPalette.surface] is the card colour, so
     * cards, pop-ups, menus, chips and fields are drawn in it) and its [QeftoPalette.cards] (dark words in a deep shade of
     * the page's hue, the cards' wells, lines and status colours; [OnCard]). The buttons are the bold colour with the
     * cards' dark words, and a thin edge where the fill alone doesn't stand 3:1 from what's under it (Q8 A). Every other
     * colour is docs/redesign/tools/night_sets.py's: text 4.6:1 or better on its page or card and their wells (the main
     * words 7:1 or more), status colours 4.5:1 on both (a status whose hue the bold colour takes uses its neighbour, as
     * at night before), the cards' colour-only marks ([QeftoPalette.blue]) a shade of the bold colour that reads 3:1.
     */

    val Orchid = QeftoLook(
        key = "orchid", name = "Orchid", mood = "Plum night, lilac cards and a lime spark", surface = SurfaceKind.Flat,
        motion = MotionKind.Electric, bar = BarKind.Glass, type = ThemeType.OrchidType,
        palette = QeftoPalette(
            dark = true,
            background = Color(0xFF2D1238), surface = Color(0xFFE6D9F7), well = Color(0xFF3D2647), line = Color(0xFF4B3854),
            ink = Color(0xFFF6F1FC), secondary = Color(0xFFB0ACB6), muted = Color(0xFF9A96A0), faint = Color(0xFF7A7680),
            accent = Color(0xFFB0FF1A), onAccent = Color(0xFF2D1238),
            hero = Color(0xFF3A1B47), heroRaised = Color(0xFF492D55), onHero = Color(0xFFF6F1FC),
            success = Color(0xFF65D68A), fault = Color(0xFFFB716D), caution = Color(0xFFF8B05D),
            blue = Color(0xFFB0FF1A), violet = Color(0xFFF6F1FC), green = Color(0xFF65D68A), orange = Color(0xFFF8B05D), rose = Color(0xFFB0FF1A),
            title = Color(0xFFF6F1FC),
            cards = QeftoPalette(
                dark = false,
                background = Color(0xFFE6D9F7), surface = Color(0xFFE6D9F7), well = Color(0xFFD7C7EC), line = Color(0xFFC9BBDB),
                ink = Color(0xFF2D1238), secondary = Color(0xFF543D5E), muted = Color(0xFF654E70), faint = Color(0xFF826A8E),
                accent = Color(0xFFB0FF1A), onAccent = Color(0xFF2D1238),
                hero = Color(0xFF3A1B47), heroRaised = Color(0xFF492D55), onHero = Color(0xFFF6F1FC),
                success = Color(0xFF016531), fault = Color(0xFFA5282D), caution = Color(0xFF7E4C01),
                blue = Color(0xFF557F01), violet = Color(0xFF2D1238), green = Color(0xFF016531), orange = Color(0xFF7E4C01), rose = Color(0xFF557F01),
                title = Color(0xFF2D1238),
                accentEdge = Color(0xFF2D1238),
            ),
        ),
        swatches = listOf("Plum night" to Color(0xFF2D1238), "Lilac" to Color(0xFFE6D9F7), "Lime" to Color(0xFFB0FF1A)),
    )

    val Cobalt = QeftoLook(
        key = "cobalt", name = "Cobalt", mood = "Cobalt blue, ice cards and hot pink", surface = SurfaceKind.Flat,
        motion = MotionKind.Playful, bar = BarKind.Glass, type = ThemeType.CobaltType,
        palette = QeftoPalette(
            dark = true,
            background = Color(0xFF0130D8), surface = Color(0xFFEAF1FF), well = Color(0xFF0022B5), line = Color(0xFF3765D2),
            ink = Color(0xFFEEF4FE), secondary = Color(0xFFD1D7E1), muted = Color(0xFFB7BDC7), faint = Color(0xFF9398A2),
            accent = Color(0xFFFF2E86), onAccent = Color(0xFF0B0B0F),
            hero = Color(0xFF0003BF), heroRaised = Color(0xFF002BD4), onHero = Color(0xFFEEF4FE),
            success = Color(0xFF65D68A), fault = Color(0xFFFEA779), caution = Color(0xFFE2D66B),
            blue = Color(0xFFFED0DB), violet = Color(0xFFEEF4FE), green = Color(0xFF65D68A), orange = Color(0xFFE2D66B), rose = Color(0xFFFED0DB),
            title = Color(0xFFEEF4FE),
            accentEdge = Color(0xFFEEF4FE),
            cards = QeftoPalette(
                dark = false,
                background = Color(0xFFEAF1FF), surface = Color(0xFFEAF1FF), well = Color(0xFFD8E1F2), line = Color(0xFFCCD3E2),
                ink = Color(0xFF1F3566), secondary = Color(0xFF3D517A), muted = Color(0xFF4E628C), faint = Color(0xFF6B80AC),
                accent = Color(0xFFFF2E86), onAccent = Color(0xFF0B0B0F),
                hero = Color(0xFF0003BF), heroRaised = Color(0xFF002BD4), onHero = Color(0xFFEEF4FE),
                success = Color(0xFF057339), fault = Color(0xFFA54800), caution = Color(0xFF6E6505),
                blue = Color(0xFFF41C7D), violet = Color(0xFF1F3566), green = Color(0xFF057339), orange = Color(0xFF6E6505), rose = Color(0xFFF41C7D),
                title = Color(0xFF1F3566),
            ),
        ),
        swatches = listOf("Cobalt blue" to Color(0xFF0130D8), "Ice" to Color(0xFFEAF1FF), "Hot pink" to Color(0xFFFF2E86)),
    )

    val Espresso = QeftoLook(
        key = "espresso", name = "Espresso", mood = "Espresso, cream cards and a cyan spark", surface = SurfaceKind.Flat,
        motion = MotionKind.Calm, bar = BarKind.Meniscus, type = ThemeType.EspressoType,
        palette = QeftoPalette(
            dark = true,
            background = Color(0xFF3A1D12), surface = Color(0xFFF3E4D0), well = Color(0xFF4A3026), line = Color(0xFF584139),
            ink = Color(0xFFFAF2E9), secondary = Color(0xFFBEB6AC), muted = Color(0xFFA69F95), faint = Color(0xFF857E75),
            accent = Color(0xFF19D3E6), onAccent = Color(0xFF3A1D12),
            hero = Color(0xFF48271A), heroRaised = Color(0xFF57372C), onHero = Color(0xFFFAF2E9),
            success = Color(0xFF65D68A), fault = Color(0xFFFD736F), caution = Color(0xFFF8B05D),
            blue = Color(0xFF19D3E6), violet = Color(0xFFFAF2E9), green = Color(0xFF65D68A), orange = Color(0xFFF8B05D), rose = Color(0xFF19D3E6),
            title = Color(0xFFFAF2E9),
            cards = QeftoPalette(
                dark = false,
                background = Color(0xFFF3E4D0), surface = Color(0xFFF3E4D0), well = Color(0xFFE6D3BA), line = Color(0xFFD7C6B1),
                ink = Color(0xFF3A1D12), secondary = Color(0xFF5F443B), muted = Color(0xFF70554B), faint = Color(0xFF8F7268),
                accent = Color(0xFF19D3E6), onAccent = Color(0xFF3A1D12),
                hero = Color(0xFF48271A), heroRaised = Color(0xFF57372C), onHero = Color(0xFFFAF2E9),
                success = Color(0xFF046B35), fault = Color(0xFFAB2E31), caution = Color(0xFF855102),
                blue = Color(0xFF088591), violet = Color(0xFF3A1D12), green = Color(0xFF046B35), orange = Color(0xFF855102), rose = Color(0xFF088591),
                title = Color(0xFF3A1D12),
                accentEdge = Color(0xFF3A1D12),
            ),
        ),
        swatches = listOf("Espresso" to Color(0xFF3A1D12), "Crema" to Color(0xFFF3E4D0), "Cyan" to Color(0xFF19D3E6)),
    )

    val Radar = QeftoLook(
        key = "radar", name = "Radar", mood = "Midnight navy, steel cards and radar green", surface = SurfaceKind.Flat,
        motion = MotionKind.Crisp, bar = BarKind.Glass, type = ThemeType.RadarType,
        palette = QeftoPalette(
            dark = true,
            background = Color(0xFF111A2B), surface = Color(0xFF9AA4B2), well = Color(0xFF232B3A), line = Color(0xFF333A48),
            ink = Color(0xFFEDF4FE), secondary = Color(0xFFA3A9B3), muted = Color(0xFF8D949D), faint = Color(0xFF6D747D),
            accent = Color(0xFF3DFF8B), onAccent = Color(0xFF040B1A),
            hero = Color(0xFF1A2538), heroRaised = Color(0xFF2A3447), onHero = Color(0xFFEDF4FE),
            success = Color(0xFF9ADA5E), fault = Color(0xFFFB716D), caution = Color(0xFFF8B05D),
            blue = Color(0xFF3DFF8B), violet = Color(0xFFEDF4FE), green = Color(0xFF9ADA5E), orange = Color(0xFFF8B05D), rose = Color(0xFF3DFF8B),
            title = Color(0xFFEDF4FE),
            cards = QeftoPalette(
                dark = false,
                background = Color(0xFF9AA4B2), surface = Color(0xFF9AA4B2), well = Color(0xFFAEB7C2), line = Color(0xFF7E8998),
                ink = Color(0xFF040B1A), secondary = Color(0xFF1F2635), muted = Color(0xFF313948), faint = Color(0xFF4B5465),
                accent = Color(0xFF3DFF8B), onAccent = Color(0xFF040B1A),
                hero = Color(0xFF1A2538), heroRaised = Color(0xFF2A3447), onHero = Color(0xFFEDF4FE),
                success = Color(0xFF254101), fault = Color(0xFF790212), caution = Color(0xFF553200),
                blue = Color(0xFF03612E), violet = Color(0xFF040B1A), green = Color(0xFF254101), orange = Color(0xFF553200), rose = Color(0xFF03612E),
                title = Color(0xFF040B1A),
                accentEdge = Color(0xFF040B1A),
            ),
        ),
        swatches = listOf("Midnight navy" to Color(0xFF111A2B), "Steel" to Color(0xFF9AA4B2), "Radar green" to Color(0xFF3DFF8B)),
    )

    val Jade = QeftoLook(
        key = "jade", name = "Jade", mood = "Deep jade, parchment cards and sun yellow", surface = SurfaceKind.Flat,
        motion = MotionKind.Calm, bar = BarKind.Meniscus, type = ThemeType.JadeType,
        palette = QeftoPalette(
            dark = true,
            background = Color(0xFF0F5B4A), surface = Color(0xFFF3EAD8), well = Color(0xFF00493A), line = Color(0xFF487467),
            ink = Color(0xFFF8F3E8), secondary = Color(0xFFE4DFD4), muted = Color(0xFFC9C4B9), faint = Color(0xFFA39E93),
            accent = Color(0xFFFFD60A), onAccent = Color(0xFF013B2F),
            hero = Color(0xFF004638), heroRaised = Color(0xFF095847), onHero = Color(0xFFF8F3E8),
            success = Color(0xFF69D98D), fault = Color(0xFFFFB0AA), caution = Color(0xFFFFB189),
            blue = Color(0xFFFFD60A), violet = Color(0xFFF8F3E8), green = Color(0xFF69D98D), orange = Color(0xFFFFB189), rose = Color(0xFFFFD60A),
            title = Color(0xFFF8F3E8),
            cards = QeftoPalette(
                dark = false,
                background = Color(0xFFF3EAD8), surface = Color(0xFFF3EAD8), well = Color(0xFFE4D9C3), line = Color(0xFFD6CCB9),
                ink = Color(0xFF013B2F), secondary = Color(0xFF225648), muted = Color(0xFF346759), faint = Color(0xFF528576),
                accent = Color(0xFFFFD60A), onAccent = Color(0xFF013B2F),
                hero = Color(0xFF004638), heroRaised = Color(0xFF095847), onHero = Color(0xFFF8F3E8),
                success = Color(0xFF026F37), fault = Color(0xFFAF3235), caution = Color(0xFF9E4503),
                blue = Color(0xFF917802), violet = Color(0xFF013B2F), green = Color(0xFF026F37), orange = Color(0xFF9E4503), rose = Color(0xFF917802),
                title = Color(0xFF013B2F),
                accentEdge = Color(0xFF013B2F),
            ),
        ),
        swatches = listOf("Deep jade" to Color(0xFF0F5B4A), "Parchment" to Color(0xFFF3EAD8), "Sun yellow" to Color(0xFFFFD60A)),
    )

    /** Every theme, light ones first. */
    val all: List<QeftoLook> = listOf(Light, Linen, Matcha, Zest, Murano, Pitlane,
        Dark, Orchid, Cobalt, Espresso, Radar, Jade)
    val light: List<QeftoLook> get() = all.filter { !it.dark }
    val dark: List<QeftoLook> get() = all.filter { it.dark }

    fun of(key: String?): QeftoLook = all.firstOrNull { it.key == key } ?: if (retired[key] == "dark") Dark else Light

    /**
     * Themes removed, and what a phone that had one shows instead: rc12's (removed_features/themes-rc11/) Sorbet's light
     * page becomes Light, the three dark ones Dark; rc19's five night themes (removed_features/themes-rc19/) become Dark;
     * 2.1.0's day themes Crema and Gallery (removed_features/themes-2.1.0/, N-338) become Light; the seven night themes
     * 2.1.0 rc3 list part 7 replaced (removed_features/night-themes-2.1.0/, N-339) become Dark.
     */
    val retired: Map<String, String> = mapOf("sorbet" to "light", "polar" to "dark", "afterhours" to "dark", "signal" to "dark",
        "kiln" to "dark", "voltage" to "dark", "modena" to "dark", "grove" to "dark", "fizz" to "dark",
        "crema" to "light", "gallery" to "light",
        "obsidian" to "dark", "velvet" to "dark", "tide" to "dark", "aurora" to "dark", "indigo" to "dark", "cognac" to "dark", "slate" to "dark")

    /** A saved theme [key] that still exists, or what replaces a removed one ([retired]), else [fallback]. */
    fun kept(key: String, fallback: String): String = if (all.any { it.key == key }) key else retired[key] ?: fallback
}

val LocalLook = staticCompositionLocalOf { QeftoLooks.Light }
