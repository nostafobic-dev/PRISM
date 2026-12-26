package dev.nostafobic.qefto

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.qeftoField
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 2.2.1: picking photos and videos. Every tile on the screen was worked out anew in each frame while the circles came in
 * and a tick grew; they only move now. Counted in the real grid and with the real cards: how many of the frames after a
 * change compose anything.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class SmoothPickTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun changes() = Recomposer.runningRecomposers.value.sumOf { it.changeCount }

    /** Of the 40 frames after [change], how many compose something. */
    private fun composing(change: () -> Unit): Int {
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        // Told at once: with the clock stopped the main thread's own turn for it comes too late.
        compose.runOnUiThread { change(); Snapshot.sendApplyNotifications() }
        var n = 0
        repeat(40) { val before = changes(); compose.mainClock.advanceTimeByFrame(); if (changes() != before) n++ }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        return n
    }

    @Test fun photoTilesOnlyMove() {
        val picture = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val tiles = List(30) { i -> GridTile("p$i", 0, false, "IMG_$i.jpg") { picture } }
        var selecting by mutableStateOf(false)
        val selected = mutableStateListOf<String>()
        compose.setContent {
            QeftoTheme(dark = true) {
                Box(Modifier.fillMaxSize().qeftoField()) {
                    val state = rememberLazyGridState()
                    val touch = rememberMediaGridTouch(state, rememberCoroutineScope())
                    LazyVerticalGrid(GridCells.Fixed(3), state = state, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        mediaTiles(MediaGroups.of(tiles, grouped = false), selecting = selecting, selected = selected, touch = touch, tap = {}, hold = {})
                    }
                }
            }
        }
        val circles = composing { selecting = true }
        val tick = composing { selected += "p4" }
        val back = composing { selecting = false; selected.clear() }
        println("frames of 40 that compose, photos: circles in $circles, a tick $tick, circles out $back")
        assertTrue("nothing seen: $circles $tick $back", circles > 0 && tick > 0 && back > 0)
        assertTrue("$circles $tick $back", circles <= 4 && tick <= 4 && back <= 4)
    }

    @Test fun videoCardsOnlyMove() {
        var picked by mutableStateOf<Boolean?>(null)
        compose.setContent {
            QeftoTheme(dark = true) {
                Box(Modifier.fillMaxSize().qeftoField()) { VideoTile("Harbour", "12 MB", null, Modifier, selected = picked, onClick = {}, onHold = {}) }
            }
        }
        val circles = composing { picked = false }
        val tick = composing { picked = true }
        val back = composing { picked = null }
        println("frames of 40 that compose, videos: circles in $circles, a tick $tick, circles out $back")
        assertTrue("nothing seen: $circles $tick $back", circles > 0 && tick > 0 && back > 0)
        assertTrue("$circles $tick $back", circles <= 4 && tick <= 4 && back <= 4)
    }
}
