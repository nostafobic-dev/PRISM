package dev.nostafobic.qefto.cloud

import dev.nostafobic.qefto.design.msg
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import org.json.JSONObject
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encryption for QEFTO Cloud (decision N-31). Everything is encrypted on the phone before it leaves; Telegram only
 * ever stores ciphertext.
 *
 * - **Keys:** a random 256-bit master key encrypts the cloud's folder log and each file's own random key. The master
 *   key is stored only wrapped: once by a key derived from the user's passphrase (Argon2id) and once by a key derived
 *   from the recovery key (HKDF-SHA256 over 128 random bits). Forgetting both loses the data, by design.
 * - **Files:** AES-256-GCM in 1 MiB segments (the STREAM construction): each segment has its own nonce made of a
 *   random 7-byte prefix, a 4-byte counter and a last-segment flag, so segments can't be reordered, dropped, cut
 *   off or swapped between files, and any segment can be decrypted on its own for seeking.
 * - **Small records** (folder log entries, keychain wraps) are AES-256-GCM with a random 96-bit nonce and a purpose
 *   string as associated data, so a record of one kind can't be passed off as another.
 */
object CloudCrypto {
    const val KEY_BYTES = 32
    const val NONCE_BYTES = 12
    const val TAG_BYTES = 16
    /** Plaintext bytes per segment. */
    const val SEGMENT = 1 shl 20
    const val HEADER_BYTES = 16
    /** "PRSM": every encrypted file starts with it. Kept through the rename to QEFTO (2.0.1 part 6), like the labels below. */
    private val MAGIC = byteArrayOf('P'.code.toByte(), 'R'.code.toByte(), 'S'.code.toByte(), 'M'.code.toByte())
    private const val FORMAT = 1
    private const val SEGMENT_LOG2 = 20

    private val random = SecureRandom()

    fun randomBytes(count: Int) = ByteArray(count).also(random::nextBytes)
    fun randomKey() = randomBytes(KEY_BYTES)

    // ---------------------------------------------------------------------------------------------
    // Key derivation
    // ---------------------------------------------------------------------------------------------

    /** Argon2id settings. The defaults take about a second on a mid-range phone and need 64 MiB of memory. */
    data class Kdf(val memoryKiB: Int = 64 * 1024, val iterations: Int = 3, val parallelism: Int = 1, val salt: ByteArray = randomBytes(16)) {
        fun json(): JSONObject = JSONObject().put("alg", "argon2id").put("m", memoryKiB).put("t", iterations).put("p", parallelism)
            .put("salt", b64(salt))

        override fun equals(other: Any?) = other is Kdf && memoryKiB == other.memoryKiB && iterations == other.iterations &&
            parallelism == other.parallelism && salt.contentEquals(other.salt)
        override fun hashCode() = salt.contentHashCode()

        companion object {
            fun read(json: JSONObject): Kdf {
                require(json.getString("alg") == "argon2id") { "Unknown key derivation." }
                val kdf = Kdf(json.getInt("m"), json.getInt("t"), json.getInt("p"), unb64(json.getString("salt")))
                // Refuse settings an attacker could plant to make unlocking useless or the phone run out of memory.
                require(kdf.memoryKiB in 8 * 1024..1024 * 1024 && kdf.iterations in 1..20 && kdf.parallelism in 1..8 && kdf.salt.size >= 16) {
                    "Unsupported key settings."
                }
                return kdf
            }
        }
    }

    fun deriveKey(passphrase: CharArray, kdf: Kdf): ByteArray {
        val params = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withSalt(kdf.salt).withMemoryAsKB(kdf.memoryKiB).withIterations(kdf.iterations).withParallelism(kdf.parallelism)
            .build()
        val out = ByteArray(KEY_BYTES)
        val bytes = String(passphrase).toByteArray(Charsets.UTF_8)
        try {
            Argon2BytesGenerator().apply { init(params) }.generateBytes(bytes, out)
        } finally { bytes.fill(0) }
        return out
    }

