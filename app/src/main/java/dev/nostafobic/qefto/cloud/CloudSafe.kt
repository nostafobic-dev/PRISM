// Cloud › the Safe: set up, unlock (passphrase, PIN, recovery, fingerprint), its settings, reset, lock.
// Part of Cloud (Cloud.kt holds its state); see docs/SKELETON.md › 4.

package dev.nostafobic.qefto.cloud

import android.content.Context
import dev.nostafobic.qefto.CrashLog
import dev.nostafobic.qefto.QeftoLog
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import dev.nostafobic.qefto.cloud.Cloud.Companion.SAFE_KEYCHAIN
import dev.nostafobic.qefto.cloud.Cloud.Companion.SAFE_TYPE
import dev.nostafobic.qefto.cloud.Cloud.Companion.SAFE_BIO
import dev.nostafobic.qefto.cloud.Cloud.Companion.SAFE_STRICT
import dev.nostafobic.qefto.cloud.Cloud.Companion.SAFE_KEY
import dev.nostafobic.qefto.cloud.Cloud.Companion.SAFE_FINGER_OFF
import dev.nostafobic.qefto.cloud.Cloud.Companion.SAFE_FINGER_ON
import dev.nostafobic.qefto.cloud.Cloud.Companion.SAFE_SCREEN_LOCK
import dev.nostafobic.qefto.cloud.Cloud.Companion.MASTER
import dev.nostafobic.qefto.cloud.Cloud.Companion.KEYCHAIN_SEEN
import dev.nostafobic.qefto.cloud.Cloud.Companion.SAFE_LOCKS
import dev.nostafobic.qefto.cloud.Cloud.Companion.SAFE_INDEX
import dev.nostafobic.qefto.cloud.Cloud.Companion.SAFE_RESETS

internal fun Cloud.foundSafe(found: Keychain) {
    if (found.purpose != Keychain.SAFE_PURPOSE) return
    val first = safeKeychain == null
    safeKeychain = found
    secrets.putText(SAFE_KEYCHAIN, found.json())
    // Up to beta30 one "safeType" value said how the Safe opens: it belongs to the keychain this phone had.
    secrets.plain(SAFE_TYPE)?.let { legacy -> rememberLock(found, legacy == "pin"); secrets.putPlain(SAFE_TYPE, null) }
    if (first && safeEngine == null && safeState.value !is SafePhase.Recovery) safeState.value = SafePhase.Locked()
}

/** Whether fingerprint unlock is set up on this phone. */
val Cloud.fingerprintOn get() = secrets.plain(SAFE_BIO) != null
/** Whether the Safe asks for both the fingerprint and the passphrase. */
val Cloud.strict get() = secrets.plain(SAFE_STRICT) == "1"
/** Whether this phone keeps the Safe's key (sealed by the Keystore), so the passphrase is asked only once per phone. */
val Cloud.safeRemembered get() = (fingerOn || safeScreenLock) && safeKept && !strict
private val Cloud.safeKept get() = secrets.plain(SAFE_KEY) != null || safeKeeping

/**
 * Opens the Safe with the key this phone keeps, after a fingerprint, or the phone's screen lock where the person turned
 * that on (N-401); the Safe's own PIN or password is the other way in.
 */
fun Cloud.openRememberedSafe(context: Context) {
    scope.launch {
        // One being sealed right now is waited for.
        sealOldSafeKey()
        withContext(Dispatchers.Main) {
            val kept = secrets.plain(SAFE_KEY) ?: run { safeState.value = SafePhase.Locked(); return@withContext }
            SafeLock.openKept(context, place, kept, finger = fingerOn, screenLock = safeScreenLock, other = if (safeUsesPin) tr("Use PIN") else tr("Use password"),
                lost = { forgetSafeKey() }) { key, error ->
                if (key == null) { safeState.value = SafePhase.Locked(error.orEmpty()); return@openKept }
                // A fingerprint set up since it was sealed: from now on that opens it too.
                if (!SafeLock.madeFor(kept, SafeLock.waysIn(context, fingerOn, safeScreenLock))) keepSafeKey(key)
                scope.launch { openSafe(key) }
            }
        }
    }
}

