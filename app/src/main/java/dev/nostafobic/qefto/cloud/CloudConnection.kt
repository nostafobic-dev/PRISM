// Cloud › the link to Telegram: health and the account photo's mark, the phone's network, reconnect,
// starting TDLib (app ID, parameters). Part of Cloud (Cloud.kt holds its state); see docs/SKELETON.md › 4.

package dev.nostafobic.qefto.cloud

import android.os.Build
import dev.nostafobic.qefto.BuildConfig
import dev.nostafobic.qefto.QeftoLog
import dev.nostafobic.qefto.design.msg
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import java.io.File
import java.util.Locale
import dev.nostafobic.qefto.cloud.Cloud.Companion.STUCK_MS
import dev.nostafobic.qefto.cloud.Cloud.Companion.API_ID
import dev.nostafobic.qefto.cloud.Cloud.Companion.CONNECTED
import dev.nostafobic.qefto.cloud.Cloud.Companion.API_HASH
import dev.nostafobic.qefto.cloud.Cloud.Companion.DB_KEY

/**
 * Keeps [problem] up to date from the screen, the account, the phone's network and TDLib's link (beta28).
 * beta51: file data still moving counts as connected (the main connection can say Connecting while downloads go
 * on), and a link stuck for [STUCK_MS] is asked to reconnect at once instead of waiting for TDLib's next try.
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
internal fun Cloud.watchHealth() {
    val link = clientState
        .flatMapLatest { client ->
            client?.connection?.map { it to android.os.SystemClock.elapsedRealtime() }?.combine(client.traffic) { (state, since), heard -> Triple(state, since, heard) }
                ?: flowOf(null)
        }
        .transformLatest { now ->
            when (now?.first) {
                is TdApi.ConnectionStateWaitingForNetwork -> emit(CloudLink.NoNetwork)
                is TdApi.ConnectionStateConnecting, is TdApi.ConnectionStateConnectingToProxy -> {
                    val quiet = linkQuiet(now.second, now.third, android.os.SystemClock.elapsedRealtime())
                    if (quiet > 0) { emit(CloudLink.Fine); delay(quiet) }
                    emit(CloudLink.Stuck)
                    nudge("stuck for ${STUCK_MS / 1000} s")
                }
                else -> emit(CloudLink.Fine)
            }
        }
    scope.launch {
        combine(phaseState, profileState, endedState, onlineState, link) { phase, profile, ended, online, l -> listOf(phase, profile != null, ended, online, l) }
            .combine(blockedState) { (phase, signedIn, ended, online, l), blocked ->
                cloudProblem(phase as CloudPhase, signedIn as Boolean, ended as Boolean, online as Boolean, l as CloudLink, blocked)
            }.distinctUntilChanged().collect { p ->
                if (p != problemState.value) QeftoLog.i("cloud", "health: ${p?.label ?: "fine"}")
                problemState.value = p
            }
    }
}

/**
 * Asks TDLib to reconnect now (beta51). Telling it the network again starts a new network generation, which drops
 * its waiting time between tries. Not while it's connected, which would cut transfers that are working; at
 * most every 15 s unless [force]d.
 */
private fun Cloud.nudge(reason: String, force: Boolean = false): Boolean {
    val client = telegram ?: return false
    val state = client.connection.value
    if (state is TdApi.ConnectionStateReady || state is TdApi.ConnectionStateUpdating) return false
    val now = android.os.SystemClock.elapsedRealtime()
    if (!force && now - lastNudge < 15_000) return false
    lastNudge = now
    QeftoLog.i("cloud", "Reconnecting to Telegram ($reason)")
    client.fire(TdApi.SetNetworkType(networkType))
    return true
}

/**
 * The Reconnect button (beta51): reconnects to Telegram at once, and opens the cloud again when opening it had
 * failed. False when QEFTO is already connected (nothing to do).
 */
fun Cloud.reconnect(): Boolean {
    if (telegram == null) { resume(); return telegram != null }
    if (phaseState.value is CloudPhase.Failed) { retry(); return true }
    return nudge("Reconnect pressed", force = true)
}

