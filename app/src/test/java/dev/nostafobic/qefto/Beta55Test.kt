package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.ButtonRow
import dev.nostafobic.qefto.design.CopyButton
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SectionTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * beta55 (owner): files sent to this phone are put to the user in a pop-up and wait for a yes ([IncomingFiles]), offers
 * carry no code, and rows of buttons share their width ([ButtonRow]). Pictures: app/build/screenshots/beta55-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta55Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()

    @Test fun requestsAreGroupedBySender() {
        val access = HubAccess()
        val library = HubLibrary(temp.newFolder(), access)
        val laptop = access.session(access.pair("Laptop", access.issue("pair").code, "a"))
        val tablet = access.session(access.pair("Tablet", access.issue("pair").code, "b"))
        library.offer(laptop, "host", "a.mp4", "video/mp4", 10, "", null)
        library.offer(tablet, "host", "b.pdf", "application/pdf", 5, "", null)
        library.offer(laptop, "host", "c.mp4", "video/mp4", 30, "", null)
        // An offer to someone else isn't this phone's to answer.
        library.offer(laptop, tablet.id, "d.txt", "text/plain", 1, "", null)
        val requests = incomingRequests(library.waitingFor("host").map { Sharing.incomingRow(it.row(), host = true) })
        assertEquals(listOf("Laptop", "Tablet"), requests.map { it.fromName })
        assertEquals(listOf("a.mp4", "c.mp4"), requests[0].files.map { it.name })
        assertEquals(40L, requests[0].bytes)
        access.close()
    }

    @Test fun thePopUpAsks() {
        val access = HubAccess()
        val library = HubLibrary(temp.newFolder(), access)
        val phone = access.session(access.pair("Android device", access.issue("pair").code, "a"))
        library.offer(phone, "host", "QEFTO-2.0.0-beta53-263-arm64-v8a-optimized.apk", "application/vnd.android.package-archive", 80_602_825, "", null)
        library.offer(phone, "host", "Screenrecorder-2026-12-05-16-54-07-434.mp4", "video/mp4", 3_355_443, "", null)
        val request = incomingRequests(library.waitingFor("host").map { Sharing.incomingRow(it.row(), host = true) }).single()
        var accepted = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(dark = true) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(QeftoSpace.l)) {
                    GlassPanel { SectionTitle("Receive 2 files?"); IncomingRequestContent(request, accept = { accepted++ }, decline = {}) }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_200)
        compose.onNodeWithText("Accept").performClick()
        compose.mainClock.advanceTimeBy(300)
        assertEquals(1, accepted)
        shoot("beta55-incoming")
        access.close()
    }

    @Test fun buttonRowsShareTheWidth() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(dark = true) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).verticalScroll(rememberScrollState()).padding(QeftoSpace.l),
                    verticalArrangement = Arrangement.spacedBy(QeftoSpace.l)) {
                    GlassPanel {
                        SectionTitle("QEFTO broadcast")
                        ButtonRow {
                            GlassButton("QR", {}, Modifier.weight(1f), icon = R.drawable.ic_scan)
                            CopyButton("x", Modifier.weight(1f), label = "Copy")
                            GlassButton("Share", {}, Modifier.weight(1f), icon = R.drawable.ic_link)
                        }
                        ButtonRow {
                            GlassButton("Add videos", {}, Modifier.weight(1f), icon = R.drawable.ic_play)
                            GlassButton("Add folder", {}, Modifier.weight(1f), icon = R.drawable.ic_folder)
                        }
                        ButtonRow {
                            GlassButton("Viewer code", {}, Modifier.weight(1f), icon = R.drawable.ic_shield, kind = ButtonKind.Primary)
                            GlassButton("Stop", {}, Modifier.weight(1f), icon = R.drawable.ic_stop, kind = ButtonKind.Danger)
                        }
                    }
                    GlassPanel {
                        SectionTitle("Not on Wi-Fi")
                        ButtonRow {
                            GlassButton("Wi-Fi", {}, Modifier.weight(1f), icon = R.drawable.ic_wifi)
                            GlassButton("Hotspot", {}, Modifier.weight(1f), icon = R.drawable.ic_hotspot)
                            GlassButton("Remote", {}, Modifier.weight(1f), icon = R.drawable.ic_link, kind = ButtonKind.Quiet)
                        }
                    }
                    GlassPanel {
                        SectionTitle("Watch party")
                        ButtonRow {
                            GlassButton("−10", {}, Modifier.weight(1f), kind = ButtonKind.Quiet)
                            GlassButton("Play", {}, Modifier.weight(1.4f), icon = R.drawable.ic_play, kind = ButtonKind.Primary)
                            GlassButton("+10", {}, Modifier.weight(1f), kind = ButtonKind.Quiet)
                            GlassButton("End", {}, Modifier.weight(1f), kind = ButtonKind.Danger)
                        }
                    }
                    GlassPanel {
                        SectionTitle("Beta log")
                        ButtonRow {
                            GlassButton("Preparing…", {}, Modifier.weight(1.4f), icon = R.drawable.ic_share)
                            GlassButton("Copy", {}, Modifier.weight(1f), kind = ButtonKind.Quiet)
                            GlassButton("Clear", {}, Modifier.weight(1f), kind = ButtonKind.Quiet)
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_200)
        compose.onNodeWithText("Hotspot").assertExists()
        shoot("beta55-button-rows")
    }

    private fun shoot(name: String) {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(File(folder, "$name.png").length() > 0)
    }
}
