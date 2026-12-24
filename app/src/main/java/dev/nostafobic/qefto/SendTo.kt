package dev.nostafobic.qefto

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.GlassDivider
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.TickRow
import dev.nostafobic.qefto.design.TickRowIcon
import dev.nostafobic.qefto.design.Unfold
import dev.nostafobic.qefto.design.tr

/*
 * Hub › Share › Send and Clipboard (373): who gets it (2.1.0, 371, the owner's pick B). One line on the page says it; a tap
 * opens the list: Everyone, then Qefto phones, then browsers, by name, so a device is always in the same place.
 */

/** Everyone in the hub (devices that join later too), or only the ticked ones ([ids]). Nobody ticked is nobody. */
internal data class SendTo(val everyone: Boolean = true, val ids: Set<String> = emptySet()) {
    fun devices(here: List<ShareDevice>) = if (everyone) here else here.filter { it.id in ids }

    fun has(device: ShareDevice) = everyone || device.id in ids

    /** Everyone's own tick: on, off, or in between when only some are ticked. */
    fun all(here: List<ShareDevice>) = when {
        everyone -> ToggleableState.On
        devices(here).isEmpty() -> ToggleableState.Off
        else -> ToggleableState.Indeterminate
    }

    /** A tap on Everyone: everyone, or nobody if it was everyone. */
    fun toggleAll() = if (everyone) SendTo(false) else SendTo()

    /** A tap on [device]: the others stay as they are. With the last one ticked it's everyone again. */
    fun toggle(device: ShareDevice, here: List<ShareDevice>): SendTo {
        val before = if (everyone) here.map { it.id }.toSet() else ids
        val now = if (device.id in before) before - device.id else before + device.id
        return if (here.all { it.id in now }) SendTo() else SendTo(false, now)
    }

    /** The page's line: "Everyone · 3 devices", one device by its name, "2 devices" or "Nobody ticked". */
    fun words(here: List<ShareDevice>): String {
        val to = devices(here)
        return when {
            to.isEmpty() -> tr("Nobody ticked")
            to.size == 1 -> senderName(to.single().id, to.single().name)
            everyone -> tr("Everyone · {} devices", to.size)
            else -> tr("{} devices", to.size)
        }
    }

    companion object {
        val Saver = listSaver<SendTo, String>(save = { listOf(it.everyone.toString()) + it.ids }, restore = { SendTo(it.first().toBoolean(), it.drop(1).toSet()) })
    }
}

/** Qefto phones first, then browsers, each by name: the same order every time, whatever the hub's is. */
internal fun List<ShareDevice>.inOrder() = sortedWith(compareBy<ShareDevice> { !(it.host || it.app) }
    .thenBy(String.CASE_INSENSITIVE_ORDER) { senderName(it.id, it.name) }.thenBy { it.id })

/** What a device in the hub is. */
internal fun deviceKind(device: ShareDevice) = when { device.host -> tr("Runs the hub"); device.app -> tr("Qefto phone"); else -> tr("Browser") }

/** The list behind the page's Send to line. A device that leaves the hub folds away, one that joins comes in at its place. */
@Composable
internal fun SendToSheet(to: SendTo, devices: List<ShareDevice>, close: () -> Unit, change: (SendTo) -> Unit) {
    GlassDialog(onDismiss = close, title = tr("Send to"), actions = { GlassButton(tr("Done"), close, kind = ButtonKind.Primary) }) {
        val here = devices.inOrder()
        // Everyone this list has shown, so a row is still there while it folds away.
        val seen = remember { mutableStateMapOf<String, ShareDevice>() }
        val opened = remember { here.map { it.id }.toSet() }
        LaunchedEffect(here) { here.forEach { seen[it.id] = it } }
        Column {
            TickRow(tr("Everyone"), tr("Also devices that join later"), to.all(here), { change(to.toggleAll()) }) { TickRowIcon(R.drawable.ic_people) }
            GlassDivider(Modifier.padding(vertical = QeftoSpace.xs))
            (here + seen.values.filter { old -> here.none { it.id == old.id } }).inOrder().forEach { device ->
                key(device.id) {
                    val present = here.any { it.id == device.id }
                    var shown by remember { mutableStateOf(device.id in opened) }
                    LaunchedEffect(present) { shown = present }
                    Unfold(shown, gap = 0.dp) {
                        TickRow(senderName(device.id, device.name), deviceKind(device), if (to.has(device)) ToggleableState.On else ToggleableState.Off,
                            { if (present) change(to.toggle(device, here)) }) { TickRowIcon(if (device.host || device.app) R.drawable.ic_phone else R.drawable.ic_devices) }
                    }
                }
            }
            Unfold(here.isEmpty(), gap = 0.dp) { Note(tr("Nobody else is in the hub now."), modifier = Modifier.padding(QeftoSpace.m)) }
        }
    }
}
