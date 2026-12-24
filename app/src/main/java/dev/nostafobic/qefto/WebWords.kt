package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.Lang
import dev.nostafobic.qefto.design.QeftoLang
import org.json.JSONArray
import org.json.JSONObject

/**
 * 2.1.1 (N-393): the pages a browser opens on the hub speak this phone's language, as they wear its theme ([WebThemes]). The
 * phone writes the words of the page itself as it sends it ([page]), so nothing changes in front of the reader; what the
 * pages' scripts say comes with it (assets/hub/lang.js), in place of the empty words.js ([script]). What the hub answers stays
 * English on the way: a Qefto phone and a page each tell it in their own language.
 */
internal object WebWords {
    /** Which language a page was sent in, for its ETag: another language is another page. */
    val tag get() = QeftoLang.current.tag

    /** [html] in the phone's language: its texts, and what's read out or shown in an empty field. */
    fun page(html: String): String {
        if (QeftoLang.current == Lang.English) return html
        // Not the drawings, the keys of a keyboard, the scripts, or notes to whoever reads the source.
        return SKIP.split(html).let { parts ->
            val kept = SKIP.findAll(html).map { it.value }.toList()
            parts.mapIndexed { i, part -> words(part) + kept.getOrElse(i) { "" } }.joinToString("")
        }.replaceFirst("<html lang=\"en\"", "<html lang=\"${QeftoLang.current.tag}\"")
    }

    private fun words(html: String) = ATTRIBUTE.replace(TEXT.replace(html) { m ->
        val said = m.value.trim()
        val own = QeftoLang.lines[plain(said)] ?: return@replace m.value
        m.value.replace(said, safe(own))
    }) { m -> QeftoLang.lines[plain(m.groupValues[2])]?.let { "${m.groupValues[1]}=\"${safe(it)}\"" } ?: m.value }

    private fun plain(html: String) = html.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&")
    private fun safe(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    /** What the scripts say and the hub answers, one English text a line, [KEPT] after one with parts of the hub's (written by tools/lang.py). */
    const val KEYS = "words.txt"

    /** words.js: the lines of [keys] ([KEYS]). */
    fun script(keys: String): String {
        val lines = JSONObject(); val kept = JSONArray()
        if (QeftoLang.current != Lang.English) keys.lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }.forEach { key ->
            val text = key.removeSuffix(KEPT).replace("\\n", "\n")
            val own = QeftoLang.lines[text] ?: return@forEach
            lines.put(text, own)
            if (key.endsWith(KEPT)) kept.put(text)
        }
        // As it stands in a script, "</" can't end it early.
        return "export const words = " + JSONObject().put("lang", QeftoLang.current.tag).put("lines", lines).put("kept", kept).toString().replace("</", "<\\/") + ";\n"
    }

    /**
     * Added to the phone's stylesheet: the pages' fonts have no Bangla letters, so those come from the app's own, joined to each
     * family. A browser takes letters only from the faces that fit the weight best, so each has the very weights its family has.
     */
    fun css(look: dev.nostafobic.qefto.design.QeftoLook): String {
        if (QeftoLang.current != Lang.Bangla) return ""
        val name = if (look.dark) "Night" else "Day"
        val (display, text) = WebThemes.faces[look.type]?.takeIf { look.themed } ?: (emptyList<WebThemes.Face>() to emptyList())
        val families = listOf("Host Grotesk" to listOf("300 449" to 400, "450 549" to 500, "550 749" to 600, "750 800" to 800),
            "QEFTO $name Text" to text.map { "${it.weight}" to it.weight }, "QEFTO $name Display" to display.map { "${it.weight}" to it.weight })
        return families.joinToString("") { (family, weights) ->
            weights.distinct().joinToString("") { (weight, near) ->
                val file = "anek_bangla_" + when { near >= 800 -> 800; near >= 600 -> 600; near >= 500 -> 500; else -> 400 }
                "@font-face{font-family:\"$family\";src:url(\"/font/$file.ttf\") format(\"truetype\");font-weight:$weight;font-display:swap;unicode-range:$LETTERS}\n"
            }
        } + SPACING
    }

    /** The app's Bangla font, by weight: served at /font/ beside the themes' own. */
    val fonts = mapOf("anek_bangla_400" to R.font.anek_bangla_400, "anek_bangla_500" to R.font.anek_bangla_500,
        "anek_bangla_600" to R.font.anek_bangla_600, "anek_bangla_800" to R.font.anek_bangla_800)
    private const val LETTERS = "U+0951-0952,U+0964-0965,U+0980-09FF,U+200C-200D,U+25CC"
    /** Bangla letters hang from one line: drawn apart or closer, it breaks. Its marks stand above and below: lines need the room. */
    private const val SPACING = ":lang(bn) :not(.identity strong):not(.wordmark):not(input):not(code){letter-spacing:normal!important}\n"

    private const val KEPT = "\tkept"
    private val SKIP = Regex("<svg.*?</svg>|<kbd>.*?</kbd>|<!--.*?-->|<script.*?</script>", RegexOption.DOT_MATCHES_ALL)
    private val TEXT = Regex("(?<=>)[^<>]*[A-Za-z][^<>]*(?=<)")
    private val ATTRIBUTE = Regex("\\b(aria-label|placeholder|title|alt)=\"([^\"]*[A-Za-z][^\"]*)\"")
}
