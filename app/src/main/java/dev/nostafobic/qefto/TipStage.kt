package dev.nostafobic.qefto

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import dev.nostafobic.qefto.design.TipAnchors
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

/*
 * 2.1.0 (371; the owner after 370: "show all the tips first, don't delay it", "because of the delay, I swipe the page … and
 * the option/card which the tip was about to highlight moves somewhere else"; N-370 (7), N-372): when the tips over a page
 * come, and what holds the page still for them.
 *
 * There is no wait any more. The moment a tip is due (a side's first visit, a spot not seen yet) the page takes no touch
 * and no Back ([holding], [heldFor]), from its first frame on; the tip comes as soon as its spot stands still ([settled]:
 * at once on a page that just opened, as the turn ends after a side's turn). If its spot isn't there within
 * [TIP_HOLD_MS] the page is let go, so it's never held with nothing on it, and the tip comes once the spot does.
 */

/** The longest a page is held for a tip that isn't there yet. */
internal const val TIP_HOLD_MS = 700L

/** How much of the room between the bars a spot too tall for it has to fill for a tip on it. */
private const val TIP_TALL_SHARE = 0.4f

/** The top bar's spots start with this, as the tabs' do with [TAB_SPOT]. */
internal const val TOP_SPOT = "top."

/** How many frames running a tip's spot stands still before the tip grows out of it, and by how much it may still creep. */
internal const val TIP_STILL_FRAMES = 3
private const val TIP_STILL_PX = 1f

/** The tips over the page: the walk on screen, and what's due next ([StageTips]). */
@Stable
internal class TipStage(val anchors: TipAnchors) {
    /** The walk on screen (a side's first visit, a floating tip, or Guide's spot), or null. */
    var walk by mutableStateOf<TipWalk?>(null)

    /** Guide's walk, for the page it leads to; it comes first, and is given up if its spot isn't there in [TipWalk.patience]. */
    var wanted by mutableStateOf<TipWalk?>(null)

    /** What's due and hasn't come yet, asked anew each time ([StageTips] sets it): null while anything else is on. */
    internal var ask: () -> TipWalk? = { null }

    /** Whether the keyboard is up: a tip waits out of sight then, and the page answers. */
    internal var typing: () -> Boolean = { false }

    /** The name of the spot that is the side's whole page ([dev.nostafobic.qefto.ui.shell.FACE_SPOT]): a tip waits for its turn to end. */
    internal var face: String? = null

    /** The walk whose spot didn't come in time: the page was let go for it. */
    private var letGo by mutableStateOf<String?>(null)

    /** A finger that went down while the page was live is still on it: its scroll goes on, and no tip comes under it. */
    internal var touching by mutableStateOf(false)

    fun due(): TipWalk? = if (walk == null) wanted ?: ask() else null

    /**
     * Whether [id] shows well enough for a tip on it: all of it between the top bar and the tab bar, or, for a card taller
     * than that, a good part. The bars' own spots always do.
     */
    fun inView(id: String): Boolean {
        val shown = anchors.of(id) ?: return false
        if (id.startsWith(TOP_SPOT) || id.startsWith(TAB_SPOT)) return true
        val whole = anchors.wholeOf(id) ?: return false
        val from = maxOf(shown.top, anchors.of(Tips.turning.anchor)?.bottom ?: 0f)
        val end = anchors.topOf(TAB_SPOT)
        val to = if (end == null) shown.bottom else minOf(shown.bottom, end)
        if (to - from >= whole.height - 1f) return true
        return end != null && to - from >= (end - (anchors.of(Tips.turning.anchor)?.bottom ?: 0f)) * TIP_TALL_SHARE
    }

    /** Whether the page takes no touches now: a tip is on it, or about to be. */
    fun holding(): Boolean = !typing() && (walk != null || due().let { it != null && it.id != letGo })

    /** Runs the stage: brings each walk as it falls due ([come] with it), for as long as it's collected. */
    internal suspend fun run(come: () -> Unit) = snapshotFlow { due()?.let { Triple(it.id, it.steps.first().anchor, it.patience) } }.collectLatest { next ->
        val (id, spot, patience) = next ?: return@collectLatest
        letGo = null
        coroutineScope {
            val hurry = launch {
                delay(TIP_HOLD_MS)
                letGo = id
                delay((patience - TIP_HOLD_MS).coerceAtLeast(0))
                if (anchors.of(spot) == null) wanted = null
            }
            while (true) {
                snapshotFlow { anchors.of(spot) != null && !touching }.first { it }
                if (settled(spot)) break
            }
            hurry.cancel()
        }
        // What was due may have changed while its spot settled (another spot came into view): asked again.
        val now = due() ?: return@collectLatest
        walk = now
        wanted = null
        come()
    }

    /**
     * Whether [spot] has stood still for [TIP_STILL_FRAMES] frames, measured again each frame ([TipAnchors.refresh]: a
     * side's turn or a page's glide moves it without telling it). False when it goes, a finger comes down, or it's still
     * moving after [TIP_HOLD_MS] or so (a fling): then it's asked again.
     */
    private suspend fun settled(spot: String): Boolean {
        var still = 0
        repeat(45) {
            val before = anchors.of(spot) ?: return false
            val page = face?.let(anchors::of)
            withFrameNanos { }
            anchors.refresh(spot)
            face?.let(anchors::refresh)
            val now = anchors.of(spot) ?: return false
            if (touching) return false
            val turned = page == null || face?.let(anchors::of)?.let { near(page, it) } != false
            still = if (near(before, now) && turned) still + 1 else 0
            if (still >= TIP_STILL_FRAMES) return true
        }
        return false
    }

    private fun near(a: Rect, b: Rect) = abs(a.left - b.left) < TIP_STILL_PX && abs(a.top - b.top) < TIP_STILL_PX &&
        abs(a.right - b.right) < TIP_STILL_PX && abs(a.bottom - b.bottom) < TIP_STILL_PX
}

/** Runs [stage] for the page [face]: [due] says what's due now (read as state), [come] hears of each walk as it comes. */
@Composable
internal fun StageTips(stage: TipStage, face: String, typing: () -> Boolean, due: () -> TipWalk?, come: () -> Unit) {
    // Set while composing, not in an effect: the very first touch already asks it.
    stage.ask = due
    stage.face = face
    stage.typing = typing
    val coming by rememberUpdatedState(come)
    LaunchedEffect(stage) { stage.run { coming() } }
}

/** Back while the page is held for a tip on its way (the tip itself takes it once it's there). */
@Composable
internal fun HoldBack(stage: TipStage) {
    val holding by remember(stage) { derivedStateOf { stage.holding() } }
    if (holding) BackHandler { }
}

/**
 * The page under the tips: while [stage] holds it, nothing on it hears a touch, a swipe or a wheel. A finger put down
 * while the page was live keeps its scroll until a tip is really there.
 */
internal fun Modifier.heldFor(stage: TipStage): Modifier = pointerInput(stage) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val down = event.changes.any { it.pressed && !it.previousPressed }
            val held = stage.holding()
            if (down && !held) stage.touching = true
            if (held && !(stage.touching && stage.walk == null)) event.changes.forEach { it.consume() }
            if (event.changes.none { it.pressed }) stage.touching = false
        }
    }
}
