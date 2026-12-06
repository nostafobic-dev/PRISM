package dev.nostafobic.prism.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.shape.CircleShape
import kotlinx.coroutines.delay

data class ToastMessage(val text: String, val action: String? = null, val onAction: (() -> Unit)? = null,
    val error: Boolean = false, val id: Long = System.nanoTime())

/** Replaces Material snackbars: one floating glass message at a time, with an optional action. */
@Stable
class ToastState {
    var current by mutableStateOf<ToastMessage?>(null)
        private set

    fun show(text: String, action: String? = null, error: Boolean = false, onAction: (() -> Unit)? = null) {
        current = ToastMessage(text, action, onAction, error)
    }

    fun dismiss() { current = null }
}

val LocalToast = staticCompositionLocalOf { ToastState() }

@Composable
fun GlassToastHost(state: ToastState, modifier: Modifier = Modifier) {
    val message = state.current
    LaunchedEffect(message?.id) {
        if (message != null) { delay(if (message.action != null) 6_000 else 3_500); if (state.current?.id == message.id) state.dismiss() }
    }
    // beta37: faded per drawing (shadowSafeFade), so the shadow isn't squared off while it comes and goes.
    AnimatedVisibility(message != null, modifier, enter = slideInVertically { it / 2 }, exit = slideOutVertically { it / 2 }) {
        val shown = message ?: return@AnimatedVisibility
        val shape = RoundedCornerShape(50)
        val p = Prism.palette
        Row(
            Modifier.widthIn(max = 520.dp).heightIn(min = 52.dp)
                .shadowSafeFade(this)
                .shadow(16.dp, shape, clip = false)
                .background(p.hero, shape)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .padding(start = PrismSpace.m, end = PrismSpace.xs),
            horizontalArrangement = Arrangement.spacedBy(PrismSpace.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // beta27: a tick pops in when something worked; a cross shakes when it didn't.
            val mark = androidx.compose.runtime.remember(shown.id) { androidx.compose.animation.core.Animatable(0f) }
            LaunchedEffect(shown.id) { mark.snapTo(0f); mark.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.42f, stiffness = 420f)) }
            val shake = androidx.compose.runtime.remember(shown.id) { androidx.compose.animation.core.Animatable(0f) }
            LaunchedEffect(shown.id) { if (shown.error) for (x in listOf(8f, -7f, 5f, -3f, 0f)) shake.animateTo(x, androidx.compose.animation.core.spring(dampingRatio = 0.4f, stiffness = 2200f)) }
            Box(Modifier.size(26.dp).graphicsLayer { val m = mark.value; scaleX = m; scaleY = m; translationX = shake.value * density; rotationZ = (1f - m) * -90f }
                // beta67: the cross sits on the same strong red in every theme and the text keeps the toast's own colour (a pink
                // error line vanished on the light toasts of Kiln, Polar, Afterhours and Voltage); the red mark and the shake say "no".
                .background(if (shown.error) p.critical else p.onHero.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
                PrismIcon(if (shown.error) dev.nostafobic.prism.R.drawable.ic_close else dev.nostafobic.prism.R.drawable.ic_check, null, size = 15.dp,
                    tint = if (shown.error) Color.White else p.onHero)
            }
            PrismText(shown.text, Modifier.weight(1f, fill = false).padding(vertical = PrismSpace.m), style = Prism.type.callout,
                color = p.onHero)
            if (shown.action != null) Box(Modifier.heightIn(min = 44.dp).clip(shape).prismClickable(label = shown.action, shape = shape) { shown.onAction?.invoke(); state.dismiss() }
                .padding(horizontal = PrismSpace.l), contentAlignment = Alignment.Center) {
                PrismText(shown.action, style = Prism.type.label, color = p.onHero)
            }
            if (shown.action == null) Box(Modifier.size(PrismSpace.s))
        }
    }
}
