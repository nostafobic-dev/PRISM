package dev.nostafobic.qefto

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.GlassDivider
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoHaptics
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.RoundTick
import dev.nostafobic.qefto.design.Unfold
import dev.nostafobic.qefto.design.buttonFeedback
import dev.nostafobic.qefto.design.rememberButtonPress

/*
 * Hub › Share › Send: who gets the files (2.1.0, 371, the owner's pick B). One line on the page says it; a tap opens the
 * list: Everyone, then Qefto phones, then browsers, by name, so a device is always in the same place.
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
            to.isEmpty() -> "Nobody ticked"
            to.size == 1 -> senderName(to.single().id, to.single().name)
            else -> (if (everyone) "Everyone · " else "") + "${to.size} devices"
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
internal fun deviceKind(device: ShareDevice) = when { device.host -> "Runs the hub"; device.app -> "Qefto phone"; else -> "Browser" }

/** The list behind the page's Send to line. A device that leaves the hub folds away, one that joins comes in at its place. */
@Composable
internal fun SendToSheet(to: SendTo, devices: List<ShareDevice>, close: () -> Unit, change: (SendTo) -> Unit) {
    GlassDialog(onDismiss = close, title = "Send to", actions = { GlassButton("Done", close, kind = ButtonKind.Primary) }) {
        val here = devices.inOrder()
        // Everyone this list has shown, so a row is still there while it folds away.
        val seen = remember { mutableStateMapOf<String, ShareDevice>() }
        val opened = remember { here.map { it.id }.toSet() }
        LaunchedEffect(here) { here.forEach { seen[it.id] = it } }
        Column {
            WhoRow("Everyone", "Also devices that join later", R.drawable.ic_people, to.all(here)) { change(to.toggleAll()) }
            GlassDivider(Modifier.padding(vertical = QeftoSpace.xs))
            (here + seen.values.filter { old -> here.none { it.id == old.id } }).inOrder().forEach { device ->
                key(device.id) {
                    val present = here.any { it.id == device.id }
                    var shown by remember { mutableStateOf(device.id in opened) }
                    LaunchedEffect(present) { shown = present }
                    Unfold(shown, gap = 0.dp) {
                        WhoRow(senderName(device.id, device.name), deviceKind(device), if (device.host || device.app) R.drawable.ic_phone else R.drawable.ic_devices,
                            if (to.has(device)) ToggleableState.On else ToggleableState.Off) { if (present) change(to.toggle(device, here)) }
                    }
                }
            }
            Unfold(here.isEmpty(), gap = 0.dp) { Note("Nobody else is in the hub now.", modifier = Modifier.padding(QeftoSpace.m)) }
        }
    }
}

/** One line of the list, ticked anywhere on it. */
@Composable
private fun WhoRow(name: String, detail: String, icon: Int, state: ToggleableState, onClick: () -> Unit) {
    val view = LocalView.current
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(shape)
            .buttonFeedback(rememberButtonPress(source), shape, QeftoColors.White)
            .triStateToggleable(state, role = Role.Checkbox, interactionSource = source, indication = null) { QeftoHaptics.select(view); onClick() }
            .padding(horizontal = QeftoSpace.s, vertical = QeftoSpace.s),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).background(QeftoColors.Well, CircleShape), contentAlignment = Alignment.Center) {
            QeftoIcon(icon, null, size = 20.dp, tint = QeftoColors.Silver)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
            QeftoText(name, style = Qefto.type.headline, maxLines = 2)
            Note(detail)
        }
        RoundTick(state)
    }
}
