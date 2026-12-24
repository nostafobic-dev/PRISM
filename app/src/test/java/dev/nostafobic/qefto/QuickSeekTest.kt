package dev.nostafobic.qefto

import android.os.Handler
import android.os.Looper
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.PlayerId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy

/** 2.1.1 (N-390): the order of a swipe's jumps, on a player that only writes down what it's told ([FilmPlayerTest] has a real one). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class QuickSeekTest {
    private val told = mutableListOf<Long>()
    private var position = 10_000L
    private var scrubbing = false
    private var item = MediaItem.fromUri("file:///sdcard/film.mkv")
    private var buffered = 30_000L
    private var settled = 0
    private val player = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(ExoPlayer::class.java)) { _, method, args ->
        when (method.name) {
            "seekTo" -> { position = args.last() as Long; told += position; null }
            "isScrubbingModeEnabled" -> scrubbing
            "setScrubbingModeEnabled" -> { scrubbing = args[0] as Boolean; null }
            "getCurrentPosition" -> position
            "getBufferedPosition" -> buffered
            "getDuration" -> 100_000L
            "getPlaybackState" -> Player.STATE_READY
            "isCurrentMediaItemSeekable" -> true
            "getVideoFormat" -> Format.Builder().build()
            "getCurrentMediaItem" -> item
            else -> null
        }
    } as ExoPlayer
    private val quick = QuickSeek(player, Handler(Looper.getMainLooper())) { settled++ }
    private fun picture() = quick.onRenderedFirstFrame()
    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))

    @Test fun oneJumpAtATimeAndTheNextGoesToWhereTheFingerIs() {
        quick.follow(11_000); quick.follow(12_000); quick.follow(13_000)
        assertEquals("the next waits for the first's picture", listOf(11_000L), told)
        picture()
        assertEquals("and skips what the finger has passed", listOf(11_000L, 13_000L), told)
        assertTrue(quick.jump(14_000))
        picture()
        assertEquals(listOf(11_000L, 13_000L, 14_000L), told)
        assertTrue("still on its way", scrubbing)
        assertEquals(14_000L, quick.target)
        picture()
        assertFalse(scrubbing); assertNull(quick.target); assertEquals(1, settled)
        assertEquals("nothing twice", 3, told.size)
    }

    @Test fun theNextSwipeCarriesOn() {
        quick.jump(12_000)
        quick.follow(13_000)
        picture()
        assertTrue("a finger down again: not over", scrubbing)
        assertEquals(listOf(12_000L, 13_000L), told)
        picture()
        assertTrue("it waits for the finger", scrubbing); assertEquals(0, settled)
        quick.jump(13_000)
        assertFalse(scrubbing); assertEquals(1, settled)
    }

    @Test fun aPictureThatDoesntComeHoldsNothingUp() {
        quick.jump(12_000)
        pass(QuickSeek.LATE_MS + 50)
        assertFalse(scrubbing); assertNull(quick.target)
        assertEquals(listOf(12_000L), told)
        // With the finger down, on to where it is.
        quick.follow(20_000); quick.follow(25_000)
        pass(QuickSeek.LATE_MS + 50)
        assertEquals(listOf(12_000L, 20_000L, 25_000L), told)
        assertTrue(scrubbing)
        // The last place before the picture was late is still where it ends.
        quick.jump(26_000)
        pass(QuickSeek.LATE_MS + 50)
        assertEquals(26_000L, told.last()); assertFalse(scrubbing)
    }

    @Test fun aSwipeGivenUpGoesBack() {
        quick.follow(15_000); picture()
        quick.letGo(10_000); picture()
        assertEquals(10_000L, position); assertFalse(scrubbing)
        // The screen went away: it stays where it is and plays.
        quick.follow(16_000)
        quick.letGo(null)
        assertFalse(scrubbing); assertNull(quick.target); assertEquals(16_000L, position)
        // Nothing was swiped: nothing happens.
        val before = told.size
        quick.letGo(10_000)
        assertEquals(before, told.size)
    }

    @Test fun aVideoFromTheNetworkMovesThisWayOnlyWithinWhatsLoaded() {
        item = MediaItem.fromUri("qefto-cloud://film/1")
        quick.follow(50_000)
        assertEquals(emptyList<Long>(), told)
        assertFalse("past it, the player jumps as before", quick.jump(50_000))
        assertFalse(quick.jump(5_000))
        assertTrue(quick.jump(20_000))
        picture()
        assertFalse(scrubbing)
        assertTrue(QuickSeek.onPhone(MediaItem.fromUri("content://media/1"))); assertTrue(QuickSeek.onPhone(MediaItem.fromUri("file:///a.mp4")))
        assertFalse(QuickSeek.onPhone(MediaItem.fromUri("https://a/b.mp4"))); assertFalse(QuickSeek.onPhone(null))
    }

    @Test fun theVeryEndIsThePlayersOwn() {
        assertFalse("no picture comes up there", quick.jump(99_900))
        assertFalse(scrubbing)
    }

    @Test fun anotherFileStartsAfresh() {
        quick.follow(20_000)
        quick.onMediaItemTransition(null, Player.MEDIA_ITEM_TRANSITION_REASON_SEEK)
        assertFalse(scrubbing); assertNull(quick.target)
        pass(QuickSeek.LATE_MS + 50)
        assertEquals("the late jump is forgotten", listOf(20_000L), told)
    }

    @Test fun theDecoderStaysOpenAndTheLastSecondsStayInMemory() {
        assertEquals("a film that says its frame rate: Media3's own", 48f, QuickRenderers.plainRate(48f, true, 1f))
        assertEquals("one that doesn't: a plain speed, only once it was raised", 120f, QuickRenderers.plainRate(-1f, true, 2f))
        assertEquals(-1f, QuickRenderers.plainRate(-1f, false, 1f))
        assertEquals(PlayerBuffer.BEHIND_MS * 1_000, PlayerBuffer(96 shl 20).getBackBufferDurationUs(PlayerId.UNSET))
        assertTrue(PlayerBuffer(56 shl 20).retainBackBufferFromKeyframe(PlayerId.UNSET))
        assertEquals("a phone with little memory keeps what's ahead", 0L, PlayerBuffer(32 shl 20).getBackBufferDurationUs(PlayerId.UNSET))
    }

}
