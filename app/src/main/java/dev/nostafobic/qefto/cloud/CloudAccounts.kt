// Cloud › accounts (rc32, N-305 Part A): the Telegram accounts on this phone, the one on screen, each account's
// names on this phone (AccountPlace), and an idle account going to sleep (N-306). Part B adds the screens to switch
// and add; see docs/SKELETON.md › 4.

package dev.nostafobic.qefto.cloud

import android.content.Context
import dev.nostafobic.qefto.QeftoLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * One account's names on this phone (rc32, N-305). The first account keeps the names QEFTO used before there were
 * accounts, so an update never moves a file or loses a sign-in; every other account adds "-<id>": `qefto.cloud-1`,
 * `files/tdlib-1`, `profile-photo-1.jpg`, the Safe's fingerprint key `qefto.safe.biometric.v1-1`.
 */
class AccountPlace(val id: String) {
    val first get() = id == CloudAccounts.FIRST

    /** A SharedPreferences, folder or Keystore name: "qefto.cloud" → "qefto.cloud-1". */
    fun name(base: String) = if (first) base else "$base-$id"

    /** A file name with an extension: ("profile-photo", ".jpg") → "profile-photo-1.jpg". */
    fun file(base: String, extension: String) = name(base) + extension

    fun files(context: Context, base: String) = File(context.filesDir, name(base))

    /**
     * A folder in QEFTO's cache. Another account's opened cloud files go in `cloud-open-accounts/<id>`, so one
     * FileProvider root (`res/xml/file_paths.xml`) hands them to other apps, as `cloud-open/` does the first's.
     */
    fun cache(context: Context, base: String) =
        if (!first && base == OPENED) File(context.cacheDir, "$OPENED-accounts/$id") else File(context.cacheDir, name(base))

    companion object {
        /** Every SharedPreferences an account keeps (Cloud's secrets and its parts'). */
        val PREFS = listOf("qefto.cloud", "qefto.cloud.mine", "qefto.cloud.same", "qefto.cloud.covers", "qefto.cloud.tidy", "qefto.cloud.stars", "cloud-cache")
        /** Its folders in QEFTO's files and cache. */
        val FILES = listOf("tdlib", "cloud-uploads", "cloud-sharp", "cloud-index")
        val CACHES = listOf("tdlib", "cloud-open", "safe-open", "move")
        const val OPENED = "cloud-open"
        const val PHOTO = "profile-photo"
        const val FREED = "cloud-freed"
    }
}

/**
 * The Telegram accounts signed in on this phone (rc32, N-305), up to [MAX], in the order the owner put them, and the
 * one on screen. Kept in `qefto.accounts`; with nothing there (every phone before rc32) there's one account, [FIRST],
 * which is the account QEFTO always had. A new account gets the next number, never one used before (except [FIRST]
 * when every account was removed), so an old address can never open another account's file.
 */
object CloudAccounts {
    const val FIRST = "0"
    /** The owner chose "up to 5 accounts" (N-305). */
    const val MAX = 5
    /** An account not on screen with nothing to do closes its Telegram client after this long (N-306). */
    const val SLEEP_AFTER_MS = 5 * 60_000L
    private const val PREFS = "qefto.accounts"

