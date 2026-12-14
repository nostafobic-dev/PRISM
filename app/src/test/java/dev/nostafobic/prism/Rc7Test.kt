package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.cloud.Cloud
import dev.nostafobic.prism.design.ErrorNote
import dev.nostafobic.prism.design.GlassIconButton
import dev.nostafobic.prism.design.GlassPanel
import dev.nostafobic.prism.design.GlassToastHost
import dev.nostafobic.prism.design.LocalToast
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.NoticeLight
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismLooks
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.SeriesBack
import dev.nostafobic.prism.design.ToastState
import dev.nostafobic.prism.design.paintSilk
import dev.nostafobic.prism.design.prismBackdrop
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.sqrt

/**
 * rc7: the owner's rc6 test list: Cloud's "Saved 0 of 1" while the download ran, a stopped download or upload under
 * Failed, the sideways shakes, the confirmation that stayed forever, frosted glass everywhere, a ColorOS 17 card the same
 * in every theme, the glow behind the profile picture and the series' back button.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc7Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity

    @Before fun clean() { Sharing.reset(); RoomNotices.reset() }
    @After fun forget() { Sharing.reset(); RoomNotices.reset(); IncomingAlert.onScreen(false) }

    private fun frame(): Bitmap {
        compose.waitForIdle()
        val root = context.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun distance(a: Color, b: Color) =
        sqrt((a.red - b.red) * (a.red - b.red) + (a.green - b.green) * (a.green - b.green) + (a.blue - b.blue) * (a.blue - b.blue))

    // ---------------------------------------------------------------------------------------------------------------
    // Saving from the cloud, and stopping
    // ---------------------------------------------------------------------------------------------------------------

    @Test fun aSaveTheUserStoppedIsNoFailure() {
        // The download was going on: only a real failure is an error, and a stop says nothing.
        assertNull(savedNote(Cloud.SaveReport(total = 1, saved = 0, already = 0, stopped = 1, error = null), "Downloads"))
        assertEquals("Saved to Downloads / Cloud" to false, savedNote(Cloud.SaveReport(1, 1, 0, 0, null), "Downloads"))
        assertEquals("Saved 2 to Downloads / Cloud; you stopped 1" to false, savedNote(Cloud.SaveReport(3, 2, 0, 1, null), "Downloads"))
        assertEquals("Saved 1 of 3" to true, savedNote(Cloud.SaveReport(3, 1, 0, 1, "No connection"), "Downloads"))
        assertEquals("No connection" to true, savedNote(Cloud.SaveReport(1, 0, 0, 0, "No connection"), "Downloads"))
    }

    @Test fun aDownloadTheUserStopsLeavesTheQueueButAndroidsStopIsAFailure() {
        val store = GrabStore.get(context)
        fun plan(title: String) = DownloadPlan("https://example.com/$title", title, "", false, "mp4", 1080, "", "", emptyList(), Destination().forMedia(false))
        val mine = store.enqueue(plan("Stopped by me"))
        DownloadService.cancelJob(context, mine.id)
        assertNull("a stopped download isn't kept, under Failed or anywhere", store.get(mine.id))
        val android = store.enqueue(plan("Stopped by Android"))
        DownloadService.cancelJob(context, android.id, byUser = false)
        assertEquals(JobState.FAILED, store.get(android.id)!!.state)
        assertTrue(QueueFilter.FAILED.matches(store.get(android.id)!!))
        // A cancelled job from an older version shows nowhere.
        assertTrue(QueueFilter.entries.none { it.matches(DownloadJob(plan = plan("old"), state = JobState.CANCELLED)) })
        store.dismiss(android.id)
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The confirmation goes after 10 s
    // ---------------------------------------------------------------------------------------------------------------

    /** A room that only looks: what the hub says is set by the test. */
    private class Looking : ShareRoom {
        override val me = "me"
        override suspend fun look() = RoomState(me, emptyList(), emptyList())
        override suspend fun offer(to: String, file: ShareFile) = ""
        override suspend fun upload(id: String, file: ShareFile, progress: (Long) -> Unit) = Unit
        override suspend fun answer(id: String, yes: Boolean) = Unit
        override suspend fun withdraw(id: String) = Unit
        override suspend fun fetch(id: String, into: File, progress: (Long) -> Unit) = Unit
        override suspend fun collected(id: String) = Unit
        override suspend fun clip(text: String) = Unit
    }

    // rc8 (owner): 3 seconds instead of rc7's 10.
    @Test fun theNoticeAtTheTopGoesByItselfAfterThreeSeconds() {
        IncomingAlert.onScreen(true)
        val room = Looking()
        val hub = ShareDevice("host", "Rahim's Pixel", true, true)
        fun state(clips: List<RoomClip>) = RoomState("me", listOf(hub), emptyList(), null, clips)
        RoomNotices.look(context, room, state(emptyList()))
        RoomNotices.look(context, room, state(listOf(RoomClip("c1", "host", "Rahim's Pixel", "See you at 8"))))
        assertEquals(1, RoomNotices.shown.value.size)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(look = PrismLooks.of("slate")) {
                CompositionLocalProvider(LocalToast provides ToastState()) {
                    Box(Modifier.fillMaxSize().background(PrismColors.Background)) { IncomingFiles() }
                }
            }
        }
        compose.mainClock.advanceTimeBy(900)
        // The hub phone is named "Hub phone".
        assertTrue(compose.onRoot().printToString(), compose.onNodeWithText("Text from Hub phone").isDisplayed())
        save(frame(), "rc7-notice-slate")
        compose.mainClock.advanceTimeBy(1_800)
        assertEquals("still there before 3 s", 1, RoomNotices.shown.value.size)
        compose.mainClock.advanceTimeBy(500)
        assertTrue("gone after 3 s", RoomNotices.shown.value.isEmpty())
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.isDisplayed() =
        runCatching { assertExists(); true }.getOrDefault(false)

    // ---------------------------------------------------------------------------------------------------------------
    // The ColorOS 17 card, the same in every theme
    // ---------------------------------------------------------------------------------------------------------------

    @Test fun theCardIsTheSameInEveryTheme() {
        val toast = ToastState()
        var key by mutableStateOf("light")
        // The themes' backdrop drifts for ever: the clock is stepped by hand.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(look = PrismLooks.of(key)) {
                Box(Modifier.fillMaxSize().prismBackdrop()) {
                    Column(Modifier.fillMaxWidth().padding(start = PrismSpace.l, end = PrismSpace.l, top = 40.dp)) { GlassToastHost(toast) }
                }
            }
        }
        val colours = mutableListOf<Int>()
        for (look in listOf("light", "dark", "slate", "zest", "indigo", "cognac")) {
            key = look
            Snapshot.sendApplyNotifications()
            toast.show("Saved to Downloads / Cloud", glyph = dev.nostafobic.prism.design.ToastGlyph.Download)
            Snapshot.sendApplyNotifications()
            compose.mainClock.advanceTimeBy(900)
            val text = compose.onNodeWithText("Saved to Downloads / Cloud").getBoundsInRoot()
            val picture = frame()
            save(picture, "rc7-card-$look")
            val d = context.resources.displayMetrics.density
            // Just above the title, inside the card (rc8: the theme's backdrop colour rises from the card's lower half).
            colours += picture.getPixel(((text.left.value + 20f) * d).toInt(), ((text.top.value - 8f) * d).toInt())
            toast.dismiss()
            Snapshot.sendApplyNotifications()
            compose.mainClock.advanceTimeBy(600)
        }
        assertTrue("the same card colour in every theme: ${colours.map { Integer.toHexString(it) }}", colours.distinct().size == 1)
        assertTrue("ColorOS's light card", distance(Color(colours.first()), NoticeLight.card) < 0.02f)
    }

    // ---------------------------------------------------------------------------------------------------------------
    // No sideways shake, no frost, no glow behind the profile picture
    // ---------------------------------------------------------------------------------------------------------------

    @Test fun anErrorNoLongerShakesSideways() {
        var error by mutableStateOf("")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(dark = true) {
                Column(Modifier.fillMaxSize().background(PrismColors.Background).padding(PrismSpace.l)) {
                    ErrorNote(error, Modifier.testTag("error"))
                }
            }
        }
        compose.runOnIdle { error = "That PIN isn't right."; Snapshot.sendApplyNotifications() }
        compose.mainClock.advanceTimeBy(400)
        val still = compose.onNodeWithTag("error").getBoundsInRoot().left
        compose.runOnIdle { error = "That PIN isn't right either."; Snapshot.sendApplyNotifications() }
        for (step in 1..8) {
            compose.mainClock.advanceTimeBy(16)
            assertEquals("frame $step", still.value, compose.onNodeWithTag("error").getBoundsInRoot().left.value, 0.01f)
        }
    }

    @Test fun cardsAreSolidAgain() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(look = PrismLooks.of("zest")) {
                Box(Modifier.fillMaxSize().prismBackdrop()) {
                    GlassPanel(Modifier.padding(PrismSpace.l).size(300.dp, 200.dp).testTag("card")) { Note("A card.") }
                }
            }
        }
        compose.mainClock.advanceTimeBy(300)
        val card = compose.onNodeWithTag("card").getBoundsInRoot()
        val d = context.resources.displayMetrics.density
        val pixel = frame().getPixel(((card.right.value - 30f) * d).toInt(), ((card.bottom.value - 30f) * d).toInt())
        // rc27 (N-300, the owner: cards should "seamlessly adopt the bg"): a bold theme's card is 90 % its own colour over
        // the page, so a hint of the weave shows; still the theme's card colour (no rc5 frost, nothing blurred).
        val surface = PrismLooks.of("zest").palette.surface
        assertTrue("the theme's own card colour, only a hint of the page (${distance(Color(pixel), surface)})", distance(Color(pixel), surface) < 0.03f)
        assertTrue("not the page's colour", distance(Color(pixel), surface) < distance(Color(pixel), PrismLooks.of("zest").palette.background))
    }

    @Test fun nothingGlowsBehindTheProfilePicture() {
        val size = Size(1233f, 2673f)
        for (key in listOf("slate", "zest", "indigo", "cognac", "dark")) {
            val look = PrismLooks.of(key)
            if (look.silk.isEmpty()) continue
            for (t in listOf(0f, 13f, 27f, 40f, 61f, 77f)) {
                val image = androidx.compose.ui.graphics.ImageBitmap(size.width.toInt(), size.height.toInt())
                CanvasDrawScope().draw(Density(3f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(image), size) {
                    paintSilk(t, look.palette.background, look.silk, look.dark)
                }
                // Where the profile picture sits: the top right, under the status bar.
                val pixel = Color(image.asAndroidBitmap().getPixel((size.width * 0.9f).toInt(), (size.height * 0.05f).toInt()))
                assertTrue("$key at $t s: ${distance(pixel, look.palette.background)}", distance(pixel, look.palette.background) < 0.06f)
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The series' own back
    // ---------------------------------------------------------------------------------------------------------------

    @Test fun aSeriesStepsBackWithASmallChipNotThePagesRoundButton() {
        var back = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(look = PrismLooks.of("slate")) {
                Column(Modifier.fillMaxSize().prismBackdrop().padding(PrismSpace.l, top = 60.dp), verticalArrangement = Arrangement.spacedBy(PrismSpace.l)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                        GlassIconButton(R.drawable.ic_chevron_back, "Back", {}, Modifier.testTag("page"))
                        PrismText("Videos", style = Prism.type.largeTitle)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
                        Box(Modifier.testTag("series")) { SeriesBack { back++ } }
                        PrismText("Reacher", style = Prism.type.title)
                        Note("8 videos · 4.2 GB")
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(300)
        save(frame(), "rc7-series-back")
        val page = compose.onNodeWithTag("page").getBoundsInRoot()
        val series = compose.onNodeWithTag("series").getBoundsInRoot()
        // A pill with words, not another round button.
        assertTrue("wider than tall: $series", (series.right - series.left) > (series.bottom - series.top) * 2)
        assertTrue("no taller than the page's button", (series.bottom - series.top) <= (page.bottom - page.top) + 0.5.dp)
        compose.onNodeWithText("All videos").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.runOnIdle { assertEquals(1, back) }
    }
}
