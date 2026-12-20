package dev.nostafobic.qefto

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudProblem
import dev.nostafobic.qefto.cloud.reconnect
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.GlassDivider
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.glass

/*
 * beta51 (owner): QEFTO Cloud dropped its Telegram connection while QEFTO sat in recent apps on HyperOS. The phone's
 * own battery rules did it. Here: a Reconnect button for any connection problem, and a guide to the switches each
 * phone maker hides (Autostart, recents lock, battery), built from [PhoneMaker] and [BackgroundSteps].
 */

/** Problems a Reconnect can help with (not being offline or signed out). */
internal fun CloudProblem.reconnectable() = this == CloudProblem.NoConnection || this == CloudProblem.Paused || this == CloudProblem.Error

/** Presses Reconnect on [cloud] and says what happened. Returns whether a reconnect started. */
internal fun reconnectNow(cloud: Cloud, toast: dev.nostafobic.qefto.design.ToastState): Boolean {
    val started = cloud.reconnect()
    toast.show(if (started) "Reconnecting to Telegram…" else "Qefto is connected to Telegram")
    return started
}

/**
 * What's wrong with the link and what to do (beta51): Reconnect, and the phone's background settings. With no
 * [problem] it's the one-time tip on phones whose maker is known to stop apps in the background.
 */
@Composable
internal fun ConnectionCard(problem: CloudProblem?, maker: PhoneMaker, reconnecting: Boolean, onReconnect: () -> Unit, onGuide: () -> Unit,
    onLater: (() -> Unit)? = null) {
    GlassPanel {
        Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).glass(RoundedCornerShape(13.dp), GlassStyle.Tinted), contentAlignment = Alignment.Center) {
                QeftoIcon(if (problem == null) R.drawable.ic_battery else R.drawable.ic_cloud, null, size = 20.dp,
                    tint = if (problem == null) QeftoColors.Silver else QeftoColors.Fault)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                QeftoText(when (problem) {
                    null -> "Keep Qefto Cloud connected"
                    CloudProblem.Paused -> "Your phone paused Qefto"
                    CloudProblem.Error -> "Qefto Cloud ran into a problem"
                    else -> "Can't reach Telegram"
                }, style = Qefto.type.headline)
                Note(when (problem) {
                    null -> "${maker.system} can stop Qefto while it waits in recent apps, which cuts the cloud's connection. A few switches keep it running."
                    else -> problem.detail()
                })
            }
        }
        if (reconnecting) dev.nostafobic.qefto.design.GlassProgress(null)
        dev.nostafobic.qefto.design.ButtonRow {
            if (problem != null) GlassButton(if (reconnecting) "Reconnecting…" else "Reconnect", onReconnect, Modifier.weight(1f), icon = R.drawable.ic_history,
                kind = ButtonKind.Primary, enabled = !reconnecting)
            GlassButton(if (problem == null) "Set up" else "Background", onGuide, Modifier.weight(1f), icon = R.drawable.ic_battery,
                kind = if (problem == null) ButtonKind.Primary else ButtonKind.Secondary)
            if (onLater != null) GlassButton("Later", onLater, Modifier.weight(1f), icon = dev.nostafobic.qefto.R.drawable.ic_schedule, kind = ButtonKind.Quiet)
        }
    }
}

/** Whether a Reconnect is under way: true from the press until the problem clears, or 12 s at most. */
@Composable
internal fun rememberReconnecting(problem: CloudProblem?): androidx.compose.runtime.MutableState<Boolean> {
    val state = remember { mutableStateOf(false) }
    LaunchedEffect(state.value, problem) {
        if (!state.value) return@LaunchedEffect
        if (problem == null) { state.value = false; return@LaunchedEffect }
        kotlinx.coroutines.delay(12_000)
        state.value = false
    }
    return state
}

/** The connection card for the Cloud home: shown while there's a problem, or once as a tip on strict phones. */
@Composable
internal fun CloudConnectionCard(cloud: Cloud, problem: CloudProblem?) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val maker = remember { PhoneMaker.current() }
    var settled by remember { mutableStateOf(BackgroundSteps.settled(context)) }
    var guide by remember { mutableStateOf(false) }
    var reconnecting by rememberReconnecting(problem)
    val show = problem?.reconnectable() == true || (problem == null && maker.strict && !settled)
    if (show) ConnectionCard(problem, maker, reconnecting,
        onReconnect = { reconnecting = reconnectNow(cloud, toast) },
        onGuide = { guide = true },
        onLater = if (problem == null) ({ BackgroundSteps.settle(context); settled = true }) else null)
    if (guide) BackgroundGuide { guide = false; BackgroundSteps.settle(context); settled = true }
}

