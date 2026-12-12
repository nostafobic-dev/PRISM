package dev.nostafobic.prism.design

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import dev.nostafobic.prism.R

/*
 * PRISM's themes (beta65, owner: "a complete new themed ui/ux... they are theme presets, just like the default
 * light/dark... do not change the default themes"). Light and Dark stay exactly as they were. Nine more come from the
 * owner's reference palettes, each with its exact three colours (60 % main = the page, 30 % second = the text, 10 %
 * accent = buttons, the active tab and highlights), its own fonts, surfaces, backdrop, icons, motion and tab bar.
 * Light or dark follows the main colour: light pages carry dark text, the rest light text. rc12: Sorbet, Polar,
 * Afterhours and Signal went (removed_features/themes-rc11/); seven came from the owner's palette shots (N-276).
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
    /** Solid colour blocks, crisp and bold (Kiln, Crema, Voltage, Zest, Pitlane, Gallery, Grove, Fizz). */
    Flat,
    /** Tinted glass: the backdrop's colour glows through, with a thin light edge (Linen, Matcha, Murano, Modena). */
    Glass,
}

/** How a theme moves (beta68 fills these in; owner: playful, calm, crisp, electric). */
enum class MotionKind { Classic, Playful, Calm, Crisp, Electric }

/** Which icon style a theme draws (beta66). */
enum class IconKind { Prism, Light, Regular, Bold, Fill, Duotone }

/** Which tab bar a theme uses (beta67). */
enum class BarKind { Glass, Meniscus }

private fun family(vararg fonts: Pair<Int, FontWeight>) = FontFamily(fonts.map { (res, weight) -> Font(res, weight) })

private val Anton = family(R.font.theme_anton_400 to FontWeight.Normal)
private val Archivo = family(R.font.theme_archivo_400 to FontWeight.Normal, R.font.theme_archivo_600 to FontWeight.SemiBold, R.font.theme_archivo_700 to FontWeight.Bold)
private val ArchivoBlack = family(R.font.theme_archivo_black_400 to FontWeight.Normal)
private val InstrumentSerif = FontFamily(Font(R.font.theme_instrument_serif_400, FontWeight.Normal),
    Font(R.font.theme_instrument_serif_400_italic, FontWeight.Normal, FontStyle.Italic))
private val InstrumentSans = family(R.font.theme_instrument_sans_400 to FontWeight.Normal, R.font.theme_instrument_sans_600 to FontWeight.SemiBold,
    R.font.theme_instrument_sans_700 to FontWeight.Bold)
private val Fraunces = family(R.font.theme_fraunces_600 to FontWeight.SemiBold, R.font.theme_fraunces_700 to FontWeight.Bold)
private val DmSans = family(R.font.theme_dm_sans_400 to FontWeight.Normal, R.font.theme_dm_sans_600 to FontWeight.SemiBold, R.font.theme_dm_sans_700 to FontWeight.Bold)
private val SpaceGrotesk = family(R.font.theme_space_grotesk_400 to FontWeight.Normal, R.font.theme_space_grotesk_600 to FontWeight.SemiBold,
    R.font.theme_space_grotesk_700 to FontWeight.Bold)
private val Manrope = family(R.font.theme_manrope_400 to FontWeight.Normal, R.font.theme_manrope_600 to FontWeight.SemiBold, R.font.theme_manrope_700 to FontWeight.Bold)
private val BigShoulders = family(R.font.theme_big_shoulders_display_800 to FontWeight.ExtraBold, R.font.theme_big_shoulders_display_900 to FontWeight.Black)
// rc12: the seven themes from the owner's palette shots (N-276), Google Fonts under the SIL OFL (licenses/ThemeFonts-OFL.txt).
private val Rubik = family(R.font.theme_rubik_400 to FontWeight.Normal, R.font.theme_rubik_600 to FontWeight.SemiBold, R.font.theme_rubik_700 to FontWeight.Bold,
    R.font.theme_rubik_900 to FontWeight.Black)
