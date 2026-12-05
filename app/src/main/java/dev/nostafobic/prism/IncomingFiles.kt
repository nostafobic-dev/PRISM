package dev.nostafobic.prism

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.ButtonRow
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassDialog
import dev.nostafobic.prism.design.LocalToast
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest

/*
 * beta55 (owner): files sent to this phone used to be taken on their own while Hub › Receive was open, and otherwise
 * waited unseen there. Now each sender's files are put to you in a pop-up, wherever you are in PRISM, and nothing
 * moves until you say yes. In the background, HubService posts a notification that opens it.
 */

/** Whether a PRISM screen that asks about incoming files is showing (then HubService posts no notification). */
internal object IncomingAlert {
    private val screens = java.util.concurrent.atomic.AtomicInteger()
    val visible get() = screens.get() > 0
    fun onScreen(on: Boolean) { if (on) screens.incrementAndGet() else screens.updateAndGet { (it - 1).coerceAtLeast(0) } }
}

/** One sender's files waiting for this phone's answer. */
internal data class IncomingRequest(val from: String, val fromName: String, val files: List<FileOffer>) {
    val bytes get() = files.sumOf { it.size }
}

/** The files waiting for the host's answer, grouped by who sent them, oldest sender first. */
internal fun incomingRequests(offers: List<FileOffer>): List<IncomingRequest> =
    offers.filter { it.to.id == "host" && it.status == "pending" }.groupBy { it.from.id }
        .map { (from, files) -> IncomingRequest(from, files.first().from.name, files) }

/**
 * Asks about files sent to this phone, one sender at a time: Accept takes them all (saved in Received as they
 * arrive), Decline turns them down, Later hides the question until that sender offers something new.
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@Composable
internal fun IncomingFiles() {
    val context = LocalContext.current
    val toast = LocalToast.current
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        IncomingAlert.onScreen(true)
        onPauseOrDispose { IncomingAlert.onScreen(false) }
    }
    val requests by remember {
        HubService.current.flatMapLatest { hub ->
            if (hub == null) flowOf(emptyList()) else flow {
                while (true) { emit(incomingRequests(runCatching { hub.library.waitingFor("host") }.getOrDefault(emptyList()))); delay(800) }
            }
        }
    }.collectAsStateWithLifecycle(emptyList())
    // Put off ("Later"): until the sender offers another file.
    var later by remember { mutableStateOf(emptySet<String>()) }
    val request = requests.firstOrNull { r -> r.files.any { it.id !in later } } ?: return
    val library = HubService.current.collectAsState().value?.library ?: return
    fun answer(yes: Boolean) {
        var done = 0
        request.files.forEach { o -> runCatching { if (yes) library.accept(o.id, "host") else library.decline(o.id, "host") }.onSuccess { done++ } }
        if (yes && done > 0) {
            dev.nostafobic.prism.design.PrismHaptics.confirm(view)
            toast.show(if (done == 1) "Receiving ${request.files.first().name}. It's saved in Received." else "Receiving $done files. They're saved in Received.")
        } else if (!yes) { dev.nostafobic.prism.design.PrismHaptics.tick(view); toast.show("Declined") }
    }
    val count = request.files.size
    GlassDialog({ later = later + request.files.map { it.id } }, if (count == 1) "Receive a file?" else "Receive $count files?", actions = {
        GlassButton("Later", { later = later + request.files.map { it.id } }, kind = ButtonKind.Quiet)
    }) { IncomingRequestContent(request, accept = { answer(true) }, decline = { answer(false) }) }
}

/** What the pop-up asks: who, what, how big, and Decline or Accept side by side. */
@Composable
internal fun IncomingRequestContent(request: IncomingRequest, accept: () -> Unit, decline: () -> Unit) {
    val context = LocalContext.current
    val count = request.files.size
    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
            PrismIcon(R.drawable.ic_download, null, size = 22.dp, tint = PrismColors.Silver)
            Note("${request.fromName.ifBlank { "A paired device" }} wants to send you ${if (count == 1) "this" else "these"} · " +
                Formatter.formatShortFileSize(context, request.bytes), modifier = Modifier.weight(1f))
        }
        Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xs)) {
            request.files.take(5).forEach { o ->
                Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
                    PrismText(o.name, Modifier.weight(1f), style = Prism.type.body, maxLines = 1)
                    PrismText(Formatter.formatShortFileSize(context, o.size), style = Prism.type.caption, color = PrismColors.Muted)
                }
            }
            if (count > 5) Note("and ${count - 5} more")
        }
        ButtonRow {
            GlassButton("Decline", decline, Modifier.weight(1f), kind = ButtonKind.Danger)
            GlassButton("Accept", accept, Modifier.weight(1f), icon = R.drawable.ic_download, kind = ButtonKind.Primary)
        }
        Note("Only devices you paired with a code can ask. Accepted files go to Received.")
    }
}
