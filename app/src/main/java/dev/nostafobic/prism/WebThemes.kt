package dev.nostafobic.prism

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import dev.nostafobic.prism.design.PrismLook
import dev.nostafobic.prism.design.SurfaceKind
import dev.nostafobic.prism.design.ThemeType

/**
 * beta91 (owner: "redesign/reimagine the webpage for each theme with the colour presets"; chose "Follow the phone"): the
 * hub's web pages in the phone's own themes. The phone serves /theme.css: for its day theme a block that applies when
 * the browser is in light mode, for its night theme one for dark mode, each with that theme's colours and fonts as
 * variables and the shared rules (assets/hub/themed.css) that use them. The theme's font files are served at
 * /font/<name>.ttf. When the phone uses plain Light or Dark, that mode's block is left out and the pages look as before.
 */
internal object WebThemes {
    /** One font file: its name (served at /font/<name>.ttf), resource, weight and style. */
    data class Face(val name: String, val res: Int, val weight: Int, val italic: Boolean = false)

    private fun f(name: String, res: Int, weight: Int, italic: Boolean = false) = Face(name, res, weight, italic)

    private val anton = listOf(f("theme_anton_400", R.font.theme_anton_400, 400))
    private val archivo = listOf(f("theme_archivo_400", R.font.theme_archivo_400, 400), f("theme_archivo_600", R.font.theme_archivo_600, 600),
        f("theme_archivo_700", R.font.theme_archivo_700, 700))
    private val bricolage = listOf(f("theme_bricolage_grotesque_400", R.font.theme_bricolage_grotesque_400, 400),
        f("theme_bricolage_grotesque_600", R.font.theme_bricolage_grotesque_600, 600), f("theme_bricolage_grotesque_800", R.font.theme_bricolage_grotesque_800, 800))
    private val archivoBlack = listOf(f("theme_archivo_black_400", R.font.theme_archivo_black_400, 400))
    private val instrumentSerif = listOf(f("theme_instrument_serif_400", R.font.theme_instrument_serif_400, 400),
        f("theme_instrument_serif_400_italic", R.font.theme_instrument_serif_400_italic, 400, true))
    private val instrumentSans = listOf(f("theme_instrument_sans_400", R.font.theme_instrument_sans_400, 400),
        f("theme_instrument_sans_600", R.font.theme_instrument_sans_600, 600), f("theme_instrument_sans_700", R.font.theme_instrument_sans_700, 700))
    private val fraunces = listOf(f("theme_fraunces_600", R.font.theme_fraunces_600, 600), f("theme_fraunces_700", R.font.theme_fraunces_700, 700))
    private val dmSans = listOf(f("theme_dm_sans_400", R.font.theme_dm_sans_400, 400), f("theme_dm_sans_600", R.font.theme_dm_sans_600, 600),
        f("theme_dm_sans_700", R.font.theme_dm_sans_700, 700))
    private val spaceGrotesk = listOf(f("theme_space_grotesk_400", R.font.theme_space_grotesk_400, 400),
        f("theme_space_grotesk_600", R.font.theme_space_grotesk_600, 600), f("theme_space_grotesk_700", R.font.theme_space_grotesk_700, 700))
    private val manrope = listOf(f("theme_manrope_400", R.font.theme_manrope_400, 400), f("theme_manrope_600", R.font.theme_manrope_600, 600),
        f("theme_manrope_700", R.font.theme_manrope_700, 700))
    private val unbounded = listOf(f("theme_unbounded_600", R.font.theme_unbounded_600, 600), f("theme_unbounded_700", R.font.theme_unbounded_700, 700))
    private val sora = listOf(f("theme_sora_400", R.font.theme_sora_400, 400), f("theme_sora_600", R.font.theme_sora_600, 600),
        f("theme_sora_700", R.font.theme_sora_700, 700))
    private val jakarta = listOf(f("theme_plus_jakarta_sans_400", R.font.theme_plus_jakarta_sans_400, 400),
        f("theme_plus_jakarta_sans_600", R.font.theme_plus_jakarta_sans_600, 600), f("theme_plus_jakarta_sans_800", R.font.theme_plus_jakarta_sans_800, 800))
    private val bigShoulders = listOf(f("theme_big_shoulders_display_800", R.font.theme_big_shoulders_display_800, 800),
        f("theme_big_shoulders_display_900", R.font.theme_big_shoulders_display_900, 900))

