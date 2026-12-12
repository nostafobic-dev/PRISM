package dev.nostafobic.prism.cloud

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.LruCache
import android.util.Size
import dev.nostafobic.prism.BuildConfig
import dev.nostafobic.prism.CrashLog
import dev.nostafobic.prism.PrismLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.withPermit
import dev.nostafobic.prism.GrabFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale

/** Where the Cloud tab is in its setup, or that it's ready. */
sealed interface CloudPhase {
    /** Never connected on this phone. */
    data object Off : CloudPhase
    data class AppId(val error: String = "") : CloudPhase
    data object Starting : CloudPhase
    data class Phone(val error: String = "") : CloudPhase
    data class Code(val phone: String, val via: String, val error: String = "") : CloudPhase
    data class Password(val hint: String, val error: String = "") : CloudPhase
    data class Email(val error: String = "") : CloudPhase
    data class EmailCode(val pattern: String, val error: String = "") : CloudPhase
    data class Qr(val link: String) : CloudPhase
    data object NoAccount : CloudPhase
    data class Preparing(val step: String) : CloudPhase
    data class NewPassphrase(val error: String = "") : CloudPhase
    data class Recovery(val key: String) : CloudPhase
    data class Unlock(val error: String = "") : CloudPhase
    data class Ready(val account: String) : CloudPhase
    data class Failed(val message: String) : CloudPhase
    /** Telegram ended this phone's session (beta28), from another device or by itself; the keys here are gone. */
    data class SignedOut(val reason: String) : CloudPhase
}

/**
 * Something wrong between PRISM and the user's Telegram (beta28), shown as a red mark on the account photo with
 * [label] where the username goes.
 */
enum class CloudProblem(val label: String) {
    SignedOut("Signed out"),
    Offline("Offline"),
    /** beta51: Android says PRISM's network is blocked (the phone's battery rules, usually in the background). */
    Paused("Phone paused"),
    NoConnection("No connection"),
    Error("Cloud error"),
}

/** How TDLib's link to Telegram is doing, for [cloudProblem]. */
internal enum class CloudLink { Fine, NoNetwork, Stuck }

/**
 * The problem to show on the account photo, if any (beta28). A session that ended wins; the rest only matter while an
 * account is signed in on this phone.
 */
internal fun cloudProblem(phase: CloudPhase, signedIn: Boolean, ended: Boolean, online: Boolean, link: CloudLink, blocked: Boolean = false): CloudProblem? = when {
    ended -> CloudProblem.SignedOut
    !signedIn -> null
    !online || link == CloudLink.NoNetwork -> CloudProblem.Offline
    blocked -> CloudProblem.Paused
    link == CloudLink.Stuck -> CloudProblem.NoConnection
    phase is CloudPhase.Failed -> CloudProblem.Error
    else -> null
}

/**
 * How much longer a link that's connecting can wait before it counts as stuck (beta51): [Cloud.STUCK_MS] from when
 * it started connecting ([since]) or file data last moved ([heard]), whichever is later.
 */
internal fun linkQuiet(since: Long, heard: Long, now: Long): Long = Cloud.STUCK_MS - (now - maxOf(since, heard))

/** The signed-in Telegram account, for the profile button. */
data class CloudProfile(val name: String, val username: String, val photo: Bitmap? = null) {
    /** "@username", or the name when the account has no username. */
    /** The username without "@" (beta26, owner), or the name. */
    val handle get() = username.ifBlank { name }
}

/** The two spaces of PRISM Cloud: the main cloud, and the Safe behind its own lock. */
enum class CloudSpace { Cloud, Safe }

/** Where the Safe is: being looked for, not set up, locked, showing its new recovery key, or open. */
sealed interface SafePhase {
    data object Checking : SafePhase
    data object NotSetUp : SafePhase
    data class Working(val step: String) : SafePhase
    data class Recovery(val key: String) : SafePhase
    data class Locked(val error: String = "") : SafePhase
    data object Open : SafePhase
    data class Failed(val message: String) : SafePhase
}

/** One upload or download, for the transfers list. */
data class CloudTransfer(
    val id: String, val name: String, val upload: Boolean, val done: Long = 0, val total: Long = -1,
    val state: State = State.Waiting, val error: String = "",
    /** beta51: the file a download to open is for ([Cloud.transferKey]), so its row can show the progress. */
    val node: String = "",
    /** beta88: where a file is moving ("the Safe", "the cloud"): down here and up there, in one row. */
    val moveTo: String = "",
) {
    enum class State { Waiting, Running, Done, Failed }
    val fraction: Float? get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
}

/**
 * PRISM Cloud on this phone (decision N-31): signs in to the user's Telegram with TDLib, finds or creates the
 * private "PRISM Cloud" channel, unlocks the cloud's master key, and runs uploads and downloads one at a time.
 * Nothing goes to any server but Telegram's, and encrypted folders only send ciphertext.
 */
