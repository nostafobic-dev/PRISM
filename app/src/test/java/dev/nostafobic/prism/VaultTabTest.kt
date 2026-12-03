package dev.nostafobic.prism

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import dev.nostafobic.prism.design.PrismTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Vault is its own tab now; Queue's "Create vault" hands it the finished video as the carrier. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class VaultTabTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun carrierFromQueueOpensCreateWithThatVideoSelected() {
        var used = false
        compose.setContent {
            val store = GrabStore.get(compose.activity)
            PrismTheme { VaultScreen(store, store.settings.value, Uri.parse("file:///sdcard/Movies/clip.mp4"), { used = true }) }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Choose a carrier video and what to protect.").assertExists()
        compose.onNodeWithText("clip.mp4").assertExists()
        assertTrue("The carrier is consumed so it is not reused", used)
    }

    @Test fun withoutCarrierVaultOpensOnItsHome() {
        compose.setContent {
            val store = GrabStore.get(compose.activity)
            PrismTheme { VaultScreen(store, store.settings.value, null, {}) }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Hide encrypted files inside a video and restore them with a passphrase.").assertExists()
        compose.onNodeWithText("Choose a carrier video and what to protect.").assertDoesNotExist()
    }
}
