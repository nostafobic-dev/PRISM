package dev.nostafobic.prism

import android.view.SurfaceView
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.ForwardingPlayer
import androidx.media3.exoplayer.ExoPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * beta39: the owner's recording: a video's first play was black in the full player (the mini player took the
 * picture), and after opening the mini player full screen and minimizing again, the mini player was black (nobody
 * asked for the picture back). The steps follow Android's order: the screen being left pauses, the one being opened
 * starts and resumes, and only then does the first stop.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Beta39Test {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theRecordedStepsKeepThePictureOnTheVisiblePlayer() {
        val events = ArrayList<String>()
        val arbiter = SurfaceArbiter()
        fun claim(name: String, rank: Int) = arbiter.claim(rank, attach = { events += "attach $name" }, detach = { events += "detach $name" })

        // Tap a video in the Library: the Library pauses, the full player starts, then the mini player appears underneath.
        val full = claim("full", FULL)
        full.visible(true)
        val mini = claim("mini", MINI)
        mini.visible(false) // its screen is paused
        assertEquals(listOf("attach full"), events)

        // Minimize: the full player pauses (still started), the Library resumes, then the full player stops and goes.
        mini.visible(true)
        assertEquals("the closing player keeps the picture until it stops", listOf("attach full"), events)
        full.visible(false)
        full.release()
        assertEquals(listOf("attach full", "attach mini"), events)

        // Open the mini player full screen, then minimize again: the mini player gets the picture back.
        mini.visible(false)
        val again = claim("full again", FULL)
        again.visible(true)
        mini.visible(true)
        again.visible(false)
        again.release()
        assertEquals(listOf("attach full", "attach mini", "attach full again", "attach mini"), events)

        // Close everything while nothing else is visible: the picture is handed back.
        mini.visible(false)
        mini.release()
        assertEquals("detach mini", events.last())
    }

    @Test fun pictureInPictureKeepsThePictureWhileTheAppIsBehindIt() {
        val events = ArrayList<String>()
        val arbiter = SurfaceArbiter()
        val full = arbiter.claim(FULL, { events += "attach full" }, { events += "detach full" })
        full.visible(true) // started in picture-in-picture, even though paused
        val mini = arbiter.claim(MINI, { events += "attach mini" }, { events += "detach mini" })
        mini.visible(true) // the Library in front of it
        assertEquals(listOf("attach full"), events)
    }

    @Test fun theSurfacesFollowTheirScreens() {
        var current: SurfaceView? = null
        val player = object : ForwardingPlayer(ExoPlayer.Builder(rule.activity).build()) {
            override fun setVideoSurfaceView(surfaceView: SurfaceView?) { current = surfaceView }
            override fun clearVideoSurfaceView(surfaceView: SurfaceView?) { if (current === surfaceView) current = null }
        }
        val library = Screen().apply { to(Lifecycle.State.RESUMED) }
        var fullScreen by mutableStateOf<Screen?>(null)
        var miniShown by mutableStateOf(false)
        rule.setContent {
            Column {
                fullScreen?.let { screen ->
                    CompositionLocalProvider(LocalLifecycleOwner provides screen) { VideoSurface(player, Modifier.size(300.dp, 170.dp), FULL, Lifecycle.State.STARTED) }
                }
                CompositionLocalProvider(LocalLifecycleOwner provides library) {
                    if (miniShown) VideoSurface(player, Modifier.size(80.dp, 45.dp), MINI, Lifecycle.State.RESUMED)
                }
            }
        }
        fun wide(): Int { val v = current; assertNotNull("a picture should be attached", v); return v!!.width }
        val fullWidth = with(rule.density) { 300.dp.roundToPx() }
        val miniWidth = with(rule.density) { 80.dp.roundToPx() }

        // First play: the Library pauses, the full player opens, then the mini player appears underneath.
        library.to(Lifecycle.State.STARTED)
        fullScreen = Screen().apply { to(Lifecycle.State.RESUMED) }
        rule.waitForIdle()
        miniShown = true
        rule.waitForIdle()
        assertEquals("first play shows on the full player, not the mini player underneath", fullWidth, wide())
        library.to(Lifecycle.State.CREATED)
        rule.waitForIdle()
        assertEquals("first play shows on the full player", fullWidth, wide())

        // Minimize, open again, minimize again.
        repeat(2) { round ->
            fullScreen!!.to(Lifecycle.State.STARTED)
            library.to(Lifecycle.State.RESUMED)
            fullScreen!!.to(Lifecycle.State.CREATED)
            fullScreen = null
            rule.waitForIdle()
            assertEquals("round $round: the mini player shows the video", miniWidth, wide())
            library.to(Lifecycle.State.STARTED)
            fullScreen = Screen().apply { to(Lifecycle.State.RESUMED) }
            rule.waitForIdle()
            library.to(Lifecycle.State.CREATED)
            rule.waitForIdle()
            assertEquals("round $round: the full player shows the video", fullWidth, wide())
        }
    }

    private class Screen : LifecycleOwner {
        private val registry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry
        fun to(state: Lifecycle.State) { registry.currentState = state }
    }
}