class Cloud private constructor(private val context: Context) {
    // An unexpected error in background cloud work must never close PRISM: it is recorded and shown instead (beta11).
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + kotlinx.coroutines.CoroutineExceptionHandler { _, e ->
        dev.nostafobic.prism.CrashLog.record(context, e, fatal = false)
        val message = friendly(e)
        if (safeState.value is SafePhase.Working) safeState.value = SafePhase.Failed(message)
        if (phaseState.value is CloudPhase.Preparing || phaseState.value == CloudPhase.Starting) phaseState.value = CloudPhase.Failed(message)
    })
    private val secrets = DeviceSecrets(context)
    private val phaseState = MutableStateFlow<CloudPhase>(if (secrets.plain(CONNECTED) == "1") CloudPhase.Starting else CloudPhase.Off)
    val phase: StateFlow<CloudPhase> = phaseState.asStateFlow()
    private val versionState = MutableStateFlow(0L)
    /** Changes whenever the folder tree does. */
    val version: StateFlow<Long> = versionState.asStateFlow()
    private val transferState = MutableStateFlow<List<CloudTransfer>>(emptyList())
    val transfers: StateFlow<List<CloudTransfer>> = transferState.asStateFlow()
    private val busyState = MutableStateFlow(false)
    /** A sign-in request is on its way to Telegram: the screen shows it and ignores a second tap. */
    val busy: StateFlow<Boolean> = busyState.asStateFlow()
    private val profileState = MutableStateFlow(savedProfile())
    /** The signed-in Telegram account (name, @username, photo), for the profile button. */
    val profile: StateFlow<CloudProfile?> = profileState.asStateFlow()

    private val clientState = MutableStateFlow<Telegram?>(null)
    private var telegram: Telegram? = null
        set(value) { field = value; clientState.value = value }
    private var authJob: Job? = null
    /** Opening the cloud after sign-in runs on its own, so a sign-out Telegram sends meanwhile is seen at once (beta28). */
    private var prepareJob: Job? = null
    /** A phone number typed while the sign-in was being reset (beta28); sent once Telegram asks for one. */
    @Volatile private var pendingPhone: String? = null
    /** The sign-in is being reset after the QR code (beta28): the phone step stays on screen meanwhile. */
    @Volatile private var restarting = false
    private val endedState = MutableStateFlow(false)
    private val onlineState = MutableStateFlow(true)
    /** beta51: Android has blocked PRISM's network (onBlockedStatusChanged), e.g. the phone's background battery rules. */
    private val blockedState = MutableStateFlow(false)
    @Volatile private var lastNudge = 0L
    private val problemState = MutableStateFlow<CloudProblem?>(null)
    /** What's wrong between PRISM and Telegram right now, for the red mark on the account photo (beta28). */
    val problem: StateFlow<CloudProblem?> = problemState.asStateFlow()
    /** The phone's network as TDLib was last told (beta28). Declared before init, which starts following it. */
    @Volatile private var networkType: TdApi.NetworkType = TdApi.NetworkTypeOther()
    /** Sign-out cleanup still running: a new sign-in waits for it, so the two never share TDLib's files. */
    private var cleanup: Job? = null
    private var backend: TelegramCloud? = null
    @Volatile var engine: CloudEngine? = null
        private set
    private var keychain: Keychain? = null
    private var pendingMaster: ByteArray? = null
    private var account = ""
    private val queue = Mutex()
    private var watcher: (() -> Unit)? = null
    private var saveJob: Job? = null
    // beta91: counted in bytes (they used to count pictures, so none was ever let go), now that previews are sharper.
    private val thumbs = object : LruCache<String, Bitmap>(48 * 1024 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount }
    private val safeThumbs = object : LruCache<String, Bitmap>(16 * 1024 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount }
    private val safeState = MutableStateFlow<SafePhase>(SafePhase.Checking)
    val safe: StateFlow<SafePhase> = safeState.asStateFlow()

    init {
        // The beta log follows the screens: their names, progress and errors only. Never the recovery key, the phone
        // number or the QR sign-in link that some screens carry.
        scope.launch {
            phaseState.collect { p ->
                val detail = when (p) {
                    is CloudPhase.Preparing -> p.step
                    is CloudPhase.Failed -> p.message
                    is CloudPhase.AppId -> p.error
                    is CloudPhase.Phone -> p.error
                    is CloudPhase.Code -> p.error
                    is CloudPhase.Password -> p.error
                    is CloudPhase.Email -> p.error
                    is CloudPhase.EmailCode -> p.error
                    is CloudPhase.NewPassphrase -> p.error
                    is CloudPhase.Unlock -> p.error
                    is CloudPhase.SignedOut -> p.reason
                    else -> ""
                }
                PrismLog.i("cloud", "screen: ${p.javaClass.simpleName}" + if (detail.isNotEmpty()) " · $detail" else "")
            }
        }
        watchHealth()
        watchNetwork()
        scope.launch {
            safeState.collect { p ->
                val detail = when (p) { is SafePhase.Working -> p.step; is SafePhase.Failed -> p.message; is SafePhase.Locked -> p.error; else -> "" }
                PrismLog.i("safe", "screen: ${p.javaClass.simpleName}" + if (detail.isNotEmpty()) " · $detail" else "")
            }
        }
    }
    @Volatile var safeEngine: CloudEngine? = null
        private set
    private var safeKeychain: Keychain? = null
    private var safeKey: ByteArray? = null
    private var pendingSafe: ByteArray? = null
    /**
     * Where uploads are prepared. beta57 (owner: a video uploaded in this session wouldn't play until PRISM restarted):
     * TDLib keeps the file an upload was sent from as the message's copy, and reads (ReadFilePart) only copies inside
     * its own documents folder; DeleteFile likewise forgets only those. From cloud-temp, outside it, every read of a
     * new upload failed ("File is not inside the cache") until TDLib rechecked at the next start. Inside it, a sent
     * part that PRISM then deletes is forgotten by DeleteFile and fetched from Telegram (missingCopy, beta50).
     */
    private val tempDir get() = File(context.cacheDir, "tdlib/documents/prism-upload").apply {
        mkdirs()
        File(context.cacheDir, "cloud-temp").takeIf { it.exists() }?.deleteRecursively()
    }

    /**
     * Keeps [problem] up to date from the screen, the account, the phone's network and TDLib's link (beta28).
     * beta51: file data still moving counts as connected (the main connection can say Connecting while downloads go
     * on), and a link stuck for [STUCK_MS] is asked to reconnect at once instead of waiting for TDLib's next try.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun watchHealth() {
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
                    if (p != problemState.value) PrismLog.i("cloud", "health: ${p?.label ?: "fine"}")
                    problemState.value = p
                }
        }
    }

    /**
     * Asks TDLib to reconnect now (beta51). Telling it the network again starts a new network generation, which drops
     * its waiting time between tries. Not while it's connected, which would cut transfers that are working; at
     * most every 15 s unless [force]d.
     */
    private fun nudge(reason: String, force: Boolean = false): Boolean {
        val client = telegram ?: return false
        val state = client.connection.value
        if (state is TdApi.ConnectionStateReady || state is TdApi.ConnectionStateUpdating) return false
        val now = android.os.SystemClock.elapsedRealtime()
        if (!force && now - lastNudge < 15_000) return false
        lastNudge = now
        PrismLog.i("cloud", "Reconnecting to Telegram ($reason)")
        client.fire(TdApi.SetNetworkType(networkType))
        return true
    }

    /**
     * The Reconnect button (beta51): reconnects to Telegram at once, and opens the cloud again when opening it had
     * failed. False when PRISM is already connected (nothing to do).
     */
    fun reconnect(): Boolean {
        if (telegram == null) { resume(); return telegram != null }
        if (phaseState.value is CloudPhase.Failed) { retry(); return true }
        return nudge("Reconnect pressed", force = true)
    }

    /**
     * PRISM came back to the screen (beta51): a link shown as not connected tries again now. One that's only starting
     * to connect is left alone (a nudge would restart it); the 20 s check still catches it.
     */
    fun onForeground() {
        val shown = problemState.value
        if (shown == CloudProblem.NoConnection || shown == CloudProblem.Paused) nudge("back in PRISM")
    }

    /** Follows the phone's network, for [problem] and so TDLib reconnects as soon as one comes back (beta28). */
    private fun watchNetwork() {
        val manager = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return
        fun update(online: Boolean, type: TdApi.NetworkType) {
            if (online != onlineState.value) PrismLog.i("cloud", "network: ${if (online) "back" else "lost"}")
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
            manager.registerDefaultNetworkCallback(object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) = update(true, typeOf(manager.getNetworkCapabilities(network)))
                override fun onCapabilitiesChanged(network: android.net.Network, caps: android.net.NetworkCapabilities) = update(true, typeOf(caps))
                override fun onLost(network: android.net.Network) = update(false, TdApi.NetworkTypeNone())
                // beta51 (owner's log on HyperOS): the phone cuts PRISM's connections while it's in the background.
                // Android says so here; once it lets PRISM back online, TDLib is asked to reconnect at once.
                override fun onBlockedStatusChanged(network: android.net.Network, blocked: Boolean) {
                    if (blocked == blockedState.value) return
                    blockedState.value = blocked
                    PrismLog.i("cloud", if (blocked) "network: blocked for PRISM by the phone" else "network: PRISM may use it again")
                    if (!blocked) nudge("the phone let PRISM back online", force = true)
                }
            })
        }.onFailure { PrismLog.w("cloud", "Can't follow the network: ${it.javaClass.simpleName}") }
    }

    private fun typeOf(caps: android.net.NetworkCapabilities?): TdApi.NetworkType = when {
        caps == null -> TdApi.NetworkTypeOther()
        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> TdApi.NetworkTypeWiFi()
        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> TdApi.NetworkTypeMobile()
        else -> TdApi.NetworkTypeOther()
    }

    /** Whether this build already has a Telegram app ID (from the build) or the user saved one. */
    val hasAppId get() = BuildConfig.TELEGRAM_API_ID != 0 || secrets.plain(API_ID) != null

    /** Waits until the cloud is signed in and unlocked (for background work). False on timeout or when it needs the user. */
    suspend fun awaitReady(timeoutMs: Long): Boolean = kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
        phase.first { it is CloudPhase.Ready || it is CloudPhase.Off || it is CloudPhase.Failed || it is CloudPhase.Unlock || it is CloudPhase.Phone || it is CloudPhase.SignedOut }
    } is CloudPhase.Ready

    /** Resumes a session from a previous launch. Safe to call often. */
    fun resume() {
        // beta96: a transfer notice left from before PRISM was closed goes (cut-off uploads come back once the cloud opens).
        CloudService.clearStale(context)
        if (secrets.plain(CONNECTED) == "1" && telegram == null) start()
    }

    /** Starts signing in. Asks for an app ID first when the build has none. */
    fun connect() {
        if (!hasAppId) { phaseState.value = CloudPhase.AppId(); return }
        start()
    }

    /** "Try again" after a failure: re-reads the cloud if Telegram is signed in, otherwise starts signing in. */
    fun retry() {
        val client = telegram
        if (client != null && client.auth.value is TdApi.AuthorizationStateReady) openCloud(client) else connect()
    }

    private fun openCloud(client: Telegram) {
        prepareJob?.cancel()
        prepareJob = scope.launch { prepare(client) }
    }

    fun saveAppId(id: String, hash: String) {
        val number = id.trim().toIntOrNull()
        val clean = hash.trim().lowercase()
        if (number == null || number <= 0) { phaseState.value = CloudPhase.AppId("The api_id is a number, like 1234567."); return }
        if (!Regex("[0-9a-f]{32}").matches(clean)) { phaseState.value = CloudPhase.AppId("The api_hash is 32 letters and digits (0–9, a–f)."); return }
        secrets.putPlain(API_ID, number.toString())
        secrets.putText(API_HASH, clean)
        start()
    }

    private fun parameters(): TdApi.SetTdlibParameters {
        val dbKey = secrets.get(DB_KEY) ?: CloudCrypto.randomKey().also { secrets.put(DB_KEY, it) }
        return TdApi.SetTdlibParameters().apply {
            useTestDc = false
            databaseDirectory = File(context.filesDir, "tdlib").absolutePath
            filesDirectory = File(context.cacheDir, "tdlib").absolutePath
            databaseEncryptionKey = dbKey
            useFileDatabase = true
            useChatInfoDatabase = true
            // PRISM never keeps a local copy of the user's chats.
            useMessageDatabase = false
            useSecretChats = false
            apiId = if (BuildConfig.TELEGRAM_API_ID != 0) BuildConfig.TELEGRAM_API_ID else secrets.plain(API_ID)!!.toInt()
            apiHash = if (BuildConfig.TELEGRAM_API_ID != 0) BuildConfig.TELEGRAM_API_HASH else secrets.text(API_HASH).orEmpty()
            systemLanguageCode = Locale.getDefault().language.ifBlank { "en" }
            deviceModel = "PRISM · ${Build.MANUFACTURER} ${Build.MODEL}".take(64)
            systemVersion = "Android ${Build.VERSION.RELEASE}"
            applicationVersion = BuildConfig.VERSION_NAME
        }
    }

    private fun start() {
        if (telegram != null && telegram?.closed == false) return
        phaseState.value = CloudPhase.Starting
        val client = Telegram(::parameters)
        telegram = client
        authJob?.cancel()
        authJob = scope.launch {
            cleanup?.join()
            runCatching { client.start() }.onFailure {
                phaseState.value = CloudPhase.Failed("Telegram's library couldn't start on this phone (${it.javaClass.simpleName}).")
                if (telegram === client) telegram = null
                return@launch
            }
            // TDLib waits for a network instead of trying to connect while the phone has none (beta28).
            client.fire(TdApi.SetNetworkType(networkType))
            // Only this client's states drive the screen; a signed-out client can't pull it back to an old step.
            client.auth.collect { state -> if (state != null && telegram === client) onAuth(client, state) }
        }
    }

    private fun describe(type: TdApi.AuthenticationCodeType?) = when (type) {
        is TdApi.AuthenticationCodeTypeTelegramMessage -> "in your Telegram app on another device"
        is TdApi.AuthenticationCodeTypeSms, is TdApi.AuthenticationCodeTypeSmsWord, is TdApi.AuthenticationCodeTypeSmsPhrase -> "by SMS"
        is TdApi.AuthenticationCodeTypeCall -> "by a phone call"
        is TdApi.AuthenticationCodeTypeFlashCall, is TdApi.AuthenticationCodeTypeMissedCall -> "as the last digits of a missed call"
        is TdApi.AuthenticationCodeTypeFragment -> "on Fragment"
        else -> "by Telegram"
    }

    private suspend fun onAuth(client: Telegram, state: TdApi.AuthorizationState) {
        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> if (!restarting) phaseState.value = CloudPhase.Starting
            // Signed in last time but Telegram asks for a number: the session is gone (beta28).
            is TdApi.AuthorizationStateWaitPhoneNumber -> if (secrets.plain(CONNECTED) == "1") sessionEnded(client) else {
                restarting = false
                val typed = pendingPhone
                pendingPhone = null
                busyState.value = false
                if (phaseState.value !is CloudPhase.Phone) phaseState.value = CloudPhase.Phone()
                if (typed != null) phone(typed)
            }
            is TdApi.AuthorizationStateWaitCode -> phaseState.value = CloudPhase.Code(state.codeInfo.phoneNumber, describe(state.codeInfo.type))
            is TdApi.AuthorizationStateWaitPassword -> phaseState.value = CloudPhase.Password(state.passwordHint.orEmpty())
            is TdApi.AuthorizationStateWaitEmailAddress -> phaseState.value = CloudPhase.Email()
            is TdApi.AuthorizationStateWaitEmailCode -> phaseState.value = CloudPhase.EmailCode(state.codeInfo.emailAddressPattern)
            // A new link every 30 s or so: only while the QR step is what the user chose (beta28).
            is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> if (!restarting) phaseState.value = CloudPhase.Qr(state.link)
            is TdApi.AuthorizationStateWaitRegistration -> phaseState.value = CloudPhase.NoAccount
            is TdApi.AuthorizationStateWaitPremiumPurchase -> phaseState.value = CloudPhase.Failed("Telegram asks for Premium to sign in with this number from a new app. Sign in once in Telegram's own app, then try again.")
            is TdApi.AuthorizationStateReady -> { busyState.value = false; endedState.value = false; secrets.putPlain(CONNECTED, "1"); openCloud(client) }
            // PRISM's own sign-outs let go of the client first, so a signed-in client logging out here means Telegram
            // ended the session: from another device's Devices list, or by itself (beta28).
            is TdApi.AuthorizationStateLoggingOut, is TdApi.AuthorizationStateClosing ->
                if (client.loggedOut && secrets.plain(CONNECTED) == "1") sessionEnded(client) else phaseState.value = CloudPhase.Preparing("Signing out")
            is TdApi.AuthorizationStateClosed -> if (telegram === client) when {
                client.loggedOut && secrets.plain(CONNECTED) == "1" -> sessionEnded(client)
                secrets.plain(CONNECTED) != "1" -> { telegram = null; phaseState.value = CloudPhase.Off }
                else -> { telegram = null; prepareJob?.cancel(); phaseState.value = CloudPhase.Failed("Telegram's library stopped. Tap Try again.") }
            }
        }
    }

    private fun authError(e: Throwable): String {
        val message = (e as? TelegramException)?.message.orEmpty()
        return when {
            "PHONE_NUMBER_INVALID" in message -> "That phone number isn't valid. Include the country code, like +880 1…"
            "PHONE_CODE_INVALID" in message -> "That code isn't right. Check it and try again."
            "PHONE_CODE_EXPIRED" in message -> "That code expired. Ask for a new one."
            "PASSWORD_HASH_INVALID" in message -> "That password isn't right."
            "PHONE_NUMBER_BANNED" in message -> "Telegram has banned this phone number."
            (e as? TelegramException)?.retryAfter != null -> "Too many tries. Wait ${durationWords(e.retryAfter!!)} and try again."
            message.isNotBlank() -> "Telegram says: ${message.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }}"
            else -> e.message ?: "Something went wrong."
        }
    }

    /** Words for any failure, including running out of memory while deriving a key. */
    private fun friendly(e: Throwable): String = when (e) {
        is OutOfMemoryError -> "This phone ran out of free memory while working on your keys. Close other apps and try again."
        else -> authError(e)
    }

    private fun durationWords(seconds: Int) = when {
        seconds < 90 -> "$seconds seconds"
        seconds < 5400 -> "${seconds / 60} minutes"
        else -> "${seconds / 3600} hours"
    }

    private fun act(block: suspend (Telegram) -> Unit, onError: (String) -> CloudPhase) {
        val client = telegram ?: return
        // One request at a time: a double tap (or Enter plus the button) can't send the same code twice.
        if (!busyState.compareAndSet(false, true)) return
        val started = phaseState.value
        scope.launch {
            try { block(client) }
            catch (e: Exception) {
                val now = phaseState.value
                // An error belongs to the step it was sent from. If Telegram has already moved on (the code was
                // accepted by an earlier request), a late "unexpected" error must not pull the screen back.
                val stale = now::class != started::class || "unexpected" in e.message.orEmpty().lowercase()
                if (!stale) phaseState.value = onError(authError(e))
            } finally { busyState.value = false }
        }
    }

    fun phone(number: String) {
        val client = telegram
        when {
            // Telegram doesn't take a phone number while a QR sign-in is pending, and keeps that state even after
            // PRISM closes (beta28): start the sign-in again and send the number once it asks for one.
            secrets.plain(CONNECTED) != "1" &&
                (client == null || restarting || client.auth.value is TdApi.AuthorizationStateWaitOtherDeviceConfirmation) -> {
                if (busyState.value) return
                pendingPhone = number
                busyState.value = true
                if (!restarting) restartSignIn()
            }
            else -> act({ it.send(TdApi.SetAuthenticationPhoneNumber(number.filter { c -> c.isDigit() || c == '+' }, null)) }) { CloudPhase.Phone(it) }
        }
    }
    fun code(code: String) {
        val current = phaseState.value as? CloudPhase.Code ?: return
        act({ it.send(TdApi.CheckAuthenticationCode(code.filter(Char::isLetterOrDigit))) }) { current.copy(error = it) }
    }
    fun password(password: String) {
        val current = phaseState.value as? CloudPhase.Password ?: return
        act({ it.send(TdApi.CheckAuthenticationPassword(password)) }) { current.copy(error = it) }
    }
    fun email(address: String) = act({ it.send(TdApi.SetAuthenticationEmailAddress(address.trim())) }) { CloudPhase.Email(it) }
    fun emailCode(code: String) {
        val current = phaseState.value as? CloudPhase.EmailCode ?: return
        act({ it.send(TdApi.CheckAuthenticationEmailCode(TdApi.EmailAddressAuthenticationCode(code.trim()))) }) { current.copy(error = it) }
    }
    fun qr() {
        if (restarting) return
        act({ it.send(TdApi.RequestQrCodeAuthentication(LongArray(0))) }) { CloudPhase.Phone(it) }
    }

    /** Back from the QR code to the phone number (beta28): Telegram's pending QR sign-in is dropped, not just hidden. */
    fun usePhoneInstead() {
        phaseState.value = CloudPhase.Phone()
        if (telegram?.auth?.value is TdApi.AuthorizationStateWaitOtherDeviceConfirmation) restartSignIn()
    }

    /**
     * Drops the sign-in in progress and starts a fresh one that asks for a phone number (beta28). Nobody is signed
     * in yet, so TDLib's half-made session is simply destroyed (no network needed); the phone step stays on screen.
     */
    private fun restartSignIn() {
        if (secrets.plain(CONNECTED) == "1") return
        PrismLog.i("cloud", "Starting the sign-in again for a phone number")
        restarting = true
        val client = telegram
        authJob?.cancel(); authJob = null
        telegram = null
        val previous = cleanup
        cleanup = scope.launch {
            previous?.join()
            runCatching { client?.send(TdApi.Destroy()) }
            kotlinx.coroutines.withTimeoutOrNull(15_000) { client?.auth?.first { it is TdApi.AuthorizationStateClosed } }
            File(context.filesDir, "tdlib").deleteRecursively()
            File(context.cacheDir, "tdlib").deleteRecursively()
        }
        start()
        phaseState.value = CloudPhase.Phone()
    }

    // ---------------------------------------------------------------------------------------------
    // Channel and keys
    // ---------------------------------------------------------------------------------------------

    private suspend fun prepare(client: Telegram) {
        try {
            // The channel this phone used last time: the saved cloud key belongs to it.
            val previousChannel = secrets.plain(CHANNEL)?.toLongOrNull()
            val stored = secrets.get(MASTER)
            PrismLog.i("cloud", "Opening the cloud · channel known: ${previousChannel != null} · key saved: ${stored != null}")
            // Root of "couldn't read your cloud's key" (beta15): right after it starts, Telegram's library is still
            // connecting and, keeping no messages on the phone, knows nothing about the channel yet, so early answers
            // are errors or empty. Wait until it's connected and caught up; offline, go on after 20 s.
            phaseState.value = CloudPhase.Preparing("Connecting to Telegram")
            val connected = kotlinx.coroutines.withTimeoutOrNull(20_000) { client.connection.first { it is TdApi.ConnectionStateReady } } != null
            PrismLog.i("cloud", if (connected) "Telegram is connected" else "Telegram isn't connected after 20 s (${client.connection.value?.javaClass?.simpleName}); going on")
            phaseState.value = CloudPhase.Preparing("Finding your PRISM Cloud")
            val me = client.send(TdApi.GetMe())
            account = listOf(me.firstName, me.lastName).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "your account" }
            loadProfile(client, me)
            var createdNow = false
            val search = findChannel(client, previousChannel, connected)
            PrismLog.i("cloud", "Channel search: $search")
            val chat = when (val choice = channelChoice(search, previousChannel, stored != null)) {
                is ChannelChoice.Use -> choice.chat
                ChannelChoice.CantReach -> {
                    phaseState.value = CloudPhase.Failed("PRISM couldn't reach your PRISM Cloud channel just now. Your files are safe. Check your connection and tap Try again.")
                    return
                }
                ChannelChoice.Create -> {
                    phaseState.value = CloudPhase.Preparing("Creating your private PRISM Cloud channel")
                    createdNow = true
                    createChannel(client).also { PrismLog.i("cloud", "Created a new PRISM Cloud channel") }
                }
            }
            secrets.putPlain(CHANNEL, chat.toString())
            // Keep the channel open: in channels, Telegram sends updates (other phones' uploads) only for open chats.
            runCatching { client.send(TdApi.OpenChat(chat)) }
            backend = TelegramCloud(client, chat, me.isPremium)
            var found: Keychain? = null
            var problem: Exception? = null
            // With this channel's key already on the phone, one short look is enough (offline, Telegram holds requests
            // until it's back); otherwise look a few times, as Telegram can answer slowly or partly right after it starts.
            val fallback = stored != null && previousChannel == chat
            for (attempt in 0 until if (createdNow || fallback) 1 else 4) {
                if (attempt > 0) { phaseState.value = CloudPhase.Preparing("Reading your cloud's key"); delay(1500L * attempt) }
                found = try { readKeychain(backend!!, if (fallback) 12_000 else 30_000) }
                    catch (e: CancellationException) { throw e } catch (e: Exception) { problem = e; null }
                if (found != null) break
            }
            keychain = found
            PrismLog.i("cloud", if (found != null) "Key message read" else "Key message not read: ${problem?.let { it.javaClass.simpleName + " " + it.message } ?: "none in the channel"}")
            // Empty only when just made, or when nothing about it is known here and Telegram, connected, confirms it has
            // no messages. An unloaded chat's "last message" is empty too, which once offered a new passphrase.
            val known = previousChannel == chat && (stored != null || secrets.text(KEYCHAIN_SEEN) != null || secrets.plain(KEYCHAIN_AT) != null)
            val emptyChannel = createdNow || (found == null && !known && connected && channelIsEmpty(client, chat))
            val step = keyStep(found, seenKeychain(), stored != null, previousChannel == chat, emptyChannel)
            PrismLog.i("cloud", "Decision: $step (empty: $emptyChannel, known: $known)")
            when (step) {
                KeyStep.Open -> {
                    if (found == null) {
                        // Telegram didn't hand over the key message, but this phone already holds this cloud's key (beta13).
                        // Not recorded in the error report: it keeps one error, and a real crash matters more.
                        scope.launch { rereadKeychain() }
                    }
                    open(stored!!)
                }
                KeyStep.Unlock -> phaseState.value = CloudPhase.Unlock()
                KeyStep.NewPassphrase -> phaseState.value = CloudPhase.NewPassphrase()
                // A channel that already has messages has a key somewhere: never make a second one (that would hide every file).
                KeyStep.CantRead -> {
                    problem?.let { CrashLog.record(context, it, fatal = false) }
                    val wait = (problem as? TelegramException)?.retryAfter
                    phaseState.value = CloudPhase.Failed(
                        if (wait != null) "Telegram asked PRISM to wait ${wait}s before reading your cloud. Your files are safe. Tap Try again after that."
                        else "PRISM couldn't read your cloud's key from Telegram just now. Your files are safe. Wait a minute and tap Try again." +
                            if (problem != null) " (Details: You → Last error report.)" else "")
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            PrismLog.e("cloud", "Opening the cloud failed", e)
            phaseState.value = CloudPhase.Failed("Couldn't open your PRISM Cloud: ${authError(e)}")
        }
    }

    /** Whether the channel has no messages at all, asked a few times (TDLib may answer before it has loaded any). */
    private suspend fun channelIsEmpty(client: Telegram, chat: Long): Boolean {
        repeat(3) { attempt ->
            val count = runCatching { kotlinx.coroutines.withTimeoutOrNull(10_000) { client.send(TdApi.GetChatHistory(chat, 0, 0, 10, false)).totalCount } }.getOrNull()
                ?: return false
            if (count > 0) return false
            delay(700L * (attempt + 1))
        }
        return runCatching { client.send(TdApi.GetChat(chat)).lastMessage == null }.getOrDefault(false)
    }

    /** The keychain this phone last unlocked; while it's unchanged, the saved key opens the cloud without asking. */
    private fun seenKeychain(): Keychain? = secrets.text(KEYCHAIN_SEEN)?.let { runCatching { Keychain.read(it) }.getOrNull() }

    /**
     * The cloud's key message: by the id this phone saw last time (one quick request), then the pinned message, then
     * the newest key in the log. Throws the last error when Telegram didn't answer and nothing was found.
     */
    private suspend fun readKeychain(backend: TelegramCloud, timeoutMs: Long): Keychain? {
        var answered = false
        val found = kotlinx.coroutines.withTimeoutOrNull(timeoutMs) { lookUpKeychain(backend).also { answered = true } }
        if (!answered) throw java.io.IOException("Telegram didn't answer within ${timeoutMs / 1000} seconds.")
        return found
    }

    private suspend fun lookUpKeychain(backend: TelegramCloud): Keychain? {
        var failure: Exception? = null
        suspend fun look(way: String, block: suspend () -> Pair<Long, String>?): Keychain? = try {
            block()?.let { (id, text) -> CloudMessages.readKeychain(text)?.also { secrets.putPlain(KEYCHAIN_AT, "${backend.chatId}:$id") } }
                .also { PrismLog.i("cloud", "Key by $way: ${if (it != null) "found" else "not there"}") }
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            PrismLog.w("cloud", "Key by $way: ${e.javaClass.simpleName} ${e.message}"); failure = e; null
        }
        val known = secrets.plain(KEYCHAIN_AT)?.split(':')?.takeIf { it.size == 2 && it[0] == backend.chatId.toString() }?.get(1)?.toLongOrNull()
        if (known != null) look("its saved message id") { backend.text(known) }?.let { return it }
        look("the pinned message") { backend.pinned() }?.let { return it }
        look("reading the channel") { backend.texts(0).lastOrNull { CloudMessages.readKeychain(it.second) != null } }?.let { return it }
        failure?.let { throw it }
        return null
    }

    /** After opening with the saved key, reads the key message again later, for changing the passphrase. */
    private suspend fun rereadKeychain() {
        for (wait in listOf(20_000L, 60_000L, 180_000L)) {
            delay(wait)
            val backend = backend ?: return
            runCatching { readKeychain(backend, 60_000) }.getOrNull()?.let { keychain = it; return }
        }
    }

    /**
     * The channel PRISM made for this account, by the marker in its description. Quick paths first: the channel this
     * phone used before (loaded from what TDLib keeps on the phone, so it's found before the chat list has loaded),
     * then chats titled "PRISM Cloud", then channels the user created (from the archive, where PRISM puts it, and the
     * main list). Channels the user only follows are never looked into.
     */
    private suspend fun findChannel(client: Telegram, saved: Long?, connected: Boolean): ChannelSearch {
        val checked = HashSet<Long>()
        var unsure = !connected
        suspend fun look(id: Long): Boolean = when (kotlinx.coroutines.withTimeoutOrNull(15_000) { prismChannel(client, id) }) {
            true -> true
            false -> false
            null -> { unsure = true; PrismLog.w("cloud", "Couldn't check channel $id"); false }
        }
        suspend fun check(id: Long): Boolean = checked.add(id) && look(id)
        // The saved channel isn't marked as checked: if loading it from the phone wasn't enough, the searches below can
        // still find it (with what Telegram needs to reach it), instead of skipping it and making a second channel.
        if (saved != null) {
            loadChannel(client, saved)
            if (look(saved)) return ChannelSearch.Found(saved)
        }
        val titled = LinkedHashSet<Long>()
        runCatching { titled += client.send(TdApi.SearchChats(CHANNEL_TITLE, 20)).chatIds.toList() }
        runCatching { titled += client.send(TdApi.SearchChatsOnServer(CHANNEL_TITLE, 20)).chatIds.toList() }.onFailure { unsure = true }
        titled.firstOrNull { check(it) }?.let { return ChannelSearch.Found(it) }
        phaseState.value = CloudPhase.Preparing("Looking through your channels")
        for (list in listOf(TdApi.ChatListArchive(), TdApi.ChatListMain())) {
            runCatching { client.send(TdApi.LoadChats(list, 100)) }
            val ids = runCatching { client.send(TdApi.GetChats(list, 300)).chatIds.toList() }.getOrElse { unsure = true; emptyList() }
            val own = ids.filter { id ->
                val type = runCatching { client.send(TdApi.GetChat(id)) }.getOrNull()?.type as? TdApi.ChatTypeSupergroup ?: return@filter false
                type.isChannel && runCatching { client.send(TdApi.GetSupergroup(type.supergroupId)).status is TdApi.ChatMemberStatusCreator }.getOrDefault(false)
            }
            own.firstOrNull { check(it) }?.let { return ChannelSearch.Found(it) }
        }
        return if (unsure) ChannelSearch.Unsure else ChannelSearch.None
    }

    /** Makes TDLib know the channel [chat] from the supergroup it keeps on the phone, before its chat list has loaded. */
    private suspend fun loadChannel(client: Telegram, chat: Long) {
        val supergroup = -1_000_000_000_000L - chat
        if (supergroup <= 0) return
        if (runCatching { client.send(TdApi.CreateSupergroupChat(supergroup, false)) }.isSuccess) return
        runCatching { client.send(TdApi.CreateSupergroupChat(supergroup, true)) }
    }

    /** True when [id] is a PRISM Cloud channel, false when it certainly isn't (or is gone), null when Telegram didn't say. */
    private suspend fun prismChannel(client: Telegram, id: Long): Boolean? {
        val chat = try { client.send(TdApi.GetChat(id)) } catch (e: TelegramException) { return if (e.code == 400) false else null }
        val type = chat.type as? TdApi.ChatTypeSupergroup ?: return false
        if (!type.isChannel) return false
        val info = try { client.send(TdApi.GetSupergroupFullInfo(type.supergroupId)) }
            catch (e: TelegramException) { return if (e.code == 400 && e.retryAfter == null) false else null }
        return MARKER in info.description.orEmpty()
    }

    private suspend fun createChannel(client: Telegram): Long {
        val chat = client.sendPatiently(TdApi.CreateNewSupergroupChat().apply {
            title = CHANNEL_TITLE
            isChannel = true
            description = "Private storage for the PRISM app. Encrypted files and PRISM's folder list live here. Please don't post or delete messages here. $MARKER"
        })
        // Keep it quiet and out of the way: muted and archived.
        runCatching {
            client.send(TdApi.SetChatNotificationSettings(chat.id, TdApi.ChatNotificationSettings().apply {
                useDefaultMuteFor = false; muteFor = Int.MAX_VALUE
                useDefaultSound = true; useDefaultShowPreview = true; useDefaultMuteStories = true; useDefaultStorySound = true
                useDefaultShowStoryPoster = true; useDefaultDisablePinnedMessageNotifications = true; useDefaultDisableMentionNotifications = true
            }))
        }
        runCatching { client.send(TdApi.AddChatToList(chat.id, TdApi.ChatListArchive())) }
        return chat.id
    }

    /** Sets up a new cloud: the passphrase protects the master key; the recovery key is shown once. */
    fun create(passphrase: CharArray) {
        val backend = backend ?: return
        if (passphrase.size < 8) { phaseState.value = CloudPhase.NewPassphrase("Use at least 8 characters. A short sentence is easiest to remember."); return }
        phaseState.value = CloudPhase.Preparing("Making your keys")
        scope.launch {
            try {
                val created = withContext(Dispatchers.Default) { Keychain.create(passphrase) }
                passphrase.fill(' ')
                val id = backend.sendText(CloudMessages.keychain(created.keychain))
                runCatching { backend.pin(id) }
                keychain = created.keychain
                secrets.putText(KEYCHAIN_SEEN, created.keychain.json())
                pendingMaster = created.masterKey
                phaseState.value = CloudPhase.Recovery(RecoveryKey.format(created.recovery))
                created.recovery.fill(0)
            } catch (e: Exception) { phaseState.value = CloudPhase.NewPassphrase(authError(e)) }
        }
    }

    /** The user has saved the recovery key. */
    fun recoverySaved() {
        val master = pendingMaster ?: return
        pendingMaster = null
        scope.launch { open(master) }
    }

    fun unlock(passphrase: CharArray) {
        val keys = keychain ?: return
        phaseState.value = CloudPhase.Preparing("Unlocking")
        scope.launch {
            val master = runCatching { withContext(Dispatchers.Default) { keys.unlock(passphrase) } }.getOrNull()
            passphrase.fill(' ')
            if (master == null) phaseState.value = CloudPhase.Unlock("That passphrase doesn't open this cloud.")
            else { secrets.putText(KEYCHAIN_SEEN, keys.json()); open(master) }
        }
    }

    fun unlockWithRecovery(code: String) {
        val keys = keychain ?: return
        val secret = RecoveryKey.parse(code) ?: run { phaseState.value = CloudPhase.Unlock("That recovery key has a typo. It's 32 letters and digits."); return }
        scope.launch {
            val master = runCatching { keys.unlockWithRecovery(secret) }.getOrNull()
            if (master == null) phaseState.value = CloudPhase.Unlock("That recovery key doesn't open this cloud.")
            else { secrets.putText(KEYCHAIN_SEEN, keys.json()); open(master) }
        }
    }

    private suspend fun open(master: ByteArray) {
        val backend = backend ?: return
        secrets.put(MASTER, master)
        val saved = runCatching { secrets.get(INDEX)?.let { CloudIndex.read(JSONObject(String(it))) } }.getOrNull()
        // A list saved by beta14–16 may hold temporary ids of messages that were still sending: read it again (beta17).
        val cached = saved?.takeUnless { it.hasUnsentIds(::unsentMessageId) }
        if (saved != null && cached == null) PrismLog.w("cloud", "The saved file list had ids of messages that were still sending; reading it again from Telegram")
        val engine = CloudEngine(backend, master, tempDir, index = cached ?: CloudIndex())
        // The Safe's keychain is an ordinary message in the same channel; the main log's sync spots it.
        engine.onOtherText = { _, text -> CloudMessages.readKeychain(text, safe = true)?.let(::foundSafe) }
        // Deleted on another phone (beta19): forget the old Safe here too; a newer keychain after it sets it up again.
        // Each deletion is acted on once per phone: reading the log again later must not forget a newer Safe's key.
        engine.onSafeReset = { id -> if (!resetSeen(id)) { markResetSeen(id); PrismLog.i("safe", "The Safe was deleted on another phone"); forgetSafe() } }
        this.engine = engine
        phaseState.value = CloudPhase.Ready(account)
        versionState.value = engine.version + 1
        val known = secrets.text(SAFE_KEYCHAIN)?.let { runCatching { Keychain.read(it) }.getOrNull() }
        if (known != null) foundSafe(known) else safeState.value = SafePhase.Checking
        scope.launch {
            runCatching { if (engine.sync()) changed(CloudSpace.Cloud) }
            // beta96: uploads cut off when PRISM was closed carry on (or their parts go).
            runCatching { resumeUploads() }.onFailure { PrismLog.w("cloud", "Carrying on uploads: ${it.javaClass.simpleName}") }
            // A phone with a cached index only reads new messages; look through the whole log once for a Safe.
            // The newest Safe keychain wins: changing the PIN or password posts a new one.
            if (safeKeychain == null) runCatching { backend.texts(0).mapNotNull { CloudMessages.readKeychain(it.second, safe = true) }.lastOrNull()?.let(::foundSafe) }
            if (safeKeychain == null) safeState.value = SafePhase.NotSetUp
        }
        // Pick up changes made on another phone as they arrive.
        watcher?.invoke()
        watcher = telegram?.listen { update ->
            if (update is TdApi.UpdateSpeedLimitNotification && update.isUpload) {
                if (!TelegramLimits.slowedNow()) PrismLog.i("limits", "Telegram is limiting this account's upload speed")
                TelegramLimits.slowed.value = System.currentTimeMillis()
            }
            // Log entries are texts, or captions of uploads and preview packs (beta14).
            // PRISM's own messages still sending are skipped: their temporary ids aren't where the files end up (beta17).
            if (update is TdApi.UpdateNewMessage && update.message.chatId == backend.chatId && update.message.sendingState == null) {
                val content = update.message.content
                if (content is TdApi.MessageText || (content is TdApi.MessageDocument && !content.caption?.text.isNullOrEmpty())) refresh()
            }
        }
    }

    fun engineFor(space: CloudSpace) = if (space == CloudSpace.Safe) safeEngine else engine

    /** Reads new log entries from the channel. */
    fun refresh() {
        val engine = engine ?: return
        scope.launch {
            runCatching { if (engine.sync()) changed(CloudSpace.Cloud) }
            safeEngine?.let { safe -> runCatching { if (safe.sync()) changed(CloudSpace.Safe) } }
            tidyLog()
        }
    }

    /** beta72 (N-163): this phone's last tidy of the cloud's log, for Settings. */
    data class TidyState(val at: Long = 0, val removed: Int = 0, val running: Boolean = false)
    private val tidyPrefs get() = context.getSharedPreferences("prism.cloud.tidy", Context.MODE_PRIVATE)
    private val tidyState = MutableStateFlow(TidyState())
    val tidy: StateFlow<TidyState> = tidyState.asStateFlow()

    fun loadTidy() { tidyState.update { it.copy(at = tidyPrefs.getLong("at", 0), removed = tidyPrefs.getInt("removed", 0)) } }

    /**
     * Tidies the cloud's log (owner: "compacted over time, safely, never losing the index"): the main cloud's, and the
     * Safe's while it's open (`CloudEngine.compact`). By itself at most once a day, when nothing is uploading or
     * downloading and at least [CloudEngine.COMPACT_MINIMUM] old entries could go; [manual] (Settings › Tidy now) tidies
     * whatever there is. [done] gets a line to show.
     */
    fun tidyLog(manual: Boolean = false, done: (String) -> Unit = {}) {
        val engine = engine ?: run { done("Open your cloud first."); return }
        if (tidyState.value.running) { done("Already tidying."); return }
        val now = System.currentTimeMillis()
        if (!manual && (now - tidyPrefs.getLong("tried", 0) < TIDY_EVERY_MS ||
                transferState.value.any { it.state == CloudTransfer.State.Waiting || it.state == CloudTransfer.State.Running })) return
        tidyPrefs.edit().putLong("tried", now).apply()
        tidyState.update { it.copy(running = true) }
        val minimum = if (manual) 1 else CloudEngine.COMPACT_MINIMUM
        scope.launch {
            val line = try {
                val main = engine.compact(minimum)
                val safe = safeEngine?.compact(minimum)
                val removed = (main?.removed ?: 0) + (safe?.removed ?: 0)
                PrismLog.i("cloud", if (removed > 0) "Tidied the log: $removed old entries replaced by a checkpoint" else "Log tidy: nothing to do ($minimum needed)")
                if (removed > 0) tidyPrefs.edit().putLong("at", now).putInt("removed", removed).apply()
                if (removed > 0) "Tidied: $removed old notes replaced by one summary" else "Nothing to tidy yet"
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                PrismLog.w("cloud", "Log tidy failed: ${e.javaClass.simpleName}")
                friendly(e)
            }
            tidyState.value = TidyState(tidyPrefs.getLong("at", 0), tidyPrefs.getInt("removed", 0), running = false)
            withContext(Dispatchers.Main) { done(line) }
        }
    }

    private fun changed(space: CloudSpace = CloudSpace.Cloud) {
        versionState.update { it + 1 }
        if (space == CloudSpace.Safe) {
            val safe = safeEngine ?: return
            val key = safeKey ?: return
            // The Safe's folder list is cached only encrypted with the Safe's own key, so it's unreadable while locked.
            scope.launch { runCatching { secrets.putPlain(SAFE_INDEX, CloudCrypto.b64(CloudCrypto.seal(key, safe.index.json().toString().toByteArray(), SAFE_INDEX_PURPOSE))) } }
            return
        }
        val engine = engine ?: return
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(800)
            runCatching { secrets.put(INDEX, engine.index.json().toString().toByteArray()) }
        }
    }

    private val photoFile get() = File(context.filesDir, "profile-photo.jpg")

    /** The account shown on the profile button, kept on this phone so it appears without starting Telegram. */
    private fun savedProfile(): CloudProfile? {
        if (secrets.plain(CONNECTED) != "1") return null
        val name = secrets.text(PROFILE_NAME) ?: return null
        val photo = photoFile.takeIf { it.isFile }?.let { runCatching { BitmapFactory.decodeFile(it.path) }.getOrNull() }
        return CloudProfile(name, secrets.text(PROFILE_USER).orEmpty(), photo)
    }

    private fun loadProfile(client: Telegram, me: TdApi.User) {
        val username = me.usernames?.activeUsernames?.firstOrNull().orEmpty()
        val name = listOf(me.firstName, me.lastName).filter { it.isNotBlank() }.joinToString(" ")
        secrets.putText(PROFILE_NAME, name)
        secrets.putText(PROFILE_USER, username)
        profileState.update { CloudProfile(name, username, it?.photo) }
        val small = me.profilePhoto?.small ?: run { photoFile.delete(); profileState.update { it?.copy(photo = null) }; return }
        scope.launch {
            val file = runCatching { client.send(TdApi.DownloadFile(small.id, 1, 0, 0, true)) }.getOrNull() ?: return@launch
            val path = file.local.path.takeIf { file.local.isDownloadingCompleted } ?: return@launch
            runCatching { File(path).copyTo(photoFile, overwrite = true) }
            val photo = runCatching { BitmapFactory.decodeFile(path) }.getOrNull() ?: return@launch
            profileState.update { it?.copy(photo = photo) }
        }
    }

    /** Signs this phone out of Telegram and forgets the cloud's keys here. The cloud itself stays in Telegram. */
    fun logout() {
        endedState.value = false
        signOutHere(telegram, CloudPhase.Off, sendLogOut = true)
        profileState.value = null
    }

    /**
     * Telegram ended this phone's session (beta28). Everything [logout] forgets is forgotten here too, since whoever
     * ended it may not want this phone in the cloud any more. The account photo stays in memory, with a red mark,
     * until the next sign-in.
     */
    private fun sessionEnded(client: Telegram) {
        if (telegram !== client) return
        PrismLog.w("cloud", "Telegram ended this phone's session")
        val shown = profileState.value
        endedState.value = true
        signOutHere(client, CloudPhase.SignedOut("Your Telegram session on this phone was ended, from another device or by Telegram."),
            sendLogOut = !client.loggedOut)
        profileState.value = shown
    }

    private fun signOutHere(client: Telegram?, phase: CloudPhase, sendLogOut: Boolean) {
        // beta91: the sharp previews kept on this phone go with the session.
        runCatching { sharpDir.deleteRecursively() }
        // beta97: and the folders starred here, and any upload's place (its parts can't be cleared without the session).
        runCatching { CloudStars.clear(context) }
        runCatching { journalDir.deleteRecursively() }
        val opening = prepareJob
        opening?.cancel(); prepareJob = null
        // A cloud that was being opened may write one last step while it stops: put this screen back after it.
        if (opening != null) scope.launch {
            opening.join()
            val now = phaseState.value
            val fromOpening = now is CloudPhase.Preparing || now is CloudPhase.Failed || now is CloudPhase.Ready || now is CloudPhase.Unlock ||
                now is CloudPhase.NewPassphrase || now is CloudPhase.Recovery
            if (telegram == null && fromOpening) phaseState.value = phase
        }
        pendingPhone = null; restarting = false
        dropStreams()
        lockSafe()
        engine = null; keychain = null; backend = null; pendingMaster?.fill(0); pendingMaster = null
        safeKeychain = null
        watcher?.invoke(); watcher = null
        secrets.clear(CONNECTED, MASTER, INDEX, KEYCHAIN_SEEN, KEYCHAIN_AT, CHANNEL, DB_KEY, SAFE_KEYCHAIN, SAFE_INDEX, SAFE_BIO, SAFE_STRICT, SAFE_RESETS,
            SAFE_KEY, SAFE_FINGER_OFF, PROFILE_NAME, PROFILE_USER)
        photoFile.delete()
        // beta77: the cloud's photo albums go with it.
        runCatching { dev.nostafobic.prism.photos.PhotoAlbums.forget(context, dev.nostafobic.prism.photos.PhotoAlbums.Side.Cloud) }
        runCatching { SafeLock.forget() }
        thumbs.evictAll()
        transferState.value = emptyList()
        busyState.value = false
        phaseState.value = phase
        safeState.value = SafePhase.Checking
        authJob?.cancel(); authJob = null
        telegram = null
        val previous = cleanup
        cleanup = scope.launch {
            previous?.join()
            if (sendLogOut) runCatching { client?.send(TdApi.LogOut()) }
            // TDLib's files are removed only once that client has closed, and a new sign-in waits for this.
            kotlinx.coroutines.withTimeoutOrNull(15_000) { client?.auth?.first { it is TdApi.AuthorizationStateClosed } }
            File(context.filesDir, "tdlib").deleteRecursively()
            File(context.cacheDir, "tdlib").deleteRecursively()
            File(context.cacheDir, "cloud-open").deleteRecursively()
            tempDir.deleteRecursively()
        }
    }

    /**
     * beta80 (owner: "If I forget the passphrase of my cloud and don't have a recovery key, then it's done for me. So,
     * add 'Forget it' option like the safe. It'll delete the channel 'PRISM Cloud' and start over everything, but also
     * add a strict warning"; chose to let the user choose whether the old channel stays): starts a new, empty cloud.
     * With [keepOld] the old channel stays in Telegram, renamed "PRISM Cloud (old)" and without PRISM's marker, so PRISM
     * never opens it again but files from normal folders can still be saved from it in Telegram; otherwise it's deleted
     * with everything in it (the Safe too). Offered only at Unlock, where the channel was found but can't be opened.
     * Other phones find the new cloud and ask for its passphrase.
     */
    fun startOver(keepOld: Boolean, done: (String?) -> Unit) {
        val client = telegram
        val chat = backend?.chatId ?: secrets.plain(CHANNEL)?.toLongOrNull()
        if (client == null || chat == null || phaseState.value !is CloudPhase.Unlock) { done("Open the cloud's unlock page first."); return }
        prepareJob?.cancel(); prepareJob = null
        phaseState.value = CloudPhase.Preparing(if (keepOld) "Putting the old cloud aside" else "Deleting the old cloud")
        scope.launch {
            try {
                if (keepOld) {
                    client.send(TdApi.SetChatTitle(chat, OLD_CHANNEL_TITLE))
                    client.send(TdApi.SetChatDescription(chat, "An old PRISM Cloud, replaced on ${java.time.LocalDate.now()}. PRISM no longer opens it. " +
                        "Files from its normal folders can still be saved from here."))
                } else client.send(TdApi.DeleteChat(chat))
                PrismLog.i("cloud", if (keepOld) "Started over: the old channel is kept, renamed" else "Started over: the old channel is deleted")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                PrismLog.e("cloud", "Starting over failed", e)
                phaseState.value = CloudPhase.Unlock()
                withContext(Dispatchers.Main) { done(authError(e)) }
                return@launch
            }
            // Everything this phone kept for the old cloud goes; the Telegram session, the account and the app ID stay.
            dropStreams()
            lockSafe()
            engine = null; keychain = null; backend = null; pendingMaster?.fill(0); pendingMaster = null
            safeKeychain = null
            watcher?.invoke(); watcher = null
            secrets.clear(MASTER, INDEX, KEYCHAIN_SEEN, KEYCHAIN_AT, CHANNEL, SAFE_KEYCHAIN, SAFE_INDEX, SAFE_BIO, SAFE_STRICT, SAFE_RESETS, SAFE_KEY)
            runCatching { dev.nostafobic.prism.photos.PhotoAlbums.forget(context, dev.nostafobic.prism.photos.PhotoAlbums.Side.Cloud) }
            runCatching { SafeLock.forget() }
            thumbs.evictAll()
            transferState.value = emptyList()
            safeState.value = SafePhase.Checking
            File(context.cacheDir, "cloud-open").deleteRecursively()
            withContext(Dispatchers.Main) { done(null) }
            // No PRISM Cloud channel now: a new one is made and a new passphrase asked.
            openCloud(client)
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Safe (decision N-33)
    // ---------------------------------------------------------------------------------------------

    private fun foundSafe(found: Keychain) {
        if (found.purpose != Keychain.SAFE_PURPOSE) return
        val first = safeKeychain == null
        safeKeychain = found
        secrets.putText(SAFE_KEYCHAIN, found.json())
        // Up to beta30 one "safeType" value said how the Safe opens: it belongs to the keychain this phone had.
        secrets.plain(SAFE_TYPE)?.let { legacy -> rememberLock(found, legacy == "pin"); secrets.putPlain(SAFE_TYPE, null) }
        if (first && safeEngine == null && safeState.value !is SafePhase.Recovery) safeState.value = SafePhase.Locked()
    }

    /** Whether fingerprint unlock is set up on this phone. */
    val fingerprintOn get() = secrets.plain(SAFE_BIO) != null
    /** Whether the Safe asks for both the fingerprint and the passphrase. */
    val strict get() = secrets.plain(SAFE_STRICT) == "1"
    /** Whether this phone keeps the Safe's key (sealed by the Keystore), so the passphrase is asked only once per phone. */
    val safeRemembered get() = secrets.plain(SAFE_KEY) != null && !strict

    /**
     * Opens the Safe with the key this phone keeps, after a fingerprint (beta21: never the phone's screen lock; the
     * Safe's own PIN or password is the other way in).
     */
    fun openRememberedSafe(context: Context) {
        val key = secrets.get(SAFE_KEY) ?: run { safeState.value = SafePhase.Locked(); return }
        if (!SafeLock.available(context)) { safeState.value = SafePhase.Locked(); return }
        SafeLock.confirm(context, "Open the Safe", fingerprintOnly = true, other = if (safeUsesPin) "Use PIN" else "Use password") { ok, error ->
            if (ok) scope.launch { openSafe(key) } else safeState.value = SafePhase.Locked(error.orEmpty())
        }
    }

    /** Stops keeping the Safe's key on this phone: the passphrase is asked next time. */
    fun forgetSafeKey() = secrets.clear(SAFE_KEY)

    /** Whether the user turned fingerprint unlock off (beta21): then the Safe's key isn't kept after an unlock. */
    private val fingerOff get() = secrets.plain(SAFE_FINGER_OFF) == "1"

    /** Keeps the Safe's key after an unlock, unless fingerprint unlock is off. */
    private fun keepSafeKey(key: ByteArray) { if (!fingerOff && !strict) secrets.put(SAFE_KEY, key) }

    /** Whether the Safe opens with a fingerprint on this phone, either way (the kept key or the fingerprint key). */
    val safeFingerprint get() = !fingerOff && (secrets.plain(SAFE_KEY) != null || fingerprintOn)

    /**
     * Fingerprint unlock on or off (beta21: one switch). On keeps the open Safe's key, opened by a fingerprint; off
     * forgets every key on this phone, so the PIN or password is asked each time.
     */
    fun setSafeFingerprint(on: Boolean) {
        if (on) { secrets.putPlain(SAFE_FINGER_OFF, null); safeKey?.let { secrets.put(SAFE_KEY, it) } }
        else { secrets.putPlain(SAFE_FINGER_OFF, "1"); secrets.clear(SAFE_KEY, SAFE_BIO, SAFE_STRICT); SafeLock.forget() }
    }

    /** Stops keeping the cloud's key on this phone: the passphrase or recovery key is asked at the next start. */
    fun forgetCloudKey() = secrets.clear(MASTER, KEYCHAIN_SEEN)

    /**
     * Whether the Safe is opened with a 6-digit PIN (beta11) rather than a password. Remembered per keychain on this
     * phone (beta31, [SafeLockTypes]); a keychain this phone hasn't opened yet shows the keyboard, which takes both.
     */
    val safeUsesPin: Boolean get() {
        val keys = safeKeychain ?: return false
        return SafeLockTypes.read(secrets.plain(SAFE_LOCKS))[SafeLockTypes.id(keys)] == true
    }

    private fun rememberLock(keys: Keychain, pin: Boolean) {
        val stored = secrets.plain(SAFE_LOCKS)
        val id = SafeLockTypes.id(keys)
        if (SafeLockTypes.read(stored)[id] == pin) return
        secrets.putPlain(SAFE_LOCKS, SafeLockTypes.with(stored, id, pin))
        PrismLog.i("safe", "Opens with a " + if (pin) "PIN" else "password")
    }

    fun setupSafe(passphrase: CharArray, pin: Boolean = false) {
        val backend = backend ?: return
        val valid = if (pin) passphrase.size == 6 && passphrase.all(Char::isDigit) else passphrase.size >= 8
        if (!valid) { safeState.value = SafePhase.NotSetUp; passphrase.fill(' '); return }
        safeState.value = SafePhase.Working("Making the Safe's keys")
        scope.launch {
            try {
                val created = withContext(Dispatchers.Default) { Keychain.create(passphrase, purpose = Keychain.SAFE_PURPOSE) }
                passphrase.fill(' ')
                backend.sendText(CloudMessages.keychain(created.keychain, safe = true))
                safeKeychain = created.keychain
                secrets.putText(SAFE_KEYCHAIN, created.keychain.json())
                rememberLock(created.keychain, pin)
                pendingSafe = created.masterKey
                safeState.value = SafePhase.Recovery(RecoveryKey.format(created.recovery))
                created.recovery.fill(0)
            } catch (e: Throwable) { if (e is kotlinx.coroutines.CancellationException) throw e; safeState.value = SafePhase.Failed(friendly(e)) }
        }
    }

    fun safeRecoverySaved() {
        val key = pendingSafe ?: return
        pendingSafe = null
        keepSafeKey(key)
        scope.launch { openSafe(key) }
    }

    /** Unlocks with the passphrase. In "ask for both" mode a fingerprint is asked for afterwards ([context] shows it). */
    fun unlockSafe(passphrase: CharArray, context: Context) {
        val keys = safeKeychain ?: return
        safeState.value = SafePhase.Working("Unlocking")
        scope.launch {
            val attempt = runCatching { withContext(Dispatchers.Default) { keys.unlock(passphrase) } }
            val key = attempt.getOrNull()
            // beta31: what opened it says how it opens, so a forgotten or unknown lock type mends itself.
            if (key != null) rememberLock(keys, SafeLockTypes.looksLikePin(passphrase))
            passphrase.fill(' ')
            when {
                attempt.exceptionOrNull() is OutOfMemoryError -> safeState.value = SafePhase.Locked(friendly(attempt.exceptionOrNull()!!))
                key == null -> safeState.value = SafePhase.Locked("That passphrase doesn't open the Safe.")
                strict && fingerprintOn -> withContext(Dispatchers.Main) {
                    val sealed = CloudCrypto.unb64(secrets.plain(SAFE_BIO)!!)
                    SafeLock.open(context, sealed) { fromFinger, error ->
                        if (fromFinger != null && fromFinger.contentEquals(key)) scope.launch { openSafe(key) }
                        else safeState.value = SafePhase.Locked(error ?: "The Safe asks for your fingerprint too.")
                    }
                }
                else -> { keepSafeKey(key); openSafe(key) }
            }
        }
    }

    fun unlockSafeWithRecovery(code: String) {
        val keys = safeKeychain ?: return
        val secret = RecoveryKey.parse(code) ?: run { safeState.value = SafePhase.Locked("That recovery key has a typo. It's 32 letters and digits."); return }
        scope.launch {
            val key = runCatching { keys.unlockWithRecovery(secret) }.getOrNull()
            if (key == null) safeState.value = SafePhase.Locked("That recovery key doesn't open the Safe.") else { keepSafeKey(key); openSafe(key) }
        }
    }

    fun unlockSafeWithFingerprint(context: Context) {
        val sealed = secrets.plain(SAFE_BIO)?.let(CloudCrypto::unb64) ?: return
        SafeLock.open(context, sealed) { key, error ->
            if (key != null) scope.launch { openSafe(key) }
            else {
                if (error != null && "reset" in error) secrets.clear(SAFE_BIO)
                safeState.value = SafePhase.Locked(error.orEmpty())
            }
        }
    }

    /** Turns fingerprint unlock on (the Safe must be open) or off. */
    fun setFingerprint(context: Context, on: Boolean, done: (String?) -> Unit) {
        if (!on) { secrets.clear(SAFE_BIO, SAFE_STRICT); SafeLock.forget(); done(null); return }
        val key = safeKey ?: return done("Unlock the Safe first.")
        SafeLock.seal(context, key) { sealed, error ->
            if (sealed != null) secrets.putPlain(SAFE_BIO, CloudCrypto.b64(sealed))
            done(if (sealed == null) error ?: "Fingerprint unlock wasn't turned on." else null)
        }
    }

    /**
     * Changes how the Safe opens: a new PIN or password (the Safe must be open). Its files keep the same key; only the
     * wrapped copy in the channel changes, and the recovery key keeps working.
     */
    fun changeSafeSecret(secret: CharArray, pin: Boolean, done: (String?) -> Unit) {
        val backend = backend ?: return done("The cloud isn't open.")
        val keys = safeKeychain ?: return done("The Safe isn't set up.")
        val key = safeKey ?: return done("Unlock the Safe first.")
        scope.launch {
            val error = try {
                val next = withContext(Dispatchers.Default) { keys.withPassphrase(key, secret) }
                backend.sendText(CloudMessages.keychain(next, safe = true))
                safeKeychain = next
                secrets.putText(SAFE_KEYCHAIN, next.json())
                rememberLock(next, pin)
                null
            } catch (e: Throwable) { if (e is kotlinx.coroutines.CancellationException) throw e; friendly(e) } finally { secret.fill(' ') }
            withContext(Dispatchers.Main) { done(error) }
        }
    }

    fun setStrict(on: Boolean) {
        secrets.putPlain(SAFE_STRICT, if (on) "1" else null)
        if (on) secrets.clear(SAFE_KEY) else safeKey?.let(::keepSafeKey)
    }

    private suspend fun openSafe(key: ByteArray) {
        try { openSafeNow(key) } catch (e: Throwable) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            dev.nostafobic.prism.CrashLog.record(context, e, fatal = false)
            safeEngine = null
            safeState.value = SafePhase.Failed("The Safe couldn't open: ${friendly(e)}")
        }
    }

    private suspend fun openSafeNow(key: ByteArray) {
        val backend = backend ?: return
        val cached = runCatching {
            secrets.plain(SAFE_INDEX)?.let { CloudIndex.read(JSONObject(String(CloudCrypto.open(key, CloudCrypto.unb64(it), SAFE_INDEX_PURPOSE)))) }
        }.getOrNull()
        safeKey = key
        val usable = cached?.takeUnless { it.hasUnsentIds(::unsentMessageId) }
        if (cached != null && usable == null) PrismLog.w("safe", "The Safe's saved list had ids of messages that were still sending; reading it again")
        val safe = CloudEngine(backend, key, tempDir, safe = true, index = usable ?: CloudIndex())
        safeEngine = safe
        safeState.value = SafePhase.Open
        versionState.update { it + 1 }
        runCatching { if (safe.sync()) changed(CloudSpace.Safe) }
    }

    private fun resetSeen(id: String) = secrets.plain(SAFE_RESETS).orEmpty().split(',').contains(id)
    private fun markResetSeen(id: String) = secrets.putPlain(SAFE_RESETS, (secrets.plain(SAFE_RESETS).orEmpty().split(',').filter { it.isNotBlank() } + id).takeLast(20).joinToString(","))

    /** Forgets everything this phone keeps about the Safe: keys, fingerprint unlock, its list and previews (beta19). */
    private fun forgetSafe() {
        val open = safeEngine
        safeEngine = null
        dropSafeKey(open, stop = true)
        pendingSafe?.fill(0); pendingSafe = null
        safeKeychain = null
        secrets.clear(SAFE_KEYCHAIN, SAFE_INDEX, SAFE_BIO, SAFE_STRICT, SAFE_KEY, SAFE_TYPE, SAFE_FINGER_OFF)
        runCatching { SafeLock.forget() }
        safeThumbs.evictAll()
        File(context.cacheDir, "safe-open").deleteRecursively()
        safeState.value = SafePhase.NotSetUp
        versionState.update { it + 1 }
    }

    /**
     * Deletes the Safe for good (beta19), even while it's locked and its PIN, password and recovery key are lost: its
     * keychains first (so it's gone even if the rest is interrupted), then its entries and files, chosen by the main
     * cloud without the Safe's key (`CloudEngine.safeMessages`; the main cloud's files are never touched). Then other
     * phones are told through the main log, and this phone forgets the Safe. [done] gets null, or what went wrong.
     */
    fun deleteSafe(done: (String?) -> Unit) {
        val backend = backend
        val main = engine
        if (backend == null || main == null) { done("Open your cloud first."); return }
        val before = safeState.value
        safeState.value = SafePhase.Working("Deleting the Safe")
        scope.launch {
            try {
                val all = backend.messages()
                val chosen = main.safeMessages(all, System.currentTimeMillis())
                val keychains = all.filter { it.text?.startsWith(CloudMessages.SAFE_KEYCHAIN) == true }.map { it.id }
                backend.delete(keychains)
                backend.delete(chosen.filter { it !in keychains })
                PrismLog.i("safe", "Deleted the Safe: ${keychains.size} keychain(s), ${chosen.size} message(s) in all")
                runCatching { markResetSeen(main.resetSafe()) }
                forgetSafe()
                withContext(Dispatchers.Main) { done(null) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                PrismLog.e("safe", "Deleting the Safe failed", e)
                safeState.value = before
                withContext(Dispatchers.Main) { done(friendly(e)) }
            }
        }
    }

    /** Tests only (beta88): the cloud's [cloud] engine and an open Safe ([safe] with its [key]), without Telegram. */
    @androidx.annotation.VisibleForTesting
    internal fun openForTest(cloud: CloudEngine?, safe: CloudEngine?, key: ByteArray?) {
        engine = cloud
        safeEngine = safe
        safeKey = key
        if (safe != null) safeState.value = SafePhase.Open
        versionState.update { it + 1 }
    }

    /** Locks the Safe: forgets its key, its previews and any file opened from it. */
    fun lockSafe() {
        dropStreams(CloudSpace.Safe)
        val wasOpen = safeEngine != null
        val open = safeEngine
        safeEngine = null
        dropSafeKey(open, stop = false)
        pendingSafe?.fill(0); pendingSafe = null
        safeThumbs.evictAll()
        File(context.cacheDir, "safe-open").deleteRecursively()
        if (wasOpen || safeState.value is SafePhase.Recovery) safeState.value = SafePhase.Locked()
    }

    // ---------------------------------------------------------------------------------------------
    // Files
    // ---------------------------------------------------------------------------------------------

    fun makeFolder(parent: String, name: String, encrypted: Boolean, space: CloudSpace = CloudSpace.Cloud, done: (String?) -> Unit = {}) {
        val engine = engineFor(space) ?: return
        scope.launch {
            val result = runCatching { engine.makeFolder(parent, name, encrypted) }
            changed(space)
            withContext(Dispatchers.Main) { done(result.exceptionOrNull()?.let(::authError)) }
        }
    }

    fun rename(id: String, name: String, space: CloudSpace = CloudSpace.Cloud) { val e = engineFor(space) ?: return; scope.launch { runCatching { e.rename(id, name) }; changed(space) } }
    fun move(id: String, parent: String, space: CloudSpace = CloudSpace.Cloud) { val e = engineFor(space) ?: return; scope.launch { runCatching { e.move(id, parent) }; changed(space) } }
    fun delete(id: String, space: CloudSpace = CloudSpace.Cloud) { val e = engineFor(space) ?: return; scope.launch { runCatching { e.delete(id) }; changed(space) } }

    /**
     * Queues [uris] for upload into [parent]. With [removeOriginals], each original is deleted from the phone once
     * its upload is safely stored; [done] gets how many originals couldn't be removed.
     */
    fun upload(uris: List<Uri>, parent: String, space: CloudSpace = CloudSpace.Cloud, removeOriginals: Boolean = false, done: (Int) -> Unit = {}) {
        val engine = engineFor(space) ?: return
        val all = uris.map { uri -> CloudTransfer(CloudOp.newId(), name(uri), upload = true, total = size(uri) ?: -1) to uri }
        // A file already in this folder (same name and size) isn't uploaded twice.
        val (twice, items) = all.partition { (t, _) -> t.total > 0 && duplicate(engine, parent, t.name, t.total) }
        transferState.update { it + twice.map { (t, _) -> t.copy(state = CloudTransfer.State.Done, done = t.total, error = SKIPPED) } + items.map { (t, _) -> t } }
        if (items.isEmpty()) return
        CloudService.start(context)
        transferJob(items.map { it.first.id }, space == CloudSpace.Safe) {
            var kept = 0
            for ((transfer, uri) in items) {
                ensureActive()
                queue.withLock {
                    set(transfer.id) { it.copy(state = CloudTransfer.State.Running) }
                    // The same file (by content) anywhere in this space isn't uploaded again (beta18); the phone copy stays.
                    alreadyThere(engine, space, transfer.total) { requireNotNull(context.contentResolver.openInputStream(uri)) { "File is unavailable." } }?.let { note ->
                        set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total, error = note) }
                        if (removeOriginals) kept++
                        return@withLock
                    }
                    runCatching {
                        engine.upload(source(uri, transfer.name), parent, journal(transfer.id, space, "uri:$uri")) { done, total -> set(transfer.id) { it.copy(done = done, total = total) } }
                    }.onSuccess { node ->
                        PrismLog.i("cloud", "Uploaded ${node.id} (${node.size} bytes) · parts ${node.parts.joinToString()}")
                        set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total) }
                        changed(space)
                        if (removeOriginals && !removeOriginal(uri)) kept++
                    }.onFailure { e ->
                        if (e is CancellationException) throw e
                        PrismLog.w("cloud", "Upload failed (${transfer.total} bytes): ${authError(e)}", e)
                        set(transfer.id) { it.copy(state = CloudTransfer.State.Failed, error = authError(e)) }
                        // beta96: Retry on Backup sends it again.
                        retries[transfer.id] = { upload(listOf(uri), parent, space, removeOriginals) }
                    }
                }
            }
            sendPreviews()
            settle()
            if (removeOriginals) withContext(Dispatchers.Main) { done(kept) }
        }
    }

    private fun removeOriginal(uri: Uri): Boolean = runCatching {
        android.provider.DocumentsContract.deleteDocument(context.contentResolver, uri)
    }.getOrElse { runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false) }

    /**
     * Uploads files from the phone's storage (the Files side, app backups) into [parent]. [after] runs for each file
     * once it's done, uploaded or not, so temporary copies can be removed.
     */
    fun uploadFiles(files: List<File>, parent: String, space: CloudSpace = CloudSpace.Cloud, after: (File, Boolean) -> Unit = { _, _ -> }) {
        uploadFilesIn(engineFor(space) ?: return, files, parent, space, after)
    }

    /** [uploadFiles] with [engine] itself (beta88: a folder going into the Safe keeps the engine it started with). */
    private fun uploadFilesIn(engine: CloudEngine, files: List<File>, parent: String, space: CloudSpace, after: (File, Boolean) -> Unit,
        moves: Map<String, String> = emptyMap()) {
        val all = files.filter { it.isFile }.map { CloudTransfer(CloudOp.newId(), it.name, upload = true, total = it.length()) to it }
        val (twice, items) = all.partition { (t, _) -> duplicate(engine, parent, t.name, t.total) }
        transferState.update { it + twice.map { (t, _) -> t.copy(state = CloudTransfer.State.Done, done = t.total, error = SKIPPED) } + items.map { (t, _) -> t } }
        twice.forEach { (_, f) -> after(f, true) }
        if (items.isEmpty()) return
        CloudService.start(context)
        transferJob(items.map { it.first.id }, space == CloudSpace.Safe) {
            for ((transfer, file) in items) queue.withLock {
                ensureActive()
                set(transfer.id) { it.copy(state = CloudTransfer.State.Running) }
                // beta97 (owner: "if some files of the folder already exist in cloud, don't upload the files twice, instead,
                // move the existing files in that uploaded folder"): the cloud's copy moves here instead (asked first).
                moves[file.path]?.let { id -> engine.index.get(id) }?.let { twin ->
                    val from = location(space, twin)
                    if (runCatching { engine.move(twin.id, parent) }.isSuccess) {
                        set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total, error = "Moved here from $from (it was in your cloud already)") }
                        changed(space)
                        after(file, true)
                        return@withLock
                    }
                }
                alreadyThere(engine, space, transfer.total) { file.inputStream() }?.let { note ->
                    set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total, error = note) }
                    after(file, true)
                    return@withLock
                }
                val result = runCatching { engine.upload(fileSource(file), parent, journal(transfer.id, space, "file:${file.path}")) { d, t -> set(transfer.id) { it.copy(done = d, total = t) } } }
                (result.exceptionOrNull() as? CancellationException)?.let { throw it }
                if (result.isSuccess) { set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total) }; changed(space) }
                else {
                    PrismLog.w("cloud", "Upload failed (${transfer.total} bytes): ${authError(result.exceptionOrNull()!!)}", result.exceptionOrNull())
                    set(transfer.id) { it.copy(state = CloudTransfer.State.Failed, error = authError(result.exceptionOrNull()!!)) }
                    // beta96: Retry on Backup sends it again.
                    retries[transfer.id] = { uploadFilesIn(engine, listOf(file), parent, space, after) }
                }
                after(file, result.isSuccess)
            }
            sendPreviews()
            settle()
        }
    }

    /**
     * beta56 (owner): a folder from the Files side goes up whole, as the folder with its sub-folders under [under]
     * (the cloud's "From phone"), each file into the matching cloud folder. Hidden files and folders are left out;
     * a file already in its cloud folder (same name and size) is skipped, so sending a folder again adds only what's
     * new. Returns how many files were queued.
     */
    suspend fun uploadFolder(folder: File, under: List<String>, from: String = CloudIndex.ROOT, space: CloudSpace = CloudSpace.Cloud,
        after: (File, Boolean) -> Unit = { _, _ -> }, moves: Map<String, String> = emptyMap()): Int {
        val files = kotlinx.coroutines.withContext(Dispatchers.IO) {
            folder.walkTopDown().onEnter { it == folder || !it.name.startsWith(".") }
                .filter { it.isFile && !it.name.startsWith(".") }.toList()
        }
        // beta72: new folders inside a cloud folder follow it (encrypted or not); at the top they're encrypted, as before.
        // beta88: also into the Safe, where everything is encrypted with the Safe's key (kept to the end if it locks).
        val engine = engineFor(space) ?: throw CloudTransferException(if (space == CloudSpace.Safe) "The Safe is locked." else "The cloud is locked.")
        val encrypted = engine.encrypts(from)
        if (files.isEmpty()) { ensureFolderIn(engine, under + folder.name, encrypted, from); return 0 }
        val byFolder = files.groupBy { it.parentFile!!.relativeTo(folder).path }.toSortedMap()
        for ((inside, list) in byFolder) {
            val parent = ensureFolderIn(engine, under + folder.name + inside.split(File.separatorChar).filter { it.isNotBlank() }, encrypted, from)
            uploadFilesIn(engine, list, parent, space, after, moves)
        }
        PrismLog.i("cloud", "Folder queued for upload (${files.size} files in ${byFolder.size} folders)")
        return files.size
    }

    /** A file on the phone's storage as an upload, with its exact size. */
    internal fun fileSource(file: File, sourceId: String? = null): CloudSource {
        val uri = Uri.fromFile(file)
        val base = source(uri, file.name, sourceId, file.lastModified())
        return CloudSource(base.name, file.length(), base.mime, base.modified, { file.inputStream() }, base.thumbnail,
            base.width, base.height, base.durationMs, base.source)
    }

    /**
     * beta72: [folder] from the phone goes up whole into the cloud folder [parent] (the Cloud's Upload picker), off the
     * screen's lifetime so leaving the picker doesn't stop it.
     */
    fun uploadFolderInto(folder: File, parent: String, space: CloudSpace = CloudSpace.Cloud, removeOriginals: Boolean = false,
        moves: Map<String, String> = emptyMap()) {
        // beta88 (owner: "no folder uploading option in the safe"): into the Safe too. With [removeOriginals] (Move),
        // each file is deleted from the phone once it's stored, then the folders it leaves empty.
        val after: (File, Boolean) -> Unit = if (!removeOriginals) { _, _ -> } else { file, stored -> if (stored) runCatching { dev.nostafobic.prism.files.PhoneFiles.delete(context, file) } }
        // A job of its own too, so the Safe locking while its folders are being made waits for it.
        transferJob(emptyList(), space == CloudSpace.Safe) {
            runCatching { uploadFolder(folder, emptyList(), parent, space, after, moves) }.onFailure { e ->
                if (e is CancellationException) throw e
                PrismLog.w("cloud", "Folder upload: ${e.javaClass.simpleName}")
            }
            if (removeOriginals) transferJob(emptyList(), space == CloudSpace.Safe) {
                // After the last of its files (uploads run one at a time on the same queue).
                queue.withLock { }
                folder.walkBottomUp().filter { it.isDirectory }.forEach { dir -> if (dir.listFiles().isNullOrEmpty()) runCatching { dir.delete() } }
            }
        }
    }

    /**
     * beta88 (owner: "there is no option to move a folder/file from cloud → private safe in the cloud explorer"; chose
     * Move, and the other way too; "let the user know what's happening"): moves [ids] (files and folders) from [from]
     * into the folder [parent] of [to]. Telegram can't change how a file is encrypted where it is, so each file is
     * downloaded into PRISM's private cache, uploaded into the other space (with its key), and deleted from where it was
     * only after that upload is stored. Folders keep their structure; a folder goes once nothing is left in it. Runs on
     * the transfer queue, one file at a time, each as one row ("Moving to the Safe"); [done] gets how many moved and
     * how many failed (those stay where they were).
     */
    fun moveAcross(ids: List<String>, from: CloudSpace, to: CloudSpace, parent: String, done: (moved: Int, failed: Int) -> Unit = { _, _ -> }) {
        val source = engineFor(from) ?: return done(0, ids.size)
        val target = engineFor(to) ?: return done(0, ids.size)
        val where = if (to == CloudSpace.Safe) "the Safe" else "the cloud"
        // Every file to move, with the folders above it (from the selected item down); empty folders go as folders.
        val work = ArrayList<Pair<CloudNode, List<String>>>()
        val folders = ArrayList<String>()
        for (id in ids) {
            val node = source.index.get(id) ?: continue
            if (!node.folder) { work += node to emptyList(); continue }
            folders += node.id
            val start = source.index.path(node.id).size - 1
            (listOf(node.id) + source.index.descendants(node.id)).mapNotNull { source.index.get(it) }
                .filter { !it.folder || source.index.children(it.id).isEmpty() }
                .forEach { item -> work += item to source.index.path(item.parent).map { it.name }.drop(start) }
        }
        val items = work.map { (node, path) -> CloudTransfer(CloudOp.newId(), node.name, upload = true, total = if (node.folder) 0 else node.size * 2, moveTo = where) to (node to path) }
        if (items.isEmpty()) return done(0, 0)
        transferState.update { it + items.map { (t, _) -> t } }
        CloudService.start(context)
        transferJob(items.map { it.first.id }, from == CloudSpace.Safe || to == CloudSpace.Safe) {
            var moved = 0
            var failed = 0
            val cache = File(context.cacheDir, "move").apply { mkdirs() }
            for ((transfer, item) in items) queue.withLock {
                ensureActive()
                val (node, path) = item
                set(transfer.id) { it.copy(state = CloudTransfer.State.Running) }
                val result = runCatching {
                    val encrypted = target.encrypts(parent)
                    if (node.folder) { ensureFolderIn(target, path + node.name, encrypted, parent); return@runCatching }
                    // Room for one copy on the phone at a time (it's deleted before the next file).
                    if (cache.usableSpace < node.size + (64L shl 20)) throw CloudTransferException(
                        "Not enough free space on this phone to move it (it needs ${android.text.format.Formatter.formatShortFileSize(context, node.size)} for a moment).")
                    val into = ensureFolderIn(target, path, encrypted, parent)
                    // Under its own name in a folder of its own, so the upload keeps the name and type.
                    val dir = File(cache, transfer.id).apply { mkdirs() }
                    val copy = File(dir, node.name)
                    try {
                        copy.outputStream().use { out -> source.download(node, out) { d, _ -> set(transfer.id) { it.copy(done = d) } } }
                        if (node.modified > 0) copy.setLastModified(node.modified)
                        target.upload(fileSource(copy), into) { d, _ -> set(transfer.id) { it.copy(done = node.size + d) } }
                    } finally { dir.deleteRecursively() }
                    // Stored over there: now it can go from here.
                    source.delete(node.id)
                }
                (result.exceptionOrNull() as? CancellationException)?.let { throw it }
                if (result.isSuccess) { moved++; set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total) } }
                else {
                    failed++
                    PrismLog.w("cloud", "Move to $where failed: ${authError(result.exceptionOrNull()!!)}", result.exceptionOrNull())
                    set(transfer.id) { it.copy(state = CloudTransfer.State.Failed, error = authError(result.exceptionOrNull()!!)) }
                }
                changed(from); changed(to)
            }
            // The selected folders go once everything in them has moved (a failure keeps the folder and what's left).
            for (id in folders) if (source.index.descendants(id).none { source.index.get(it)?.folder == false }) runCatching { source.delete(id) }
            changed(from); changed(to)
            sendPreviews()
            settle()
            withContext(Dispatchers.Main) { done(moved, failed) }
        }
    }

    /** The folder at [names] under [from] (the top of the cloud), made where missing (encrypted unless [encrypted] is false). */
    suspend fun ensureFolder(names: List<String>, encrypted: Boolean = true, from: String = CloudIndex.ROOT, space: CloudSpace = CloudSpace.Cloud): String =
        ensureFolderIn(engineFor(space) ?: throw CloudTransferException(if (space == CloudSpace.Safe) "The Safe is locked." else "The cloud is locked."), names, encrypted, from)

    /** [ensureFolder] in [engine] itself (beta88: a transfer keeps the engine it started with, even if the Safe locks). */
    private suspend fun ensureFolderIn(engine: CloudEngine, names: List<String>, encrypted: Boolean, from: String): String {
        var parent = from
        for (name in names.filter { it.isNotBlank() }) {
            parent = engine.index.children(parent).firstOrNull { it.folder && it.name == name }?.id ?: engine.makeFolder(parent, name, encrypted).id
        }
        changed()
        return parent
    }

    /** Files and folders in the main cloud (and the Safe while it's open) whose names contain [text]. */
    fun search(text: String): List<Pair<CloudSpace, CloudNode>> {
        val clean = text.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty()) return emptyList()
        val main = engine?.index?.all().orEmpty().filter { clean in it.name.lowercase(Locale.ROOT) }.map { CloudSpace.Cloud to it }
        val safe = safeEngine?.index?.all().orEmpty().filter { clean in it.name.lowercase(Locale.ROOT) }.map { CloudSpace.Safe to it }
        return (main + safe).sortedWith(compareBy<Pair<CloudSpace, CloudNode>> { !it.second.folder }.thenByDescending { it.second.modified }).take(300)
    }

    /** Where [node] is: "Cloud / Photos / 2024". */
    fun location(space: CloudSpace, node: CloudNode): String {
        val index = engineFor(space)?.index ?: return ""
        val parents = index.path(node.parent).map { it.name }
        return (listOf(if (space == CloudSpace.Safe) "Safe" else "Cloud") + parents).joinToString(" / ")
    }

    /** Uploads already-built sources (camera roll); returns how many succeeded. */
    suspend fun uploadSources(sources: List<CloudSource>, parent: String, onEach: (CloudSource, Boolean) -> Unit = { _, _ -> }): Int {
        val engine = engine ?: return 0
        var ok = 0
        for (source in sources) {
            val transfer = CloudTransfer(CloudOp.newId(), source.name, upload = true, total = source.size)
            transferState.update { it + transfer }
            queue.withLock {
                set(transfer.id) { it.copy(state = CloudTransfer.State.Running) }
                // A backed-up photo or file whose content is already in the cloud counts as backed up (beta18).
                alreadyThere(engine, CloudSpace.Cloud, source.size, source.open)?.let { note ->
                    ok++
                    source.source?.let(::rememberSameContent)
                    set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total, error = note) }
                    onEach(source, true)
                    return@withLock
                }
                val result = runCatching { engine.upload(source, parent, journal(transfer.id, CloudSpace.Cloud, "backup:${source.source.orEmpty()}")) { d, t -> set(transfer.id) { it.copy(done = d, total = t) } } }
                if (result.isSuccess) {
                    ok++; set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total) }; changed()
                    // beta96: known as this phone's backup later (Cloud → Settings → This phone's backups).
                    source.source?.let { runCatching { PhoneSpace.rememberMine(context, it) } }
                }
                else {
                    PrismLog.w("cloud", "Backup upload failed (${transfer.total} bytes): ${authError(result.exceptionOrNull()!!)}", result.exceptionOrNull())
                    set(transfer.id) { it.copy(state = CloudTransfer.State.Failed, error = authError(result.exceptionOrNull()!!)) }
                }
                onEach(source, result.isSuccess)
            }
        }
        // Backups upload one file per call: the waiting previews go out with the tenth, at the end of the run, or
        // after a quiet 45 seconds.
        if (ok > 0) previewsSoon()
        settle()
        return ok
    }

    private var previewTimer: kotlinx.coroutines.Job? = null

    private fun previewsSoon() {
        previewTimer?.cancel()
        previewTimer = scope.launch { delay(45_000); sendPreviews() }
    }

    /** Sends the previews waiting for a pack (beta14), for the Cloud and the Safe, and shows them. */
    suspend fun sendPreviews() {
        for ((space, engine) in listOf(CloudSpace.Cloud to engine, CloudSpace.Safe to safeEngine)) {
            val e = engine ?: continue
            if (!e.previewsWaiting()) continue
            val sent = runCatching { e.flushPreviews() }
            sent.exceptionOrNull()?.let { PrismLog.w("cloud", "A preview pack couldn't be sent; it waits for the next try", it) }
            if (sent.isSuccess) { PrismLog.i("cloud", "Preview pack sent (${space.name})"); changed(space) }
        }
    }

    /** Downloads [node] into PRISM's cache and returns the file (for opening), or throws. Safe files go to a folder wiped on lock. */
    private val downloads = HashMap<String, kotlinx.coroutines.Deferred<File>>()

    /**
     * Downloads [node] into PRISM's cache and returns the file (for opening), or throws. The download runs in the
     * cloud's own scope (beta16): leaving the screen that asked for it no longer cancels it (it once failed with
     * "rememberCoroutineScope left the composition"); only Stop all does. Asking again while it runs waits for it.
     */
    suspend fun fetchToCache(node: CloudNode, space: CloudSpace = CloudSpace.Cloud): File {
        val key = transferKey(space, node.id)
        val download = synchronized(downloads) {
            downloads[key]?.takeIf { it.isActive } ?: scope.async(start = kotlinx.coroutines.CoroutineStart.LAZY) { fetchNow(node, space) }.also { d ->
                downloads[key] = d
                jobs += d
                d.invokeOnCompletion { synchronized(downloads) { if (downloads[key] === d) downloads.remove(key) }; jobs.remove(d) }
                d.start()
            }
        }
        return download.await()
    }

    private suspend fun fetchNow(asked: CloudNode, space: CloudSpace): File {
        val engine = engineFor(space) ?: throw CloudTransferException(if (space == CloudSpace.Safe) "The Safe is locked." else "The cloud is locked.")
        // A file listed with a temporary id (saved by beta14–16 while its message was still sending): read the list
        // again from Telegram, then download from where the file really is (beta17).
        val node = if (asked.parts.any(::unsentMessageId)) {
            PrismLog.w("cloud", "File ${asked.id} was listed with a temporary id; reading the list again")
            runCatching { engine.rebuild(); changed(space) }
            engine.index.get(asked.id) ?: asked
        } else asked
        val folder = File(context.cacheDir, (if (space == CloudSpace.Safe) "safe-open/" else "cloud-open/") + node.id).apply { mkdirs() }
        val target = File(folder, CloudEngine.sanitize(node.name))
        if (target.isFile && target.length() == node.size) return target
        val transfer = CloudTransfer(CloudOp.newId(), node.name, upload = false, total = node.size, node = transferKey(space, asked.id))
        transferState.update { it + transfer }
        CloudService.start(context)
        try {
            queue.withLock {
                set(transfer.id) { it.copy(state = CloudTransfer.State.Running) }
                val partial = File(folder, target.name + ".part")
                partial.outputStream().use { out -> engine.download(node, out) { d, t -> set(transfer.id) { it.copy(done = d, total = t) } } }
                partial.renameTo(target)
                set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total) }
            }
            PrismLog.i("cloud", "Downloaded ${node.id} (${node.size} bytes, ${node.parts.size} part(s))")
            return target
        } catch (e: Exception) {
            val stopped = e is CancellationException
            // Message ids are logged (never names); a * marks an id that isn't a sent message's, which would be a bug.
            PrismLog.w("cloud", "Download of ${node.id} ${if (stopped) "stopped" else "failed"} · ${node.size} bytes · parts " +
                node.parts.joinToString { "$it" + if (it and 0xFFFFFL != 0L) "*" else "" } + " · ${authError(e)}", if (stopped) null else e)
            // rc7 (owner: "if I stop a download/upload manually, then don't put them into the failed section"): a stopped
            // download's row goes; only a real failure stays under Failed.
            if (stopped) drop(transfer.id) else set(transfer.id) { it.copy(state = CloudTransfer.State.Failed, error = authError(e)) }
            throw e
        } finally { settle() }
    }

    // ---------------------------------------------------------------------------------------------
    // Streaming (beta32)
    // ---------------------------------------------------------------------------------------------

    /** Readers of the songs and videos played lately, newest last; older ones' downloaded data is dropped from TDLib's copy. */
    private val readers = LinkedHashMap<String, CloudReader>(8, 0.75f, true)
    private var warming: Job? = null

    /**
     * A reader for streaming node [id] of [space] (see [CloudReader]). Waits up to 20 s for the cloud to open (a
     * song resumed right after PRISM starts); the Safe must already be open.
     */
    suspend fun streamReader(space: CloudSpace, id: String): CloudReader {
        val key = "${space.name}:$id"
        synchronized(readers) { readers[key] }?.let { return it }
        val engine = engineFor(space) ?: run {
            if (space == CloudSpace.Safe) throw CloudLockedException("The Safe is locked.")
            resume()
            if (!awaitReady(20_000)) throw CloudLockedException("Open your cloud first.")
            engineFor(space) ?: throw CloudLockedException("Open your cloud first.")
        }
        val node = engine.index.get(id)?.takeIf { !it.folder } ?: throw CloudTransferException("This file isn't in your cloud any more.")
        // Videos need more coming ahead than songs (beta33): several MB a second at higher qualities.
        val reader = engine.reader(node, ahead = if (node.kind == CloudNode.Kind.Video) VIDEO_AHEAD else SONG_AHEAD)
        val dropped = synchronized(readers) {
            readers[key]?.let { return it }
            readers[key] = reader
            val old = ArrayList<CloudReader>()
            // At most six files, and (videos being big) at most 1.5 GB of them. Never one being played or the two
            // newest (playing and next): beta33 dropped a playing video's copy when the next one was readied (beta35).
            while (readers.size > 2 && (readers.size > STREAMS_KEPT || readers.values.sumOf { it.length } > STREAMS_BYTES)) {
                val spare = readers.entries.toList().dropLast(2).firstOrNull { it.value.users.get() == 0 } ?: break
                readers.remove(spare.key); old += spare.value
            }
            old
        }
        PrismLog.i("cloud", "Streaming ${node.id} (${node.size} bytes, ${node.parts.size} part(s))")
        val backend = backend
        if (dropped.isNotEmpty() && backend != null) scope.launch { dropped.forEach { r -> r.node.parts.forEach { runCatching { backend.release(it) } } } }
        return reader
    }

    /** Fetches the start of the song at [uri] ahead of time, so Next starts at once (beta32). Replaces the last one asked. */
    fun warmStream(uri: android.net.Uri) {
        val (space, id) = CloudStreams.parse(uri) ?: return
        warming?.cancel()
        warming = scope.launch {
            runCatching {
                val reader = streamReader(space, id)
                reader.users.incrementAndGet()
                try { reader.warm(0) } finally { reader.users.decrementAndGet() }
            }
        }
    }

    @Volatile private var connectionWarmed = 0L

    /**
     * Opens the connection to where Telegram keeps the cloud's files (beta35), by reading [node]'s first bytes, when a
     * list of songs or videos is shown: the first song tapped then doesn't wait for that connection. At most every
     * five minutes, and only a few kilobytes.
     */
    fun warmConnection(space: CloudSpace, node: CloudNode) {
        val now = System.currentTimeMillis()
        if (now - connectionWarmed < 300_000) return
        connectionWarmed = now
        scope.launch { runCatching { streamReader(space, node.id).warmHeader() }.onFailure { connectionWarmed = 0 } }
    }

    /** The cloud file a `prism-cloud://` address points at, if the cloud is open. */
    fun nodeFor(uri: android.net.Uri): Pair<CloudSpace, CloudNode>? {
        val (space, id) = CloudStreams.parse(uri) ?: return null
        return engineFor(space)?.index?.get(id)?.let { space to it }
    }

    private fun dropStreams(space: CloudSpace? = null) {
        warming?.cancel()
        synchronized(readers) { if (space == null) readers.clear() else readers.keys.removeAll { it.startsWith(space.name + ":") } }
    }

    /** A Safe image, decrypted into memory only (never written to storage). */
    suspend fun safeImage(node: CloudNode): Bitmap? {
        val engine = safeEngine ?: return null
        val out = java.io.ByteArrayOutputStream()
        engine.download(node, out)
        val bytes = out.toByteArray()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 2048 || bounds.outHeight / (sample * 2) >= 2048) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }).also { bytes.fill(0) }
    }

    /** Saves [node] to the phone (Downloads / PRISM / Cloud, or the chosen folder). */
    /** Downloads [node] and saves it in the phone's Cloud folder; finishes even if the screen that asked is left. */
    suspend fun save(node: CloudNode, destination: dev.nostafobic.prism.Destination, space: CloudSpace = CloudSpace.Cloud,
        inside: List<String> = emptyList()): dev.nostafobic.prism.SavedFile =
        scope.async {
            // beta94 (owner: saving from the cloud made a second copy of a file already on the phone): the same name and
            // size already in Downloads / PRISM / Cloud is that file; nothing is downloaded.
            // rc2: [inside] is the path of a saved folder's file under Cloud (the folder's own name first).
            withContext(Dispatchers.IO) { GrabFiles.existing(context, destination.copy(section = "Cloud"), node.name, node.size, inside) }?.let { return@async it }
            val file = fetchToCache(node, space)
            withContext(Dispatchers.IO) { GrabFiles.publish(context, file, destination.copy(section = "Cloud"), node.name, inside) }
        }.also { d -> jobs += d; d.invokeOnCompletion { jobs.remove(d) } }.await()

    /** How a [saveAll] went: [saved] of [total] (of which [already] were on the phone), [stopped] by the user, [error] the first failure. */
    data class SaveReport(val total: Int, val saved: Int, val already: Int, val stopped: Int, val error: String?)

    /**
     * rc7 (owner: tapping download showed "Saved 0 of 1" while the download went on): saves [files] one by one on
     * PRISM's own scope, so leaving the screen that asked (to watch it on Backup) no longer ends the count as a
     * failure; a file the user stopped is counted as stopped, not failed. [done] runs on the main thread.
     */
    fun saveAll(files: List<Pair<CloudNode, List<String>>>, destination: dev.nostafobic.prism.Destination, space: CloudSpace,
        done: (SaveReport) -> Unit) {
        scope.launch {
            var saved = 0; var already = 0; var failed = 0; var error: String? = null
            for ((node, inside) in files) {
                try { if (save(node, destination, space, inside).existed) already++; saved++ }
                // Stopped (Stop all): this one and the ones after it aren't saved, and aren't failures.
                catch (e: CancellationException) { if (!isActive) throw e; break }
                catch (e: Exception) { failed++; if (error == null) error = e.message ?: "Couldn't save ${node.name}." }
            }
            val report = SaveReport(files.size, saved, already, files.size - saved - failed, error)
            withContext(Dispatchers.Main) { done(report) }
        }
    }

    private val jobs = java.util.concurrent.CopyOnWriteArrayList<Job>()
    /** beta88: transfers into or out of the Safe, with their rows, so the Safe locking stops them first. */
    private val safeJobs = java.util.concurrent.CopyOnWriteArrayList<Pair<Job, List<String>>>()

    /**
     * Runs a transfer of [rows] on PRISM's scope, stopped by Stop all. One that touches the Safe ([safe]) is also
     * stopped when the Safe locks (see [dropSafeKey]).
     */
    private fun transferJob(rows: List<String>, safe: Boolean, block: suspend CoroutineScope.() -> Unit) {
        val job = scope.launch(block = block)
        jobs += job
        if (safe) { val entry = job to rows; safeJobs += entry; job.invokeOnCompletion { safeJobs.remove(entry) } }
        job.invokeOnCompletion { jobs.remove(job) }
    }

    /**
     * beta88: forgets the Safe's key. The Safe's engine encrypts with this very array, so it is never wiped while a
     * transfer into or out of the Safe still runs: before, one carried on with an all-zero key. The owner chose "finish,
     * then forget": the Safe's screen locks at once, transfers already running finish with the key they started with
     * (sending their previews and saving the Safe's list), and then it's wiped. [stop] (the Safe being reset) stops
     * them instead. Nothing new can be opened from the Safe until it's unlocked again.
     */
    private fun dropSafeKey(engine: CloudEngine?, stop: Boolean) {
        val key = safeKey ?: return
        safeKey = null
        if (safeJobs.none { it.first.isActive }) { key.fill(0); return }
        if (stop) {
            val running = safeJobs.filter { it.first.isActive }
            val rows = running.flatMap { it.second }.toSet()
            // rc7: stopped rows go (they aren't failures).
            transferState.update { list ->
                list.filterNot { it.id in rows && (it.state == CloudTransfer.State.Waiting || it.state == CloudTransfer.State.Running) }
            }
            running.forEach { it.first.cancel() }
        }
        scope.launch {
            // Jobs a running one starts (a folder's files) are waited for too.
            while (true) {
                val active = safeJobs.filter { it.first.isActive }
                if (active.isEmpty()) break
                active.forEach { it.first.join() }
            }
            if (!stop && engine != null && safeEngine == null) {
                runCatching { if (engine.previewsWaiting()) engine.flushPreviews() }
                    .onFailure { PrismLog.w("safe", "The Safe's previews couldn't be sent after it locked", it) }
                runCatching { secrets.putPlain(SAFE_INDEX, CloudCrypto.b64(CloudCrypto.seal(key, engine.index.json().toString().toByteArray(), SAFE_INDEX_PURPOSE))) }
            }
            key.fill(0)
            settle()
        }
    }

    /** A note for a file whose content is already in [space], or null (beta18). Never stops an upload if the check fails. */
    private suspend fun alreadyThere(engine: CloudEngine, space: CloudSpace, size: Long, open: () -> java.io.InputStream): String? {
        val twin = runCatching { engine.sameContent(size, open) }.getOrNull() ?: return null
        PrismLog.i("cloud", "Skipped a file already in the cloud ($size bytes, same content as ${twin.id})")
        return "Same file already in ${location(space, twin)} (${twin.name}), skipped"
    }

    private val sameContentPrefs get() = context.getSharedPreferences("prism.cloud.same", Context.MODE_PRIVATE)

    /** Backup items skipped because their content was already in the cloud, so backups don't check them again. */
    fun knownSameContent(): Set<String> = sameContentPrefs.getStringSet("keys", emptySet()).orEmpty()

    private fun rememberSameContent(key: String) = synchronized(sameContentPrefs) {
        sameContentPrefs.edit().putStringSet("keys", knownSameContent() + key).apply()
    }

    private fun duplicate(engine: CloudEngine, parent: String, name: String, size: Long) =
        engine.index.children(parent).any { !it.folder && it.name == name && it.size == size }

    // ---------------------------------------------------------------------------------------------------------------
    // beta96: uploads that carry on after PRISM was closed, and Retry
    // ---------------------------------------------------------------------------------------------------------------

    /**
     * beta96 (owner: "make a reverse feature too"): downloads the files Free up space removed back to where they were,
     * each shown on Backup; one whose cloud copy is gone leaves the list. [done] gets how many came back.
     */
    internal fun bringBack(items: List<PhoneSpace.Freed>, done: (Int) -> Unit = {}) {
        val engine = engine ?: return
        CloudService.start(context)
        transferJob(emptyList(), false) {
            var back = 0
            val settled = HashSet<String>()
            for (item in items) {
                ensureActive()
                val node = engine.index.get(item.node)
                if (node == null) { settled += item.path; continue }
                val target = File(item.path)
                if (target.isFile && target.length() == node.size) { settled += item.path; back++; continue }
                runCatching {
                    val cached = fetchToCache(node)
                    withContext(Dispatchers.IO) {
                        target.parentFile?.mkdirs()
                        val temp = File(target.parentFile, ".prism-${target.name}.part")
                        cached.copyTo(temp, overwrite = true)
                        if (!temp.renameTo(target)) { temp.delete(); error("Couldn't put ${node.name} back.") }
                        android.media.MediaScannerConnection.scanFile(context, arrayOf(target.path), null, null)
                    }
                }.onSuccess { settled += item.path; back++ }
                    .onFailure { e -> if (e is CancellationException) throw e; PrismLog.w("cloud", "Bring back: ${e.javaClass.simpleName}") }
            }
            PhoneSpace.forget(context, settled)
            settle()
            withContext(Dispatchers.Main) { done(back) }
        }
    }

    /**
     * beta96 (owner: "make a button to delete all files from the cloud that are backed up from that particular phone"):
     * deletes [nodes] from the cloud: a folder whose files are all among them goes as one, the rest one by one. [done]
     * gets how many files went.
     */
    fun deletePhoneBackups(nodes: List<CloudNode>, done: (Int) -> Unit = {}) {
        val engine = engine ?: return
        transferJob(emptyList(), false) {
            val ids = nodes.map { it.id }.toHashSet()
            val index = engine.index
            fun files(folder: String) = index.descendants(folder).mapNotNull { index.get(it) }.filter { !it.folder }
            val whole = index.all().filter { it.folder && it.id != CloudIndex.ROOT }.filter { f -> files(f.id).let { it.isNotEmpty() && it.all { n -> n.id in ids } } }
            val outer = whole.filter { f -> whole.none { g -> g.id != f.id && index.isInside(f.id, g.id) } }
            val covered = outer.flatMap { files(it.id) }.map { it.id }.toHashSet()
            for (folder in outer) { ensureActive(); runCatching { engine.delete(folder.id) } }
            var gone = covered.count { index.get(it) == null }
            for (node in nodes) { ensureActive(); if (node.id !in covered && index.get(node.id) != null) runCatching { engine.delete(node.id) }.onSuccess { gone++ } }
            changed()
            withContext(Dispatchers.Main) { done(gone) }
        }
    }

    /** beta97: a file of a folder about to be uploaded whose exact copy is already in the cloud, and where it is now. */
    data class Twin(val file: File, val node: CloudNode, val where: String)

    /**
     * beta97: the files of [folders] (as a folder upload takes them: hidden ones left out) whose exact content is already
     * in [space] somewhere: same size first, then the same SHA-256. For the question before the upload.
     */
    suspend fun folderTwins(folders: List<File>, space: CloudSpace = CloudSpace.Cloud): List<Twin> = withContext(Dispatchers.IO) {
        val engine = engineFor(space) ?: return@withContext emptyList()
        val bySize = engine.index.all().filter { !it.folder && it.size > 0 && it.sha256.isNotBlank() }.groupBy { it.size }
        if (bySize.isEmpty()) return@withContext emptyList()
        folders.flatMap { folder ->
            folder.walkTopDown().onEnter { it == folder || !it.name.startsWith(".") }.filter { it.isFile && !it.name.startsWith(".") && it.length() in bySize }.toList()
        }.mapNotNull { file ->
            ensureActive()
            val sha = runCatching {
                val digest = CloudCrypto.sha256()
                file.inputStream().use { input -> val b = ByteArray(1 shl 16); while (true) { val n = input.read(b); if (n < 0) break; digest.update(b, 0, n) } }
                digest.digest().joinToString("") { "%02x".format(it) }
            }.getOrNull() ?: return@mapNotNull null
            bySize[file.length()]?.firstOrNull { it.sha256.equals(sha, ignoreCase = true) }?.let { Twin(file, it, location(space, it)) }
        }
    }

    /** Failed uploads that can be sent again from Backup's Retry: the transfer's id → queue it again. */
    private val retries = java.util.concurrent.ConcurrentHashMap<String, () -> Unit>()

    fun canRetry(id: String) = retries.containsKey(id)

    /** Sends the failed transfers [ids] again (their rows go; new ones come). */
    fun retry(ids: Collection<String>) {
        val again = ids.mapNotNull { id -> retries.remove(id)?.let { id to it } }
        if (again.isEmpty()) return
        transferState.update { list -> list.filter { t -> again.none { it.first == t.id } } }
        again.forEach { (_, send) -> send() }
    }

    private val journalDir get() = File(context.filesDir, "cloud-uploads").apply { mkdirs() }

    /**
     * Where an upload keeps its place ([UploadResume]) after each part: a small file of PRISM's. The file's own key is
     * sealed with this phone's Keystore ([DeviceSecrets]); without it (no Keystore) the place is kept without the key,
     * so the parts can still be cleared away. [from] says where the file is read from ("file:", "uri:", "backup:").
     */
    private fun journal(transfer: String, space: CloudSpace, from: String): UploadJournal = object : UploadJournal {
        val file = File(journalDir, "$transfer.json")
        override fun save(state: UploadResume) {
            val json = JSONObject().put("transfer", transfer).put("space", if (space == CloudSpace.Safe) "safe" else "cloud").put("from", from)
                .put("id", state.id).put("parent", state.parent).put("name", state.name).put("encrypted", state.encrypted)
                .put("size", state.size).put("part", state.part).put("sent", org.json.JSONArray(state.sent))
            state.key?.let { k -> runCatching { secrets.seal(k) }.getOrNull()?.let { json.put("key", it) } }
            state.prefix?.let { json.put("prefix", CloudCrypto.b64(it)) }
            val temp = File(journalDir, "$transfer.tmp")
            temp.writeText(json.toString())
            temp.renameTo(file)
        }
        override fun clear() { file.delete() }
    }

    private fun readJournal(json: JSONObject): UploadResume? = runCatching {
        val sent = json.getJSONArray("sent").let { a -> (0 until a.length()).map { a.getLong(it) } }
        UploadResume(json.getString("id"), json.getString("parent"), json.getString("name"), json.getBoolean("encrypted"),
            json.optString("key").takeIf { it.isNotBlank() }?.let { secrets.open(it) },
            json.optString("prefix").takeIf { it.isNotBlank() }?.let { CloudCrypto.unb64(it) }, json.getLong("size"), json.getLong("part"), sent)
    }.getOrNull()

    /**
     * beta96 (owner: "if the app is killed in background and the upload stops, reopening the app doesn't resume it …
     * make sure the chunks of broken uploaded files are deleted from telegram"): once the cloud is open, each upload
     * that was cut off carries on from its next part when its file can still be read as it was (from the phone's
     * storage, or a file another app shared that PRISM may still read); otherwise its parts are deleted from the
     * channel. Backups aren't carried on (their next run sends the file again); the Safe's only when it's open.
     */
    private suspend fun resumeUploads() {
        val files = journalDir.listFiles().orEmpty().filter { it.name.endsWith(".json") }
        for (f in files) {
            val json = runCatching { JSONObject(f.readText()) }.getOrNull() ?: run { f.delete(); null } ?: continue
            val state = readJournal(json) ?: run { f.delete(); null } ?: continue
            val space = if (json.optString("space") == "safe") CloudSpace.Safe else CloudSpace.Cloud
            val engine = engineFor(space) ?: continue
            val from = json.optString("from")
            val transfer = json.optString("transfer").ifBlank { CloudOp.newId() }
            if (engine.index.get(state.id) != null) { f.delete(); continue }
            val source: CloudSource? = runCatching {
                when {
                    from.startsWith("file:") -> File(from.removePrefix("file:")).takeIf { it.isFile && it.length() == state.size }?.let { fileSource(it) }
                    from.startsWith("uri:") -> Uri.parse(from.removePrefix("uri:")).takeIf { uri -> size(uri) == state.size &&
                        context.contentResolver.openInputStream(uri)?.use { true } == true }?.let { source(it, state.name) }
                    else -> null
                }
            }.getOrNull()
            val resumable = source != null && (!state.encrypted || (state.key != null && state.prefix != null))
            if (!resumable) {
                runCatching { if (engine.abandon(state)) PrismLog.i("cloud", "A cut-off upload's ${state.sent.size} part(s) were deleted from the channel") }
                f.delete()
                continue
            }
            PrismLog.i("cloud", "Carrying on a cut-off upload after ${state.sent.size} part(s)")
            val row = CloudTransfer(transfer, source!!.name, upload = true, total = state.size, done = state.part * state.sent.size, state = CloudTransfer.State.Waiting)
            transferState.update { list -> list.filter { it.id != transfer } + row }
            CloudService.start(context)
            transferJob(listOf(transfer), space == CloudSpace.Safe) {
                queue.withLock {
                    set(transfer) { it.copy(state = CloudTransfer.State.Running) }
                    val result = runCatching { engine.upload(source, state.parent, journal(transfer, space, from), state) { d, t -> set(transfer) { it.copy(done = d, total = t) } } }
                    (result.exceptionOrNull() as? CancellationException)?.let { throw it }
                    if (result.isSuccess) { set(transfer) { it.copy(state = CloudTransfer.State.Done, done = it.total) }; changed(space) }
                    else set(transfer) { it.copy(state = CloudTransfer.State.Failed, error = authError(result.exceptionOrNull()!!)) }
                }
                sendPreviews()
                settle()
            }
        }
    }

    /**
     * Stops every upload and download now (beta11): running ones are cancelled (a part already sent is removed from
     * the channel), waiting ones are dropped, and a camera or folder backup in progress stops too.
     */
    fun stopTransfers() {
        jobs.forEach { it.cancel() }; jobs.clear()
        CameraBackup.stop(context)
        // rc7 (owner: a stopped download or upload isn't a failure): the stopped rows go, instead of waiting under Failed.
        val stopped = transferState.value.filter { it.state == CloudTransfer.State.Waiting || it.state == CloudTransfer.State.Running }.map { it.id }.toSet()
        transferState.update { list -> list.filterNot { it.id in stopped } }
        retries.keys.removeAll(stopped)
        settle()
    }

    private fun drop(id: String) { transferState.update { list -> list.filterNot { it.id == id } }; retries.remove(id) }

    fun clearFinished() = transferState.update { list -> list.filter { it.state == CloudTransfer.State.Waiting || it.state == CloudTransfer.State.Running } }

    /** rc3: Backup → Done's or Failed's Clear: only the rows of [state] go (failed ones can't be retried after). */
    fun clearFinished(state: CloudTransfer.State) {
        if (state == CloudTransfer.State.Waiting || state == CloudTransfer.State.Running) return
        val gone = transferState.value.filter { it.state == state }.map { it.id }.toSet()
        transferState.update { list -> list.filter { it.id !in gone } }
        retries.keys.removeAll(gone)
    }

    private fun set(id: String, change: (CloudTransfer) -> CloudTransfer) = transferState.update { list -> list.map { if (it.id == id) change(it) else it } }

    private fun settle() {
        if (transferState.value.none { it.state == CloudTransfer.State.Waiting || it.state == CloudTransfer.State.Running }) CloudService.stop(context)
    }

    /** The decrypted preview of [node], cached in memory (Safe previews are dropped when it locks). */
    suspend fun thumbnail(node: CloudNode, space: CloudSpace = CloudSpace.Cloud): Bitmap? {
        if (node.thumb == null) return null
        val cache = if (space == CloudSpace.Safe) safeThumbs else thumbs
        cache.get(node.id)?.let { return it }
        if (space == CloudSpace.Cloud) withContext(Dispatchers.IO) { sharpPreview(node) }?.let { cache.put(node.id, it); return it }
        val engine = engineFor(space) ?: return null
        // A few at a time: a folder of previews all at once made Telegram slow PRISM down (FLOOD_WAIT on small downloads).
        val bytes = previewGate.withPermit { runCatching { engine.thumbnail(node) }.getOrNull() } ?: return null
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also { cache.put(node.id, it) }
    }

    private val previewGate = kotlinx.coroutines.sync.Semaphore(3)

    /**
     * beta43: a song's cover, for lists, the mini player and the queue. Songs uploaded since beta43 carry it as their
     * preview. For older ones the picture in the song's tags is read from the cloud once (only the parts of the file
     * the tags are in, through the streaming reader), shown, and attached as the file's preview, encrypted like any
     * other, so it isn't read again here or on another phone. Songs without a picture are remembered on this phone
     * (their ids only), so they aren't read again either.
     */
    suspend fun cover(node: CloudNode, space: CloudSpace = CloudSpace.Cloud): Bitmap? {
        if (node.thumb != null) return thumbnail(node, space)
        if (node.folder || node.kind != CloudNode.Kind.Audio || node.size <= 0) return null
        val cache = if (space == CloudSpace.Safe) safeThumbs else thumbs
        cache.get(node.id)?.let { return it }
        if (node.id in coverPrefs.getStringSet(NO_COVER, emptySet()).orEmpty()) return null
        val engine = engineFor(space) ?: return null
        val found = coverGate.withPermit {
            cache.get(node.id)?.let { return it }
            withContext(Dispatchers.IO) { runCatching { songCover(engine.reader(node, ahead = 0)) } }
        }
        // TDLib's copy of the parts read isn't kept, unless the song is being played.
        val playing = synchronized(readers) { "${space.name}:${node.id}" in readers }
        if (!playing) backend?.let { b -> scope.launch { node.parts.forEach { runCatching { b.release(it) } } } }
        val bytes = found.getOrNull()
        if (found.isSuccess && bytes == null) {
            val none = coverPrefs.getStringSet(NO_COVER, emptySet()).orEmpty()
            coverPrefs.edit().putStringSet(NO_COVER, (none + node.id).toList().takeLast(5_000).toSet()).apply()
        }
        found.exceptionOrNull()?.let { PrismLog.w("cloud", "A song's cover couldn't be read (${node.id}): ${it.javaClass.simpleName}") }
        bytes ?: return null
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        cache.put(node.id, bitmap)
        runCatching { engine.addPreview(node, bytes) }
        coverFlush?.cancel()
        coverFlush = scope.launch { delay(8_000); sendPreviews() }
        return bitmap
    }

    /** The cover of the cloud song at a `prism-cloud://` [uri] (beta43), or null. */
    suspend fun coverFor(uri: Uri): Bitmap? {
        val (space, id) = CloudStreams.parse(uri) ?: return null
        val node = engineFor(space)?.index?.get(id) ?: return null
        return cover(node, space)
    }

    private val coverGate = kotlinx.coroutines.sync.Semaphore(2)
    private var coverFlush: Job? = null
    private val coverPrefs get() = context.getSharedPreferences("prism.cloud.covers", Context.MODE_PRIVATE)

    // ---------------------------------------------------------------------------------------------
    // Sources
    // ---------------------------------------------------------------------------------------------

    private fun name(uri: Uri) = runCatching { GrabFiles.fileName(context, uri) }.getOrDefault("file")
    private fun size(uri: Uri): Long? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null }
    }.getOrNull()

    internal fun source(uri: Uri, name: String = name(uri), sourceId: String? = null, modified: Long = System.currentTimeMillis()): CloudSource {
        // beta50: a plain "binary file" type from the sending app says nothing; the name's own type is used then.
        val mime = context.contentResolver.getType(uri)?.takeUnless { it.isBlank() || it == "application/octet-stream" } ?: GrabFiles.mimeType(name)
        val visual = mime.startsWith("image/") || mime.startsWith("video/")
        val (w, h, duration) = if (visual) dimensions(uri, mime) else Triple(0, 0, 0L)
        return CloudSource(
            name, size(uri) ?: -1, mime, modified,
            open = { context.contentResolver.openInputStream(uri) ?: throw CloudTransferException("PRISM can't read $name.") },
            // beta43: a song's preview is the cover in its tags.
            thumbnail = if (visual) ({ preview(uri, mime) }) else if (mime.startsWith("audio/")) ({
                runCatching { MediaMetadataRetriever().use { r -> r.setDataSource(context, uri); r.embeddedPicture } }.getOrNull()?.let(::coverPreview)
            }) else null,
            width = w, height = h, durationMs = duration, source = sourceId,
        )
    }

    private fun dimensions(uri: Uri, mime: String): Triple<Int, Int, Long> = runCatching {
        if (mime.startsWith("video/")) MediaMetadataRetriever().use { r ->
            r.setDataSource(context, uri)
            Triple(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0,
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0,
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L)
        } else {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
            Triple(o.outWidth.coerceAtLeast(0), o.outHeight.coerceAtLeast(0), 0L)
        }
    }.getOrDefault(Triple(0, 0, 0L))

    /**
     * A JPEG preview, made on the phone. beta91 (owner: "the preview image quality are pretty low … including cloud"):
     * longest side [PREVIEW_PX] (it was 320 px, blurry on today's screens).
     */
    private fun preview(uri: Uri, mime: String): ByteArray? {
        val px = PREVIEW_PX
        val bitmap = runCatching { context.contentResolver.loadThumbnail(uri, Size(px, px), null) }.getOrNull()
            ?: if (mime.startsWith("video/")) runCatching {
                MediaMetadataRetriever().use { r -> r.setDataSource(context, uri); r.getScaledFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, px, px) }
            }.getOrNull()
            else runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= px && bounds.outHeight / (sample * 2) >= px) sample *= 2
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            }.getOrNull()
        bitmap ?: return null
        return previewJpeg(bitmap)
    }

    /** beta91: sharp previews of cloud photos opened on this phone, sealed with its Keystore key (never the Safe's). */
    private val sharpDir get() = File(context.filesDir, "cloud-sharp")

    /**
     * beta91 (owner chose "new ones + as you view"): a photo uploaded before beta91 has a small preview. When it's
     * opened full screen (downloaded then anyway), a sharp one is made from it and kept on this phone, sealed like the
     * cloud's other data, so its tile is sharp from then on. The newest [SHARP_KEEP] are kept; signing out removes them.
     */
    suspend fun keepSharpPreview(node: CloudNode, file: File) = withContext(Dispatchers.IO) {
        if (node.kind != CloudNode.Kind.Image || File(sharpDir, node.id).exists()) return@withContext
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= PREVIEW_PX && bounds.outHeight / (sample * 2) >= PREVIEW_PX) sample *= 2
            val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return@runCatching
            sharpDir.mkdirs()
            File(sharpDir, node.id).writeText(secrets.seal(previewJpeg(bitmap)))
            thumbs.remove(node.id)
            val kept = sharpDir.listFiles().orEmpty()
            if (kept.size > SHARP_KEEP) kept.sortedBy { it.lastModified() }.take(kept.size - SHARP_KEEP).forEach { old -> old.delete() }
        }.onFailure { PrismLog.w("cloud", "A sharp preview couldn't be kept: ${it.javaClass.simpleName}") }
    }

    private fun sharpPreview(node: CloudNode): Bitmap? {
        val f = File(sharpDir, node.id).takeIf { it.isFile } ?: return null
        val bytes = runCatching { secrets.open(f.readText()) }.getOrNull() ?: return null
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    companion object {
        /** The log is tidied by itself at most this often (beta72). */
        private const val TIDY_EVERY_MS = 24 * 3_600_000L
        private const val NO_COVER = "none"
        /** beta91: the longest side of a preview (was 320 px). */
        const val PREVIEW_PX = 720
        private const val SHARP_KEEP = 800

        /** [bitmap] no bigger than [PREVIEW_PX] on its longest side, as a JPEG. */
        internal fun previewJpeg(bitmap: Bitmap): ByteArray {
            val longest = maxOf(bitmap.width, bitmap.height)
            val scaled = if (longest > PREVIEW_PX) {
                val f = PREVIEW_PX.toFloat() / longest
                Bitmap.createScaledBitmap(bitmap, (bitmap.width * f).toInt().coerceAtLeast(1), (bitmap.height * f).toInt().coerceAtLeast(1), true)
            } else bitmap
            return ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, 82, it) }.toByteArray()
        }
        private const val CONNECTED = "connected"
        private const val API_ID = "apiId"
        private const val API_HASH = "apiHash"
        private const val DB_KEY = "tdlibKey"
        private const val CHANNEL = "channel"
        private const val MASTER = "master"
        private const val INDEX = "index"
        private const val KEYCHAIN_SEEN = "keychain"
        /** "chat:message" of the cloud's key message, so it's fetched directly next time (beta13). */
        private const val KEYCHAIN_AT = "keychainAt"
        private const val SAFE_KEYCHAIN = "safeKeychain"
        private const val SAFE_INDEX = "safeIndex"
        private const val SAFE_BIO = "safeBiometric"
        private const val SAFE_STRICT = "safeStrict"
        private const val SAFE_KEY = "safeKey"
        /** Ids of "Safe deleted" entries this phone has acted on (beta19). */
        private const val SAFE_RESETS = "safeResets"
        /** Up to beta30: "pin" or "password" for the Safe, moved into [SAFE_LOCKS] on the first keychain seen. */
        private const val SAFE_TYPE = "safeType"
        /** How each Safe keychain opens (beta31, [SafeLockTypes]). Kept through sign-out and a re-read log. */
        private const val SAFE_LOCKS = "safeLocks"
        private const val SAFE_FINGER_OFF = "safeFingerOff"
        private const val PROFILE_NAME = "profileName"
        private const val PROFILE_USER = "profileUser"
        private const val SAFE_INDEX_PURPOSE = "prism-safe-index-v1"
        /** How long TDLib may keep trying to connect before the account photo says "No connection" (beta28). */
        internal const val STUCK_MS = 20_000L
        /** How many songs' downloaded data stays in TDLib's copy for replaying (beta32). */
        private const val STREAMS_KEPT = 6
        /** …and at most this much of them, since videos are big (beta33). */
        private const val STREAMS_BYTES = 1536L shl 20
        private const val SONG_AHEAD = 4L shl 20
        private const val VIDEO_AHEAD = 16L shl 20
        const val CHANNEL_TITLE = "PRISM Cloud"
        /** Which file a download is for, as "<space>:<file id>" (beta51: its row shows the progress while it opens). */
        fun transferKey(space: CloudSpace, id: String) = "${space.name}:$id"
        const val SKIPPED = "Already in this folder, skipped"
        const val MARKER = "[prism-cloud:v1]"
        /** What a cloud put aside by [startOver] is renamed to. */
        const val OLD_CHANNEL_TITLE = "PRISM Cloud (old)"

        @SuppressLint("StaticFieldLeak")
        @Volatile private var instance: Cloud? = null
        fun get(context: Context): Cloud = instance ?: synchronized(this) { instance ?: Cloud(context.applicationContext).also { instance = it } }
    }
}