    /** HKDF-SHA256 (RFC 5869) with an empty salt. */
    fun hkdf(input: ByteArray, info: String, length: Int = KEY_BYTES): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(ByteArray(32), "HmacSHA256"))
        val prk = mac.doFinal(input)
        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        val out = ByteArray(length)
        var previous = ByteArray(0)
        var done = 0
        var counter = 1
        while (done < length) {
            mac.update(previous); mac.update(info.toByteArray()); mac.update(counter.toByte())
            previous = mac.doFinal()
            val n = minOf(previous.size, length - done)
            System.arraycopy(previous, 0, out, done, n)
            done += n; counter++
        }
        return out
    }

    // ---------------------------------------------------------------------------------------------
    // Small records
    // ---------------------------------------------------------------------------------------------

    /** nonce ‖ ciphertext ‖ tag. */
    fun seal(key: ByteArray, plaintext: ByteArray, purpose: String): ByteArray {
        val nonce = randomBytes(NONCE_BYTES)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BYTES * 8, nonce))
        cipher.updateAAD(purpose.toByteArray())
        return nonce + cipher.doFinal(plaintext)
    }

    /** Opens [seal]'s output; throws [CloudLockedException] when the key or the purpose is wrong or the data was changed. */
    fun open(key: ByteArray, sealed: ByteArray, purpose: String): ByteArray {
        if (sealed.size < NONCE_BYTES + TAG_BYTES) throw CloudLockedException(msg("Damaged record."))
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BYTES * 8, sealed, 0, NONCE_BYTES))
            cipher.updateAAD(purpose.toByteArray())
            cipher.doFinal(sealed, NONCE_BYTES, sealed.size - NONCE_BYTES)
        } catch (e: GeneralSecurityException) { throw CloudLockedException(msg("Wrong key, or the data was changed.")) }
    }

    // ---------------------------------------------------------------------------------------------
    // Files
    // ---------------------------------------------------------------------------------------------

    /** Size of the encrypted form of [plain] bytes. */
    fun encryptedSize(plain: Long): Long {
        val segments = if (plain == 0L) 1 else (plain + SEGMENT - 1) / SEGMENT
        return HEADER_BYTES + plain + segments * TAG_BYTES
    }

    /** Size of the plaintext inside [encrypted] bytes, or -1 if no valid file has that size. */
    fun plainSize(encrypted: Long): Long {
        val body = encrypted - HEADER_BYTES
        if (body < TAG_BYTES) return -1
        val full = body / (SEGMENT + TAG_BYTES)
        val rest = body % (SEGMENT + TAG_BYTES)
        return when {
            rest == 0L -> full * SEGMENT
            rest >= TAG_BYTES -> full * SEGMENT + rest - TAG_BYTES
            else -> -1
        }
    }

    private fun header(prefix: ByteArray) = MAGIC + byteArrayOf(FORMAT.toByte(), SEGMENT_LOG2.toByte()) + prefix + ByteArray(3)

    private fun nonce(prefix: ByteArray, index: Long, last: Boolean): ByteArray {
        require(index in 0..0xFFFFFFFFL) { "File too large." }
        val n = ByteArray(NONCE_BYTES)
        System.arraycopy(prefix, 0, n, 0, 7)
        n[7] = (index ushr 24).toByte(); n[8] = (index ushr 16).toByte(); n[9] = (index ushr 8).toByte(); n[10] = index.toByte()
        n[11] = if (last) 1 else 0
        return n
    }

    /**
     * Encrypts [input] into [output] with [fileKey]. Returns the number of bytes written. [onPlain] sees each
     * plaintext chunk as it's read (for a running SHA-256 or progress).
     */
    fun encrypt(fileKey: ByteArray, input: InputStream, output: OutputStream, onPlain: (ByteArray, Int) -> Unit = { _, _ -> },
        /** beta96: the file's nonce prefix; an upload carried on after QEFTO was closed passes the one it started with. */
        prefix: ByteArray = randomBytes(7)): Long {
        require(prefix.size == 7) { "A nonce prefix is 7 bytes." }
        val header = header(prefix)
        output.write(header)
        var written = HEADER_BYTES.toLong()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val key = SecretKeySpec(fileKey, "AES")
        // Read one segment ahead so the last segment can be flagged.
        var current = ByteArray(SEGMENT)
        var currentSize = readFully(input, current)
        var next = ByteArray(SEGMENT)
        var index = 0L
        while (true) {
            val nextSize = if (currentSize == SEGMENT) readFully(input, next) else 0
            val last = nextSize == 0
            onPlain(current, currentSize)
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BYTES * 8, nonce(prefix, index, last)))
            cipher.updateAAD(header)
            val sealed = cipher.doFinal(current, 0, currentSize)
            output.write(sealed)
            written += sealed.size
            if (last) break
            val swap = current; current = next; next = swap
            currentSize = nextSize
            index++
        }
        return written
    }

    /**
     * Decrypts a whole file. Throws [CloudLockedException] for a wrong key or changed, reordered or truncated data.
     * Returns the plaintext length.
     */
    fun decrypt(fileKey: ByteArray, input: InputStream, output: OutputStream): Long {
        val header = ByteArray(HEADER_BYTES)
        if (readFully(input, header) != HEADER_BYTES || !header.copyOfRange(0, 4).contentEquals(MAGIC)) throw CloudLockedException(msg("Not a Qefto Cloud file."))
        if (header[4].toInt() != FORMAT || header[5].toInt() != SEGMENT_LOG2) throw CloudLockedException(msg("Unsupported file format."))
        val prefix = header.copyOfRange(6, 13)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val key = SecretKeySpec(fileKey, "AES")
        var current = ByteArray(SEGMENT + TAG_BYTES)
        var currentSize = readFully(input, current)
        var next = ByteArray(SEGMENT + TAG_BYTES)
        var index = 0L
        var total = 0L
        while (true) {
            if (currentSize < TAG_BYTES) throw CloudLockedException(msg("The file was cut short."))
            val nextSize = if (currentSize == SEGMENT + TAG_BYTES) readFully(input, next) else 0
            val last = nextSize == 0
            val plain = try {
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BYTES * 8, nonce(prefix, index, last)))
                cipher.updateAAD(header)
                cipher.doFinal(current, 0, currentSize)
            } catch (e: GeneralSecurityException) { throw CloudLockedException(msg("Wrong key, or the file was changed or cut short.")) }
            output.write(plain)
            total += plain.size
            if (last) break
            val swap = current; current = next; next = swap
            currentSize = nextSize
            index++
        }
        return total
    }

    /**
     * Decrypts segment [index] of an encrypted file whose [header] (first 16 bytes) is known, for seeking inside
     * large files. [sealed] is that segment's ciphertext and tag; [last] says whether it is the final segment.
     */
    fun decryptSegment(fileKey: ByteArray, header: ByteArray, index: Long, last: Boolean, sealed: ByteArray): ByteArray = try {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(fileKey, "AES"), GCMParameterSpec(TAG_BYTES * 8, nonce(header.copyOfRange(6, 13), index, last)))
        cipher.updateAAD(header)
        cipher.doFinal(sealed)
    } catch (e: GeneralSecurityException) { throw CloudLockedException(msg("Wrong key, or the file was changed.")) }

    private fun readFully(input: InputStream, buffer: ByteArray): Int {
        var n = 0
        while (n < buffer.size) {
            val r = try { input.read(buffer, n, buffer.size - n) } catch (e: EOFException) { -1 }
            if (r < 0) break
            n += r
        }
        return n
    }

    fun sha256() = MessageDigest.getInstance("SHA-256")

    fun b64(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    fun unb64(text: String): ByteArray = Base64.getUrlDecoder().decode(text)
}

