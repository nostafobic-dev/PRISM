package dev.nostafobic.qefto.cloud

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Small secrets kept on this phone (the Telegram app ID, TDLib's database key, the unlocked cloud master key, the
 * cached folder index), encrypted with an AES key that never leaves Android's Keystore (hardware-backed where the
 * phone has it). Uninstalling QEFTO or clearing its data destroys the key, so these can't be copied to another
 * phone. Stored in QEFTO's private storage only.
 */
internal class DeviceSecrets(context: Context, name: String = "qefto.cloud") {
    // rc32 (N-305): one set per account ([AccountPlace.name]); the Keystore key that seals them is the phone's.
    private val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build())
        return generator.generateKey()
    }

    fun seal(bytes: ByteArray): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        return CloudCrypto.b64(cipher.iv + cipher.doFinal(bytes))
    }

    fun open(sealed: String): ByteArray? = runCatching {
        val all = CloudCrypto.unb64(sealed)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, all, 0, 12))
        cipher.doFinal(all, 12, all.size - 12)
    }.getOrNull()

    fun put(name: String, value: ByteArray?) {
        prefs.edit().apply { if (value == null) remove(name) else putString(name, seal(value)) }.apply()
    }

    fun get(name: String): ByteArray? = prefs.getString(name, null)?.let(::open)
    fun putText(name: String, value: String?) = put(name, value?.toByteArray())
    fun text(name: String): String? = get(name)?.let { String(it) }

    /** Plain (non-secret) settings live next to the sealed ones. */
    fun putPlain(name: String, value: String?) { prefs.edit().apply { if (value == null) remove(name) else putString(name, value) }.apply() }
    fun plain(name: String): String? = prefs.getString(name, null)

    fun clear(vararg names: String) { prefs.edit().apply { names.forEach(::remove) }.apply() }

    companion object { private const val ALIAS = "qefto.cloud.device.v1" }
}
