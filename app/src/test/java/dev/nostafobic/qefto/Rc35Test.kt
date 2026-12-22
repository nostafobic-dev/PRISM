package dev.nostafobic.qefto

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.qeftoCombinedClickable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * rc35 (owner's batch, 2026-12-15; N-309): move a finger to select, like Google Photos (hold an item and move, or a
 * sideways drag while selecting; the list scrolls by itself at its edges), and the shell keeping the system bars' room
 * while they slide back in (full screen → minimize's eased drop went with minimizing in N-352).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc35Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val density get() = compose.activity.resources.displayMetrics.density
    private val count = 40

    /** Rows 64 dp tall under 120 dp of top room, each picked by a hold (which starts selecting) or a tap while selecting. */
    @Composable
    private fun Rows(selected: SnapshotStateList<String>, selecting: MutableState<Boolean>, state: LazyListState) {
        QeftoTheme(dark = true) {
            val drag = rememberDragSelect(selected, { selecting.value }) { (0 until count).map { SweepEntry("k$it", listOf("k$it")) } }
            LazyColumn(Modifier.fillMaxSize().dragSelect(drag, state).testTag("list"), state = state,
                contentPadding = PaddingValues(top = 120.dp, bottom = 120.dp)) {
                items(count, key = { "k$it" }) { i ->
                    val k = "k$i"
                    fun toggle() { if (k in selected) selected.remove(k) else selected.add(k) }
                    Box(Modifier.fillMaxWidth().height(64.dp).dragSelectable(drag, k).qeftoCombinedClickable(label = "Row $i",
                        onLongClick = { if (!selecting.value) { selecting.value = true; selected.add(k) } else toggle() },
                        onClick = { if (selecting.value) toggle() }))
                }
            }
        }
    }

    /** The middle of row [i] in the list's pixels (with the list at the top). */
    private fun row(i: Int) = Offset(200f * density, (120f + 64f * i + 32f) * density)

    private fun hold(at: Offset) {
        compose.onNodeWithTag("list").performTouchInput { down(at) }
        compose.mainClock.advanceTimeBy(700)
    }

    private fun moveTo(at: Offset) {
        compose.onNodeWithTag("list").performTouchInput { moveTo(at) }
        compose.mainClock.advanceTimeBy(32)
    }

    private fun lift() {
        compose.onNodeWithTag("list").performTouchInput { up() }
        compose.mainClock.advanceTimeBy(100)
    }

    @Test fun holdingAndMovingPicksEveryItemBetweenAndGivesBackWhatItLeaves() {
        val selected = mutableStateListOf<String>()
        val selecting = mutableStateOf(false)
        compose.setContent { Rows(selected, selecting, androidx.compose.foundation.lazy.rememberLazyListState()) }
        compose.waitForIdle()
        hold(row(1))
        assertTrue("the hold starts selecting", selecting.value)
        assertEquals(listOf("k1"), selected.toList())
        moveTo(row(5))
        assertEquals((1..5).map { "k$it" }.toSet(), selected.toSet())
        // Back up: what's no longer between is unpicked.
        moveTo(row(3))
        assertEquals((1..3).map { "k$it" }.toSet(), selected.toSet())
        // Above the held one: the run goes the other way.
        moveTo(row(0))
        assertEquals(setOf("k0", "k1"), selected.toSet())
        lift()
        assertEquals(setOf("k0", "k1"), selected.toSet())
    }

    @Test fun holdingAPickedItemUnpicksTheRunAndKeepsTheRest() {
        val selected = mutableStateListOf("k2", "k3", "k4", "k5", "k9")
        val selecting = mutableStateOf(true)
        compose.setContent { Rows(selected, selecting, androidx.compose.foundation.lazy.rememberLazyListState()) }
        compose.waitForIdle()
        hold(row(3))
        moveTo(row(5))
        lift()
        assertEquals(setOf("k2", "k9"), selected.toSet())
    }

    @Test fun whileSelectingASidewaysDragSweepsAtOnceAndAnUpDownDragScrolls() {
        val selected = mutableStateListOf("k0")
        val selecting = mutableStateOf(true)
        lateinit var state: LazyListState
        compose.setContent { state = androidx.compose.foundation.lazy.rememberLazyListState(); Rows(selected, selecting, state) }
        compose.waitForIdle()
        // Sideways first, no hold: a sweep from row 2.
        compose.onNodeWithTag("list").performTouchInput {
            down(row(2)); advanceEventTime(16); moveBy(Offset(40f * density, 0f)); advanceEventTime(16); moveTo(row(5)); advanceEventTime(16); up()
        }
        compose.mainClock.advanceTimeBy(100)
        assertEquals(setOf("k0", "k2", "k3", "k4", "k5"), selected.toSet())
        // Straight up: the list scrolls and nothing changes.
        compose.onNodeWithTag("list").performTouchInput { swipeUp(startY = row(8).y, endY = row(2).y, durationMillis = 200) }
        compose.mainClock.advanceTimeBy(600)
        assertTrue("the list scrolled", state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0)
        assertEquals(setOf("k0", "k2", "k3", "k4", "k5"), selected.toSet())
    }

    @Test fun nearTheBottomTheListScrollsByItselfAndTheRunFollows() {
        val selected = mutableStateListOf<String>()
        val selecting = mutableStateOf(false)
        lateinit var state: LazyListState
        compose.setContent { state = androidx.compose.foundation.lazy.rememberLazyListState(); Rows(selected, selecting, state) }
        compose.waitForIdle()
        val height = compose.activity.window.decorView.height.toFloat()
        hold(row(2))
        // Into the bottom room (over where the bars would be): the deepest part of the zone.
        moveTo(Offset(row(2).x, height - 60f * density))
        compose.mainClock.advanceTimeBy(1_200)
        assertTrue("it scrolled by itself", state.firstVisibleItemIndex >= 3)
        val far = selected.maxOf { it.removePrefix("k").toInt() }
        assertTrue("the run reaches what scrolled in ($far)", far >= 10)
        assertEquals((2..far).map { "k$it" }.toSet(), selected.toSet())
        lift()
        val after = state.firstVisibleItemIndex
        compose.mainClock.advanceTimeBy(500)
        assertEquals("it stops when the finger lifts", after, state.firstVisibleItemIndex)
    }

    @Test fun thePhotoGridSweepsSidewaysWhileSelecting() {
        val tiles = (0 until 12).map { i -> GridTile("t$i", System.currentTimeMillis() - i * 60_000L, video = false, label = "Photo $i") { null } }
        val selected = mutableStateListOf<String>()
        compose.setContent {
            QeftoTheme(dark = false) {
                val state = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                val touch = androidx.compose.runtime.remember { MediaGridTouch(state, scope) }
                val view = androidx.compose.ui.platform.LocalView.current
                androidx.compose.runtime.CompositionLocalProvider(dev.nostafobic.qefto.ui.shell.LocalPagePadding provides
                    PaddingValues(start = 16.dp, end = 16.dp, top = 140.dp, bottom = 120.dp)) {
                    dev.nostafobic.qefto.ui.shell.QeftoLazyGridPage(
                        Modifier.testTag("grid").mediaGridTouch(touch, selected, { true }, {}, open = { _, _ -> }, edge = 10f, view = view), state = state) {
                        mediaTiles(MediaGroups.of(tiles, grouped = false), selecting = true, selected = selected, touch = touch, tap = {}, hold = {})
                    }
                }
            }
        }
        compose.waitForIdle()
        // Three to a row, 4 dp apart: tile 0 at the top left, tile 4 in the middle of the second row.
        val tile = ((411f - 32f - 8f) / 3f)
        fun at(i: Int) = Offset((16f + (i % 3) * (tile + 4f) + tile / 2f) * density, (140f + (i / 3) * (tile + 4f) + tile / 2f) * density)
        compose.onNodeWithTag("grid").performTouchInput {
            down(at(0)); advanceEventTime(16); moveBy(Offset(36f * density, 0f)); advanceEventTime(16); moveTo(at(4)); advanceEventTime(16); up()
        }
        compose.mainClock.advanceTimeBy(100)
        assertEquals((0..4).map { "t$it" }, selected.toList())
    }

    @Test fun theSweepPicksARunAndGroupsWhole() {
        val entries = listOf(SweepEntry("a", listOf("a")), SweepEntry("group:S", listOf("s1", "s2")), SweepEntry("b", listOf("b")), SweepEntry("c", listOf("c")))
        assertEquals(setOf("x", "a", "s1", "s2", "b"), swept(setOf("x"), entries, 0, 2, adding = true))
        assertEquals(setOf("x", "s1", "s2", "b", "c"), swept(setOf("x"), entries, 3, 1, adding = true))
        assertEquals(setOf("a", "x"), swept(setOf("a", "s1", "s2", "b", "x"), entries, 1, 2, adding = false))
        // Out of range: nothing changes.
        assertEquals(setOf("x"), swept(setOf("x"), entries, 0, 9, adding = true))
    }

    @Test fun theEdgeScrollIsGentleAtFirstAndQuickerDeeperAndLonger() {
        val zone = 100f
        assertEquals(0f, edgeDepth(500f, 100f, 900f, zone))
        assertTrue(edgeDepth(190f, 100f, 900f, zone) < 0f)
        assertEquals(-1f, edgeDepth(100f, 100f, 900f, zone), 0.001f)
        assertEquals(EDGE_DEPTH_MAX, edgeDepth(2_000f, 100f, 900f, zone), 0.001f)
        assertEquals(0.5f, edgeDepth(850f, 100f, 900f, zone), 0.001f)
        // A list too short for two zones doesn't scroll by itself.
        assertEquals(0f, edgeDepth(10f, 100f, 250f, zone))
        assertEquals(0f, edgeSpeed(0f, 0))
        var last = 0f
        for (d in listOf(0.05f, 0.25f, 0.5f, 0.75f, 1f, 1.5f, 2f)) {
            val v = edgeSpeed(d, 0)
            assertTrue("deeper is quicker at $d", v > last); last = v
        }
        assertTrue("a row or two a second at the zone's edge", edgeSpeed(0.05f, 0) in 100f..250f)
        assertTrue("held longer is quicker", edgeSpeed(0.5f, 1_600) > edgeSpeed(0.5f, 0) * 1.5f)
        assertEquals(edgeSpeed(2f, 1_600), edgeSpeed(5f, 60_000), 0.01f)
        assertTrue("never wild", edgeSpeed(2f, 60_000) <= 3_000f)
    }

    @Test fun theShellKeepsTheSystemBarsRoomWhetherTheyShowOrNot() {
        val main = File("src/main/java/dev/nostafobic/qefto")
        for (name in listOf("ui/shell/QeftoShell.kt", "AppChrome.kt", "design/Banner.kt")) {
            val text = File(main, name).readText()
            for (moving in listOf("statusBarsPadding()", "navigationBarsPadding()", "WindowInsets.statusBars", "WindowInsets.navigationBars"))
                assertFalse("$name follows the bars as they slide ($moving)", text.contains(moving))
        }
        val bars = File(main, "design/SteadyBars.kt").readText()
        assertTrue(bars.contains("statusBarsIgnoringVisibility") && bars.contains("navigationBarsIgnoringVisibility"))
    }
}
