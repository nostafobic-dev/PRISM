package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.told
import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything the Hub pages show, refreshed every 1.5 s only while something changed (audit F-08). */
internal data class HubSnapshot(
    /** 2.1.0 (371): the hub is opening or closing. While it closes, the rest stays as it was, so the page changes once. */
    val turn: HubTurn? = null,
    val running: Boolean = false,
    val ready: Boolean = false,
    val error: String = "",
    val urls: List<String> = emptyList(),
    /** 2.0.1 part 4 (item 18): "http://qefto.local:31125" while the hub has its name; empty otherwise. */
    val nameUrl: String = "",
    /** The addresses in [urls] that are on a VPN (373). */
    val vpnUrls: Set<String> = emptySet(),
    /** 2.1.1 (N-410): browsers get only https://, but on a VPN's address. */
    val encryptedOnly: Boolean = false,
    val peers: List<HubPeer> = emptyList(),
    val files: List<HubItem> = emptyList(),
    val offers: List<OfferRow> = emptyList(),
    val fingerprint: String = "",
    val broadcastTitle: String = "",
    val broadcastFiles: Int = 0,
    /** A live screen cast is running (N-28). */
    val broadcastScreen: Boolean = false,
    val viewers: Int = 0,
    val port: Int = Preferences.HUB_PORT,
    val clips: List<HubBoard.Clip> = emptyList(),
)

/** Immutable view of a [FileOffer] so changes are detected by value. */
internal data class OfferRow(val id: String, val name: String, val size: Long, val fromId: String, val fromName: String,
    val toName: String, val status: String, val offset: Long = 0, val saved: String = "", val saveError: String = "",
    val auto: Boolean = false)

@OptIn(ExperimentalCoroutinesApi::class)
internal class HubViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    val runtime: StateFlow<HubRuntime?> = HubService.current

    /** The hub as it was last read; empty while it's off. */
    @Volatile private var last = HubSnapshot()

    val snapshot: StateFlow<HubSnapshot> = combine(runtime, HubService.switch) { hub, now -> hub to now }.flatMapLatest { (hub, now) ->
        when {
            now.turn == HubTurn.Stopping || now.restart -> flowOf(last.copy(turn = now.turn))
            hub == null -> flowOf(HubSnapshot(turn = now.turn, error = now.error).also { last = it.copy(turn = null) })
            else -> flow {
                while (true) {
                    emit(read(hub).also { last = it })
                    delay(1_500)
                }
            }.flowOn(Dispatchers.IO)
        }
    }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HubSnapshot())

    private val messageFlow = MutableStateFlow("")
    val message: StateFlow<String> = messageFlow.asStateFlow()
    private val busyFlow = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = busyFlow.asStateFlow()

    private fun read(hub: HubRuntime): HubSnapshot {
        val broadcast = hub.broadcast.current
        return HubSnapshot(
            running = true,
            ready = hub.tls != null,
            error = hub.startingError,
            urls = hub.urls,
            nameUrl = hub.nameUrl.orEmpty(),
            vpnUrls = hub.vpnUrls,
            encryptedOnly = hub.encryptedOnly,
            peers = hub.access.peers().filter { it.id != "host" }.sortedBy { !it.here },
            files = hub.library.list("host").filter { it.owner == null },
            offers = hub.library.offered("host").map {
                OfferRow(it.id, it.name, it.size, it.from.id, it.from.name, it.to.name, it.status, it.offset, it.saved, it.saveError, it.auto)
            },
            fingerprint = hub.tls?.fingerprint.orEmpty(),
            broadcastTitle = broadcast?.title.orEmpty(),
            broadcastFiles = broadcast?.items?.size ?: 0,
            broadcastScreen = broadcast?.live == true,
            viewers = if (broadcast == null) 0 else hub.broadcast.activeViewers(),
            port = hub.port,
            clips = hub.board.list("host"),
        )
    }

    fun say(text: String) { messageFlow.value = text }

    /** Runs [action] off the main thread with one busy flag and a friendly error. */
    fun work(action: suspend (HubRuntime) -> String) {
        val hub = runtime.value ?: return say(tr("Start the hub first."))
        if (busyFlow.value) return
        busyFlow.value = true; messageFlow.value = ""
        viewModelScope.launch {
            try { messageFlow.value = withContext(Dispatchers.IO) { action(hub) } }
            catch (e: Exception) { messageFlow.value = told(userError(e)) }
            finally { busyFlow.value = false }
        }
    }

    /** Puts [text] on the clipboard, for everyone or the devices ticked in [to]. */
    fun postClip(text: String, to: SendTo): Boolean = runCatching {
        runtime.value?.let { hub -> hub.board.post(hub.access.host, text, if (to.everyone) null else HubBoard.targets("host", to.ids, hub.access.peers())) }
    }.onFailure { say(told(userError(it))) }.isSuccess
    fun removeClip(id: String) { runCatching { runtime.value?.board?.remove(id, "host") } }
}
