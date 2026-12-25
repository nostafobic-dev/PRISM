package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.BarStyle
import dev.nostafobic.qefto.design.GlassTab
import dev.nostafobic.qefto.design.IconStyle
import dev.nostafobic.qefto.design.LocalIconStyle
import dev.nostafobic.qefto.design.MeniscusTabBar
import dev.nostafobic.qefto.design.MotionStyle
import dev.nostafobic.qefto.design.PhosphorIcons
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoMotion
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoStyle
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.Styles
import dev.nostafobic.qefto.ui.shell.Destination
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * beta70 (owner: "make options for motion animation, icons, tab bars like themes"; keep the current ones): You →
 * Style. Pictures: app/build/screenshots/beta70-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta70Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun reset() = QeftoStyle.set(Styles())

    @Test fun classicIsQeftosMotionUnchanged() {
        // N-354: Classic keeps its speeds and press; its springs no longer overshoot (damping 1, NoBounceTest).
        val m = MotionStyle.Classic
        assertEquals(0.955f, m.depth(QeftoMotion.PressDepth), 1e-4f)
        assertEquals(1f, m.releaseDamping); assertEquals(520f, m.releaseStiffness)
        assertEquals(1_600f, m.pressStiffness)
        assertEquals(45L, m.entranceStepMs); assertEquals(1f, m.entranceDamping); assertEquals(300f, m.entranceStiffness); assertEquals(18f, m.entranceRiseDp)
        assertEquals(460, m.pulseMs); assertEquals(1f, m.pageDamping); assertEquals(340f, m.pageStiffness)
        // The others really differ, in speed and press only.
        assertTrue(MotionStyle.Calm.depth(0.955f) > 0.955f)
        assertTrue(MotionStyle.Calm.pageStiffness < MotionStyle.Classic.pageStiffness)
        assertTrue(MotionStyle.Crisp.pageStiffness > MotionStyle.Classic.pageStiffness)
    }

    @Test fun everyMappedIconHasLightAndFill() {
        assertEquals(110, PhosphorIcons.count) // rc16: palette, vibrate, brush; rc33: swap; 2.0.1 part 5: lightbulb; N-367: keyboard; 2.2.0: transfers, upload
        assertEquals(R.drawable.ic_folder, PhosphorIcons.of(R.drawable.ic_folder, IconStyle.Qefto))
        IconStyle.entries.filter { it != IconStyle.Qefto }.forEach { style ->
            assertNotEquals(R.drawable.ic_folder, PhosphorIcons.of(R.drawable.ic_folder, style))
        }
        // Icons without a fitting Phosphor one keep QEFTO's own in every style (the ±10 s skips show their digits).
        assertEquals(R.drawable.ic_back10, PhosphorIcons.of(R.drawable.ic_back10, IconStyle.Light))
    }

    @Test fun theChoicesAreKept() {
        val store = GrabStore.get(compose.activity)
        store.setPreferences { it.copy(motion = "crisp", bar = "meniscus") }
        // 2.1.0 rc3 list, item 7: no icon choice; Phosphor Light whatever else is picked.
        assertEquals(Styles(MotionStyle.Crisp, IconStyle.Light, BarStyle.Meniscus), QeftoStyle.current.value)
        val saved = store.settings.value
        assertEquals(listOf("crisp", "meniscus"), listOf(saved.motion, saved.bar))
        // N-354: a phone that had Playful or Electric saved gets Classic or Crisp.
        store.setPreferences { it.copy(motion = "playful") }
        assertEquals(MotionStyle.Classic, QeftoStyle.current.value.motion)
        store.setPreferences { it.copy(motion = "electric") }
        assertEquals(MotionStyle.Crisp, QeftoStyle.current.value.motion)
        store.setPreferences { it.copy(motion = "classic", bar = "glass") }
    }

    @Test fun allIconsInEveryStyle() {
        val icons = listOf(R.drawable.ic_add, R.drawable.ic_apps, R.drawable.ic_archive, R.drawable.ic_backspace, R.drawable.ic_backup,
            R.drawable.ic_battery, R.drawable.ic_brightness, R.drawable.ic_cast, R.drawable.ic_check, R.drawable.ic_chevron,
            R.drawable.ic_clean, R.drawable.ic_clipboard, R.drawable.ic_close, R.drawable.ic_cloud, R.drawable.ic_cloud_upload,
            R.drawable.ic_copy, R.drawable.ic_devices, R.drawable.ic_doc, R.drawable.ic_download, R.drawable.ic_duplicate,
            R.drawable.ic_edit, R.drawable.ic_eye, R.drawable.ic_file, R.drawable.ic_fingerprint, R.drawable.ic_folder,
            R.drawable.ic_folder_add, R.drawable.ic_history, R.drawable.ic_hotspot, R.drawable.ic_hub, R.drawable.ic_image,
            R.drawable.ic_info, R.drawable.ic_key, R.drawable.ic_library, R.drawable.ic_link, R.drawable.ic_lock,
            R.drawable.ic_lock_folder, R.drawable.ic_moon, R.drawable.ic_more, R.drawable.ic_music, R.drawable.ic_party,
            R.drawable.ic_pause, R.drawable.ic_person, R.drawable.ic_phone, R.drawable.ic_photo, R.drawable.ic_play,
            R.drawable.ic_queue, R.drawable.ic_repeat, R.drawable.ic_scan, R.drawable.ic_search, R.drawable.ic_settings,
            R.drawable.ic_share, R.drawable.ic_shield, R.drawable.ic_shuffle, R.drawable.ic_sort, R.drawable.ic_speed,
            R.drawable.ic_star, R.drawable.ic_star_filled, R.drawable.ic_stop, R.drawable.ic_storage, R.drawable.ic_subtitles,
            R.drawable.ic_sun, R.drawable.ic_trash, R.drawable.ic_video, R.drawable.ic_volume, R.drawable.ic_wifi)
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Light) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(QeftoSpace.m).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                    IconStyle.entries.forEach { style ->
                        CompositionLocalProvider(LocalIconStyle provides style) {
                            icons.chunked(13).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { row.forEach { QeftoIcon(it, null, size = 22.dp) } }
                            }
                        }
                    }
                }
            }
        }
        shoot("beta70-icons")
    }

    @Test fun thePicker() {
        val store = GrabStore.get(compose.activity)
        store.setPreferences { it.copy(motion = "classic", bar = "glass") }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val prefs by store.settings.collectAsState()
            QeftoTheme(look = QeftoLooks.Dark) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(QeftoSpace.l)) { StylePicker(store, prefs) }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        shoot("beta70-style-picker")
        // 2.1.0 rc3 list, item 7: the Icons row is gone.
        compose.onNodeWithText("Icons").assertDoesNotExist()
        compose.onNodeWithContentDescription("Bold icons").assertDoesNotExist()
        compose.onNodeWithContentDescription("Meniscus tab bar", substring = true).performClick()
        // N-354: three motion styles left.
        compose.onNodeWithContentDescription("Playful motion", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Electric motion", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Calm motion", substring = true).performClick()
        compose.mainClock.advanceTimeBy(1_500)
        assertEquals(Styles(MotionStyle.Calm, IconStyle.Light, BarStyle.Meniscus), QeftoStyle.current.value)
        shoot("beta70-style-picker-chosen")
        store.setPreferences { it.copy(motion = "classic", bar = "glass") }
    }

    @Test fun theMeniscusBarRollsToATappedOrDraggedTab() {
        var selected by mutableStateOf("download")
        val tabs = listOf(GlassTab("download", "Download", R.drawable.ic_download), GlassTab("queue", "Queue", R.drawable.ic_queue, badge = 2),
            GlassTab("library", "Library", R.drawable.ic_library), GlassTab("settings", "Settings", R.drawable.ic_settings))
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Light) {
                Box(Modifier.fillMaxSize().background(QeftoColors.Background), contentAlignment = Alignment.BottomCenter) {
                    MeniscusTabBar(tabs, selected, { selected = it }, Modifier.fillMaxWidth().padding(QeftoSpace.l))
                }
            }
        }
        compose.waitForIdle()
        shoot("beta70-meniscus")
        compose.onNodeWithContentDescription("Library").performClick()
        compose.waitForIdle()
        assertEquals("library", selected)
        shoot("beta70-meniscus-library")
        // Dragging the ball to the far right and letting go chooses the last tab.
        compose.onNodeWithContentDescription("Library").performTouchInput { swipe(Offset(centerX, centerY), Offset(centerX + width * 3, centerY), 300) }
        compose.waitForIdle()
        assertEquals("settings", selected)
    }

    @Test fun theAppWithTheMeniscusBar() {
        val store = GrabStore.get(compose.activity)
        store.setPreferences { it.copy(theme = "light", dayLook = "light", motion = "crisp", bar = "meniscus") }
        compose.mainClock.autoAdvance = false
        compose.setContent { QeftoApp(store, Incoming(), {}, Destination.Download) }
        compose.mainClock.advanceTimeBy(2_000)
        shoot("beta70-app-meniscus")
        store.setPreferences { it.copy(motion = "classic", bar = "glass") }
    }

    private fun shoot(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
