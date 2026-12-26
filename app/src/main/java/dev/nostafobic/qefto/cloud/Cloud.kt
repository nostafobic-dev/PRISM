// Cloud › the core: the types every screen uses (CloudPhase, CloudSpace, SafePhase, CloudTransfer…), and the Cloud
// class's state, start-up and constants. What it does is in the Cloud*.kt files next to it, as extension functions
// on Cloud (N-265). See docs/SKELETON.md › 4.

package dev.nostafobic.qefto.cloud

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import dev.nostafobic.qefto.CrashLog
import dev.nostafobic.qefto.PictureMemory
import dev.nostafobic.qefto.QeftoLog
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import org.drinkless.tdlib.TdApi
import java.io.ByteArrayOutputStream
import java.io.File

/** 2.0.1: "Forgot password?": the code Telegram mailed, then (once [checked]) an optional new password. */
data class PasswordReset(val code: String = "", val checked: Boolean = false, val error: String = "")

/** Where the Cloud tab is in its setup, or that it's ready. */
sealed interface CloudPhase {
    /** Never connected on this phone. */
    data object Off : CloudPhase
    data class AppId(val error: String = "") : CloudPhase
    data object Starting : CloudPhase
    data class Phone(val error: String = "") : CloudPhase
    data class Code(val phone: String, val via: String, val error: String = "") : CloudPhase
    /**
     * 2.0.1: [recoveryEmail] is Telegram's masked recovery address ("" when the account has none); [forgot] is the
     * "Forgot password?" flow in progress, kept here while Telegram stays in its password state.
     */
    data class Password(val hint: String, val error: String = "", val recoveryEmail: String = "", val hasRecovery: Boolean = false,
                        val forgot: PasswordReset? = null) : CloudPhase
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
 * Something wrong between QEFTO and the user's Telegram (beta28), shown as a red mark on the account photo with
 * [label] where the username goes.
 */
enum class CloudProblem(private val called: String) {
    SignedOut(msg("Signed out")),
    Offline(msg("Offline")),
    /** beta51: Android says QEFTO's network is blocked (the phone's battery rules, usually in the background). */
    Paused(msg("Phone paused")),
    NoConnection(msg("No connection")),
    Error(msg("Cloud error"));

    val label: String get() = tr(called)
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

/** The two spaces of QEFTO Cloud: the main cloud, and the Safe behind its own lock. */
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
    /** beta88: where a file is moving ([TO_SAFE], [TO_CLOUD]): down here and up there, in one row. */
    val moveTo: String = "",
    /** rc20: a folder backup's file: its own notification shows it ([CameraBackupWorker]), the cloud's doesn't. */
    val backup: Boolean = false,
    /** rc34 (N-308): the account a file moves or copies to from this one; its row shows both photos. */
    val toAccount: String = "",
    /**
     * 2.1.1 part 3 (N-407): what was started together (one upload, one folder of a backup, one move), shown as one card;
     * empty: a file by itself. [title]: the folder it was, when it was one.
     */
    val batch: String = "",
    val title: String = "",
    /** It goes into the Safe. */
    val safe: Boolean = false,
    /** When it was over (clock time); 0 while it isn't. */
    val over: Long = 0,
) {
    companion object { const val TO_SAFE = "the Safe"; const val TO_CLOUD = "the cloud" }

    enum class State { Waiting, Running, Done, Failed }
    val fraction: Float? get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
}

/**
 * QEFTO Cloud on this phone (decision N-31): signs in to the user's Telegram with TDLib, finds or creates the
 * private "QEFTO Cloud" channel, unlocks the cloud's master key, and runs uploads and downloads one at a time.
 * Nothing goes to any server but Telegram's, and encrypted folders only send ciphertext.
 */
class Cloud private constructor(internal val context: Context, val accountId: String) {
    /** rc32 (N-305): where this account keeps its state on this phone; the first account's names are today's. */
    internal val place = AccountPlace(accountId)
    // An unexpected error in background cloud work must never close QEFTO: it is recorded and shown instead (beta11).
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + kotlinx.coroutines.CoroutineExceptionHandler { _, e ->
        dev.nostafobic.qefto.CrashLog.record(context, e, fatal = false)
        val message = friendly(e)
        if (safeState.value is SafePhase.Working) safeState.value = SafePhase.Failed(message)
        if (phaseState.value is CloudPhase.Preparing || phaseState.value == CloudPhase.Starting) phaseState.value = CloudPhase.Failed(message)
    })
    internal val secrets = DeviceSecrets(context, place.name("qefto.cloud"))
    /** The phone's Telegram app ID is shared by every account: it's kept with the first account's secrets (N-305). */
    internal val appSecrets = if (place.first) secrets else DeviceSecrets(context, "qefto.cloud")
    /** rc32: this account's starred folders (was one list for the phone). */
    val stars = CloudStars(context, place.name("qefto.cloud.stars"))
    internal val phaseState = MutableStateFlow<CloudPhase>(if (secrets.plain(CONNECTED) == "1") CloudPhase.Starting else CloudPhase.Off)
    val phase: StateFlow<CloudPhase> = phaseState.asStateFlow()
    internal val versionState = MutableStateFlow(0L)
    /** Changes whenever the folder tree does. */
    val version: StateFlow<Long> = versionState.asStateFlow()
    internal val transferState = MutableStateFlow<List<CloudTransfer>>(emptyList())
    /** N-407: downloads asked for one after another (a selection saved to the phone) are one card. */
    internal val downloadSends = dev.nostafobic.qefto.LooseSends()
    val transfers: StateFlow<List<CloudTransfer>> = transferState.asStateFlow()
    internal val busyState = MutableStateFlow(false)
    /** A sign-in request is on its way to Telegram: the screen shows it and ignores a second tap. */
    val busy: StateFlow<Boolean> = busyState.asStateFlow()
    internal val profileState = MutableStateFlow(savedProfile())
    /** The signed-in Telegram account (name, @username, photo), for the profile button. */
    val profile: StateFlow<CloudProfile?> = profileState.asStateFlow()

