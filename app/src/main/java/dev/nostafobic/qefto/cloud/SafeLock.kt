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
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.spec.MGF1ParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource

/**
 * Fingerprint unlock for the Safe (decision N-33). The Safe's key is kept on this phone a second time, encrypted
 * with a Keystore key that Android only lets QEFTO use right after a strong biometric check (fingerprint or face
 * of class 3). Enrolling a new fingerprint destroys that key, so someone who adds their own finger can't get in;
 * the passphrase still works. That's [seal] and [open], for "Ask for both"; the everyday way in is [keep] and [openKept].
 */
internal object SafeLock {
    private const val ALIAS = "qefto.safe.biometric.v1"
    private const val KEPT_ALIAS = "qefto.safe.kept.v1"

    /** rc32 (N-305): each account's Safe has its own fingerprint key; the first account's is the one it always had. */
    private fun alias(place: AccountPlace) = place.name(ALIAS)
    private fun keptAlias(place: AccountPlace) = place.name(KEPT_ALIAS)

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

    private fun delete(alias: String) { runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(alias) } }
    /** Forgets every key of this account's Safe. */
    fun forget(place: AccountPlace) { forgetBoth(place); forgetKept(place) }
    /** Forgets the key of "Ask for both" ([seal]). */
    fun forgetBoth(place: AccountPlace) = delete(alias(place))
    /** Forgets the key of [keep]. */
    fun forgetKept(place: AccountPlace) = delete(keptAlias(place))

    /** Asks for a fingerprint, then encrypts [secret] with the biometric key. Returns iv ‖ ciphertext. */
    fun seal(context: Context, place: AccountPlace, secret: ByteArray, done: (ByteArray?, String?) -> Unit) {
        val cipher = try {
            forgetBoth(place)
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key(alias(place), create = true)) }
        } catch (e: Exception) { done(null, msg("This phone can't keep a fingerprint key ({}).", e.javaClass.simpleName)); return }
        prompt(context, tr("Turn on fingerprint unlock"), tr("Confirm it's you to unlock the Safe with your fingerprint"), cipher) { opened, error ->
            done(opened?.let { runCatching { it.iv + it.doFinal(secret) }.getOrNull() }, error)
        }
    }

    /** Asks for a fingerprint and decrypts what [seal] produced. */
    fun open(context: Context, place: AccountPlace, sealed: ByteArray, done: (ByteArray?, String?) -> Unit) {
        val cipher = try {
            val key = key(alias(place), create = false) ?: run { done(null, msg("Fingerprint unlock was turned off. Use your passphrase.")); return }
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, sealed, 0, 12)) }
        } catch (e: KeyPermanentlyInvalidatedException) {
            forgetBoth(place); done(null, msg("A fingerprint was added or removed on this phone, so fingerprint unlock was reset. Use your passphrase, then turn it on again.")); return
        } catch (e: Exception) { done(null, NOT_NOW); return }
        prompt(context, tr("Unlock Safe"), tr("Use your fingerprint"), cipher) { opened, error ->
            done(opened?.let { runCatching { it.doFinal(sealed, 12, sealed.size - 12) }.getOrNull() }, error)
        }
    }

    // ---- The key this phone keeps, so the Safe opens with a fingerprint or the phone's screen lock (N-40, N-401) --------

    /** What a key sealed by [keep] starts with; one from before 2.2.0 doesn't. The ways it was made for come next. */
    private const val KEPT = "kept1:"
    fun isKept(sealed: String) = sealed.startsWith(KEPT)
    /** Whether [keep] sealed it for just these [ways]. */
    fun madeFor(sealed: String, ways: Int) = sealed.startsWith("$KEPT$ways:")

    private const val OAEP = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding"
    /** Spelled out, since Android's Keystore and its other code don't take the same mask unless told. */
    private val oaep get() = OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT)

    /**
     * Seals the Safe's key [secret] for this phone. 2.2.0 (N-413): to a pair of keys of its own, whose private half Android's
     * Keystore uses only right after one of [ways] ([waysIn]), once each time. So it's Android that opens it, not QEFTO's word
     * that somebody was asked; sealing needs only the public half, and asks for nothing. With a fingerprint alone, a new one
     * added to the phone ends the pair. A pair is made each time (a second or two on some phones: not on the main thread).
     */
    fun keep(place: AccountPlace, ways: Int, secret: ByteArray): String {
        val strong = ways and BiometricManager.Authenticators.BIOMETRIC_STRONG == BiometricManager.Authenticators.BIOMETRIC_STRONG
        val lock = ways and BiometricManager.Authenticators.DEVICE_CREDENTIAL != 0
        require(strong || lock)
        forgetKept(place)
        val pair = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore").run {
            initialize(KeyGenParameterSpec.Builder(keptAlias(place), KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(2048).setDigests(KeyProperties.DIGEST_SHA256).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
                .setUserAuthenticationRequired(true)
                .setUserAuthenticationParameters(0, (if (strong) KeyProperties.AUTH_BIOMETRIC_STRONG else 0) or (if (lock) KeyProperties.AUTH_DEVICE_CREDENTIAL else 0))
                .setInvalidatedByBiometricEnrollment(true)
                .build())
            generateKeyPair()
        }
        // The public half as a plain key: nothing of the Keystore's rules is on it.
        val public = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(pair.public.encoded))
        val sealed = Cipher.getInstance(OAEP).run { init(Cipher.ENCRYPT_MODE, public, oaep); doFinal(secret) }
        return KEPT + ways + ":" + CloudCrypto.b64(sealed)
    }

    /**
     * Opens what [keep] sealed, with what the person turned on in the Safe's settings: [finger], a strong fingerprint or face
     * (beta21), and [screenLock], the phone's PIN, pattern or password (2.1.1, N-401; off until turned on). Where this phone
     * has neither to ask for, nothing opens: the Safe's own PIN or password is the other way in, and [other] names it on the
     * prompt's button (Android puts its own there when the screen lock counts). [done] gets the key, or null with what to say;
     * [lost] first, when Android has ended the pair and the sealed key is of no use any more.
     */
    fun openKept(context: Context, place: AccountPlace, sealed: String, finger: Boolean, screenLock: Boolean, other: String, lost: () -> Unit, done: (ByteArray?, String?) -> Unit) {
        val (made, body) = sealed.removePrefix(KEPT).split(':', limit = 2).let { (it[0].toIntOrNull() ?: 0) to it.getOrElse(1) { "" } }
        val ways = waysIn(context, finger, screenLock) and made
        if (ways == 0) { done(null, null); return }
        val cipher = try {
            val key = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.getKey(keptAlias(place), null)
            if (key == null) { lost(); done(null, CHANGED); return }
            Cipher.getInstance(OAEP).apply { init(Cipher.DECRYPT_MODE, key, oaep) }
        } catch (e: KeyPermanentlyInvalidatedException) {
            lost(); done(null, CHANGED); return
        } catch (e: Exception) { done(null, NOT_NOW); return }
        val byLock = ways and BiometricManager.Authenticators.DEVICE_CREDENTIAL != 0
        val how = when { !byLock -> tr("Use your fingerprint"); ways != BiometricManager.Authenticators.DEVICE_CREDENTIAL -> tr("Use your fingerprint or the phone's screen lock"); else -> tr("Use the phone's screen lock") }
        prompt(context, tr("Open the Safe"), how, cipher, ways, other) { opened, error ->
            val key = opened?.let { runCatching { it.doFinal(CloudCrypto.unb64(body)) }.getOrNull() }
            done(key, if (opened != null && key == null) NOT_NOW else error)
        }
    }
    private val CHANGED = msg("The fingerprints or the screen lock on this phone changed. Enter the Safe's passphrase once, and they open it again.")
    private val NOT_NOW = msg("Fingerprint unlock isn't available right now. Use your passphrase.")

    /**
     * "Is it you?" with the fingerprint, face or the phone's screen lock (N-40): the app lock, and deleting a Safe whose
     * code is lost. A phone without a screen lock has nothing to ask, so it simply opens.
     *
     * Not for opening the Safe: that's [openKept], which never opens by itself and has Android open its key. Here there is
     * nothing to open: it's a screen in the way, or a last question, and no file or key hangs on the answer.
     */
    fun confirm(context: Context, title: String = tr("Open the Safe"), done: (Boolean, String?) -> Unit) {
        if (!screenLock(context)) { done(true, null); return }
        ask(context, title, tr("Confirm it's you"), BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL, done)
    }

    /** What Android may accept for the Safe: of what's turned on, what this phone has. 0 is nothing, never "anything". */
    internal fun waysIn(context: Context, finger: Boolean, screenLock: Boolean): Int =
        (if (finger && available(context)) BiometricManager.Authenticators.BIOMETRIC_STRONG else 0) or
            (if (screenLock && screenLock(context)) BiometricManager.Authenticators.DEVICE_CREDENTIAL else 0)

    /** Android's prompt for any of [ways], for a yes or a no. */
    private fun ask(context: Context, title: String, subtitle: String, ways: Int, done: (Boolean, String?) -> Unit) {
        val executor = context.mainExecutor
        try {
            BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(ways)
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

    /**
     * Android's prompt for any of [ways], which also lets [cipher]'s key be used, once: [done] gets the cipher back from Android,
     * or null with what to say. [other] is the button beside it, which Android allows only without the screen lock.
     */
    private fun prompt(context: Context, title: String, subtitle: String, cipher: Cipher, ways: Int = BiometricManager.Authenticators.BIOMETRIC_STRONG,
        other: String = tr("Use passphrase"), done: (Cipher?, String?) -> Unit) {
        val executor = ContextCompat.getMainExecutor(context)
        try {
            val prompt = BiometricPrompt.Builder(context)
                .setTitle(title).setSubtitle(subtitle)
                .setAllowedAuthenticators(ways)
                .apply { if (ways and BiometricManager.Authenticators.DEVICE_CREDENTIAL == 0) setNegativeButton(other, executor) { _, _ -> done(null, null) } }
                .setConfirmationRequired(false)
                .build()
            prompt.authenticate(BiometricPrompt.CryptoObject(cipher), CancellationSignal(), executor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = done(result.cryptoObject?.cipher, null)
                override fun onAuthenticationError(code: Int, message: CharSequence) {
                    val cancelled = code == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED || code == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                    done(null, if (cancelled) null else message.toString())
                }
            })
        } catch (e: Exception) { done(null, REFUSED) }
    }
}
