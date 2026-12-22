package dev.nostafobic.qefto

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.hardware.biometrics.BiometricManager
import android.net.Uri
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import dev.nostafobic.qefto.cloud.CameraBackup
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudAccounts
import dev.nostafobic.qefto.cloud.CloudProfile
import dev.nostafobic.qefto.cloud.close
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SectionLabel
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.design.qeftoField
import dev.nostafobic.qefto.files.PhoneFiles
import dev.nostafobic.qefto.ui.shell.Destination
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowBiometricManager
import java.io.File
import kotlin.math.abs

/**
 * 2.1.0 (371), part 1: the owner's points 1 (delete progress), 2 (folder backup), 3 (values at the end of a row),
 * 5 (Unlock with fingerprint) and 14 (Playback). Movement is read frame by frame: nothing may go further in one frame
 * than an eased movement does. Point 12: [Final371PlayerTest]. Pictures: app/build/screenshots/371-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Final371JumpsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun fresh() {
        Cloud.live().forEach { Cloud.forget(it.accountId)?.close() }
        CloudAccounts.resetForTest(context)
    }

    @Before fun before() {
        fresh()
        runCatching { WorkManager.initialize(context, Configuration.Builder().build()) }
        context.getSharedPreferences("qefto.player", 0).edit().putInt("zoneIntro", ZONE_INTRO_TIMES).commit()
    }

    @After fun after() {
        CameraBackup.save(context, CameraBackup.Settings())
        CameraBackup.stop(context)
        fresh()
        Jobs.reset()
    }

    // --- Pictures and frames -----------------------------------------------------------------------------------------

    @Suppress("UNCHECKED_CAST")
    private fun windows(): List<View> {
        val global = Class.forName("android.view.WindowManagerGlobal")
        return global.getMethod("getWindowViews").invoke(global.getMethod("getInstance").invoke(null)) as List<View>
    }

    /** The newest window (a pop-up is one of its own). */
    private fun save(name: String) {
        compose.waitForIdle()
        val root = windows().last { it.width > 0 && it.height > 0 }
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun SemanticsNodeInteraction.box(): Rect = fetchSemanticsNode().boundsInRoot
    private fun shows(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun dp(px: Float) = px / compose.activity.resources.displayMetrics.density

    /** [read] (px) now and in each of the next [frames], in dp. */
    private fun track(frames: Int = 60, read: () -> Float): List<Float> = buildList {
        add(dp(read()))
        repeat(frames) { compose.mainClock.advanceTimeByFrame(); add(dp(read())) }
    }

    /** [path] ends [least] dp or more from its start, and no frame takes more than a quarter of the way. */
    private fun assertEased(what: String, path: List<Float>, least: Float = 8f) {
        val way = abs(path.last() - path.first())
        assertTrue("$what moves: $path", way >= least)
        val step = path.zipWithNext { a, b -> abs(b - a) }.max()
        assertTrue("$what jumps $step of $way dp: $path", step <= way * 0.25f)
        assertTrue("$what goes one way only: $path", path.zipWithNext { a, b -> (b - a) * (path.last() - path.first()) }.all { it >= -1f * way })
    }

    private fun page(dark: Boolean = true, scale: Float = 1f, content: @Composable () -> Unit) = compose.setContent {
        CompositionLocalProvider(LocalToast provides remember { ToastState() }, LocalDensity provides Density(LocalDensity.current.density, scale)) {
            QeftoTheme(dark = dark) {
                Box(Modifier.fillMaxSize().background(QeftoColors.Background).verticalScroll(rememberScrollState()).padding(16.dp)) { content() }
            }
        }
    }

    // --- 1: the delete progress --------------------------------------------------------------------------------------

    private fun job(kind: JobKind, done: Int, total: Int, stop: JobStop = JobStop.Tracked("k")) =
        WorkJob("k", kind, "Deleting $total items", "clip.mp4", done, total, done.toFloat() / total, null, true, stop, false)

    @Test fun onlyDeletesShowEarly() {
        assertEquals("from the cloud: at once", 0L, JobPopup.wait(job(JobKind.Delete, 0, 40)))
        assertEquals("on the phone: unless it's over in a blink", JobPopup.PHONE_DELETE_MS, JobPopup.wait(job(JobKind.Delete, 0, 40, JobStop.Files)))
        for (kind in JobKind.entries - JobKind.Delete) assertEquals("$kind waits as before", JobPopup.SHOW_AFTER_MS, JobPopup.wait(job(kind, 0, 40)))
    }

    private fun jobs(): Pair<androidx.compose.runtime.MutableState<List<WorkJob>>, JobsUi> {
        val jobs = mutableStateOf(emptyList<WorkJob>())
        val ui = JobsUi()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(dark = true) {
                Box(Modifier.fillMaxSize().qeftoField()) {
                    Row(Modifier.align(Alignment.TopEnd).padding(QeftoSpace.l)) { JobsMark(jobs.value, ui) }
                    JobsLayer(jobs.value, ui, Destination.Cloud) { }
                }
            }
        }
        compose.mainClock.advanceTimeBy(500)
        return jobs to ui
    }

    private fun set(state: androidx.compose.runtime.MutableState<List<WorkJob>>, now: List<WorkJob>) {
        state.value = now
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        repeat(2) { compose.mainClock.advanceTimeByFrame() }
    }

    @Test fun aCloudDeleteShowsAtOnceAtZero() {
        val (jobs, ui) = jobs()
        set(jobs, listOf(job(JobKind.Delete, 0, 40)))
        compose.mainClock.advanceTimeBy(50)
        assertEquals("k", ui.popup)
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("0 / 40").assertExists()
        save("371-delete-at-zero")
    }

    @Test fun aPhoneDeleteOverInABlinkShowsNothing() {
        val (jobs, ui) = jobs()
        set(jobs, listOf(job(JobKind.Delete, 0, 3, JobStop.Files)))
        compose.mainClock.advanceTimeBy(64)
        set(jobs, emptyList())
        compose.mainClock.advanceTimeBy(1_000)
        assertNull(ui.popup)
        // One that goes on shows soon after.
        set(jobs, listOf(job(JobKind.Delete, 0, 300, JobStop.Files)))
        compose.mainClock.advanceTimeBy(64)
        assertNull(ui.popup)
        compose.mainClock.advanceTimeBy(150)
        assertEquals("k", ui.popup)
    }

    // --- 2: folder backup --------------------------------------------------------------------------------------------

    @Test fun theBackupStatusIsAlwaysAsTall() {
        val now = System.currentTimeMillis()
        val states = listOf(
            CameraBackup.Status(),
            CameraBackup.Status(message = "Starting when Wi-Fi is available…"),
            CameraBackup.Status(running = true, waiting = 3, message = "Backing up"),
            CameraBackup.Status(running = true, waiting = 1240, lastRun = now),
            CameraBackup.Status(lastRun = now, message = "Everything is backed up."),
            CameraBackup.Status(lastRun = now, message = "Starting when Wi-Fi is available…"),
            CameraBackup.Status(lastRun = now - 86_400_000L * 3),
        )
        var scale by mutableStateOf(1f)
        var status by mutableStateOf(states[0])
        var height = 0
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                QeftoTheme(dark = true) {
                    // A card's inside on a 360 dp phone.
                    Box(Modifier.padding(16.dp)) { Box(Modifier.fillMaxWidth(0.78f).onSizeChanged { height = it.height }) { BackupStatus(status) } }
                }
            }
        }
        compose.mainClock.autoAdvance = false
        for (s in listOf(1f, 1.3f, 2f)) {
            val seen = states.map { compose.runOnUiThread { scale = s; status = it }; repeat(3) { compose.mainClock.advanceTimeByFrame() }; height }
            assertEquals("the same at text size $s: $seen", 1, seen.distinct().size)
        }
    }

    /** The panel with two folders of the phone suggested; at [scale] of the usual text size. */
    private fun panel(scale: Float = 1f, dark: Boolean = true) {
        PhoneFiles.accessCheck = { true }
        val root = PhoneFiles.root
        File(root, "DCIM/Camera").mkdirs(); File(root, "Download").mkdirs()
        shadowOf(context.getSystemService(android.os.PowerManager::class.java)).setIgnoringBatteryOptimizations(context.packageName, true)
        page(dark, scale) { FolderBackupPanel(addFolder = {}) }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun switchOf(index: Int) = compose.onAllNodes(isToggleable())[index]

    @Test fun turningAFolderOnUnfoldsThePage() {
        panel()
        save("371-backup-off")
        val row = track(1) { compose.onNodeWithText("Camera").box().top }.last()
        switchOf(0).performSemanticsAction(SemanticsActions.OnClick)
        val camera = track { compose.onNodeWithText("Camera").box().top }
        assertEased("the folder's row", listOf(row) + camera)
        save("371-backup-on")
        assertTrue(shows("Wi-Fi only"))
        // A second folder brings nothing new: the page stands still.
        switchOf(1).performSemanticsAction(SemanticsActions.OnClick)
        val still = track { compose.onNodeWithText("Camera").box().top }
        assertTrue("a second folder moves nothing: $still", still.max() - still.min() < 0.5f)
        // Both off: it folds away the same way.
        switchOf(1).performSemanticsAction(SemanticsActions.OnClick)
        track(10) { 0f }
        switchOf(0).performSemanticsAction(SemanticsActions.OnClick)
        assertEased("folding", track { compose.onNodeWithText("Camera").box().top })
    }

    @Test fun withTwoAccountsAFolderTurnedOnDoesntMoveTheOthers() {
        for ((id, name, user) in listOf(Triple(CloudAccounts.FIRST, "Ada Lovelace", "ada"), Triple(CloudAccounts.add(context)!!, "Bea Ross", "bea")))
            Cloud.of(context, id).profileState.value = CloudProfile(name, user)
        for (scale in listOf(1f)) {
            panel(scale)
            switchOf(0).performSemanticsAction(SemanticsActions.OnClick)
            track(60) { 0f }
            val before = dp(compose.onNodeWithText("Add another folder").box().top)
            switchOf(1).performSemanticsAction(SemanticsActions.OnClick)
            val path = track { compose.onNodeWithText("Add another folder").box().top }
            save("371-backup-two-accounts")
            assertTrue("the second folder's chip moves nothing under it: $before $path", (path + before).let { it.max() - it.min() } < 0.5f)
        }
    }

    @Test fun folderBackupAtTheLargestText() {
        panel(scale = 2f)
        val row = dp(compose.onNodeWithText("Camera").box().top)
        switchOf(0).performSemanticsAction(SemanticsActions.OnClick)
        assertEased("the folder's row", listOf(row) + track { compose.onNodeWithText("Camera").box().top })
        save("371-backup-largest-text")
    }

    // --- 3: values at a row's end ------------------------------------------------------------------------------------

    @Test fun aRowsValueStandsAtTheEndFromTheStart() {
        var value by mutableStateOf("Follow the phone")
        page { Column(Modifier.testTag("row")) { SectionLabel("Day theme", value) } }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        val end = dp(compose.onNodeWithTag("row").box().right)
        fun ends(text: String) = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().map { dp(it.boundsInRoot.right) }
        for (next in listOf("Linen", "Follow the phone", "Ash")) {
            val old = value
            compose.runOnUiThread { value = next }
            repeat(20) { frame ->
                compose.mainClock.advanceTimeByFrame()
                for (right in ends(old) + ends(next)) assertEquals("$old → $next, frame $frame", end, right, 0.6f)
                if (frame == 6) save("371-value-${next.take(4).trim()}")
            }
        }
    }

    // --- 5: the Safe's settings --------------------------------------------------------------------------------------

    @Test fun unlockWithFingerprintUnfoldsAskForBoth() {
        Shadow.extract<ShadowBiometricManager>(context.getSystemService(BiometricManager::class.java)).setCanAuthenticate(true)
        val cloud = Cloud.of(context, CloudAccounts.FIRST)
        // As with the Safe open: its key is on the phone, sealed.
        cloud.secrets.putPlain(Cloud.SAFE_KEY, "sealed")
        compose.setContent {
            CompositionLocalProvider(LocalToast provides remember { ToastState() }) {
                QeftoTheme(dark = true) { Box(Modifier.fillMaxSize().qeftoField()) { SafeSettingsDialog(cloud) {} } }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(1_000)
        save("371-safe-off")
        val sheet = { compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Safe settings")).box().top }
        fun toggle() = compose.onAllNodes(isToggleable())[0].performSemanticsAction(SemanticsActions.OnClick)
        toggle()
        assertEased("the sheet's top", track { sheet() }, least = 30f)
        assertTrue(shows("Ask for both"))
        save("371-safe-on")
        toggle()
        assertEased("the sheet's top, folding", track { sheet() }, least = 30f)
        assertTrue(!shows("Ask for both"))
    }

    // --- 14: Playback ------------------------------------------------------------------------------------------------

    private open class Actions(private val elsewhere: Boolean) : PlayerActions {
        override fun playPause() {}
        override fun seekTo(ms: Long) {}
        override fun skip(ms: Long) {}
        override fun next() {}
        override fun previous() {}
        override fun jump(index: Int) {}
        override fun cycleRepeat() {}
        override fun toggleShuffle() {}
        override fun setSpeed(speed: Float) {}
        override fun setSleep(minutes: Int) {}
        override fun pip() {}
        override fun close() {}
        override fun fullscreen(on: Boolean) {}
        override val openElsewhere: (() -> Unit)? get() = if (elsewhere) ({}) else null
    }

    private fun playback(video: Boolean = true, elsewhere: Boolean = true, fullscreen: Boolean = false, dark: Boolean = true) {
        val queue = listOf(QueueEntry(Uri.parse("content://media/1"), if (video) "Holiday.mp4" else "Song.mp3"))
        compose.setContent {
            QeftoTheme(dark = dark) {
                PlayerUi(PlayerView(queue[0].title, playing = false, video = video, shaped = video, aspect = 16f / 9, wide = video, queue = queue),
                    PlayerClock().apply { position = 60_000; duration = 300_000 }, Actions(elsewhere), null, null, fullscreen) { m -> Box(m.background(Color(0xFF2C5364))) }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithContentDescription("Playback options").performClick()
        compose.mainClock.advanceTimeBy(900)
    }

    /** The tappable option around [text] in the sheet. */
    private fun option(text: String): Rect = compose.onNode(hasText(text) and hasAnyAncestor(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Playback"))).box()

    private val four = listOf("Audio & subtitles", "Pop out", "Open in…", "Ambient mode")

    private fun assertTwoByTwo() {
        val (a, b, c, d) = four.map(::option)
        for ((l, r) in listOf(a to b, c to d)) { assertEquals(l.top, r.top, 1f); assertTrue("side by side: $l $r", r.left > l.right) }
        assertEquals("one column under the other", a.left, c.left, 1f); assertEquals(b.left, d.left, 1f)
        for (it in listOf(b, c, d)) assertEquals("all as wide", a.width, it.width, 1.5f)
        assertTrue("two rows", c.top > a.bottom)
    }

    @Test fun playbackIsTwoByTwo() { playback(); save("371-playback-night"); assertTwoByTwo() }

    @Test fun playbackIsTwoByTwoByDay() { playback(dark = false); save("371-playback-day"); assertTwoByTwo() }

    @Test @Config(sdk = [36], qualifiers = "w360dp-h780dp-xxhdpi")
    fun playbackIsTwoByTwoOnASmallPhone() { playback(); save("371-playback-360"); assertTwoByTwo() }

    @Test @Config(sdk = [36], qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun playbackSideways() { playback(fullscreen = true); save("371-playback-sideways"); assertTwoByTwo() }

    @Test @Config(sdk = [36], qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun playbackSidewaysOnASmallPhone() { playback(fullscreen = true); save("371-playback-sideways-780"); assertTwoByTwo() }

    @Test fun aThirdOptionTakesItsRow() {
        playback(elsewhere = false)
        save("371-playback-three")
        val (a, b, d) = listOf(four[0], four[1], four[3]).map(::option)
        assertEquals(a.left, d.left, 1f); assertEquals("as wide as the two over it", b.right, d.right, 1.5f)
    }

    @Test fun aSongHasTwoOptions() {
        playback(video = false)
        save("371-playback-song")
        val (a, b) = listOf("Audio track", "Open in…").map(::option)
        assertEquals(a.top, b.top, 1f); assertEquals(a.width, b.width, 1.5f)
    }

    // The phone's own text size: a pop-up is a window of its own and doesn't take the page's density.
    @Test @Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi", fontScale = 2f)
    fun atTheLargestTextTheOptionsStandInOneColumn() {
        playback()
        save("371-playback-largest-text")
        val all = four.map(::option)
        for ((above, below) in all.zipWithNext()) { assertEquals(above.left, below.left, 1f); assertTrue("$above over $below", below.top > above.bottom) }
    }

    /** The other sideways pop-ups share the panel: a sectioned one (About) and a plain one. */
    @Test @Config(sdk = [36], qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun otherSidewaysPopupsKeepClearOfTheGrabBar() {
        var about by mutableStateOf(true)
        compose.setContent {
            CompositionLocalProvider(LocalToast provides remember { ToastState() }) {
                QeftoTheme(dark = true) {
                    Box(Modifier.fillMaxSize().qeftoField()) {
                        if (about) AboutDialog { }
                        else dev.nostafobic.qefto.design.GlassDialog({}, "Rename", actions = { dev.nostafobic.qefto.design.GlassButton("Done", {}) }) {
                            dev.nostafobic.qefto.design.Note("A plain pop-up, its words right on the sheet.", modifier = Modifier.testTag("words"))
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(900)
        save("371-sideways-about")
        compose.runOnIdle { about = false }
        compose.mainClock.advanceTimeBy(900)
        save("371-sideways-plain")
        val sheet = compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Rename")).box()
        val words = compose.onNodeWithTag("words").box()
        assertTrue("past the grab bar's end (10.5 dp): ${dp(words.left - sheet.left)}", dp(words.left - sheet.left) >= 12f)
    }
}
