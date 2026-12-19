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
 * day and night have eight each.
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
    /** Solid colour blocks, crisp and bold (Crema, Zest, Pitlane, Gallery, Indigo, Cognac, Slate). */
    Flat,
    /**
     * Tinted glass: the backdrop's colour glows through, with a thin light edge (Linen, Matcha, Murano, Obsidian, Velvet,
     * Tide, Aurora).
     */
    Glass,
}

/** How a theme moves (beta68 fills these in; owner: playful, calm, crisp, electric). */
enum class MotionKind { Classic, Playful, Calm, Crisp, Electric }

/** Which icon style a theme draws (beta66). */
enum class IconKind { Qefto, Light, Regular, Bold, Fill, Duotone }

/** Which tab bar a theme uses (beta67). */
enum class BarKind { Glass, Meniscus }

private fun family(vararg fonts: Pair<Int, FontWeight>) = FontFamily(fonts.map { (res, weight) -> Font(res, weight) })

private val Archivo = family(R.font.theme_archivo_400 to FontWeight.Normal, R.font.theme_archivo_600 to FontWeight.SemiBold, R.font.theme_archivo_700 to FontWeight.Bold)
private val ArchivoBlack = family(R.font.theme_archivo_black_400 to FontWeight.Normal)
private val DmSans = family(R.font.theme_dm_sans_400 to FontWeight.Normal, R.font.theme_dm_sans_600 to FontWeight.SemiBold, R.font.theme_dm_sans_700 to FontWeight.Bold)
// rc12: the seven themes from the owner's palette shots (N-276), Google Fonts under the SIL OFL (licenses/ThemeFonts-OFL.txt).
private val Rubik = family(R.font.theme_rubik_400 to FontWeight.Normal, R.font.theme_rubik_600 to FontWeight.SemiBold, R.font.theme_rubik_700 to FontWeight.Bold,
    R.font.theme_rubik_900 to FontWeight.Black)
private val BarlowCondensed = family(R.font.theme_barlow_condensed_800 to FontWeight.ExtraBold)
private val Barlow = family(R.font.theme_barlow_400 to FontWeight.Normal, R.font.theme_barlow_600 to FontWeight.SemiBold, R.font.theme_barlow_700 to FontWeight.Bold)
private val Jost = family(R.font.theme_jost_400 to FontWeight.Normal, R.font.theme_jost_600 to FontWeight.SemiBold, R.font.theme_jost_700 to FontWeight.Bold)
// rc19: the seven night themes (N-287), the owner's picks from two pairs each; Google Fonts under the SIL OFL, from
// Fontsource (licenses/ThemeFonts-OFL.txt).
private val HankenGrotesk = family(R.font.theme_hanken_grotesk_400 to FontWeight.Normal, R.font.theme_hanken_grotesk_600 to FontWeight.SemiBold,
    R.font.theme_hanken_grotesk_700 to FontWeight.Bold)
private val Quicksand = family(R.font.theme_quicksand_700 to FontWeight.Bold)
private val NunitoSans = family(R.font.theme_nunito_sans_400 to FontWeight.Normal, R.font.theme_nunito_sans_600 to FontWeight.SemiBold,
    R.font.theme_nunito_sans_700 to FontWeight.Bold)
private val Syne = family(R.font.theme_syne_700 to FontWeight.Bold)
private val Inter = family(R.font.theme_inter_400 to FontWeight.Normal, R.font.theme_inter_600 to FontWeight.SemiBold, R.font.theme_inter_700 to FontWeight.Bold)
private val WorkSans = family(R.font.theme_work_sans_400 to FontWeight.Normal, R.font.theme_work_sans_600 to FontWeight.SemiBold,
    R.font.theme_work_sans_700 to FontWeight.Bold)
