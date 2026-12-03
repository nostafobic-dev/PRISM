package dev.nostafobic.prism

import com.lambdaworks.crypto.SCrypt
import org.json.JSONArray
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Streaming codec for the public MP4Vault V2 format. */
object VaultCodec {
    private val magic = "MP4V2END".toByteArray(Charsets.US_ASCII)
    private const val trailerSize = 16
    private const val maxMetadata = 256 * 1024
    private const val algorithm = "AES-256-CTR+HMAC-SHA256"
    private val random = SecureRandom()

    data class VaultHeader(
        val id: String, val created: String, val videoBytes: Long, val encryptedBytes: Long,
        val footer: JSONObject
    )

    data class Restored(val name: String, val bytes: Long, val sha256: String, val note: String)

    fun create(carrier: File, payload: File, output: File, passphrase: CharArray, name: String = payload.name,
        note: String = "", progress: (String) -> Unit = {}): VaultHeader {
        require(passphrase.isNotEmpty()) { "Enter a passphrase." }
        require(carrier.isFile && carrier.length() > 0 && payload.isFile) { "Choose a video and a file or folder." }
        require(output.canonicalFile != carrier.canonicalFile && output.canonicalFile != payload.canonicalFile)
        check(!output.exists()) { "The output file already exists." }
        val id = UUID.randomUUID().toString()
        val created = Instant.now().toString()
        progress("Hashing backup contents")
        val metadata = JSONObject().put("app", "MP4Vault").put("version", 2).put("tool_version", "2.3.36")
            .put("backup_id", id).put("created_utc", created).put("original_name", name)
            .put("original_size", payload.length()).put("original_sha256", digest(payload)).put("note", note)
        val metadataBytes = canonical(metadata).toByteArray(Charsets.UTF_8)
        check(metadataBytes.size <= maxMetadata) { "The vault note is too long." }
        val prefix = ByteBuffer.allocate(4 + metadataBytes.size).putInt(metadataBytes.size).put(metadataBytes).array()
        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(16).also(random::nextBytes)
        val encryptedBytes = payload.length() + prefix.size
        val footer = JSONObject().put("app", "MP4Vault").put("tool", "MP4 VAULT").put("version", 2)
            .put("tool_version", "2.3.36").put("backup_id", id).put("created_utc", created)
            .put("cipher", algorithm).put("kdf", "scrypt")
            .put("kdf_params", JSONObject().put("n", 32768).put("r", 8).put("p", 1).put("derived_len", 64))
            .put("salt", b64(salt)).put("iv", b64(iv)).put("ciphertext_len", encryptedBytes)
        progress("Preparing encryption keys")
        val keys = derive(footer, passphrase)
        try {
            val cipher = cipher(Cipher.ENCRYPT_MODE, keys, iv)
            val mac = mac(keys, footer)
            progress("Writing video and encrypted backup")
            try {
                DataOutputStream(output.outputStream().buffered()).use { out ->
                    carrier.inputStream().use { it.copyTo(out) }
                    fun writeEncrypted(bytes: ByteArray?) {
                        if (bytes != null && bytes.isNotEmpty()) { mac.update(bytes); out.write(bytes) }
                    }
                    writeEncrypted(cipher.update(prefix))
                    payload.inputStream().use { input ->
                        val buffer = ByteArray(256 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            writeEncrypted(cipher.update(buffer, 0, count))
                        }
                    }
                    writeEncrypted(cipher.doFinal())
                    footer.put("hmac", b64(mac.doFinal()))
                    val footerBytes = canonical(footer).toByteArray(Charsets.UTF_8)
                    out.write(footerBytes)
                    out.writeLong(footerBytes.size.toLong())
                    out.write(magic)
                }
            } catch (e: Exception) { output.delete(); throw e }
            return VaultHeader(id, created, carrier.length(), encryptedBytes, footer)
        } finally { keys.fill(0) }
    }

    fun inspect(source: File): VaultHeader = FileInputStream(source).use { inspect(it.channel) }

    fun inspect(source: FileChannel): VaultHeader {
        val end = source.size()
        if (end < trailerSize) throw IOException("No MP4Vault V2 footer found.")
        val trailer = ByteBuffer.wrap(readAt(source, end - trailerSize, trailerSize))
        val footerSize = trailer.long
        val signature = ByteArray(8).also(trailer::get)
        if (!signature.contentEquals(magic)) throw IOException("No MP4Vault V2 footer found.")
        require(footerSize in 1..65_536 && footerSize <= end - trailerSize) { "This vault footer is damaged." }
        val start = end - trailerSize - footerSize
        val footer = JSONObject(readAt(source, start, footerSize.toInt()).toString(Charsets.UTF_8))
        require(footer.optString("app") == "MP4Vault" && footer.optInt("version") == 2 &&
            footer.optString("cipher") == algorithm && footer.optString("kdf") == "scrypt") {
            "This vault format isn't supported."
        }
        val encrypted = footer.getLong("ciphertext_len")
        require(encrypted >= 5 && encrypted <= start) { "This vault contains an invalid payload size." }
        return VaultHeader(footer.getString("backup_id"), footer.getString("created_utc"), start - encrypted, encrypted, footer)
    }