/** Stops keeping the Safe's key on this phone: the passphrase is asked next time. */
fun Cloud.forgetSafeKey() {
    safeKeepRound.incrementAndGet(); safeKeeping = false
    secrets.clear(SAFE_KEY)
    SafeLock.forgetKept(place)
}

/** Every key of the Safe that this phone has, for good: signed out, or the Safe is gone. */
internal fun Cloud.forgetSafeKeys() { forgetSafeKey(); SafeLock.forgetBoth(place) }

/**
 * 2.2.0 (N-413): a key kept before then was sealed so that QEFTO could open it without Android having asked anybody. It's
 * sealed again the new way, with nothing to ask for, and the old one is gone. Also waits for a sealing under way.
 */
internal suspend fun Cloud.sealOldSafeKey() = safeKeep.withLock {
    val round = safeKeepRound.get()
    val old = secrets.plain(SAFE_KEY)?.takeUnless(SafeLock::isKept) ?: return@withLock
    val key = secrets.open(old)
    val ways = if (strict) 0 else SafeLock.waysIn(context, fingerOn, safeScreenLock)
    val sealed = if (key == null || ways == 0) null else runCatching { SafeLock.keep(place, ways, key) }
        .onFailure { QeftoLog.w("safe", "This phone can't seal the Safe's key: ${it.javaClass.simpleName}") }.getOrNull()
    key?.fill(0)
    // Turned off, sealed anew or signed out meanwhile: that counts.
    if (round == safeKeepRound.get()) secrets.putPlain(SAFE_KEY, sealed) else SafeLock.forgetKept(place)
}

/**
 * Whether the person turned fingerprint unlock on. 2.1.0 (the owner after rc10: "after I open the safe, the
 * fingerprint unlock option automatically turned on. Keep it off by default. Let the user decide"): off until turned
 * on. Up to rc10 every unlock kept the key unless it had been turned off, so a key kept then wasn't a choice and
 * doesn't count; "Ask for both" was one, and counts.
 */
private val Cloud.fingerOn get() = when (secrets.plain(SAFE_FINGER_ON)) { "1" -> true; "0" -> false; else -> strict }

/**
 * Whether the phone's own screen lock (its PIN, pattern or password) opens the Safe too. 2.1.1 (the owner: "the safe only
 * allows phone's fingerprint, it doesn't allow typing password/pin/pattern", N-401): off until turned on, since whoever
 * knows the phone's PIN can then open the Safe. Never together with "Ask for both".
 */
val Cloud.safeScreenLock get() = secrets.plain(SAFE_SCREEN_LOCK) == "1" && !strict

/** The phone's screen lock as a way into the Safe, on or off (the Safe must be open for on: its key is kept from here). */
fun Cloud.setSafeScreenLock(on: Boolean, failed: (String) -> Unit = {}) {
    if (on && strict) return
    secrets.putPlain(SAFE_SCREEN_LOCK, if (on) "1" else null)
    // Off with the fingerprint still on: sealed again, for the fingerprint alone.
    if (on || fingerOn) safeKey?.let { keepSafeKey(it, failed) } else forgetSafeKey()
}

/**
 * Keeps the Safe's key after an unlock while a fingerprint or the screen lock may open it; otherwise forgets any kept before
 * (up to rc10). It's sealed for just those ways ([SafeLock.keep]), off the main thread; [failed] says so when this phone can't.
 */
private fun Cloud.keepSafeKey(key: ByteArray, failed: (String) -> Unit = {}) {
    if (!fingerOn && !safeScreenLock) { forgetSafeKey(); return }
    if (strict) return
    val mine = safeKeepRound.incrementAndGet()
    val copy = key.copyOf()
    safeKeeping = true
    scope.launch {
        safeKeep.withLock {
            if (mine != safeKeepRound.get()) { copy.fill(0); return@withLock }
            val ways = SafeLock.waysIn(context, fingerOn, safeScreenLock)
            val sealed = if (ways == 0) Result.success(null) else runCatching { SafeLock.keep(place, ways, copy) }
            copy.fill(0)
            // Turned off, or signed out, meanwhile: the pair just made goes too.
            if (mine != safeKeepRound.get()) { SafeLock.forgetKept(place); return@withLock }
            secrets.putPlain(SAFE_KEY, sealed.getOrNull())
            safeKeeping = false
            sealed.exceptionOrNull()?.let { e ->
                QeftoLog.w("safe", "This phone can't seal the Safe's key: ${e.javaClass.simpleName}")
                withContext(Dispatchers.Main) { failed(msg("This phone can't keep a fingerprint key ({}).", e.javaClass.simpleName)) }
            }
        }
    }
}