private val Karla = family(R.font.theme_karla_400 to FontWeight.Normal, R.font.theme_karla_600 to FontWeight.SemiBold, R.font.theme_karla_700 to FontWeight.Bold)
private val Overpass = family(R.font.theme_overpass_800 to FontWeight.ExtraBold)
// rc30 (owner: Linen's and Velvet's fonts "looks cheap, use bold, modern fonts"): Linen's Instrument Serif + Instrument
// Sans and Velvet's Cormorant Garamond italic + Mulish give way to two heavy grotesques, each with a quiet text face
// (N-303). The same Fontsource TTFs the retired Sorbet, Signal, Polar and Fizz had (licenses/ThemeFonts-OFL.txt).
private val BricolageGrotesque = family(R.font.theme_bricolage_grotesque_800 to FontWeight.ExtraBold)
private val Manrope = family(R.font.theme_manrope_400 to FontWeight.Normal, R.font.theme_manrope_600 to FontWeight.SemiBold,
    R.font.theme_manrope_700 to FontWeight.Bold)
private val PlusJakartaSans = family(R.font.theme_plus_jakarta_sans_800 to FontWeight.ExtraBold)
private val Figtree = family(R.font.theme_figtree_400 to FontWeight.Normal, R.font.theme_figtree_600 to FontWeight.SemiBold,
    R.font.theme_figtree_700 to FontWeight.Bold)
private val PublicSans = family(R.font.theme_public_sans_400 to FontWeight.Normal, R.font.theme_public_sans_600 to FontWeight.SemiBold,
    R.font.theme_public_sans_700 to FontWeight.Bold)
// 2.0.1 part 5b (owner: the serif themes look "old-fashioned, change it to modern fonts"; all six, N-322): Matcha's
// Fraunces, Murano's Bodoni Moda + Newsreader, Gallery's Instrument Serif, Obsidian's Cinzel, Indigo's Zilla Slab and
// Cognac's Young Serif give way to modern sans faces, sized so a page title stays as wide as before
// (removed_features/fonts-2.0.1). Outfit, Sora, Space Grotesk and Unbounded are the retired themes' TTFs; Lexend and
// Epilogue are new, from Fontsource 5.3 (licenses/ThemeFonts-OFL.txt).
private val Outfit = family(R.font.theme_outfit_400 to FontWeight.Normal, R.font.theme_outfit_600 to FontWeight.SemiBold,
    R.font.theme_outfit_700 to FontWeight.Bold)
private val Sora = family(R.font.theme_sora_600 to FontWeight.SemiBold)
private val SpaceGrotesk = family(R.font.theme_space_grotesk_700 to FontWeight.Bold)
private val Unbounded = family(R.font.theme_unbounded_600 to FontWeight.SemiBold)
private val Lexend = family(R.font.theme_lexend_700 to FontWeight.Bold)
private val Epilogue = family(R.font.theme_epilogue_800 to FontWeight.ExtraBold)

/**
 * A theme's type: a display face for page titles and dialog titles, a text face for everything else. [caps] sets page
 * titles in capitals, as the condensed display faces in the references are ("RUN LOUDER", "STRONG OPINIONS").
 */
