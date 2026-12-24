package dev.nostafobic.qefto.design

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.nostafobic.qefto.R

/*
 * 2.1.1 (the owner: "add multiple language support for qefto, starting with Bangla"; N-387): Qefto's languages.
 *
 * English stays in the code, where each text is written: tr("Share log"). A language is a file of lines, English, a tab,
 * the translation (res/raw/lang_bn.tsv); a text without a line shows in English. LangTest finds a missing or unused one.
 *
 * Only Qefto's own words go through [tr]. A file's, folder's or person's name never does: it is a part ("{}") of a
 * sentence, and a part that is text stays as it is.
 */

/** A language Qefto speaks: its tag, its own name, and that name cut short for the welcome tour's small switch. */
enum class Lang(val tag: String, val own: String, val short: String) {
    English("en", "English", "EN"),
    Bangla("bn", "বাংলা", "বাং");

    companion object {
        fun of(tag: String?): Lang? = entries.firstOrNull { it.tag == tag }

        /** The language of a first start: Bangla on a phone in Bangla (the owner), else English; an update keeps English. */
        fun first(phone: String?, fresh: Boolean): Lang = if (fresh && phone == Bangla.tag) Bangla else English
    }
}

object QeftoLang {
    private class Shown(val lang: Lang, val lines: Map<String, String>, file: String = "") {
        val english by lazy { lines.entries.associate { (en, own) -> own to en } }
        /** The texts with places that are kept in English, as patterns ([told]). */
        val kept by lazy {
            file.lineSequence().filter { !it.startsWith("#") && it.endsWith(KEPT) }.map { it.substringBefore('\t') }.sortedByDescending { it.length }
                .map { text -> Regex(text.split(PLACE).joinToString("(.+?)") { Regex.escape(it) }) to text }.toList()
        }
    }

    /** The last sentences with parts, translated, and what they say in English ([english]). */
    private val filled = object : LinkedHashMap<String, String>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>) = size > 128
    }

    /** Read by every [tr], so a change shows on the whole screen at once. */
    private var shown by mutableStateOf(Shown(Lang.English, emptyMap()))

    val current: Lang get() = shown.lang
    internal val lines: Map<String, String> get() = shown.lines
    internal val kept: List<Pair<Regex, String>> get() = shown.kept

    /** Qefto starts in the language it was last in; a first start picks one ([Lang.first]) and keeps it. */
    fun start(context: Context) {
        val prefs = context.getSharedPreferences("grab", Context.MODE_PRIVATE)
        val lang = Lang.of(prefs.getString("language", null))
            ?: Lang.first(context.resources.configuration.locales[0]?.language, fresh = !prefs.getBoolean("toured", false))
                .also { prefs.edit().putString("language", it.tag).apply() }
        set(context, lang)
    }

    fun set(context: Context, lang: Lang) {
        if (lang == shown.lang) return
        speak(lang, if (lang == Lang.Bangla) context.resources.openRawResource(R.raw.lang_bn).bufferedReader().use { it.readText() } else "")
    }

    /** [lang] with its lines from [file]. */
    internal fun speak(lang: Lang, file: String) { shown = Shown(lang, read(file), file) }

    internal fun filled(own: String, english: String) = synchronized(filled) { filled[own] = english }

    /** What [text], a translation just made, says in English: for what's read out of the words themselves (a toast's glyph). */
    fun english(text: String): String = if (current == Lang.English) text else shown.english[text]
        ?: synchronized(filled) { filled[text] ?: filled.entries.lastOrNull { text.startsWith(it.key) }?.value } ?: text

    /** A language file's lines: English, a tab, the translation ([KEPT] after it, [told]); "#" begins a note, "\n" is a new line. */
    internal fun read(file: String): Map<String, String> = file.lineSequence()
        .filter { !it.startsWith("#") && '\t' in it }
        .associate { it.substringBefore('\t').replace("\\n", "\n") to it.substringAfter('\t').removeSuffix(KEPT).replace("\\n", "\n") }
}

