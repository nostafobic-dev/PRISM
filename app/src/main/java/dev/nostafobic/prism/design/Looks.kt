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
 * Light or dark follows the main colour: light pages carry dark text, the rest light text.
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
    /** Solid colour blocks, crisp and bold (Kiln, Sorbet, Crema, Voltage). */
    Flat,
    /** Tinted glass: the backdrop's colour glows through, with a thin light edge (Linen, Matcha, Polar, Afterhours, Signal). */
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
private val Bricolage = family(R.font.theme_bricolage_grotesque_400 to FontWeight.Normal, R.font.theme_bricolage_grotesque_600 to FontWeight.SemiBold,
    R.font.theme_bricolage_grotesque_800 to FontWeight.ExtraBold)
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
private val Unbounded = family(R.font.theme_unbounded_600 to FontWeight.SemiBold, R.font.theme_unbounded_700 to FontWeight.Bold)
private val Sora = family(R.font.theme_sora_400 to FontWeight.Normal, R.font.theme_sora_600 to FontWeight.SemiBold, R.font.theme_sora_700 to FontWeight.Bold)
private val PlusJakarta = family(R.font.theme_plus_jakarta_sans_400 to FontWeight.Normal, R.font.theme_plus_jakarta_sans_600 to FontWeight.SemiBold,
    R.font.theme_plus_jakarta_sans_800 to FontWeight.ExtraBold)
private val BigShoulders = family(R.font.theme_big_shoulders_display_800 to FontWeight.ExtraBold, R.font.theme_big_shoulders_display_900 to FontWeight.Black)

/**
 * A theme's type: a display face for page titles and dialog titles, a text face for everything else. [caps] sets page
 * titles in capitals, as the condensed display faces in the references are ("RUN LOUDER", "STRONG OPINIONS").
 */
