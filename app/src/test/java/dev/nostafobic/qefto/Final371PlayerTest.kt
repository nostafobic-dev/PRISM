package dev.nostafobic.qefto

import android.graphics.SurfaceTexture
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.net.Uri
import android.os.Looper
import android.view.Surface
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.MediaCodecInfoBuilder
import org.robolectric.shadows.ShadowMediaCodec
import org.robolectric.shadows.ShadowMediaCodecList
import java.io.File

/**
 * 2.1.0 (371), point 12 (the owner: Play during Up next's countdown played the next video, with the picture squeezed): a
 * real player and media session, a wide video (240 × 100) and then an upright one (90 × 160), a second each.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class Final371PlayerTest {
    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private lateinit var player: ExoPlayer
    private lateinit var upNext: UpNext
    private lateinit var session: MediaSession
    private lateinit var controller: MediaController

    @Before fun open() {
        // Robolectric has no decoder of its own: one that hands the pictures through, so their size is really reported.
        val level = MediaCodecInfo.CodecProfileLevel().apply { profile = MediaCodecInfo.CodecProfileLevel.AVCProfileHigh; level = MediaCodecInfo.CodecProfileLevel.AVCLevel52 }
        ShadowMediaCodecList.addCodec(MediaCodecInfoBuilder.newBuilder().setName("test.avc").setCapabilities(
            MediaCodecInfoBuilder.CodecCapabilitiesBuilder.newBuilder().setMediaFormat(MediaFormat.createVideoFormat("video/avc", 1920, 1080))
                .setProfileLevels(arrayOf(level)).setColorFormats(intArrayOf(MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)).build()).build())
        ShadowMediaCodec.addDecoder("test.avc", ShadowMediaCodec.CodecConfig(100_000, 100_000) { from, to -> to.put(from) })
        player = ExoPlayer.Builder(context).build()
        upNext = UpNext(player).also(player::addListener)
        session = MediaSession.Builder(context, upNext.controls).setId("final371").build()
        // As the player's screens, the song bar and the pop-up window reach it; the notification goes through the session too.
        val link = MediaController.Builder(context, session.token).buildAsync()
        assertTrue(steps { link.isDone })
        controller = link.get()
        player.setVideoSurface(Surface(SurfaceTexture(1)))
        controller.setMediaItems(listOf(media("wide.mp4"), media("upright.mp4")))
        controller.prepare(); controller.play()
    }

    @After fun close() { controller.release(); session.release(); upNext.release(); player.release(); ShadowMediaCodec.clearCodecs(); ShadowMediaCodecList.reset() }

    private fun media(name: String): MediaItem = Uri.fromFile(File(javaClass.getResource("/player/$name")!!.toURI())).let { uri ->
        MediaItem.Builder().setUri(uri).setMediaId(name).setMediaMetadata(MediaMetadata.Builder().setTitle(name).build()).build()
    }

    /** 20 ms steps until [done] (the player decodes on its own thread: bounded by 30 s of real time), or [ms] of them. */
    private fun steps(ms: Int = Int.MAX_VALUE, done: () -> Boolean = { false }): Boolean {
        val deadline = System.nanoTime() + 30_000_000_000L
        var gone = 0
        while (gone < ms && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20)); Thread.sleep(3); gone += 20
            if (done()) return true
        }
        return false
    }

    private fun toTheEnd() {
        assertTrue("Up next shows at the end", steps { UpNext.card.value != null })
        assertEquals("wide.mp4", player.currentMediaItem?.mediaId)
        // A moment after stopping there the player lets go of its picture.
        assertTrue("0 × 0 is reported", steps { controller.videoSize.width == 0 })
    }

    @Test fun playAtTheEndStartsTheSameVideoAgain() {
        toTheEnd()
        controller.play()
        assertTrue("it plays", steps { player.isPlaying })
        assertNull("the card is closed", UpNext.card.value)
        assertEquals("the same video", "wide.mp4", player.currentMediaItem?.mediaId)
        assertTrue("from its start: ${player.currentPosition}", player.currentPosition < 600)
        // And it ends as it did the first time, with the countdown leading on to the next one.
        assertTrue(steps { UpNext.card.value != null })
        assertEquals("wide.mp4", player.currentMediaItem?.mediaId)
        assertTrue("the countdown goes on to the next", steps { player.currentMediaItem?.mediaId == "upright.mp4" })
        assertTrue(steps { player.isPlaying })
    }

    @Test fun playAfterCancelStartsTheSameVideoToo() {
        toTheEnd()
        upNext.cancel()
        steps(300)
        controller.playWhenReady = true
        assertTrue(steps { player.isPlaying })
        assertEquals("wide.mp4", player.currentMediaItem?.mediaId)
        assertTrue(player.currentPosition < 600)
    }

    @Test fun nextAndPlayNowStillGoOn() {
        toTheEnd()
        controller.seekToNext()
        assertTrue(steps { player.currentMediaItem?.mediaId == "upright.mp4" })
        assertNull(UpNext.card.value)
        assertTrue("and it plays, as the countdown would have", steps { player.isPlaying })
        controller.seekTo(0, 0); controller.play()
        toTheEnd()
        upNext.playNext()
        assertTrue(steps { player.currentMediaItem?.mediaId == "upright.mp4" && player.isPlaying })
    }

    @Test fun aSeekBackAndAPauseHalfwayPlayOnFromThere() {
        toTheEnd()
        controller.seekTo(700)
        steps(100)
        assertNull(UpNext.card.value)
        controller.play()
        assertTrue(steps { player.isPlaying })
        assertTrue("from where it was put: ${player.currentPosition}", player.currentPosition >= 700)
        controller.pause()
        steps(100)
        val at = player.currentPosition
        controller.play()
        assertTrue(steps { player.isPlaying })
        assertTrue(player.currentPosition >= at)
    }

    /** What squeezed the picture: at the end the player lets go of its picture and says its size is 0 × 0. */
    @Test fun theEndedVideoKeepsItsShape() {
        val kind = ScreenKind()
        val shapes = LinkedHashMap<String, MutableList<VideoSize?>>()
        var mini = MiniState()
        val minis = ArrayList<Pair<String?, Float>>()
        controller.addListener(object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                val id = p.currentMediaItem?.mediaId ?: return
                kind.video(id, events.contains(Player.EVENT_TRACKS_CHANGED), events.contains(Player.EVENT_VIDEO_SIZE_CHANGED) || events.contains(Player.EVENT_RENDERED_FIRST_FRAME),
                    p.currentTracks, p.videoSize, named = true, playing = p.isPlaying && p.playbackState == Player.STATE_READY)
                shapes.getOrPut(id) { ArrayList() } += kind.sizeOf(id, p.videoSize)
                mini = MiniState.next(mini, p)
                minis += id to mini.aspect
            }
        })
        toTheEnd()
        val wide = shapes.getValue("wide.mp4").dropWhile { it == null }
        assertTrue(wide.isNotEmpty())
        wide.forEach { assertNotNull("once known, its shape stays known", it); assertEquals(240, it!!.width); assertEquals(100, it.height) }
        assertEquals("the song bar's picture keeps its shape too", 2.4f, mini.aspect, 0.01f)
        controller.play()
        assertTrue(steps { player.isPlaying })
        steps(200)
        shapes.getValue("wide.mp4").dropWhile { it == null }.forEach { assertEquals(240, it?.width) }
        // The next one takes its own shape, never this one's.
        assertTrue(steps { player.currentMediaItem?.mediaId == "upright.mp4" && player.isPlaying })
        steps(300)
        shapes.getValue("upright.mp4").filterNotNull().let { all -> assertTrue(all.isNotEmpty()); all.forEach { assertEquals(90, it.width) } }
        assertTrue(minis.last { it.first == "upright.mp4" }.second < 1f)
    }
}
