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
 * Renders the main screens on an Android 11 (API 30) runtime, the minimum PRISM supports. A call to a
 * newer platform API without a version check fails here with NoSuchMethodError or NoClassDefFoundError.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w393dp-h851dp-xxhdpi")
class Android11ScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun download() = render("api30-download", Destination.Download)
    @Test fun hub() = render("api30-hub", Destination.Hub)
    @Test fun nearbyGate() = render("api30-nearby", Destination.Hub, HubPage.Nearby)
    @Test fun library() = render("api30-library", Destination.Library)
    @Test fun settings() = render("api30-settings", Destination.Settings)
    @Test fun cloud() = render("api30-cloud", Destination.Cloud)
    @Test fun queue() = render("api30-queue", Destination.Queue)

    private fun render(name: String, destination: Destination, hub: HubPage = HubPage.Home) {
        compose.setContent { PrismApp(GrabStore.get(compose.activity), Incoming(), {}, destination, hub) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
