package dev.nostafobic.qefto

import android.content.Intent
import android.content.res.Configuration
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.net.Uri
import android.os.Looper
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.MediaCodecInfoBuilder
import org.robolectric.shadows.ShadowMediaCodec
import org.robolectric.shadows.ShadowMediaCodecList
import java.io.File

/**
 * 2.2.0, the owner's recording: a video floating in its pop-up window (picture-in-picture) also stood in the app's bar; ✕
 * there emptied the player, and the window opened as a song screen that did nothing. The player's own screen, with a real
 * player, media session and controller behind it; Android's part (the window, its ✕) is played by hand.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class PopUp220Test {
    private val context get() = RuntimeEnvironment.getApplication()
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaSession
    private lateinit var controller: MediaController
    private var screen: ActivityController<PlayerActivity>? = null

    private fun link(future: ListenableFuture<MediaController>?) = PlayerLink::class.java.getDeclaredField("future").apply { isAccessible = true }.set(PlayerLink, future)

    @Before fun open() {
        val level = MediaCodecInfo.CodecProfileLevel().apply { profile = MediaCodecInfo.CodecProfileLevel.AVCProfileHigh; level = MediaCodecInfo.CodecProfileLevel.AVCLevel52 }
        ShadowMediaCodecList.addCodec(MediaCodecInfoBuilder.newBuilder().setName("test.avc").setCapabilities(
            MediaCodecInfoBuilder.CodecCapabilitiesBuilder.newBuilder().setMediaFormat(MediaFormat.createVideoFormat("video/avc", 1920, 1080))
                .setProfileLevels(arrayOf(level)).setColorFormats(intArrayOf(MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)).build()).build())
        ShadowMediaCodec.addDecoder("test.avc", ShadowMediaCodec.CodecConfig(100_000, 100_000) { from, to -> to.put(from) })
        player = ExoPlayer.Builder(context).setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(context), QeftoExtractors())).build()
        session = MediaSession.Builder(context, player).setId("popup").build()
        val building = MediaController.Builder(context, session.token).buildAsync()
        until("a controller") { building.isDone }
        controller = building.get()
        // The app's shared connection, which the playback service would give.
        link(Futures.immediateFuture(controller))
    }

    @After fun close() {
        runCatching { screen?.pause()?.stop()?.destroy() }
        link(null); PlayerLink::class.java.getDeclaredField("users").apply { isAccessible = true }.set(PlayerLink, 0)
        controller.release(); session.release(); player.release(); ShadowMediaCodec.clearCodecs(); ShadowMediaCodecList.reset()
    }

    private fun steps(ms: Int) { var gone = 0; while (gone < ms) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20)); Thread.sleep(2); gone += 20 } }
    private fun until(what: String, met: () -> Boolean) {
        val end = System.nanoTime() + 20_000_000_000L
        while (!met()) { assertTrue(what, System.nanoTime() < end); steps(20) }
    }

    private fun file(path: String) = Uri.fromFile(File(javaClass.getResource(path)!!.toURI()))
    private fun asks(vararg paths: String) = Intent(context, PlayerActivity::class.java).apply {
        if (paths.isNotEmpty()) putParcelableArrayListExtra("uris", ArrayList(paths.map(::file))).putStringArrayListExtra("names", ArrayList(paths.map { it.substringAfterLast('/') }))
    }

    private val activity get() = screen!!.get()
    private fun window(floats: Boolean) {
        org.robolectric.shadows.ShadowActivity::class.java.getDeclaredField("isInPictureInPictureMode").apply { isAccessible = true }.setBoolean(shadowOf(activity), floats)
        activity.onPictureInPictureModeChanged(floats, Configuration(activity.resources.configuration))
    }

    /** A video on the player's screen, then in its pop-up window. */
    private fun floating(vararg paths: String = arrayOf(FILM, SECOND)) {
        screen = Robolectric.buildActivity(PlayerActivity::class.java, asks(*paths)).setup()
        until("it plays") { controller.isPlaying }
        assertFalse(PlayerActivity.floating.value)
        // The top bar's button: the app's page comes back under the window from here on.
        until("its picture is known") { PlayerActivity::class.java.getDeclaredMethod("enterPip").apply { isAccessible = true }.invoke(activity); activity.isInPictureInPictureMode }
        assertTrue("from the tap", PlayerActivity.floating.value)
        screen!!.pause(); window(true); steps(200)
        assertTrue("the app's bar leaves it to the window", PlayerActivity.floating.value)
        assertFalse(activity.isFinishing)
    }

    @Test fun `emptied from elsewhere, the window goes too`() {
        floating()
        controller.stop(); controller.clearMediaItems(); steps(200)
        assertTrue("no song screen with nothing in it", activity.isFinishing)
    }

    @Test fun `large again, it plays on`() {
        floating()
        window(false); screen!!.resume(); steps(300)
        assertFalse(activity.isFinishing); assertEquals(2, controller.mediaItemCount); assertTrue(controller.isPlaying)
        // Home, with the video paused: then the app's bar is its way back.
        controller.pause(); screen!!.pause().stop(); steps(100)
        assertFalse(activity.isFinishing); assertFalse(PlayerActivity.floating.value); assertEquals(2, controller.mediaItemCount)
    }

    /** The window's own ✕: the screen has stopped when Android says the window is gone, or stops right after. */
    @Test fun `closed by its own X, the video ends with it`() {
        floating()
        screen!!.stop(); window(false); steps(200)
        assertTrue(activity.isFinishing); assertEquals(0, controller.mediaItemCount)
    }
    @Test fun `also where the screen stops a moment later`() {
        floating()
        window(false); assertEquals("not known yet", 2, controller.mediaItemCount)
        screen!!.stop(); steps(200)
        assertTrue(activity.isFinishing); assertEquals(0, controller.mediaItemCount)
    }
    @Test fun `or is just taken away`() {
        floating()
        activity.finish(); screen!!.stop().destroy(); screen = null; steps(200)
        assertEquals(0, controller.mediaItemCount); assertFalse(PlayerActivity.floating.value)
    }

    /** The phone's screen goes dark, or another app opens over it: the window is still there. */
    @Test fun `the phone locked, it stays`() {
        floating()
        screen!!.stop(); steps(200)
        assertFalse(activity.isFinishing); assertEquals(2, controller.mediaItemCount); assertTrue(PlayerActivity.floating.value)
    }

    @Test fun `another file opened while it floats plays`() {
        floating(FILM)
        screen!!.newIntent(asks(OTHER)); window(false); screen!!.resume()
        until("the new one") { controller.currentMediaItem?.mediaId == file(OTHER).toString() }
        until("plays") { controller.isPlaying }
        assertEquals(1, controller.mediaItemCount); assertFalse(activity.isFinishing)
    }

    @Test fun `opened again with nothing new, what plays stays`() {
        floating()
        val at = controller.currentMediaItem?.mediaId
        screen!!.newIntent(asks()); window(false); screen!!.resume(); steps(300)
        assertEquals(at, controller.currentMediaItem?.mediaId); assertEquals(2, controller.mediaItemCount); assertFalse(activity.isFinishing)
    }

    @Test fun `opened with nothing at all, it closes`() {
        screen = Robolectric.buildActivity(PlayerActivity::class.java, asks()).setup(); steps(100)
        assertTrue(activity.isFinishing)
    }

    @Test fun `closed with the player's own X, as before`() {
        screen = Robolectric.buildActivity(PlayerActivity::class.java, asks(FILM)).setup()
        until("it plays") { controller.isPlaying }
        activity.onBackPressedDispatcher.onBackPressed(); steps(100)
        assertTrue(activity.isFinishing); assertEquals(Player.STATE_IDLE, controller.playbackState); assertEquals(0, controller.mediaItemCount)
    }

    private companion object { const val FILM = "/player/film.mp4"; const val SECOND = "/subs/film-text.mp4"; const val OTHER = "/player/film-second.mkv" }
}
