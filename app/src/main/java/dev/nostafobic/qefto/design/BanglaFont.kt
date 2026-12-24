package dev.nostafobic.qefto.design

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font as PlatformFont
import android.graphics.fonts.FontFamily as PlatformFamily
import android.graphics.fonts.FontStyle as PlatformStyle
import androidx.annotation.FontRes
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.ResourceFont
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.sp
import dev.nostafobic.qefto.R
import java.util.concurrent.ConcurrentHashMap

/*
 * 2.1.1 (N-387): Bangla letters come from Anek Bangla (Ek Type, SIL OFL; licenses/ThemeFonts-OFL.txt), behind each theme's
 * own face, which keeps every Latin letter and digit. Cut to Bangla at 400, 500, 600 and 800, its lines as high as Host
 * Grotesk's. Only a text with Bangla letters is drawn this way: English is drawn as it always was.
 */

/** Whether [text] has a Bangla letter or digit. */
fun hasBangla(text: CharSequence): Boolean = text.any { it in 'ঀ'..'৿' }

/** This style for [text]: with Bangla in it, the face with Bangla behind it and no letter spacing (its letters hang from one line). */
fun TextStyle.forText(text: CharSequence): TextStyle =
    if (!hasBangla(text)) this else copy(fontFamily = withBangla(fontFamily), letterSpacing = 0.sp, localeList = BANGLA)

/** [text] marked as Bangla, so TalkBack reads it in a Bangla voice. */
internal fun spokenBangla(text: String): AnnotatedString = AnnotatedString(text, SpanStyle(localeList = BANGLA))

private val BANGLA = LocaleList("bn-BD")
private val families = ConcurrentHashMap<FontFamily, FontFamily>()

/** The phone's own faces (a toast's, a code's) have the phone's own Bangla behind them already. */
private fun withBangla(family: FontFamily?): FontFamily? =
    if (family !is FontListFontFamily) family
    else families.getOrPut(family) { FontFamily(family.fonts.map { if (it is ResourceFont) BanglaFont(it.resId, it.weight) else it }) }

/** The face [res] with Anek Bangla behind it, at the weight nearest its own. */
private class BanglaFont(@param:FontRes val res: Int, override val weight: FontWeight) :
    AndroidFont(FontLoadingStrategy.Blocking, Loader, FontVariation.Settings()) {
    override val style = FontStyle.Normal
    override fun equals(other: Any?) = other is BanglaFont && other.res == res && other.weight == weight
    override fun hashCode() = res * 31 + weight.hashCode()

    private object Loader : TypefaceLoader {
        override fun loadBlocking(context: Context, font: AndroidFont): Typeface? = (font as BanglaFont).load(context)
        override suspend fun awaitLoad(context: Context, font: AndroidFont): Typeface? = loadBlocking(context, font)
    }

    private fun load(context: Context): Typeface? = runCatching {
        val w = weight.weight
        val bangla = when { w >= 700 -> R.font.anek_bangla_800; w >= 600 -> R.font.anek_bangla_600; w >= 500 -> R.font.anek_bangla_500; else -> R.font.anek_bangla_400 }
        fun face(id: Int) = PlatformFamily.Builder(PlatformFont.Builder(context.resources, id).setWeight(w).build()).build()
        Typeface.CustomFallbackBuilder(face(res)).addCustomFallback(face(bangla))
            .setStyle(PlatformStyle(w, PlatformStyle.FONT_SLANT_UPRIGHT)).setSystemFallback("sans-serif").build()
    }.getOrElse { context.resources.getFont(res) }
}