/** Whether the Safe opens with a fingerprint on this phone, either way (the kept key or the fingerprint key). */
val Cloud.safeFingerprint get() = fingerOn && (safeKept || fingerprintOn)

/**
 * Fingerprint unlock on or off (beta21: one switch). On keeps the open Safe's key, opened by a fingerprint; off
 * forgets every key on this phone, so the PIN or password is asked each time (unless the screen lock may open it too).
 */
fun Cloud.setSafeFingerprint(on: Boolean, failed: (String) -> Unit = {}) {
    secrets.putPlain(SAFE_FINGER_OFF, null)
    if (on) secrets.putPlain(SAFE_FINGER_ON, "1")
    else { secrets.putPlain(SAFE_FINGER_ON, "0"); secrets.clear(SAFE_BIO, SAFE_STRICT); SafeLock.forgetBoth(place) }
    // Off with the screen lock still on: sealed again, for the screen lock alone.
    if (on || safeScreenLock) safeKey?.let { keepSafeKey(it, failed) } else forgetSafeKey()
}

/** Stops keeping the cloud's key on this phone: the passphrase or recovery key is asked at the next start. */
fun Cloud.forgetCloudKey() = secrets.clear(MASTER, KEYCHAIN_SEEN)

/**
 * Whether the Safe is opened with a 6-digit PIN (beta11) rather than a password. Remembered per keychain on this
 * phone (beta31, [SafeLockTypes]); a keychain this phone hasn't opened yet shows the keyboard, which takes both.
 */
val Cloud.safeUsesPin: Boolean get() {
    val keys = safeKeychain ?: return false
    return SafeLockTypes.read(secrets.plain(SAFE_LOCKS))[SafeLockTypes.id(keys)] == true
}

private fun Cloud.rememberLock(keys: Keychain, pin: Boolean) {
    val stored = secrets.plain(SAFE_LOCKS)
    val id = SafeLockTypes.id(keys)
    if (SafeLockTypes.read(stored)[id] == pin) return
    secrets.putPlain(SAFE_LOCKS, SafeLockTypes.with(stored, id, pin))
    QeftoLog.i("safe", "Opens with a " + if (pin) "PIN" else "password")
}

