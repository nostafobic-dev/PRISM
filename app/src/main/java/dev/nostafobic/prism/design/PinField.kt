package dev.nostafobic.prism.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/**
 * A 6-digit PIN typed on the phone's own number keyboard (beta11), shown as six boxes that fill with dots. The
 * keyboard opens by itself; tapping the boxes opens it again. [onDone] runs when all digits are in. [shake]
 * changes when a PIN was wrong.
 */
@Composable
fun PinField(pin: String, onPin: (String) -> Unit, modifier: Modifier = Modifier, length: Int = 6, shake: Int = 0, onDone: (String) -> Unit = {}) {
    val focus = remember { FocusRequester() }
    val wobble = remember { Animatable(0f) }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(shake) {
        if (shake == 0) return@LaunchedEffect
        for (x in listOf(14f, -12f, 9f, -6f, 3f, 0f)) wobble.animateTo(x, spring(dampingRatio = 0.4f, stiffness = 2400f))
    }
    Box(modifier.fillMaxWidth().semantics { contentDescription = "PIN, ${pin.length} of $length digits entered" }, contentAlignment = Alignment.Center) {
        // The real input: invisible, numbers only, on the phone's own number pad.
        BasicTextField(
            value = pin,
            onValueChange = { text ->
                val digits = text.filter(Char::isDigit).take(length)
                onPin(digits)
                if (digits.length == length) onDone(digits)
            },
            modifier = Modifier.size(1.dp).focusRequester(focus).graphicsLayer { alpha = 0f },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (pin.length == length) onDone(pin) }),
            singleLine = true,
        )
        Row(
            Modifier.graphicsLayer { translationX = wobble.value * density }
                .prismClickable(label = "Type PIN", shape = RoundedCornerShape(PrismRadius.control)) { runCatching { focus.requestFocus() } },
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            repeat(length) { i ->
                val filled = i < pin.length
                val current = i == pin.length
                Box(
                    Modifier.size(width = 44.dp, height = 54.dp)
                        .background(PrismColors.Well, RoundedCornerShape(14.dp))
                        .border(if (current) 2.dp else 1.dp, if (current) PrismColors.White else PrismColors.Line, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (filled) Box(Modifier.size(12.dp).background(PrismColors.White, CircleShape))
                }
            }
        }
    }
}
