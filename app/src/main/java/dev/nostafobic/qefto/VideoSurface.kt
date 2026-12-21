package dev.nostafobic.qefto

import android.view.SurfaceView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.Player

/**
 * beta39: the full player and the mini player share one connection (PlayerLink), and a player draws on one picture at
 * a time. Media3's own surface takes the picture when it appears and never hands it back, so whichever appeared last
 * won: since beta38 the full player opens on its video screen at once, and the mini player (still active for a moment
 * underneath) took the picture, leaving the full player black; and after the full player closed, nobody asked for
 * the picture again, leaving the mini player black.
 *
 * Now each picture [claims][SurfaceArbiter.claim] the video while its screen is visible enough, and the
 * [SurfaceArbiter] gives it to the highest-ranked visible one: the full player (rank [FULL], while started, so
 * picture-in-picture counts) over the mini player (rank [MINI], only while its screen is in front).
 */
@Composable
internal fun VideoSurface(player: Player, modifier: Modifier = Modifier, rank: Int, visibleFrom: Lifecycle.State, texture: Boolean = false,
    onView: (android.view.View) -> Unit = {}) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var view by remember { mutableStateOf<android.view.View?>(null) }
    // beta47: a small rounded picture (the song bar's, for a video) draws into a TextureView, which follows its rounded
    // clip; the full player keeps the SurfaceView (lighter, and HDR where the phone has it; again since N-353).
    AndroidView(factory = { if (texture) android.view.TextureView(it) else SurfaceView(it) }, modifier = modifier, onReset = {}, update = { view = it; onView(it) })
    val surface = view ?: return
    DisposableEffect(surface, player, lifecycle) {
        val can = { player.isCommandAvailable(Player.COMMAND_SET_VIDEO_SURFACE) }
        val claim = VideoSurfaces.claim(rank,
            attach = { if (can()) when (surface) { is SurfaceView -> player.setVideoSurfaceView(surface); is android.view.TextureView -> player.setVideoTextureView(surface) } },
            detach = { if (can()) when (surface) { is SurfaceView -> player.clearVideoSurfaceView(surface); is android.view.TextureView -> player.clearVideoTextureView(surface) } })
        // Called at once with the current state, then on every change.
        val watch = LifecycleEventObserver { _, _ -> claim.visible(lifecycle.currentState.isAtLeast(visibleFrom)) }
        lifecycle.addObserver(watch)
        onDispose { lifecycle.removeObserver(watch); claim.release() }
    }
}

/** The app's one arbiter for the shared player's picture. */
internal val VideoSurfaces = SurfaceArbiter()

/** Ranks for [VideoSurface]. */
internal const val MINI = 0
internal const val FULL = 1

/** Gives the video to the highest-ranked visible claim; among equals, the one that became visible last (beta39). */
internal class SurfaceArbiter {
    private val claims = ArrayList<Claim>()
    private var holder: Claim? = null
    private var clock = 0L

    fun claim(rank: Int, attach: () -> Unit, detach: () -> Unit): Claim = Claim(rank, attach, detach).also { claims += it }

    inner class Claim internal constructor(private val rank: Int, private val attach: () -> Unit, private val detach: () -> Unit) {
        private var shown = false
        private var since = 0L

        fun visible(on: Boolean) {
            if (on == shown) return
            shown = on
            if (on) since = ++clock
            settle()
        }

        fun release() {
            claims.remove(this)
            if (holder === this) {
                holder = null
                // Hand the picture back only if nobody takes it over; otherwise the next one simply replaces it.
                if (claims.none { it.shown }) detach()
            }
            settle()
        }

        internal fun better(other: Claim) = rank > other.rank || (rank == other.rank && since > other.since)
        internal val isShown get() = shown
        internal fun take() = attach()
    }

    private fun settle() {
        var best: Claim? = null
        for (c in claims) if (c.isShown && (best == null || c.better(best))) best = c
        // Nobody visible (the app is in the background): leave the picture where it is; the player stops drawing on
        // a picture that's gone by itself and starts again when that one comes back.
        if (best == null || best === holder) return
        holder = best
        best.take()
    }
}
