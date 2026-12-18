package dev.nostafobic.qefto

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * beta48 (owner's recording of beta47): dragging the floating video box down flashed the old song bar for a frame,
 * because stop() clears the video tracks while the shell still draws the mini player sliding away.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Beta48Test {
    private val box = MiniState(title = "Dark S01E01", playing = true, video = true, aspect = 9f / 16)

    @Test fun aClosingVideoStaysTheBox() {
        val exo = ExoPlayer.Builder(ApplicationProvider.getApplicationContext()).build()
        try {
            // After stop() + clearMediaItems(): idle, nothing queued, no tracks.
            exo.setMediaItem(MediaItem.fromUri("content://media/1")); exo.stop(); exo.clearMediaItems()
            assertEquals(Player.STATE_IDLE, exo.playbackState)
            assertFalse(MiniState.of(exo).video)
            val next = MiniState.next(box, exo)
            assertTrue(next.video)
            assertEquals(9f / 16, next.aspect)
            assertEquals("Dark S01E01", next.title)
            assertFalse(next.playing)
        } finally { exo.release() }
    }

    @Test fun aSongStaysTheBar() {
        val exo = ExoPlayer.Builder(ApplicationProvider.getApplicationContext()).build()
        try {
            assertFalse(MiniState.next(MiniState(title = "Song", video = false), exo).video)
        } finally { exo.release() }
    }
}
