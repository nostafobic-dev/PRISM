package dev.nostafobic.qefto

import android.graphics.SurfaceTexture
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.net.Uri
import android.os.Looper
import android.view.Surface
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.text.CueGroup
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.MediaCodecInfoBuilder
import org.robolectric.shadows.ShadowMediaCodec
import org.robolectric.shadows.ShadowMediaCodecList
import java.io.File

/**
 * 2.1.1, the owner's two about films: "I play long video from continue watching. Both, from cloud and files side" (it stopped
 * at once; N-391) and "while swiping multiple times, the video stucks" (N-390). A real player, media session and controller,
 * as the playback service and the player's screen have them.
 *
 * Files made for this: film-pictures.mkv (picture subtitles as on a Blu-ray, 10 minutes, no index), film-text.mp4 (an MP4's
 * text subtitles), film.mp4 (90 s, a whole picture only every 10 s, as films have) and the same as MKVs: film-second.mkv
 * (its index named only by a second table, as programs that change a title leave it), film-unnamed.mkv (an index that no
 * table names) and film-none.mkv (none; its clusters are 3 s, so most begin between two whole pictures).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = android.app.Application::class)
class FilmPlayerTest {
    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private lateinit var player: ExoPlayer
    private lateinit var quick: QuickSeek
    private lateinit var session: MediaSession
    private lateinit var controller: MediaController
    private var settled = 0

    @Before fun open() {
        val level = MediaCodecInfo.CodecProfileLevel().apply { profile = MediaCodecInfo.CodecProfileLevel.AVCProfileHigh; level = MediaCodecInfo.CodecProfileLevel.AVCLevel52 }
        ShadowMediaCodecList.addCodec(MediaCodecInfoBuilder.newBuilder().setName("test.avc").setCapabilities(
            MediaCodecInfoBuilder.CodecCapabilitiesBuilder.newBuilder().setMediaFormat(MediaFormat.createVideoFormat("video/avc", 1920, 1080))
                .setProfileLevels(arrayOf(level)).setColorFormats(intArrayOf(MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)).build()).build())
        ShadowMediaCodec.addDecoder("test.avc", ShadowMediaCodec.CodecConfig(100_000, 100_000) { from, to -> to.put(from) })
        player = ExoPlayer.Builder(context, QuickRenderers(context))
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(context), QeftoExtractors()))
            .setTrackSelector(OwnTracks(context))
            .setLoadControl(PlayerBuffer(96 shl 20))
            .build()
        quick = QuickSeek(player) { settled++ }.also(player::addListener)
        player.addListener(PlayerSubtitles.AutoOn(player, { null }, { listOf("en") }))
        session = MediaSession.Builder(context, player).setId("films").build()
        val link = MediaController.Builder(context, session.token).buildAsync()
        assertTrue(steps { link.isDone })
        controller = link.get()
        player.setVideoSurface(Surface(SurfaceTexture(1)))
    }

    @After fun close() { quick.release(); controller.release(); session.release(); player.release(); ShadowMediaCodec.clearCodecs(); ShadowMediaCodecList.reset() }

    private fun media(path: String): MediaItem = Uri.fromFile(File(javaClass.getResource(path)!!.toURI())).let { uri ->
        MediaItem.Builder().setUri(uri).setMediaId(path).setMediaMetadata(MediaMetadata.Builder().setTitle(path).build()).build()
    }

    /** 20 ms steps until [done] (the player works on its own threads: bounded by 30 s of real time), or [ms] of them. */
    private fun steps(ms: Int = Int.MAX_VALUE, done: () -> Boolean = { false }): Boolean {
        val deadline = System.nanoTime() + 30_000_000_000L
        var gone = 0
        while (gone < ms && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20)); Thread.sleep(3); gone += 20
            if (done()) return true
        }
        return false
    }

    /** What the player's screen does with a file: its own settings of the tracks, the file, and on from [at]. */
    private fun openFile(path: String, at: Long) {
        controller.trackSelectionParameters = audioOnly(controller.trackSelectionParameters, false)
        controller.setMediaItem(media(path), at)
        controller.prepare(); controller.play()
    }

    private fun subtitles(path: String, at: Long, times: Int = 3) {
        repeat(times) { n ->
            var shown: CueGroup? = null
            val watch = object : Player.Listener { override fun onCues(cueGroup: CueGroup) { if (cueGroup.cues.isNotEmpty()) shown = cueGroup } }
            player.addListener(watch)
            openFile(path, at)
            steps { shown != null || player.playerError != null }
            assertNull("$path, opened ${n + 1} times: ${player.playerError?.cause}", player.playerError)
            assertNotNull("its subtitles show", shown)
            assertTrue("from where it was: ${player.currentPosition}", player.currentPosition in at..at + 8_000)
            assertTrue("and it plays on", steps(2_000) { player.isPlaying })
            player.removeListener(watch)
            controller.stop(); controller.clearMediaItems()
            steps(100)
        }
    }

    @Test fun aLongFilmWithPictureSubtitlesOpensAgainAndAgain() = subtitles("/subs/film-pictures.mkv", 300_000)
    @Test fun soDoesAnMp4WithTextSubtitles() = subtitles("/subs/film-text.mp4", 200_000)
    @Test fun andAShortVideo() = subtitles("/subs/subonly-default.mkv", 0)

    @Test fun aSubtitlePickedByHandPlaysToo() {
        openFile("/subs/film-pictures.mkv", 300_000)
        assertTrue(steps { controller.currentTracks.groups.any { it.type == C.TRACK_TYPE_TEXT } })
        // Off, then on again, as Audio and subtitles does it.
        controller.trackSelectionParameters = controller.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        assertTrue("off", steps(2_000) { player.currentCues.cues.isEmpty() })
        val group = controller.currentTracks.groups.first { it.type == C.TRACK_TYPE_TEXT }
        controller.trackSelectionParameters = controller.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0)).build()
        assertTrue(steps { player.currentCues.cues.any { it.bitmap != null } || player.playerError != null })
        steps(6_000)
        assertNull("${player.playerError?.cause}", player.playerError)
    }

    /** Opens [path] at [at] and gives the time of the first picture that shows, and the one after a jump to [then]. */
    private fun firstPictures(path: String, at: Long, then: Long): Pair<Long, Long> {
        val shown = java.util.concurrent.ConcurrentLinkedQueue<Long>()
        player.setVideoFrameMetadataListener { timeUs, _, _, _ -> shown += timeUs / 1000 }
        controller.setMediaItem(media(path), at); controller.prepare()
        assertTrue(steps { shown.isNotEmpty() || player.playerError != null })
        val first = shown.first()
        shown.clear()
        player.seekTo(then)
        assertTrue(steps { shown.isNotEmpty() || player.playerError != null })
        assertNull("${player.playerError?.cause}", player.playerError)
        return first to shown.first()
    }

    /** The picture asked for shows first, not the next whole one, seconds on (they're 10 s apart; clusters are 3 s). The test's decoder gives pictures as stored, up to 3 out of order. */
    private fun atOnce(path: String) = firstPictures(path, 47_000, 78_500).let { (first, second) ->
        assertTrue("$path: opened at 47 s, $first ms showed", first in 46_950..47_200)
        assertTrue("$path: jumped to 78.5 s, $second ms showed", second in 78_450..78_700)
    }
    @Test fun aFilmWhoseIndexIsInASecondTableJumpsStraightThere() = atOnce("/player/film-second.mkv")
    @Test fun soDoesOneWhoseIndexNoTableNames() = atOnce("/player/film-unnamed.mkv")
    @Test fun oneWithoutAnIndexStillShowsTheMomentAsked() = atOnce("/player/film-none.mkv")

    private fun film(at: Long = 0) {
        controller.setMediaItem(media("/player/film.mp4"), at); controller.prepare(); controller.play()
        assertTrue(steps { player.isPlaying })
        steps(400)
    }

    @Test fun swipeAfterSwipeTheFilmGoesWhereTheFingerIsAndPlaysOn() {
        film()
        var errors: PlaybackException? = null
        player.addListener(object : Player.Listener { override fun onPlayerError(error: PlaybackException) { errors = error } })
        var place = player.currentPosition
        repeat(5) {
            // A swipe: 300 ms, 6 seconds of film, then the finger leaves and the next one follows at once.
            repeat(15) { place += 400; quick.follow(place); steps(20) }
            assertTrue("the picture follows the finger: ${player.currentPosition} of $place", player.currentPosition > place - 5_000)
            assertTrue(quick.jump(place))
            steps(60)
        }
        assertTrue("it plays on", steps(3_000) { player.isPlaying })
        assertNull(errors)
        assertNull("nothing left to do", quick.target)
        assertFalse(player.isScrubbingModeEnabled)
        assertTrue("from where the last swipe ended: ${player.currentPosition}, $place", player.currentPosition in place - 50..place + 1_500)
        val then = player.currentPosition
        steps(2_000)
        assertTrue("and keeps playing: ${player.currentPosition}", player.currentPosition - then in 1_500..2_500)
        assertEquals("the sound and the subtitles are wanted again", emptySet<Int>(), player.trackSelectionParameters.disabledTrackTypes)
    }

    @Test fun aSwipeBackGoesBackAndPlaysOn() {
        film(60_000)
        listOf(55_000L, 48_000L, 31_000L).forEach { to ->
            quick.follow(to + 1_000); steps(40)
            assertTrue(quick.jump(to))
            assertTrue(steps(3_000) { player.isPlaying })
            assertTrue("$to: ${player.currentPosition}", player.currentPosition in to - 50..to + 1_500)
        }
        assertEquals(3, settled)
    }

    @Test fun aPausedFilmShowsTheNewPlaceAndStaysPaused() {
        film()
        controller.pause(); steps(100)
        quick.follow(20_000); steps(200); assertTrue(quick.jump(21_000))
        assertTrue(steps(3_000) { !player.isScrubbingModeEnabled })
        steps(500)
        assertFalse(player.isPlaying)
        assertEquals(21_000f, player.currentPosition.toFloat(), 60f)
    }
}
