package dev.nostafobic.qefto

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import dev.nostafobic.qefto.cloud.ChannelMessage
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudAccounts
import dev.nostafobic.qefto.cloud.CloudBackend
import dev.nostafobic.qefto.cloud.CloudCrypto
import dev.nostafobic.qefto.cloud.CloudEngine
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudOp
import dev.nostafobic.qefto.cloud.CloudPhase
import dev.nostafobic.qefto.cloud.CloudProfile
import dev.nostafobic.qefto.cloud.SafePhase
import dev.nostafobic.qefto.cloud.lockSafe
import dev.nostafobic.qefto.cloud.openForTest
import dev.nostafobic.qefto.design.ComingRows
import dev.nostafobic.qefto.design.LOCK_TURN_MS
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.files.PhoneFiles
import dev.nostafobic.qefto.ui.shell.Destination
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import java.io.File
import java.time.Duration
import kotlin.math.abs

/**
 * 376, the owner: "there's no locking/unlocking animation in the safe … check for interaction lacking/seamless animations".
 * The Safe and the cloud open and close, the app lock's cover lifts off, and rows that come later unfold. Pictures: 376-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Final376MotionTest {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val cloud by lazy { Cloud.of(context, CloudAccounts.FIRST) }
    private val secret = "Passport scan.pdf"
    private val SHOTS = setOf(4, 8, 12, 16, 22, 34)

    @Before fun start() {
        cloud
        PhoneFiles.accessCheck = { true }
        Tips.setOn(context, false)
        GrabStore.get(context).setPreferences { it.copy(theme = "dark") }
    }

    @After fun reset() {
        PhoneFiles.accessCheck = { android.os.Environment.isExternalStorageManager() }
        Tips.setOn(context, true)
        GrabStore.get(context).setPreferences { it.copy(theme = "system", dayLook = "light", nightLook = "dark") }
        cloud.openForTest(null, null, null)
        cloud.safeState.value = SafePhase.Checking
        cloud.phaseState.value = CloudPhase.Off
        AppLock.set(context, false)
    }

    private class NoChannel : CloudBackend {
        override val maxPart: Long = 1L shl 30
        override suspend fun sendText(text: String) = 1L
        override suspend fun sendFile(file: File, caption: String?, progress: (Long) -> Unit) = 1L
        override suspend fun messages() = emptyList<ChannelMessage>()
        override suspend fun fetch(id: Long, progress: (Long) -> Unit): File = error("no files here")
        override suspend fun delete(ids: List<Long>) = Unit
        override suspend fun release(id: Long) = Unit
        override suspend fun texts(after: Long) = emptyList<Pair<Long, String>>()
        override suspend fun pinned(): Pair<Long, String>? = null
        override suspend fun pin(id: Long) = Unit
    }

    private fun engine(safe: Boolean, key: ByteArray, name: String) = CloudEngine(NoChannel(), key, temp.newFolder(), safe = safe,
        index = CloudIndex().apply { apply(CloudOp.AddFile("f1", CloudIndex.ROOT, name, 420_000, "application/pdf", 1_780_000_000_000, "%064x".format(1), true, ByteArray(32), listOf(9L), at = 1_780_000_000_000), 2L) })

    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun secure() = compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0

    /** Lets state and effects through, then [ms] go by. */
    private fun go(ms: Long) {
        shadowOf(Looper.getMainLooper()).idle(); compose.waitForIdle()
        compose.mainClock.advanceTimeBy(ms)
        shadowOf(Looper.getMainLooper()).idle(); compose.waitForIdle()
    }

    private fun picture(name: String?): Bitmap {
        val window = compose.activity.window; val root = window.decorView
        val picture = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(window, picture, { result = it }, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        if (result != PixelCopy.SUCCESS) compose.runOnIdle { root.draw(Canvas(picture)) }
        if (name != null) {
            val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
            File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return picture
    }

    private fun cloudTab(ready: Boolean = true) {
        cloud.profileState.value = CloudProfile("Ratri", "ratri")
        cloud.openForTest(engine(false, CloudCrypto.randomKey(), "Holiday.pdf"), null, null)
        cloud.phaseState.value = if (ready) CloudPhase.Ready("Ratri") else CloudPhase.Unlock()
        cloud.safeState.value = SafePhase.Locked()
        compose.mainClock.autoAdvance = false
        val store = GrabStore.get(context)
        compose.setContent { QeftoApp(store, Incoming(), {}, Destination.Cloud) }
        repeat(4) { go(500) }
    }

    private fun toSafe() {
        val opens = SemanticsMatcher("opens the Safe") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Open the Safe" ||
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { d -> d.contains("Open the Safe") } == true }
        compose.onAllNodes(opens).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        repeat(3) { go(500) }
    }

    private fun openSafe() {
        val key = CloudCrypto.randomKey()
        cloud.openForTest(cloud.engine, engine(true, key, secret), key)
    }

    // --- The Safe -----------------------------------------------------------------------------------------------------

    @Test fun theSafeOpensAndCloses() = opensAndCloses("jade")
    @Test fun theSafeOpensAndClosesByDay() = opensAndCloses("light")

    private fun opensAndCloses(look: String) {
        GrabStore.get(context).setPreferences { if (look == "light") it.copy(theme = "light", dayLook = look) else it.copy(theme = "dark", nightLook = look) }
        cloudTab(); toSafe()
        assertTrue(shows("Enter the Safe's")); assertFalse(shows(secret)); assertFalse(secure())
        picture("376-$look-1-locked")
        openSafe(); go(0)
        var both = 0
        val frames = (LOCK_TURN_MS / 16)
        for (i in 0..frames) {
            compose.mainClock.advanceTimeByFrame(); shadowOf(Looper.getMainLooper()).idle(); compose.waitForIdle()
            if (shows(secret)) assertTrue("frame $i: its files are safe from screenshots", secure())
            if (shows(secret) && shows("Enter the Safe's")) both++
            if (i in SHOTS) picture("376-$look-2-opening-${"%02d".format(i)}")
        }
        assertTrue("the lock gives way to the files over some frames, not in one: $both", both > 10)
        go(1_200)
        assertTrue(shows(secret)); assertFalse(shows("Enter the Safe's")); assertTrue(secure())
        picture("376-$look-3-open")

        cloud.lockSafe(); go(0)
        both = 0
        for (i in 0..frames) {
            compose.mainClock.advanceTimeByFrame(); shadowOf(Looper.getMainLooper()).idle(); compose.waitForIdle()
            if (shows(secret)) assertTrue("frame $i: still safe from screenshots as they go", secure())
            if (shows(secret) && shows("Enter the Safe's")) both++
            if (i in SHOTS) picture("376-$look-4-closing-${"%02d".format(i)}")
        }
        assertTrue("and the lock closes in front of them: $both", both > 10)
        go(1_200)
        assertFalse(shows(secret)); assertTrue(shows("Enter the Safe's")); assertFalse("the lock itself can be captured, as before", secure())
        picture("376-$look-5-locked")
    }

    /** Locked while Qefto was in the background: its files aren't there for a single frame of coming back. */
    @Test fun lockedOutOfSightItsFilesNeverLeaveOnScreen() {
        cloudTab(); toSafe(); openSafe(); repeat(3) { go(500) }
        assertTrue(shows(secret))
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(121))
        assertEquals(SafePhase.Locked(), cloud.safe.value)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        shadowOf(Looper.getMainLooper()).idle(); compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame(); compose.waitForIdle()
        assertFalse("its files on the first frame back", shows(secret))
        assertTrue(shows("Enter the Safe's"))
    }

    /** A wrong PIN: "Unlocking…" and the lock again, one giving way to the other. */
    @Test fun theLocksOwnStepsGiveWay() {
        cloudTab(); toSafe()
        cloud.safeState.value = SafePhase.Working("Unlocking"); go(0); go(80)
        assertTrue(shows("Unlocking…")); assertTrue("the step before is still going", shows("Enter the Safe's"))
        go(1_000); assertFalse(shows("Enter the Safe's"))
        picture("376-safe-6-unlocking")
        cloud.safeState.value = SafePhase.Locked("Wrong PIN."); go(0); go(1_000)
        assertTrue(shows("Enter the Safe's")); assertTrue(shows("Wrong")); assertFalse(shows("Unlocking…"))
    }

    // --- The cloud ----------------------------------------------------------------------------------------------------

    @Test fun theCloudOpensOnceItsUnlocked() {
        cloudTab(ready = false)
        assertFalse(shows("Cloud Explorer"))
        cloud.phaseState.value = CloudPhase.Ready("Ratri"); go(0); go(150)
        picture("376-cloud-opening")
        go(1_500)
        assertTrue(shows("Cloud Explorer"))
        picture("376-cloud-open")
    }

    // --- The app lock -------------------------------------------------------------------------------------------------

    @Test fun theCoverLiftsOffAndIsWholeAtOnce() {
        val app = compose.activity
        var under = 0
        shadowOf(app.getSystemService(android.app.KeyguardManager::class.java)).setIsDeviceSecure(true)
        app.getSharedPreferences("qefto.lock", android.content.Context.MODE_PRIVATE).edit().putBoolean("on", true).commit()
        AppLock.processStarted(app, false); assertTrue(AppLock.locked.value)
        compose.mainClock.autoAdvance = false
        compose.setContent { AppLockGate { QeftoTheme(look = QeftoLooks.of("dark")) {
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Red).clickable { under++ }) { QeftoText("Private") }
        } } }
        compose.mainClock.advanceTimeBy(800); compose.waitForIdle()
        fun red(name: String? = null) = picture(name).getPixel(30, 1200).let { android.graphics.Color.red(it) - android.graphics.Color.blue(it) }
        val whole = red("376-cover-1-locked")
        assertTrue("covered: $whole", whole < 60)
        compose.runOnUiThread { AppLock.unlock() }; compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame(); compose.waitForIdle()
        assertTrue("read at once", shows("Private")); assertFalse("the cover says nothing any more", shows("Qefto is locked"))
        compose.mainClock.advanceTimeBy(48); compose.waitForIdle()
        val part = red("376-cover-2-lifting")
        assertTrue("partly through: $part", part > whole + 20 && part < 250)
        compose.onRoot().performTouchInput { click(Offset(30f, 1200f)) }; compose.mainClock.advanceTimeByFrame(); compose.waitForIdle()
        assertEquals("Qefto answers while it lifts", 1, under)
        // Locked again half way: whole in the first frame, not fading back in.
        compose.runOnUiThread { AppLock.processStarted(app, false) }; compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame(); compose.waitForIdle()
        assertTrue("whole at once: ${red()}", red() <= whole)
        assertFalse(shows("Private"))
        compose.runOnUiThread { AppLock.unlock() }; compose.waitForIdle()
        compose.mainClock.advanceTimeBy(600); compose.waitForIdle()
        assertTrue("gone: ${red()}", red("376-cover-3-gone") > 200)
    }

    // --- Rows that come later -----------------------------------------------------------------------------------------

    @Test fun rowsThatComeLaterUnfold() {
        var rows by mutableStateOf(listOf("Pixel", "Redmi"))
        compose.mainClock.autoAdvance = false
        compose.setContent { QeftoTheme(look = QeftoLooks.of("dark")) { Column(Modifier.fillMaxSize().background(QeftoColors.Background)) {
            ComingRows(rows, key = { it }, empty = { Note("Nobody yet") }) { Box(Modifier.height(48.dp)) { QeftoText(it) } }
            Box(Modifier.testTag("below")) { QeftoText("Below") }
        } } }
        compose.mainClock.advanceTimeBy(500); compose.waitForIdle()
        fun below() = compose.onAllNodesWithTag("below").fetchSemanticsNodes().first().positionInRoot.y / compose.density.density
        fun change(to: List<String>, what: String): Float {
            val from = below()
            compose.runOnUiThread { rows = to }; compose.waitForIdle()
            val seen = buildList { add(from); repeat(60) { compose.mainClock.advanceTimeByFrame(); compose.waitForIdle(); add(below()) } }
            val steps = seen.zipWithNext { a, b -> abs(b - a) }
            assertTrue("$what jumps ${steps.max()} of ${abs(seen.last() - from)}: $seen", steps.max() < abs(seen.last() - from) * 0.35f)
            return seen.last() - from
        }
        val two = below()
        val row = 48f + 2 * 12f + 1f
        assertEquals("a new row and its line", row, change(listOf("Pixel", "Mi 13", "Redmi"), "a row in the middle"), 1.5f)
        assertEquals("the first one goes with the line under it", -row, change(listOf("Mi 13", "Redmi"), "the first row"), 1.5f)
        assertEquals(two, below(), 0.5f)
        assertTrue(shows("Mi 13")); assertFalse(shows("Pixel")); assertFalse(shows("Nobody yet"))
        change(emptyList(), "all of them"); assertTrue(shows("Nobody yet")); assertFalse(shows("Redmi"))
        change(listOf("Redmi"), "one again"); assertFalse(shows("Nobody yet")); assertTrue(shows("Redmi"))
    }
}
