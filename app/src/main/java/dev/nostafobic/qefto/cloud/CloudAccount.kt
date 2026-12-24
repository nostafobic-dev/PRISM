// Cloud › the account and the log: the profile, log out, a session ended elsewhere, start over, tidying
// the log. Part of Cloud (Cloud.kt holds its state); see docs/SKELETON.md › 4.

package dev.nostafobic.qefto.cloud

import android.content.Context
import android.graphics.BitmapFactory
import dev.nostafobic.qefto.QeftoLog
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import java.io.File
import dev.nostafobic.qefto.cloud.Cloud.Companion.TIDY_EVERY_MS
import dev.nostafobic.qefto.cloud.Cloud.TidyState
import dev.nostafobic.qefto.cloud.Cloud.Companion.CONNECTED
import dev.nostafobic.qefto.cloud.Cloud.Companion.PROFILE_NAME
import dev.nostafobic.qefto.cloud.Cloud.Companion.PROFILE_USER
import dev.nostafobic.qefto.cloud.Cloud.Companion.PROFILE_ID
import dev.nostafobic.qefto.cloud.Cloud.Companion.MASTER
import dev.nostafobic.qefto.cloud.Cloud.Companion.INDEX
import dev.nostafobic.qefto.cloud.Cloud.Companion.KEYCHAIN_SEEN
import dev.nostafobic.qefto.cloud.Cloud.Companion.KEYCHAIN_AT
import dev.nostafobic.qefto.cloud.Cloud.Companion.CHANNEL
import dev.nostafobic.qefto.cloud.Cloud.Companion.DB_KEY
import dev.nostafobic.qefto.cloud.Cloud.Companion.SAFE_KEYCHAIN
import dev.nostafobic.qefto.cloud.Cloud.Companion.SAFE_INDEX
import dev.nostafobic.qefto.cloud.Cloud.Companion.SAFE_BIO
import dev.nostafobic.qefto.cloud.Cloud.Companion.SAFE_STRICT
import dev.nostafobic.qefto.cloud.Cloud.Companion.SAFE_RESETS
import dev.nostafobic.qefto.cloud.Cloud.Companion.SAFE_KEY
import dev.nostafobic.qefto.cloud.Cloud.Companion.SAFE_FINGER_OFF
import dev.nostafobic.qefto.cloud.Cloud.Companion.SAFE_FINGER_ON
import dev.nostafobic.qefto.cloud.Cloud.Companion.SAFE_SCREEN_LOCK
import dev.nostafobic.qefto.cloud.Cloud.Companion.OLD_CHANNEL_TITLE

private val Cloud.tidyPrefs get() = context.getSharedPreferences(place.name("qefto.cloud.tidy"), Context.MODE_PRIVATE)
fun Cloud.loadTidy() { tidyState.update { it.copy(at = tidyPrefs.getLong("at", 0), removed = tidyPrefs.getInt("removed", 0)) } }

/**
 * Tidies the cloud's log (owner: "compacted over time, safely, never losing the index"): the main cloud's, and the
 * Safe's while it's open (`CloudEngine.compact`). By itself at most once a day, when nothing is uploading or
 * downloading and at least [CloudEngine.COMPACT_MINIMUM] old entries could go; [manual] (Settings › Tidy now) tidies
 * whatever there is. [done] gets a line to show.
 */
fun Cloud.tidyLog(manual: Boolean = false, done: (String) -> Unit = {}) {
    val engine = engine ?: run { done(msg("Open your cloud first.")); return }
    if (tidyState.value.running) { done(msg("Already tidying.")); return }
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
            QeftoLog.i("cloud", if (removed > 0) "Tidied the log: $removed old entries replaced by a checkpoint" else "Log tidy: nothing to do ($minimum needed)")
            if (removed > 0) tidyPrefs.edit().putLong("at", now).putInt("removed", removed).apply()
            if (removed > 0) msg("Tidied: {} old notes replaced by one summary", removed) else msg("Nothing to tidy yet")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            QeftoLog.w("cloud", "Log tidy failed: ${e.javaClass.simpleName}")
            friendly(e)
        }
        tidyState.value = TidyState(tidyPrefs.getLong("at", 0), tidyPrefs.getInt("removed", 0), running = false)
        withContext(Dispatchers.Main) { done(line) }
    }
}

