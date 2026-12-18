package dev.nostafobic.qefto

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.test.core.app.ApplicationProvider
import dev.nostafobic.qefto.cloud.CameraBackup
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudAccounts
import dev.nostafobic.qefto.cloud.CloudPhase
import dev.nostafobic.qefto.cloud.CopiesAutoClear
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.contrastRatio
import dev.nostafobic.qefto.design.deepenForWhite
import dev.nostafobic.qefto.design.qeftoField
import dev.nostafobic.qefto.ui.shell.FACE_FADE
import dev.nostafobic.qefto.ui.shell.QeftoPage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 2.0.1-rc1 (owner's bug list, 2026-12-17): the password step's Back and Forgot password, the theme picker that only
 * offers its icon (and only switches) when the theme shows now, the player lock's ink on night themes, folder backup
 * keeping its account awake, the offline cloud video that minimized as audio, the side turn's fade, the copies'
 * 10-minute timer, and the About page. Pictures: app/build/screenshots/r201-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Release201Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @org.junit.Before fun workManager() {
        runCatching { androidx.work.WorkManager.getInstance(context) }
            .onFailure { androidx.work.WorkManager.initialize(context, androidx.work.Configuration.Builder().build()) }
    }

    @After fun tearDown() {
        CloudAccounts.resetForTest(context)
        CameraBackup.save(context, CameraBackup.Settings())
        CopiesAutoClear.setEnabled(context, false)
    }

    // --- 1: two-step verification ------------------------------------------------------------------------------------

    @Test fun passwordStepOffersForgotAlwaysAndBackOnlyAfterAWrongPassword() {
        val phase = androidx.compose.runtime.mutableStateOf(CloudPhase.Password("MyNameMyName!"))
        compose.setContent {
            QeftoTheme { Box(Modifier.fillMaxSize().qeftoField(true)) { QeftoPage { PasswordStep(Cloud.get(compose.activity), phase.value) } } }
        }
        compose.onNodeWithText("Forgot password?").assertExists()
        compose.onNodeWithText("Back").assertDoesNotExist()
        phase.value = CloudPhase.Password("MyNameMyName!", error = "That password isn't right.")
        compose.waitForIdle()
        compose.onNodeWithText("Back").assertExists()
        compose.onNodeWithText("Forgot password?").assertExists()
        capture("r201-password-wrong")
    }

    // --- 2: the side turn ----------------------------------------------------------------------------------------------

    @Test fun aSideTurningAwayIsGoneBeforeTheTurnEnds() {
        fun shown(position: Float) = (1f - kotlin.math.abs(position) * FACE_FADE).coerceIn(0f, 1f)
        assertEquals(1f, shown(0f), 0f)
        assertEquals("gone at 70 % of the travel, not lingering to the end", 0f, shown(0.7f), 0.001f)
        assertEquals(0f, shown(1f), 0f)
    }

    // --- 8: themes ---------------------------------------------------------------------------------------------------

    @Test fun aThemeShowsNowOnlyInItsMode() {
        // System: the phone's mode decides.
        assertTrue(themeShowsNow("system", dark = true, phoneDark = true))
        assertFalse("the day theme while the phone is dark", themeShowsNow("system", dark = false, phoneDark = true))
        // Fixed Day: the night theme isn't on screen, so changing it neither offers the icon nor switches to night.
        assertFalse(themeShowsNow("light", dark = true, phoneDark = true))
        assertTrue(themeShowsNow("light", dark = false, phoneDark = true))
        assertTrue(themeShowsNow("dark", dark = true, phoneDark = false))
        assertFalse(themeShowsNow("dark", dark = false, phoneDark = false))
    }

    // --- 9: the player's lock --------------------------------------------------------------------------------------------

    @Test fun nightAccentsAreDeepenedToReadOnWhite() {
        // Light accents of night themes (they're light to read on dark pages) become deeper versions of themselves.
        for (accent in listOf(Color(0xFF8FD3FF), Color(0xFFB9A4FF), Color(0xFFFFC46B), Color(0xFF7FE0B0))) {
            val ink = deepenForWhite(accent)
            assertTrue("$accent → $ink is too light on white", contrastRatio(ink, Color.White) >= 2.99f)
            assertTrue("$accent lost its colour", dev.nostafobic.qefto.design.Oklab.chroma(ink) > 0.03)
        }
        // A deep accent stays as it is.
        val deep = Color(0xFF1E4FD8)
        assertEquals(deep, deepenForWhite(deep))
    }

    // --- 16: folder backup with two accounts ------------------------------------------------------------------------------

    @Test fun anAccountThatBacksUpFoldersStaysAwake() {
        val second = CloudAccounts.add(context)!!
        CameraBackup.save(context, CameraBackup.Settings().withFolder("/storage/emulated/0/DCIM/Camera", second))
        assertEquals(setOf(second), CameraBackup.accountsBackingUp(context))
        val quiet = TimeUnit.HOURS.toMillis(1)
        assertTrue("an idle account off screen sleeps", CloudAccounts.shouldSleep(onScreen = false, awake = true, busy = false, quietMs = quiet))
        assertFalse("not one that backs up folders", CloudAccounts.shouldSleep(onScreen = false, awake = true, busy = false, quietMs = quiet, backsUp = true))
    }

    // --- 19: offline cloud video ------------------------------------------------------------------------------------

    @Test fun aVideoNotLoadedYetIsKnownByItsName() {
        fun item(title: String) = MediaItem.Builder().setMediaId("qefto-cloud://1/123").setMediaMetadata(MediaMetadata.Builder().setTitle(title).build()).build()
        assertTrue(MiniState.namedVideo(item("Holiday.mp4")))
        assertTrue(MiniState.namedVideo(item("clip.MKV")))
        assertFalse(MiniState.namedVideo(item("Song.mp3")))
        assertFalse(MiniState.namedVideo(null))
    }

    // --- 6: downloaded copies ---------------------------------------------------------------------------------------

    @Test fun copiesGoTenMinutesAfterLeaving() {
        val left = 1_000_000L
        assertFalse(CopiesAutoClear.overdue(0, left + TimeUnit.HOURS.toMillis(5)))
        assertFalse(CopiesAutoClear.overdue(left, left + TimeUnit.MINUTES.toMillis(9)))
        assertTrue(CopiesAutoClear.overdue(left, left + TimeUnit.MINUTES.toMillis(10)))
        assertFalse("off by default", CopiesAutoClear.enabled(context))
    }

    @Test fun leavingWithTheSwitchOnSetsTheTimerAndComingBackSoonStopsIt() {
        CopiesAutoClear.setEnabled(context, true)
        CopiesAutoClear.left(context)
        val prefs = context.getSharedPreferences("copies-auto-clear", Context.MODE_PRIVATE)
        assertTrue(prefs.getLong("leftAt", 0) > 0)
        CopiesAutoClear.back(context)
        assertEquals("back within 10 minutes: nothing is cleared", 0L, prefs.getLong("leftAt", 0))
        assertEquals(null, CopiesAutoClear.notice.value)
    }

    @Test fun theStartClearsCopiesWhoseTimeRanOutWhileQeftoWasStopped() {
        val opened = File(context.cacheDir, "cloud-open/abc").apply { mkdirs() }
        File(opened, "film.mp4").writeBytes(ByteArray(2048))
        val tdlib = File(context.cacheDir, "tdlib/videos").apply { mkdirs() }
        File(tdlib, "part.mp4").writeBytes(ByteArray(4096))
        CopiesAutoClear.setEnabled(context, true)
        context.getSharedPreferences("copies-auto-clear", Context.MODE_PRIVATE).edit()
            .putLong("leftAt", System.currentTimeMillis() - TimeUnit.MINUTES.toMillis(30)).commit()
        CopiesAutoClear.install(context as android.app.Application)
        assertFalse("opened copies", File(context.cacheDir, "cloud-open").exists())
        assertFalse("Telegram's cache", File(context.cacheDir, "tdlib").exists())
        // The size is told once the moved copies are deleted in the background.
        val until = System.currentTimeMillis() + 5_000
        while (CopiesAutoClear.notice.value == null && System.currentTimeMillis() < until) Thread.sleep(20)
        assertEquals(6144L, CopiesAutoClear.notice.value)
        CopiesAutoClear.noticed(context)
        assertEquals(null, CopiesAutoClear.notice.value)
    }

    // --- 13: About --------------------------------------------------------------------------------------------------

    @Test fun lookAtAbout() {
        compose.setContent { QeftoTheme { Box(Modifier.fillMaxSize().qeftoField(true)) { QeftoPage { AboutCards() } } } }
        compose.onNodeWithText(About.BINANCE_PAY_ID).assertExists()
        compose.onNodeWithText(About.BSC_ADDRESS).assertExists()
        compose.onNodeWithText("Telegram ↗").assertExists()
        capture("r201-about")
    }

    private fun capture(name: String) {
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
