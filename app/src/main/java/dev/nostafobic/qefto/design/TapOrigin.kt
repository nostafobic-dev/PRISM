package dev.nostafobic.qefto.design

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * beta89 (owner, from the bucket list: "menus and pop-ups grow from the button that opened them"): where the last
 * finger went down, in screen pixels, so the dialog or menu that tap opens can grow out of it. QEFTO's activities note
 * every touch ([down]); dialogs and menus note the touches inside them ([noteTaps]), so one opened from another grows
 * from its button too. A pop-up that no recent tap opened (a question QEFTO asks by itself) comes in as before.
 */
object TapOrigin {
    @Volatile private var x = Float.NaN
    @Volatile private var y = Float.NaN
    @Volatile private var at = 0L

    /** A finger went down at ([sx], [sy]) on the screen. */
    fun down(sx: Float, sy: Float, time: Long = android.os.SystemClock.uptimeMillis()) { x = sx; y = sy; at = time }

    /** Where the last finger went down, if it was within [withinMs]; else null. */
    fun recent(now: Long = android.os.SystemClock.uptimeMillis(), withinMs: Long = 1_200): Offset? =
        if (!x.isNaN() && now - at in 0..withinMs) Offset(x, y) else null

    fun forget() { x = Float.NaN; y = Float.NaN; at = 0L }

    /**
     * Where a card at [card] (screen pixels) grows from, as a fraction of its own size (outside 0…1 when the tap was
     * outside it), or null when there's no [tap] or no size yet.
     */
    fun origin(tap: Offset?, card: Rect): TransformOrigin? {
        if (tap == null || card.width <= 0f || card.height <= 0f) return null
        return TransformOrigin((tap.x - card.left) / card.width, (tap.y - card.top) / card.height)
    }
}

/** Notes every finger that goes down here (without taking it) for [TapOrigin]: dialogs and menus have windows of their own. */
fun Modifier.noteTaps(): Modifier {
    var coordinates: LayoutCoordinates? = null
    return this.onGloballyPositioned { coordinates = it }.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val down = event.changes.firstOrNull { it.changedToDown() } ?: continue
                val c = coordinates?.takeIf { it.isAttached } ?: continue
                runCatching { c.localToScreen(down.position) }.getOrNull()?.let { TapOrigin.down(it.x, it.y) }
            }
        }
    }
}

/** A card's place on the screen, once laid out (for [TapOrigin.origin]). */
fun Modifier.screenBounds(found: (Rect) -> Unit): Modifier = onGloballyPositioned { c ->
    runCatching {
        val topLeft = c.localToScreen(Offset.Zero)
        Rect(topLeft, androidx.compose.ui.geometry.Size(c.size.width.toFloat(), c.size.height.toFloat()))
    }.getOrNull()?.let(found)
}