    internal val clientState = MutableStateFlow<Telegram?>(null)
    internal var telegram: Telegram? = null
        set(value) { field = value; clientState.value = value }
    internal var authJob: Job? = null
    /** Opening the cloud after sign-in runs on its own, so a sign-out Telegram sends meanwhile is seen at once (beta28). */
    internal var prepareJob: Job? = null
    /** A phone number typed while the sign-in was being reset (beta28); sent once Telegram asks for one. */
    @Volatile internal var pendingPhone: String? = null
    /** The sign-in is being reset after the QR code (beta28): the phone step stays on screen meanwhile. */
    @Volatile internal var restarting = false
    internal val endedState = MutableStateFlow(false)
    internal val onlineState = MutableStateFlow(true)
    /** beta51: Android has blocked QEFTO's network (onBlockedStatusChanged), e.g. the phone's background battery rules. */
    internal val blockedState = MutableStateFlow(false)
    @Volatile internal var lastNudge = 0L
    internal val problemState = MutableStateFlow<CloudProblem?>(null)
    /** What's wrong between QEFTO and Telegram right now, for the red mark on the account photo (beta28). */
    val problem: StateFlow<CloudProblem?> = problemState.asStateFlow()
    /** The phone's network as TDLib was last told (beta28). Declared before init, which starts following it. */
    @Volatile internal var networkType: TdApi.NetworkType = TdApi.NetworkTypeOther()
    /** Sign-out cleanup still running: a new sign-in waits for it, so the two never share TDLib's files. */
    internal var cleanup: Job? = null
    internal var backend: TelegramCloud? = null
    @Volatile var engine: CloudEngine? = null
        internal set
    internal var keychain: Keychain? = null
    internal var pendingMaster: ByteArray? = null
    internal var account = ""
    /** Uploads (and moves across) run one at a time on this queue. Downloads don't wait for it (rc26). */
    internal val queue = Mutex()
    /**
     * rc26 (owner: "I can't see/download any photos/videos/any files while uploading"): downloads had waited on [queue]
     * behind the whole upload (their log: nine small photos held 100 s by a 4.7 GB backup, all done within 10 s of
     * Stop). Telegram downloads and uploads over separate connections, so they now run beside uploads, a few at a time.
     */
    internal val downloadGate = kotlinx.coroutines.sync.Semaphore(DOWNLOADS_AT_ONCE)
    /** rc26: new folders and renames one at a time, so a name is checked and taken in one step. */
    internal val folderOps = Mutex()
    /** rc26: rows the user stopped one by one in Backup ([stopOne]); a waiting one is skipped when its turn comes. */
    internal val stoppedRows: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    /** rc26: the running transfer of each row ([stoppable]), so its Stop cancels that one alone. */
    internal val rowJobs = java.util.concurrent.ConcurrentHashMap<String, Job>()
    internal var watcher: (() -> Unit)? = null
    /** rc32: the phone's network callback, let go when an account is removed ([close]). */
    internal var networkCallback: android.net.ConnectivityManager.NetworkCallback? = null
    /** rc32 (N-306): when this account last had something to do, for [watchSleep] (elapsed realtime). */
    @Volatile internal var busyAt = android.os.SystemClock.elapsedRealtime()
    /**
     * The checkup's part 1 (N-365): this account's list of files kept on this phone, and the Safe's (under the Safe's own
     * key), each in a file ([CloudIndexFile]); what's sent to [indexSaves] and [safeIndexSaves] asks for a save.
     */
    internal val indexFile = CloudIndexFile(File(place.files(context, "cloud-index"), "cloud"))
    internal val safeIndexFile = CloudIndexFile(File(place.files(context, "cloud-index"), "safe"))
    internal val indexSaves = Channel<Unit>(Channel.CONFLATED)
    internal val safeIndexSaves = Channel<Unit>(Channel.CONFLATED)
    // beta91: counted in bytes; N-365: as many as suit the phone, and given back when Android asks (PictureMemory).
    internal val thumbs = PictureMemory.previews("cloud", PictureMemory.budget(context).cloud)
    internal val safeThumbs = PictureMemory.previews("safe", PictureMemory.budget(context).safe)
    internal val safeState = MutableStateFlow<SafePhase>(SafePhase.Checking)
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
                    is CloudPhase.Password -> p.forgot?.error?.takeIf { it.isNotBlank() } ?: p.error
                    is CloudPhase.Email -> p.error
                    is CloudPhase.EmailCode -> p.error
                    is CloudPhase.NewPassphrase -> p.error
                    is CloudPhase.Unlock -> p.error
                    is CloudPhase.SignedOut -> p.reason
                    else -> ""
                }
                QeftoLog.i("cloud", "screen: ${p.javaClass.simpleName}" + if (detail.isNotEmpty()) " · $detail" else "")
            }
        }
        scope.launch { indexSaves.paced { saveIndex() } }
        scope.launch { safeIndexSaves.paced { saveSafeIndex() } }
        watchHealth()
        watchNetwork()
        watchSleep()
        scope.launch {
            safeState.collect { p ->
                val detail = when (p) { is SafePhase.Working -> p.step; is SafePhase.Failed -> p.message; is SafePhase.Locked -> p.error; else -> "" }
                QeftoLog.i("safe", "screen: ${p.javaClass.simpleName}" + if (detail.isNotEmpty()) " · $detail" else "")
            }
        }
    }
    @Volatile var safeEngine: CloudEngine? = null
        internal set
    internal var safeKeychain: Keychain? = null
    @Volatile internal var safeKey: ByteArray? = null
    /** 2.2.0 (N-413): the Safe's key is being sealed for this phone ([keepSafeKey]), one at a time; only the last asking counts. */
    internal val safeKeep = kotlinx.coroutines.sync.Mutex()
    @Volatile internal var safeKeeping = false
    internal val safeKeepRound = java.util.concurrent.atomic.AtomicInteger()
    internal var pendingSafe: ByteArray? = null
    /** beta72 (N-163): this phone's last tidy of the cloud's log, for Settings. */
    data class TidyState(val at: Long = 0, val removed: Int = 0, val running: Boolean = false)
    internal val tidyState = MutableStateFlow(TidyState())
    val tidy: StateFlow<TidyState> = tidyState.asStateFlow()

    internal fun changed(space: CloudSpace = CloudSpace.Cloud) {
        versionState.update { it + 1 }
        (if (space == CloudSpace.Safe) safeIndexSaves else indexSaves).trySend(Unit)
    }

    internal var previewTimer: kotlinx.coroutines.Job? = null

    /** Downloads [node] into QEFTO's cache and returns the file (for opening), or throws. Safe files go to a folder wiped on lock. */
    internal val downloads = HashMap<String, kotlinx.coroutines.Deferred<File>>()

    /** Readers of the songs and videos played lately, newest last; older ones' downloaded data is dropped from TDLib's copy. */
    internal val readers = LinkedHashMap<String, CloudReader>(8, 0.75f, true)
    internal var warming: Job? = null

    /** How a [saveAll] went: [saved] of [total] (of which [already] were on the phone), [stopped] by the user, [error] the first failure. */
    data class SaveReport(val total: Int, val saved: Int, val already: Int, val stopped: Int, val error: String?)

    internal val jobs = java.util.concurrent.CopyOnWriteArrayList<Job>()
    /** beta88: transfers into or out of the Safe, with their rows, so the Safe locking stops them first. */
    internal val safeJobs = java.util.concurrent.CopyOnWriteArrayList<Pair<Job, List<String>>>()

    /** 2.2.1: the Safe's files being saved to the phone now, by id, and how many saves each has: they finish when it locks ([save]). */
    internal val safeSaves = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /** beta97: a file of a folder about to be uploaded whose exact copy is already in the cloud, and where it is now. */
    data class Twin(val file: File, val node: CloudNode, val where: String)

    /** Failed uploads that can be sent again from Backup's Retry: the transfer's id → queue it again. */
    internal val retries = java.util.concurrent.ConcurrentHashMap<String, () -> Unit>()

    internal val previewGate = kotlinx.coroutines.sync.Semaphore(3)

    internal val coverGate = kotlinx.coroutines.sync.Semaphore(2)
    internal var coverFlush: Job? = null

    companion object {
        /** rc26: downloads running at once, beside the upload queue. */
        const val DOWNLOADS_AT_ONCE = 3
        /** The log is tidied by itself at most this often (beta72). */
        internal const val TIDY_EVERY_MS = 24 * 3_600_000L
        internal const val NO_COVER = "none"
        /** beta91: the longest side of a preview (was 320 px). */
        const val PREVIEW_PX = 720
        internal const val SHARP_KEEP = 800

        /** [bitmap] no bigger than [PREVIEW_PX] on its longest side, as a JPEG. */
        internal fun previewJpeg(bitmap: Bitmap): ByteArray {
            val longest = maxOf(bitmap.width, bitmap.height)
            val scaled = if (longest > PREVIEW_PX) {
                val f = PREVIEW_PX.toFloat() / longest
                Bitmap.createScaledBitmap(bitmap, (bitmap.width * f).toInt().coerceAtLeast(1), (bitmap.height * f).toInt().coerceAtLeast(1), true)
            } else bitmap
            return ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, 82, it) }.toByteArray()
        }
        internal const val CONNECTED = "connected"
        internal const val API_ID = "apiId"
        internal const val API_HASH = "apiHash"
        internal const val DB_KEY = "tdlibKey"
        internal const val CHANNEL = "channel"
        /** rc42: the channel whose photo this phone has seen to (QEFTO's logo given, or the user's own found). */
        internal const val CHANNEL_PHOTO = "channelPhoto"
        /**
         * The channel this phone has seen renamed to today's words ([Cloud.renaming]), or found its own. 2.1.0-rc6 (N-342):
         * a new key, since phones that renamed PRISM's channel to QEFTO's words (2.0.1, "channelNamed") rename once more.
         */
        internal const val CHANNEL_NAMED = "channelNamedQefto"
        /**
         * 2.1.0-rc6 (N-342 Q2 C): the channel whose messages this phone has all given Qefto's labels ([relabelChannel]),
         * except those Telegram wouldn't let it edit.
         */
        internal const val RELABELLED = "relabelled"
        /** How far apart the relabelling edits go, so the channel is never busy with them. */
        internal const val RELABEL_GAP_MS = 3_000L
        internal const val MASTER = "master"
        internal const val INDEX = "index"
        internal const val KEYCHAIN_SEEN = "keychain"
        /** "chat:message" of the cloud's key message, so it's fetched directly next time (beta13). */
        internal const val KEYCHAIN_AT = "keychainAt"
        internal const val SAFE_KEYCHAIN = "safeKeychain"
        internal const val SAFE_INDEX = "safeIndex"
        internal const val SAFE_BIO = "safeBiometric"
        internal const val SAFE_STRICT = "safeStrict"
        internal const val SAFE_KEY = "safeKey"
        /** Ids of "Safe deleted" entries this phone has acted on (beta19). */
        internal const val SAFE_RESETS = "safeResets"
        /** Up to beta30: "pin" or "password" for the Safe, moved into [SAFE_LOCKS] on the first keychain seen. */
        internal const val SAFE_TYPE = "safeType"
        /** How each Safe keychain opens (beta31, [SafeLockTypes]). Kept through sign-out and a re-read log. */
        internal const val SAFE_LOCKS = "safeLocks"
        /** Up to rc10: "1" when fingerprint unlock was turned off (it was on unless turned off). Only cleared now. */
        internal const val SAFE_FINGER_OFF = "safeFingerOff"
        /** 2.1.0 (the owner after rc10): "1" once fingerprint unlock is turned on, "0" once off; unset, it's off. */
        internal const val SAFE_FINGER_ON = "safeFingerOn"
        /** 2.1.1 (N-401): "1" once the phone's screen lock may open the Safe too; unset, it may not. */
        internal const val SAFE_SCREEN_LOCK = "safeScreenLock"
        internal const val PROFILE_NAME = "profileName"
        internal const val PROFILE_USER = "profileUser"
        /** rc33: the Telegram user id, to find the same account signed in twice. */
        internal const val PROFILE_ID = "profileId"
        /** Kept with the app's old name through the rename to QEFTO (2.0.1 part 6): existing Safes use it. */
        internal const val SAFE_INDEX_PURPOSE = "prism-safe-index-v1"
        /** How long TDLib may keep trying to connect before the account photo says "No connection" (beta28). */
        internal const val STUCK_MS = 20_000L
        /** How many songs' downloaded data stays in TDLib's copy for replaying (beta32). */
        internal const val STREAMS_KEPT = 6
        /** …and at most this much of them, since videos are big (beta33). */
        internal const val STREAMS_BYTES = 1536L shl 20
        internal const val SONG_AHEAD = 4L shl 20
        internal const val VIDEO_AHEAD = 16L shl 20
        const val CHANNEL_TITLE = "Qefto Cloud"
        /** Which file a download is for, as "<space>:<file id>" (beta51: its row shows the progress while it opens). */
        fun transferKey(space: CloudSpace, id: String) = "${space.name}:$id"
        const val SKIPPED = "Already in this folder, skipped"
        const val MARKER = "[qefto-cloud:v1]"
        /** What a cloud put aside by [startOver] is renamed to. */
        const val OLD_CHANNEL_TITLE = "Qefto Cloud (old)"
        /**
         * 2.0.1 part 6 (owner: "Rename every single thing … PRISM→Qefto"; keep finding the clouds PRISM made): a channel
         * made before the rename keeps its title and its marker, and is still this account's cloud. Its files, keys and
         * folder list need nothing new: the labels inside them ([CloudCrypto], [CloudIndex]) kept their old names.
         */
        const val LEGACY_CHANNEL_TITLE = "PRISM Cloud"
        const val LEGACY_MARKER = "[prism-cloud:v1]"
        /** 2.1.0-rc6 (N-342: the name is the word Qefto): the title QEFTO gave its channels up to rc5. Found and renamed once. */
        const val CAPS_CHANNEL_TITLE = "QEFTO Cloud"
        /** The titles searched for first, the new one before the old. */
        val CHANNEL_TITLES = listOf(CHANNEL_TITLE, CAPS_CHANNEL_TITLE, LEGACY_CHANNEL_TITLE)

        /** Whether a channel's description marks it as a cloud, made by QEFTO or, before the rename, by PRISM. */
        fun marked(description: String?): Boolean = description.orEmpty().let { MARKER in it || LEGACY_MARKER in it }

        /** The description PRISM gave every channel it made, word for word (it never had another). */
        const val LEGACY_DESCRIPTION = "Private storage for the PRISM app. Encrypted files and PRISM's folder list live here. Please don't post or delete messages here. $LEGACY_MARKER"
        /** The words 2.0.1 to 2.1.0-rc5 gave it, with PRISM's marker kept. */
        const val RENAMED_DESCRIPTION = "Private storage for the QEFTO app. Encrypted files and QEFTO's folder list live here. Please don't post or delete messages here. $LEGACY_MARKER"
        /** QEFTO's words on the channels it made up to 2.1.0-rc5. */
        const val CAPS_DESCRIPTION = "Private storage for the QEFTO app. Encrypted files and QEFTO's folder list live here. Please don't post or delete messages here. $MARKER"
        /** The description a new channel gets, and the one the app's old words become. */
        const val DESCRIPTION = "Private storage for the Qefto app. Encrypted files and Qefto's folder list live here. Please don't post or delete messages here. $MARKER"

        /**
         * 2.0.1 (owner, after rc2: "rename the old PRISM Cloud channel to QEFTO Cloud too"): the new title and the new
         * description for a channel PRISM made, each null when it stays as it is. Only the app's own words change: a name
         * or description the user gave the channel is theirs. 2.1.0-rc6 (N-342): QEFTO's capitals become "Qefto" the
         * same way, and PRISM's marker becomes Qefto's (Q2 C), in the app's words and, alone, in the user's.
         */
        fun renaming(title: String?, description: String?): Pair<String?, String?> =
            (if (title == LEGACY_CHANNEL_TITLE || title == CAPS_CHANNEL_TITLE) CHANNEL_TITLE else null) to when {
                description == null -> null
                description == LEGACY_DESCRIPTION || description == RENAMED_DESCRIPTION || description == CAPS_DESCRIPTION -> DESCRIPTION
                LEGACY_MARKER in description && MARKER !in description -> description.replace(LEGACY_MARKER, MARKER)
                else -> null
            }

        @SuppressLint("StaticFieldLeak")
        private val instances = java.util.concurrent.ConcurrentHashMap<String, Cloud>()

        /** rc32 (N-305): account [id]'s cloud. Made on first use; its Telegram client starts only when asked ([resume]). */
        fun of(context: Context, id: String): Cloud = instances[id] ?: synchronized(this) {
            instances[id] ?: Cloud(context.applicationContext, id).also { instances[id] = it; liveState.value = instances.values.toList() }
        }
        private val liveState = MutableStateFlow<List<Cloud>>(emptyList())

        /** rc32: every account's transfers, for the cloud notification and Stop all (N-305). */
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        fun allTransfers(): kotlinx.coroutines.flow.Flow<List<CloudTransfer>> = liveState.flatMapLatest { clouds ->
            if (clouds.isEmpty()) kotlinx.coroutines.flow.flowOf(emptyList())
            else kotlinx.coroutines.flow.combine(clouds.map { it.transfers }) { lists -> lists.flatMap { it } }
        }

        /**
         * rc34 (N-308): every account's transfers with the cloud each belongs to, in the accounts' order, for Backup's
         * list (each row with its account's photo, Stop and Retry going to its own cloud).
         */
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        fun ownedTransfers(context: Context): kotlinx.coroutines.flow.Flow<List<Pair<Cloud, CloudTransfer>>> =
            kotlinx.coroutines.flow.combine(liveState, CloudAccounts.ids) { clouds, ids -> clouds.sortedBy { ids.indexOf(it.accountId).let { i -> if (i < 0) Int.MAX_VALUE else i } } }
                .flatMapLatest { clouds ->
                    if (clouds.isEmpty()) kotlinx.coroutines.flow.flowOf(emptyList())
                    else kotlinx.coroutines.flow.combine(clouds.map { cloud -> cloud.transfers.map { list -> list.map { cloud to it } } }) { lists -> lists.flatMap { it } }
                }

        /** N-407: the accounts whose transfers wait for the phone to be online again. */
        fun offline(context: Context): kotlinx.coroutines.flow.Flow<Set<String>> = liveState.flatMapLatest { clouds ->
            if (clouds.isEmpty()) kotlinx.coroutines.flow.flowOf(emptySet())
            else kotlinx.coroutines.flow.combine(clouds.map { c -> c.onlineState.map { on -> c.accountId.takeIf { !on } } }) { it.filterNotNull().toSet() }
        }

        /** [ownedTransfers] as they are now (a screen's first frame). */
        fun ownedTransfersNow(context: Context): List<Pair<Cloud, CloudTransfer>> {
            val ids = CloudAccounts.all(context)
            return instances.values.sortedBy { ids.indexOf(it.accountId).let { i -> if (i < 0) Int.MAX_VALUE else i } }.flatMap { c -> c.transfers.value.map { c to it } }
        }

        /** The cloud of the account on screen ([CloudAccounts.shown]). Background work names its account with [of]. */
        fun get(context: Context): Cloud = of(context, CloudAccounts.shownId(context))

        /** The clouds made so far (each account that was on screen or did something since QEFTO started). */
        fun live(): List<Cloud> = instances.values.toList()

        /** Drops account [id]'s cloud from the list ([CloudAccounts.remove]); the caller closes it. */
        internal fun forget(id: String): Cloud? = synchronized(this) { instances.remove(id).also { liveState.value = instances.values.toList() } }
    }
}
