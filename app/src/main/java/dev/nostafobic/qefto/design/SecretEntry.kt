package dev.nostafobic.qefto.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.R

/** One secret to type: a label, its value, and whether it's hidden as dots. */
class SecretSlot(val label: String, val value: String, val onValue: (String) -> Unit, val hidden: Boolean = true)

/**
 * Passwords and recovery keys for the Safe (beta20): typed on QEFTO's own keyboard by default, so no keyboard app sees
 * them. "Use the phone's keyboard" switches to it; if that keyboard is from another company, a warning suggests
 * QEFTO's. With more than one slot, the keyboard's key moves to the next, then runs [onDone] when [ready].
 * [accept] filters and maps each character typed (null drops it); [upper] gives capitals only.
 */
@Composable
fun SecretEntry(
    slots: List<SecretSlot>, doneLabel: String, ready: Boolean, onDone: () -> Unit,
    accept: (Char) -> Char? = { it }, maxLength: Int = 256, upper: Boolean = false, monospace: Boolean = false,
    doneButton: Boolean = true,
) {
    val context = LocalContext.current
    var phone by remember { mutableStateOf(PhoneKeyboard.preferred(context)) }
    var active by rememberSaveable { mutableIntStateOf(0) }
    var shown by rememberSaveable { mutableStateOf(false) }
    if (active > slots.lastIndex) active = slots.lastIndex
    Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
        if (!phone) {
            // beta21: Show/Hide sits inside the box, and no extra button below: the keyboard's own key finishes.
            slots.forEachIndexed { i, slot ->
                SecretBox(slot, focused = i == active, shown = shown || !slot.hidden, monospace = monospace,
                    toggle = if (slot.hidden) ({ shown = !shown }) else null, revealed = shown) { active = i }
            }
            val slot = slots[active]
            val last = active == slots.lastIndex
            SecureKeyboard(
                onKey = { c -> accept(c)?.let { slot.onValue((slot.value + it).take(maxLength)) } },
                onDelete = { if (slot.value.isNotEmpty()) slot.onValue(slot.value.dropLast(1)) },
                onDone = { if (!last) active++ else if (ready) onDone() },
                doneLabel = if (last) doneLabel else tr("Next"),
                doneEnabled = !last || ready,
                upper = upper,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                QeftoIcon(R.drawable.ic_lock, null, size = 14.dp, tint = QeftoColors.Success)
                Note(tr("No keyboard app sees this."), modifier = Modifier.weight(1f))
                GlassButton(tr("Phone keyboard"), { phone = true; PhoneKeyboard.prefer(context, true) }, icon = dev.nostafobic.qefto.R.drawable.ic_edit, kind = ButtonKind.Chip)
            }
        } else {
            val keyboard = remember { PhoneKeyboard.current(context) }
            slots.forEach { slot ->
                GlassField(slot.value, { text -> slot.onValue(text.mapNotNull(accept).joinToString("").take(maxLength)) }, Modifier.fillMaxWidth(), label = slot.label,
                    visualTransformation = if (slot.hidden) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = if (slot.hidden) KeyboardType.Password else KeyboardType.Ascii, autoCorrectEnabled = false,
                        capitalization = if (upper) KeyboardCapitalization.Characters else KeyboardCapitalization.None),
                    textStyle = if (monospace) Qefto.type.body.copy(fontFamily = FontFamily.Monospace) else Qefto.type.body)
            }
            if (keyboard?.thirdParty == true) WarningNote(tr("Your keyboard, {}, comes from another company. Keyboard apps can see everything you type, " +
                "including this. For the Safe, Qefto's own keyboard is safer.", keyboard.name))
            if (doneButton) GlassButton(doneLabel, onDone, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = ready)
            // beta80: a switch, so a chip; after the warning about a keyboard from another company, a full-width action.
            val warned = keyboard?.thirdParty == true
            GlassButton(tr("Use Qefto's secure keyboard"), { phone = false; PhoneKeyboard.prefer(context, false) }, if (warned) Modifier.fillMaxWidth() else Modifier,
                icon = R.drawable.ic_lock, kind = if (warned) ButtonKind.Secondary else ButtonKind.Chip)
        }
    }
}

/** A secret shown on screen while it's typed on QEFTO's keyboard: dots (or the text), a caret when it's the one being typed. */
@Composable
private fun SecretBox(slot: SecretSlot, focused: Boolean, shown: Boolean, monospace: Boolean, toggle: (() -> Unit)?, revealed: Boolean,
    onFocus: () -> Unit) {
    val shape = RoundedCornerShape(QeftoRadius.control)
    Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
        QeftoText(slot.label, style = Qefto.type.caption, color = QeftoColors.Muted)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .background(QeftoColors.Well, shape)
                .border(if (focused) 2.dp else 1.dp, if (focused) QeftoColors.White else QeftoColors.Line, shape)
                .qeftoClickable(label = tr("Type {}", slot.label), shape = shape, onClick = onFocus)
                .padding(start = QeftoSpace.m, end = QeftoSpace.xs)
                .semantics { contentDescription = tr("{}, {} characters", slot.label, slot.value.length) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val text = if (shown) slot.value else "•".repeat(slot.value.length)
            QeftoText(text + if (focused) "│" else "", style = if (monospace) Qefto.type.body.copy(fontFamily = FontFamily.Monospace) else Qefto.type.body,
                maxLines = 2, modifier = Modifier.weight(1f))
            if (toggle != null) androidx.compose.foundation.layout.Box(
                Modifier.size(44.dp).buttonClickable(RoundedCornerShape(QeftoRadius.iconButton), label = if (revealed) tr("Hide") else tr("Show"), onClick = toggle),
                contentAlignment = Alignment.Center,
            ) { QeftoIcon(R.drawable.ic_eye, null, size = 22.dp, tint = if (revealed) QeftoColors.White else QeftoColors.Muted) }
        }
    }
}
