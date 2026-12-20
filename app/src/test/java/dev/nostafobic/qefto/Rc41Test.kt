package dev.nostafobic.qefto

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.QeftoPage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * rc41 (owner, 2026-12-15, with a screenshot of Crema's Cloud Photos: "PHOTO / S"): in Crema, Pitlane, Gallery and
 * Aurora the Albums pill kept its word while the title broke onto a second line. Its fit check left out the gap
 * between the title and the button, so a title within that gap of the line's end took the pill. Every theme, phone
 * widths and larger text, with and without the account chip: the title keeps one line.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc41Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun photosTitleKeepsOneLineBesideAlbumsInEveryTheme() {
        var look by mutableStateOf(QeftoLooks.all.first())
        var width by mutableStateOf(411)
        var scale by mutableStateOf(1f)
        var chip by mutableStateOf(false)
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                QeftoTheme(look = look) {
                    Box(Modifier.width(width.dp)) {
                        QeftoPage {
                            LargeTitle("Photos", "361 items · 365 MB", onBack = {}, trailing = {
                                AlbumsTitleButton("Photos", {}, if (chip) ({ Box(Modifier.width(dev.nostafobic.qefto.design.MinTouch)) }) else null)
                            })
                        }
                    }
                }
            }
        }
        val broken = mutableListOf<String>()
        val owners = mutableListOf<String>()
        for (l in QeftoLooks.all) for (w in listOf(360, 393, 411)) for (s in listOf(1f, 1.1f, 1.2f, 1.3f, 1.5f)) for (c in listOf(false, true)) {
            compose.runOnIdle { look = l; width = w; scale = s; chip = c }
            compose.waitForIdle()
            val node = compose.onAllNodes(androidx.compose.ui.test.hasText("Photos", ignoreCase = true) and
                androidx.compose.ui.test.isHeading()).fetchSemanticsNodes().single()
            val layouts = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            val lines = layouts.single().lineCount
            val word = compose.onAllNodes(androidx.compose.ui.test.hasText("Albums") and androidx.compose.ui.test.hasClickAction())
                .fetchSemanticsNodes().isNotEmpty()
            val case = "${l.key} ${w}dp ×$s${if (c) " +chip" else ""}"
            // The bug: the word kept beside a title it squeezed. Where the icon alone still leaves too little room (a
            // narrow phone, two accounts and a wide face: Zest, Obsidian, Slate at 360 dp), that's the title's own limit.
            if (lines > 1 && word) broken += case
            if (lines > 1 && l.key in listOf("pitlane", "orchid")) owners += case
        }
        assertTrue("the Albums word stayed beside a title on two lines in: $broken", broken.isEmpty())
        assertTrue("the owner's themes keep PHOTOS on one line (Crema and Gallery went in 2.1.0): $owners", owners.isEmpty())
    }
}
