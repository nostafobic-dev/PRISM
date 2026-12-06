package dev.nostafobic.prism

import android.text.format.Formatter
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import dev.nostafobic.prism.design.CodeBoxes
import dev.nostafobic.prism.design.CopyButton
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassDialog
import dev.nostafobic.prism.design.GlassDivider
import dev.nostafobic.prism.design.GlassField
import dev.nostafobic.prism.design.GlassPanel
import dev.nostafobic.prism.design.GlassProgress
import dev.nostafobic.prism.design.LocalToast
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.SectionTitle
import kotlinx.coroutines.delay

/**
 * The joined phone's Fast transfer panel (native link, beta), shown in Nearby once this phone has joined a group:
 * receive what the other phone shares or sends, and send it files.
 */
@Composable
internal fun FastTransferPanel(owner: String, link: LinkUi, receiver: LinkReceiver?) {
    val context = LocalContext.current
    val toast = LocalToast.current
    var code by rememberSaveable { mutableStateOf("") }
    var asking by remember { mutableStateOf<LinkEntry?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) receiver?.send(uri) }
    LaunchedEffect(link.message) { if (link.message.isNotBlank()) { toast.show(link.message); receiver?.clearMessage() } }
    LaunchedEffect(link.paired, receiver) {
        // New offers from the other phone show up without a manual refresh.
        if (receiver != null) while (link.paired) { receiver.refresh(); delay(4_000) }
    }
    GlassPanel {
        SectionTitle("Fast transfer (beta)", if (link.paired) "Paired with the other phone at ${link.address}"
            else "Encrypted, both ways, no browser")
        if (!link.paired) {
            Note("On the other phone (the one that tapped Send) tap New pairing code, then enter it here. Both phones prove " +
                "they know the code without sending it; files then travel between the two phones only, over TLS 1.3.")
            GlassField(code, { code = it.take(12) }, label = "Pairing code", placeholder = "8 letters and numbers",
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters))
            GlassButton("Pair", { receiver?.pair(owner, code); code = "" }, kind = ButtonKind.Primary,
                enabled = !link.busy && receiver != null && LinkPake.normalize(code).length == 8)
            if (link.busy) GlassProgress(null)
            return@GlassPanel
        }
        PrismText("Receive", style = Prism.type.headline)
        if (link.entries.isEmpty()) Note("Nothing yet. On the other phone open Hub → Files and send a file to this phone, or share one with all paired devices.")
        val shown = link.entries.map { it.key }.toSet()
        link.entries.forEachIndexed { index, entry ->
            if (index > 0) GlassDivider()
            EntryRow(entry, link.transfers[entry.key], link.busy, Formatter.formatFileSize(context, entry.size), receiver) { asking = entry }
        }
        // Transfers whose file the other phone has since removed stay visible until dismissed.
        link.transfers.values.filter { !it.outgoing && it.key !in shown }.forEach { transfer ->
            GlassDivider()
            TransferRow(transfer, onCancel = null, onDismiss = { receiver?.dismiss(transfer.key) })
        }
        GlassDivider()
        PrismText("Send", style = Prism.type.headline)
        Note("Send a file to the other phone. It shows up there in Hub → Files; they accept it with the code shown here.")
        GlassButton("Choose a file to send", { picker.launch(arrayOf("*/*")) }, icon = R.drawable.ic_folder,
            kind = ButtonKind.Primary, enabled = !link.busy && receiver != null)
        link.transfers.values.filter { it.outgoing }.forEach { transfer ->
            GlassDivider()
            SentRow(transfer, Formatter.formatFileSize(context, transfer.size), receiver)
        }
        if (link.busy) GlassProgress(null)
        GlassDivider()
        GlassButton("Unpair", { receiver?.forget("Unpaired.") }, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Danger)
    }
    asking?.let { entry ->
        var typed by remember(entry.key) { mutableStateOf("") }
        val offer = entry.kind == "offer"
        GlassDialog(onDismiss = { asking = null }, title = if (offer) "Accept ${entry.name}?" else "Unlock ${entry.name}",
            actions = {
                GlassButton("Cancel", { asking = null }, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
                GlassButton(if (offer) "Accept" else "Unlock", { receiver?.accept(entry, typed); asking = null },
                    kind = ButtonKind.Primary, enabled = LinkPake.normalize(typed).length == 8)
            }) {
            Note(if (offer) "Enter the transfer code shown on the other phone. Nothing is received until you accept."
                else "This file is private. Enter the code shown on the other phone for this file.")
            GlassField(typed, { typed = it.take(12) }, label = if (offer) "Transfer code" else "File code",
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters))
        }
    }
}

