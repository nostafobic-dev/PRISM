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

/** beta57 (owner): an upright video after a wide one in full screen gets its own shape, not the wide one's. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Beta57Test {
    private val videoTrack = Tracks(listOf(Tracks.Group(TrackGroup(Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H264).build()),
        false, intArrayOf(C.FORMAT_HANDLED), booleanArrayOf(true))))

    @Test fun aSizeReportedJustBeforeTheSwitchStillCounts() {
        val kind = ScreenKind()
        val wide = VideoSize(1920, 1080)
        val upright = VideoSize(720, 1280)
        // Playing the wide one.
        kind.video("a", tracksChanged = true, sizeChanged = true, tracks = videoTrack, size = wide, named = true, playing = true)
        assertTrue(kind.sizeKnown("a", wide))
        // The upright one's size arrives while "a" is still current…
        kind.video("a", tracksChanged = false, sizeChanged = true, tracks = videoTrack, size = upright, named = true, playing = true)
        // …then the player moves on to "b" with no new size event: not trusted yet, while it's loading.
        kind.video("b", tracksChanged = true, sizeChanged = false, tracks = videoTrack, size = upright, named = true, playing = false)
        assertFalse(kind.sizeKnown("b", upright))
        // Once "b" plays its own picture track, the size is its own (it used to stay a 16:9 guess for good).
        kind.video("b", tracksChanged = false, sizeChanged = false, tracks = videoTrack, size = upright, named = true, playing = true)
        assertTrue(kind.sizeKnown("b", upright))
    }

    @Test fun aSongNeverTakesTheLastVideosSize() {
        val kind = ScreenKind()
        val wide = VideoSize(1920, 1080)
        kind.video("v", tracksChanged = true, sizeChanged = true, tracks = videoTrack, size = wide, named = true, playing = true)
        // A song plays with no picture track: the size left over from the video stays the video's.
        kind.video("song", tracksChanged = true, sizeChanged = false, tracks = Tracks.EMPTY, size = wide, named = false, playing = true)
        assertFalse(kind.sizeKnown("song", wide))
    }
}