/** The data can't be opened with the key given: wrong passphrase, wrong file key, or tampered data. */
class CloudLockedException(message: String) : Exception(message)

/**
 * The recovery key: 128 random bits plus a 32-bit checksum, written as 32 characters of Crockford base32 in eight
 * groups (`K7QM-3FDA-…`). Typos are caught by the checksum; I/L read as 1 and O as 0.
 */
object RecoveryKey {
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    /** A new recovery key's secret bytes (16). */
    fun generate(): ByteArray = CloudCrypto.randomBytes(16)

    fun format(secret: ByteArray): String {
        require(secret.size == 16)
        val check = CloudCrypto.sha256().digest(secret).copyOf(4)
        val all = secret + check
        val sb = StringBuilder()
        var buffer = 0
        var bits = 0
        for (b in all) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF); bits += 8
            while (bits >= 5) { bits -= 5; sb.append(ALPHABET[(buffer shr bits) and 31]) }
        }
        return sb.chunked(4).joinToString("-")
    }

    /** The secret inside a typed recovery key, or null when it's mistyped. */
    fun parse(text: String): ByteArray? {
        val clean = text.uppercase().filter { !it.isWhitespace() && it != '-' }
            .map { when (it) { 'I', 'L' -> '1'; 'O' -> '0'; else -> it } }
        if (clean.size != 32) return null
        val out = ByteArray(20)
        var buffer = 0L
        var bits = 0
        var i = 0
        for (c in clean) {
            val v = ALPHABET.indexOf(c)
            if (v < 0) return null
            buffer = (buffer shl 5) or v.toLong(); bits += 5
            if (bits >= 8) { bits -= 8; out[i++] = (buffer shr bits).toByte() }
        }
        val secret = out.copyOf(16)
        return secret.takeIf { CloudCrypto.sha256().digest(it).copyOf(4).contentEquals(out.copyOfRange(16, 20)) }
    }

    /** The label keeps the app's old name (2.0.1 part 6): existing recovery keys use it. */
    fun kek(secret: ByteArray) = CloudCrypto.hkdf(secret, "prism-cloud-recovery-v1")
}

