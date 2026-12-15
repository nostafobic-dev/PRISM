package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import dev.nostafobic.prism.cloud.CloudLink
import dev.nostafobic.prism.cloud.CloudPhase
import dev.nostafobic.prism.cloud.CloudProblem
import dev.nostafobic.prism.cloud.CloudProfile
import dev.nostafobic.prism.cloud.cloudProblem
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** beta28: a session ended from Telegram, the red mark on the account photo, and the phone check at launch. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta28Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val ready = CloudPhase.Ready("me")

    @Test fun anEndedSessionWinsOverEverything() {
        assertEquals(CloudProblem.SignedOut, cloudProblem(CloudPhase.SignedOut("x"), signedIn = true, ended = true, online = false, link = CloudLink.Stuck))
        // Still "Signed out" while the user is already on the phone step again.
        assertEquals(CloudProblem.SignedOut, cloudProblem(CloudPhase.Phone(), signedIn = true, ended = true, online = true, link = CloudLink.Fine))
    }

    @Test fun communicationProblemsOnlyShowForASignedInAccount() {
        assertNull(cloudProblem(CloudPhase.Off, signedIn = false, ended = false, online = false, link = CloudLink.NoNetwork))
        assertNull(cloudProblem(CloudPhase.Failed("Premium"), signedIn = false, ended = false, online = true, link = CloudLink.Fine))
        assertEquals(CloudProblem.Offline, cloudProblem(ready, signedIn = true, ended = false, online = false, link = CloudLink.Fine))
        assertEquals(CloudProblem.Offline, cloudProblem(ready, signedIn = true, ended = false, online = true, link = CloudLink.NoNetwork))
        assertEquals(CloudProblem.NoConnection, cloudProblem(ready, signedIn = true, ended = false, online = true, link = CloudLink.Stuck))
        assertEquals(CloudProblem.Error, cloudProblem(CloudPhase.Failed("x"), signedIn = true, ended = false, online = true, link = CloudLink.Fine))
        assertNull(cloudProblem(ready, signedIn = true, ended = false, online = true, link = CloudLink.Fine))
    }

    @Test fun reasonsAreOneOrTwoWords() {
        CloudProblem.entries.forEach { assertTrue(it.label, it.label.split(' ').size in 1..2) }
    }

    @Test fun signedOutStepLogsInAfterFifteenSeconds() {
        var loggedIn = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(dark = false) {
                Column(Modifier.padding(PrismSpace.l)) { SignedOutStep("Your Telegram session on this phone was ended, from another device or by Telegram.") { loggedIn++ } }
            }
        }
        compose.mainClock.advanceTimeBy(5_500)
        compose.onNodeWithText("Log in").assertExists()
        compose.onNodeWithText("10").assertExists()
        capture("signed-out-step")
        assertEquals(0, loggedIn)
        compose.mainClock.advanceTimeBy(SIGNED_OUT_WAIT_S * 1000L)
        compose.waitForIdle()
        assertEquals(1, loggedIn)
    }

    @Test fun signedOutStepDark() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(dark = true) {
                Column(Modifier.fillMaxWidth().background(PrismColors.Background).padding(PrismSpace.l)) {
                    SignedOutStep("Your Telegram session on this phone was ended, from another device or by Telegram.") {}
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_200)
        capture("signed-out-step-dark")
    }

    @Test fun accountButtonsShowTheRedMarkAndTheReason() = accountButtons(dark = false)
    @Test fun accountButtonsShowTheRedMarkAndTheReasonDark() = accountButtons(dark = true)

    private fun accountButtons(dark: Boolean) {
        val profile = CloudProfile("Ada Lovelace", "ada")
        compose.setContent {
            PrismTheme(dark = dark) {
                Column(Modifier.fillMaxWidth().background(PrismColors.Background).padding(PrismSpace.l), verticalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                        ProfileButton(profile, null) {}
                        YouButton(profile, null) {}
                    }
                    CloudProblem.entries.forEach { problem ->
                        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                            ProfileButton(profile, problem) {}
                            YouButton(profile, problem) {}
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(900)
        CloudProblem.entries.forEach { compose.onNodeWithText(it.label).assertExists() }
        compose.onNodeWithText("ada").assertExists()
        capture(if (dark) "account-problems-dark" else "account-problems")
    }

    @Test fun noMarkWithoutAnAccount() {
        compose.setContent { PrismTheme(dark = false) { ProfileButton(null, CloudProblem.Offline) {} } }
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("Sign in").assertExists()
        compose.onNodeWithContentDescription("Offline").assertDoesNotExist()
    }

    @Test fun systemCheckLineHoldsOnlyStatesAndSizes() {
        val report = SystemCheck.Report(online = true, network = "Wi-Fi", validated = true, freeBytes = 300L shl 20, totalBytes = 64L shl 30,
            batterySaver = true, dataSaver = false, backgroundRestricted = false)
        assertTrue(report.lowStorage)
        val line = report.line()
        assertTrue(line, line.startsWith("online · Wi-Fi · storage 300 MB free of 64.0 GB (low) · battery saver on · data saver off"))
        val offline = report.copy(online = false, freeBytes = 10L shl 30)
        assertFalse(offline.lowStorage)
        assertTrue(offline.line(), offline.line().startsWith("offline · storage 10.0 GB free"))
        // Reading the phone itself works on any Android this runs on.
        SystemCheck.read(compose.activity).line()
    }

    /** beta32: a song's cloud address names its space and id, and ends in its file name for the player. */
    @Test fun cloudSongAddresses() {
        val node = dev.nostafobic.prism.cloud.CloudNode(id = "abc123", parent = "", name = "My song (live).wav", folder = false, encrypted = true)
        val uri = dev.nostafobic.prism.cloud.CloudStreams.uri(dev.nostafobic.prism.cloud.CloudSpace.Safe, node, dev.nostafobic.prism.cloud.CloudAccounts.FIRST)
        assertEquals("prism-cloud", uri.scheme)
        assertEquals(dev.nostafobic.prism.cloud.CloudSpace.Safe to "abc123", dev.nostafobic.prism.cloud.CloudStreams.parse(uri))
        assertTrue(uri.lastPathSegment!!.endsWith(".wav"))
        assertNull(dev.nostafobic.prism.cloud.CloudStreams.parse(android.net.Uri.parse("file:///sdcard/a.mp3")))
        assertNull(dev.nostafobic.prism.cloud.CloudStreams.parse(android.net.Uri.parse("prism-cloud://elsewhere/abc")))
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
