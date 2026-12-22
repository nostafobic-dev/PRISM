package dev.nostafobic.qefto.design

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin

/**
 * beta89 (owner, from the bucket list: "menus and pop-ups grow from the button that opened them"): where the last
 * finger went down, in screen pixels, so the dialog or menu that tap opens can grow out of it. QEFTO's activities note
 * every touch ([down]). A pop-up that no recent tap opened (a question QEFTO asks by itself) comes in as before.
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