/** What opening the cloud does once PRISM has looked for its key message (beta13). */
internal enum class KeyStep { Open, Unlock, NewPassphrase, CantRead }

/**
 * [found] is the key message read from Telegram (null when it couldn't be read), [seen] the one this phone last
 * unlocked. The saved key opens the cloud when the key is unchanged, and also when Telegram didn't hand the key over
 * but the saved key is for this same channel. A channel with messages but no readable key never gets a new key:
 * that would hide every file.
 */
internal fun keyStep(found: Keychain?, seen: Keychain?, hasStoredKey: Boolean, storedForThisChannel: Boolean, emptyChannel: Boolean): KeyStep = when {
    found == null && emptyChannel -> KeyStep.NewPassphrase
    found == null && hasStoredKey && storedForThisChannel -> KeyStep.Open
    found == null -> KeyStep.CantRead
    hasStoredKey && seen == found -> KeyStep.Open
    else -> KeyStep.Unlock
}

/** Where the search for the PRISM Cloud channel ended (beta15). */
internal sealed interface ChannelSearch {
    data class Found(val chat: Long) : ChannelSearch
    /** Certainly none: Telegram answered every check. Only then may PRISM make a new channel. */
    data object None : ChannelSearch
    /** Some check got no answer (offline, slow, limited): a new channel would be a guess. */
    data object Unsure : ChannelSearch
}

