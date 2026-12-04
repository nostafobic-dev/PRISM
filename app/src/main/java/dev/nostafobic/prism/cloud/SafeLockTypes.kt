package dev.nostafobic.prism.cloud

/**
 * How each Safe keychain this phone has known opens: a 6-digit PIN or a password (beta31). Kept on this phone only,
 * as "id=pin;id=password" for the last [KEEP] keychains, where the id is a hash of the keychain's wrapped key, so a
 * new PIN or password (a new keychain) or a Safe set up on another phone starts out unknown instead of wrong.
 *
 * It replaces one "safeType" value that was wiped whenever PRISM re-read an old "Safe deleted" entry (after signing
 * in again, for one) even though the Safe had been set up again since, which made the Safe ask for a password.
 */
internal object SafeLockTypes {
    const val KEEP = 8

    /** A short id for [keys]: the first 8 bytes of the SHA-256 of its passphrase-wrapped key, in hex. */
    fun id(keys: Keychain): String = CloudCrypto.sha256().digest(keys.byPassphrase).take(8).joinToString("") { "%02x".format(it) }

    fun read(stored: String?): Map<String, Boolean> = stored.orEmpty().split(';').mapNotNull { pair ->
        val (id, type) = pair.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
        if (id.isBlank()) null else id to (type == "pin")
    }.toMap()

    /** [stored] with [id] set to [pin], newest last, at most [KEEP] entries. */
    fun with(stored: String?, id: String, pin: Boolean): String {
        val kept = read(stored).filterKeys { it != id }.entries.toList().takeLast(KEEP - 1).map { it.key to it.value }
        return (kept + (id to pin)).joinToString(";") { (key, isPin) -> "$key=" + if (isPin) "pin" else "password" }
    }

    /** Whether a secret that just opened the Safe was a PIN: PINs are 6 digits, passwords at least 8 characters. */
    fun looksLikePin(secret: CharArray) = secret.size == 6 && secret.all(Char::isDigit)
}