    fun restore(source: File, output: File?, passphrase: CharArray, progress: (String) -> Unit = {}): Restored {
        require(passphrase.isNotEmpty()) { "Enter a passphrase." }
        require(output == null || (!output.exists() && source.canonicalFile != output.canonicalFile))
        val header = inspect(source)
        progress("Checking passphrase and vault integrity")
        val keys = derive(header.footer, passphrase)
        try {
            val mac = mac(keys, header.footer)
            region(source, header).use { input ->
                val buffer = ByteArray(256 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    mac.update(buffer, 0, count)
                }
            }
            if (!MessageDigest.isEqual(mac.doFinal(), decode(header.footer.getString("hmac"), 32))) {
                throw IOException("Wrong passphrase or damaged vault.")
            }
            progress(if (output == null) "Verifying backup contents" else "Restoring encrypted contents")
            val cipher = cipher(Cipher.DECRYPT_MODE, keys, decode(header.footer.getString("iv"), 16))
            return try {
                DataInputStream(CipherInputStream(region(source, header), cipher)).use { input ->
                    val length = input.readInt()
                    require(length in 1..maxMetadata && length.toLong() + 4 <= header.encryptedBytes) {
                        "Vault metadata is damaged."
                    }
                    val metadata = JSONObject(ByteArray(length).also(input::readFully).toString(Charsets.UTF_8))
                    val size = metadata.getLong("original_size")
                    val hash = metadata.getString("original_sha256")
                    require(size >= 0 && size == header.encryptedBytes - length - 4) { "Backup size failed verification." }
                    val sha = MessageDigest.getInstance("SHA-256")
                    output?.outputStream().use { out ->
                        val buffer = ByteArray(256 * 1024)
                        var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            sha.update(buffer, 0, count)
                            out?.write(buffer, 0, count)
                        }
                        check(total == size && hex(sha.digest()) == hash) { "Backup contents failed verification." }
                    }
                    Restored(metadata.getString("original_name"), size, hash, metadata.optString("note"))
                }
            } catch (e: Exception) { output?.delete(); throw e }
        } finally { keys.fill(0) }
    }

    private fun derive(footer: JSONObject, passphrase: CharArray): ByteArray {
        val params = footer.getJSONObject("kdf_params")
        val n = params.getInt("n")
        val r = params.getInt("r")
        val p = params.getInt("p")
        require(n in 2..1_048_576 && n and (n - 1) == 0 && r in 1..32 && p in 1..16 &&
            128L * n * r <= 128L * 1024 * 1024 && n.toLong() * r * p <= 4_194_304 &&
            params.optInt("derived_len") == 64) { "The vault uses unsupported key settings." }
        val encoded = Charsets.UTF_8.encode(java.nio.CharBuffer.wrap(passphrase))
        val bytes = ByteArray(encoded.remaining()).also(encoded::get)
        return try { SCrypt.scrypt(bytes, decode(footer.getString("salt"), 16), n, r, p, 64) }
        finally {
            bytes.fill(0)
            if (encoded.hasArray()) encoded.array().fill(0)
        }
    }

    private fun cipher(mode: Int, key: ByteArray, iv: ByteArray) = Cipher.getInstance("AES/CTR/NoPadding").apply {
        init(mode, SecretKeySpec(key, 0, 32, "AES"), IvParameterSpec(iv))
    }

    private fun mac(keys: ByteArray, footer: JSONObject): Mac {
        val public = JSONObject(footer.toString()).apply { remove("hmac") }
        return Mac.getInstance("HmacSHA256").apply {
            init(SecretKeySpec(keys, 32, 32, "HmacSHA256"))
            update(canonical(public).toByteArray(Charsets.UTF_8))
        }
    }

    private fun readAt(channel: FileChannel, offset: Long, count: Int): ByteArray {
        val bytes = ByteBuffer.allocate(count)
        channel.position(offset)
        while (bytes.hasRemaining()) {
            if (channel.read(bytes) <= 0) throw IOException("Unexpected end of vault.")
        }
        return bytes.array()
    }

    private fun region(file: File, header: VaultHeader): InputStream = object : InputStream() {
        private val read = RandomAccessFile(file, "r").apply { seek(header.videoBytes) }
        private var remaining = header.encryptedBytes
        override fun read(): Int {
            if (remaining == 0L) return -1
            val value = read.read()
            if (value == -1) throw IOException("Unexpected end of vault.")
            remaining--
            return value
        }
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (remaining == 0L) return -1
            val size = read.read(buffer, offset, minOf(length.toLong(), remaining).toInt())
            if (size < 0) throw IOException("Unexpected end of vault.")
            remaining -= size
            return size
        }
        override fun close() = read.close()
    }

    private fun digest(file: File): String {
        val sha = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val bytes = ByteArray(256 * 1024)
            while (true) {
                val n = input.read(bytes)
                if (n < 0) break
                sha.update(bytes, 0, n)
            }
        }
        return hex(sha.digest())
    }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it.toInt() and 255) }
    private fun b64(bytes: ByteArray) = Base64.getUrlEncoder().encodeToString(bytes)
    private fun decode(text: String, length: Int) = Base64.getUrlDecoder().decode(text).also { require(it.size == length) }

    private fun canonical(value: Any?): String = when (value) {
        null, JSONObject.NULL -> "null"
        is JSONObject -> value.keys().asSequence().sorted().joinToString(",", "{", "}") { key ->
            quote(key) + ":" + canonical(value.get(key))
        }
        is JSONArray -> (0 until value.length()).joinToString(",", "[", "]") { canonical(value.get(it)) }
        is String -> quote(value)
        else -> value.toString()
    }

    private fun quote(value: String): String = buildString {
        append('"')
        value.forEach { c ->
            append(when (c) {
                '"' -> "\\\""
                '\\' -> "\\\\"
                '\b' -> "\\b"
                '\u000c' -> "\\f"
                '\n' -> "\\n"
                '\r' -> "\\r"
                '\t' -> "\\t"
                else -> if (c.code < 32 || c.code > 126) "\\u%04x".format(c.code) else c.toString()
            })
        }
        append('"')
    }
}
