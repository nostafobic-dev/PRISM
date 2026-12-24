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
import dev.nostafobic.qefto.design.Unfold
import dev.nostafobic.qefto.design.ViewSwitch
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.tr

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
    toast.show(if (started) tr("Reconnecting to Telegram…") else tr("Qefto is connected to Telegram"))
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
                    null -> tr("Keep Qefto Cloud connected")
                    CloudProblem.Paused -> tr("Your phone paused Qefto")
                    CloudProblem.Error -> tr("Qefto Cloud ran into a problem")
                    else -> tr("Can't reach Telegram")
                }, style = Qefto.type.headline)
                Note(when (problem) {
                    null -> tr("{} can stop Qefto while it waits in recent apps, which cuts the cloud's connection. A few switches keep it running.", maker.system)
                    else -> problem.detail()
                })
            }
        }
        dev.nostafobic.qefto.design.Unfold(reconnecting, above = {
            dev.nostafobic.qefto.design.ButtonRow {
                if (problem != null) GlassButton(if (reconnecting) tr("Reconnecting…") else tr("Reconnect"), onReconnect, Modifier.weight(1f), icon = R.drawable.ic_history,
                    kind = ButtonKind.Primary, enabled = !reconnecting)
                GlassButton(if (problem == null) tr("Set up") else tr("Background"), onGuide, Modifier.weight(1f), icon = R.drawable.ic_battery,
                    kind = if (problem == null) ButtonKind.Primary else ButtonKind.Secondary)
                if (onLater != null) GlassButton(tr("Later"), onLater, Modifier.weight(1f), icon = dev.nostafobic.qefto.R.drawable.ic_schedule, kind = ButtonKind.Quiet)
            }
        }) { dev.nostafobic.qefto.design.GlassProgress(null) }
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
 * where there is one. Android's battery setting is checked, and so are the maker's switches the phone shows QEFTO (2.1.0,
 * 373, [MakerSwitches]); any other step counts as done once it was opened or marked.
 */