private val Cloud.photoFile get() = File(context.filesDir, place.file(AccountPlace.PHOTO, ".jpg"))

/** The account shown on the profile button, kept on this phone so it appears without starting Telegram. */
internal fun Cloud.savedProfile(): CloudProfile? {
    if (secrets.plain(CONNECTED) != "1") return null
    val name = secrets.text(PROFILE_NAME) ?: return null
    val photo = photoFile.takeIf { it.isFile }?.let { runCatching { BitmapFactory.decodeFile(it.path) }.getOrNull() }
    return CloudProfile(name, secrets.text(PROFILE_USER).orEmpty(), photo)
}

/**
 * Keeps the account's name, username and photo. rc33: also its Telegram user id; false when the same Telegram account
 * is already on this phone under an earlier account, which then stays and this one is signed out ([CloudAccounts.checkTwin]).
 */
internal fun Cloud.loadProfile(client: Telegram, me: TdApi.User): Boolean {
    val username = me.usernames?.activeUsernames?.firstOrNull().orEmpty()
    val name = listOf(me.firstName, me.lastName).filter { it.isNotBlank() }.joinToString(" ")
    if (!CloudAccounts.checkTwin(context, accountId, me.id, if (username.isNotBlank()) "@$username" else name.ifBlank { tr("This account") })) return false
    secrets.putPlain(PROFILE_ID, me.id.toString())
    secrets.putText(PROFILE_NAME, name)
    secrets.putText(PROFILE_USER, username)
    profileState.update { CloudProfile(name, username, it?.photo) }
    val small = me.profilePhoto?.small ?: run { photoFile.delete(); profileState.update { it?.copy(photo = null) }; return true }
    scope.launch {
        val file = runCatching { client.send(TdApi.DownloadFile(small.id, 1, 0, 0, true)) }.getOrNull() ?: return@launch
        val path = file.local.path.takeIf { file.local.isDownloadingCompleted } ?: return@launch
        runCatching { File(path).copyTo(photoFile, overwrite = true) }
        val photo = runCatching { BitmapFactory.decodeFile(path) }.getOrNull() ?: return@launch
        profileState.update { it?.copy(photo = photo) }
    }
    return true
}

/** Signs this phone out of Telegram and forgets the cloud's keys here. The cloud itself stays in Telegram. */
fun Cloud.logout() {
    endedState.value = false
    signOutHere(telegram, CloudPhase.Off, sendLogOut = true)
    profileState.value = null
}

/**
 * Telegram ended this phone's session (beta28). Everything [logout] forgets is forgotten here too, since whoever
 * ended it may not want this phone in the cloud any more. The account photo stays in memory, with a red mark,
 * until the next sign-in.
 */
internal fun Cloud.sessionEnded(client: Telegram) {
    if (telegram !== client) return
    QeftoLog.w("cloud", "Telegram ended this phone's session")
    val shown = profileState.value
    endedState.value = true
    signOutHere(client, CloudPhase.SignedOut(msg("Your Telegram session on this phone was ended, from another device or by Telegram.")),
        sendLogOut = !client.loggedOut)
    profileState.value = shown
}

