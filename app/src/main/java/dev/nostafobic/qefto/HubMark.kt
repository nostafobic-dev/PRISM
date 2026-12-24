package dev.nostafobic.qefto

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.buttonClickable
import dev.nostafobic.qefto.design.ButtonRow
import dev.nostafobic.qefto.design.CopyButton
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassDivider
import dev.nostafobic.qefto.design.GrowWindow
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.anchorBounds
import dev.nostafobic.qefto.design.chromeTint
import dev.nostafobic.qefto.design.fineSpring
import dev.nostafobic.qefto.design.qeftoCombinedClickable
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.ui.shell.Destination
import kotlinx.coroutines.delay

/*
 * The top bar's hub mark (beta59, owner): a small pill with a live dot while this phone's hub runs ("Hub") or while
 * it's connected to another phone's hub ("Joined"), on every side, so it's never left on unnoticed. A tap opens the
 * Hub tab.
 *
 * 2.0.1 part 2 (owner, item 4: "the Hub mark shows the hub's activity … holding it grows it in place into a compact
 * window with every hub action and the important data"; "yes, include it"):
 *  - the pill says what the hub is doing: files going ("Sending 45%", its dot a small filling ring), a broadcast
 *    ("Live", a red dot), or just that it's on;
 *  - holding it grows it into [HubWindow]: where the hub is, who's in it, the broadcast, files on their way, and Share,
 *    Broadcast, Open the Hub, Copy the address, Stop (or Disconnect).
 */

/** The hub mark's place and its window (one per frame, made in [QeftoApp]). */
@Stable
internal class HubMarkUi {
    var at by mutableStateOf<Rect?>(null)
    var open by mutableStateOf(false)
}

/**
 * What the hub mark says. [progress]: files going (null when none are); [live]: a broadcast is on; [silent]: the hub this
 * phone joined doesn't answer; [missed]: something it sent didn't go, and nobody has looked yet (N-407).
 */
internal data class HubActivity(val label: String, val live: Boolean, val progress: Float?, val silent: Boolean = false, val missed: Boolean = false)

/** The words and state of the mark; null when this phone runs no hub and joined none. */
internal fun hubActivity(hosting: Boolean, joined: Boolean, live: Boolean, totals: TransferTotals?, silent: Boolean = false, missed: Boolean = false): HubActivity? = when {
    !hosting && !joined -> null
    silent && !hosting -> HubActivity(tr("Joined"), false, null, silent = true)
    totals != null -> HubActivity((if (totals.receiving) tr("Receiving {}%", (totals.progress * 100).toInt()) else tr("Sending {}%", (totals.progress * 100).toInt())), live, totals.progress)
    missed -> HubActivity(tr("Not all sent"), live, null, missed = true)
    live -> HubActivity(tr("Live"), true, null)
    else -> HubActivity(if (hosting) tr("Hub") else tr("Joined"), false, null)
}

/** The broadcast this phone runs (its title), on its own hub or one it joined, or null; read every couple of seconds, and as a screen share has started or stopped. */
@Composable
private fun ownBroadcast(hosting: CastPlace?): String? = produceState<String?>(null, hosting, ScreenCastService.turn.collectAsState().value) {
    if (hosting == null) { value = null; return@produceState }
    while (true) {
        value = hosting.broadcast.current?.let { b -> b.title.ifBlank { tr("Broadcast") } }
        delay(2_000)
    }
}.value