fun Cloud.setupSafe(passphrase: CharArray, pin: Boolean = false) {
    val backend = backend ?: return
    val valid = if (pin) passphrase.size == 6 && passphrase.all(Char::isDigit) else passphrase.size >= 8
    if (!valid) { safeState.value = SafePhase.NotSetUp; passphrase.fill(' '); return }
    safeState.value = SafePhase.Working(msg("Making the Safe's keys"))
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

fun Cloud.safeRecoverySaved() {
    val key = pendingSafe ?: return
    pendingSafe = null
    keepSafeKey(key)
    scope.launch { openSafe(key) }
}

/** Unlocks with the passphrase. In "ask for both" mode a fingerprint is asked for afterwards ([context] shows it). */
fun Cloud.unlockSafe(passphrase: CharArray, context: Context) {
    val keys = safeKeychain ?: return
    safeState.value = SafePhase.Working(msg("Unlocking"))
    scope.launch {
        val attempt = runCatching { withContext(Dispatchers.Default) { keys.unlock(passphrase) } }
        val key = attempt.getOrNull()
        // beta31: what opened it says how it opens, so a forgotten or unknown lock type mends itself.
        val pinLike = SafeLockTypes.looksLikePin(passphrase)
        if (key != null) rememberLock(keys, pinLike)
        passphrase.fill(' ')
        when {
            attempt.exceptionOrNull() is OutOfMemoryError -> safeState.value = SafePhase.Locked(friendly(attempt.exceptionOrNull()!!))
            // rc28: named after what was typed (six digits are a PIN), whichever way the page shows next.
            key == null -> safeState.value = SafePhase.Locked(wrongSafeSecret(pinLike))
            strict && fingerprintOn -> withContext(Dispatchers.Main) {
                val sealed = CloudCrypto.unb64(secrets.plain(SAFE_BIO)!!)
                SafeLock.open(context, place, sealed) { fromFinger, error ->
                    if (fromFinger != null && fromFinger.contentEquals(key)) scope.launch { openSafe(key) }
                    else safeState.value = SafePhase.Locked(error ?: msg("The Safe asks for your fingerprint too."))
                }
            }
            else -> { keepSafeKey(key); openSafe(key) }
        }
    }
}

/** rc28: what a wrong PIN or password is told. */
internal fun wrongSafeSecret(pin: Boolean) = if (pin) msg("That PIN doesn't open the Safe.") else msg("That password doesn't open the Safe.")

fun Cloud.unlockSafeWithRecovery(code: String) {
    val keys = safeKeychain ?: return
    val secret = RecoveryKey.parse(code) ?: run { safeState.value = SafePhase.Locked(msg("That recovery key has a typo. It's 32 letters and digits.")); return }
    scope.launch {
        val key = runCatching { keys.unlockWithRecovery(secret) }.getOrNull()
        if (key == null) safeState.value = SafePhase.Locked(msg("That recovery key doesn't open the Safe.")) else { keepSafeKey(key); openSafe(key) }
    }
}

fun Cloud.unlockSafeWithFingerprint(context: Context) {
    val sealed = secrets.plain(SAFE_BIO)?.let(CloudCrypto::unb64) ?: return
    SafeLock.open(context, place, sealed) { key, error ->
        if (key != null) scope.launch { openSafe(key) }
        else {
            if (error != null && "reset" in error) secrets.clear(SAFE_BIO)
            safeState.value = SafePhase.Locked(error.orEmpty())
        }
    }
}

/** Turns fingerprint unlock on (the Safe must be open) or off. */
fun Cloud.setFingerprint(context: Context, on: Boolean, done: (String?) -> Unit) {
    if (!on) { secrets.clear(SAFE_BIO, SAFE_STRICT); SafeLock.forgetBoth(place); done(null); return }
    val key = safeKey ?: return done(msg("Unlock the Safe first."))
    SafeLock.seal(context, place, key) { sealed, error ->
        if (sealed != null) secrets.putPlain(SAFE_BIO, CloudCrypto.b64(sealed))
        done(if (sealed == null) error ?: msg("Fingerprint unlock wasn't turned on.") else null)
    }
}

/**
 * Changes how the Safe opens: a new PIN or password (the Safe must be open). Its files keep the same key; only the
 * wrapped copy in the channel changes, and the recovery key keeps working.
 */
fun Cloud.changeSafeSecret(secret: CharArray, pin: Boolean, done: (String?) -> Unit) {
    val backend = backend ?: return done(msg("The cloud isn't open."))
    val keys = safeKeychain ?: return done(msg("The Safe isn't set up."))
    val key = safeKey ?: return done(msg("Unlock the Safe first."))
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

fun Cloud.setStrict(on: Boolean) {
    // Only offered while fingerprint unlock is on, so that's the person's choice from here (up to rc10 it went unsaid).
    if (fingerOn) secrets.putPlain(SAFE_FINGER_ON, "1")
    secrets.putPlain(SAFE_STRICT, if (on) "1" else null)
    // N-401: "both" means the Safe's own code and a finger, so the screen lock is no way in any more.
    if (on) { forgetSafeKey(); secrets.clear(SAFE_SCREEN_LOCK) } else safeKey?.let { keepSafeKey(it) }
}

private suspend fun Cloud.openSafe(key: ByteArray) {
    try { openSafeNow(key) } catch (e: Throwable) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        dev.nostafobic.qefto.CrashLog.record(context, e, fatal = false)
        safeEngine = null
        safeState.value = SafePhase.Failed(msg("The Safe couldn't open: {}", friendly(e)))
    }
}

private suspend fun Cloud.openSafeNow(key: ByteArray) {
    val backend = backend ?: return
    val cached = savedSafeIndex(key)
    safeKey = key
    val usable = cached?.takeUnless { it.hasUnsentIds(::unsentMessageId) }
    if (cached != null && usable == null) QeftoLog.w("safe", "The Safe's saved list had ids of messages that were still sending; reading it again")
    val safe = CloudEngine(backend, key, tempDir, safe = true, index = usable ?: CloudIndex())
    safeEngine = safe
    safeState.value = SafePhase.Open
    versionState.update { it + 1 }
    // N-365: a list an older build kept in the settings moves to its own file.
    if (secrets.plain(SAFE_INDEX) != null) safeIndexSaves.trySend(Unit)
    runCatching { if (safe.sync()) changed(CloudSpace.Safe) }
}

internal fun Cloud.resetSeen(id: String) = secrets.plain(SAFE_RESETS).orEmpty().split(',').contains(id)
internal fun Cloud.markResetSeen(id: String) = secrets.putPlain(SAFE_RESETS, (secrets.plain(SAFE_RESETS).orEmpty().split(',').filter { it.isNotBlank() } + id).takeLast(20).joinToString(","))

/** Forgets everything this phone keeps about the Safe: keys, fingerprint unlock, its list and previews (beta19). */
internal fun Cloud.forgetSafe() {
    val open = safeEngine
    safeEngine = null
    dropSafeKey(open, stop = true)
    pendingSafe?.fill(0); pendingSafe = null
    safeKeychain = null
    secrets.clear(SAFE_KEYCHAIN, SAFE_INDEX, SAFE_BIO, SAFE_STRICT, SAFE_KEY, SAFE_TYPE, SAFE_FINGER_OFF, SAFE_FINGER_ON, SAFE_SCREEN_LOCK)
    safeIndexFile.delete()
    forgetSafeKeys()
    safeThumbs.clear()
    place.cache(context, "safe-open").deleteRecursively()
    safeState.value = SafePhase.NotSetUp
    versionState.update { it + 1 }
}

/**
 * Deletes the Safe for good (beta19), even while it's locked and its PIN, password and recovery key are lost: its
 * keychains first (so it's gone even if the rest is interrupted), then its entries and files, chosen by the main
 * cloud without the Safe's key (`CloudEngine.safeMessages`; the main cloud's files are never touched). Then other
 * phones are told through the main log, and this phone forgets the Safe. [done] gets null, or what went wrong.
 */
fun Cloud.deleteSafe(done: (String?) -> Unit) {
    val backend = backend
    val main = engine
    if (backend == null || main == null) { done(msg("Open your cloud first.")); return }
    val before = safeState.value
    safeState.value = SafePhase.Working(msg("Deleting the Safe"))
    scope.launch {
        try {
            val all = backend.messages()
            val chosen = main.safeMessages(all, System.currentTimeMillis())
            val keychains = all.filter { m -> m.text?.let { CloudMessages.isKeychain(it, safe = true) } == true }.map { it.id }
            backend.delete(keychains)
            backend.delete(chosen.filter { it !in keychains })
            QeftoLog.i("safe", "Deleted the Safe: ${keychains.size} keychain(s), ${chosen.size} message(s) in all")
            runCatching { markResetSeen(main.resetSafe()) }
            forgetSafe()
            withContext(Dispatchers.Main) { done(null) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            QeftoLog.e("safe", "Deleting the Safe failed", e)
            safeState.value = before
            withContext(Dispatchers.Main) { done(friendly(e)) }
        }
    }
}

/** Tests only (beta88): the cloud's [cloud] engine and an open Safe ([safe] with its [key]), without Telegram. */
@androidx.annotation.VisibleForTesting
internal fun Cloud.openForTest(cloud: CloudEngine?, safe: CloudEngine?, key: ByteArray?) {
    engine = cloud
    safeEngine = safe
    safeKey = key
    if (safe != null) safeState.value = SafePhase.Open
    versionState.update { it + 1 }
}

/** Locks the Safe: forgets its key, its previews and any file opened from it. */
fun Cloud.lockSafe() {
    dropStreams(CloudSpace.Safe)
    val wasOpen = safeEngine != null
    val open = safeEngine
    safeEngine = null
    dropSafeKey(open, stop = false)
    pendingSafe?.fill(0); pendingSafe = null
    safeThumbs.clear()
    place.cache(context, "safe-open").deleteRecursively()
    if (wasOpen || safeState.value is SafePhase.Recovery) safeState.value = SafePhase.Locked()
}

// ---------------------------------------------------------------------------------------------
// Files
// ---------------------------------------------------------------------------------------------
