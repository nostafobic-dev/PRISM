package dev.nostafobic.qefto.design

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nostafobic.qefto.R
import kotlinx.coroutines.delay

/**
 * Copies [text] exactly (no spaces or formatting added) and says so. QEFTO has no press-and-hold copy anywhere
 * (owner, beta10): every copyable value has a [CopyButton]. [secret] hides it from the keyboard's clipboard preview.
 */
fun copyText(context: Context, text: String, label: String = "Qefto", secret: Boolean = false) {
    val clip = ClipData.newPlainText(label, text)
    if (secret && Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
}

/** A copy button: copies [text] and shows "Copied". */
@Composable
fun CopyButton(text: String, modifier: Modifier = Modifier, label: String = tr("Copy"), secret: Boolean = false, kind: ButtonKind = ButtonKind.Secondary) {
    val context = LocalContext.current
    val toast = LocalToast.current
    GlassButton(label, {
        copyText(context, text, secret = secret)
        // Android 13+ shows its own "Copied" notice.
        if (Build.VERSION.SDK_INT < 33) toast.show(tr("Copied"))
    }, modifier, icon = R.drawable.ic_copy, kind = kind)
}

/**
 * A one-time code, one character per box (owner: the old "ABCD EFGH" text copied its space and was then rejected).
 * The boxes drop in one after another; a used or expired code is shown dimmed.
 */
@Composable
fun CodeBoxes(code: String, modifier: Modifier = Modifier, dim: Boolean = false) {
    Row(
        modifier.fillMaxWidth().semantics { contentDescription = tr("Code {}", code.toList().joinToString(" ")) },
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        code.forEachIndexed { i, char ->
            // A small gap in the middle makes eight characters easy to read in two halves, without a character for it.
            if (i == code.length / 2 && code.length >= 8) Box(Modifier.width(4.dp))
            CodeBox(char, i, code, dim, Modifier.weight(1f, fill = false).width(36.dp))
        }
    }
}

@Composable
private fun CodeBox(char: Char, index: Int, code: String, dim: Boolean, modifier: Modifier) {
    val arrive = remember(code) { Animatable(0f) }
    LaunchedEffect(code) { delay(35L * index); arrive.animateTo(1f, spring(dampingRatio = 1f, stiffness = 520f)) }
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier.heightIn(min = 48.dp).aspectRatio(0.78f).graphicsLayer {
            val t = arrive.value
            alpha = t.coerceIn(0f, 1f); translationY = (1f - t) * 10.dp.toPx(); scaleX = 0.9f + 0.1f * t; scaleY = scaleX
        }.background(QeftoColors.Well, shape).border(1.dp, QeftoColors.Line, shape),
        contentAlignment = Alignment.Center,
    ) {
        QeftoText(char.toString(), style = Qefto.type.title.copy(fontWeight = FontWeight.SemiBold, fontSize = 22.sp, textAlign = TextAlign.Center),
            color = if (dim) QeftoColors.Faint else QeftoColors.White)
    }
}