enum class ThemeType(val display: FontFamily?, val text: FontFamily?, val weight: FontWeight, val caps: Boolean,
    val large: TextUnit, val title: TextUnit, val tracking: TextUnit) {
    Classic(null, null, FontWeight.Bold, false, 34.sp, 22.sp, (-1.4).sp),
    CremaType(ArchivoBlack, Archivo, FontWeight.Normal, true, 32.sp, 21.sp, (-0.8).sp),
    LinenType(BricolageGrotesque, Manrope, FontWeight.ExtraBold, false, 38.sp, 25.sp, (-1.0).sp),
    MatchaType(Outfit, DmSans, FontWeight.Bold, false, 38.sp, 24.sp, (-1.0).sp),
    // rc12 (N-276): from the lettering in the owner's mock-ups.
    ZestType(Rubik, Rubik, FontWeight.Black, true, 44.sp, 24.sp, (-1.0).sp),
    MuranoType(Sora, Outfit, FontWeight.SemiBold, false, 36.sp, 23.sp, (-0.8).sp),
    PitlaneType(BarlowCondensed, Barlow, FontWeight.ExtraBold, true, 48.sp, 26.sp, (-0.2).sp),
    GalleryType(SpaceGrotesk, Jost, FontWeight.Bold, true, 36.sp, 23.sp, (-0.4).sp),
    // rc19 (N-287): the seven night themes.
    ObsidianType(Unbounded, HankenGrotesk, FontWeight.SemiBold, true, 30.sp, 20.sp, 0.sp),
    VelvetType(PlusJakartaSans, Figtree, FontWeight.ExtraBold, false, 38.sp, 25.sp, (-1.0).sp),
    TideType(Quicksand, NunitoSans, FontWeight.Bold, false, 38.sp, 24.sp, (-0.8).sp),
    AuroraType(Syne, Inter, FontWeight.Bold, false, 36.sp, 23.sp, (-1.0).sp),
    IndigoType(Lexend, WorkSans, FontWeight.Bold, false, 36.sp, 23.sp, (-0.8).sp),
    CognacType(Epilogue, Karla, FontWeight.ExtraBold, false, 36.sp, 23.sp, (-1.0).sp),
    SlateType(Overpass, PublicSans, FontWeight.ExtraBold, true, 38.sp, 23.sp, 0.2.sp);

    /** The full type set for this theme; Classic is QEFTO's Geist set, unchanged. */
    fun typography(): QeftoTypography {
        val classic = QeftoTypography.default()
        if (this == Classic || display == null || text == null) return classic
        val base = TextStyle(fontFamily = text, fontSize = 15.sp, lineHeight = 21.sp)
        val face = TextStyle(fontFamily = display, fontWeight = weight)
        return QeftoTypography(
            largeTitle = face.copy(fontSize = large, lineHeight = large * 1.1f, letterSpacing = tracking),
            title = face.copy(fontSize = title, lineHeight = title * 1.22f, letterSpacing = tracking * 0.5f),
            headline = base.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold),
            body = base,
            callout = base.copy(fontSize = 13.sp, lineHeight = 18.sp),
            label = base.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold),
            caption = base.copy(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp),
            wordmark = classic.wordmark,
        )
    }
}

/** One theme: what it's called, its colours, type, surfaces, motion, icons and tab bar. */
@Immutable
data class QeftoLook(
    val key: String,
    val name: String,
    val mood: String,
    val palette: QeftoPalette,
    val type: ThemeType = ThemeType.Classic,
    val surface: SurfaceKind = SurfaceKind.Classic,
    val motion: MotionKind = MotionKind.Classic,
    val icons: IconKind = IconKind.Qefto,
    val bar: BarKind = BarKind.Glass,
    /** The three colours, named, for the gallery (main, second, accent). */
    val swatches: List<Pair<String, Color>> = emptyList(),
) {
    val dark get() = palette.dark
    /** A new theme (not Light or Dark): it has a silk backdrop and its own fonts. */
    val themed get() = type != ThemeType.Classic
    /** The glows that drift over the page (beta65, owner: "slowly moving"): accent, second and a deeper main. */
    val silk: List<Color> get() = if (!themed) emptyList() else listOf(palette.accent, palette.title,
        if (palette.dark) palette.surface else palette.well)
}

object QeftoLooks {
    val Light = QeftoLook("light", "Light", "Warm paper, white cards, ink", LightPalette,
        swatches = listOf("Paper" to LightPalette.background, "Ink" to LightPalette.ink, "White" to LightPalette.surface))
    val Dark = QeftoLook("dark", "Dark", "Near black, charcoal cards, white", DarkPalette,
        swatches = listOf("Near black" to DarkPalette.background, "White" to DarkPalette.ink, "Charcoal" to DarkPalette.surface))