@Composable
private fun EntryRow(entry: LinkEntry, transfer: LinkTransfer?, busy: Boolean, size: String, receiver: LinkReceiver?, ask: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
            Column(Modifier.weight(1f)) {
                PrismText(entry.name, style = Prism.type.body, maxLines = 2)
                Note(listOf(size, when (entry.state) {
                    "pending" -> "Sent to this phone · needs your approval"
                    "locked" -> "Private"
                    "waiting" -> "The sender is still uploading"
                    else -> if (entry.kind == "offer") "Sent to this phone" else "Shared"
                }).joinToString(" · "))
            }
            val running = transfer?.state == LinkTransfer.State.Running
            when {
                running -> Unit
                entry.state == "pending" -> GlassButton("Accept", ask, enabled = !busy)
                entry.state == "locked" -> GlassButton("Unlock", ask, enabled = !busy)
                entry.state == "ready" -> GlassButton(
                    when (transfer?.state) { LinkTransfer.State.Stopped -> "Resume"; LinkTransfer.State.Saved -> "Save again"; else -> "Save" },
                    { receiver?.save(entry) }, kind = if (transfer == null) ButtonKind.Primary else ButtonKind.Secondary)
            }
        }
        transfer?.let { TransferRow(it, onCancel = { receiver?.cancel(entry) }, onDismiss = { receiver?.dismiss(entry.key) }) }
    }
}

/** A file this phone is sending: the code to read out while it waits, then progress, then the result. */
@Composable
private fun SentRow(transfer: LinkTransfer, size: String, receiver: LinkReceiver?) {
    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        Column {
            PrismText(transfer.name, style = Prism.type.body, maxLines = 2)
            Note("$size · to the other phone")
        }
        when (transfer.state) {
            LinkTransfer.State.Waiting -> {
                CodeBoxes(transfer.code)
                CopyButton(transfer.code, Modifier.fillMaxWidth(), label = "Copy code")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                    Note("On the other phone: Hub → Files → Enter code. Sending starts as soon as it's accepted.", modifier = Modifier.weight(1f))
                    GlassButton("Cancel", { receiver?.cancelSent(transfer.key) }, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
                }
            }
            LinkTransfer.State.Stopped -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                Note(transfer.message, modifier = Modifier.weight(1f))
                if (receiver?.resumable(transfer.key) == true) GlassButton("Resume", { receiver.upload(transfer.key) })
                GlassButton("Dismiss", { receiver?.dismiss(transfer.key) }, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
            }
            else -> TransferRow(transfer, onCancel = { receiver?.cancelSent(transfer.key) }, onDismiss = { receiver?.dismiss(transfer.key) })
        }
    }
}

@Composable
private fun TransferRow(transfer: LinkTransfer, onCancel: (() -> Unit)?, onDismiss: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xs)) {
        if (transfer.state == LinkTransfer.State.Running) GlassProgress(transfer.fraction)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
            Note(transfer.detail, when (transfer.state) {
                LinkTransfer.State.Saved -> PrismColors.Mint
                LinkTransfer.State.Stopped -> PrismColors.Muted
                else -> PrismColors.White
            }, Modifier.weight(1f))
            if (transfer.state == LinkTransfer.State.Running && onCancel != null) GlassButton("Cancel", onCancel, kind = ButtonKind.Danger)
            else if (transfer.state != LinkTransfer.State.Running) GlassButton("Dismiss", onDismiss, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
        }
    }
}
