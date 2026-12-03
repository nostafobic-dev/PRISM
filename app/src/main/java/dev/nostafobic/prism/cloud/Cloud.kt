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
import dev.nostafobic.prism.GrabFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val secrets = DeviceSecrets(context)
    private val phaseState = MutableStateFlow<CloudPhase>(if (secrets.plain(CONNECTED) == "1") CloudPhase.Starting else CloudPhase.Off)
    val phase: StateFlow<CloudPhase> = phaseState.asStateFlow()
    private val versionState = MutableStateFlow(0L)
    /** Changes whenever the folder tree does. */
    val version: StateFlow<Long> = versionState.asStateFlow()
    private val transferState = MutableStateFlow<List<CloudTransfer>>(emptyList())
    val transfers: StateFlow<List<CloudTransfer>> = transferState.asStateFlow()

    private var telegram: Telegram? = null
    private var backend: TelegramCloud? = null
    @Volatile var engine: CloudEngine? = null
        private set
    private var keychain: Keychain? = null
    private var pendingMaster: ByteArray? = null
    private var account = ""
    private val queue = Mutex()
    private var watcher: (() -> Unit)? = null
    private var saveJob: Job? = null
    private val thumbs = LruCache<String, Bitmap>(12 * 1024 * 1024)
    private val safeThumbs = LruCache<String, Bitmap>(6 * 1024 * 1024)
    private val safeState = MutableStateFlow<SafePhase>(SafePhase.Checking)
    val safe: StateFlow<SafePhase> = safeState.asStateFlow()
    @Volatile var safeEngine: CloudEngine? = null
        private set
    private var safeKeychain: Keychain? = null
    private var safeKey: ByteArray? = null
    private var pendingSafe: ByteArray? = null
    private val tempDir get() = File(context.cacheDir, "cloud-temp").apply { mkdirs() }

    /** Whether this build already has a Telegram app ID (from the build) or the user saved one. */
    val hasAppId get() = BuildConfig.TELEGRAM_API_ID != 0 || secrets.plain(API_ID) != null

    /** Waits until the cloud is signed in and unlocked (for background work). False on timeout or when it needs the user. */
    suspend fun awaitReady(timeoutMs: Long): Boolean = kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
        phase.first { it is CloudPhase.Ready || it is CloudPhase.Off || it is CloudPhase.Failed || it is CloudPhase.Unlock || it is CloudPhase.Phone }
    } is CloudPhase.Ready

    /** Resumes a session from a previous launch. Safe to call often. */
    fun resume() {
        if (secrets.plain(CONNECTED) == "1" && telegram == null) start()
    }

    /** Starts signing in. Asks for an app ID first when the build has none. */
    fun connect() {
        if (!hasAppId) { phaseState.value = CloudPhase.AppId(); return }
        start()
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
        val client = runCatching { Telegram(::parameters).also { it.start() } }.getOrElse {
            phaseState.value = CloudPhase.Failed("Telegram's library couldn't start on this phone (${it.javaClass.simpleName})."); return
        }
        telegram = client
        scope.launch { client.auth.collect { state -> if (state != null) onAuth(client, state) } }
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
            is TdApi.AuthorizationStateWaitTdlibParameters -> phaseState.value = CloudPhase.Starting
            is TdApi.AuthorizationStateWaitPhoneNumber -> phaseState.value = CloudPhase.Phone()
            is TdApi.AuthorizationStateWaitCode -> phaseState.value = CloudPhase.Code(state.codeInfo.phoneNumber, describe(state.codeInfo.type))
            is TdApi.AuthorizationStateWaitPassword -> phaseState.value = CloudPhase.Password(state.passwordHint.orEmpty())
            is TdApi.AuthorizationStateWaitEmailAddress -> phaseState.value = CloudPhase.Email()
            is TdApi.AuthorizationStateWaitEmailCode -> phaseState.value = CloudPhase.EmailCode(state.codeInfo.emailAddressPattern)
            is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> phaseState.value = CloudPhase.Qr(state.link)
            is TdApi.AuthorizationStateWaitRegistration -> phaseState.value = CloudPhase.NoAccount
            is TdApi.AuthorizationStateWaitPremiumPurchase -> phaseState.value = CloudPhase.Failed("Telegram asks for Premium to sign in with this number from a new app. Sign in once in Telegram's own app, then try again.")
            is TdApi.AuthorizationStateReady -> { secrets.putPlain(CONNECTED, "1"); prepare(client) }
            is TdApi.AuthorizationStateLoggingOut, is TdApi.AuthorizationStateClosing -> phaseState.value = CloudPhase.Preparing("Signing out")
            is TdApi.AuthorizationStateClosed -> if (telegram === client) { telegram = null; if (secrets.plain(CONNECTED) != "1") phaseState.value = CloudPhase.Off }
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

    private fun durationWords(seconds: Int) = when {
        seconds < 90 -> "$seconds seconds"
        seconds < 5400 -> "${seconds / 60} minutes"
        else -> "${seconds / 3600} hours"
    }

    private fun act(block: suspend (Telegram) -> Unit, onError: (String) -> CloudPhase) {
        val client = telegram ?: return
        scope.launch { runCatching { block(client) }.onFailure { phaseState.value = onError(authError(it)) } }
    }

    fun phone(number: String) = act({ it.send(TdApi.SetAuthenticationPhoneNumber(number.filter { c -> c.isDigit() || c == '+' }, null)) }) { CloudPhase.Phone(it) }
    fun code(code: String) {
        val current = phaseState.value as? CloudPhase.Code ?: return
        act({ it.send(TdApi.CheckAuthenticationCode(code.filter(Char::isLetterOrDigit))) }) { current.copy(error = it) }
    }
    fun resendCode() {
        val current = phaseState.value as? CloudPhase.Code ?: return
        act({ it.send(TdApi.ResendAuthenticationCode(TdApi.ResendCodeReasonUserRequest())) }) { current.copy(error = it) }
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
    fun qr() = act({ it.send(TdApi.RequestQrCodeAuthentication(LongArray(0))) }) { CloudPhase.Phone(it) }
    fun usePhoneInstead() { phaseState.value = CloudPhase.Phone() }

    // ---------------------------------------------------------------------------------------------
    // Channel and keys
    // ---------------------------------------------------------------------------------------------

    private suspend fun prepare(client: Telegram) {
        try {
            phaseState.value = CloudPhase.Preparing("Finding your PRISM Cloud")
            val me = client.send(TdApi.GetMe())
            account = listOf(me.firstName, me.lastName).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "your account" }
            val chat = findChannel(client) ?: run {
                phaseState.value = CloudPhase.Preparing("Creating your private PRISM Cloud channel")
                createChannel(client)
            }
            secrets.putPlain(CHANNEL, chat.toString())
            backend = TelegramCloud(client, chat, me.isPremium)
            val pinned = backend!!.pinned()
            val found = pinned?.second?.let { CloudMessages.readKeychain(it) } ?: findKeychain(backend!!)
            keychain = found
            val stored = secrets.get(MASTER)
            when {
                found == null -> phaseState.value = CloudPhase.NewPassphrase()
                stored != null && secrets.text(KEYCHAIN_SEEN) == found.json() -> open(stored)
                else -> phaseState.value = CloudPhase.Unlock()
            }
        } catch (e: Exception) {
            phaseState.value = CloudPhase.Failed("Couldn't open your PRISM Cloud: ${authError(e)}")
        }
    }

    private suspend fun findKeychain(backend: TelegramCloud): Keychain? =
        backend.texts(0).firstNotNullOfOrNull { (_, text) -> CloudMessages.readKeychain(text) }

    /** The channel PRISM made for this account, by the marker in its description. */
    private suspend fun findChannel(client: Telegram): Long? {
        val known = secrets.plain(CHANNEL)?.toLongOrNull()
        val candidates = LinkedHashSet<Long>()
        if (known != null) candidates += known
        runCatching { candidates += client.send(TdApi.SearchChatsOnServer(CHANNEL_TITLE, 20)).chatIds.toList() }
        for (list in listOf(TdApi.ChatListMain(), TdApi.ChatListArchive())) {
            runCatching { client.send(TdApi.LoadChats(list, 200)) }
            runCatching { candidates += client.send(TdApi.GetChats(list, 500)).chatIds.toList() }
        }
        for (id in candidates) {
            val chat = runCatching { client.send(TdApi.GetChat(id)) }.getOrNull() ?: continue
            val type = chat.type as? TdApi.ChatTypeSupergroup ?: continue
            if (!type.isChannel) continue
            val info = runCatching { client.send(TdApi.GetSupergroupFullInfo(type.supergroupId)) }.getOrNull() ?: continue
            if (MARKER in info.description.orEmpty()) return id
        }
        return null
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
        val cached = runCatching { secrets.get(INDEX)?.let { CloudIndex.read(JSONObject(String(it))) } }.getOrNull()
        val engine = CloudEngine(backend, master, tempDir, index = cached ?: CloudIndex())
        // The Safe's keychain is an ordinary message in the same channel; the main log's sync spots it.
        engine.onOtherText = { _, text -> CloudMessages.readKeychain(text, safe = true)?.let(::foundSafe) }
        this.engine = engine
        phaseState.value = CloudPhase.Ready(account)
        versionState.value = engine.version + 1
        val known = secrets.text(SAFE_KEYCHAIN)?.let { runCatching { Keychain.read(it) }.getOrNull() }
        if (known != null) foundSafe(known) else safeState.value = SafePhase.Checking
        scope.launch {
            runCatching { if (engine.sync()) changed(CloudSpace.Cloud) }
            // A phone with a cached index only reads new messages; look through the whole log once for a Safe.
            if (safeKeychain == null) runCatching { backend.texts(0).firstNotNullOfOrNull { CloudMessages.readKeychain(it.second, safe = true) }?.let(::foundSafe) }
            if (safeKeychain == null) safeState.value = SafePhase.NotSetUp
        }
        // Pick up changes made on another phone as they arrive.
        watcher?.invoke()
        watcher = telegram?.listen { update ->
            if (update is TdApi.UpdateNewMessage && update.message.chatId == backend.chatId && update.message.content is TdApi.MessageText) refresh()
        }
    }

    fun engineFor(space: CloudSpace) = if (space == CloudSpace.Safe) safeEngine else engine

    /** Reads new log entries from the channel. */
    fun refresh() {
        val engine = engine ?: return
        scope.launch {
            runCatching { if (engine.sync()) changed(CloudSpace.Cloud) }
            safeEngine?.let { safe -> runCatching { if (safe.sync()) changed(CloudSpace.Safe) } }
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

    /** Signs this phone out of Telegram and forgets the cloud's keys here. The cloud itself stays in Telegram. */
    fun logout() {
        val client = telegram
        lockSafe()
        engine = null; keychain = null; backend = null; pendingMaster?.fill(0); pendingMaster = null
        safeKeychain = null
        watcher?.invoke(); watcher = null
        secrets.clear(CONNECTED, MASTER, INDEX, KEYCHAIN_SEEN, CHANNEL, DB_KEY, SAFE_KEYCHAIN, SAFE_INDEX, SAFE_BIO, SAFE_STRICT)
        runCatching { SafeLock.forget() }
        thumbs.evictAll()
        transferState.value = emptyList()
        phaseState.value = CloudPhase.Off
        safeState.value = SafePhase.Checking
        scope.launch {
            runCatching { client?.send(TdApi.LogOut()) }
            delay(1500)
            File(context.filesDir, "tdlib").deleteRecursively()
            File(context.cacheDir, "tdlib").deleteRecursively()
            File(context.cacheDir, "cloud-open").deleteRecursively()
            tempDir.deleteRecursively()
        }
        telegram = null
    }

    /** Forgets the saved app ID too (when the user typed a wrong one). */
    fun forgetAppId() { secrets.clear(API_ID, API_HASH); phaseState.value = CloudPhase.AppId() }

    // ---------------------------------------------------------------------------------------------
    // Safe (decision N-33)
    // ---------------------------------------------------------------------------------------------

    private fun foundSafe(found: Keychain) {
        if (found.purpose != Keychain.SAFE_PURPOSE) return
        val first = safeKeychain == null
        safeKeychain = found
        secrets.putText(SAFE_KEYCHAIN, found.json())
        if (first && safeEngine == null && safeState.value !is SafePhase.Recovery) safeState.value = SafePhase.Locked()
    }

    /** Whether fingerprint unlock is set up on this phone. */
    val fingerprintOn get() = secrets.plain(SAFE_BIO) != null
    /** Whether the Safe asks for both the fingerprint and the passphrase. */
    val strict get() = secrets.plain(SAFE_STRICT) == "1"

    fun setupSafe(passphrase: CharArray) {
        val backend = backend ?: return
        if (passphrase.size < 8) { safeState.value = SafePhase.NotSetUp; passphrase.fill(' '); return }
        safeState.value = SafePhase.Working("Making the Safe's keys")
        scope.launch {
            try {
                val created = withContext(Dispatchers.Default) { Keychain.create(passphrase, purpose = Keychain.SAFE_PURPOSE) }
                passphrase.fill(' ')
                backend.sendText(CloudMessages.keychain(created.keychain, safe = true))
                safeKeychain = created.keychain
                secrets.putText(SAFE_KEYCHAIN, created.keychain.json())
                pendingSafe = created.masterKey
                safeState.value = SafePhase.Recovery(RecoveryKey.format(created.recovery))
                created.recovery.fill(0)
            } catch (e: Exception) { safeState.value = SafePhase.Failed(authError(e)) }
        }
    }

    fun safeRecoverySaved() {
        val key = pendingSafe ?: return
        pendingSafe = null
        scope.launch { openSafe(key) }
    }

    /** Unlocks with the passphrase. In "ask for both" mode a fingerprint is asked for afterwards ([context] shows it). */
    fun unlockSafe(passphrase: CharArray, context: Context) {
        val keys = safeKeychain ?: return
        safeState.value = SafePhase.Working("Unlocking")
        scope.launch {
            val key = runCatching { withContext(Dispatchers.Default) { keys.unlock(passphrase) } }.getOrNull()
            passphrase.fill(' ')
            when {
                key == null -> safeState.value = SafePhase.Locked("That passphrase doesn't open the Safe.")
                strict && fingerprintOn -> withContext(Dispatchers.Main) {
                    val sealed = CloudCrypto.unb64(secrets.plain(SAFE_BIO)!!)
                    SafeLock.open(context, sealed) { fromFinger, error ->
                        if (fromFinger != null && fromFinger.contentEquals(key)) scope.launch { openSafe(key) }
                        else safeState.value = SafePhase.Locked(error ?: "The Safe asks for your fingerprint too.")
                    }
                }
                else -> openSafe(key)
            }
        }
    }

    fun unlockSafeWithRecovery(code: String) {
        val keys = safeKeychain ?: return
        val secret = RecoveryKey.parse(code) ?: run { safeState.value = SafePhase.Locked("That recovery key has a typo. It's 32 letters and digits."); return }
        scope.launch {
            val key = runCatching { keys.unlockWithRecovery(secret) }.getOrNull()
            if (key == null) safeState.value = SafePhase.Locked("That recovery key doesn't open the Safe.") else openSafe(key)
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

    fun setStrict(on: Boolean) = secrets.putPlain(SAFE_STRICT, if (on) "1" else null)

    private suspend fun openSafe(key: ByteArray) {
        val backend = backend ?: return
        val cached = runCatching {
            secrets.plain(SAFE_INDEX)?.let { CloudIndex.read(JSONObject(String(CloudCrypto.open(key, CloudCrypto.unb64(it), SAFE_INDEX_PURPOSE)))) }
        }.getOrNull()
        safeKey = key
        val safe = CloudEngine(backend, key, tempDir, safe = true, index = cached ?: CloudIndex())
        safeEngine = safe
        safeState.value = SafePhase.Open
        versionState.update { it + 1 }
        runCatching { if (safe.sync()) changed(CloudSpace.Safe) }
    }

    /** Locks the Safe: forgets its key, its previews and any file opened from it. */
    fun lockSafe() {
        val wasOpen = safeEngine != null
        safeEngine = null
        safeKey?.fill(0); safeKey = null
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
        val items = uris.map { uri -> CloudTransfer(CloudOp.newId(), name(uri), upload = true, total = size(uri) ?: -1) to uri }
        transferState.update { it + items.map { (t, _) -> t } }
        CloudService.start(context)
        scope.launch {
            var kept = 0
            for ((transfer, uri) in items) {
                queue.withLock {
                    set(transfer.id) { it.copy(state = CloudTransfer.State.Running) }
                    runCatching {
                        engine.upload(source(uri, transfer.name), parent) { done, total -> set(transfer.id) { it.copy(done = done, total = total) } }
                    }.onSuccess {
                        set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total) }
                        changed(space)
                        if (removeOriginals && !removeOriginal(uri)) kept++
                    }.onFailure { e -> set(transfer.id) { it.copy(state = CloudTransfer.State.Failed, error = authError(e)) } }
                }
            }
            settle()
            if (removeOriginals) withContext(Dispatchers.Main) { done(kept) }
        }
    }

    private fun removeOriginal(uri: Uri): Boolean = runCatching {
        android.provider.DocumentsContract.deleteDocument(context.contentResolver, uri)
    }.getOrElse { runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false) }

    /** Uploads already-built sources (camera roll); returns how many succeeded. */
    suspend fun uploadSources(sources: List<CloudSource>, parent: String, onEach: (CloudSource, Boolean) -> Unit = { _, _ -> }): Int {
        val engine = engine ?: return 0
        var ok = 0
        for (source in sources) {
            val transfer = CloudTransfer(CloudOp.newId(), source.name, upload = true, total = source.size)
            transferState.update { it + transfer }
            queue.withLock {
                set(transfer.id) { it.copy(state = CloudTransfer.State.Running) }
                val result = runCatching { engine.upload(source, parent) { d, t -> set(transfer.id) { it.copy(done = d, total = t) } } }
                if (result.isSuccess) { ok++; set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total) }; changed() }
                else set(transfer.id) { it.copy(state = CloudTransfer.State.Failed, error = authError(result.exceptionOrNull()!!)) }
                onEach(source, result.isSuccess)
            }
        }
        settle()
        return ok
    }

    /** Downloads [node] into PRISM's cache and returns the file (for opening), or throws. Safe files go to a folder wiped on lock. */
    suspend fun fetchToCache(node: CloudNode, space: CloudSpace = CloudSpace.Cloud): File {
        val engine = engineFor(space) ?: throw CloudTransferException(if (space == CloudSpace.Safe) "The Safe is locked." else "The cloud is locked.")
        val folder = File(context.cacheDir, (if (space == CloudSpace.Safe) "safe-open/" else "cloud-open/") + node.id).apply { mkdirs() }
        val target = File(folder, CloudEngine.sanitize(node.name))
        if (target.isFile && target.length() == node.size) return target
        val transfer = CloudTransfer(CloudOp.newId(), node.name, upload = false, total = node.size)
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
            return target
        } catch (e: Exception) {
            set(transfer.id) { it.copy(state = CloudTransfer.State.Failed, error = authError(e)) }
            throw e
        } finally { settle() }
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
    suspend fun save(node: CloudNode, destination: dev.nostafobic.prism.Destination, space: CloudSpace = CloudSpace.Cloud): dev.nostafobic.prism.SavedFile {
        val file = fetchToCache(node, space)
        return withContext(Dispatchers.IO) { GrabFiles.publish(context, file, destination.copy(section = "Cloud"), node.name) }
    }

    fun clearFinished() = transferState.update { list -> list.filter { it.state == CloudTransfer.State.Waiting || it.state == CloudTransfer.State.Running } }

    private fun set(id: String, change: (CloudTransfer) -> CloudTransfer) = transferState.update { list -> list.map { if (it.id == id) change(it) else it } }

    private fun settle() {
        if (transferState.value.none { it.state == CloudTransfer.State.Waiting || it.state == CloudTransfer.State.Running }) CloudService.stop(context)
    }

    /** The decrypted preview of [node], cached in memory (Safe previews are dropped when it locks). */
    suspend fun thumbnail(node: CloudNode, space: CloudSpace = CloudSpace.Cloud): Bitmap? {
        if (node.thumb == null) return null
        val cache = if (space == CloudSpace.Safe) safeThumbs else thumbs
        cache.get(node.id)?.let { return it }
        val engine = engineFor(space) ?: return null
        val bytes = runCatching { engine.thumbnail(node) }.getOrNull() ?: return null
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also { cache.put(node.id, it) }
    }

    // ---------------------------------------------------------------------------------------------
    // Sources
    // ---------------------------------------------------------------------------------------------

    private fun name(uri: Uri) = runCatching { GrabFiles.fileName(context, uri) }.getOrDefault("file")
    private fun size(uri: Uri): Long? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null }
    }.getOrNull()

    internal fun source(uri: Uri, name: String = name(uri), sourceId: String? = null, modified: Long = System.currentTimeMillis()): CloudSource {
        val mime = context.contentResolver.getType(uri) ?: GrabFiles.mimeType(name)
        val visual = mime.startsWith("image/") || mime.startsWith("video/")
        val (w, h, duration) = if (visual) dimensions(uri, mime) else Triple(0, 0, 0L)
        return CloudSource(
            name, size(uri) ?: -1, mime, modified,
            open = { context.contentResolver.openInputStream(uri) ?: throw CloudTransferException("PRISM can't read $name.") },
            thumbnail = if (visual) ({ preview(uri, mime) }) else null,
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

    /** A small JPEG preview (longest side 320 px), made on the phone. */
    private fun preview(uri: Uri, mime: String): ByteArray? {
        val bitmap = runCatching { context.contentResolver.loadThumbnail(uri, Size(320, 320), null) }.getOrNull()
            ?: if (mime.startsWith("video/")) runCatching {
                MediaMetadataRetriever().use { r -> r.setDataSource(context, uri); r.getScaledFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 320, 320) }
            }.getOrNull()
            else runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= 320 && bounds.outHeight / (sample * 2) >= 320) sample *= 2
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            }.getOrNull()
        bitmap ?: return null
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 78, it) }.toByteArray()
    }

    companion object {
        private const val CONNECTED = "connected"
        private const val API_ID = "apiId"
        private const val API_HASH = "apiHash"
        private const val DB_KEY = "tdlibKey"
        private const val CHANNEL = "channel"
        private const val MASTER = "master"
        private const val INDEX = "index"
        private const val KEYCHAIN_SEEN = "keychain"
        private const val SAFE_KEYCHAIN = "safeKeychain"
        private const val SAFE_INDEX = "safeIndex"
        private const val SAFE_BIO = "safeBiometric"
        private const val SAFE_STRICT = "safeStrict"
        private const val SAFE_INDEX_PURPOSE = "prism-safe-index-v1"
        const val CHANNEL_TITLE = "PRISM Cloud"
        const val MARKER = "[prism-cloud:v1]"

        @SuppressLint("StaticFieldLeak")
        @Volatile private var instance: Cloud? = null
        fun get(context: Context): Cloud = instance ?: synchronized(this) { instance ?: Cloud(context.applicationContext).also { instance = it } }
    }
}
