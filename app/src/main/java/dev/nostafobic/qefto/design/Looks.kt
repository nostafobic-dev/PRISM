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
     */
    val Obsidian = QeftoLook(
        key = "obsidian", name = "Obsidian", mood = "Volcanic black, smoked glass and molten gold", surface = SurfaceKind.Glass,
        motion = MotionKind.Calm, icons = IconKind.Light, bar = BarKind.Glass, type = ThemeType.ObsidianType,
        palette = QeftoPalette(
            dark = true,
            background = Color(0xFF0B0B0D), surface = Color(0xFF1A1A1F), well = Color(0xFF24242A), line = Color(0xFF2E2E35),
            ink = Color(0xFFEDE8DF), secondary = Color(0xFFC3BFB9), muted = Color(0xFFA19E9A), faint = Color(0xFF84817F),
            accent = Color(0xFFE8B84A), onAccent = Color(0xFF1A1405),
            hero = Color(0xFFE8B84A), heroRaised = Color(0xFFD3A53E), onHero = Color(0xFF1A1405),
            success = Color(0xFF5EDB8C), fault = Color(0xFFFF6359), caution = Color(0xFFFF8040),
            blue = Color(0xFFE8B84A), violet = Color(0xFFEDE8DF), green = Color(0xFF5EDB8C), orange = Color(0xFFFF8040), rose = Color(0xFFE8B84A),
            title = Color(0xFFE8B84A),
        ),
        swatches = listOf("Volcanic black" to Color(0xFF0B0B0D), "Warm white" to Color(0xFFEDE8DF), "Molten gold" to Color(0xFFE8B84A)),
    )

    val Velvet = QeftoLook(
        key = "velvet", name = "Velvet", mood = "Aubergine, blush and champagne", surface = SurfaceKind.Glass,
        motion = MotionKind.Calm, icons = IconKind.Duotone, bar = BarKind.Meniscus, type = ThemeType.VelvetType,
        palette = QeftoPalette(
            dark = true,
            background = Color(0xFF1C0F1E), surface = Color(0xFF2C1A2F), well = Color(0xFF382339), line = Color(0xFF452D46),
            ink = Color(0xFFF6E7EC), secondary = Color(0xFFCEBEC6), muted = Color(0xFFAD9DA8), faint = Color(0xFF91808E),
            accent = Color(0xFFF2C9A0), onAccent = Color(0xFF2A1508),
            hero = Color(0xFF3A2340), heroRaised = Color(0xFF472C4D), onHero = Color(0xFFF6E7EC),
            success = Color(0xFF7BE3A4), fault = Color(0xFFFF6B86), caution = Color(0xFFFFB347),
            blue = Color(0xFFF2C9A0), violet = Color(0xFFF6E7EC), green = Color(0xFF7BE3A4), orange = Color(0xFFFFB347), rose = Color(0xFFF2C9A0),
            title = Color(0xFFF2C9A0),
        ),
        swatches = listOf("Aubergine" to Color(0xFF1C0F1E), "Blush white" to Color(0xFFF6E7EC), "Champagne" to Color(0xFFF2C9A0)),
    )

    val Tide = QeftoLook(
        key = "tide", name = "Tide", mood = "Deep teal, sea foam and glowing cyan", surface = SurfaceKind.Glass,
        motion = MotionKind.Playful, icons = IconKind.Regular, bar = BarKind.Meniscus, type = ThemeType.TideType,
        palette = QeftoPalette(
            dark = true,
            background = Color(0xFF06191C), surface = Color(0xFF0F2A2E), well = Color(0xFF163539), line = Color(0xFF1E4045),
            ink = Color(0xFFE2F2EE), secondary = Color(0xFFB8CAC8), muted = Color(0xFF96AAA9), faint = Color(0xFF788E8E),
            accent = Color(0xFF3BE8E0), onAccent = Color(0xFF03201F),
            hero = Color(0xFF123A3F), heroRaised = Color(0xFF1A474C), onHero = Color(0xFFE2F2EE),
            success = Color(0xFF8CF08A), fault = Color(0xFFFF7A6B), caution = Color(0xFFFFC857),
            blue = Color(0xFF3BE8E0), violet = Color(0xFFE2F2EE), green = Color(0xFF8CF08A), orange = Color(0xFFFFC857), rose = Color(0xFF3BE8E0),
            title = Color(0xFF3BE8E0),
        ),
        swatches = listOf("Deep teal" to Color(0xFF06191C), "Sea-foam white" to Color(0xFFE2F2EE), "Glowing cyan" to Color(0xFF3BE8E0)),
    )

    val Aurora = QeftoLook(
        key = "aurora", name = "Aurora", mood = "Night sky, star white and a mint glow", surface = SurfaceKind.Glass,
        motion = MotionKind.Electric, icons = IconKind.Fill, bar = BarKind.Glass, type = ThemeType.AuroraType,
        palette = QeftoPalette(
            dark = true,
            background = Color(0xFF0A0D1A), surface = Color(0xFF161A2E), well = Color(0xFF1F2440), line = Color(0xFF282E4D),
            ink = Color(0xFFECEFFA), secondary = Color(0xFFC1C4D1), muted = Color(0xFF9FA2B1), faint = Color(0xFF818494),
            accent = Color(0xFF7CF5C4), onAccent = Color(0xFF04221A),
            hero = Color(0xFF1E2342), heroRaised = Color(0xFF282E55), onHero = Color(0xFFECEFFA),
            success = Color(0xFFB5F26B), fault = Color(0xFFFF6E8A), caution = Color(0xFFFFC266),
            blue = Color(0xFF7CF5C4), violet = Color(0xFFECEFFA), green = Color(0xFFB5F26B), orange = Color(0xFFFFC266), rose = Color(0xFF7CF5C4),
            title = Color(0xFFECEFFA),
        ),
        swatches = listOf("Night sky" to Color(0xFF0A0D1A), "Star white" to Color(0xFFECEFFA), "Mint glow" to Color(0xFF7CF5C4)),
    )

    val Indigo = QeftoLook(
        key = "indigo", name = "Indigo", mood = "Indigo dye, raw cotton and saffron", surface = SurfaceKind.Flat,
        motion = MotionKind.Classic, icons = IconKind.Regular, bar = BarKind.Meniscus, type = ThemeType.IndigoType,
        palette = QeftoPalette(
            dark = true,
            background = Color(0xFF0E1430), surface = Color(0xFF1B2348), well = Color(0xFF232C55), line = Color(0xFF2D3762),
            ink = Color(0xFFF1ECE0), secondary = Color(0xFFC6C4C2), muted = Color(0xFFA4A4A9), faint = Color(0xFF868894),
            accent = Color(0xFFF4B23C), onAccent = Color(0xFF1E1300),
            hero = Color(0xFFF1ECE0), heroRaised = Color(0xFFDCD6C9), onHero = Color(0xFF0E1430),
            success = Color(0xFF7DE3A0), fault = Color(0xFFFF7A85), caution = Color(0xFFFFE45C),
            blue = Color(0xFFF4B23C), violet = Color(0xFFF1ECE0), green = Color(0xFF7DE3A0), orange = Color(0xFFF4B23C), rose = Color(0xFFF4B23C),
            title = Color(0xFFF1ECE0),
        ),
        swatches = listOf("Indigo dye" to Color(0xFF0E1430), "Raw cotton" to Color(0xFFF1ECE0), "Saffron" to Color(0xFFF4B23C)),
    )

    val Cognac = QeftoLook(
        key = "cognac", name = "Cognac", mood = "Dark leather, cream and cherry", surface = SurfaceKind.Flat,
        motion = MotionKind.Calm, icons = IconKind.Regular, bar = BarKind.Meniscus, type = ThemeType.CognacType,
        palette = QeftoPalette(
            dark = true,
            background = Color(0xFF1A110C), surface = Color(0xFF2B1D15), well = Color(0xFF36261C), line = Color(0xFF433024),
            ink = Color(0xFFF3E6D3), secondary = Color(0xFFCBBEAD), muted = Color(0xFFAB9E8F), faint = Color(0xFF8F8274),
            accent = Color(0xFFD8304A), onAccent = Color(0xFFFFFFFF),
            hero = Color(0xFFF3E6D3), heroRaised = Color(0xFFDED0BC), onHero = Color(0xFF1A110C),
            success = Color(0xFF8FD9A0), fault = Color(0xFFFF7348), caution = Color(0xFFFFCB5C),
            blue = Color(0xFFFF7A8C), violet = Color(0xFFF3E6D3), green = Color(0xFF8FD9A0), orange = Color(0xFFFFB067), rose = Color(0xFFFF7A8C),
            title = Color(0xFFF3E6D3),
        ),
        swatches = listOf("Dark leather" to Color(0xFF1A110C), "Cream" to Color(0xFFF3E6D3), "Cherry" to Color(0xFFD8304A)),
    )

    val Slate = QeftoLook(
        key = "slate", name = "Slate", mood = "Wet slate, chalk and signal yellow", surface = SurfaceKind.Flat,
        motion = MotionKind.Crisp, icons = IconKind.Bold, bar = BarKind.Glass, type = ThemeType.SlateType,
        palette = QeftoPalette(
            dark = true,
            background = Color(0xFF14181D), surface = Color(0xFF222830), well = Color(0xFF2B323B), line = Color(0xFF353D47),
            ink = Color(0xFFECEEF0), secondary = Color(0xFFC4C6CA), muted = Color(0xFFA3A7AB), faint = Color(0xFF878B90),
            accent = Color(0xFFFFD23F), onAccent = Color(0xFF161300),
            hero = Color(0xFF2B323B), heroRaised = Color(0xFF353D47), onHero = Color(0xFFECEEF0),
            success = Color(0xFF6FE08F), fault = Color(0xFFFF6B6B), caution = Color(0xFFFF9A3C),
            blue = Color(0xFFFFD23F), violet = Color(0xFFECEEF0), green = Color(0xFF6FE08F), orange = Color(0xFFFF9A3C), rose = Color(0xFFFFD23F),
            title = Color(0xFFECEEF0),
        ),
        swatches = listOf("Wet slate" to Color(0xFF14181D), "Chalk" to Color(0xFFECEEF0), "Signal yellow" to Color(0xFFFFD23F)),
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