@Composable
internal fun HubIndicator(ui: HubMarkUi, gap: Dp = 0.dp, missed: Boolean = false, transfers: () -> Unit = {}, onClick: () -> Unit) {
    val hosting by HubService.current.collectAsState()
    val joined by PhoneSend.state.collectAsState()
    val outgoing by Sharing.outgoing.collectAsState()
    val incoming by Sharing.incoming.collectAsState()
    val casts by Sharing.casts.collectAsState()
    val trouble by Sharing.trouble.collectAsState()
    val ownCast = ownBroadcast(Casting.place())
    val activity = hubActivity(hosting != null, joined is PhoneSend.State.Connected, ownCast != null || (hosting == null && casts.isNotEmpty()),
        transferTotals(outgoing, incoming), silent = trouble.isNotEmpty(), missed = missed)
    val kept = remember { mutableStateOf(HubActivity(tr("Hub"), false, null)) }
    if (activity != null) kept.value = activity
    androidx.compose.animation.AnimatedVisibility(activity != null,
        // 2.1.0 buttons (N-340): it grows in without overshooting.
        enter = TopMarkEnter + androidx.compose.animation.scaleIn(spring(dampingRatio = 1f, stiffness = 520f), initialScale = 0.6f),
        exit = TopMarkExit + androidx.compose.animation.scaleOut(tween(160), targetScale = 0.7f)) {
        val now = kept.value
        val pill = RoundedCornerShape(QeftoRadius.buttonCompact)
        val said = when {
            now.silent -> tr("The hub isn't answering")
            now.progress != null -> tr("{} of the files", now.label)
            now.missed -> tr("Not all files were sent")
            now.live -> tr("Broadcasting")
            now.label == tr("Hub") -> tr("The hub is on")
            else -> tr("Joined a hub")
        }
        // While its window is open the mark steps back, so it reads as the window it grew into.
        // 2.1.1: on a narrow phone files going are just their share, so the page's name beside it keeps its room.
        val tight = dev.nostafobic.qefto.design.tightScreen()
        val hidden by animateFloatAsState(if (ui.open) 0f else 1f, tween(140), label = "Hub mark under its window")
        Row(
            Modifier.padding(end = gap).heightIn(min = 36.dp).anchorBounds { ui.at = it }.graphicsLayer { alpha = hidden }
                // N-407: while files go, or some didn't, a tap shows them; otherwise the Hub tab.
                .buttonClickable(pill, label = if (now.progress != null || now.missed) tr("Open Transfers") else tr("Open the Hub tab"), longLabel = tr("Show the hub's details"),
                    onLongClick = { ui.open = true }, onClick = { if (now.progress != null || now.missed) transfers() else onClick() })
                .semantics { contentDescription = said }
                .chromeTint(pill).animateContentSize(spring(dampingRatio = 1f, stiffness = 420f))
                .padding(horizontal = if (tight) QeftoSpace.s else QeftoSpace.m, vertical = QeftoSpace.xs),
            horizontalArrangement = Arrangement.spacedBy(if (tight) QeftoSpace.xs else QeftoSpace.xs + 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (now.progress != null) SmallRing(now.progress, Modifier.size(12.dp))
            else dev.nostafobic.qefto.design.StateDot(if (now.live || now.missed) QeftoColors.Critical else if (now.silent) QeftoColors.Faint else QeftoColors.Mint, now.live to now.silent, Modifier.size(10.dp))
            QeftoText(if (tight && now.progress != null) dev.nostafobic.qefto.design.num("${(now.progress * 100).toInt()}%") else now.label, style = Qefto.type.label, color = QeftoColors.White, maxLines = 1)
        }
    }
}

/** A dot-sized ring that fills (the hub mark while files go). */
@Composable
private fun SmallRing(progress: Float, modifier: Modifier) {
    val shown by animateFloatAsState(progress, fineSpring(dampingRatio = 1f, stiffness = 140f), label = "Hub ring")
    val ring = QeftoColors.Mint
    val track = QeftoColors.Faint
    Box(modifier.drawBehind {
        val s = 2.dp.toPx()
        val box = Size(size.width - s, size.height - s)
        drawArc(track, 0f, 360f, false, Offset(s / 2, s / 2), box, style = Stroke(s))
        drawArc(ring, -90f, 360f * shown, false, Offset(s / 2, s / 2), box, style = Stroke(s, cap = StrokeCap.Round))
    })
}

/** One fact in the hub's window: what it is, and its value. */
@Composable
private fun Fact(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.Top) {
        QeftoText(label, Modifier.widthIn(min = 76.dp), style = Qefto.type.caption, color = QeftoColors.Muted, maxLines = 1)
        QeftoText(value, Modifier.weight(1f), style = Qefto.type.callout, color = QeftoColors.White, maxLines = 3)
    }
}

