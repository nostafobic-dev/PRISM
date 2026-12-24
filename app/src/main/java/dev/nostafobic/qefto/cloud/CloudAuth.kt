// Cloud › Telegram sign-in: what Telegram asks for (phone, code, password, email, QR) and its errors.
// Part of Cloud (Cloud.kt holds its state); see docs/SKELETON.md › 4.

package dev.nostafobic.qefto.cloud

import dev.nostafobic.qefto.QeftoLog
import dev.nostafobic.qefto.design.msg
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import java.io.File
import dev.nostafobic.qefto.cloud.Cloud.Companion.CONNECTED

private fun Cloud.describe(type: TdApi.AuthenticationCodeType?) = when (type) {
    is TdApi.AuthenticationCodeTypeTelegramMessage -> msg("in your Telegram app on another device")
    is TdApi.AuthenticationCodeTypeSms, is TdApi.AuthenticationCodeTypeSmsWord, is TdApi.AuthenticationCodeTypeSmsPhrase -> msg("by SMS")
    is TdApi.AuthenticationCodeTypeCall -> msg("by a phone call")
    is TdApi.AuthenticationCodeTypeFlashCall, is TdApi.AuthenticationCodeTypeMissedCall -> msg("as the last digits of a missed call")
    is TdApi.AuthenticationCodeTypeFragment -> msg("on Fragment")
    else -> msg("by Telegram")
}

internal suspend fun Cloud.onAuth(client: Telegram, state: TdApi.AuthorizationState) {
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
        // 2.0.1: a "Forgot password?" in progress stays on screen; Telegram is still waiting for the password.
        is TdApi.AuthorizationStateWaitPassword -> phaseState.value = CloudPhase.Password(state.passwordHint.orEmpty(),
            recoveryEmail = state.recoveryEmailAddressPattern.orEmpty(), hasRecovery = state.hasRecoveryEmailAddress,
            forgot = (phaseState.value as? CloudPhase.Password)?.forgot)
        is TdApi.AuthorizationStateWaitEmailAddress -> phaseState.value = CloudPhase.Email()
        is TdApi.AuthorizationStateWaitEmailCode -> phaseState.value = CloudPhase.EmailCode(state.codeInfo.emailAddressPattern)
        // A new link every 30 s or so: only while the QR step is what the user chose (beta28).
        is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> if (!restarting) phaseState.value = CloudPhase.Qr(state.link)
        is TdApi.AuthorizationStateWaitRegistration -> phaseState.value = CloudPhase.NoAccount
        is TdApi.AuthorizationStateWaitPremiumPurchase -> phaseState.value = CloudPhase.Failed(msg("Telegram asks for Premium to sign in with this number from a new app. Sign in once in Telegram's own app, then try again."))
        is TdApi.AuthorizationStateReady -> { busyState.value = false; endedState.value = false; secrets.putPlain(CONNECTED, "1"); openCloud(client) }
        // QEFTO's own sign-outs let go of the client first, so a signed-in client logging out here means Telegram
        // ended the session: from another device's Devices list, or by itself (beta28).
        is TdApi.AuthorizationStateLoggingOut, is TdApi.AuthorizationStateClosing ->
            if (client.loggedOut && secrets.plain(CONNECTED) == "1") sessionEnded(client) else phaseState.value = CloudPhase.Preparing(msg("Signing out"))
        is TdApi.AuthorizationStateClosed -> if (telegram === client) when {
            client.loggedOut && secrets.plain(CONNECTED) == "1" -> sessionEnded(client)
            secrets.plain(CONNECTED) != "1" -> { telegram = null; phaseState.value = CloudPhase.Off }
            else -> { telegram = null; prepareJob?.cancel(); phaseState.value = CloudPhase.Failed(msg("Telegram's library stopped. Tap Try again.")) }
        }
    }
}

internal fun Cloud.authError(e: Throwable): String {
    val message = (e as? TelegramException)?.message.orEmpty()
    return when {
        "PHONE_NUMBER_INVALID" in message -> msg("That phone number isn't valid. Include the country code, like +880 1…")
        "PHONE_CODE_INVALID" in message -> msg("That code isn't right. Check it and try again.")
        "PHONE_CODE_EXPIRED" in message -> msg("That code expired. Ask for a new one.")
        "PASSWORD_HASH_INVALID" in message -> msg("That password isn't right.")
        "CODE_INVALID" in message || "PASSWORD_RECOVERY_CODE" in message -> msg("That code isn't right. Check the email and try again.")
        "PASSWORD_RECOVERY_NA" in message -> NO_RECOVERY
        "PASSWORD_RECOVERY_EXPIRED" in message -> msg("That code expired. Go back and ask for a new one.")
        "PHONE_NUMBER_BANNED" in message -> msg("Telegram has banned this phone number.")
        (e as? TelegramException)?.retryAfter != null -> tooMany(e.retryAfter!!)
        message.isNotBlank() -> msg("Telegram says: {}", message.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() })
        else -> e.message ?: msg("Something went wrong.")
    }
}

/** Words for any failure, including running out of memory while deriving a key. */
internal fun Cloud.friendly(e: Throwable): String = when (e) {
    is OutOfMemoryError -> msg("This phone ran out of free memory while working on your keys. Close other apps and try again.")
    else -> authError(e)
}