internal sealed interface ChannelChoice {
    data class Use(val chat: Long) : ChannelChoice
    data object Create : ChannelChoice
    data object CantReach : ChannelChoice
}

/**
 * Which channel to open. A found channel is used; when Telegram couldn't be asked, the channel this phone used
 * before, if it holds that channel's key; a new channel is made only when there certainly is none. Never a second
 * channel because the first was out of reach: that would hide every file.
 */
internal fun channelChoice(search: ChannelSearch, previous: Long?, hasKey: Boolean): ChannelChoice = when (search) {
    is ChannelSearch.Found -> ChannelChoice.Use(search.chat)
    ChannelSearch.Unsure -> if (previous != null && hasKey) ChannelChoice.Use(previous) else ChannelChoice.CantReach
    ChannelSearch.None -> ChannelChoice.Create
}

/** beta43: a song's embedded picture as a preview like the others: a JPEG whose longest side is about 320 px. */
internal fun coverPreview(picture: ByteArray): ByteArray? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(picture, 0, picture.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= 320 && bounds.outHeight / (sample * 2) >= 320) sample *= 2
    val bitmap = BitmapFactory.decodeByteArray(picture, 0, picture.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 78, it) }.toByteArray()
}

/**
 * beta43: the picture in a cloud song's tags, as a preview, or null when it has none. Android's tag reader asks for
 * the parts of the file it needs and [reader] fetches just those. Throws when the cloud couldn't be read (so the song
 * isn't taken for one without a cover).
 */
