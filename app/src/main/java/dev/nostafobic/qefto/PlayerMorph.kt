package dev.nostafobic.qefto

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import kotlin.math.sqrt

/**
 * 2.1.0 rc3 list, part 3 (owner's items 8 and 11, YouTube's recording 13-34-25; N-335): the one path a video takes
 * between its place on the player's page and the floating box. The player (shrinking into the box) and the box (opening
 * the player) both draw it, so either window can draw any point of it and hand over to the other half-way.
 *
 * [q] is 0 on the page and 1 in the box. The picture's top follows the finger (linear in q); its size and its sideways
 * place come later ([sizeShare]), so it stays large while it's dragged, as YouTube's does, and shrinks on its way down
 * to the corner; the corners round all the way ([radius]), in one move.
 */
internal object PlayerMorph {
    /** How much of the way the size and the sideways place have gone at [q]. */
    fun sizeShare(q: Float): Float = q.coerceIn(0f, 1f).let { it * sqrt(it) }

    /** The picture's place at [q], between its place on the [page] and the [box] (window pixels; the page's shape kept). */
    fun rect(q: Float, page: Rect, box: Rect): Rect {
        if (page.width <= 0f || page.height <= 0f) return box
        val t = q.coerceIn(0f, 1f)
        val e = sizeShare(t)
        val top = page.top + (box.top - page.top) * t
        val width = page.width + (box.width - page.width) * e
        val height = width * page.height / page.width
        val centerX = page.center.x + (box.center.x - page.center.x) * e
        return Rect(centerX - width / 2f, top, centerX + width / 2f, top + height)
    }

    /** The corners' radius at [q], in px on screen. */
    fun radius(q: Float, density: Density): Float = with(density) { BoxRadius.toPx() } * q.coerceIn(0f, 1f)

    /**
     * The black over the app behind the player at [q]: black while the page leaves (YouTube's page goes dark first),
     * lifting as the picture nears the box, gone once it's there.
     */
    fun scrim(q: Float): Float = ((1f - q.coerceIn(0f, 1f)) / 0.85f).coerceIn(0f, 1f).let { it * sqrt(it) }

    /** The page under the picture at [q]: it goes with the picture and has faded by the middle of the way. */
    fun page(q: Float): Float = (1f - q.coerceIn(0f, 1f) * 1.8f).coerceIn(0f, 1f)

    /** The picture's place on the player's page, as [PlayerUi] lays it out on a [width]×[height] px window. */
    fun pageRect(width: Float, height: Float, statusTop: Float, aspect: Float, density: Density): Rect = with(density) {
        val stage = pageStageHeight(width.toDp(), (height - statusTop).toDp(), aspect).toPx()
        val a = aspect.coerceIn(0.4f, 2.4f)
        var w = width
        var h = w / a
        if (h > stage) { h = stage; w = h * a }
        val top = statusTop + (stage - h) / 2f
        Rect((width - w) / 2f, top, (width + w) / 2f, top + h)
    }

    /**
     * Owner's item 20 ("needs less effort"): letting go a fifth of the way along (the page to the box, the box to the
     * page, full screen to the page) goes on; or a flick at [FLICK_DP_S] once it has moved [FLICK_MIN_DP].
     */
    const val SHARE = 0.2f
    const val FLICK_DP_S = 900f
    const val FLICK_MIN_DP = 16f

    /** The box's corners (the kit's media radius, as [MiniBox.shape]). */
    val BoxRadius get() = dev.nostafobic.qefto.design.QeftoRadius.media

    /** The spring both windows open with, so the player keeps the box's pace when it takes over. */
    fun openSpring() = dev.nostafobic.qefto.design.fineSpring(dampingRatio = 0.9f, stiffness = 300f)

    /**
     * While the box opens on its own (before the player is up): where it is on the path and how fast it moves (q a
     * second), and when that was written (uptime ms). The player starts from there; stale after [LIVE_MS].
     */
    @Volatile var live = 1f
    @Volatile var liveVelocity = 0f
    @Volatile var liveAt = 0L
    const val LIVE_MS = 1_500L

    fun write(q: Float, velocity: Float) { live = q; liveVelocity = velocity; liveAt = android.os.SystemClock.uptimeMillis() }

    /** Where the player starts when it opens from the box: the box's live place, or the box itself. */
    fun start(): Pair<Float, Float> =
        if (liveAt > 0L && android.os.SystemClock.uptimeMillis() - liveAt < LIVE_MS) live.coerceIn(0f, 1f) to liveVelocity else 1f to 0f

    /** The black the box's window draws over the app while the box opens on its own (0: none). */
    var scrimShown by mutableFloatStateOf(0f)
    /** Meanwhile, the page's own colour under the picture (from [panelTop] px down) and how much of it shows. */
    var panelTop by mutableFloatStateOf(0f)
    var panelShown by mutableFloatStateOf(0f)

    /** The box's window draws nothing of the path (the box is in its corner, or the player has taken over). */
    fun rest() { scrimShown = 0f; panelShown = 0f }
}
