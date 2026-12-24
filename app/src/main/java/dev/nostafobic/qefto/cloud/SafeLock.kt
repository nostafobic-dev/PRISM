package dev.nostafobic.qefto.cloud

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.core.content.ContextCompat
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.tr
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Fingerprint unlock for the Safe (decision N-33). The Safe's key is kept on this phone a second time, encrypted
 * with a Keystore key that Android only lets QEFTO use right after a strong biometric check (fingerprint or face
 * of class 3). Enrolling a new fingerprint destroys that key, so someone who adds their own finger can't get in;
 * the passphrase still works.
 */
internal object SafeLock {
    private const val ALIAS = "qefto.safe.biometric.v1"

    /** rc32 (N-305): each account's Safe has its own fingerprint key; the first account's is the one it always had. */
    private fun alias(place: AccountPlace) = place.name(ALIAS)

    /** Whether a strong fingerprint or face is set up. Never throws: if Android refuses to say, it's "no". */
    fun available(context: Context): Boolean = runCatching {
        context.getSystemService(BiometricManager::class.java)?.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    }.getOrDefault(false)

    /** Whether this phone has a screen lock (a PIN, pattern or password) to ask for. Never throws: no answer is "no". */
    fun screenLock(context: Context): Boolean = runCatching {
        context.getSystemService(android.app.KeyguardManager::class.java)?.isDeviceSecure == true
    }.getOrDefault(false)

    /** What to show when Android won't run a check at all (beta12: a missing permission closed QEFTO here). */
    private val REFUSED = msg("This phone wouldn't ask for your fingerprint or screen lock. Use your PIN or password.")

    private fun key(alias: String, create: Boolean): SecretKey? {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        if (!create) return null
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
            .setInvalidatedByBiometricEnrollment(true)
            .build())
        return generator.generateKey()
    }

    fun forget(place: AccountPlace) { runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(alias(place)) } }

    /** Asks for a fingerprint, then encrypts [secret] with the biometric key. Returns iv ‖ ciphertext. */
    fun seal(context: Context, place: AccountPlace, secret: ByteArray, done: (ByteArray?, String?) -> Unit) {
        val cipher = try {
            forget(place)
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key(alias(place), create = true)) }
        } catch (e: Exception) { done(null, msg("This phone can't keep a fingerprint key ({}).", e.javaClass.simpleName)); return }
        prompt(context, tr("Turn on fingerprint unlock"), tr("Confirm it's you to unlock the Safe with your fingerprint"), cipher) { ok, error ->
            if (!ok) done(null, error) else done(runCatching { cipher.iv + cipher.doFinal(secret) }.getOrNull(), null)
        }
    }

    /** Asks for a fingerprint and decrypts what [seal] produced. */
    fun open(context: Context, place: AccountPlace, sealed: ByteArray, done: (ByteArray?, String?) -> Unit) {
        val cipher = try {
            val key = key(alias(place), create = false) ?: run { done(null, msg("Fingerprint unlock was turned off. Use your passphrase.")); return }
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, sealed, 0, 12)) }
        } catch (e: KeyPermanentlyInvalidatedException) {
            forget(place); done(null, msg("A fingerprint was added or removed on this phone, so fingerprint unlock was reset. Use your passphrase, then turn it on again.")); return
        } catch (e: Exception) { done(null, msg("Fingerprint unlock isn't available right now. Use your passphrase.")); return }
        prompt(context, tr("Unlock Safe"), tr("Use your fingerprint"), cipher) { ok, error ->
            if (!ok) done(null, error) else done(runCatching { cipher.doFinal(sealed, 12, sealed.size - 12) }.getOrNull(), null)
        }
    }

    /**
     * "Is it you?" with the fingerprint, face or the phone's screen lock (N-40): the app lock, and deleting a Safe whose
     * code is lost. A phone without a screen lock has nothing to ask, so it simply opens.
     *
     * Not for opening the Safe: that's [openSafe], which never opens by itself.
     */
    fun confirm(context: Context, title: String = tr("Open the Safe"), done: (Boolean, String?) -> Unit) {
        if (!screenLock(context)) { done(true, null); return }
        ask(context, title, tr("Confirm it's you"), BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL, done = done)
    }

    /**
     * Opens the Safe with what the person turned on in its settings: [finger], a strong fingerprint or face (beta21), and
     * [screenLock], the phone's PIN, pattern or password (2.1.1, N-401; off until turned on). Where this phone has neither
     * to ask for, the answer is no: the Safe's own PIN or password is the other way in, and [other] names it on the
     * prompt's button (which answers false with no message; Android puts its own button there when the screen lock counts).
     */
    fun openSafe(context: Context, finger: Boolean, screenLock: Boolean, other: String, done: (Boolean, String?) -> Unit) {
        val ways = waysIn(context, finger, screenLock)
        if (ways == 0) { done(false, null); return }
        val byLock = ways and BiometricManager.Authenticators.DEVICE_CREDENTIAL != 0
        val how = when { !byLock -> tr("Use your fingerprint"); ways != BiometricManager.Authenticators.DEVICE_CREDENTIAL -> tr("Use your fingerprint or the phone's screen lock"); else -> tr("Use the phone's screen lock") }
        ask(context, tr("Open the Safe"), how, ways, other.takeIf { !byLock }, quick = true, done)
    }

    /** What Android may accept for the Safe: of what's turned on, what this phone has. 0 is nothing, never "anything". */
    internal fun waysIn(context: Context, finger: Boolean, screenLock: Boolean): Int =
        (if (finger && available(context)) BiometricManager.Authenticators.BIOMETRIC_STRONG else 0) or
            (if (screenLock && screenLock(context)) BiometricManager.Authenticators.DEVICE_CREDENTIAL else 0)

    /**
     * Android's prompt for any of [ways]. [other] is the button beside it, which Android allows only without the screen
     * lock; with [quick] a face that matches needs no extra tap.
     */
    private fun ask(context: Context, title: String, subtitle: String, ways: Int, other: String? = null, quick: Boolean = false, done: (Boolean, String?) -> Unit) {
        val executor = context.mainExecutor
        try {
            BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(ways)
                .setConfirmationRequired(!quick)
                .apply { if (other != null) setNegativeButton(other, executor) { _, _ -> done(false, null) } }
                .build()
                .authenticate(CancellationSignal(), executor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = done(true, null)
                    override fun onAuthenticationError(code: Int, message: CharSequence) {
                        val cancelled = code == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED || code == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                        done(false, if (cancelled) null else message.toString())
                    }
                })
        } catch (e: Exception) { done(false, REFUSED) }
    }

    private fun prompt(context: Context, title: String, subtitle: String, cipher: Cipher, done: (Boolean, String?) -> Unit) {
        val executor = ContextCompat.getMainExecutor(context)
        try {
            val prompt = BiometricPrompt.Builder(context)
                .setTitle(title).setSubtitle(subtitle)
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                .setNegativeButton(tr("Use passphrase"), executor) { _, _ -> done(false, null) }
                .setConfirmationRequired(false)
                .build()
            prompt.authenticate(BiometricPrompt.CryptoObject(cipher), CancellationSignal(), executor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = done(true, null)
                override fun onAuthenticationError(code: Int, message: CharSequence) {
                    val cancelled = code == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED || code == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                    done(false, if (cancelled) null else message.toString())
                }
            })
        } catch (e: Exception) { done(false, REFUSED) }
    }
}