private fun Cloud.signOutHere(client: Telegram?, phase: CloudPhase, sendLogOut: Boolean) {
    // beta91: the sharp previews kept on this phone go with the session.
    runCatching { sharpDir.deleteRecursively() }
    // beta97: and the folders starred here, and any upload's place (its parts can't be cleared without the session).
    runCatching { stars.clear() }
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
        SAFE_KEY, SAFE_FINGER_OFF, SAFE_FINGER_ON, SAFE_SCREEN_LOCK, PROFILE_NAME, PROFILE_USER, PROFILE_ID)
    forgetIndexes()
    photoFile.delete()
    // beta77: the cloud's photo albums go with it (rc32: they're sorted from the account on screen's cloud).
    if (accountId == CloudAccounts.shownId(context)) runCatching { dev.nostafobic.qefto.photos.PhotoAlbums.forget(context, dev.nostafobic.qefto.photos.PhotoAlbums.Side.Cloud) }
    runCatching { SafeLock.forget(place) }
    thumbs.clear()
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
        place.files(context, "tdlib").deleteRecursively()
        place.cache(context, "tdlib").deleteRecursively()
        place.cache(context, "cloud-open").deleteRecursively()
        tempDir.deleteRecursively()
    }
}

/**
 * beta80 (owner: "If I forget the passphrase of my cloud and don't have a recovery key, then it's done for me. So,
 * add 'Forget it' option like the safe. It'll delete the channel 'QEFTO Cloud' and start over everything, but also
 * add a strict warning"; chose to let the user choose whether the old channel stays): starts a new, empty cloud.
 * With [keepOld] the old channel stays in Telegram, renamed "QEFTO Cloud (old)" and without QEFTO's marker, so QEFTO
 * never opens it again but files from normal folders can still be saved from it in Telegram; otherwise it's deleted
 * with everything in it (the Safe too). Offered only at Unlock, where the channel was found but can't be opened.
 * Other phones find the new cloud and ask for its passphrase.
 */
fun Cloud.startOver(keepOld: Boolean, done: (String?) -> Unit) {
    val client = telegram
    val chat = backend?.chatId ?: secrets.plain(CHANNEL)?.toLongOrNull()
    if (client == null || chat == null || phaseState.value !is CloudPhase.Unlock) { done(msg("Open the cloud's unlock page first.")); return }
    prepareJob?.cancel(); prepareJob = null
    phaseState.value = CloudPhase.Preparing(if (keepOld) msg("Putting the old cloud aside") else msg("Deleting the old cloud"))
    scope.launch {
        try {
            if (keepOld) {
                client.send(TdApi.SetChatTitle(chat, OLD_CHANNEL_TITLE))
                client.send(TdApi.SetChatDescription(chat, "An old Qefto Cloud, replaced on ${java.time.LocalDate.now()}. Qefto no longer opens it. " +
                    "Files from its normal folders can still be saved from here."))
            } else client.send(TdApi.DeleteChat(chat))
            QeftoLog.i("cloud", if (keepOld) "Started over: the old channel is kept, renamed" else "Started over: the old channel is deleted")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            QeftoLog.e("cloud", "Starting over failed", e)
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
        secrets.clear(MASTER, INDEX, KEYCHAIN_SEEN, KEYCHAIN_AT, CHANNEL, SAFE_KEYCHAIN, SAFE_INDEX, SAFE_BIO, SAFE_STRICT, SAFE_RESETS, SAFE_KEY, SAFE_FINGER_ON, SAFE_SCREEN_LOCK)
        forgetIndexes()
        if (accountId == CloudAccounts.shownId(context)) runCatching { dev.nostafobic.qefto.photos.PhotoAlbums.forget(context, dev.nostafobic.qefto.photos.PhotoAlbums.Side.Cloud) }
        runCatching { SafeLock.forget(place) }
        thumbs.clear()
        transferState.value = emptyList()
        safeState.value = SafePhase.Checking
        place.cache(context, "cloud-open").deleteRecursively()
        withContext(Dispatchers.Main) { done(null) }
        // No QEFTO Cloud channel now: a new one is made and a new passphrase asked.
        openCloud(client)
    }
}

// ---------------------------------------------------------------------------------------------
// Safe (decision N-33)
// ---------------------------------------------------------------------------------------------
