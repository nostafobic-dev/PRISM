package dev.nostafobic.prism

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    val running: Boolean = false,
    val ready: Boolean = false,
    val error: String = "",
    val urls: List<String> = emptyList(),
    val peers: List<HubPeer> = emptyList(),
    val files: List<HubItem> = emptyList(),
    val offers: List<OfferRow> = emptyList(),
    val notice: String = "",
    val fingerprint: String = "",
    val broadcastTitle: String = "",
    val broadcastFiles: Int = 0,
    /** A live screen cast is running (N-28). */
    val broadcastScreen: Boolean = false,
    val viewers: Int = 0,
    val port: Int = 7743,
    val clips: List<HubBoard.Clip> = emptyList(),
)

/** Immutable view of a [FileOffer] so changes are detected by value. */
internal data class OfferRow(val id: String, val name: String, val size: Long, val fromId: String, val fromName: String,
    val toId: String, val toName: String, val status: String, val offset: Long = 0, val saved: String = "", val saveError: String = "",
    val auto: Boolean = false)

/** A code shown on the phone. Status always comes from the server ticket (F-02 §2.5). */
internal data class TicketUi(val scope: String, val label: String, val code: String, val ttlMs: Long, val issuedAt: Long,
    val rotate: Boolean = false)

/** What the document picker was opened for; saved so a recreated activity keeps a private file private (F-02 §2.7). */
internal data class PickerRequest(val send: Boolean, val private: Boolean, val recipient: String) {
    fun encode() = listOf(if (send) "send" else "library", private.toString(), recipient).joinToString("|")
    companion object {
        fun decode(text: String?): PickerRequest? = text?.split('|')?.takeIf { it.size == 3 }?.let {
            PickerRequest(it[0] == "send", it[1].toBoolean(), it[2])
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class HubViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    val runtime: StateFlow<HubRuntime?> = HubService.current

    val snapshot: StateFlow<HubSnapshot> = runtime.flatMapLatest { hub ->
        if (hub == null) flowOf(HubSnapshot())
        else flow {
            while (true) {
                emit(read(hub))
                delay(1_500)
            }
        }.flowOn(Dispatchers.IO)
    }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HubSnapshot())

    val nearby: StateFlow<NearbyState> = runtime.flatMapLatest { HubService.nearby?.states ?: flowOf(NearbyState()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NearbyState())

    /** The receiving side of the native link (Fast transfer, beta). */
    val link: StateFlow<LinkUi> = runtime.flatMapLatest { it?.receiver?.states ?: flowOf(LinkUi()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LinkUi())
    val receiver: LinkReceiver? get() = runtime.value?.receiver

    private val ticketFlow = MutableStateFlow<TicketUi?>(null)
    val ticket: StateFlow<TicketUi?> = ticketFlow.asStateFlow()
    private val messageFlow = MutableStateFlow("")
    val message: StateFlow<String> = messageFlow.asStateFlow()
    private val busyFlow = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = busyFlow.asStateFlow()

    var picker: PickerRequest?
        get() = PickerRequest.decode(saved["picker"])
        set(value) { saved["picker"] = value?.encode() }

    private fun read(hub: HubRuntime): HubSnapshot {
        val broadcast = hub.broadcast.current
        return HubSnapshot(
            running = true,
            ready = hub.tls != null,
            error = hub.startingError,
            urls = hub.urls,
            peers = hub.access.peers().filter { it.id != "host" },
            files = hub.library.list("host").filter { it.owner == null },
            offers = hub.library.offered("host").map {
                OfferRow(it.id, it.name, it.size, it.from.id, it.from.name, it.to.id, it.to.name, it.status, it.offset, it.saved, it.saveError, it.auto)
            },
            notice = hub.hostNotice(),
            fingerprint = hub.tls?.fingerprint.orEmpty(),
            broadcastTitle = broadcast?.title.orEmpty(),
            broadcastFiles = broadcast?.items?.size ?: 0,
            broadcastScreen = broadcast?.live == true,
            viewers = if (broadcast == null) 0 else hub.broadcast.activeViewers(),
            port = hub.port,
            clips = hub.board.list(),
        )
    }

    fun say(text: String) { messageFlow.value = text }

    /** Runs [action] off the main thread with one busy flag and a friendly error. */
    fun work(action: suspend (HubRuntime) -> String) {
        val hub = runtime.value ?: return say("Start the hub first.")
        if (busyFlow.value) return
        busyFlow.value = true; messageFlow.value = ""
        viewModelScope.launch {
            try { messageFlow.value = withContext(Dispatchers.IO) { action(hub) } }
            catch (e: Exception) { messageFlow.value = userError(e) }
            finally { busyFlow.value = false }
        }
    }

    fun pairingCode() {
        val hub = runtime.value ?: return
        val t = hub.access.issue("pair")
        ticketFlow.value = TicketUi("pair", "Pairing code", t.code, t.ttlMs, System.currentTimeMillis())
    }

    /** Shows the current code for a private file, or a new one when [replace] is set. */
    fun fileCode(item: HubItem, replace: Boolean) {
        val hub = runtime.value ?: return
        runCatching { hub.library.fileCode(item.id, replace) }.onSuccess { t ->
            ticketFlow.value = TicketUi(fileScope(item.id), item.name, t.code, t.ttlMs, System.currentTimeMillis() - (t.ttlMs - t.remaining(System.currentTimeMillis())), rotate = true)
        }.onFailure { say(userError(it)) }
    }

    /** Called by the open code sheet when its code expires unused: a fresh code with a short grace for the old one. */
    fun rotate(ticket: TicketUi) {
        val hub = runtime.value ?: return
        if (ticketFlow.value != ticket || !ticket.rotate) return
        val itemId = ticket.scope.removePrefix("file:")
        runCatching { hub.library.fileCode(itemId, replace = true, rotate = true) }.onSuccess { t ->
            ticketFlow.value = ticket.copy(code = t.code, ttlMs = t.ttlMs, issuedAt = System.currentTimeMillis())
        }
    }

    fun status(ticket: TicketUi): CodeStatus = runtime.value?.access?.status(ticket.scope, ticket.code) ?: CodeStatus.Expired
    fun failure(ticket: TicketUi): CodeFailure? = runtime.value?.access?.lastFailure(ticket.scope)

    /** Closing the sheet only hides it; the code stays valid until it expires (F-02 §2.3). */
    fun hideTicket() { ticketFlow.value = null }

    /** Explicit revoke from inside the sheet. */
    fun cancelCode(ticket: TicketUi) {
        runtime.value?.access?.cancel(ticket.scope)
        ticketFlow.value = ticket.copy(rotate = false)
    }

    fun picked(uri: Uri) {
        val request = picker ?: return
        picker = null
        work { hub ->
            val file = hub.selected(uri, request.private || request.send, if (request.send) "host" else null)
            if (!request.send) return@work "${file.name} is shared" + if (request.private) " privately. Show its code to let someone watch." else "."
            try {
                val (offer, code) = hub.library.offer(hub.access.host, request.recipient, "", "", 0, "", null, file)
                val name = hub.access.peers().firstOrNull { it.id == request.recipient }?.name.orEmpty()
                // The sheet reads this code's status by its real scope; "offer" alone matched nothing and showed Expired.
                ticketFlow.value = TicketUi("offer:${offer.id}", "Transfer code for $name", code.code, code.ttlMs, System.currentTimeMillis())
                "Offer sent. Give the transfer code to $name."
            } catch (e: Exception) { hub.library.remove(file.id); throw e }
        }
    }

    /** Receive screen open: take files from paired devices without a code (beta11). */
    fun autoAccept(on: Boolean) { runtime.value?.library?.autoAccept(on) }

    fun stopSharing(item: HubItem) { runtime.value?.library?.remove(item.id); say("Stopped sharing ${item.name}.") }
    fun saveCopy(item: HubItem) = work { hub -> "Saved ${hub.saveCopy(item.id).name} in Received." }
    fun saveReceived(offer: OfferRow, destination: Destination) = work { hub ->
        val f = hub.library.received(offer.id, "host")
        "Saved ${GrabFiles.publish(getApplication(), f.file, destination.copy(section = "Received"), f.name).name} in Received."
    }
    fun decline(offer: OfferRow) { runCatching { runtime.value?.library?.decline(offer.id, "host") }.onFailure { say(userError(it)) } }
    fun accept(offer: OfferRow, code: String): Boolean = runCatching { runtime.value?.library?.accept(offer.id, "host", code) }
        .onSuccess { say("Transfer accepted.") }.onFailure { say(userError(it)) }.isSuccess
    fun postClip(text: String): Boolean = runCatching { runtime.value?.board?.post(runtime.value!!.access.host, text) }
        .onFailure { say(userError(it)) }.isSuccess
    fun removeClip(id: String) { runCatching { runtime.value?.board?.remove(id, "host") } }

    fun revoke(peer: HubPeer) { runtime.value?.access?.revoke(peer.id); say("${peer.name} disconnected.") }
}