    val Crema = QeftoLook(
        key = "crema", name = "Crema", mood = "Butter, espresso and cobalt", surface = SurfaceKind.Flat,
        motion = MotionKind.Playful, icons = IconKind.Fill, bar = BarKind.Meniscus, type = ThemeType.CremaType,
        palette = QeftoPalette(
            dark = false,
            background = Color(0xFFFDE152), surface = Color(0xFFFEEE9B), well = Color(0xFFEDDD90), line = Color(0xFFE3D289),
            ink = Color(0xFF2B1A12), secondary = Color(0xFF513E1E), muted = Color(0xFF6E5A26), faint = Color(0xFF947E32),
            accent = Color(0xFF2340FF), onAccent = Color(0xFFFFFFFF),
            hero = Color(0xFF2B1A12), heroRaised = Color(0xFF44352E), onHero = Color(0xFFFFFFFF),
            success = Color(0xFF04780C), fault = Color(0xFFD00317), caution = Color(0xFF8F5C00),
            blue = Color(0xFF2340FF), violet = Color(0xFF2B1A12), green = Color(0xFF0F5130), orange = Color(0xFF393E99), rose = Color(0xFF2340FF),
            title = Color(0xFF2B1A12),
        ),
        swatches = listOf("Butter yellow" to Color(0xFFFDE152), "Espresso brown" to Color(0xFF2B1A12), "Cobalt blue" to Color(0xFF2340FF)),
    )

