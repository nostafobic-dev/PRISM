package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.SafePhase
import dev.nostafobic.qefto.cloud.wrongSafeSecret
import dev.nostafobic.qefto.design.FrostedField
import dev.nostafobic.qefto.design.LocalFrostedField
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SurfaceKind
import dev.nostafobic.qefto.design.Textures
import dev.nostafobic.qefto.design.buttonFill
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.qeftoBackdrop
import dev.nostafobic.qefto.design.qeftoField
import dev.nostafobic.qefto.ui.shell.QeftoPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * rc28, the owner's last checks before stable: the privacy policy is a full page the tour ends straight into (the home
 * showed for a moment before its pop-up, and the pop-up could be dragged away, leaving QEFTO stuck under its empty
 * window); a wrong Safe PIN stays on the PIN pad and is called a wrong PIN; the button tiles show the page's texture
 * through them in every theme, as Dark does. Pictures: app/build/screenshots/rc28-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc28Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity
    private val density get() = context.resources.displayMetrics.density

    private fun shoot(name: String? = null): Bitmap {
        compose.waitForIdle()
        val window = context.window
        val root = window.decorView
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

    /**
     * The privacy page is part of the app's own window (no pop-up window to drag or tap away), covers the whole
     * screen, stays after a swipe down, and Back goes from the full policy to the short version, then closes QEFTO.
     */
    @Test fun thePrivacyPageCantBeSkipped() {
        var agreed = 0; var declined = 0; var gone = 0
        val leaving = mutableStateOf(false)
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("dark")) {
                PrivacyAgreement(onAgree = { agreed++; leaving.value = true }, onDecline = { declined++ }, leaving = leaving.value, onGone = { gone++ })
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals("no pop-up window", 0, compose.onAllNodes(isDialog()).fetchSemanticsNodes().size)
        shoot("rc28-privacy-page")
        compose.onNodeWithText("Before you start").performTouchInput { swipeDown() }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Agree and continue").assertExists()
        compose.onNodeWithText("Before you start").assertExists()
        // Back: the full policy returns to the short version; on the short version it's Close QEFTO.
        compose.onNodeWithText("Read the full policy").performClick()
        compose.onNodeWithText("Privacy policy").assertExists()
        shoot("rc28-privacy-full")
        compose.runOnIdle { context.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Before you start").assertExists()
        assertEquals(0, declined)
        compose.runOnIdle { context.onBackPressedDispatcher.onBackPressed() }
        compose.runOnIdle { assertEquals("Back on the short version closes QEFTO", 1, declined) }
        // Agree: once, then the page fades out and says it's gone.
        compose.onNodeWithText("Agree and continue").performClick()
        compose.onNodeWithText("Agree and continue").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.runOnIdle { assertEquals(1, agreed); assertEquals(1, gone) }
    }

    /**
     * Before the policy is agreed to, quick download from the share sheet does nothing itself (it looked the link up at
     * once): QEFTO opens on its privacy page, carrying the link, which is offered after Agree.
     */
    @Test fun theShareSheetWaitsForTheAgreement() {
        val app = RuntimeEnvironment.getApplication()
        app.getSharedPreferences("qefto.privacy", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        val link = "https://www.youtube.com/watch?v=abc123"
        val shared = android.content.Intent(app, ShareActivity::class.java).setAction(android.content.Intent.ACTION_SEND)
            .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, link)
        androidx.test.core.app.ActivityScenario.launch<ShareActivity>(shared).use { scenario ->
            assertEquals(androidx.lifecycle.Lifecycle.State.DESTROYED, scenario.state)
        }
        val next = shadowOf(app).nextStartedActivity
        assertEquals(QeftoActivity::class.java.name, next.component?.className)
        assertEquals(android.content.Intent.ACTION_SEND, next.action)
        assertEquals(normalizedLink(link), next.getStringExtra(android.content.Intent.EXTRA_TEXT))
        // Once agreed to, the share sheet works as before.
        PrivacyPolicy.accept(app)
        assertFalse(PrivacyPolicy.askFirst(compose.activity))
    }

    /** The app isn't drawn until the policy is agreed to, and the page sits under the opening, over the app. */
    @Test fun theAppWaitsForTheAgreement() {
        val source = (File("src/main/java/dev/nostafobic/qefto/QeftoActivity.kt").takeIf { it.isFile }
            ?: File("app/src/main/java/dev/nostafobic/qefto/QeftoActivity.kt")).readText()
        assertTrue(source.contains("if (agreed && (!introActive || prepared)) QeftoApp("))
        val app = source.indexOf("QeftoApp(store")
        val privacy = source.indexOf("PrivacyAgreement(")
        val intro = source.indexOf("QeftoIntro(shownLook")
        assertTrue("the page over the app, under the opening", app in 0 until privacy && privacy < intro)
        assertFalse("no pop-up for it any more", source.contains("GlassDialog"))
    }

    /**
     * The owner's recording: a wrong PIN went through "Unlocking…" and came back on the password, saying "That
     * password doesn't open the Safe." The pad stays, and says PIN.
     */
    @Test fun aWrongPinStaysOnThePinPad() {
        val phase = mutableStateOf<SafePhase>(SafePhase.Locked())
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("dark")) {
                Box(Modifier.fillMaxSize().qeftoField(true)) { QeftoPage { SafeGate(Cloud.get(compose.activity), phase.value) } }
            }
        }
        // This phone hasn't opened the Safe with a PIN yet, so it shows the keyboard first; the owner picks the pad.
        compose.onNodeWithText("Enter the Safe's password").assertExists()
        compose.onNodeWithText("Use PIN instead").performClick()
        compose.onNodeWithText("Enter the Safe's PIN").assertExists()
        // "Unlocking…" takes the locked page away (its spinner never rests, so the clock is held while it shows).
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { phase.value = SafePhase.Working("Unlocking"); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }
        shadowOf(Looper.getMainLooper()).idle()
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("Unlocking", substring = true, useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Enter the Safe's PIN").assertDoesNotExist()
        compose.runOnUiThread { phase.value = SafePhase.Locked(wrongSafeSecret(pin = true)); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }
        shadowOf(Looper.getMainLooper()).idle()
        compose.mainClock.advanceTimeBy(600)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Enter the Safe's PIN").assertExists()
        compose.onNodeWithText("That PIN doesn't open the Safe.").assertExists()
        shoot("rc28-safe-wrong-pin")
        assertEquals("That password doesn't open the Safe.", wrongSafeSecret(pin = false))
    }

    /** How much the picture changes from one pixel to the next inside (left, top, right, bottom) in dp: the weave. */
    private fun grain(b: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Double {
        var sum = 0.0; var n = 0
        fun lum(c: Int) = ((c shr 16) and 255) * 0.299 + ((c shr 8) and 255) * 0.587 + (c and 255) * 0.114
        for (y in (top * density).toInt() until (bottom * density).toInt() step 2)
            for (x in (left * density).toInt() until (right * density).toInt() - 1) { sum += abs(lum(b.getPixel(x + 1, y)) - lum(b.getPixel(x, y))); n++ }
        return sum / n
    }

    /**
     * The owner's two pictures: Dark's kind tiles show the weave, Tide's frosted it away. A button tile now shows it in
     * every kind of theme as Dark's did (quieter than the page), while a glass theme's other cards stay frosted as rc21
     * made them. 2.1.0 part 2 (N3): the night themes have no texture, so the day themes are measured against Light.
     */
    @Test fun buttonTilesShowTheTextureLikeLight() {
        val look = mutableStateOf("light")
        compose.setContent {
            key(look.value) {
                val field = remember { FrostedField() }
                QeftoTheme(look = QeftoLooks.of(look.value)) {
                    Box(Modifier.fillMaxSize().qeftoBackdrop(field)) {
                        CompositionLocalProvider(LocalFrostedField provides field) {
                            Column(Modifier.padding(top = 160.dp, start = 24.dp, end = 24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                                Box(Modifier.fillMaxWidth().height(160.dp).glass(RoundedCornerShape(QeftoRadius.tile), button = true))
                                Box(Modifier.fillMaxWidth().height(160.dp).glass(RoundedCornerShape(QeftoRadius.tile)))
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    KindTile("Photos", "343 · 334 MB", R.drawable.ic_photo, Modifier.fillMaxWidth()) {}
                                    KindTile("Documents", "82 · 12 GB", R.drawable.ic_doc, Modifier.fillMaxWidth()) {}
                                }
                            }
                        }
                    }
                }
            }
        }
        val share = mutableMapOf<String, Double>()
        for (theme in listOf("light", "matcha", "linen", "murano", "zest")) {
            Textures.load(context.applicationContext, theme)
            compose.runOnIdle { look.value = theme }
            compose.mainClock.advanceTimeBy(2_000)
            val picture = shoot("rc28-buttons-$theme")
            val page = grain(picture, 40, 20, 370, 140)
            val button = grain(picture, 50, 180, 360, 300)
            val card = grain(picture, 50, 364, 360, 484)
            share[theme] = button / page
            println("rc28 weave $theme: page ${"%.2f".format(page)}, button ${"%.2f".format(button)}, card ${"%.2f".format(card)}")
            assertTrue("$theme: the weave shows through a button tile (${button / page} of the page's)", button > 0.15 * page)
            assertTrue("$theme: …quieter than on the page", button < 0.6 * page)
            if (QeftoLooks.of(theme).surface == SurfaceKind.Glass)
                assertTrue("$theme: its other cards stay frosted ($card < $button)", card < button)
        }
        val light = share.getValue("light")
        share.forEach { (theme, s) -> assertEquals("$theme's button shows as much of its weave as Light's", light, s, 0.15) }
    }

    private fun contrast(a: Color, b: Color): Double {
        val x = a.luminance().toDouble(); val y = b.luminance().toDouble()
        return (max(x, y) + 0.05) / (min(x, y) + 0.05)
    }

    private fun over(top: Color, alpha: Float, under: Color) = Color(
        top.red * alpha + under.red * (1 - alpha), top.green * alpha + under.green * (1 - alpha), top.blue * alpha + under.blue * (1 - alpha))

    /** The page's darkest and lightest colours under the texture, from the real overlay tile (as Rc27Test). */
    private fun extremes(key: String, page: Color): Pair<Color, Color> {
        val overlay = Textures.overlayBitmap(RuntimeEnvironment.getApplication(), key)!!
        val pixels = IntArray(overlay.width * overlay.height).also { overlay.getPixels(it, 0, overlay.width, 0, 0, overlay.width, overlay.height) }
        var shade = 0; var light = 0
        pixels.forEach { p ->
            val a = p ushr 24
            if ((p and 0xFFFFFF) == 0) shade = max(shade, a) else light = max(light, a)
        }
        return over(Color.Black, shade / 255f, page) to over(Color.White, light / 255f, page)
    }

    /** Every theme's words read on its see-through button tiles, where the texture is darkest and lightest (as Rc27Test). */
    @Test fun wordsReadOnButtonTilesInEveryTheme() {
        var checked = 0
        Textures.all.keys.forEach { key ->
            val p = QeftoLooks.of(key).palette
            // The night sets' button tiles were their light cards' colour, solid (N-339); since the calmer night (N-361)
            // every night theme's tiles are solid steps of the page, Dark's too: nothing shows through them.
            if (p.dark) return@forEach
            val (darkest, lightest) = extremes(key, p.background)
            val mutedNeed = if (contrast(p.muted, p.surface) >= 4.5) 4.5 else 3.0
            listOf(darkest, lightest).forEach { page ->
                val tile = over(p.surface, buttonFill(p, key), page)
                assertTrue("$key ink on button tiles ${contrast(p.ink, tile)}", contrast(p.ink, tile) >= 4.5)
                assertTrue("$key secondary on button tiles ${contrast(p.secondary, tile)}", contrast(p.secondary, tile) >= 4.5)
                assertTrue("$key muted on button tiles ${contrast(p.muted, tile)} (needs $mutedNeed)", contrast(p.muted, tile) >= mutedNeed)
            }
            checked++
        }
        // 2.1.0 part 2 (N3): the day themes (six since Crema and Gallery went, N-338); Dark again since the rc5 list
        // (Q3, N-345); the five night sets' tiles are solid.
        assertEquals(Textures.all.count { !QeftoLooks.of(it.key).dark }, checked)
        assertEquals(6, checked)
    }
}
