package dev.nostafobic.prism

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.WpsInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Wi-Fi Direct as two exclusive modes, like Send/Receive in file-sharing apps (audit F-01):
 * Idle → Hosting (Send) | Finding (Receive) → Joining → Joined. Every switch tears the previous mode
 * down and waits for the framework (or a 3 s timeout) before starting the next one.
 */
internal enum class LinkMode { Idle, Stopping, Hosting, Finding, Joining, Joined }

internal data class NearbyPeer(val name: String, val address: String)

internal data class NearbyState(
    val mode: LinkMode = LinkMode.Idle,
    val message: String = "",
    val peers: List<NearbyPeer> = emptyList(),
    /** Group owner's address when this phone joined someone else's group. */
    val owner: String = "",
    /** Group name and passphrase while hosting: iPhones and PCs can join these as a normal Wi-Fi network. */
    val groupName: String = "",
    val passphrase: String = "",
    val clients: Int = 0,
    /** The group's Wi-Fi band ("5 GHz", "2.4 GHz"), blank when the phone doesn't say. */
    val band: String = "",
) {
    val sending get() = mode == LinkMode.Hosting
    val receiving get() = mode in setOf(LinkMode.Finding, LinkMode.Joining, LinkMode.Joined)
}

/** The parts of WifiP2pManager the state machine needs. Callbacks report null on success or a reason code. */
internal interface P2pDriver {
    val supported: Boolean
    fun listen(events: P2pEvents)
    fun createGroup(done: (Int?) -> Unit)
    fun removeGroup(done: (Int?) -> Unit)
    fun discoverPeers(done: (Int?) -> Unit)
    fun stopPeerDiscovery(done: (Int?) -> Unit)
    fun cancelConnect(done: (Int?) -> Unit)
    fun connect(address: String, done: (Int?) -> Unit)
    fun groupInfo(done: (name: String, passphrase: String, clients: Int, frequency: Int) -> Unit)
    fun close()
}

internal interface P2pEvents {
    fun peers(found: List<NearbyPeer>)
    fun connection(formed: Boolean, owner: Boolean, ownerAddress: String)
    fun enabled(on: Boolean)
    fun lost()
}

/** Wi-Fi channel frequency (MHz) as the band people know. */
internal fun bandOf(frequency: Int): String = when (frequency) {
    in 2400..2500 -> "2.4 GHz"
    in 4900..5899 -> "5 GHz"
    in 5925..7125 -> "6 GHz"
    else -> ""
}

internal fun directReason(reason: Int?): String = when (reason) {
    WifiP2pManager.ERROR -> "Wi-Fi Direct hit an internal error. Turn Wi-Fi off and on, then try again."
    WifiP2pManager.P2P_UNSUPPORTED -> "This phone does not support Wi-Fi Direct."
    WifiP2pManager.BUSY -> "Wi-Fi Direct is busy. Wait a few seconds and try again."
    WifiP2pManager.NO_SERVICE_REQUESTS -> "Wi-Fi Direct has no active request."
    null -> ""
    else -> "Wi-Fi Direct failed (code $reason)."
}