/**
 * The cloud's wrapped master key, stored in the cloud itself (pinned in the QEFTO Cloud channel) so any phone
 * that signs in can unlock it with the passphrase or the recovery key. On its own it reveals nothing.
 */
data class Keychain(val kdf: CloudCrypto.Kdf, val byPassphrase: ByteArray, val byRecovery: ByteArray, val purpose: String = PURPOSE) {
    fun unlock(passphrase: CharArray): ByteArray {
        val kek = CloudCrypto.deriveKey(passphrase, kdf)
        try { return CloudCrypto.open(kek, byPassphrase, purpose) } finally { kek.fill(0) }
    }

    fun unlockWithRecovery(secret: ByteArray): ByteArray = CloudCrypto.open(RecoveryKey.kek(secret), byRecovery, purpose)

    /** The same master key under a new passphrase (the recovery wrap is kept). */
    fun withPassphrase(masterKey: ByteArray, passphrase: CharArray, newKdf: CloudCrypto.Kdf = CloudCrypto.Kdf(kdf.memoryKiB, kdf.iterations, kdf.parallelism)): Keychain {
        val kek = CloudCrypto.deriveKey(passphrase, newKdf)
        try { return copy(kdf = newKdf, byPassphrase = CloudCrypto.seal(kek, masterKey, purpose)) } finally { kek.fill(0) }
    }

    fun json(): String = JSONObject().put("v", 1).put("purpose", purpose).put("kdf", kdf.json())
        .put("pass", CloudCrypto.b64(byPassphrase)).put("recovery", CloudCrypto.b64(byRecovery)).toString()

    override fun equals(other: Any?) = other is Keychain && kdf == other.kdf && byPassphrase.contentEquals(other.byPassphrase) &&
        byRecovery.contentEquals(other.byRecovery) && purpose == other.purpose
    override fun hashCode() = byPassphrase.contentHashCode()

    /** A new keychain and the secrets it protects. The caller shows [recovery] once and keeps [masterKey] in memory. */
    class Created(val keychain: Keychain, val masterKey: ByteArray, val recovery: ByteArray)

    companion object {
        // 2.0.1 part 6: these labels keep the app's old name on purpose. Every cloud already made uses them; renamed,
        // no existing passphrase or recovery key would open it.
        const val PURPOSE = "prism-cloud-master-v1"
        const val SAFE_PURPOSE = "prism-safe-master-v1"

        fun create(passphrase: CharArray, kdf: CloudCrypto.Kdf = CloudCrypto.Kdf(), purpose: String = PURPOSE,
            recovery: ByteArray = RecoveryKey.generate()): Created {
            val master = CloudCrypto.randomKey()
            val kek = CloudCrypto.deriveKey(passphrase, kdf)
            try {
                val keychain = Keychain(kdf, CloudCrypto.seal(kek, master, purpose), CloudCrypto.seal(RecoveryKey.kek(recovery), master, purpose), purpose)
                return Created(keychain, master, recovery)
            } finally { kek.fill(0) }
        }

        fun read(json: String): Keychain {
            val o = JSONObject(json)
            require(o.getInt("v") == 1) { msg("This cloud was made by a newer Qefto. Update Qefto to open it.") }
            val purpose = o.optString("purpose", PURPOSE)
            require(purpose == PURPOSE || purpose == SAFE_PURPOSE) { "Unknown keychain." }
            return Keychain(CloudCrypto.Kdf.read(o.getJSONObject("kdf")), CloudCrypto.unb64(o.getString("pass")),
                CloudCrypto.unb64(o.getString("recovery")), purpose)
        }
    }
}
