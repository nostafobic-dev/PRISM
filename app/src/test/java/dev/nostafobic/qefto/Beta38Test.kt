package dev.nostafobic.qefto

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * beta38: the owner's recording showed a video opening on the music screen for a moment. A MediaController handed new
 * items keeps the last item's tracks and picture size until the new file is read, so [ScreenKind] trusts them only
 * once they were reported for the current item.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Beta38Test {
    private val audio = tracks(MimeTypes.AUDIO_AAC)
    private val film = tracks(MimeTypes.VIDEO_H264, MimeTypes.AUDIO_AAC)
    private val wide = VideoSize(1920, 1080)

    @Test fun aVideoTappedAfterASongOpensOnTheVideoScreen() {
        val kind = ScreenKind()
        kind.trustAll("song")
        assertFalse(kind.video("song", tracksChanged = true, sizeChanged = false, tracks = audio, size = VideoSize.UNKNOWN, named = false))
        // The video is handed over: the controller still reports the song's tracks (no tracks event yet).
        assertTrue("stale song tracks must not show the music screen",
            kind.video("clip", tracksChanged = false, sizeChanged = false, tracks = audio, size = VideoSize.UNKNOWN, named = true))
        // The player starts on it (no tracks yet), then reads it, then draws its first frame.
        assertTrue(kind.video("clip", tracksChanged = true, sizeChanged = false, tracks = Tracks.EMPTY, size = VideoSize.UNKNOWN, named = true))
        assertTrue(kind.video("clip", tracksChanged = true, sizeChanged = false, tracks = film, size = VideoSize.UNKNOWN, named = true))
        assertTrue(kind.video("clip", tracksChanged = false, sizeChanged = true, tracks = film, size = wide, named = true))
        assertTrue(kind.sizeKnown("clip", wide))
    }

    @Test fun aSongTappedAfterAVideoOpensOnTheMusicScreen() {
        val kind = ScreenKind()
        kind.trustAll("clip")
        assertTrue(kind.video("clip", tracksChanged = true, sizeChanged = true, tracks = film, size = wide, named = true))
        // The song is handed over while the video's tracks and size are still reported.
        assertFalse(kind.video("song", tracksChanged = false, sizeChanged = false, tracks = film, size = wide, named = false))
        assertFalse("the screen must not turn to the last video's shape", kind.sizeKnown("song", wide))
        assertFalse(kind.video("song", tracksChanged = true, sizeChanged = false, tracks = Tracks.EMPTY, size = wide, named = false))
        assertFalse(kind.video("song", tracksChanged = true, sizeChanged = false, tracks = audio, size = wide, named = false))
    }

    @Test fun aVideoTappedAfterClosingTheMiniPlayerOpensOnTheVideoScreen() {
        // The recorded case: the mini player was closed (nothing loaded), then a video was tapped.
        assertTrue(ScreenKind().video("clip", tracksChanged = false, sizeChanged = false, tracks = Tracks.EMPTY, size = VideoSize.UNKNOWN, named = true))
    }

    @Test fun joiningAPlayingVideoTrustsWhatThePlayerReports() {
        val kind = ScreenKind()
        kind.trustAll("clip")
        assertTrue(kind.video("clip", tracksChanged = false, sizeChanged = false, tracks = film, size = wide, named = false))
        assertTrue(kind.sizeKnown("clip", wide))
    }

    @Test fun aVideoWhoseNameSaysNothingTurnsToVideoOnceRead() {
        val kind = ScreenKind()
        assertFalse(kind.video("x", tracksChanged = false, sizeChanged = false, tracks = Tracks.EMPTY, size = VideoSize.UNKNOWN, named = false))
        assertTrue(kind.video("x", tracksChanged = true, sizeChanged = false, tracks = film, size = VideoSize.UNKNOWN, named = false))
    }

    private fun tracks(vararg mimes: String) = Tracks(mimes.map { mime ->
        Tracks.Group(TrackGroup(Format.Builder().setSampleMimeType(mime).build()), false, intArrayOf(C.FORMAT_HANDLED), booleanArrayOf(true))
    })
}