/** The hub mark's window (hold the mark): the hub's state and data, and what can be done with it. */
@Composable
internal fun HubWindow(ui: HubMarkUi, jobs: List<WorkJob>, go: (Destination) -> Unit) {
    val toast = LocalToast.current
    val hosting by HubService.current.collectAsState()
    val joined by PhoneSend.state.collectAsState()
    val devices by Sharing.devices.collectAsState()
    val casts by Sharing.casts.collectAsState()
    val link = (joined as? PhoneSend.State.Connected)?.link
    val silent = Sharing.trouble.collectAsState().value.isNotEmpty() && link != null
    // The hub stopped or this phone left while it was open.
    androidx.compose.runtime.LaunchedEffect(hosting, link) { if (hosting == null && link == null) ui.open = false }
    // Read while the window is open: the hub's addresses and its broadcast's viewers.
    val host = produceState<Triple<List<String>, String?, Int>?>(null, hosting, ui.open) {
        val hub = hosting ?: return@produceState
        while (ui.open) {
            val b = hub.broadcast.current
            value = Triple(hub.urls, b?.let { it.title.ifBlank { tr("Broadcast") } }, if (b == null) 0 else hub.broadcast.activeViewers())
            delay(1_500)
        }
    }.value
    GrowWindow(ui.open, ui.at, { ui.open = false }, tr("The hub"), width = 360.dp) {
        val hostName = devices.firstOrNull { it.host }?.name?.ifBlank { null }
        Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(if (silent) QeftoColors.Faint else QeftoColors.Mint, CircleShape))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                QeftoText(if (silent) tr("The hub isn't answering") else if (link != null) if (hostName != null) tr("Connected to {}", hostName) else tr("Connected to a hub") else tr("Hub is running"), style = Qefto.type.headline, color = QeftoColors.White, maxLines = 1)
                QeftoText(if (silent) tr("It comes back here by itself when it answers.") else if (link != null) tr("This phone joined another phone's hub.") else tr("Nearby phones and browsers can connect to this phone."),
                    style = Qefto.type.caption, color = QeftoColors.Muted, maxLines = 2)
            }
        }
        GlassDivider()
        val address = link?.hostPort ?: host?.first?.joinToString("\n").orEmpty()
        Fact(tr("Address"), address.ifBlank { if (hosting != null) tr("Join Wi-Fi or turn on the hotspot") else "…" })
        val others = devices.filterNot { it.host && link != null }
        Fact(tr("Devices"), when {
            silent -> "…"
            others.isEmpty() -> tr("Nobody else yet")
            others.size <= 3 -> others.joinToString(", ") { it.name.ifBlank { tr("A device") } }
            else -> tr("{} and {} more", others.take(2).joinToString(", ") { it.name.ifBlank { tr("A device") } }, others.size - 2)
        })
        // This phone's own first; else what the others have on.
        val cast = if (hosting != null) host?.second else ownBroadcast(Casting.place())
        Fact(tr("Broadcast"), when {
            cast == null -> if (casts.isEmpty()) tr("Off") else casts.joinToString("\n") { tr("Live · {}", it.title.ifBlank { tr("Broadcast") }) }
            hosting != null -> (if (host?.third == 1) tr("Live · {} · 1 watching", cast) else tr("Live · {} · {} watching", cast, host?.third ?: 0))
            else -> tr("Live · {}", cast)
        })
        val moving = jobs.filter { it.kind == JobKind.Send || it.kind == JobKind.Receive }
        Fact(tr("Files"), if (moving.isEmpty()) tr("Nothing moving") else moving.joinToString("\n") { j -> listOfNotNull(j.title, j.percent?.let { num("$it%") }).joinToString(" · ") })
        GlassDivider()
        ButtonRow {
            GlassButton(tr("Share"), { ui.open = false; ShareNav.receive.value = false; go(Destination.HubShare) }, Modifier.weight(1f), icon = R.drawable.ic_share, kind = ButtonKind.Secondary)
            GlassButton(tr("Broadcast"), { ui.open = false; go(Destination.HubBroadcast) }, Modifier.weight(1f), icon = R.drawable.ic_cast, kind = ButtonKind.Secondary)
        }
        ButtonRow {
            GlassButton(tr("Open Hub"), { ui.open = false; go(Destination.Hub) }, Modifier.weight(1f), icon = R.drawable.ic_hub, kind = ButtonKind.Secondary)
            address.lineSequence().firstOrNull { it.isNotBlank() && (link != null || it.startsWith("http")) }?.let { first ->
                CopyButton(first, Modifier.weight(1f), label = tr("Copy address"))
            }
        }
        if (link != null) GlassButton(tr("Disconnect"), { ui.open = false; PhoneSend.disconnect(); toast.show(tr("Disconnected from the hub")) },
            Modifier.fillMaxWidth(), icon = R.drawable.ic_close, kind = ButtonKind.Danger)
        else GlassButton(tr("Stop the hub"), { ui.open = false; HubService.stop() }, Modifier.fillMaxWidth(), icon = R.drawable.ic_stop, kind = ButtonKind.Danger)
    }
}
