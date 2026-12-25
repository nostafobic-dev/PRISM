package dev.nostafobic.qefto

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import dev.nostafobic.qefto.design.EmptyState
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.QeftoLazyPage
import dev.nostafobic.qefto.ui.shell.SubTabs
import kotlinx.coroutines.flow.StateFlow

/** Transfers' views: everything, or one kind of send. */
internal enum class TransferView(private val called: String, val side: CardSide?) {
    All(msg("All"), null), Sending(msg("Sending"), CardSide.Sending), Receiving(msg("Receiving"), CardSide.Receiving), Backup(msg("Backup"), CardSide.Backup);

    val shown get() = tr(called)
}

/**
 * Transfers (2.1.1 part 3, N-407): everything on its way on every side, a card for each send, opened from the top bar's
 * marks. What didn't go counts as looked at while this is on screen, so the mark lets it go. 2.2.0: its views are changed
 * by the switch or a sideways swipe, as Settings' are.
 */
@Composable
internal fun TransfersPage(downloads: StateFlow<List<DownloadJob>>, go: (Destination) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val all by remember { Transfers.cards(context, Jobs.all(context, downloads)) }.collectAsState(null)
    TransfersPage(all, go, back)
}

/** [all]: null until they're read, so an empty page isn't said to be. */
@Composable
internal fun TransfersPage(all: List<SendCard>?, go: (Destination) -> Unit, back: () -> Unit) {
    var view by rememberSaveable { mutableStateOf(TransferView.All) }
    val cards = all.orEmpty()
    LaunchedEffect(all) { all?.let(Transfers::look) }
    // Each view's place, kept while a send is open over it.
    val lists = TransferView.entries.associateWith { rememberLazyListState() }
    CardPages(cards, go) { open ->
        SubTabs(TransferView.entries.map { it to it.shown }, view, { view = it }, swipe = true) { of ->
            QeftoLazyPage(state = lists.getValue(of)) {
                item(key = "title") { LargeTitle(tr("Transfers"), onBack = back) }
                val shown = cards.filter { of.side == null || it.side == of.side }
                if (shown.isEmpty() && all != null) item(key = "none") {
                    Box(Modifier.animateItem()) { EmptyState(R.drawable.ic_transfers, tr("Nothing here"), tr("What you send, receive and back up shows here")) }
                }
                sendCards(shown, open)
            }
        }
    }
}