    private val idsState = MutableStateFlow(listOf(FIRST))
    /** The accounts, in order. */
    val ids: StateFlow<List<String>> = idsState.asStateFlow()
    private val shownState = MutableStateFlow(FIRST)
    /** The account on screen: [Cloud.get] gives its cloud. */
    val shown: StateFlow<String> = shownState.asStateFlow()
    @Volatile private var loaded = false

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val prefs = prefs(context)
            val list = prefs.getString("ids", null)?.split(',')?.filter { it.isNotBlank() }?.distinct().orEmpty().ifEmpty { listOf(FIRST) }
            idsState.value = list
            shownState.value = prefs.getString("shown", null)?.takeIf { it in list } ?: list.first()
            loaded = true
        }
    }

    fun shownId(context: Context): String { load(context); return shownState.value }

    fun all(context: Context): List<String> { load(context); return idsState.value }

    /**
     * The account folder backup uploads to, until Part C gives each folder its own (N-305): the first in the list,
     * not the one on screen, so switching accounts never sends a backup somewhere else.
     */
    fun backupAccount(context: Context): String = all(context).first()

    /** The account that was on screen before the last switch (Cancel while adding one goes back to it, rc33). */
    @Volatile private var before: String? = null

    /** Puts [id] on screen, and wakes it if it was asleep. */
    fun show(context: Context, id: String) {
        load(context)
        if (id !in idsState.value || id == shownState.value) return
        before = shownState.value
        shownState.value = id
        prefs(context).edit().putString("shown", id).apply()
        QeftoLog.i("accounts", "on screen: account $id")
        runCatching { Cloud.of(context, id).resume() }
    }

    /**
     * rc33 (N-307, as Google's apps): the account [step] places from the one on screen, round the list (a swipe on
     * the account photo, a tap on the account chip). Null with one account.
     */
    fun step(context: Context, step: Int): String? {
        val list = all(context)
        if (list.size < 2) return null
        val at = list.indexOf(shownId(context)).coerceAtLeast(0)
        return list[Math.floorMod(at + step, list.size)]
    }

    /**
     * rc33 (owner's suggestion 3, N-306/N-307): each account's colour, the ring round its photo, as an index into
     * the kit's account colours ([COLOURS] of them). Given once, the first one no other account has, and kept in
     * `qefto.accounts`, so an account keeps its colour when another is added or removed.
     */
    fun colour(context: Context, id: String): Int {
        load(context)
        val prefs = prefs(context)
        prefs.getInt("colour-$id", -1).takeIf { it >= 0 }?.let { return it % COLOURS }
        synchronized(this) {
            val taken = idsState.value.filter { it != id }.map { prefs.getInt("colour-$it", -1) }.toSet()
            val pick = (0 until COLOURS).firstOrNull { it !in taken } ?: (idsState.value.indexOf(id).coerceAtLeast(0) % COLOURS)
            prefs.edit().putInt("colour-$id", pick).apply()
            return pick
        }
    }

    /** How many account colours the kit has (`QeftoColors.account`). */
    const val COLOURS = 6

    /** Adds an account (not yet signed in, not on screen) and returns its id, or null with [MAX] already. */
    fun add(context: Context): String? {
        load(context)
        synchronized(this) {
            val list = idsState.value
            if (list.size >= MAX) return null
            val prefs = prefs(context)
            val next = maxOf(prefs.getInt("next", 1), (list.mapNotNull { it.toIntOrNull() }.maxOrNull() ?: 0) + 1)
            val id = next.toString()
            idsState.value = list + id
            prefs.edit().putString("ids", idsState.value.joinToString(",")).putInt("next", next + 1).apply()
            QeftoLog.i("accounts", "added account $id (${idsState.value.size} on this phone)")
            return id
        }
    }

    /**
     * Forgets account [id] on this phone: its cloud is closed and every name it kept goes (the caller signs it out
     * first; its cloud stays in Telegram). The others aren't touched. The last account can't be removed, only signed
     * out.
     */
    suspend fun remove(context: Context, id: String): Boolean {
        load(context)
        val list = idsState.value
        if (id !in list || list.size == 1) return false
        // A sign-out still removing TDLib's files finishes first.
        Cloud.forget(id)?.let { cloud -> kotlinx.coroutines.withTimeoutOrNull(20_000) { cloud.cleanup?.join() }; cloud.close() }
        val place = AccountPlace(id)
        val app = context.applicationContext
        // rc34 (N-308): its backed-up folders stop with it (they don't start going to another account).
        runCatching { CameraBackup.forgetAccount(app, id, list) }
        // The app ID (api_id, api_hash) is the phone's, kept in the first account's secrets: it stays.
        val appId = app.getSharedPreferences("qefto.cloud", Context.MODE_PRIVATE).let { it.getString(Cloud.API_ID, null) to it.getString(Cloud.API_HASH, null) }
        AccountPlace.PREFS.forEach { runCatching { app.deleteSharedPreferences(place.name(it)) } }
        if (place.first && appId.first != null) app.getSharedPreferences("qefto.cloud", Context.MODE_PRIVATE).edit()
            .putString(Cloud.API_ID, appId.first).putString(Cloud.API_HASH, appId.second).commit()
        AccountPlace.FILES.forEach { runCatching { place.files(app, it).deleteRecursively() } }
        AccountPlace.CACHES.forEach { runCatching { place.cache(app, it).deleteRecursively() } }
        runCatching { File(app.filesDir, place.file(AccountPlace.PHOTO, ".jpg")).delete() }
        runCatching { File(app.filesDir, place.file(AccountPlace.FREED, ".json")).delete() }
        runCatching { SafeLock.forget(place) }
        val wasShown: Boolean
        synchronized(this) {
            idsState.value = idsState.value - id
            wasShown = shownState.value == id
            // rc33: the account on screen before this one comes back (Cancel while adding goes back where it was).
            if (wasShown) shownState.value = before?.takeIf { it in idsState.value } ?: idsState.value.first()
            if (before == id) before = null
            prefs(context).edit().putString("ids", idsState.value.joinToString(",")).putString("shown", shownState.value).remove("colour-$id").apply()
        }
        QeftoLog.i("accounts", "removed account $id (${idsState.value.size} left)")
        if (wasShown) runCatching { Cloud.of(context, shownState.value).resume() }
        return true
    }

    /**
     * rc33 (N-305 Part B): signs account [id] out of Telegram on this phone. With other accounts here it's forgotten
     * too, and another account comes on screen first (the one before it, else the first), so the screen never waits
     * for Telegram's files to go; the others stay signed in and unlocked. The last account is signed out and stays,
     * showing the sign-in. Cancel while adding an account comes here too.
     */
    fun signOut(context: Context, id: String) {
        val list = all(context)
        if (id !in list) return
        if (list.size < 2) { Cloud.of(context, id).logout(); return }
        if (shownId(context) == id) show(context, before?.takeIf { it in list && it != id } ?: list.first { it != id })
        QeftoLog.i("accounts", "signing out of account $id")
        work.launch { runCatching { Cloud.of(context, id).logout() }; remove(context, id) }
    }

    private val work = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    private val duplicateFlow = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** rc33: the handle of a Telegram account signed in twice on this phone (the later one is signed out again). */
    val duplicates: kotlinx.coroutines.flow.SharedFlow<String> = duplicateFlow

    /**
     * rc33: account [id] just read its Telegram user [userId]. If another account here is the same Telegram account,
     * the one added later (the higher number) is signed out and forgotten, and the screen says so ([duplicates]).
     * Returns whether [id] stays.
     */
    internal fun checkTwin(context: Context, id: String, userId: Long, handle: String): Boolean {
        val twin = all(context).firstOrNull { it != id && Cloud.of(context, it).profileUserId() == userId } ?: return true
        val later = if ((id.toIntOrNull() ?: 0) > (twin.toIntOrNull() ?: 0)) id else twin
        QeftoLog.w("accounts", "accounts $id and $twin are the same Telegram account; account $later is signed out")
        duplicateFlow.tryEmit(handle)
        signOut(context, later)
        return later != id
    }

    /** Puts the accounts in [order] (ids; any missing keep their place at the end). */
    fun reorder(context: Context, order: List<String>) {
        load(context)
        synchronized(this) {
            val list = idsState.value
            idsState.value = order.filter { it in list }.distinct() + list.filter { it !in order }
            prefs(context).edit().putString("ids", idsState.value.joinToString(",")).apply()
        }
    }

    /**
     * QEFTO started (rc32): the account on screen resumes; any other account resumes only when it has uploads to carry
     * on (its folder backup wakes it itself, N-306).
     */
    fun resumeAll(context: Context) {
        val shown = shownId(context)
        // 2.0.1: and any account that folder backup sends to, so it's ready when a new file appears.
        val backingUp = runCatching { CameraBackup.accountsBackingUp(context) }.getOrDefault(emptySet())
        all(context).forEach { id ->
            val pending = id != shown && AccountPlace(id).files(context, "cloud-uploads").listFiles().orEmpty().any { it.name.endsWith(".json") }
            if (id == shown || pending || id in backingUp) runCatching { Cloud.of(context, id).resume() }
        }
    }

    /**
     * Whether an account should go to sleep now (N-306): never the one on screen, never while it has something to do
     * (a transfer waiting or running, a song or video playing from it, its cloud being opened), and only once it's
     * been quiet for [SLEEP_AFTER_MS].
     */
    internal fun shouldSleep(onScreen: Boolean, awake: Boolean, busy: Boolean, quietMs: Long, backsUp: Boolean = false): Boolean =
        !onScreen && !backsUp && awake && !busy && quietMs >= SLEEP_AFTER_MS

    /** For tests: back to one account on screen, nothing loaded. */
    internal fun resetForTest(context: Context) {
        prefs(context).edit().clear().commit()
        loaded = false
        before = null
        idsState.value = listOf(FIRST)
        shownState.value = FIRST
    }
}