    /** Each theme's display face (page titles) and text face (everything else), as in the app (Looks.kt). */
    val faces: Map<ThemeType, Pair<List<Face>, List<Face>>> = mapOf(
        ThemeType.KilnType to (anton to archivo),
        ThemeType.SorbetType to (bricolage to bricolage),
        ThemeType.CremaType to (archivoBlack to archivo),
        ThemeType.LinenType to (instrumentSerif to instrumentSans),
        ThemeType.MatchaType to (fraunces to dmSans),
        ThemeType.PolarType to (spaceGrotesk to manrope),
        ThemeType.AfterhoursType to (unbounded to sora),
        ThemeType.SignalType to (jakarta to jakarta),
        ThemeType.VoltageType to (bigShoulders to spaceGrotesk),
    )

    /** The font files the pages may ask for, by name; nothing else is served from /font/. */
    val fonts: Map<String, Int> = faces.values.flatMap { it.first + it.second }.associate { it.name to it.res }

    /**
     * The stylesheet for a phone with [day] and [night] themes. [rules] are assets/hub/themed.css. Empty when both are
     * the plain Light and Dark (the pages' own look).
     */
    fun css(day: PrismLook, night: PrismLook, rules: String): String = buildString {
        val modes = listOf(Triple(day, "light", "Day"), Triple(night, "dark", "Night")).filter { it.first.themed }
        if (modes.isEmpty()) return@buildString
        append("/* PRISM: this phone's themes for the hub's pages (beta91). Day in light mode, night in dark mode. */\n")
        for ((look, mode, name) in modes) {
            val (display, text) = faces[look.type] ?: continue
            display.forEach { fontFace("PRISM $name Display", it) }
            text.forEach { fontFace("PRISM $name Text", it) }
            append("@media (prefers-color-scheme: $mode){\n:root{").append(vars(look, name)).append("}\n").append(rules.trim()).append("\n}\n")
        }
    }

    private fun StringBuilder.fontFace(family: String, face: Face) {
        append("@font-face{font-family:\"").append(family).append("\";src:url(\"/font/").append(face.name).append(".ttf\") format(\"truetype\");")
            .append("font-weight:").append(face.weight).append(";font-style:").append(if (face.italic) "italic" else "normal").append(";font-display:swap}\n")
    }

    /** The theme's colours, surfaces and type as the variables themed.css reads. */
    internal fun vars(look: PrismLook, name: String): String {
        val p = look.palette
        val glass = look.surface == SurfaceKind.Glass
        val type = look.type
        val lit = listOf(p.accent, p.blue, p.violet, p.orange, p.rose).firstOrNull { it.luminance() > 0.2f } ?: Color.White
        return listOf(
            "color-scheme" to if (look.dark) "dark" else "light",
            "--ground" to hex(p.background), "--surface" to hex(p.surface), "--well" to hex(p.well), "--line" to hex(p.line), "--edge" to hex(p.line),
            "--ink" to hex(p.ink), "--muted" to hex(p.muted), "--dim" to hex(p.faint), "--title" to hex(p.title),
            "--accent" to hex(p.accent), "--on-accent" to hex(p.onAccent), "--hero" to hex(p.hero), "--on-hero" to hex(p.onHero),
            "--error" to hex(p.fault), "--error-on-hero" to hex(p.onHero), "--mint" to hex(p.success), "--caution" to hex(p.caution), "--lit" to hex(lit),
            // Glass themes: the page's glow shows through a tinted card; flat ones: solid blocks without shadows.
            "--card" to if (glass) rgba(p.surface, 0.78f) else hex(p.surface),
            "--card-shadow" to if (glass) "0 10px 30px rgba(0,0,0,${if (look.dark) ".32" else ".08"})" else "none",
            "--glass-shine" to "none",
            "--mark-filter" to if (look.dark) "invert(1)" else "none",
            "--font-display" to "\"PRISM $name Display\"", "--font-text" to "\"PRISM $name Text\"",
            "--display-weight" to type.weight.weight.toString(),
            "--caps" to if (type.caps) "uppercase" else "none",
            "--tracking" to "%.3fem".format(java.util.Locale.ROOT, type.tracking.value / type.large.value),
        ).joinToString(";") { (k, v) -> "$k:$v" }
    }

    private fun hex(c: Color) = "#%06x".format(c.toArgb() and 0xFFFFFF)
    private fun rgba(c: Color, alpha: Float) = "rgba(%d,%d,%d,%.2f)".format(java.util.Locale.ROOT,
        (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt(), alpha)
}
