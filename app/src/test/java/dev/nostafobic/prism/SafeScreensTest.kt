package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.nostafobic.prism.cloud.Cloud
import dev.nostafobic.prism.cloud.SafePhase
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.prismField
import dev.nostafobic.prism.ui.shell.PrismPage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The Safe's setup, lock and recovery screens (N-33), for layout checks (app/build/screenshots/safe-*.png). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class SafeScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun setup() = shoot("safe-setup", SafePhase.NotSetUp)
    @Test fun locked() = shoot("safe-locked", SafePhase.Locked("That passphrase doesn't open the Safe."))
    @Test fun recovery() = shoot("safe-recovery", SafePhase.Recovery("K7QM-3FDA-9XWE-2BNR-H4TC-8PZV-6MJS-1QAD"))

    /** Telegram sign-in's phone step with the country button, and the country list (beta21). */
    @Test fun phoneStep() {
        compose.setContent { PrismTheme { Box(Modifier.fillMaxSize().prismField(true)) { PrismPage { PhoneStep(Cloud.get(compose.activity), "") } } } }
        capture("sign-in-phone")
        compose.onNodeWithContentDescription("Country:", substring = true).performClick()
        capture("sign-in-countries")
    }

    /** beta29: the Telegram password step shows its hint on its own green line. */
    @Test fun passwordStep() = password("sign-in-password", dark = false)
    @Test fun passwordStepDark() = password("sign-in-password-dark", dark = true)

    private fun password(name: String, dark: Boolean) {
        compose.setContent {
            PrismTheme(dark = dark) {
                Box(Modifier.fillMaxSize().prismField(true)) {
                    PrismPage { PasswordStep(Cloud.get(compose.activity), dev.nostafobic.prism.cloud.CloudPhase.Password("MyNameMyName!")) }
                }
            }
        }
        compose.onNodeWithText("Hint:").assertExists()
        compose.onNodeWithText("MyNameMyName!").assertExists()
        capture(name)
    }

    /** The Cloud home's hero and Safe cards (beta08), light and dark. */
    @Test fun cloudHome() = home("cloud-home", dark = false)
    @Test fun cloudHomeDark() = home("cloud-home-dark", dark = true)

    private fun home(name: String, dark: Boolean) {
        compose.setContent {
            PrismTheme(dark = dark) {
                Box(Modifier.fillMaxSize().prismField(true)) {
                    PrismPage {
                        dev.nostafobic.prism.ui.shell.LargeTitle("Cloud", "ISeeBlueZz")
                        HeroCard(128, 6, "2.4 GB", {}, {}, {})
                        SafeCard {}
                        CloudPlaces(7, 170, emptyList()) {}
                        dev.nostafobic.prism.design.EmptyState(R.drawable.ic_cloud, "This folder is empty", "Tap Upload to add files, or New folder to organise them.")
                    }
                }
            }
        }
        capture(name)
    }

    private fun shoot(name: String, phase: SafePhase) {
        compose.setContent {
            PrismTheme {
                Box(Modifier.fillMaxSize().prismField(true)) {
                    PrismPage { SafeGate(Cloud.get(compose.activity), phase) }
                }
            }
        }
        capture(name)
    }

    private fun capture(name: String) {
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
