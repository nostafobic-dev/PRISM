package dev.nostafobic.qefto

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import dev.nostafobic.qefto.cloud.CameraBackup
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * rc13 (owner: "why qefto isn't automatically backing up folders while the option is already on? I need to click the back
 * up now button every time"; N-279): "Stop all" on the cloud notice cancelled the automatic check and the wake-up for new
 * files while backup stayed on, and nothing set them up again until a setting changed.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc13Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context: Context get() = compose.activity.applicationContext
    private val folder = "/storage/emulated/0/Documents"

    @Before fun work() {
        runCatching { WorkManager.getInstance(context) }.onFailure { WorkManager.initialize(context, Configuration.Builder().build()) }
    }

    @After fun reset() {
        CameraBackup.save(context, CameraBackup.Settings())
        dev.nostafobic.qefto.files.PhoneFiles.accessCheck = { android.os.Environment.isExternalStorageManager() }
    }

    private fun unique(name: String): List<WorkInfo> = WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get(10, TimeUnit.SECONDS)
    private fun waiting(name: String) = unique(name).filter { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING }

    @Test fun stopAllKeepsTheAutomaticBackupWhileItsOn() {
        CameraBackup.save(context, CameraBackup.Settings(folders = listOf(folder)))
        val check = waiting("qefto-camera-periodic").single()
        val wake = waiting("qefto-camera-trigger").single()
        assertEquals("the automatic check runs every hour", TimeUnit.HOURS.toMillis(CameraBackup.EVERY_HOURS), check.periodicityInfo!!.repeatIntervalMillis)
        assertTrue("the wake-up waits for new files", wake.constraints.contentUriTriggers.isNotEmpty())
        // "Stop all" on the cloud notice.
        CameraBackup.runNow(context)
        CameraBackup.stop(context)
        assertTrue("back up now is stopped", waiting("qefto-camera-now").isEmpty())
        val checkAfter = waiting("qefto-camera-periodic").single()
        val wakeAfter = waiting("qefto-camera-trigger").single()
        assertTrue("the wake-up is there again", wakeAfter.constraints.contentUriTriggers.isNotEmpty())
        // The check starts its count again, so the pass just stopped doesn't start again at once.
        assertEquals(TimeUnit.HOURS.toMillis(CameraBackup.EVERY_HOURS), checkAfter.initialDelayMillis)
        assertNotEquals(check.id, checkAfter.id)
    }

    @Test fun turningBackupOffStillStopsEverything() {
        CameraBackup.save(context, CameraBackup.Settings(folders = listOf(folder)))
        assertEquals(1, waiting("qefto-camera-periodic").size)
        CameraBackup.save(context, CameraBackup.Settings())
        CameraBackup.stop(context)
        assertTrue(waiting("qefto-camera-periodic").isEmpty())
        assertTrue(waiting("qefto-camera-trigger").isEmpty())
    }

    @Test fun startingQeftoSetsUpADroppedBackupAgainWithoutCuttingOneOff() {
        CameraBackup.save(context, CameraBackup.Settings(folders = listOf(folder)))
        val work = WorkManager.getInstance(context)
        // Dropped, as "Stop all" did before rc13.
        work.cancelAllWorkByTag("qefto-backup").result.get(10, TimeUnit.SECONDS)
        assertTrue(waiting("qefto-camera-periodic").isEmpty())
        CameraBackup.ensureScheduled(context)
        val check = waiting("qefto-camera-periodic").single()
        val wake = waiting("qefto-camera-trigger").single()
        assertEquals(0L, check.initialDelayMillis)
        // A second start leaves the wake-up as it is (it may be the pass that started QEFTO).
        CameraBackup.ensureScheduled(context)
        assertEquals(wake.id, waiting("qefto-camera-trigger").single().id)
        assertEquals(check.id, waiting("qefto-camera-periodic").single().id)
        // Off: a start doesn't set anything up.
        CameraBackup.save(context, CameraBackup.Settings())
        CameraBackup.ensureScheduled(context)
        assertTrue(waiting("qefto-camera-periodic").isEmpty())
    }

    @Test fun thePanelSaysWhenThePhoneLimitsQeftoInTheBackground() {
        dev.nostafobic.qefto.files.PhoneFiles.accessCheck = { true }
        CameraBackup.save(context, CameraBackup.Settings(folders = listOf(folder)))
        val power = shadowOf(compose.activity.getSystemService(PowerManager::class.java))
        power.setIgnoringBatteryOptimizations(compose.activity.packageName, false)
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Dark) {
                Box(Modifier.fillMaxSize().background(QeftoColors.Background).verticalScroll(rememberScrollState()).padding(16.dp)) {
                    FolderBackupPanel(addFolder = {})
                }
            }
        }
        compose.waitForIdle()
        fun shows(text: String) = compose.onAllNodes(androidx.compose.ui.test.hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
        assertTrue(shows("This phone limits Qefto in the background"))
        assertTrue(shows("Let Qefto run in the background"))
        shot("rc13-folder-backup-limited")
        compose.onNode(androidx.compose.ui.test.hasText("Let Qefto run in the background")).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue("the background guide opens", shows("Keep Qefto connected"))
        // Allowed: the note goes once QEFTO is back in front.
        power.setIgnoringBatteryOptimizations(compose.activity.packageName, true)
        compose.onNode(androidx.compose.ui.test.hasText("Done")).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
        assertFalse(shows("This phone limits Qefto in the background"))
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
