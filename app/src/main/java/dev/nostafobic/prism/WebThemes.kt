package dev.nostafobic.prism

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import dev.nostafobic.prism.design.PrismLook
import dev.nostafobic.prism.design.SurfaceKind
import dev.nostafobic.prism.design.ThemeType
import dev.nostafobic.prism.design.Textures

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

    private val archivo = listOf(f("theme_archivo_400", R.font.theme_archivo_400, 400), f("theme_archivo_600", R.font.theme_archivo_600, 600),
        f("theme_archivo_700", R.font.theme_archivo_700, 700))
    private val archivoBlack = listOf(f("theme_archivo_black_400", R.font.theme_archivo_black_400, 400))
    private val instrumentSerif = listOf(f("theme_instrument_serif_400", R.font.theme_instrument_serif_400, 400),
        f("theme_instrument_serif_400_italic", R.font.theme_instrument_serif_400_italic, 400, true))
    private val fraunces = listOf(f("theme_fraunces_600", R.font.theme_fraunces_600, 600), f("theme_fraunces_700", R.font.theme_fraunces_700, 700))
    private val dmSans = listOf(f("theme_dm_sans_400", R.font.theme_dm_sans_400, 400), f("theme_dm_sans_600", R.font.theme_dm_sans_600, 600),
        f("theme_dm_sans_700", R.font.theme_dm_sans_700, 700))
    // rc12 (N-276): the seven new themes' faces.
    private val rubik = listOf(f("theme_rubik_400", R.font.theme_rubik_400, 400), f("theme_rubik_600", R.font.theme_rubik_600, 600), f("theme_rubik_700", R.font.theme_rubik_700, 700), f("theme_rubik_900", R.font.theme_rubik_900, 900))
    private val bodoni = listOf(f("theme_bodoni_moda_400", R.font.theme_bodoni_moda_400, 400))
    private val newsreader = listOf(f("theme_newsreader_400", R.font.theme_newsreader_400, 400), f("theme_newsreader_600", R.font.theme_newsreader_600, 600), f("theme_newsreader_700", R.font.theme_newsreader_700, 700))
    private val barlowCondensed = listOf(f("theme_barlow_condensed_800", R.font.theme_barlow_condensed_800, 800))
    private val barlow = listOf(f("theme_barlow_400", R.font.theme_barlow_400, 400), f("theme_barlow_600", R.font.theme_barlow_600, 600), f("theme_barlow_700", R.font.theme_barlow_700, 700))
    private val jost = listOf(f("theme_jost_400", R.font.theme_jost_400, 400), f("theme_jost_600", R.font.theme_jost_600, 600), f("theme_jost_700", R.font.theme_jost_700, 700))

    // rc19 (N-287): the seven night themes' faces.
    private val cinzel = listOf(f("theme_cinzel_600", R.font.theme_cinzel_600, 600))
    private val hanken = listOf(f("theme_hanken_grotesk_400", R.font.theme_hanken_grotesk_400, 400), f("theme_hanken_grotesk_600", R.font.theme_hanken_grotesk_600, 600), f("theme_hanken_grotesk_700", R.font.theme_hanken_grotesk_700, 700))
    private val quicksand = listOf(f("theme_quicksand_700", R.font.theme_quicksand_700, 700))
    private val nunitoSans = listOf(f("theme_nunito_sans_400", R.font.theme_nunito_sans_400, 400), f("theme_nunito_sans_600", R.font.theme_nunito_sans_600, 600), f("theme_nunito_sans_700", R.font.theme_nunito_sans_700, 700))
    private val syne = listOf(f("theme_syne_700", R.font.theme_syne_700, 700))
    private val inter = listOf(f("theme_inter_400", R.font.theme_inter_400, 400), f("theme_inter_600", R.font.theme_inter_600, 600), f("theme_inter_700", R.font.theme_inter_700, 700))
    private val zillaSlab = listOf(f("theme_zilla_slab_700", R.font.theme_zilla_slab_700, 700))
    private val workSans = listOf(f("theme_work_sans_400", R.font.theme_work_sans_400, 400), f("theme_work_sans_600", R.font.theme_work_sans_600, 600), f("theme_work_sans_700", R.font.theme_work_sans_700, 700))
    private val youngSerif = listOf(f("theme_young_serif_400", R.font.theme_young_serif_400, 400))
    private val karla = listOf(f("theme_karla_400", R.font.theme_karla_400, 400), f("theme_karla_600", R.font.theme_karla_600, 600), f("theme_karla_700", R.font.theme_karla_700, 700))
    private val overpass = listOf(f("theme_overpass_800", R.font.theme_overpass_800, 800))
    private val publicSans = listOf(f("theme_public_sans_400", R.font.theme_public_sans_400, 400), f("theme_public_sans_600", R.font.theme_public_sans_600, 600), f("theme_public_sans_700", R.font.theme_public_sans_700, 700))

    // rc30 (N-303): Linen's and Velvet's bold, modern faces.
    private val bricolage = listOf(f("theme_bricolage_grotesque_800", R.font.theme_bricolage_grotesque_800, 800))
    private val manrope = listOf(f("theme_manrope_400", R.font.theme_manrope_400, 400), f("theme_manrope_600", R.font.theme_manrope_600, 600), f("theme_manrope_700", R.font.theme_manrope_700, 700))
    private val jakarta = listOf(f("theme_plus_jakarta_sans_800", R.font.theme_plus_jakarta_sans_800, 800))
    private val figtree = listOf(f("theme_figtree_400", R.font.theme_figtree_400, 400), f("theme_figtree_600", R.font.theme_figtree_600, 600), f("theme_figtree_700", R.font.theme_figtree_700, 700))

    /** Each theme's display face (page titles) and text face (everything else), as in the app (Looks.kt). */
    val faces: Map<ThemeType, Pair<List<Face>, List<Face>>> = mapOf(
        ThemeType.CremaType to (archivoBlack to archivo),
        ThemeType.LinenType to (bricolage to manrope),
        ThemeType.MatchaType to (fraunces to dmSans),
        ThemeType.ZestType to (rubik to rubik),
        ThemeType.MuranoType to (bodoni to newsreader),
        ThemeType.PitlaneType to (barlowCondensed to barlow),
        ThemeType.GalleryType to (instrumentSerif to jost),
        ThemeType.ObsidianType to (cinzel to hanken),
        ThemeType.VelvetType to (jakarta to figtree),
        ThemeType.TideType to (quicksand to nunitoSans),
        ThemeType.AuroraType to (syne to inter),
        ThemeType.IndigoType to (zillaSlab to workSans),
        ThemeType.CognacType to (youngSerif to karla),
        ThemeType.SlateType to (overpass to publicSans),
    )

    /** The font files the pages may ask for, by name; nothing else is served from /font/. */
    val fonts: Map<String, Int> = faces.values.flatMap { it.first + it.second }.associate { it.name to it.res }

    /**
     * The stylesheet for the theme the phone shows now ([look]). [rules] are assets/hub/themed.css. Empty for the plain
     * Light and Dark (the pages' own look, which follows the browser's mode). beta94: one theme, whatever the browser's
     * mode (it was the day theme in light mode and the night theme in dark mode), so the pages look like the app.
     */
    fun css(look: PrismLook, rules: String): String = buildString {
        if (!look.themed) { append(plainTextures()); return@buildString }
        val name = if (look.dark) "Night" else "Day"
        val (display, text) = faces[look.type] ?: return@buildString
        append("/* PRISM: the theme this phone shows, for the hub's pages (beta94). */\n")
        display.forEach { fontFace("PRISM $name Display", it) }
        text.forEach { fontFace("PRISM $name Text", it) }
        append(":root{").append(vars(look, name)).append(texture(look.key)).append("}\n").append(rules.trim()).append("\n").append(TEXTURE_LAYER)
    }

    /**
     * rc18 (N-286): the theme's texture behind the pages: the theme's page with its texture as the app shows it
     * ([Textures.pageBitmap]), served at /texture/<key>.webp, a tile as wide as in the app (in rem: 1 rem is 16 px at
     * the pages' base size). theme.js puts the layer in and moves it with scrolling. "" for a theme without one.
     */
    internal fun texture(key: String): String {
        val t = Textures.of(key) ?: return ""
        return ";--texture:url(\"/texture/$key.webp\");--texture-size:${"%.4f".format(java.util.Locale.ROOT, t.tileDp / 16f).trimEnd('0').trimEnd('.')}rem"
    }

    /** rc18: plain Light and Dark keep their pages (which follow the browser's mode), with the matching texture. */
    private fun plainTextures(): String =
        "/* PRISM: Light's and Dark's textures, by the browser's mode (rc18). */\n" +
            "@media (prefers-color-scheme: light){:root{${texture("light").removePrefix(";")}}}\n" +
            "@media (prefers-color-scheme: dark){:root{${texture("dark").removePrefix(";")}}}\n" + TEXTURE_LAYER

    /** The layer theme.js adds: fixed under the page's glows and content, the tile repeating from the top left. */
    private const val TEXTURE_LAYER = ".prism-texture{position:fixed;inset:0;z-index:-2;pointer-events:none;" +
        "background:var(--texture,none) 0 0/var(--texture-size,auto) repeat}\n"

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