private val BodoniModa = family(R.font.theme_bodoni_moda_400 to FontWeight.Normal)
private val Newsreader = family(R.font.theme_newsreader_400 to FontWeight.Normal, R.font.theme_newsreader_600 to FontWeight.SemiBold,
    R.font.theme_newsreader_700 to FontWeight.Bold)
private val BarlowCondensed = family(R.font.theme_barlow_condensed_800 to FontWeight.ExtraBold)
private val Barlow = family(R.font.theme_barlow_400 to FontWeight.Normal, R.font.theme_barlow_600 to FontWeight.SemiBold, R.font.theme_barlow_700 to FontWeight.Bold)
private val DmSerifDisplay = family(R.font.theme_dm_serif_display_400 to FontWeight.Normal)
private val Jost = family(R.font.theme_jost_400 to FontWeight.Normal, R.font.theme_jost_600 to FontWeight.SemiBold, R.font.theme_jost_700 to FontWeight.Bold)
private val BebasNeue = family(R.font.theme_bebas_neue_400 to FontWeight.Normal)
private val Figtree = family(R.font.theme_figtree_400 to FontWeight.Normal, R.font.theme_figtree_600 to FontWeight.SemiBold, R.font.theme_figtree_700 to FontWeight.Bold)
private val Outfit = family(R.font.theme_outfit_400 to FontWeight.Normal, R.font.theme_outfit_600 to FontWeight.SemiBold, R.font.theme_outfit_700 to FontWeight.Bold,
    R.font.theme_outfit_800 to FontWeight.ExtraBold)

/**
 * A theme's type: a display face for page titles and dialog titles, a text face for everything else. [caps] sets page
 * titles in capitals, as the condensed display faces in the references are ("RUN LOUDER", "STRONG OPINIONS").
 */