@Composable
internal fun BackgroundGuide(dismiss: () -> Unit) {
    val context = LocalContext.current
    val maker = remember { PhoneMaker.current() }
    val steps = remember { BackgroundSteps.of(maker, context) }
    var done by remember { mutableStateOf(BackgroundSteps.done(context)) }
    var unrestricted by remember { mutableStateOf(BackgroundSteps.unrestricted(context)) }
    var switches by remember { mutableStateOf(MakerSwitches.read(maker, context)) }
    // The lists this phone didn't open, by their step.
    var closed by remember { mutableStateOf(emptySet<String>()) }
    // Coming back from a settings screen: check Android's battery setting and the maker's switches again.
    LifecycleResumeEffect(Unit) {
        unrestricted = BackgroundSteps.unrestricted(context)
        switches = MakerSwitches.read(maker, context)
        onPauseOrDispose {}
    }
    // 2.1.0 part 3 (N5, N-330): one filled button: Allow while Android may still pause QEFTO, then Done.
    GlassDialog(dismiss, tr("Keep Qefto connected"), actions = {
        GlassButton(tr("Done"), dismiss, kind = if (unrestricted) ButtonKind.Primary else ButtonKind.Secondary)
    }) {
        GuideSteps(maker, steps, done, unrestricted,
            open = { step ->
                when {
                    step.key in closed -> BackgroundSteps.openSettings(context)
                    BackgroundSteps.open(context, step) -> { BackgroundSteps.markDone(context, step.key); done = BackgroundSteps.done(context) }
                    else -> closed = closed + step.key
                }
            },
            markDone = { key -> BackgroundSteps.markDone(context, key); done = BackgroundSteps.done(context) },
            openBattery = {
                // beta88 (owner approved the permission): Android's own one-tap question; the settings list, or QEFTO's
                // App info, where a phone doesn't have it.
                runCatching { context.startActivity(BackgroundSteps.askUnrestricted(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .recoverCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .onFailure { runCatching { context.startActivity(BackgroundSteps.appInfo(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            }, switches = switches, closed = closed)
    }
}

/**
 * The guide's content, for the dialog and its screenshot test: the steps for [maker], then Android's own battery setting.
 * [switches]: what the phone says about the maker's; [closed]: the steps whose list it didn't open.
 */
@Composable
internal fun GuideSteps(maker: PhoneMaker, steps: List<BackgroundStep>, done: Set<String>, unrestricted: Boolean, open: (BackgroundStep) -> Unit,
    markDone: (String) -> Unit, openBattery: () -> Unit, switches: Map<String, SwitchState> = emptyMap(), closed: Set<String> = emptySet()) {
    Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
        Note(if (maker == PhoneMaker.Other) tr("Android can pause apps in the background to save battery. This keeps Qefto Cloud connected while Qefto waits in recent apps.")
            // 373 (the owner: "it only mentions Xiaomi, but every Chinese variant has the same problem"): the makers first, then this phone.
            else tr("Many phone makers (Xiaomi, OPPO, realme, OnePlus, vivo, Huawei, Honor, Samsung and more) stop apps in the background, on top of Android's own rules. " +
                "This phone is from {} ({}): with these on, Qefto Cloud stays connected while Qefto waits in recent apps.", tr(maker.label), maker.system))
        steps.forEachIndexed { i, step ->
            val says = switches[step.key] ?: SwitchState.Unknown
            // What the phone says counts; opened or marked is all there is where it says nothing.
            val checked = when (says) { SwitchState.On -> true; SwitchState.Off -> false; SwitchState.Unknown -> step.key in done || (step.key == "battery" && unrestricted) }
            GuideStep(i + 1, step, checked, says, step.key in closed, onOpen = if (step.screens.isEmpty()) null else ({ open(step) }), onDone = { markDone(step.key) })
        }
        GlassDivider()
        Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
            QeftoText(tr("Android battery optimization"), style = Qefto.type.label)
            // 373: once it's allowed, the button and its words fade into the new line.
            ViewSwitch(unrestricted, label = "Battery") { free ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.CenterVertically) {
                    Note(if (free) tr("Off for Qefto. Android won't pause it to save battery.") else tr("On for Qefto. Tap Allow, then Allow in Android's question."),
                        if (free) QeftoColors.Success else QeftoColors.Muted, Modifier.weight(1f))
                    if (!free) GlassButton(tr("Allow"), openBattery, icon = R.drawable.ic_battery, kind = ButtonKind.Primary)
                }
            }
        }
        Note((if (switches.values.any { it != SwitchState.Unknown }) tr("Qefto reads your phone's maker name and whether these switches are on for Qefto; it stays on this phone.")
            else if (maker.strict) tr("Only your phone's maker name is read, and it stays on this phone. Your phone doesn't show Qefto its own switches, so a step is ticked once you open or mark it.")
            else tr("Only your phone's maker name is read, and it stays on this phone.")) + " " +
            tr("Allow asks Android's own question, which you can change back in Android's battery settings."))
    }
}

/**
 * One numbered step: its title and how, what the phone [says] about it, Open (when there's a screen for it) and a tick
 * once done. [closed]: the phone didn't open its list, so the step says what to search for and opens Settings.
 */
@Composable
private fun GuideStep(number: Int, step: BackgroundStep, checked: Boolean, says: SwitchState, closed: Boolean, onOpen: (() -> Unit)?, onDone: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 2.dp).size(26.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(26.dp).background(QeftoColors.Well, CircleShape), contentAlignment = Alignment.Center) {
                QeftoText(num("$number"), style = Qefto.type.caption, color = QeftoColors.Muted)
            }
            // beta53: the circle is drawn round and the tick written in, instead of popping up.
            dev.nostafobic.qefto.design.DrawnCheck(checked, Modifier.size(26.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
            QeftoText(step.title, style = Qefto.type.label)
            // Kept while the line folds away.
            val said = remember { mutableStateOf(says) }
            if (says != SwitchState.Unknown) said.value = says
            Unfold(closed, gap = QeftoSpace.xs, above = {
                Unfold(says != SwitchState.Unknown, gap = QeftoSpace.xs, above = { Note(step.how) }) {
                    Note(if (said.value == SwitchState.On) tr("Your phone says it's on.") else tr("Your phone says it's off."),
                        if (said.value == SwitchState.On) QeftoColors.Success else QeftoColors.Caution)
                }
            }) {
                Note(tr("Your phone didn't open this list for Qefto. In its settings, search for {}, then turn Qefto on.", step.list ?: step.title), QeftoColors.Caution)
            }
            dev.nostafobic.qefto.design.ButtonRow {
                if (onOpen != null) GlassButton(if (closed) tr("Open settings") else tr("Open"), onOpen, Modifier.weight(1f), icon = R.drawable.ic_settings)
                if (!checked && says == SwitchState.Unknown) GlassButton(if (onOpen == null) tr("Done") else tr("Already on"), onDone, Modifier.weight(1f), icon = dev.nostafobic.qefto.R.drawable.ic_check, kind = ButtonKind.Secondary)
            }
        }
    }
}
