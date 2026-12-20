package dev.nostafobic.qefto

import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * beta85 (owner): an app icon for every theme, from its intro, offered when a theme is picked and in You › App icon,
 * changed only after a yes, with Restore default icon. Pictures: app/build/screenshots/beta85-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta85Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity

    @After fun reset() {
        AppIcons.apply(context, AppIcons.DEFAULT)
        GrabStore.get(context).setPreferences { it.copy(theme = "system", dayLook = "light", nightLook = "dark") }
    }

    private fun state(key: String) = context.packageManager.getComponentEnabledSetting(ComponentName(context, AppIcons.alias(key)))

    /** The window and any dialog over it, in one picture (decorView.draw leaves dialogs out). */
    private fun shot(name: String) {
        compose.mainClock.advanceTimeBy(800)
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

    @Test fun everyThemeHasALauncherIconAndOneIsOnAtATime() {
        assertEquals(12, AppIcons.keys.size)  // 2.1.0 (N-338): Crema and Gallery went; rc3 list part 7 (N-339): seven night themes for five
        assertEquals(QeftoLooks.all.map { it.key }.toSet(), AppIcons.keys.toSet())
        // Each icon is a launcher entry in the manifest (the default keeps the old .MainActivity name).
        for (key in AppIcons.keys) {
            val info = context.packageManager.getActivityInfo(ComponentName(context, AppIcons.alias(key)), PackageManager.MATCH_DISABLED_COMPONENTS)
            assertEquals("dev.nostafobic.qefto.QeftoActivity", info.targetActivity)
        }
        assertEquals("dev.nostafobic.qefto.MainActivity", AppIcons.alias("light"))
        assertEquals(AppIcons.DEFAULT, AppIcons.current(context))
        AppIcons.apply(context, "jade")
        assertEquals("jade", AppIcons.current(context))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, state("jade"))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, state("light"))
        AppIcons.keys.filter { it != "jade" && it != "light" }.forEach { assertEquals(it, PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, state(it)) }
        AppIcons.apply(context, "espresso")
        assertEquals("espresso", AppIcons.current(context))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, state("jade"))
        // Restore: exactly as installed.
        AppIcons.apply(context, AppIcons.DEFAULT)
        assertEquals(AppIcons.DEFAULT, AppIcons.current(context))
        AppIcons.keys.forEach { assertEquals(it, PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, state(it)) }
    }

    @Test fun theIconsAsTheLauncherDrawsThem() {
        // The real adaptive icons (mipmap), drawn full-bleed as a launcher would before its mask.
        val side = 216
        val sheet = Bitmap.createBitmap(side * 8, side * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(android.graphics.Color.WHITE)
        AppIcons.keys.forEachIndexed { i, key ->
            val id = context.resources.getIdentifier("ic_qefto" + if (key == AppIcons.DEFAULT) "" else "_$key", "mipmap", context.packageName)
            val icon = context.getDrawable(id)!!
            val days = QeftoLooks.light.size  // 2.1.0: day's six on the first row, night's eight on the second
            val x = (if (i < days) i else i - days) * side; val y = (if (i < days) 0 else 1) * side
            icon.setBounds(x + 12, y + 12, x + side - 12, y + side - 12)
            icon.draw(canvas)
            // The tile is the theme's colour from its intro.
            val tile = context.getColor(AppIcons.tiles.getValue(key))
            assertEquals(key, tile, sheet.getPixel(x + 40, y + 40))
        }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "beta85-app-icons.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun pickingAThemeOffersItsIconAndOnlyAYesChangesIt() {
        val store = GrabStore.get(context)
        // 2.0.1: only the theme that shows now is offered; Indigo and Cognac are night themes, so Night is chosen.
        store.setPreferences { it.copy(theme = "dark") }
        compose.setContent {
            val prefs by store.settings.collectAsState()
            QeftoTheme(dark = false) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).verticalScroll(rememberScrollState()).padding(16.dp)) {
                    ThemeGallery(store, prefs)
                    AppIconSettings()
                }
            }
        }
        fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        fun tap(text: String) = compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
        // Pick Indigo: asked first.
        compose.onNodeWithContentDescription("Jade.", substring = true).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { shows("Use the Jade icon too?") }
        shot("beta85-offer")
        tap("Keep current")
        compose.waitForIdle()
        assertEquals("skipped: the icon stays", AppIcons.DEFAULT, AppIcons.current(context))
        // Pick Cognac, and say yes.
        compose.onNodeWithContentDescription("Espresso.", substring = true).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { shows("Use the Espresso icon too?") }
        tap("Change icon")
        compose.waitForIdle()
        assertEquals("espresso", AppIcons.current(context))
        // You › App icon shows it, with Restore default icon.
        compose.waitUntil(5_000) { shows("Restore default icon") }
        shot("beta85-settings")
        tap("Restore default icon")
        compose.waitUntil(5_000) { shows("Restore the default icon?") }
        tap("Restore")
        compose.waitForIdle()
        assertEquals(AppIcons.DEFAULT, AppIcons.current(context))
        assertTrue(!shows("Restore default icon"))
    }
}