/** rc33: whether this account has signed in on this phone (false for one just added, until its sign-in is done). */
val Cloud.signedIn: Boolean get() = secrets.plain(Cloud.CONNECTED) == "1"

/** rc33: the Telegram user this account signed in as (kept since rc33), to find the same account added twice. */
internal fun Cloud.profileUserId(): Long? = secrets.plain(Cloud.PROFILE_ID)?.toLongOrNull()

/**
 * Whether this account has something to do now (N-306): a transfer waiting or running, a song or video being read
 * from it, its cloud being opened, or a sign-in under way.
 */
internal fun Cloud.busyNow(): Boolean {
    if (transferState.value.any { it.state == CloudTransfer.State.Waiting || it.state == CloudTransfer.State.Running }) return true
    // rc34: a file another account is moving or copying here (N-308).
    if (Cloud.live().any { other -> other !== this && other.transferState.value.any { it.toAccount == accountId && (it.state == CloudTransfer.State.Waiting || it.state == CloudTransfer.State.Running) } }) return true
    if (synchronized(readers) { readers.values.any { it.users.get() > 0 } }) return true
    if (prepareJob?.isActive == true || cleanup?.isActive == true) return true
    val phase = phaseState.value
    return phase !is CloudPhase.Ready && phase !is CloudPhase.Off && phase !is CloudPhase.SignedOut && phase !is CloudPhase.Unlock &&
        phase !is CloudPhase.Failed && phase != CloudPhase.Starting
}

