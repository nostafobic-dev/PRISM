package dev.nostafobic.qefto

import dev.nostafobic.qefto.cloud.CloudCrypto
import dev.nostafobic.qefto.cloud.Keychain
import dev.nostafobic.qefto.cloud.SafeLockTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** beta31: the Safe remembers per keychain whether it opens with a PIN, so nothing re-read from the log can reset it. */
class SafeLockTypesTest {
    private fun keychain(seed: Int) = Keychain(CloudCrypto.Kdf(), ByteArray(60) { (it * seed).toByte() }, ByteArray(60) { seed.toByte() })

    @Test fun eachKeychainKeepsItsOwnType() {
        val old = keychain(3)
        val changed = keychain(5)
        var stored = SafeLockTypes.with(null, SafeLockTypes.id(old), pin = true)
        assertEquals(true, SafeLockTypes.read(stored)[SafeLockTypes.id(old)])
        // A new PIN or password is a new keychain: unknown until it's recorded, and the old one stays as it was.
        assertNull(SafeLockTypes.read(stored)[SafeLockTypes.id(changed)])
        stored = SafeLockTypes.with(stored, SafeLockTypes.id(changed), pin = false)
        assertEquals(false, SafeLockTypes.read(stored)[SafeLockTypes.id(changed)])
        assertEquals(true, SafeLockTypes.read(stored)[SafeLockTypes.id(old)])
        assertNotEquals(SafeLockTypes.id(old), SafeLockTypes.id(changed))
        // The same keychain read again from Telegram has the same id.
        assertEquals(SafeLockTypes.id(old), SafeLockTypes.id(Keychain.read(old.json())))
    }

    @Test fun keepsOnlyTheLastFew() {
        var stored: String? = null
        repeat(12) { stored = SafeLockTypes.with(stored, "id$it", pin = it % 2 == 0) }
        val read = SafeLockTypes.read(stored)
        assertEquals(SafeLockTypes.KEEP, read.size)
        assertTrue("id11" in read)
        assertFalse("id0" in read)
        // Setting one again moves it to the newest place instead of adding it twice.
        stored = SafeLockTypes.with(stored, "id5", pin = true)
        assertEquals(SafeLockTypes.KEEP, SafeLockTypes.read(stored).size)
        assertTrue(stored!!.endsWith("id5=pin"))
    }

    @Test fun whatOpenedTheSafeSaysWhichItIs() {
        assertTrue(SafeLockTypes.looksLikePin("123456".toCharArray()))
        assertFalse(SafeLockTypes.looksLikePin("12345678".toCharArray()))
        assertFalse(SafeLockTypes.looksLikePin("abc123".toCharArray()))
        assertFalse(SafeLockTypes.looksLikePin("correct horse".toCharArray()))
    }

    @Test fun garbageReadsAsNothing() {
        assertTrue(SafeLockTypes.read("").isEmpty())
        assertTrue(SafeLockTypes.read("nonsense;=pin;a=b=c").isEmpty())
    }
}
