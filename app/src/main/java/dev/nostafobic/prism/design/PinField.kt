package dev.nostafobic.prism.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * A 6-digit PIN typed on PRISM's own round number pad (beta20; beta11 used the phone's number keyboard), shown as six
 * boxes that fill with dots. No keyboard app sees it. [onDone] runs when all digits are in. [shake] changes when a
 * PIN was wrong. [corner] sits left of 0 on the pad (a fingerprint button, for example).
 */
@Composable
fun PinField(pin: String, onPin: (String) -> Unit, modifier: Modifier = Modifier, length: Int = 6, shake: Int = 0,
    onDone: (String) -> Unit = {}, corner: (@Composable () -> Unit)? = null, keySize: androidx.compose.ui.unit.Dp = PAD_KEY) {
    val wobble = remember { Animatable(0f) }
    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(shake) {
        if (shake == 0) return@LaunchedEffect
        PrismHaptics.reject(view)
        for (x in listOf(14f, -12f, 9f, -6f, 3f, 0f)) wobble.animateTo(x, spring(dampingRatio = 0.4f, stiffness = 2400f))
    }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
        Row(
            Modifier.graphicsLayer { translationX = wobble.value * density }
                .semantics { contentDescription = "PIN, ${pin.length} of $length digits entered" },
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
        NumberPad(
            onDigit = { d ->
                if (pin.length < length) {
                    val next = pin + d
                    onPin(next)
                    if (next.length == length) onDone(next)
                }
            },
            onDelete = { if (pin.isNotEmpty()) onPin(pin.dropLast(1)) },
            corner = corner,
            keySize = keySize,
        )
    }
}
