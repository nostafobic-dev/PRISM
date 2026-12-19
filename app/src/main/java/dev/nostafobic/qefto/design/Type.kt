package dev.nostafobic.qefto.design

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.nostafobic.qefto.R

/**
 * 2.1.0 part 4 (N9, the owner's pick, N-329; N-331): Host Grotesk (Element Type, SIL OFL; licenses/ThemeFonts-OFL.txt),
 * QEFTO's one text face, in every theme, Light and Dark included, where it also sets the page titles (it replaced Geist).
 * Cut from Google Fonts' variable font to Latin and Latin Extended at 400, 500 and 600. Figures are tabular by default
 * and every weight has the same widths, so a word never reflows when its weight changes.
 */
val HostGrotesk = FontFamily(
    Font(R.font.theme_host_grotesk_400, FontWeight.Normal),
    Font(R.font.theme_host_grotesk_500, FontWeight.Medium),
    Font(R.font.theme_host_grotesk_600, FontWeight.SemiBold),
)

/** QEFTO Vector: the custom wordmark typeface. Use for the brand mark only. */
val QeftoVector = FontFamily(Font(R.font.qefto_vector))

@Immutable
data class QeftoTypography(
    val largeTitle: TextStyle,
    val title: TextStyle,
    val headline: TextStyle,
    val body: TextStyle,
    val callout: TextStyle,
    val label: TextStyle,
    val caption: TextStyle,
    val wordmark: TextStyle,
) {
    companion object {
        fun default(): QeftoTypography {
            // 2.1.0 part 4: three weights (unslop: 400 to 600): 400 for reading, 500 for small captions, 600 for titles,
            // headlines and buttons. Geist's titles were 700 at -1.4 sp; Host Grotesk's open shapes want a little more room.
            val base = TextStyle(fontFamily = HostGrotesk, fontSize = 15.sp, lineHeight = 21.sp)
            return QeftoTypography(
                largeTitle = base.copy(fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1.0).sp),
                title = base.copy(fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp),
                headline = base.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold),
                body = base,
                callout = base.copy(fontSize = 13.sp, lineHeight = 18.sp),
                label = base.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold),
                caption = base.copy(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp),
                wordmark = TextStyle(fontFamily = QeftoVector, fontSize = 22.sp, letterSpacing = 1.sp),
            )
        }
    }
}
