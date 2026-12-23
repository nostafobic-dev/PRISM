package dev.nostafobic.qefto

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * 2.1.0 (373), the owner's point 1: Keep Qefto connected speaks for every phone maker, opens the list of apps that may
 * start on their own and never App info in its place, and says what the phone reveals about its switches. Pictures:
 * app/build/screenshots/373-guide-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Final373GuideTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = RuntimeEnvironment.getApplication()
    private fun autostart(maker: PhoneMaker) = BackgroundSteps.of(maker, context).first { it.key == "autostart" }

    @Test fun moreMakersAreKnown() {
        assertEquals(PhoneMaker.Meizu, PhoneMaker.of("Meizu", "meizu"))
        listOf("ZTE" to "ZTE", "nubia" to "nubia", "nubia" to "REDMAGIC").forEach { (m, b) -> assertEquals(PhoneMaker.Zte, PhoneMaker.of(m, b)) }
        assertEquals(PhoneMaker.Lenovo, PhoneMaker.of("LENOVO", "Lenovo"))
        assertEquals(PhoneMaker.Xiaomi, PhoneMaker.of("blackshark", "blackshark"))
        assertEquals("a Motorola is close to plain Android", PhoneMaker.Other, PhoneMaker.of("motorola", "motorola"))
    }

    @Test fun autostartNeverLandsInAppInfo() {
        PhoneMaker.entries.flatMap { BackgroundSteps.of(it, context) }.filter { it.list != null }.also { assertEquals("every maker but Samsung and plain Android", 12, it.size) }.forEach { step ->
            assertTrue(step.screens.none { it.action == Settings.ACTION_APPLICATION_DETAILS_SETTINGS })
            assertTrue(step.apps.isNotEmpty())
        }
        // Every app that's searched is named in the manifest, or Android wouldn't show it to Qefto.
        val manifest = File("src/main/AndroidManifest.xml").readText()
        PhoneMaker.entries.flatMap { BackgroundSteps.of(it, context) }.flatMap { it.apps }.forEach { assertTrue(it, "<package android:name=\"$it\" />" in manifest) }
    }

    @Test fun aRenamedListIsFoundOnThePhone() {
        val app = "com.miui.securitycenter"
        fun screen(name: String, open: Boolean = true, guarded: String? = null) = ActivityInfo().apply {
            this.name = name; packageName = app; exported = open; enabled = true; permission = guarded; applicationInfo = ApplicationInfo().apply { packageName = app; enabled = true }
        }
        shadowOf(context).checkActivities(true)
        val step = autostart(PhoneMaker.Xiaomi)
        assertFalse("no such app: nothing opens", BackgroundSteps.open(context, step))
        assertNull(shadowOf(context).nextStartedActivity)

        shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = app
            applicationInfo = ApplicationInfo().apply { packageName = app; enabled = true }
            activities = arrayOf(screen("com.miui.securitycenter.Main"), screen("com.miui.next.AutoStartList", open = false),
                screen("com.miui.next.AutoStartGuarded", guarded = "miui.permission.X"), screen("com.miui.next.AutoStartAppsActivity"), screen("com.miui.next.AutoStartAppsDetailActivity"))
        })
        assertTrue(BackgroundSteps.open(context, step))
        assertEquals(ComponentName(app, "com.miui.next.AutoStartAppsActivity"), shadowOf(context).nextStartedActivity.component)
    }

    @Test fun onlyScreensNamedAfterTheListAreTaken() {
        assertEquals("a.b.StartupAppListActivity", BackgroundSteps.listScreen(listOf("a.startup.Main", "a.b.StartupAppListActivity", "a.b.StartupAppDetailActivity")))
        assertEquals("x.SelfStartActivity", BackgroundSteps.listScreen(listOf("x.SelfStartActivity")))
        assertNull(BackgroundSteps.listScreen(listOf("com.autostart.app.MainActivity", "x.PowerSettings")))
    }

    @Test fun whatThePhoneSaysIsReadCarefully() {
        assertEquals(SwitchState.On, MakerSwitches.autostart(AppOpsManager.MODE_ALLOWED))
        assertEquals(SwitchState.Off, MakerSwitches.autostart(AppOpsManager.MODE_IGNORED))
        listOf(null, AppOpsManager.MODE_ERRORED, AppOpsManager.MODE_DEFAULT, 5).forEach { assertEquals(SwitchState.Unknown, MakerSwitches.autostart(it)) }

        val list = """[{"u":-100,"pkgs":["com.lbe.security.miui"]},{"u":0,"pkgs":["org.telegram.messenger","dev.nostafobic.qefto"]}]"""
        fun lock(text: String?, user: Int = 0, seen: Boolean = false) = MakerSwitches.lock(text, "dev.nostafobic.qefto", user, seen)
        assertEquals(SwitchState.On, lock(list))
        assertEquals("another user's lock isn't this one's", SwitchState.Unknown, lock(list, user = 10))
        // Not in the list: only a phone that has shown Qefto there before is believed.
        val without = """[{"u":0,"pkgs":["org.telegram.messenger"]}]"""
        assertEquals(SwitchState.Unknown, lock(without)); assertEquals(SwitchState.Off, lock(without, seen = true))
        listOf(null, "", "{}", "null", "[1,2]").forEach { assertEquals("$it", SwitchState.Unknown, lock(it)) }
        assertEquals(SwitchState.Unknown, lock(null, seen = true))
        assertTrue(MakerSwitches.read(PhoneMaker.Oppo, context).isEmpty())
    }

    @Test fun aXiaomiThatAnswers() = guide("373-guide-1-xiaomi", PhoneMaker.Xiaomi, done = setOf("autostart", "battery"),
        switches = mapOf("autostart" to SwitchState.Off, "recents" to SwitchState.On)) {
        assertTrue(shows("Many phone makers (Xiaomi, OPPO")); assertTrue(shows("This phone is from Xiaomi (HyperOS)"))
        assertEquals(1, count("Your phone says it's off.")); assertEquals(1, count("Your phone says it's on."))
        assertEquals("nothing to mark where the phone answers", 0, count("Already on"))
    }

    @Test fun anOppoWhoseListDidntOpen() = guide("373-guide-2-oppo", PhoneMaker.Oppo, dark = false, closed = setOf("autostart")) {
        assertTrue(shows("This phone is from OPPO (ColorOS)")); assertTrue(shows("search for Auto launch"))
        assertEquals(1, count("Open settings")); assertFalse(shows("Your phone says"))
    }

    private fun count(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().size
    private fun shows(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    private fun guide(name: String, maker: PhoneMaker, dark: Boolean = true, done: Set<String> = emptySet(), switches: Map<String, SwitchState> = emptyMap(),
        closed: Set<String> = emptySet(), check: () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(dark = dark) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).verticalScroll(rememberScrollState()).padding(QeftoSpace.l)) {
                    GuideSteps(maker, BackgroundSteps.of(maker, context), done, unrestricted = true, open = {}, markDone = {}, openBattery = {}, switches = switches, closed = closed)
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        check()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
