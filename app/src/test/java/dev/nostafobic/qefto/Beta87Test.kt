package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.GlassToastHost
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.ToastState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * beta87 (owner's recording: Day at the top turned QEFTO to the day theme but the Indigo icon stayed; "while switching to
 * light mode pop up a confirmation. And in the system default mode, it'll ask to change the app icon automatically or
 * not"). Pictures: app/build/screenshots/beta87-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta87Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity
    private val toast = ToastState()
    private var shown by mutableStateOf("indigo")

    @Before fun start() {
        AppIcons.setFollowing(context, false)
        AppIcons.question = null
        AppIcons.apply(context, "indigo")
    }

    @After fun reset() {
        AppIcons.setFollowing(context, false)
        AppIcons.question = null
        AppIcons.apply(context, AppIcons.DEFAULT)
    }

    /** The app's root as far as the icon goes: Linen by day, Indigo by night, [shown] on screen now. */
    private fun app(withSettings: Boolean = false) = compose.setContent {
        QeftoTheme(look = QeftoLooks.of(shown)) {
            CompositionLocalProvider(LocalToast provides toast) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(16.dp)) {
                    if (withSettings) AppIconSettings()
                    AppIconPrompts(shown, "linen", "indigo")
                    GlassToastHost(toast)
                }
            }
        }
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun tap(text: String) = compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)

    private fun shot(name: String) {
        compose.waitForIdle()
        val root = context.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle {
            val canvas = Canvas(bitmap)
            root.draw(canvas)
            val global = Class.forName("android.view.WindowManagerGlobal")
            @Suppress("UNCHECKED_CAST")
            val views = global.getDeclaredField("mViews").apply { isAccessible = true }.get(global.getMethod("getInstance").invoke(null)) as List<View>
            views.filter { it !== root && it.isShown && it.width > 0 }.forEach { view ->
                canvas.drawColor(android.graphics.Color.argb(90, 0, 0, 0))
                canvas.save(); canvas.translate((root.width - view.width) / 2f, (root.height - view.height) / 2f); view.draw(canvas); canvas.restore()
            }
        }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun tappingDayAsksForTheDayIcon() {
        app()
        // Day: QEFTO turns Linen; the icon is still Indigo, so it asks.
        shown = "linen"
        AppIcons.themeChosen(context, "light", "linen", "indigo")
        compose.waitUntil(5_000) { shows("Use the Linen icon too?") }
        assertTrue(shows("Do this every time"))
        shot("beta87-day-asks")
        tap("Keep current")
        compose.waitForIdle()
        assertEquals("kept", "indigo", AppIcons.current(context))
        assertFalse(AppIcons.following)
        // Asked again on the next tap; this time yes.
        AppIcons.themeChosen(context, "light", "linen", "indigo")
        compose.waitUntil(5_000) { shows("Use the Linen icon too?") }
        tap("Change icon")
        compose.waitForIdle()
        assertEquals("linen", AppIcons.current(context))
        assertFalse("once, not every time", AppIcons.following)
        // Already matching: no question.
        AppIcons.themeChosen(context, "light", "linen", "indigo")
        assertNull(AppIcons.question)
    }

    @Test fun doThisEveryTimeMakesItFollowWithoutAsking() {
        app()
        shown = "linen"
        AppIcons.themeChosen(context, "light", "linen", "indigo")
        compose.waitUntil(5_000) { shows("Use the Linen icon too?") }
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)).performSemanticsAction(SemanticsActions.OnClick)
        tap("Change icon")
        compose.waitForIdle()
        assertTrue(AppIcons.following)
        assertEquals("linen", AppIcons.current(context))
        // Night: no question, the icon follows by itself.
        shown = "indigo"
        AppIcons.themeChosen(context, "dark", "linen", "indigo")
        compose.waitForIdle()
        assertNull(AppIcons.question)
        assertEquals("indigo", AppIcons.current(context))
        assertEquals("App icon now matches Indigo.", toast.current?.text)
    }

    @Test fun choosingAutoAsksOnceWhetherToFollow() {
        app()
        AppIcons.themeChosen(context, "system", "linen", "indigo")
        compose.waitUntil(5_000) { shows("Change the app icon with day and night?") }
        shot("beta87-auto-asks")
        tap("Not now")
        compose.waitForIdle()
        assertFalse(AppIcons.following)
        assertEquals("indigo", AppIcons.current(context))
        // The phone turns light while QEFTO shows Linen: nothing changes by itself.
        shown = "linen"
        compose.waitForIdle()
        assertEquals("indigo", AppIcons.current(context))
        // Auto again, and yes: the icon follows from now on, at once to the theme on screen.
        AppIcons.themeChosen(context, "system", "linen", "indigo")
        compose.waitUntil(5_000) { shows("Change the app icon with day and night?") }
        tap("Yes, follow")
        compose.waitForIdle()
        assertTrue(AppIcons.following)
        assertEquals("linen", AppIcons.current(context))
        // The phone goes dark (QEFTO opened again, or open): Indigo's icon.
        shown = "indigo"
        compose.waitForIdle()
        assertEquals("indigo", AppIcons.current(context))
        // Remembered: a fresh start of QEFTO still follows.
        assertTrue(context.getSharedPreferences("qefto.icons", 0).getBoolean("follow", false))
    }

    @Test fun anIconPickedByHandStopsFollowing() {
        AppIcons.setFollowing(context, true)
        app(withSettings = true)
        compose.waitForIdle()
        assertTrue(shows("Change with day and night"))
        shot("beta87-settings")
        // Pick Cognac's icon by hand: following would change it straight back, so it stops. (rc16: the row opens to every icon first.)
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Show all 16 icons"))).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Cognac icon"))).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { shows("Use the Cognac icon too?") }
        tap("Change icon")
        compose.waitForIdle()
        assertFalse(AppIcons.following)
        assertEquals("cognac", AppIcons.current(context))
    }
}
