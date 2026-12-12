package dev.nostafobic.prism.design

import android.view.Window
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.launch

/**
 * rc5 (owner's item 7: "I didn't like these type of pop ups … Can you make it like a slide? With a frosted glass bg
 * effect"; chose "all of them", and in the landscape player "right side panel"): every pop-up is a sheet in its own
 * window. It rises from the bottom as a floating card with a handle (rc7, owner: no frosted glass but the notification's:
 * the card is solid and the app behind is only shaded, not blurred); drag it down by its top, or pull the content down
 * from its top, and let go past a quarter (or flick) to close it; a tap outside or Back closes it too. In a landscape
 * window it slides in from the right instead: full height, about 40 % of the width, and drags away to the right.
 *
 * [title] null leaves the heading out (menus). [actions] sit in a row at the bottom, at its end.
 */
@Composable
fun PrismSheet(
    onDismiss: () -> Unit,
    title: String?,
    modifier: Modifier = Modifier,
    actions: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dismiss by rememberUpdatedState(onDismiss)
    val shown = remember { Animatable(0f) }
    var pull by remember { mutableFloatStateOf(0f) }
    var extent by remember { mutableFloatStateOf(0f) }
    val closing = remember { booleanArrayOf(false) }
    val scope = rememberCoroutineScope()
    val reduced = rememberReducedMotion()
    fun close() {
        if (closing[0]) return
        closing[0] = true
        scope.launch {
            if (!reduced) shown.animateTo(0f, tween(200, easing = FastOutLinearInEasing))
            dismiss()
        }
    }
    Dialog(onDismissRequest = { close() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(window) { window?.let { sheetWindow(it) } }
        val view = LocalView.current
        LaunchedEffect(Unit) {
            if (reduced) shown.snapTo(1f) else shown.animateTo(1f, spring(dampingRatio = 0.84f, stiffness = 360f))
        }
        val density = LocalDensity.current
        val flick = with(density) { 1_200.dp.toPx() }
        suspend fun settle(velocity: Float) {
            if (pull > extent * 0.25f || velocity > flick) { PrismHaptics.tick(view); close() }
            else animate(pull, 0f, animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f)) { v, _ -> pull = v }
        }
        // Pulling the content down from its top moves the sheet; pushing it back up first returns the sheet.
        val pulling = remember {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (available.y < 0f && pull > 0f) { val used = maxOf(available.y, -pull); pull += used; return Offset(0f, used) }
                    return Offset.Zero
                }
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (available.y > 0f && source == NestedScrollSource.UserInput) { pull += available.y; return Offset(0f, available.y) }
                    return Offset.Zero
                }
                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (pull <= 0f) return Velocity.Zero
                    settle(available.y)
                    return available
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val side = maxWidth > maxHeight
            val gap = with(density) { PrismSpace.s.toPx() * 2 }
            // The shade behind.
            Box(Modifier.fillMaxSize()
                .graphicsLayer { alpha = (shown.value * (1f - pull / extent.coerceAtLeast(1f))).coerceIn(0f, 1f) }
                .background(Color.Black.copy(alpha = SHEET_SHADE))
                .pointerInput(Unit) { detectTapGestures { close() } })
            val shape = RoundedCornerShape(PrismRadius.sheet)
            val handleInk = Prism.palette.ink.copy(alpha = 0.18f)
            val drag = rememberDraggableState { d -> pull = (pull + d).coerceAtLeast(0f) }
            val handle = Modifier.draggable(drag, if (side) Orientation.Horizontal else Orientation.Vertical, onDragStopped = { v -> settle(v) })
            Column(
                (if (side) Modifier.align(Alignment.CenterEnd).fillMaxHeight().windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(PrismSpace.s).width((maxWidth * 0.4f).coerceIn(320.dp, 480.dp))
                else Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(PrismSpace.s).widthIn(max = 560.dp).fillMaxWidth())
                    .then(modifier)
                    .onSizeChanged { extent = (if (side) it.width else it.height).toFloat() }
                    .graphicsLayer {
                        val away = (1f - shown.value) * (extent + gap) + pull
                        if (side) translationX = away else translationY = away
                    }
                    .then(if (side) handle else Modifier)
                    .nestedScroll(pulling)
                    .shadow(28.dp, shape, clip = false, ambientColor = Color(0x33000000), spotColor = Color(0x44000000))
                    .glass(shape, Prism.glass, solid = true)
                    .then(if (side) Modifier.drawWithContent {
                        drawContent()
                        val w = 5.dp.toPx(); val h = 36.dp.toPx()
                        drawRoundRect(handleInk, Offset(PrismSpace.s.toPx() - w / 2, (size.height - h) / 2), androidx.compose.ui.geometry.Size(w, h),
                            androidx.compose.ui.geometry.CornerRadius(w / 2))
                    } else Modifier)
                    .semantics { if (title != null) paneTitle = title }
                    .padding(start = PrismSpace.xl, end = PrismSpace.xl, bottom = PrismSpace.l),
                verticalArrangement = Arrangement.spacedBy(PrismSpace.m),
            ) {
                // The handle and the title: drag here to close.
                Column(Modifier.fillMaxWidth().then(if (side) Modifier else handle).padding(top = PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                    // In landscape the handle stands on its left edge instead (it drags away to the right).
                    if (!side) Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 5.dp).background(Prism.palette.ink.copy(alpha = 0.18f), RoundedCornerShape(50)))
                    else androidx.compose.foundation.layout.Spacer(Modifier.size(1.dp, PrismSpace.s))
                    if (title != null) PrismText(title, style = Prism.type.title, modifier = Modifier.semantics { heading() })
                }
                // beta53: the scroll area reaches into the gaps above and below it, so a tap's ring on its first or last
                // control isn't cut off. rc3: the page's insets for the pull mark don't apply in a sheet.
                CompositionLocalProvider(LocalPullInset provides 0.dp, LocalPullBottomInset provides 0.dp) {
                    Column(
                        Modifier.weight(1f, fill = false).bleedVertical(PulseRoom).verticalScroll(rememberScrollState()).padding(vertical = PulseRoom),
                        verticalArrangement = Arrangement.spacedBy(PrismSpace.m),
                        content = content,
                    )
                }
                if (actions != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PrismSpace.s, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically) { actions() }
            }
        }
    }
}

/** How dark the shade behind a sheet is (rc7: nothing behind is blurred any more, so a little deeper than rc5's). */
internal const val SHEET_SHADE = 0.42f

/** The sheet's window: no dim of its own (the sheet draws its shade), and nothing blurred behind (rc7). */
private fun sheetWindow(window: Window) {
    window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    window.setDimAmount(0f)
}
