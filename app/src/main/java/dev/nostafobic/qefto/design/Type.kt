package dev.nostafobic.qefto.design

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.nostafobic.qefto.R

val Geist = FontFamily(
    Font(R.font.geist_regular, FontWeight.Normal),
    Font(R.font.geist_semibold, FontWeight.SemiBold),
    Font(R.font.geist_bold, FontWeight.Bold),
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
            val base = TextStyle(fontFamily = Geist, fontSize = 15.sp, lineHeight = 21.sp)
            return QeftoTypography(
                largeTitle = base.copy(fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.4).sp),
                title = base.copy(fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.6).sp),
                headline = base.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold),
                body = base,
                callout = base.copy(fontSize = 13.sp, lineHeight = 18.sp),
                label = base.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold),
                caption = base.copy(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp),
                wordmark = TextStyle(fontFamily = QeftoVector, fontSize = 22.sp, letterSpacing = 1.sp),
            )
        }
    }
}
