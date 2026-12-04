package dev.nostafobic.prism.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import dev.nostafobic.prism.R

/** One secret to type: a label, its value, and whether it's hidden as dots. */
class SecretSlot(val label: String, val value: String, val onValue: (String) -> Unit, val hidden: Boolean = true)

/**
 * Passwords and recovery keys for the Safe (beta20): typed on PRISM's own keyboard by default, so no keyboard app sees
 * them. "Use the phone's keyboard" switches to it; if that keyboard is from another company, a warning suggests
 * PRISM's. With more than one slot, the keyboard's key moves to the next, then runs [onDone] when [ready].
 * [accept] filters and maps each character typed (null drops it); [upper] gives capitals only.
 */
@Composable
fun SecretEntry(
    slots: List<SecretSlot>, doneLabel: String, ready: Boolean, onDone: () -> Unit,
    accept: (Char) -> Char? = { it }, maxLength: Int = 256, upper: Boolean = false, monospace: Boolean = false,
) {
    val context = LocalContext.current
    var phone by remember { mutableStateOf(PhoneKeyboard.preferred(context)) }
    var active by rememberSaveable { mutableIntStateOf(0) }
    var shown by rememberSaveable { mutableStateOf(false) }
    if (active > slots.lastIndex) active = slots.lastIndex
    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        if (!phone) {
            slots.forEachIndexed { i, slot -> SecretBox(slot, focused = i == active, shown = shown || !slot.hidden, monospace = monospace) { active = i } }
            if (slots.any { it.hidden }) GlassButton(if (shown) "Hide" else "Show", { shown = !shown }, icon = R.drawable.ic_eye, kind = ButtonKind.Quiet)
            val slot = slots[active]
            val last = active == slots.lastIndex
            SecureKeyboard(
                onKey = { c -> accept(c)?.let { slot.onValue((slot.value + it).take(maxLength)) } },
                onDelete = { if (slot.value.isNotEmpty()) slot.onValue(slot.value.dropLast(1)) },
                onDone = { if (!last) active++ else if (ready) onDone() },
                doneLabel = if (last) doneLabel else "Next",
                doneEnabled = !last || ready,
                upper = upper,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                Note("PRISM's keyboard: no keyboard app sees what you type.", modifier = Modifier.weight(1f))
                GlassButton("Phone keyboard", { phone = true; PhoneKeyboard.prefer(context, true) }, kind = ButtonKind.Quiet)
            }
        } else {
            val keyboard = remember { PhoneKeyboard.current(context) }
            slots.forEach { slot ->
                GlassField(slot.value, { text -> slot.onValue(text.mapNotNull(accept).joinToString("").take(maxLength)) }, Modifier.fillMaxWidth(), label = slot.label,
                    visualTransformation = if (slot.hidden) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = if (slot.hidden) KeyboardType.Password else KeyboardType.Ascii, autoCorrectEnabled = false,
                        capitalization = if (upper) KeyboardCapitalization.Characters else KeyboardCapitalization.None),
                    textStyle = if (monospace) Prism.type.body.copy(fontFamily = FontFamily.Monospace) else Prism.type.body)
            }
            if (keyboard?.thirdParty == true) Note(
                "Your keyboard, ${keyboard.name}, comes from another company. Keyboard apps can see everything you type, " +
                    "including this. For the Safe, PRISM's own keyboard is safer.", PrismColors.Caution)
            GlassButton("Use PRISM's secure keyboard", { phone = false; PhoneKeyboard.prefer(context, false) }, Modifier.fillMaxWidth(),
                icon = R.drawable.ic_lock, kind = if (keyboard?.thirdParty == true) ButtonKind.Primary else ButtonKind.Quiet)
        }
    }
}

/** A secret shown on screen while it's typed on PRISM's keyboard: dots (or the text), a caret when it's the one being typed. */
@Composable
private fun SecretBox(slot: SecretSlot, focused: Boolean, shown: Boolean, monospace: Boolean, onFocus: () -> Unit) {
    val shape = RoundedCornerShape(PrismRadius.control)
    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
        PrismText(slot.label, style = Prism.type.caption, color = PrismColors.Muted)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .background(PrismColors.Well, shape)
                .border(if (focused) 2.dp else 1.dp, if (focused) PrismColors.White else PrismColors.Line, shape)
                .prismClickable(label = "Type ${slot.label}", shape = shape, onClick = onFocus)
                .padding(horizontal = PrismSpace.m)
                .semantics { contentDescription = "${slot.label}, ${slot.value.length} characters" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val text = if (shown) slot.value else "•".repeat(slot.value.length)
            PrismText(text + if (focused) "│" else "", style = if (monospace) Prism.type.body.copy(fontFamily = FontFamily.Monospace) else Prism.type.body, maxLines = 2)
        }
    }
}