/**
 * QEFTO came back to the screen (beta51): a link shown as not connected tries again now. One that's only starting
 * to connect is left alone (a nudge would restart it); the 20 s check still catches it.
 */
fun Cloud.onForeground() {
    val shown = problemState.value
    if (shown == CloudProblem.NoConnection || shown == CloudProblem.Paused) nudge("back in Qefto")
}

/** Follows the phone's network, for [problem] and so TDLib reconnects as soon as one comes back (beta28). */
internal fun Cloud.watchNetwork() {
    val manager = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return
    fun update(online: Boolean, type: TdApi.NetworkType) {
        if (online != onlineState.value) QeftoLog.i("cloud", "network: ${if (online) "back" else "lost"}")
        onlineState.value = online
        if (type.javaClass != networkType.javaClass) {
            networkType = type
            telegram?.fire(TdApi.SetNetworkType(type))
        }
    }
    runCatching {
        val now = manager.activeNetwork
        val caps = now?.let { manager.getNetworkCapabilities(it) }
        update(now != null, if (now == null) TdApi.NetworkTypeNone() else typeOf(caps))
    }
    runCatching {
        // rc32: kept, so a removed account lets go of it (Cloud.close).
        networkCallback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) = update(true, typeOf(manager.getNetworkCapabilities(network)))
            override fun onCapabilitiesChanged(network: android.net.Network, caps: android.net.NetworkCapabilities) = update(true, typeOf(caps))
            override fun onLost(network: android.net.Network) = update(false, TdApi.NetworkTypeNone())
            // beta51 (owner's log on HyperOS): the phone cuts QEFTO's connections while it's in the background.
            // Android says so here; once it lets QEFTO back online, TDLib is asked to reconnect at once.
            override fun onBlockedStatusChanged(network: android.net.Network, blocked: Boolean) {
                if (blocked == blockedState.value) return
                blockedState.value = blocked
                QeftoLog.i("cloud", if (blocked) "network: blocked for Qefto by the phone" else "network: Qefto may use it again")
                if (!blocked) nudge("the phone let Qefto back online", force = true)
            }
        }
        manager.registerDefaultNetworkCallback(networkCallback!!)
    }.onFailure { QeftoLog.w("cloud", "Can't follow the network: ${it.javaClass.simpleName}") }
}

private fun Cloud.typeOf(caps: android.net.NetworkCapabilities?): TdApi.NetworkType = when {
    caps == null -> TdApi.NetworkTypeOther()
    caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> TdApi.NetworkTypeWiFi()
    caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> TdApi.NetworkTypeMobile()
    else -> TdApi.NetworkTypeOther()
}

/** Whether this build already has a Telegram app ID (from the build) or the user saved one. */
val Cloud.hasAppId get() = BuildConfig.TELEGRAM_API_ID != 0 || appSecrets.plain(API_ID) != null

/** Waits until the cloud is signed in and unlocked (for background work). False on timeout or when it needs the user. */
suspend fun Cloud.awaitReady(timeoutMs: Long): Boolean = kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
    phase.first { it is CloudPhase.Ready || it is CloudPhase.Off || it is CloudPhase.Failed || it is CloudPhase.Unlock || it is CloudPhase.Phone || it is CloudPhase.SignedOut }
} is CloudPhase.Ready

/** Resumes a session from a previous launch. Safe to call often. */
fun Cloud.resume() {
    // beta96: a transfer notice left from before QEFTO was closed goes (cut-off uploads come back once the cloud opens).
    CloudService.clearStale(context)
    if (secrets.plain(CONNECTED) == "1" && telegram == null) start()
}

/** Starts signing in. Asks for an app ID first when the build has none. */
fun Cloud.connect() {
    if (!hasAppId) { phaseState.value = CloudPhase.AppId(); return }
    start()
}

