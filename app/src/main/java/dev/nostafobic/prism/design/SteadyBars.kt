package dev.nostafobic.prism.design

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.runtime.Composable

/*
 * rc35 (owner: full screen → minimize "a little screen shaking/stuttering"; N-309). Their recording: right after the
 * cut from the sideways player to the page, the top bar sat at the very top for a frame, the page jumped up under it,
 * then both dropped back over about five frames. The full-screen player had hidden the status and navigation bars;
 * they slide back in as PRISM's window comes forward, and the shell followed their visible height frame by frame
 * (the page's padding a frame behind the bars). The shell's bars and pages keep the system bars' room whether those
 * bars show at that moment or not, so a bar sliding in or out (the player, the picture viewer) never moves them.
 */

/** The status bar's room, shown or not (the shell's top bar, notices, the pages' top padding). */
@OptIn(ExperimentalLayoutApi::class)
internal val steadyStatusBars: WindowInsets
    @Composable get() = WindowInsets.statusBarsIgnoringVisibility

/** The navigation bar's room, shown or not (the tab bar, the mini player, the pages' bottom padding). */
@OptIn(ExperimentalLayoutApi::class)
internal val steadyNavigationBars: WindowInsets
    @Composable get() = WindowInsets.navigationBarsIgnoringVisibility

