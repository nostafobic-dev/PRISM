package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.nostafobic.prism.ui.shell.Destination
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders the real screens on the JVM and writes PNGs to app/build/screenshots, so layouts can be
 * checked without a device. Glass renders in its Static tier here (no GPU), so blur is not shown.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun download() = shoot("download", Destination.Download)
    @Test fun queue() = shoot("queue", Destination.Queue)
    @Test fun hub() = shoot("hub", Destination.Hub)
    @Test fun hubClipboardGate() = shoot("hub-clipboard", Destination.HubClipboard)
    @Test fun cloud() = shoot("cloud", Destination.Cloud)
    @Test fun library() = shoot("library", Destination.Library)
    @Test fun settings() = shoot("settings", Destination.MediaSettings)
    @Test fun hubSettings() = shoot("hub-settings", Destination.HubSettings)
    @Test fun hubShare() = shoot("hub-share", Destination.HubShare)
    @Test fun cloudSettings() = shoot("cloud-settings", Destination.CloudSettings)
    @Test fun files() = shoot("files", Destination.Files)
    @Test fun filesApps() = shoot("files-apps", Destination.FilesApps)
    @Test fun filesSettings() = shoot("files-settings", Destination.FilesSettings)

    private fun shoot(name: String, destination: Destination) {
        compose.setContent { PrismApp(GrabStore.get(compose.activity), Incoming(), {}, destination) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        // Draw the window into a software bitmap; captureToImage() waits for a hardware frame Robolectric never makes.
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