    val Linen = QeftoLook(
        key = "linen", name = "Linen", mood = "Warm cream, charcoal, one blue line", surface = SurfaceKind.Glass,
        motion = MotionKind.Calm, icons = IconKind.Light, bar = BarKind.Meniscus, type = ThemeType.LinenType,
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
        motion = MotionKind.Calm, icons = IconKind.Regular, bar = BarKind.Meniscus, type = ThemeType.MatchaType,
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
        motion = MotionKind.Playful, icons = IconKind.Fill, bar = BarKind.Meniscus, type = ThemeType.ZestType,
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
        motion = MotionKind.Calm, icons = IconKind.Light, bar = BarKind.Meniscus, type = ThemeType.MuranoType,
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
        motion = MotionKind.Crisp, icons = IconKind.Bold, bar = BarKind.Glass, type = ThemeType.PitlaneType,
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

    val Gallery = QeftoLook(
        key = "gallery", name = "Gallery", mood = "Raw linen, bottle green and crimson", surface = SurfaceKind.Flat,
        motion = MotionKind.Calm, icons = IconKind.Light, bar = BarKind.Glass, type = ThemeType.GalleryType,
        palette = QeftoPalette(
            dark = false,
            background = Color(0xFFE0D1BF), surface = Color(0xFFEFE5D8), well = Color(0xFFE5D8C8), line = Color(0xFFD3C2AE),
            ink = Color(0xFF01321A), secondary = Color(0xFF2C523C), muted = Color(0xFF4D6B57), faint = Color(0xFF637B68),
            accent = Color(0xFFBE1838), onAccent = Color(0xFFFFFFFF),
            hero = Color(0xFF01321A), heroRaised = Color(0xFF164531), onHero = Color(0xFFEFE5D8),
            success = Color(0xFF0A5C2B), fault = Color(0xFFA3330A), caution = Color(0xFF6E4700),
            blue = Color(0xFFBE1838), violet = Color(0xFF01321A), green = Color(0xFF0A5C2B), orange = Color(0xFFA84A14), rose = Color(0xFFBE1838),
            title = Color(0xFF01321A),
        ),
        swatches = listOf("Raw linen" to Color(0xFFE0D1BF), "Bottle green" to Color(0xFF01321A), "Crimson" to Color(0xFFBE1838)),
    )

    /*
     * rc19 (owner: "Remove all the night themes except default one … add four new themes for night mode, so, both day
     * and night mode have equal theme options"; "add best 7"; N-284, N-287): Kiln, Voltage, Modena, Grove and Fizz went
     * (removed_features/themes-rc19/); seven night themes came, each with its own fonts (the owner's picks), surface,
     * motion, icons and bar, kept apart from each other and from the day themes. Text on cards 4.5:1 or better, button
     * words 4.5:1, titles 3:1, status colours as Beta67Test asks (Rc19Test checks each).
     * 2.1.0 part 1 (owner: the night themes "look cheap"; their rule: "60% dark, 30 light dark, and 10% bold colour";
     * N-326, N-327): every colour is docs/redesign/tools/night_palettes.py's, in OKLCH. 60 %: the page, near-black with
     * a hint of the theme's hue. 30 %: cards, wells, lines and the hero (the Meniscus bar) a lighter dark in the theme's
     * own colour. 10 %: the accent as bold as the day themes', with the page's black as its words. Titles are the text
     * colour; one toned set of status colours (six tones, three per theme: a status whose hue the accent takes uses its
     * neighbour, e.g. Cognac's error is orange beside its cherry). The decoration colours follow the accent, text and
     * status colours.
     */
    val Obsidian = QeftoLook(
        key = "obsidian", name = "Obsidian", mood = "Volcanic black, smoked glass and molten gold", surface = SurfaceKind.Glass,
        motion = MotionKind.Calm, icons = IconKind.Light, bar = BarKind.Glass, type = ThemeType.ObsidianType,
        palette = QeftoPalette(
            dark = true,
            background = Color(0xFF0C0A07), surface = Color(0xFF31281E), well = Color(0xFF3D3429), line = Color(0xFF473E35),
            ink = Color(0xFFF7F1E9), secondary = Color(0xFFD1C9C0), muted = Color(0xFFB0A69B), faint = Color(0xFF8D8378),
            accent = Color(0xFFFBBE21), onAccent = Color(0xFF0C0A07),
            hero = Color(0xFF2F2419), heroRaised = Color(0xFF3E3327), onHero = Color(0xFFF7F1E9),
            success = Color(0xFF65D68A), fault = Color(0xFFF9736F), caution = Color(0xFFFE955C),
            blue = Color(0xFFFBBE21), violet = Color(0xFFF7F1E9), green = Color(0xFF65D68A), orange = Color(0xFFFE955C), rose = Color(0xFFFBBE21),
            title = Color(0xFFF7F1E9),
        ),
        swatches = listOf("Volcanic black" to Color(0xFF0C0A07), "Warm white" to Color(0xFFF7F1E9), "Molten gold" to Color(0xFFFBBE21)),
    )

    val Velvet = QeftoLook(
        key = "velvet", name = "Velvet", mood = "Aubergine, blush and champagne", surface = SurfaceKind.Glass,
        motion = MotionKind.Calm, icons = IconKind.Duotone, bar = BarKind.Meniscus, type = ThemeType.VelvetType,
        palette = QeftoPalette(
            dark = true,
            background = Color(0xFF130A11), surface = Color(0xFF41203A), well = Color(0xFF4D2C46), line = Color(0xFF573850),
            ink = Color(0xFFF7EFF5), secondary = Color(0xFFD2C7CF), muted = Color(0xFFB0A3AD), faint = Color(0xFF8D8089),
            accent = Color(0xFFFFBA7D), onAccent = Color(0xFF130A11),
            hero = Color(0xFF3F1A38), heroRaised = Color(0xFF502948), onHero = Color(0xFFF7EFF5),
            success = Color(0xFF65D68A), fault = Color(0xFFF9736F), caution = Color(0xFFE4D65F),
            blue = Color(0xFFFFBA7D), violet = Color(0xFFF7EFF5), green = Color(0xFF65D68A), orange = Color(0xFFE4D65F), rose = Color(0xFFFFBA7D),
            title = Color(0xFFF7EFF5),
        ),
        swatches = listOf("Aubergine" to Color(0xFF130A11), "Blush white" to Color(0xFFF7EFF5), "Champagne" to Color(0xFFFFBA7D)),
    )

    val Tide = QeftoLook(
        key = "tide", name = "Tide", mood = "Deep teal, sea foam and glowing cyan", surface = SurfaceKind.Glass,
        motion = MotionKind.Playful, icons = IconKind.Regular, bar = BarKind.Meniscus, type = ThemeType.TideType,
        palette = QeftoPalette(
            dark = true,
            background = Color(0xFF031011), surface = Color(0xFF02353A), well = Color(0xFF0B4147), line = Color(0xFF204B50),
            ink = Color(0xFFE9F4F6), secondary = Color(0xFFBFCECF), muted = Color(0xFF9AACAE), faint = Color(0xFF77888A),
            accent = Color(0xFF05E3E5), onAccent = Color(0xFF031011),
            hero = Color(0xFF013135), heroRaised = Color(0xFF024248), onHero = Color(0xFFE9F4F6),
            success = Color(0xFF65D68A), fault = Color(0xFFF9736F), caution = Color(0xFFFAAF58),
            blue = Color(0xFF05E3E5), violet = Color(0xFFE9F4F6), green = Color(0xFF65D68A), orange = Color(0xFFFAAF58), rose = Color(0xFF05E3E5),
            title = Color(0xFFE9F4F6),
        ),
        swatches = listOf("Deep teal" to Color(0xFF031011), "Sea-foam white" to Color(0xFFE9F4F6), "Glowing cyan" to Color(0xFF05E3E5)),
    )

    val Aurora = QeftoLook(
        key = "aurora", name = "Aurora", mood = "Night sky, star white and a mint glow", surface = SurfaceKind.Glass,
        motion = MotionKind.Electric, icons = IconKind.Fill, bar = BarKind.Glass, type = ThemeType.AuroraType,
        palette = QeftoPalette(
            dark = true,
            background = Color(0xFF0A0A13), surface = Color(0xFF2A274B), well = Color(0xFF353358), line = Color(0xFF3F3E60),
            ink = Color(0xFFF1F1FA), secondary = Color(0xFFC9C9D5), muted = Color(0xFFA6A6B4), faint = Color(0xFF838391),
            accent = Color(0xFF4FF3A4), onAccent = Color(0xFF0A0A13),
            hero = Color(0xFF26224B), heroRaised = Color(0xFF34315C), onHero = Color(0xFFF1F1FA),
            success = Color(0xFF97DB55), fault = Color(0xFFF9736F), caution = Color(0xFFFAAF58),
            blue = Color(0xFF4FF3A4), violet = Color(0xFFF1F1FA), green = Color(0xFF97DB55), orange = Color(0xFFFAAF58), rose = Color(0xFF4FF3A4),
            title = Color(0xFFF1F1FA),
        ),
        swatches = listOf("Night sky" to Color(0xFF0A0A13), "Star white" to Color(0xFFF1F1FA), "Mint glow" to Color(0xFF4FF3A4)),
    )

    val Indigo = QeftoLook(
        key = "indigo", name = "Indigo", mood = "Indigo dye, raw cotton and saffron", surface = SurfaceKind.Flat,
        motion = MotionKind.Classic, icons = IconKind.Regular, bar = BarKind.Meniscus, type = ThemeType.IndigoType,
        palette = QeftoPalette(
            dark = true,
            background = Color(0xFF090D16), surface = Color(0xFF18274B), well = Color(0xFF233258), line = Color(0xFF2F3D60),
            ink = Color(0xFFEEF2FA), secondary = Color(0xFFC6CBD5), muted = Color(0xFFA2A8B5), faint = Color(0xFF7F8591),
            accent = Color(0xFFFFA844), onAccent = Color(0xFF090D16),
            hero = Color(0xFF12224C), heroRaised = Color(0xFF20315D), onHero = Color(0xFFEEF2FA),
            success = Color(0xFF65D68A), fault = Color(0xFFF9736F), caution = Color(0xFFE4D65F),
            blue = Color(0xFFFFA844), violet = Color(0xFFEEF2FA), green = Color(0xFF65D68A), orange = Color(0xFFE4D65F), rose = Color(0xFFFFA844),
            title = Color(0xFFEEF2FA),
        ),
        swatches = listOf("Indigo dye" to Color(0xFF090D16), "Raw cotton" to Color(0xFFEEF2FA), "Saffron" to Color(0xFFFFA844)),
    )

    val Cognac = QeftoLook(
        key = "cognac", name = "Cognac", mood = "Dark leather, cream and cherry", surface = SurfaceKind.Flat,
        motion = MotionKind.Calm, icons = IconKind.Regular, bar = BarKind.Meniscus, type = ThemeType.CognacType,
        palette = QeftoPalette(
            dark = true,
            background = Color(0xFF130B07), surface = Color(0xFF392113), well = Color(0xFF452C1D), line = Color(0xFF4F372A),
            ink = Color(0xFFF9F0EB), secondary = Color(0xFFD4C8C1), muted = Color(0xFFB3A49D), faint = Color(0xFF8F817A),
            accent = Color(0xFFF44657), onAccent = Color(0xFF130B07),
            hero = Color(0xFF381C0B), heroRaised = Color(0xFF482B1A), onHero = Color(0xFFF9F0EB),
            success = Color(0xFF65D68A), fault = Color(0xFFFE955C), caution = Color(0xFFE4D65F),
            blue = Color(0xFFF44657), violet = Color(0xFFF9F0EB), green = Color(0xFF65D68A), orange = Color(0xFFE4D65F), rose = Color(0xFFF44657),
            title = Color(0xFFF9F0EB),
        ),
        swatches = listOf("Dark leather" to Color(0xFF130B07), "Cream" to Color(0xFFF9F0EB), "Cherry" to Color(0xFFF44657)),
    )

    val Slate = QeftoLook(
        key = "slate", name = "Slate", mood = "Wet slate, chalk and signal yellow", surface = SurfaceKind.Flat,
        motion = MotionKind.Crisp, icons = IconKind.Bold, bar = BarKind.Glass, type = ThemeType.SlateType,
        palette = QeftoPalette(
            dark = true,
            background = Color(0xFF0B1014), surface = Color(0xFF20303B), well = Color(0xFF2B3C47), line = Color(0xFF374651),
            ink = Color(0xFFEBF3F9), secondary = Color(0xFFC2CCD4), muted = Color(0xFF9DAAB3), faint = Color(0xFF7A8790),
            accent = Color(0xFFF8E532), onAccent = Color(0xFF0B1014),
            hero = Color(0xFF1A2C3A), heroRaised = Color(0xFF293C4A), onHero = Color(0xFFEBF3F9),
            success = Color(0xFF65D68A), fault = Color(0xFFF9736F), caution = Color(0xFFFE955C),
            blue = Color(0xFFF8E532), violet = Color(0xFFEBF3F9), green = Color(0xFF65D68A), orange = Color(0xFFFE955C), rose = Color(0xFFF8E532),
            title = Color(0xFFEBF3F9),
        ),
        swatches = listOf("Wet slate" to Color(0xFF0B1014), "Chalk" to Color(0xFFEBF3F9), "Signal yellow" to Color(0xFFF8E532)),
    )

    /** Every theme, light ones first. */
    val all: List<QeftoLook> = listOf(Light, Crema, Linen, Matcha, Zest, Murano, Pitlane, Gallery,
        Dark, Obsidian, Velvet, Tide, Aurora, Indigo, Cognac, Slate)
    val light: List<QeftoLook> get() = all.filter { !it.dark }
    val dark: List<QeftoLook> get() = all.filter { it.dark }

    fun of(key: String?): QeftoLook = all.firstOrNull { it.key == key } ?: if (retired[key] == "dark") Dark else Light

    /**
     * Themes removed, and what a phone that had one shows instead: rc12's (removed_features/themes-rc11/) Sorbet's light
     * page becomes Light, the three dark ones Dark; rc19's five night themes (removed_features/themes-rc19/) become Dark.
     */
    val retired: Map<String, String> = mapOf("sorbet" to "light", "polar" to "dark", "afterhours" to "dark", "signal" to "dark",
        "kiln" to "dark", "voltage" to "dark", "modena" to "dark", "grove" to "dark", "fizz" to "dark")

    /** A saved theme [key] that still exists, or what replaces a removed one ([retired]), else [fallback]. */
    fun kept(key: String, fallback: String): String = if (all.any { it.key == key }) key else retired[key] ?: fallback
}

val LocalLook = staticCompositionLocalOf { QeftoLooks.Light }
