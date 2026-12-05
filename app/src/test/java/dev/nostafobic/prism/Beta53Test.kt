package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.design.DrawnCheck
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.StateDot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileInputStream

/**
 * beta53 (owner's Hub list): a broadcast's audio tracks and subtitles for browsers ([MediaTracks]), videos added while
 * it's on ([Broadcast.add]), videos only ([BroadcastMedia.isVideo]), and the drawn check ([DrawnCheck]).
 * Pictures: app/build/screenshots/beta53-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta53Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val probe = """
        {"streams":[
          {"index":0,"codec_name":"hevc","codec_type":"video","disposition":{"default":1,"attached_pic":0}},
          {"index":1,"codec_name":"eac3","codec_type":"audio","channels":6,"disposition":{"default":1},"tags":{"language":"hin","title":"Hindi Studio Dub"}},
          {"index":2,"codec_name":"aac","codec_type":"audio","channels":2,"disposition":{"default":0},"tags":{"language":"eng"}},
          {"index":3,"codec_name":"subrip","codec_type":"subtitle","disposition":{"default":0},"tags":{"language":"eng"}},
          {"index":4,"codec_name":"hdmv_pgs_subtitle","codec_type":"subtitle","disposition":{"default":0},"tags":{"language":"ger","title":"Forced"}},
          {"index":5,"codec_name":"mjpeg","codec_type":"video","disposition":{"attached_pic":1}}
        ],"format":{"duration":"3091.5"}}
    """.trimIndent()

    @Test fun tracksAreReadFromFfprobe() {
        val t = MediaTracks.parse(probe)
        assertEquals("hevc", t.videoCodec)
        assertEquals(3_091_500L, t.durationMs)
        assertEquals(listOf("eac3", "aac"), t.audio.map { it.codec })
        assertEquals(0, t.playing?.n)
        assertFalse(t.audio[0].webAudio); assertTrue(t.audio[1].webAudio)
        assertEquals("Hindi · Hindi Studio Dub · 5.1 · E-AC-3", t.audio[0].label("Audio"))
        assertEquals("English · Stereo · AAC", t.audio[1].label("Audio"))
        assertTrue(t.subtitles[0].text); assertFalse(t.subtitles[1].text)
        assertEquals("German · Forced · PGS pictures", t.subtitles[1].label("Subtitles"))
        assertEquals(0, t.json().getInt("original"))
        // Nothing known: still a label.
        assertEquals("Audio 3", MediaTrack(2, "", "und", "").label("Audio"))
    }

    @Test fun languagesHaveNames() {
        assertEquals("Hindi", MediaTrack.languageName("hin"))
        assertEquals("German", MediaTrack.languageName("ger"))
        assertEquals("English", MediaTrack.languageName("en"))
        assertNull(MediaTrack.languageName("und"))
        assertNull(MediaTrack.languageName(""))
    }

    @Test fun anAudioTrackBrowsersCantPlayIsConverted() {
        val t = MediaTracks.parse(probe)
        val hindi = MediaTracks.audioArguments(t, t.audio[0], "/storage/emulated/0/Movies/x.mkv", "/cache/out.mp4.part")
        assertEquals("mp4", hindi[hindi.indexOf("-f") + 1])
        assertTrue(hindi.containsAll(listOf("-map", "0:v:0", "0:a:0", "-c:v", "copy")))
        assertEquals("aac", hindi[hindi.indexOf("-c:a") + 1])
        assertEquals("hvc1", hindi[hindi.indexOf("-tag:v") + 1])
        assertEquals("/cache/out.mp4.part", hindi.last())
        val english = MediaTracks.audioArguments(t, t.audio[1], "pipe:0", "out")
        assertEquals("copy", english[english.indexOf("-c:a") + 1])
        assertEquals("0:a:1", english[english.indexOf("0:v:0") + 2])
        // VP9 goes in Matroska, where Opus is copied as it is.
        val vp9 = MediaTracks("vp9", listOf(MediaTrack(0, "opus", "eng", "")), emptyList(), 1000)
        val args = MediaTracks.audioArguments(vp9, vp9.audio[0], "in", "out")
        assertEquals("matroska", args[args.indexOf("-f") + 1])
        assertEquals("copy", args[args.indexOf("-c:a") + 1])
    }

    @Test fun onlyTextSubtitlesAreWritten() {
        val t = MediaTracks.parse(probe)
        val args = MediaTracks.subtitleArguments(t.subtitles, "pipe:0") { "s${it.n}.vtt" }
        assertTrue("0:s:0" in args)
        assertFalse("0:s:1" in args)
        assertEquals("s0.vtt", args.last())
    }

    private fun item(id: String) = BroadcastItem(id, "$id.mp4", "video/mp4", 10, opener = { FileInputStream(File.createTempFile("b", ".mp4")) })

    @Test fun videosCanBeAddedWhileItsOn() {
        val access = HubAccess()
        val hub = BroadcastHub(access)
        try { hub.add(listOf(item("x"))); fail("Adding before starting should fail") } catch (e: HubError) { assertEquals(409, e.status) }
        val b = hub.start("Movies", listOf(item("a")), otpRequired = false, maxViewers = 4)
        var changes = 0
        hub.changed = { changes++ }
        assertEquals(2, hub.add(listOf(item("b"), item("c"), item("a"))))
        assertEquals(listOf("a", "b", "c"), b.items.map { it.id })
        assertEquals("c", b.item("c").id)
        assertEquals(0, hub.add(listOf(item("b"))))
        assertEquals(1, changes)
        val ended = mutableListOf<String>()
        hub.ended = { ended += it }
        hub.stop()
        assertEquals(listOf(b.id), ended)
        access.close()
    }

    @Test fun broadcastsTakeVideosOnly() {
        assertTrue(BroadcastMedia.isVideo("clip.mp4", "video/mp4"))
        assertTrue(BroadcastMedia.isVideo("Dark.S01E01.mkv", null))
        assertTrue(BroadcastMedia.isVideo("Dark.S01E01.mkv", "application/octet-stream"))
        assertFalse(BroadcastMedia.isVideo("song.mp3", "audio/mpeg"))
        assertFalse(BroadcastMedia.isVideo("song.m4a", null))
        assertFalse(BroadcastMedia.isVideo("notes.srt", "application/x-subrip"))
    }

    @Test fun checksAreDrawn() {
        var done by mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(dark = true) {
                Column(Modifier.fillMaxSize().background(PrismColors.Background).padding(PrismSpace.l), verticalArrangement = Arrangement.spacedBy(PrismSpace.l)) {
                    PrismText("Drawn check: circle, then tick (beta53)", color = PrismColors.Muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.l), verticalAlignment = Alignment.CenterVertically) {
                        DrawnCheck(done, Modifier.size(56.dp))
                        DrawnCheck(done, Modifier.size(26.dp))
                        DrawnCheck(done, Modifier.size(40.dp), circle = false)
                        StateDot(if (done) PrismColors.Mint else PrismColors.Faint, done)
                    }
                    PrismText("Icons side by side (24 dp and 48 dp)", color = PrismColors.Muted)
                    for (size in listOf(24, 48)) Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                        for (icon in listOf(R.drawable.ic_battery, R.drawable.ic_settings, R.drawable.ic_history, R.drawable.ic_shield,
                            R.drawable.ic_cloud, R.drawable.ic_lock, R.drawable.ic_folder)) PrismIcon(icon, null, size = size.dp, tint = PrismColors.White)
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(500)
        done = true
        compose.mainClock.advanceTimeBy(200)
        shoot("beta53-check-drawing")
        compose.mainClock.advanceTimeBy(600)
        shoot("beta53-check-done")
    }

    private fun shoot(name: String) {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
