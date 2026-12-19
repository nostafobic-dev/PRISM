package dev.nostafobic.qefto

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import dev.nostafobic.qefto.design.QeftoLook
import dev.nostafobic.qefto.design.SurfaceKind
import dev.nostafobic.qefto.design.ThemeType
import dev.nostafobic.qefto.design.Textures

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

    // Each theme's display face, as in the app (Looks.kt): rc12 (N-276), rc19 (N-287), rc30 (N-303), 2.0.1 part 5b (N-322).
    private val archivoBlack = listOf(f("theme_archivo_black_400", R.font.theme_archivo_black_400, 400))
    private val rubik = listOf(f("theme_rubik_900", R.font.theme_rubik_900, 900))
    private val barlowCondensed = listOf(f("theme_barlow_condensed_800", R.font.theme_barlow_condensed_800, 800))
    private val quicksand = listOf(f("theme_quicksand_700", R.font.theme_quicksand_700, 700))
    private val syne = listOf(f("theme_syne_700", R.font.theme_syne_700, 700))
    private val overpass = listOf(f("theme_overpass_800", R.font.theme_overpass_800, 800))
    private val bricolage = listOf(f("theme_bricolage_grotesque_800", R.font.theme_bricolage_grotesque_800, 800))
    private val jakarta = listOf(f("theme_plus_jakarta_sans_800", R.font.theme_plus_jakarta_sans_800, 800))
    private val outfitBold = listOf(f("theme_outfit_700", R.font.theme_outfit_700, 700))
    private val sora = listOf(f("theme_sora_600", R.font.theme_sora_600, 600))
    private val spaceGrotesk = listOf(f("theme_space_grotesk_700", R.font.theme_space_grotesk_700, 700))
    private val unbounded = listOf(f("theme_unbounded_600", R.font.theme_unbounded_600, 600))
    private val lexend = listOf(f("theme_lexend_700", R.font.theme_lexend_700, 700))
    private val epilogue = listOf(f("theme_epilogue_800", R.font.theme_epilogue_800, 800))
    // 2.1.0 part 4 (N9, N-331): Host Grotesk, the one text face of every theme (Type.kt).
    private val hostGrotesk = listOf(f("theme_host_grotesk_400", R.font.theme_host_grotesk_400, 400),
        f("theme_host_grotesk_500", R.font.theme_host_grotesk_500, 500), f("theme_host_grotesk_600", R.font.theme_host_grotesk_600, 600))

    /** Each theme's display face (page titles) and text face (everything else: Host Grotesk), as in the app (Looks.kt). */
    val faces: Map<ThemeType, Pair<List<Face>, List<Face>>> = mapOf(
        ThemeType.CremaType to (archivoBlack to hostGrotesk),
        ThemeType.LinenType to (bricolage to hostGrotesk),
        ThemeType.MatchaType to (outfitBold to hostGrotesk),
        ThemeType.ZestType to (rubik to hostGrotesk),
        ThemeType.MuranoType to (sora to hostGrotesk),
        ThemeType.PitlaneType to (barlowCondensed to hostGrotesk),
        ThemeType.GalleryType to (spaceGrotesk to hostGrotesk),
        ThemeType.ObsidianType to (unbounded to hostGrotesk),
        ThemeType.VelvetType to (jakarta to hostGrotesk),
        ThemeType.TideType to (quicksand to hostGrotesk),
        ThemeType.AuroraType to (syne to hostGrotesk),
        ThemeType.IndigoType to (lexend to hostGrotesk),
        ThemeType.CognacType to (epilogue to hostGrotesk),
        ThemeType.SlateType to (overpass to hostGrotesk),
    )

    /** The font files the pages may ask for, by name; nothing else is served from /font/. */
    val fonts: Map<String, Int> = faces.values.flatMap { it.first + it.second }.associate { it.name to it.res }

    /**
     * The stylesheet for the theme the phone shows now ([look]). [rules] are assets/hub/themed.css. Empty for the plain
     * Light and Dark (the pages' own look, which follows the browser's mode). beta94: one theme, whatever the browser's
     * mode (it was the day theme in light mode and the night theme in dark mode), so the pages look like the app.
     */
    fun css(look: QeftoLook, rules: String): String = buildString {
        if (!look.themed) { append(plainTextures()); return@buildString }
        val name = if (look.dark) "Night" else "Day"
        val (display, text) = faces[look.type] ?: return@buildString
        append("/* QEFTO: the theme this phone shows, for the hub's pages (beta94). */\n")
        display.forEach { fontFace("QEFTO $name Display", it) }
        text.forEach { fontFace("QEFTO $name Text", it) }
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

    /**
     * rc18: plain Light and Dark keep their pages (which follow the browser's mode), with the matching texture. 2.1.0
     * part 2 (N3): Dark has none, so only the browser's light mode gets Light's.
     */
    private fun plainTextures(): String =
        "/* QEFTO: Light's texture, in the browser's light mode (rc18; none at night since 2.1.0). */\n" +
            "@media (prefers-color-scheme: light){:root{${texture("light").removePrefix(";")}}}\n" + TEXTURE_LAYER

    /** The layer theme.js adds: fixed under the page's glows and content, the tile repeating from the top left. */
    private const val TEXTURE_LAYER = ".qefto-texture{position:fixed;inset:0;z-index:-2;pointer-events:none;" +
        "background:var(--texture,none) 0 0/var(--texture-size,auto) repeat}\n"

    private fun StringBuilder.fontFace(family: String, face: Face) {
        append("@font-face{font-family:\"").append(family).append("\";src:url(\"/font/").append(face.name).append(".ttf\") format(\"truetype\");")
            .append("font-weight:").append(face.weight).append(";font-style:").append(if (face.italic) "italic" else "normal").append(";font-display:swap}\n")
    }

    /** The theme's colours, surfaces and type as the variables themed.css reads. */
    internal fun vars(look: QeftoLook, name: String): String {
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
            "--font-display" to "\"QEFTO $name Display\"", "--font-text" to "\"QEFTO $name Text\"",
            "--display-weight" to type.weight.weight.toString(),
            "--tracking" to "%.3fem".format(java.util.Locale.ROOT, type.tracking.value / type.large.value),
        ).joinToString(";") { (k, v) -> "$k:$v" }
    }

    private fun hex(c: Color) = "#%06x".format(c.toArgb() and 0xFFFFFF)
    private fun rgba(c: Color, alpha: Float) = "rgba(%d,%d,%d,%.2f)".format(java.util.Locale.ROOT,
        (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt(), alpha)
}