/** "Try again" after a failure: re-reads the cloud if Telegram is signed in, otherwise starts signing in. */
fun Cloud.retry() {
    val client = telegram
    if (client != null && client.auth.value is TdApi.AuthorizationStateReady) openCloud(client) else connect()
}

internal fun Cloud.openCloud(client: Telegram) {
    prepareJob?.cancel()
    prepareJob = scope.launch { prepare(client) }
}

fun Cloud.saveAppId(id: String, hash: String) {
    val number = id.trim().toIntOrNull()
    val clean = hash.trim().lowercase()
    if (number == null || number <= 0) { phaseState.value = CloudPhase.AppId(msg("The api_id is a number, like 1234567.")); return }
    if (!Regex("[0-9a-f]{32}").matches(clean)) { phaseState.value = CloudPhase.AppId(msg("The api_hash is 32 letters and digits (0–9, a–f).")); return }
    appSecrets.putPlain(API_ID, number.toString())
    appSecrets.putText(API_HASH, clean)
    start()
}

private fun Cloud.parameters(): TdApi.SetTdlibParameters {
    val dbKey = secrets.get(DB_KEY) ?: CloudCrypto.randomKey().also { secrets.put(DB_KEY, it) }
    return TdApi.SetTdlibParameters().apply {
        useTestDc = false
        // rc32 (N-305): one TDLib database per account; the first account's is where it always was.
        databaseDirectory = place.files(context, "tdlib").absolutePath
        filesDirectory = place.cache(context, "tdlib").absolutePath
        databaseEncryptionKey = dbKey
        useFileDatabase = true
        useChatInfoDatabase = true
        // QEFTO never keeps a local copy of the user's chats.
        useMessageDatabase = false
        useSecretChats = false
        apiId = if (BuildConfig.TELEGRAM_API_ID != 0) BuildConfig.TELEGRAM_API_ID else appSecrets.plain(API_ID)!!.toInt()
        apiHash = if (BuildConfig.TELEGRAM_API_ID != 0) BuildConfig.TELEGRAM_API_HASH else appSecrets.text(API_HASH).orEmpty()
        systemLanguageCode = Locale.getDefault().language.ifBlank { "en" }
        deviceModel = "Qefto · ${Build.MANUFACTURER} ${Build.MODEL}".take(64)
        systemVersion = "Android ${Build.VERSION.RELEASE}"
        applicationVersion = BuildConfig.VERSION_NAME
    }
}

internal fun Cloud.start() {
    if (telegram != null && telegram?.closed == false) return
    phaseState.value = CloudPhase.Starting
    // rc32 (N-306): a woken account counts as busy from now, so it isn't put back to sleep at the next check.
    busyAt = android.os.SystemClock.elapsedRealtime()
    val client = Telegram(::parameters)
    telegram = client
    authJob?.cancel()
    authJob = scope.launch {
        cleanup?.join()
        val heapBefore = android.os.Debug.getNativeHeapAllocatedSize()
        runCatching { client.start() }.onFailure {
            phaseState.value = CloudPhase.Failed(msg("Telegram's library couldn't start on this phone ({}).", it.javaClass.simpleName))
            if (telegram === client) telegram = null
            return@launch
        }
        // rc32 (N-306): what another account's client costs, in the beta log (a JVM test can't load TDLib, so the
        // owner's phone measures it): the native heap 15 s after it started, beside the others running.
        launch {
            delay(15_000)
            val running = Cloud.live().count { it.telegram != null }
            if (running > 1) QeftoLog.i("accounts", "account $accountId: Telegram client started, native heap " +
                "${(android.os.Debug.getNativeHeapAllocatedSize() - heapBefore) shr 20} MB more ($running clients running)")
        }
        // TDLib waits for a network instead of trying to connect while the phone has none (beta28).
        client.fire(TdApi.SetNetworkType(networkType))
        // Only this client's states drive the screen; a signed-out client can't pull it back to an old step.
        client.auth.collect { state -> if (state != null && telegram === client) onAuth(client, state) }
    }
}