private fun tooMany(seconds: Int) = when {
    seconds < 90 -> msg("Too many tries. Wait {} seconds and try again.", seconds)
    seconds < 5400 -> msg("Too many tries. Wait {} minutes and try again.", seconds / 60)
    else -> msg("Too many tries. Wait {} hours and try again.", seconds / 3600)
}

private fun Cloud.act(block: suspend (Telegram) -> Unit, onError: (String) -> CloudPhase) {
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

fun Cloud.phone(number: String) {
    val client = telegram
    when {
        // Telegram doesn't take a phone number while a QR sign-in is pending, and keeps that state even after
        // QEFTO closes (beta28): start the sign-in again and send the number once it asks for one.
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
fun Cloud.code(code: String) {
    val current = phaseState.value as? CloudPhase.Code ?: return
    act({ it.send(TdApi.CheckAuthenticationCode(code.filter(Char::isLetterOrDigit))) }) { current.copy(error = it) }
}
fun Cloud.password(password: String) {
    val current = phaseState.value as? CloudPhase.Password ?: return
    act({ it.send(TdApi.CheckAuthenticationPassword(password)) }) { current.copy(error = it) }
}

/** 2.0.1 (owner): Back from the password step to the phone number, e.g. to use another account. */
fun Cloud.backToPhone() = restartSignIn()

/** 2.0.1: "Forgot password?": Telegram mails a code to the account's recovery address. */
fun Cloud.forgotPassword() {
    val current = phaseState.value as? CloudPhase.Password ?: return
    if (!current.hasRecovery) { phaseState.value = current.copy(forgot = PasswordReset(error = NO_RECOVERY)); return }
    act({ it.send(TdApi.RequestAuthenticationPasswordRecovery()); phaseState.update { p -> (p as? CloudPhase.Password)?.copy(forgot = PasswordReset()) ?: p } }) {
        current.copy(error = it)
    }
}

/** 2.0.1: checks the mailed code; the new password is asked for next. */
fun Cloud.recoveryCode(code: String) {
    val current = phaseState.value as? CloudPhase.Password ?: return
    val forgot = current.forgot ?: return
    val typed = code.trim()
    act({
        it.send(TdApi.CheckAuthenticationPasswordRecoveryCode(typed))
        phaseState.update { p -> (p as? CloudPhase.Password)?.copy(forgot = PasswordReset(typed, checked = true)) ?: p }
    }) { current.copy(forgot = forgot.copy(error = it)) }
}

/** 2.0.1: finishes the sign-in with a new password ([password] empty turns two-step verification off). */
fun Cloud.resetPassword(password: String, hint: String) {
    val current = phaseState.value as? CloudPhase.Password ?: return
    val forgot = current.forgot?.takeIf { it.checked } ?: return
    act({ it.send(TdApi.RecoverAuthenticationPassword(forgot.code, password, hint.trim())) }) { current.copy(forgot = forgot.copy(error = it)) }
}

/** 2.0.1: back from "Forgot password?" to the password field. */
fun Cloud.cancelForgot() {
    phaseState.update { p -> (p as? CloudPhase.Password)?.copy(forgot = null, error = "") ?: p }
}

internal val NO_RECOVERY = msg("This account has no recovery email. Telegram's own app can reset the password, or go back and sign in with another number.")

fun Cloud.email(address: String) = act({ it.send(TdApi.SetAuthenticationEmailAddress(address.trim())) }) { CloudPhase.Email(it) }
fun Cloud.emailCode(code: String) {
    val current = phaseState.value as? CloudPhase.EmailCode ?: return
    act({ it.send(TdApi.CheckAuthenticationEmailCode(TdApi.EmailAddressAuthenticationCode(code.trim()))) }) { current.copy(error = it) }
}
fun Cloud.qr() {
    if (restarting) return
    act({ it.send(TdApi.RequestQrCodeAuthentication(LongArray(0))) }) { CloudPhase.Phone(it) }
}

/** Back from the QR code to the phone number (beta28): Telegram's pending QR sign-in is dropped, not just hidden. */
fun Cloud.usePhoneInstead() {
    phaseState.value = CloudPhase.Phone()
    if (telegram?.auth?.value is TdApi.AuthorizationStateWaitOtherDeviceConfirmation) restartSignIn()
}

/**
 * Drops the sign-in in progress and starts a fresh one that asks for a phone number (beta28). Nobody is signed
 * in yet, so TDLib's half-made session is simply destroyed (no network needed); the phone step stays on screen.
 */
private fun Cloud.restartSignIn() {
    if (secrets.plain(CONNECTED) == "1") return
    QeftoLog.i("cloud", "Starting the sign-in again for a phone number")
    restarting = true
    val client = telegram
    authJob?.cancel(); authJob = null
    telegram = null
    val previous = cleanup
    cleanup = scope.launch {
        previous?.join()
        runCatching { client?.send(TdApi.Destroy()) }
        kotlinx.coroutines.withTimeoutOrNull(15_000) { client?.auth?.first { it is TdApi.AuthorizationStateClosed } }
        place.files(context, "tdlib").deleteRecursively()
        place.cache(context, "tdlib").deleteRecursively()
    }
    start()
    phaseState.value = CloudPhase.Phone()
}

// ---------------------------------------------------------------------------------------------
// Channel and keys
// ---------------------------------------------------------------------------------------------
