package dev.nostafobic.qefto

import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.ButtonRow
import dev.nostafobic.qefto.design.FadeInImage
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassField
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.LiveBadge
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.NoteUnder
import dev.nostafobic.qefto.design.PlainIconButton
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSheet
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.buttonClickable
import dev.nostafobic.qefto.design.entrance
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.tightScreen
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * What a broadcast on any device looks like (2.1.1, N-404): the cards of who's live in Broadcast › Watch, and the password
 * where one is set and where it's asked for.
 */

/** A broadcast's password: hidden until the eye is tapped. */
@Composable
internal fun PasswordField(value: String, onValue: (String) -> Unit, label: String, modifier: Modifier = Modifier, placeholder: String = "", wrong: Boolean = false,
    done: (() -> Unit)? = null) {
    var shown by rememberSaveable { mutableStateOf(false) }
    GlassField(value, { onValue(it.take(CastPassword.MAX)) }, modifier.fillMaxWidth(), label = label, placeholder = placeholder, isError = wrong,
        trailing = { PlainIconButton(R.drawable.ic_eye, if (shown) tr("Hide the password") else tr("Show the password"), { shown = !shown }, tint = if (shown) QeftoColors.White else QeftoColors.Muted) },
        visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        // Not offered to a password manager's or keyboard's memory as an account's; just letters.
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = if (done == null) ImeAction.Default else ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { done?.invoke() }))
}

/** On the studio's panel: this broadcast has a password; a tap shows it, to tell someone. */
@Composable
internal fun PasswordMark(shown: Boolean, onClick: () -> Unit) {
    val pill = RoundedCornerShape(QeftoRadius.buttonCompact)
    Row(Modifier.heightIn(min = 36.dp).buttonClickable(pill, label = if (shown) tr("Hide the password") else tr("Show the password"), onClick = onClick).glass(pill, GlassStyle.Tinted)
        .padding(horizontal = QeftoSpace.m, vertical = QeftoSpace.xs), horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xs + 2.dp), verticalAlignment = Alignment.CenterVertically) {
        QeftoIcon(R.drawable.ic_lock, null, size = 14.dp, tint = QeftoColors.Silver)
        QeftoText(tr("Password"), style = Qefto.type.label, color = QeftoColors.Silver, maxLines = 1)
    }
}

/** What a card says under who it is. */
internal fun castLine(c: RoomCast, open: Boolean): String = when {
    c.locked && !open -> tr("Asks for a password")
    c.party -> tr("Watch party · everyone watches together")
    c.watching == 1 -> tr("1 watching")
    c.watching > 1 -> tr("{} watching", c.watching)
    else -> tr("Nobody watching yet")
}

/** One device that's live: a picture of what it has on, its title, who it is, and whether it asks for a password. */
@Composable
internal fun CastCard(c: RoomCast, open: Boolean, picture: suspend (String) -> ByteArray?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(QeftoRadius.card)
    val title = c.title.ifBlank { tr("Broadcast") }
    val who = senderName(c.by, c.byName) + if (c.screen) "" else " · " + if (c.files == 1) tr("1 video") else tr("{} videos", c.files)
    val line = castLine(c, open)
    Row(Modifier.entrance().fillMaxWidth().qeftoClickable(label = tr("Watch {}", title), shape = shape, onClick = onClick).glass(shape, Qefto.glass, button = true)
        .padding(QeftoSpace.m).semantics { contentDescription = "$title. $who. $line" },
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
        val image by produceState<ImageBitmap?>(null, c.id, c.picture) {
            value = if (c.picture) withContext(Dispatchers.IO) { runCatching { picture(c.id)?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }.getOrNull() } else null
        }
        Box(Modifier.width(if (tightScreen()) 72.dp else 104.dp).aspectRatio(16f / 10).clip(RoundedCornerShape(QeftoRadius.card - QeftoSpace.m)).background(if (c.screen) Color(0xFF101114) else QeftoColors.Well), contentAlignment = Alignment.Center) {
            // A screen says LIVE there instead; the lock of one with a password stands at the end of the card.
            if (!c.screen) QeftoIcon(if (c.locked) R.drawable.ic_cast else R.drawable.ic_video, null, size = 22.dp, tint = QeftoColors.Muted)
            image?.let { FadeInImage(it, Modifier.fillMaxSize()) }
            if (c.screen) LiveBadge(onVideo = true)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
            QeftoText(title, style = Qefto.type.headline, maxLines = 1)
            Note(who); Note(line)
        }
        if (c.locked) QeftoIcon(if (open) R.drawable.ic_check else R.drawable.ic_lock, null, size = 20.dp, tint = if (open) QeftoColors.Mint else QeftoColors.Silver)
        else QeftoIcon(R.drawable.ic_chevron, null, size = 18.dp, tint = QeftoColors.Muted)
    }
}

/** Asks for a broadcast's password. [error]: why the last one didn't do; [busy] while it's proved. */
@Composable
internal fun PasswordSheet(title: String, who: String, error: String, busy: Boolean, close: () -> Unit, watch: (String) -> Unit) {
    var word by remember { mutableStateOf("") }
    // A wrong one goes, so the next is typed from the start.
    LaunchedEffect(error) { if (error.isNotEmpty()) word = "" }
    val focus = remember { FocusRequester() }
    val go = { if (word.isNotBlank() && !busy) watch(word) }
    QeftoSheet(close, title, actions = {
        ButtonRow {
            GlassButton(tr("Cancel"), close, Modifier.weight(1f), kind = ButtonKind.Quiet)
            GlassButton(if (busy) tr("Checking…") else tr("Watch"), go, Modifier.weight(1f), icon = R.drawable.ic_play, kind = ButtonKind.Primary, enabled = word.isNotBlank() && !busy)
        }
    }) {
        Note(tr("{} asks for a password.", who))
        NoteUnder(error) { PasswordField(word, { word = it }, tr("Password"), Modifier.focusRequester(focus), wrong = error.isNotEmpty(), done = go) }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}