internal fun songCover(reader: CloudReader, timeLimitMs: Long = 25_000): ByteArray? {
    val source = CloudMediaSource(reader, System.currentTimeMillis() + timeLimitMs)
    val picture = try {
        MediaMetadataRetriever().use { r -> r.setDataSource(source); r.embeddedPicture }
    } catch (e: Exception) {
        if (source.failed != null) throw java.io.IOException("The song couldn't be read from the cloud.", source.failed)
        null
    }
    source.failed?.let { throw java.io.IOException("The song couldn't be read from the cloud.", it) }
    return picture?.let(::coverPreview)
}

/** A cloud file as Android's media data source (beta43): reads go to the streaming reader; nothing after [deadline]. */
internal class CloudMediaSource(private val reader: CloudReader, private val deadline: Long) : android.media.MediaDataSource() {
    @Volatile var failed: Throwable? = null
    override fun getSize() = reader.length
    override fun close() {}
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position >= reader.length || size <= 0) return -1
        if (failed != null || System.currentTimeMillis() > deadline) { if (failed == null) failed = java.io.IOException("Too slow."); return -1 }
        var done = 0
        try {
            while (done < size) {
                val n = kotlinx.coroutines.runBlocking { reader.read(position + done, buffer, offset + done, size - done) }
                if (n <= 0) break
                done += n
            }
        } catch (e: Exception) { failed = e; return -1 }
        return if (done == 0) -1 else done
    }
}