/** Ends a language file's line whose English has places and is kept (msg with parts), so [told] knows it by its words. */
private const val KEPT = "\tkept"

/**
 * [text] in the chosen language. Each "{}" in it is one of [parts], in order; a translation may take them in another
 * order ("{2}"). A number among them is written in the language's digits, unless its place says "{=}" (a port, a code);
 * text stays as it is: a name, or something already written out ([num]).
 */
fun tr(text: String, vararg parts: Any?): String {
    val line = QeftoLang.lines[text]
    if (parts.isEmpty()) return line ?: text
    val english = filled(text, parts) { it.toString() }
    if (line == null) return english
    return filled(line, parts) { if (it is Number) banglaDigits(it.toString()) else it.toString() }.also { QeftoLang.filled(it, english) }
}

private inline fun filled(line: String, parts: Array<out Any?>, crossinline own: (Any?) -> String): String {
    var next = 0
    return PLACE.replace(line) { place ->
        val part = parts.getOrNull(place.groupValues[2].toIntOrNull()?.minus(1) ?: next++)
        if (place.groupValues[1].isEmpty()) own(part) else part.toString()
    }
}

/** For an English word that needs another Bangla one here than elsewhere: [english] as it is, or [own] ("Done", tr("Finished")). */
fun trAs(english: String, own: String): String = if (QeftoLang.current == Lang.English) english else own

/**
 * Marks a text kept in a list or an enum, which is put in the chosen language where it's shown: tr(side.title). One that is
 * saved, thrown or logged stays English too, its [parts] filled in; where it's shown, [told] puts it in the chosen language.
 */
fun msg(text: String, vararg parts: Any?): String = if (parts.isEmpty()) text else filled(text, parts) { it.toString() }

/**
 * A text written in English earlier ([msg]: a download's saved status, an error) in the chosen language, piece by piece where
 * " · " joins several. What Qefto didn't write (a site's own error) stays as it came.
 */
fun told(text: String): String {
    val lines = QeftoLang.lines
    if (lines.isEmpty() || text.isBlank()) return text
    lines[text]?.let { return it }
    if (" · " in text) {
        val pieces = text.split(" · ")
        val own = pieces.map(::told)
        if (own != pieces) return own.joinToString(" · ").also { QeftoLang.filled(it, text) }
    }
    if (AMOUNT.matches(text)) return num(text)
    for ((pattern, english) in QeftoLang.kept) {
        val parts = pattern.matchEntire(text)?.groupValues?.drop(1)?.toTypedArray<Any?>() ?: continue
        // What stands after a colon is an error of its own: "Couldn't open your Qefto Cloud: That code expired."
        if (english.endsWith(": $LAST")) parts[parts.lastIndex] = told(parts.last().toString())
        return filled(lines[english] ?: return text, parts) { it.toString().let { part -> if (AMOUNT.matches(part)) num(part) else part } }
            .also { QeftoLang.filled(it, text) }
    }
    return text
}

/** A number, a time, a size or a speed, as Qefto writes them. */
private val AMOUNT = Regex("[0-9][0-9.,:/ \u202f]*(?:%| ?(?:B|kB|KB|MB|GB|TB)(?:/s)?| ?[AP]M)?")

/** A number already written out ("3.2 GB", "1:23", "14:05"), in the chosen language's digits; its units stay. */
fun num(text: String): String = if (QeftoLang.current == Lang.Bangla) banglaDigits(text).replace("kB", "KB") else text

internal fun banglaDigits(text: String): String =
    if (text.none { it in '0'..'9' }) text else buildString(text.length) { text.forEach { append(if (it in '0'..'9') '০' + (it - '0') else it) } }

/** The digits of a Bangla keyboard as 0-9: for what's typed and read as a number (a phone number, a sign-in code). */
fun latinDigits(text: String): String =
    if (text.none { it in '০'..'৯' }) text else buildString(text.length) { text.forEach { append(if (it in '০'..'৯') '0' + (it - '০') else it) } }

private const val LAST = "{}"
private val PLACE = Regex("\\{(=?)(\\d*)\\}")