/**
 * rc32 (owner chose suggestion 4, N-306): an account not on screen that has had nothing to do for
 * [CloudAccounts.SLEEP_AFTER_MS] closes its Telegram client, to save the phone's memory and battery. It wakes by
 * itself ([resume]) for a stream, a folder backup, carried-on uploads or being put on screen, in about a second.
 */
internal fun Cloud.watchSleep() {
    scope.launch {
        while (true) {
            kotlinx.coroutines.delay(SLEEP_CHECK_MS)
            val now = android.os.SystemClock.elapsedRealtime()
            val onScreen = CloudAccounts.shownId(context) == accountId
            val busy = busyNow()
            if (onScreen || busy) busyAt = now
            // 2.0.1: an account folder backup sends to stays awake, as the one on screen does (it slept after 5 min and
            // a new file then waited for QEFTO to be opened).
            val backsUp = runCatching { accountId in CameraBackup.accountsBackingUp(context) }.getOrDefault(false)
            if (CloudAccounts.shouldSleep(onScreen, awake = telegram != null, busy = busy, quietMs = now - busyAt, backsUp = backsUp)) sleep()
        }
    }
}

private const val SLEEP_CHECK_MS = 60_000L

/**
 * Closes this account's Telegram client without signing out (N-306): the session, keys and cached index stay on this
 * phone, so [resume] opens it again. Its Safe locks and its previews leave memory.
 */
internal fun Cloud.sleep() {
    val client = telegram ?: return
    QeftoLog.i("accounts", "account $accountId sleeps (nothing to do for ${CloudAccounts.SLEEP_AFTER_MS / 60_000} min)")
    // The client stops driving the screen first, so its closing isn't taken for a sign-out.
    telegram = null
    authJob?.cancel(); authJob = null
    prepareJob?.cancel(); prepareJob = null
    dropStreams()
    lockSafe()
    watcher?.invoke(); watcher = null
    engine = null; keychain = null; backend = null
    thumbs.clear()
    phaseState.value = if (secrets.plain(Cloud.CONNECTED) == "1") CloudPhase.Starting else CloudPhase.Off
    scope.launch { runCatching { client.send(org.drinkless.tdlib.TdApi.Close()) } }
}

/** Lets go of a removed account's cloud for good ([CloudAccounts.remove]): its client, its work, the phone's network callback. */
internal fun Cloud.close() {
    val client = telegram
    telegram = null
    runCatching { stopTransfers() }
    dropStreams()
    lockSafe()
    networkCallback?.let { cb -> runCatching { context.getSystemService(android.net.ConnectivityManager::class.java)?.unregisterNetworkCallback(cb) } }
    networkCallback = null
    thumbs.clear()
    forgetIndexes()
    scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    if (client != null) kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
        kotlinx.coroutines.withTimeoutOrNull(5_000) { runCatching { client.send(org.drinkless.tdlib.TdApi.Close()) } }
    }
}