enum class ThemeType(val display: FontFamily?, val text: FontFamily?, val weight: FontWeight, val caps: Boolean,
    val large: TextUnit, val title: TextUnit, val tracking: TextUnit) {
    Classic(null, null, FontWeight.Bold, false, 34.sp, 22.sp, (-1.4).sp),
    KilnType(Anton, Archivo, FontWeight.Normal, true, 42.sp, 24.sp, 0.4.sp),
    SorbetType(Bricolage, Bricolage, FontWeight.ExtraBold, true, 36.sp, 22.sp, (-0.8).sp),
    CremaType(ArchivoBlack, Archivo, FontWeight.Normal, true, 32.sp, 21.sp, (-0.8).sp),
    LinenType(InstrumentSerif, InstrumentSans, FontWeight.Normal, false, 40.sp, 26.sp, (-0.6).sp),
    MatchaType(Fraunces, DmSans, FontWeight.Bold, false, 36.sp, 23.sp, (-1.0).sp),
    PolarType(SpaceGrotesk, Manrope, FontWeight.Bold, false, 34.sp, 22.sp, (-1.2).sp),
    AfterhoursType(Unbounded, Sora, FontWeight.Bold, true, 28.sp, 20.sp, (-0.6).sp),
    SignalType(PlusJakarta, PlusJakarta, FontWeight.ExtraBold, false, 34.sp, 22.sp, (-1.4).sp),
    VoltageType(BigShoulders, SpaceGrotesk, FontWeight.Black, true, 46.sp, 26.sp, 0.sp);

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

    val Sorbet = PrismLook(
        key = "sorbet", name = "Sorbet", mood = "Bubblegum, cherry and lemon", surface = SurfaceKind.Flat,
        motion = MotionKind.Playful, icons = IconKind.Duotone, bar = BarKind.Meniscus, type = ThemeType.SorbetType,
        palette = PrismPalette(
            dark = false,
            background = Color(0xFFFB86B6), surface = Color(0xFFFDB9D5), well = Color(0xFFF0ABC6), line = Color(0xFFE8A2BC),
            ink = Color(0xFF5E0716), secondary = Color(0xFF74192C), muted = Color(0xFF872840), faint = Color(0xFFA33F5C),
            accent = Color(0xFFFFF04D), onAccent = Color(0xFFB0122B),
            hero = Color(0xFFB0122B), heroRaised = Color(0xFFB92E44), onHero = Color(0xFFFFFFFF),
            success = Color(0xFF076100), fault = Color(0xFF9E0062), caution = Color(0xFF734A04),
            blue = Color(0xFFB0122B), violet = Color(0xFFB0122B), green = Color(0xFF0F5130), orange = Color(0xFFBDA72E), rose = Color(0xFFFFF04D),
            title = Color(0xFFB0122B),
        ),
        swatches = listOf("Bubblegum pink" to Color(0xFFFB86B6), "Cherry red" to Color(0xFFB0122B), "Lemon yellow" to Color(0xFFFFF04D)),
    )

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

    val Polar = PrismLook(
        key = "polar", name = "Polar", mood = "Midnight navy, ice and coral", surface = SurfaceKind.Glass,
        motion = MotionKind.Crisp, icons = IconKind.Light, bar = BarKind.Meniscus, type = ThemeType.PolarType,
        palette = PrismPalette(
            dark = true,
            background = Color(0xFF060D20), surface = Color(0xFF222A3C), well = Color(0xFF353D50), line = Color(0xFF40495B),
            ink = Color(0xFFDCEBFF), secondary = Color(0xFFB5C3D7), muted = Color(0xFF98A4B8), faint = Color(0xFF717C90),
            accent = Color(0xFFFF5C7A), onAccent = Color(0xFF060D20),
            hero = Color(0xFFDCEBFF), heroRaised = Color(0xFFC2D0E4), onHero = Color(0xFF060D20),
            success = Color(0xFF00E11A), fault = Color(0xFFFF6A3D), caution = Color(0xFFFEB412),
            blue = Color(0xFFFF5C7A), violet = Color(0xFFDCEBFF), green = Color(0xFFB6FF2E), orange = Color(0xFFFF9768), rose = Color(0xFFFF5C7A),
            title = Color(0xFFDCEBFF),
        ),
        swatches = listOf("Midnight navy" to Color(0xFF060D20), "Ice blue" to Color(0xFFDCEBFF), "Hot coral" to Color(0xFFFF5C7A)),
    )

    val Afterhours = PrismLook(
        key = "afterhours", name = "Afterhours", mood = "Ink, lilac and lava", surface = SurfaceKind.Glass,
        motion = MotionKind.Electric, icons = IconKind.Duotone, bar = BarKind.Meniscus, type = ThemeType.AfterhoursType,
        palette = PrismPalette(
            dark = true,
            background = Color(0xFF0A0910), surface = Color(0xFF24212E), well = Color(0xFF383543), line = Color(0xFF45414F),
            ink = Color(0xFFF1ECFF), secondary = Color(0xFFC7C3D4), muted = Color(0xFFA7A3B3), faint = Color(0xFF7E7A88),
            accent = Color(0xFFFF5B1F), onAccent = Color(0xFF0A0910),
            hero = Color(0xFFC9B6FF), heroRaised = Color(0xFFB2A1E2), onHero = Color(0xFF0A0910),
            success = Color(0xFF00D718), fault = Color(0xFFFF4F7B), caution = Color(0xFFFDA70F),
            blue = Color(0xFFFF5B1F), violet = Color(0xFFC9B6FF), green = Color(0xFFB6FF2E), orange = Color(0xFFFF9731), rose = Color(0xFFFF5B1F),
            title = Color(0xFFC9B6FF),
        ),
        swatches = listOf("Ink black" to Color(0xFF0A0910), "Soft lilac" to Color(0xFFC9B6FF), "Lava orange" to Color(0xFFFF5B1F)),
    )

    val Signal = PrismLook(
        key = "signal", name = "Signal", mood = "Midnight, electric blue, sunset", surface = SurfaceKind.Glass,
        motion = MotionKind.Crisp, icons = IconKind.Regular, bar = BarKind.Meniscus, type = ThemeType.SignalType,
        palette = PrismPalette(
            dark = true,
            background = Color(0xFF090A10), surface = Color(0xFF141B2E), well = Color(0xFF2A3142), line = Color(0xFF383E4F),
            ink = Color(0xFFF2F4FA), secondary = Color(0xFFC8CAD0), muted = Color(0xFFA7A9AF), faint = Color(0xFF7E7F85),
            accent = Color(0xFFFF7A1A), onAccent = Color(0xFF090A10),
            hero = Color(0xFF2A62F0), heroRaised = Color(0xFF3F71F1), onHero = Color(0xFFFFFFFF),
            success = Color(0xFF1BCF01), fault = Color(0xFFFF4A5E), caution = Color(0xFFD9B300),
            blue = Color(0xFFFF7A1A), violet = Color(0xFFF2F4FA), green = Color(0xFFB6FF2E), orange = Color(0xFFFFA92E), rose = Color(0xFFFF7A1A),
            title = Color(0xFFF2F4FA),
        ),
        swatches = listOf("Midnight black" to Color(0xFF090A10), "Electric blue" to Color(0xFF2F6BFF), "Sunset orange" to Color(0xFFFF7A1A)),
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

    /** Every theme, light ones first. */
    val all: List<PrismLook> = listOf(Light, Sorbet, Crema, Linen, Matcha, Dark, Kiln, Polar, Afterhours, Signal, Voltage)
    val light: List<PrismLook> get() = all.filter { !it.dark }
    val dark: List<PrismLook> get() = all.filter { it.dark }

    fun of(key: String?): PrismLook = all.firstOrNull { it.key == key } ?: Light
}

val LocalLook = staticCompositionLocalOf { PrismLooks.Light }