enum class ThemeType(val display: FontFamily?, val text: FontFamily?, val weight: FontWeight, val caps: Boolean,
    val large: TextUnit, val title: TextUnit, val tracking: TextUnit) {
    Classic(null, null, FontWeight.Bold, false, 34.sp, 22.sp, (-1.4).sp),
    KilnType(Anton, Archivo, FontWeight.Normal, true, 42.sp, 24.sp, 0.4.sp),
    CremaType(ArchivoBlack, Archivo, FontWeight.Normal, true, 32.sp, 21.sp, (-0.8).sp),
    LinenType(InstrumentSerif, InstrumentSans, FontWeight.Normal, false, 40.sp, 26.sp, (-0.6).sp),
    MatchaType(Fraunces, DmSans, FontWeight.Bold, false, 36.sp, 23.sp, (-1.0).sp),
    VoltageType(BigShoulders, SpaceGrotesk, FontWeight.Black, true, 46.sp, 26.sp, 0.sp),
    // rc12 (N-276): from the lettering in the owner's mock-ups.
    ZestType(Rubik, Rubik, FontWeight.Black, true, 44.sp, 24.sp, (-1.0).sp),
    MuranoType(BodoniModa, Newsreader, FontWeight.Normal, false, 42.sp, 26.sp, (-0.8).sp),
    PitlaneType(BarlowCondensed, Barlow, FontWeight.ExtraBold, true, 48.sp, 26.sp, (-0.2).sp),
    ModenaType(DmSerifDisplay, Manrope, FontWeight.Normal, false, 40.sp, 25.sp, (-1.0).sp),
    GalleryType(InstrumentSerif, Jost, FontWeight.Normal, true, 48.sp, 27.sp, (-0.6).sp),
    GroveType(BebasNeue, Figtree, FontWeight.Normal, true, 50.sp, 28.sp, 0.4.sp),
    FizzType(Outfit, Outfit, FontWeight.ExtraBold, false, 40.sp, 24.sp, (-1.6).sp);

    /** The full type set for this theme; Classic is PRISM's Geist set, unchanged. */
    fun typography(): PrismTypography {
        val classic = PrismTypography.default()
        if (this == Classic || display == null || text == null) return classic
        val base = TextStyle(fontFamily = text, fontSize = 15.sp, lineHeight = 21.sp)
        val face = TextStyle(fontFamily = display, fontWeight = weight)
        return PrismTypography(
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
data class PrismLook(
    val key: String,
    val name: String,
    val mood: String,
    val palette: PrismPalette,
    val type: ThemeType = ThemeType.Classic,
    val surface: SurfaceKind = SurfaceKind.Classic,
    val motion: MotionKind = MotionKind.Classic,
    val icons: IconKind = IconKind.Prism,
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

object PrismLooks {
    val Light = PrismLook("light", "Light", "Warm paper, white cards, ink", LightPalette,
        swatches = listOf("Paper" to LightPalette.background, "Ink" to LightPalette.ink, "White" to LightPalette.surface))
    val Dark = PrismLook("dark", "Dark", "Near black, charcoal cards, white", DarkPalette,
        swatches = listOf("Near black" to DarkPalette.background, "White" to DarkPalette.ink, "Charcoal" to DarkPalette.surface))

    val Crema = PrismLook(
        key = "crema", name = "Crema", mood = "Butter, espresso and cobalt", surface = SurfaceKind.Flat,
        motion = MotionKind.Playful, icons = IconKind.Fill, bar = BarKind.Meniscus, type = ThemeType.CremaType,
        palette = PrismPalette(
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

    val Linen = PrismLook(
        key = "linen", name = "Linen", mood = "Warm cream, charcoal, one blue line", surface = SurfaceKind.Glass,
        motion = MotionKind.Calm, icons = IconKind.Light, bar = BarKind.Meniscus, type = ThemeType.LinenType,
        palette = PrismPalette(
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

    val Matcha = PrismLook(
        key = "matcha", name = "Matcha", mood = "Cream, forest and a pink fizz", surface = SurfaceKind.Glass,
        motion = MotionKind.Calm, icons = IconKind.Regular, bar = BarKind.Meniscus, type = ThemeType.MatchaType,
        palette = PrismPalette(
            dark = false,
            background = Color(0xFFF4EAD5), surface = Color(0xFFFBF7EF), well = Color(0xFFE9E8E0), line = Color(0xFFDEDFD6),
            ink = Color(0xFF1E3B2F), secondary = Color(0xFF455A4D), muted = Color(0xFF627364), faint = Color(0xFF899282),
            accent = Color(0xFFFF3EA5), onAccent = Color(0xFF111111),
            hero = Color(0xFF1E3B2F), heroRaised = Color(0xFF395348), onHero = Color(0xFFFFFFFF),
            success = Color(0xFF01770A), fault = Color(0xFFCD0417), caution = Color(0xFF905A02),
            blue = Color(0xFF1E3B2F), violet = Color(0xFF1E3B2F), green = Color(0xFF0F5130), orange = Color(0xFFBD3C63), rose = Color(0xFFFF3EA5),
            title = Color(0xFF1E3B2F),
        ),
        swatches = listOf("Butter cream" to Color(0xFFF4EAD5), "Forest green" to Color(0xFF1E3B2F), "Hot pink" to Color(0xFFFF3EA5)),
    )

    val Kiln = PrismLook(
        key = "kiln", name = "Kiln", mood = "Clay, bone and an acid spark", surface = SurfaceKind.Flat,
        motion = MotionKind.Playful, icons = IconKind.Bold, bar = BarKind.Meniscus, type = ThemeType.KilnType,
        palette = PrismPalette(
            dark = true,
            background = Color(0xFFC15334), surface = Color(0xFFA8482D), well = Color(0xFFAF583E), line = Color(0xFFB46249),
            ink = Color(0xFFF2E8DC), secondary = Color(0xFFEFDFD2), muted = Color(0xFFEBD3C4), faint = Color(0xFFE3BBAA),
            accent = Color(0xFFB6FF2E), onAccent = Color(0xFF111111),
            hero = Color(0xFFF2E8DC), heroRaised = Color(0xFFD7CEC4), onHero = Color(0xFF111111),
            success = Color(0xFF75FF79), fault = Color(0xFFFFE600), caution = Color(0xFFFFE35A),
            blue = Color(0xFFB6FF2E), violet = Color(0xFFF2E8DC), green = Color(0xFFB6FF2E), orange = Color(0xFFD3F93A), rose = Color(0xFFB6FF2E),
            title = Color(0xFFF2E8DC),
        ),
        swatches = listOf("Clay red" to Color(0xFFC15334), "Bone white" to Color(0xFFF2E8DC), "Acid green" to Color(0xFFB6FF2E)),
    )

    val Voltage = PrismLook(
        key = "voltage", name = "Voltage", mood = "Cobalt, snow and acid lime", surface = SurfaceKind.Flat,
        motion = MotionKind.Playful, icons = IconKind.Fill, bar = BarKind.Meniscus, type = ThemeType.VoltageType,
        palette = PrismPalette(
            dark = true,
            background = Color(0xFF2A3BF5), surface = Color(0xFF2533D5), well = Color(0xFF3A46D8), line = Color(0xFF4652D9),
            ink = Color(0xFFF6F4EE), secondary = Color(0xFFDEDEEF), muted = Color(0xFFC5C8F0), faint = Color(0xFFA4AAF1),
            accent = Color(0xFFD6FF3D), onAccent = Color(0xFF2A3BF5),
            hero = Color(0xFFF6F4EE), heroRaised = Color(0xFFDBD9D3), onHero = Color(0xFF111111),
            success = Color(0xFF06E91E), fault = Color(0xFFFFD84D), caution = Color(0xFFFEBE06),
            blue = Color(0xFFD6FF3D), violet = Color(0xFFF6F4EE), green = Color(0xFFB6FF2E), orange = Color(0xFFE6F943), rose = Color(0xFFD6FF3D),
            title = Color(0xFFF6F4EE),
        ),
        swatches = listOf("Cobalt blue" to Color(0xFF2A3BF5), "Snow white" to Color(0xFFF6F4EE), "Acid lime" to Color(0xFFD6FF3D)),
    )

    /*
     * rc12 (owner: "remove these theme's: Afterhours, polar, signal, sorbet … add the theme added as screenshots"; N-276):
     * seven themes from the owner's palette shots, each with the exact three colours (page, text, accent) and the rest
     * of the palette worked out to read: text on cards 4.5:1 or better, button words 4.5:1, titles 3:1, status colours
     * as Beta67Test asks. The four removed ones are in removed_features/themes-rc11/.
     */
    val Zest = PrismLook(
        key = "zest", name = "Zest", mood = "Lemon, charcoal and electric lavender", surface = SurfaceKind.Flat,
        motion = MotionKind.Playful, icons = IconKind.Fill, bar = BarKind.Meniscus, type = ThemeType.ZestType,
        palette = PrismPalette(
            dark = false,
            background = Color(0xFFFCDA25), surface = Color(0xFFFFF6D8), well = Color(0xFFF7E7A0), line = Color(0xFFEAD58A),
            ink = Color(0xFF2A272C), secondary = Color(0xFF575250), muted = Color(0xFF726D66), faint = Color(0xFF817C73),
            accent = Color(0xFF954BF6), onAccent = Color(0xFFFFFFFF),
            hero = Color(0xFF2A272C), heroRaised = Color(0xFF423E45), onHero = Color(0xFFFFF6D8),
            success = Color(0xFF0B6B2C), fault = Color(0xFFB3122E), caution = Color(0xFF7A4A00),
            blue = Color(0xFF6B2BD0), violet = Color(0xFF954BF6), green = Color(0xFF0B6B2C), orange = Color(0xFFC2410C), rose = Color(0xFF954BF6),
            title = Color(0xFF2A272C),
        ),
        swatches = listOf("Lemon yellow" to Color(0xFFFCDA25), "Charcoal" to Color(0xFF2A272C), "Electric lavender" to Color(0xFF954BF6)),
    )

    val Murano = PrismLook(
        key = "murano", name = "Murano", mood = "Rose marble, oxblood and jade glass", surface = SurfaceKind.Glass,
        motion = MotionKind.Calm, icons = IconKind.Light, bar = BarKind.Meniscus, type = ThemeType.MuranoType,
        palette = PrismPalette(
            dark = false,
            background = Color(0xFFDCA997), surface = Color(0xFFF2DCD2), well = Color(0xFFE6C4B6), line = Color(0xFFD9B1A2),
            ink = Color(0xFF5C1310), secondary = Color(0xFF69211C), muted = Color(0xFF72312D), faint = Color(0xFF894F4A),
            accent = Color(0xFF23B781), onAccent = Color(0xFF3A0C0A),
            hero = Color(0xFF5C1310), heroRaised = Color(0xFF74261F), onHero = Color(0xFFF7E8E1),
            success = Color(0xFF0A4A2B), fault = Color(0xFF8A0057), caution = Color(0xFF4F4400),
            blue = Color(0xFF0E6B4A), violet = Color(0xFF5C1310), green = Color(0xFF0A4A2B), orange = Color(0xFF8A3B12), rose = Color(0xFF23B781),
            title = Color(0xFF5C1310),
        ),
        swatches = listOf("Rose marble" to Color(0xFFDCA997), "Oxblood" to Color(0xFF5C1310), "Jade green" to Color(0xFF23B781)),
    )

    val Pitlane = PrismLook(
        key = "pitlane", name = "Pitlane", mood = "Dove grey, carbon and electric violet", surface = SurfaceKind.Flat,
        motion = MotionKind.Crisp, icons = IconKind.Bold, bar = BarKind.Glass, type = ThemeType.PitlaneType,
        palette = PrismPalette(
            dark = false,
            background = Color(0xFFC6C6D2), surface = Color(0xFFE2E2EA), well = Color(0xFFD3D3DE), line = Color(0xFFBDBDCA),
            ink = Color(0xFF121216), secondary = Color(0xFF48484D), muted = Color(0xFF636369), faint = Color(0xFF6B6B71),
            accent = Color(0xFF7C23EB), onAccent = Color(0xFFFFFFFF),
            hero = Color(0xFF121216), heroRaised = Color(0xFF2A2A31), onHero = Color(0xFFFFFFFF),
            success = Color(0xFF0B5E22), fault = Color(0xFFB00D25), caution = Color(0xFF6B4300),
            blue = Color(0xFF7C23EB), violet = Color(0xFF7C23EB), green = Color(0xFF0B5E22), orange = Color(0xFFB0410E), rose = Color(0xFF7C23EB),
            title = Color(0xFF7C23EB),
        ),
        swatches = listOf("Dove grey" to Color(0xFFC6C6D2), "Carbon black" to Color(0xFF121216), "Electric violet" to Color(0xFF7C23EB)),
    )

    val Gallery = PrismLook(
        key = "gallery", name = "Gallery", mood = "Raw linen, bottle green and crimson", surface = SurfaceKind.Flat,
        motion = MotionKind.Calm, icons = IconKind.Light, bar = BarKind.Glass, type = ThemeType.GalleryType,
        palette = PrismPalette(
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

    val Modena = PrismLook(
        key = "modena", name = "Modena", mood = "Dark brick, bone and Miami blue", surface = SurfaceKind.Glass,
        motion = MotionKind.Calm, icons = IconKind.Regular, bar = BarKind.Meniscus, type = ThemeType.ModenaType,
        palette = PrismPalette(
            dark = true,
            background = Color(0xFF2F110B), surface = Color(0xFF4A2319), well = Color(0xFF5B3127), line = Color(0xFF6A3D32),
            ink = Color(0xFFF2E7D4), secondary = Color(0xFFCAB8A7), muted = Color(0xFFAA9384), faint = Color(0xFF8F7366),
            accent = Color(0xFF20B2D4), onAccent = Color(0xFF2F110B),
            hero = Color(0xFFF2E7D4), heroRaised = Color(0xFFDCCFBA), onHero = Color(0xFF2F110B),
            success = Color(0xFF5BE38A), fault = Color(0xFFFF8A7A), caution = Color(0xFFF7C948),
            blue = Color(0xFF20B2D4), violet = Color(0xFFF2E7D4), green = Color(0xFF5BE38A), orange = Color(0xFFF49A4E), rose = Color(0xFF20B2D4),
            title = Color(0xFF20B2D4),
        ),
        swatches = listOf("Dark brick" to Color(0xFF2F110B), "Bone white" to Color(0xFFF2E7D4), "Miami blue" to Color(0xFF20B2D4)),
    )

    val Grove = PrismLook(
        key = "grove", name = "Grove", mood = "Forest, stone cream and electric orange", surface = SurfaceKind.Flat,
        motion = MotionKind.Playful, icons = IconKind.Regular, bar = BarKind.Meniscus, type = ThemeType.GroveType,
        palette = PrismPalette(
            dark = true,
            background = Color(0xFF0B4A35), surface = Color(0xFF083D2C), well = Color(0xFF0F4E39), line = Color(0xFF1A5A45),
            ink = Color(0xFFEFE7D6), secondary = Color(0xFFC3C7B6), muted = Color(0xFF93A392), faint = Color(0xFF7B9281),
            accent = Color(0xFFFF5A10), onAccent = Color(0xFF140A04),
            hero = Color(0xFFEFE7D6), heroRaised = Color(0xFFD8D0BF), onHero = Color(0xFF0B4A35),
            success = Color(0xFF7DF0A8), fault = Color(0xFFFF8A80), caution = Color(0xFFFFD66B),
            blue = Color(0xFFFF5A10), violet = Color(0xFFEFE7D6), green = Color(0xFF7DF0A8), orange = Color(0xFFFF8A4C), rose = Color(0xFFFF5A10),
            title = Color(0xFFEFE7D6),
        ),
        swatches = listOf("Forest green" to Color(0xFF0B4A35), "Stone cream" to Color(0xFFEFE7D6), "Electric orange" to Color(0xFFFF5A10)),
    )

    val Fizz = PrismLook(
        key = "fizz", name = "Fizz", mood = "Tangerine, white and acid lime", surface = SurfaceKind.Flat,
        motion = MotionKind.Electric, icons = IconKind.Duotone, bar = BarKind.Meniscus, type = ThemeType.FizzType,
        palette = PrismPalette(
            dark = true,
            background = Color(0xFFEE5001), surface = Color(0xFFA23600), well = Color(0xFFB23D03), line = Color(0xFFC44606),
            ink = Color(0xFFFCFFFF), secondary = Color(0xFFFDF4EE), muted = Color(0xFFF2E4DA), faint = Color(0xFFE2CFC4),
            accent = Color(0xFFC8FD03), onAccent = Color(0xFF161616),
            hero = Color(0xFF161616), heroRaised = Color(0xFF2A2A2A), onHero = Color(0xFFFCFFFF),
            success = Color(0xFFA6FFD0), fault = Color(0xFFFFF06A), caution = Color(0xFFFFE7C4),
            blue = Color(0xFFC8FD03), violet = Color(0xFFFCFFFF), green = Color(0xFFA6FFD0), orange = Color(0xFFFFB27A), rose = Color(0xFFC8FD03),
            title = Color(0xFFFCFFFF),
        ),
        swatches = listOf("Tangerine orange" to Color(0xFFEE5001), "White" to Color(0xFFFCFFFF), "Acid lime" to Color(0xFFC8FD03)),
    )

    /** Every theme, light ones first. */
    val all: List<PrismLook> = listOf(Light, Crema, Linen, Matcha, Zest, Murano, Pitlane, Gallery, Dark, Kiln, Voltage, Modena, Grove, Fizz)
    val light: List<PrismLook> get() = all.filter { !it.dark }
    val dark: List<PrismLook> get() = all.filter { it.dark }

    fun of(key: String?): PrismLook = all.firstOrNull { it.key == key } ?: if (retired[key] == "dark") Dark else Light

    /**
     * rc12: themes removed (removed_features/themes-rc11/), and what a phone that had one shows instead: Sorbet's light
     * page becomes Light, the three dark ones Dark.
     */
    val retired: Map<String, String> = mapOf("sorbet" to "light", "polar" to "dark", "afterhours" to "dark", "signal" to "dark")

    /** A saved theme [key] that still exists, or what replaces a removed one ([retired]), else [fallback]. */
    fun kept(key: String, fallback: String): String = if (all.any { it.key == key }) key else retired[key] ?: fallback
}

val LocalLook = staticCompositionLocalOf { PrismLooks.Light }
