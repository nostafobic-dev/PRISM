package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.CameraBackup
import dev.nostafobic.qefto.cloud.CloudTransfer
import dev.nostafobic.qefto.design.LocalTipAnchors
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.TipAnchors
import dev.nostafobic.qefto.design.tipAnchor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * 2.1.0 (the owner's list after rc13, with a recording and four screenshots): the song screen no longer flashes as a
 * video closes, the player's window is solid (the Library page showed beside a sideways video once ⋯ opened), Cloud ›
 * Backup has one Backing up card with every waiting file listed and its own Stop, tips wait while something is over the
 * app and follow their spot as it settles, and Media's Save location has no Pick a folder (a storage's top gets a Qefto
 * folder). Pictures: app/build/screenshots/rc13list-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc13ListTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val main = File("src/main/java/dev/nostafobic/qefto").takeIf { it.isDirectory } ?: File("app/src/main/java/dev/nostafobic/qefto")
    private val res = File("src/main/res").takeIf { it.isDirectory } ?: File("app/src/main/res")

    private fun shot(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // ---- The player --------------------------------------------------------------------------------------------------

    /** The recording: Back from a video showed the song screen for ~120 ms while the window left. */
    @Test fun closingAVideoKeepsWhatItShowsUntilTheWindowIsGone() {
        val src = File(main, "PlayerActivity.kt").readText()
        val stop = src.substringAfter("override fun stop() {").substringBefore("override fun jump")
        val unhooked = stop.indexOf("removeListener(listener)")
        assertTrue("the player's listener goes before it's stopped: $stop", unhooked >= 0 && unhooked < stop.indexOf("stop(); clearMediaItems()"))
        assertTrue("and the clock is told", "leaving = true" in stop)
        val tick = src.substringAfter("private fun tick(").substringBefore("private suspend fun loadArt")
        assertTrue("the seek bar keeps its place, not the stopped player's 0", "if (leaving) break" in tick)
    }

    /** The screenshot: the Library page beside a sideways video once ⋯ opened; the window was see-through since beta89. */
    @Test fun thePlayersWindowIsSolidBlack() {
        val themes = File(res, "values/themes.xml").readText()
        val player = themes.substringAfter("<style name=\"Theme.Qefto.Player\"").substringBefore("</style>")
        assertTrue("not see-through: $player", "windowIsTranslucent" !in player)
        assertTrue("black behind everything: $player", "<item name=\"android:windowBackground\">@android:color/black</item>" in player)
        assertTrue("no preview window in the theme's paper colour: $player", "<item name=\"android:windowDisablePreview\">true</item>" in player)
        res.listFiles { f: File -> f.name.startsWith("values") }.orEmpty().forEach { dir ->
            val text = File(dir, "themes.xml").takeIf { it.isFile }?.readText() ?: return@forEach
            assertTrue("${dir.name} doesn't make the player see-through again",
                "Theme.Qefto.Player\"" !in text || "windowIsTranslucent" !in text.substringAfter("Theme.Qefto.Player\"").substringBefore("</style>"))
        }
    }

    // ---- Media's save location ---------------------------------------------------------------------------------------

    @Test fun aStoragesTopSavesIntoItsOwnQeftoFolder() {
        val roots = listOf(File("/storage/emulated/0"), File("/storage/ABCD-1234"))
        assertEquals(File("/storage/emulated/0/Qefto"), GrabFiles.ownFolderIn(File("/storage/emulated/0"), roots))
        assertEquals(File("/storage/ABCD-1234/Qefto"), GrabFiles.ownFolderIn(File("/storage/ABCD-1234"), roots))
        assertEquals("a folder below the top is used as it is", File("/storage/emulated/0/Movies"),
            GrabFiles.ownFolderIn(File("/storage/emulated/0/Movies"), roots))
        val src = File(main, "SettingsScreen.kt").readText()
        assertTrue("Use folder goes through it", "GrabFiles.ownFolderIn(GrabFiles.lookupDirect(context, path), GrabFiles.storageRoots(context))" in src)
        assertTrue("Android's folder picker is gone from Save location", "OpenDocumentTree" !in src && "\"Pick a folder\"" !in src)
    }

    // ---- Tips --------------------------------------------------------------------------------------------------------

    /**
     * The screenshot of the sides menu with the Media walk's Queue tip over it, and "the tab selector is bigger, but the tip
     * indication is small circle": a spot measured while what holds it is scaled (a side's turn) kept that size.
     */
    @Test fun aTipsSpotIsMeasuredAgainOnceWhatHoldsItHasMoved() {
        val anchors = TipAnchors()
        val scale = mutableFloatStateOf(0.5f)
        val walk = mutableStateOf<TipWalk?>(null)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme {
                CompositionLocalProvider(LocalTipAnchors provides anchors) {
                    Box(Modifier.fillMaxSize().background(QeftoColors.Background)) {
                        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = scale.floatValue; scaleY = scale.floatValue }) {
                            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp).size(120.dp, 56.dp).tipAnchor("tab:queue", CircleShape))
                        }
                        TipLayer(anchors, null, walk.value, {}, { walk.value = it })
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(500)
        val small = anchors.of("tab:queue")!!
        val full = with(compose.activity.resources.displayMetrics) { 120f * density }
        assertEquals("measured at half size while scaled", full / 2, small.width, 2f)
        // What holds it settles at full size; the spot isn't told (only a layout change tells it).
        compose.runOnUiThread { scale.floatValue = 1f; Snapshot.sendApplyNotifications() }
        compose.mainClock.advanceTimeBy(500)
        val stale = anchors.of("tab:queue")!!
        assertEquals("not told: it still says half (the owner's small circle under a grown tab)", full / 2, stale.width, 2f)
        // A walk comes up now: it measures its spot again and cuts out the whole of it.
        compose.runOnUiThread { walk.value = TipWalk("walk:Media", listOf(TipStep("tab:queue", "Queue", "Downloads on their way and done."))); Snapshot.sendApplyNotifications() }
        compose.mainClock.advanceTimeBy(100)
        assertTrue(compose.onAllNodesWithText("Queue").fetchSemanticsNodes().isNotEmpty())
        assertEquals("the spotlight's spot is the tab as drawn now", full, anchors.of("tab:queue")!!.width, 2f)
        // And still while it settles: what holds it moves again just after the tip came up.
        compose.runOnUiThread { scale.floatValue = 0.8f; Snapshot.sendApplyNotifications() }
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(full * 0.8f, anchors.of("tab:queue")!!.width, 2f)
        assertTrue("refresh says when nothing moved", !anchors.refresh("tab:queue"))
    }

    /** A tip waits, out of sight, while something is over the app, and comes back after. */
    @Test fun aTipWaitsWhileSomethingIsOverTheApp() {
        val anchors = TipAnchors()
        val quiet = mutableStateOf(false)
        val walk = mutableStateOf<TipWalk?>(TipWalk("walk:Media", listOf(TipStep("tab:queue", "Queue", "Downloads on their way and done."))))
        compose.setContent {
            QeftoTheme {
                CompositionLocalProvider(LocalTipAnchors provides anchors) {
                    Box(Modifier.fillMaxSize().background(QeftoColors.Background)) {
                        Box(Modifier.align(Alignment.BottomCenter).size(56.dp).tipAnchor("tab:queue", CircleShape))
                        TipLayer(anchors, null, walk.value, {}, { walk.value = it }, quiet = quiet.value)
                    }
                }
            }
        }
        compose.waitForIdle()
        assertTrue("not over the sides menu", compose.onAllNodesWithText("Queue").fetchSemanticsNodes().isEmpty())
        assertTrue("kept for later", walk.value != null)
        compose.runOnUiThread { quiet.value = true }
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithText("Queue").fetchSemanticsNodes().isNotEmpty())
        // The frame: what counts as over the app, and the wait asked again after it.
        val chrome = File(main, "AppChrome.kt").readText()
        val covered = chrome.substringAfter("fun tipCovered()").substringBefore("fun tipQuiet()")
        listOf("sides.open", "sides.visible", "jobsUi.open", "hubUi.open", "themeGrow.running", "SheetStack.showing", "you", "viewer.open")
            .forEach { assertTrue("$it covers the app: $covered", it in covered) }
        assertTrue("fun tipQuiet() = tipsOn == true && !tipCovered()" in chrome)
        assertTrue("TipLayer hides while covered", "quiet = !tipCovered())" in chrome)
        val start = chrome.substringAfter("kotlinx.coroutines.delay(1_200)").substringBefore("autoTipped = true")
        assertTrue("after the wait, asked again: $start", "tipAnchors.refresh(spot)" in start && "!tipQuiet()" in start)
    }

    // ---- Cloud › Backup ----------------------------------------------------------------------------------------------

    private val queue = listOf(
        CameraBackup.Queued("k1", "IMG_2041.jpg", 3_400_000, "1"),
        CameraBackup.Queued("k2", "Trip to Sylhet.mp4", 48_000_000, "1"),
    )
    private val list = buildList {
        add(CloudTransfer("r", "QEFTO-2.1.0-rc12-arm64-v8a.apk", upload = true, done = 18_000_000, total = 50_000_000, state = CloudTransfer.State.Running, backup = true))
        repeat(14) { add(CloudTransfer("d$it", "Photo $it.jpg", upload = true, done = 60_000_000, total = 60_000_000, state = CloudTransfer.State.Done)) }
    }
    private val running = CameraBackup.Status(System.currentTimeMillis(), uploaded = 9, waiting = 2, message = "Backing up folders…", running = true)

    /** The screenshot: "Backing up" and "Transfers" were two cards, and only the file going showed, under Now. */
    @Test fun oneBackingUpCardAndEveryWaitingFileWithItsStop() {
        val shown = mutableStateOf("light")
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of(shown.value)) {
                    Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(QeftoSpace.l), verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                        TransfersSummary(list, running, queue)
                        TransferGroupTitle("Now", 1)
                        TransferCard(list[0], stop = {})
                        TransferGroupTitle("Waiting", queue.size)
                        queue.forEach { QueuedLine(it, Modifier.padding(horizontal = QeftoSpace.s)) }
                    }
                }
            }
        for (look in listOf("light", "dark")) {
            compose.runOnUiThread { shown.value = look }
            compose.waitForIdle()
            assertEquals("one card says it", 1, compose.onAllNodesWithText("Backing up").fetchSemanticsNodes().size)
            assertTrue("no Transfers card beside it", compose.onAllNodesWithText("Transfers").fetchSemanticsNodes().isEmpty())
            assertTrue(compose.onAllNodesWithText("9 uploaded · 2 to go").fetchSemanticsNodes().isNotEmpty())
            assertEquals("one Stop all", 1, compose.onAllNodesWithText("Stop all").fetchSemanticsNodes().size)
            queue.forEach { q -> assertEquals("${q.name} listed with its Stop", 1, compose.onAllNodesWithContentDescription("Stop ${q.name}").fetchSemanticsNodes().size) }
            // 890 MB of transfers (858 MB sent) and 51.4 MB still to start: 0.94 GB, not 0.89.
            assertTrue("the bytes count the files still to start", compose.onAllNodesWithText("858 MB of 0.94 GB").fetchSemanticsNodes().isNotEmpty())
            shot("rc13list-backup-$look")
        }
    }

    @Test fun aWaitingFilesStopLeavesItOutOfThisPass() {
        CameraBackup.queueState.value = queue
        try {
            compose.setContent {
                QeftoTheme {
                    val shown by CameraBackup.queue.collectAsState()
                    Column(Modifier.fillMaxSize().background(QeftoColors.Background)) { shown.forEach { QueuedLine(it) } }
                }
            }
            compose.waitForIdle()
            compose.onNodeWithContentDescription("Stop IMG_2041.jpg").performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
            assertEquals(listOf("k2"), CameraBackup.queue.value.map { it.key })
            assertTrue(compose.onAllNodesWithText("IMG_2041.jpg").fetchSemanticsNodes().isEmpty())
            val pass = File(main, "cloud/CameraBackup.kt").readText()
            assertTrue("each loop passes a stopped file over",
                "if (item.key in skipped) { pass.done(item.size); continue }" in pass && "if (folderKey(folder, file) in skipped) { pass.done(size); continue }" in pass)
            assertTrue("forgotten when the pass ends", "finally { queueState.value = emptyList(); skipped.clear() }" in pass)
        } finally {
            CameraBackup.queueState.value = emptyList()
        }
    }

    /** Idle, the card is the automatic backup's, with its last check (it was a card of its own). */
    @Test fun idleTheCardIsTheAutomaticBackups() {
        compose.setContent {
            QeftoTheme {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(QeftoSpace.l)) {
                    TransfersSummary(emptyList(), CameraBackup.Status(System.currentTimeMillis() - 60_000, uploaded = 3, waiting = 0, message = "Everything is backed up."))
                }
            }
        }
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithText("Automatic backup").fetchSemanticsNodes().isNotEmpty())
        assertTrue(compose.onAllNodesWithText("Everything is backed up.").fetchSemanticsNodes().isNotEmpty())
        assertTrue(compose.onAllNodesWithText("Last check", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(compose.onAllNodesWithText("Stop all").fetchSemanticsNodes().isEmpty())
    }
}