internal class NearbyLinks(
    private val driver: P2pDriver,
    /** Runs [action] after [delayMs]; returns a canceller. */
    private val schedule: (delayMs: Long, action: () -> Unit) -> () -> Unit,
) : P2pEvents {
    private val flow = MutableStateFlow(NearbyState())
    val states: StateFlow<NearbyState> = flow.asStateFlow()
    val state get() = flow.value
    val supported get() = driver.supported
    private var generation = 0
    private var closed = false

    init { driver.listen(this) }

    private fun update(change: (NearbyState) -> NearbyState) { flow.value = change(flow.value) }

    /** Send: create a Direct group that the receiving phone joins. */
    @Synchronized fun startHosting() {
        if (state.mode == LinkMode.Hosting || closed) return
        if (!driver.supported) { update { it.copy(message = directReason(WifiP2pManager.P2P_UNSUPPORTED)) }; return }
        teardown {
            update { it.copy(mode = LinkMode.Hosting, message = "Starting a Direct group…") }
            val ticket = generation
            driver.createGroup { reason ->
                synchronized(this) {
                    if (ticket != generation || state.mode != LinkMode.Hosting) return@createGroup
                    if (reason != null) update { NearbyState(message = directReason(reason)) }
                    else {
                        update { it.copy(message = "Ready to send. On the other phone, open PRISM and tap Receive.") }
                        refreshGroup()
                    }
                }
            }
        }
    }

    /** Receive: look for a nearby phone that is sending. */
    @Synchronized fun startFinding() {
        if (state.receiving || closed) return
        if (!driver.supported) { update { it.copy(message = directReason(WifiP2pManager.P2P_UNSUPPORTED)) }; return }
        teardown {
            update { it.copy(mode = LinkMode.Finding, message = "Looking for nearby phones. Tap Send on the other phone.") }
            val ticket = generation
            driver.discoverPeers { reason ->
                synchronized(this) {
                    if (ticket == generation && reason != null && state.mode == LinkMode.Finding)
                        update { NearbyState(message = directReason(reason)) }
                }
            }
        }
    }

    @Synchronized fun connect(peer: NearbyPeer) {
        if (state.mode != LinkMode.Finding) return
        update { it.copy(mode = LinkMode.Joining, message = "Asking ${peer.name} to connect. Accept on the other phone.") }
        val ticket = generation
        driver.connect(peer.address) { reason ->
            synchronized(this) {
                if (ticket == generation && reason != null && state.mode == LinkMode.Joining)
                    update { it.copy(mode = LinkMode.Finding, message = directReason(reason)) }
            }
        }
    }

    /** Stops whichever mode is running and returns to Idle. */
    @Synchronized fun stop() {
        if (state.mode == LinkMode.Idle) return
        teardown { update { it.copy(message = "Stopped.") } }
    }

    /**
     * Stops discovery, pending connections and any group, then calls [next] once every callback has
     * returned or 3 s have passed, whichever comes first. Each call supersedes the previous one.
     */
    private fun teardown(next: () -> Unit) {
        val ticket = ++generation
        update { NearbyState(mode = LinkMode.Stopping, message = "Stopping…") }
        var pending = 3
        var finished = false
        var cancelTimeout: () -> Unit = {}
        fun done() {
            synchronized(this) {
                if (finished || ticket != generation) return
                finished = true
                cancelTimeout()
                update { NearbyState() }
                if (!closed) next()
            }
        }
        val step: (Int?) -> Unit = { synchronized(this) { pending--; if (pending == 0) done() } }
        cancelTimeout = schedule(TEARDOWN_TIMEOUT) { done() }
        driver.stopPeerDiscovery(step)
        driver.cancelConnect(step)
        driver.removeGroup(step)
    }

    private fun refreshGroup() {
        val ticket = generation
        driver.groupInfo { name, passphrase, clients, frequency ->
            synchronized(this) {
                if (ticket == generation && state.mode == LinkMode.Hosting)
                    update { it.copy(groupName = name, passphrase = passphrase, clients = clients, band = bandOf(frequency)) }
            }
        }
    }

    @Synchronized override fun peers(found: List<NearbyPeer>) {
        if (state.mode in setOf(LinkMode.Finding, LinkMode.Joining)) update { it.copy(peers = found) }
    }

    @Synchronized override fun connection(formed: Boolean, owner: Boolean, ownerAddress: String) {
        when {
            formed && owner && state.mode == LinkMode.Hosting -> refreshGroup()
            formed && !owner && state.mode in setOf(LinkMode.Finding, LinkMode.Joining) ->
                update { it.copy(mode = LinkMode.Joined, owner = ownerAddress, peers = emptyList(), message = "Connected. Open the sender's hub to continue.") }
            !formed && state.mode == LinkMode.Joined ->
                update { NearbyState(message = "Disconnected from the sender.") }
            !formed && state.mode == LinkMode.Hosting && state.clients > 0 -> {
                update { it.copy(clients = 0) }
                refreshGroup()
            }
        }
    }

    @Synchronized override fun enabled(on: Boolean) {
        if (!on && state.mode != LinkMode.Idle) {
            generation++
            update { NearbyState(message = "Wi-Fi Direct turned off. Turn on Wi-Fi to use Send or Receive.") }
        }
    }

    @Synchronized override fun lost() {
        if (state.mode != LinkMode.Idle) {
            generation++
            update { NearbyState(message = "Wi-Fi Direct disconnected. Try again.") }
        }
    }

    @Synchronized fun close() {
        if (closed) return
        closed = true
        generation++
        driver.stopPeerDiscovery {}
        driver.cancelConnect {}
        driver.removeGroup {}
        driver.close()
        flow.value = NearbyState()
    }

    companion object {
        const val TEARDOWN_TIMEOUT = 3_000L

        fun create(context: Context): NearbyLinks {
            val main = Handler(Looper.getMainLooper())
            return NearbyLinks(AndroidP2pDriver(context)) { delay, action ->
                val task = Runnable(action)
                main.postDelayed(task, delay)
                ({ main.removeCallbacks(task) })
            }
        }
    }
}