/**
 * The background guide (beta51): what to turn on for this phone's maker, each step opening the right settings screen
 * where there is one. QEFTO can't read the makers' own switches, so a step counts as done once it was opened; only
 * Android's battery setting can be checked.
 */
@Composable
internal fun BackgroundGuide(dismiss: () -> Unit) {
    val context = LocalContext.current
    val maker = remember { PhoneMaker.current() }
    val steps = remember { BackgroundSteps.of(maker, context) }
    var done by remember { mutableStateOf(BackgroundSteps.done(context)) }
    var unrestricted by remember { mutableStateOf(BackgroundSteps.unrestricted(context)) }
    // Coming back from a settings screen: check Android's battery setting again.
    LifecycleResumeEffect(Unit) {
        unrestricted = BackgroundSteps.unrestricted(context)
        onPauseOrDispose {}
    }
    // 2.1.0 part 3 (N5, N-330): one filled button: Allow while Android may still pause QEFTO, then Done.
    GlassDialog(dismiss, "Keep Qefto connected", actions = {
        GlassButton("Done", dismiss, kind = if (unrestricted) ButtonKind.Primary else ButtonKind.Secondary)
    }) {
        GuideSteps(maker, steps, done, unrestricted,
            open = { step ->
                // The last screen is QEFTO's App info, which every phone has.
                if (BackgroundSteps.open(context, step)) { BackgroundSteps.markDone(context, step.key); done = BackgroundSteps.done(context) }
            },
            markDone = { key -> BackgroundSteps.markDone(context, key); done = BackgroundSteps.done(context) },
            openBattery = {
                // beta88 (owner approved the permission): Android's own one-tap question; the settings list, or QEFTO's
                // App info, where a phone doesn't have it.
                runCatching { context.startActivity(BackgroundSteps.askUnrestricted(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .recoverCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .onFailure { runCatching { context.startActivity(BackgroundSteps.appInfo(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            })
    }
}

/** The guide's content, for the dialog and its screenshot test: the steps for [maker], then Android's own battery setting. */
@Composable
internal fun GuideSteps(maker: PhoneMaker, steps: List<BackgroundStep>, done: Set<String>, unrestricted: Boolean, open: (BackgroundStep) -> Unit,
    markDone: (String) -> Unit, openBattery: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
        Note(if (maker == PhoneMaker.Other) "Android can pause apps in the background to save battery. This keeps Qefto Cloud connected while Qefto waits in recent apps."
            else "${maker.label} phones (${maker.system}) stop apps in the background on top of Android's own rules. Turn these on so Qefto Cloud stays connected while Qefto waits in recent apps.")
        steps.forEachIndexed { i, step ->
            val checked = step.key in done || (step.key == "battery" && unrestricted)
            GuideStep(i + 1, step, checked, onOpen = if (step.screens.isEmpty()) null else ({ open(step) }), onDone = { markDone(step.key) })
        }
        GlassDivider()
        Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                QeftoText("Android battery optimization", style = Qefto.type.label)
                Note(if (unrestricted) "Off for Qefto. Android won't pause it to save battery." else "On for Qefto. Tap Allow, then Allow in Android's question.",
                    if (unrestricted) QeftoColors.Success else QeftoColors.Muted)
            }
            if (!unrestricted) GlassButton("Allow", openBattery, icon = R.drawable.ic_battery, kind = ButtonKind.Primary)
        }
        Note("Only your phone's maker name is read, on this phone. Allow asks Android's own question, which you can change back in Android's battery settings; each step opens your phone's own settings.")
    }
}

/** One numbered step: its title and how, Open (when there's a screen for it) or a tick once done. */
@Composable
private fun GuideStep(number: Int, step: BackgroundStep, checked: Boolean, onOpen: (() -> Unit)?, onDone: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 2.dp).size(26.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(26.dp).background(QeftoColors.Well, CircleShape), contentAlignment = Alignment.Center) {
                QeftoText("$number", style = Qefto.type.caption, color = QeftoColors.Muted)
            }
            // beta53: the circle is drawn round and the tick written in, instead of popping up.
            dev.nostafobic.qefto.design.DrawnCheck(checked, Modifier.size(26.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
            QeftoText(step.title, style = Qefto.type.label)
            Note(step.how)
            dev.nostafobic.qefto.design.ButtonRow {
                if (onOpen != null) GlassButton("Open", onOpen, Modifier.weight(1f), icon = R.drawable.ic_settings)
                if (!checked) GlassButton(if (onOpen == null) "Done" else "Already on", onDone, Modifier.weight(1f), icon = dev.nostafobic.qefto.R.drawable.ic_check, kind = ButtonKind.Secondary)
            }
        }
    }
}
