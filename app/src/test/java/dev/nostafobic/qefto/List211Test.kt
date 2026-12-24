package dev.nostafobic.qefto

import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import dev.nostafobic.qefto.design.Lang
import dev.nostafobic.qefto.design.LanguageSweep
import dev.nostafobic.qefto.design.QeftoLang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Robolectric
import dev.nostafobic.qefto.ui.shell.Destination as Page

/** 2.1.1, the owner's list after rc1 (1–12): what each fix does, on the made-up phone of [List211Pages]. */
class List211Test : List211Pages() {
    // ---- 2 and 3: Send's photos, videos, sort and search ---------------------------------------------------------------

    /** What's on show from the top down, among [names]. */
    private fun order(vararg names: String) = names.filter { shows(it) || described(it) }
        .sortedBy { n -> compose.onAllNodes(hasText(n, substring = true) or androidx.compose.ui.test.hasContentDescription(n, substring = true)).onFirst().fetchSemanticsNode().boundsInRoot.let { it.top * 10_000 + it.left } }
    private fun described(text: String) = compose.onAllNodes(androidx.compose.ui.test.hasContentDescription(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    @Test fun photosToSendAreAGrid() {
        media(); startHub(); app(Page.HubShare); tap(hasText("Images")); settle(2_000)
        fun at(name: String) = compose.onAllNodes(androidx.compose.ui.test.hasContentDescription(name, substring = true)).onFirst().fetchSemanticsNode().boundsInRoot
        val (a, b) = at("IMG_4120.jpg") to at("IMG_4113.jpg")
        assertEquals("side by side", a.top, b.top, 1f)
        assertEquals("square", a.width, a.height, 1f)
        press("IMG_4120.jpg"); press("IMG_4113.jpg")
        assertTrue(shows("2 picked"))
        // A photo picked stays picked in the next kind, and when you come back.
        press("Back"); tap(hasText("Videos")); settle(1_500)
        press("Open Mountain timelapse")
        assertTrue(shows("3 picked"))
        press("Back"); tap(hasText("Images")); settle(2_000)
        assertTrue(described("IMG_4120.jpg, selected"))
        press("IMG_4120.jpg")
        assertTrue(shows("2 picked"))
        press("Clear the picks")
        assertFalse(described("IMG_4113.jpg, selected"))
        assertTrue(described("IMG_4113.jpg, not selected"))
    }

    @Test fun whatsSentCanBeSortedAndSearched() {
        media(); startHub(); app(Page.HubShare); tap(hasText("Videos")); settle(1_500)
        assertEquals("newest first", listOf("Mountain timelapse", "Garden in spring", "Birthday"), order("Birthday", "Garden in spring", "Mountain timelapse"))
        press("Sorted by date"); tap(hasText("Largest first"))
        assertEquals("the biggest first", "Birthday", order("Birthday", "Garden in spring", "Mountain timelapse").first())
        press("Open Mountain timelapse")
        press("Search")
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("NIGHT"); settle(1_500)
        assertTrue(shows("1 match")); assertTrue(shows("Night train")); assertFalse(shows("Birthday"))
        assertTrue("a pick out of sight stays picked", shows("1 picked"))
        press("Close search")
        assertTrue(shows("Birthday"))
    }

    @Test fun appsAreSortedAndSearchedToo() {
        fun app(name: String, pkg: String, size: Long, installed: Long) = dev.nostafobic.qefto.files.InstalledApp(pkg, name, "1", size, false, false, installed, android.content.pm.ApplicationInfo())
        val apps = listOf(app("Maps", "org.maps", 5, 30), app("chess", "org.chess", 9, 10), app("Notes", "org.notes", 1, 20))
        fun names(sort: String, words: String = "") = sortedApps(apps, dev.nostafobic.qefto.files.FileSort.of(sort), words).map { it.label }
        assertEquals(listOf("chess", "Maps", "Notes"), names("name"))
        assertEquals(listOf("chess", "Maps", "Notes"), names("-size"))
        assertEquals(listOf("Maps", "Notes", "chess"), names("-date"))
        assertEquals(listOf("Notes"), names("name", " NOTE "))
    }

    // ---- 9: a wide video opens sideways at once ------------------------------------------------------------------------

    @Test fun aVideosShapeIsAsItsWatched() {
        assertEquals(true, VideoShape.wide(1920, 1080))
        assertEquals("filmed upright, written sideways", false, VideoShape.wide(1920, 1080, 90))
        assertEquals("square stays upright", false, VideoShape.wide(1080, 1080))
        assertEquals("not known", null, VideoShape.wide(0, 0))
    }

    @Test fun thePlayerOpensInTheVideosShape() {
        // Never connected to the playback service, which this made-up phone can't start: only the screen matters here.
        PlayerLink::class.java.getDeclaredField("future").apply { isAccessible = true }.set(null, com.google.common.util.concurrent.SettableFuture.create<Any>())
        fun asked(wide: Boolean?): Int {
            val intent = Intent(context, PlayerActivity::class.java).putParcelableArrayListExtra("uris", arrayListOf(Uri.parse("https://hub.example/v.mp4")))
                .putStringArrayListExtra("names", arrayListOf("v.mp4")).apply { if (wide != null) putExtra(PlayerActivity.WIDE, wide) }
            return Robolectric.buildActivity(PlayerActivity::class.java, intent).create().get().requestedOrientation
        }
        assertEquals("a wide one, before anything shows", ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, asked(true))
        assertEquals("an upright one stays as the phone is", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, asked(false))
        assertEquals("not known: as before", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, asked(null))
        context.getSharedPreferences("qefto.player", 0).edit().putBoolean("rotationLocked", true).commit()
        assertEquals("the rotate lock wins", ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, asked(true))
        context.getSharedPreferences("qefto.player", 0).edit().clear().commit()
    }

    @Test fun aReadVideoTurnsTheScreenOnlyWhereItWasOpenedWrong() {
        assertEquals("already sideways for it", null, PlayerRotation.turn(wide = true, opened = true, landscape = true))
        assertEquals("the guess was wrong, its turn still under way", false, PlayerRotation.turn(wide = false, opened = true, landscape = false))
        assertEquals("not known before", true, PlayerRotation.turn(wide = true, opened = null, landscape = false))
        assertEquals("the next one, upright", false, PlayerRotation.turn(wide = false, opened = null, landscape = true))
        assertEquals(null, PlayerRotation.turn(wide = false, opened = null, landscape = false))
    }

    @Test fun aPlayedVideosShapeIsRemembered() {
        PlaybackMemory.savePosition(context, PlaybackMemory.key("Film.mkv"), "Film.mkv", "https://hub.example/1", 60_000, 3_600_000, video = true, wide = true)
        // Saved again before its size is known: the shape stays.
        PlaybackMemory.savePosition(context, PlaybackMemory.key("Film.mkv"), "Film.mkv", "https://hub.example/1", 70_000, 3_600_000, video = true)
        PlaybackMemory.reload()
        assertEquals(true, VideoShape.of(context, Uri.parse("https://hub.example/1"), "Film.mkv"))
        assertEquals("a Safe file is never looked for there", null, VideoShape.of(context, Uri.parse("https://hub.example/1"), "Film.mkv", secure = true))
        assertEquals("a song has no shape", null, VideoShape.of(context, Uri.parse("https://hub.example/2"), "Song.mp3"))
        PlaybackMemory.forgetAll(context)
    }

    // ---- 11: the language changes along a line -------------------------------------------------------------------------

    @Test fun theLanguageSweepsIn() {
        app(Page.Files)
        press("App settings")
        compose.onAllNodes(hasText("বাংলা") and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        var moved = false; var pictures = 0
        repeat(60) { step(16); drawn(); if (LanguageSweep.line in 0.1f..0.9f) { moved = true; pictures = maxOf(pictures, LanguageSweep.parts.count { it.old != null }) } }
        assertTrue("the line runs", moved)
        assertEquals("the page and You both keep their old words under it", 2, pictures)
        settle(1_000)
        assertEquals(Lang.Bangla, QeftoLang.current)
        assertFalse(LanguageSweep.running)
        assertTrue("no picture left behind", LanguageSweep.parts.all { it.old == null })
        store.setPreferences { it.copy(language = "en") }; settle()
    }
}