@SuppressLint("MissingPermission")
private class AndroidP2pDriver(private val context: Context) : P2pDriver {
    private val manager = context.getSystemService(WifiP2pManager::class.java)
    override val supported = manager != null && context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)
    private var events: P2pEvents? = null
    private var channel: WifiP2pManager.Channel? = null
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            val listener = events ?: return
            val ch = channel ?: return
            runCatching {
                when (intent.action) {
                    WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> listener.enabled(
                        intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1) == WifiP2pManager.WIFI_P2P_STATE_ENABLED,
                    )
                    WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> manager.requestPeers(ch) { list ->
                        listener.peers(list.deviceList.map { NearbyPeer(it.deviceName.ifBlank { "Android phone" }, it.deviceAddress) })
                    }
                    WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> manager.requestConnectionInfo(ch) { info: WifiP2pInfo? ->
                        listener.connection(
                            info?.groupFormed == true, info?.isGroupOwner == true,
                            info?.groupOwnerAddress?.hostAddress.orEmpty(),
                        )
                    }
                }
            }
        }
    }

    private fun channel(): WifiP2pManager.Channel? {
        if (!supported) return null
        channel?.let { return it }
        val created = manager.initialize(context, Looper.getMainLooper()) { channel = null; events?.lost() } ?: return null
        channel = created
        if (!registered) {
            val filter = IntentFilter().apply {
                addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
            }
            // System broadcasts still reach a non-exported receiver; other apps cannot spoof them (F-09).
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            registered = true
        }
        return created
    }

    private fun listener(done: (Int?) -> Unit) = object : WifiP2pManager.ActionListener {
        override fun onSuccess() = done(null)
        override fun onFailure(reason: Int) = done(reason)
    }

    private inline fun call(done: (Int?) -> Unit, block: (WifiP2pManager.Channel) -> Unit) {
        val ch = channel() ?: return done(WifiP2pManager.P2P_UNSUPPORTED)
        try { block(ch) } catch (_: Exception) { done(WifiP2pManager.ERROR) }
    }

    override fun listen(events: P2pEvents) { this.events = events }
    /**
     * Prefers a 5 GHz group: faster and less crowded than 2.4 GHz. If this phone, or the channel its Wi-Fi is
     * already on, can't do that, the framework's own choice is used instead (brief §10: prefer, don't require).
     */
    override fun createGroup(done: (Int?) -> Unit) = call(done) { ch ->
        val fast = runCatching {
            WifiP2pConfig.Builder().setNetworkName("DIRECT-" + secret(2) + "-PRISM").setPassphrase(secret(12))
                .setGroupOperatingBand(WifiP2pConfig.GROUP_OWNER_BAND_5GHZ).build()
        }.getOrNull()
        if (fast == null) manager.createGroup(ch, listener(done))
        else manager.createGroup(ch, fast, object : WifiP2pManager.ActionListener {
            override fun onSuccess() = done(null)
            override fun onFailure(reason: Int) {
                try { manager.createGroup(ch, listener(done)) } catch (_: Exception) { done(WifiP2pManager.ERROR) }
            }
        })
    }

    private val random = java.security.SecureRandom()
    private fun secret(length: Int) = CharArray(length) { "abcdefghjkmnpqrstuvwxyz23456789"[random.nextInt(31)] }.concatToString()
    override fun removeGroup(done: (Int?) -> Unit) = call(done) { manager.removeGroup(it, listener(done)) }
    override fun discoverPeers(done: (Int?) -> Unit) = call(done) { manager.discoverPeers(it, listener(done)) }
    override fun stopPeerDiscovery(done: (Int?) -> Unit) = call(done) { manager.stopPeerDiscovery(it, listener(done)) }
    override fun cancelConnect(done: (Int?) -> Unit) = call(done) { manager.cancelConnect(it, listener(done)) }

    override fun connect(address: String, done: (Int?) -> Unit) = call(done) {
        @Suppress("DEPRECATION")
        val config = WifiP2pConfig().apply { deviceAddress = address; wps.setup = WpsInfo.PBC; groupOwnerIntent = 0 }
        manager.connect(it, config, listener(done))
    }

    override fun groupInfo(done: (String, String, Int, Int) -> Unit) {
        val ch = channel() ?: return
        manager.requestGroupInfo(ch) { group ->
            done(group?.networkName.orEmpty(), group?.passphrase.orEmpty(), group?.clientList?.size ?: 0, group?.frequency ?: 0)
        }
    }

    override fun close() {
        if (registered) runCatching { context.unregisterReceiver(receiver) }
        registered = false
        channel?.close()
        channel = null
    }
}
