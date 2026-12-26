package dev.nostafobic.qefto

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.os.Looper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.test.core.app.ApplicationProvider
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudAccounts
import dev.nostafobic.qefto.cloud.CloudCrypto
import dev.nostafobic.qefto.cloud.SafeLock
import dev.nostafobic.qefto.cloud.SafePhase
import dev.nostafobic.qefto.cloud.close
import dev.nostafobic.qefto.cloud.forgetSafe
import dev.nostafobic.qefto.cloud.openForTest
import dev.nostafobic.qefto.cloud.openRememberedSafe
import dev.nostafobic.qefto.cloud.safeFingerprint
import dev.nostafobic.qefto.cloud.safeRemembered
import dev.nostafobic.qefto.cloud.sealOldSafeKey
import dev.nostafobic.qefto.cloud.setSafeFingerprint
import dev.nostafobic.qefto.cloud.setSafeScreenLock
import dev.nostafobic.qefto.cloud.setStrict
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowBiometricManager
import java.io.InputStream
import java.io.OutputStream
import java.security.Key
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyPairGeneratorSpi
import java.security.KeyStoreSpi
import java.security.Provider
import java.security.ProviderException
import java.security.SecureRandom
import java.security.Security
import java.security.cert.Certificate
import java.security.spec.AlgorithmParameterSpec
import java.util.Collections
import java.util.Date
import java.util.Enumeration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import javax.crypto.KeyGeneratorSpi
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/** Android's prompt: what it was asked, and a test's answer to it. Only the real one hands back the cipher it was given. */
@Implements(BiometricPrompt::class)
class Prompts220 {
    @RealObject lateinit var real: BiometricPrompt
    @Implementation fun authenticate(crypto: BiometricPrompt.CryptoObject, cancel: CancellationSignal, executor: Executor, callback: BiometricPrompt.AuthenticationCallback) { asked += Asked(real.allowedAuthenticators, crypto, callback) }
    @Implementation fun authenticate(cancel: CancellationSignal, executor: Executor, callback: BiometricPrompt.AuthenticationCallback) { asked += Asked(real.allowedAuthenticators, null, callback) }

    class Asked(val ways: Int, val crypto: BiometricPrompt.CryptoObject?, private val callback: BiometricPrompt.AuthenticationCallback) {
        fun yes(with: BiometricPrompt.CryptoObject? = crypto) = callback.onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult::class.java
            .getDeclaredConstructor(BiometricPrompt.CryptoObject::class.java, Int::class.javaPrimitiveType).apply { isAccessible = true }.newInstance(with, BiometricPrompt.AUTHENTICATION_RESULT_TYPE_BIOMETRIC))
        fun no(code: Int, words: String) = callback.onAuthenticationError(code, words)
    }
    companion object { val asked = ArrayList<Asked>() }
}

/** Android's Keystore, which isn't there on a computer: keys by name, in memory, and the rules each one was made with. */
class PhoneKeys220 : Provider("AndroidKeyStore", 1.0, "test") {
    init {
        put("KeyStore.AndroidKeyStore", Store::class.java.name)
        put("KeyGenerator.AES", Maker::class.java.name)
        put("KeyPairGenerator.RSA", PairMaker::class.java.name)
    }
    class Store : KeyStoreSpi() {
        override fun engineGetKey(alias: String, password: CharArray?): Key? = keys[alias]
        override fun engineLoad(stream: InputStream?, password: CharArray?) = Unit
        override fun engineContainsAlias(alias: String) = keys.containsKey(alias)
        override fun engineAliases(): Enumeration<String> = Collections.enumeration(keys.keys)
        override fun engineSize() = keys.size
        override fun engineIsKeyEntry(alias: String) = keys.containsKey(alias)
        override fun engineIsCertificateEntry(alias: String) = false
        override fun engineGetCertificateChain(alias: String): Array<Certificate>? = null
        override fun engineGetCertificate(alias: String): Certificate? = null
        override fun engineGetCertificateAlias(cert: Certificate?): String? = null
        override fun engineGetCreationDate(alias: String): Date = Date(0)
        override fun engineSetKeyEntry(alias: String, key: Key?, password: CharArray?, chain: Array<out Certificate>?) = Unit
        override fun engineSetKeyEntry(alias: String, key: ByteArray?, chain: Array<out Certificate>?) = Unit
        override fun engineSetCertificateEntry(alias: String, cert: Certificate?) = Unit
        override fun engineDeleteEntry(alias: String) { keys.remove(alias); rules.remove(alias) }
        override fun engineStore(stream: OutputStream?, password: CharArray?) = Unit
    }
    class Maker : KeyGeneratorSpi() {
        private lateinit var spec: KeyGenParameterSpec
        override fun engineInit(random: SecureRandom?) = Unit
        override fun engineInit(params: AlgorithmParameterSpec?, random: SecureRandom?) { spec = params as KeyGenParameterSpec }
        override fun engineInit(size: Int, random: SecureRandom?) = Unit
        override fun engineGenerateKey(): SecretKey = SecretKeySpec(CloudCrypto.randomKey(), "AES").also { keys[spec.keystoreAlias] = it; rules[spec.keystoreAlias] = spec }
    }
    class PairMaker : KeyPairGeneratorSpi() {
        private lateinit var spec: KeyGenParameterSpec
        override fun initialize(size: Int, random: SecureRandom?) = Unit
        override fun initialize(params: AlgorithmParameterSpec?, random: SecureRandom?) { spec = params as KeyGenParameterSpec }
        override fun generateKeyPair(): KeyPair {
            wait?.await()
            if (broken) throw ProviderException("Keystore operation failed")
            val other = Security.getProviders("KeyPairGenerator.RSA").first { it.name != "AndroidKeyStore" }
            return KeyPairGenerator.getInstance("RSA", other).apply { initialize(2048) }.generateKeyPair().also { keys[spec.keystoreAlias] = it.private; rules[spec.keystoreAlias] = spec }
        }
    }
    companion object {
        val keys = java.util.concurrent.ConcurrentHashMap<String, Key>()
        val rules = java.util.concurrent.ConcurrentHashMap<String, KeyGenParameterSpec>()
        @Volatile var broken = false
        @Volatile var wait: CountDownLatch? = null
    }
}

/**
 * 2.2.0 (N-413): the key of the Safe that this phone keeps is opened by Android, right after a fingerprint or the phone's
 * screen lock, and by nothing else. Before, QEFTO could open it itself and only asked first.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [Prompts220::class])
class SafeKey220Test {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val cloud get() = Cloud.of(context, CloudAccounts.FIRST)
    private val secret = ByteArray(32) { (it * 7 + 3).toByte() }
    private val alias = "qefto.safe.kept.v1"

    private fun phone(finger: Boolean = true, lock: Boolean = true) {
        shadowOf(context.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(lock)
        Shadow.extract<ShadowBiometricManager>(context.getSystemService(BiometricManager::class.java)).setCanAuthenticate(finger)
    }
    private fun fresh() { Cloud.live().forEach { Cloud.forget(it.accountId)?.close() }; CloudAccounts.resetForTest(context) }

    @Before fun before() {
        Security.insertProviderAt(PhoneKeys220(), 1); PhoneKeys220.keys.clear(); PhoneKeys220.rules.clear(); PhoneKeys220.broken = false; PhoneKeys220.wait = null
        Prompts220.asked.clear(); fresh(); phone()
    }
    @After fun after() { PhoneKeys220.wait?.countDown(); fresh(); Security.removeProvider("AndroidKeyStore") }

    private fun until(what: String, met: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!met()) { assertTrue(what, System.currentTimeMillis() < end); shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) }
    }
    private fun settled() { until("sealed") { !cloud.safeKeeping }; runBlocking { cloud.sealOldSafeKey() } }
    private val kept get() = cloud.secrets.plain(Cloud.SAFE_KEY)
    private val rule get() = PhoneKeys220.rules[alias]

    /** What [SafeLock.openKept] hands over, once [answer] was given to the prompt (null: there was none). */
    private fun opened(finger: Boolean = true, screenLock: Boolean = false, lost: () -> Unit = {}, answer: (Prompts220.Asked) -> Unit = { it.yes() }): Pair<ByteArray?, String?> {
        var got: Pair<ByteArray?, String?>? = null
        Prompts220.asked.clear()
        SafeLock.openKept(context, cloud.place, kept!!, finger, screenLock, "Use PIN", lost) { key, error -> got = key to error }
        Prompts220.asked.singleOrNull()?.let(answer)
        return got!!
    }

    @Test fun `Android opens it, after a fingerprint each time`() {
        cloud.openForTest(null, null, secret); cloud.setSafeFingerprint(true); settled()
        assertTrue(SafeLock.isKept(kept!!)); assertTrue(cloud.safeRemembered)
        assertTrue("a check for every use", rule!!.isUserAuthenticationRequired); assertEquals(0, rule!!.userAuthenticationValidityDurationSeconds.coerceAtLeast(0))
        assertEquals("the fingerprint alone", KeyProperties.AUTH_BIOMETRIC_STRONG, rule!!.userAuthenticationType)
        assertTrue("a new finger on the phone ends it", rule!!.isInvalidatedByBiometricEnrollment)
        assertEquals(KeyProperties.PURPOSE_DECRYPT, rule!!.purposes)
        repeat(2) { assertArrayEquals(secret, opened().first) }
        assertEquals(BIOMETRIC_STRONG, Prompts220.asked.single().ways)
    }

    /** What the scan warned of: something on the phone tells QEFTO "that was a match" without Android having seen one. */
    @Test fun `a yes that Android didn't give opens nothing`() {
        cloud.openForTest(null, null, secret); cloud.setSafeFingerprint(true); settled()
        cloud.openForTest(null, null, null)
        assertNull(opened { it.yes(with = null) }.first)
        // Nor is there anything in the phone's storage to open without the check.
        assertNull(cloud.secrets.get(Cloud.SAFE_KEY))
        Prompts220.asked.clear(); cloud.openRememberedSafe(context); until("asked") { Prompts220.asked.isNotEmpty() }
        Prompts220.asked.single().yes(with = null); until("locked") { cloud.safeState.value is SafePhase.Locked }
    }

    @Test fun `each switch counts in the key itself`() {
        cloud.openForTest(null, null, secret)
        cloud.setSafeScreenLock(true); settled()
        assertEquals(KeyProperties.AUTH_DEVICE_CREDENTIAL, rule!!.userAuthenticationType)
        cloud.setSafeFingerprint(true); settled()
        assertEquals(KeyProperties.AUTH_DEVICE_CREDENTIAL or KeyProperties.AUTH_BIOMETRIC_STRONG, rule!!.userAuthenticationType)
        assertArrayEquals(secret, opened(finger = true, screenLock = true).first); assertEquals(BIOMETRIC_STRONG or DEVICE_CREDENTIAL, Prompts220.asked.single().ways)
        cloud.setSafeScreenLock(false); settled()
        assertEquals("the phone's PIN no longer opens it", KeyProperties.AUTH_BIOMETRIC_STRONG, rule!!.userAuthenticationType)
        cloud.setSafeScreenLock(true); cloud.setSafeFingerprint(false); settled()
        assertEquals(KeyProperties.AUTH_DEVICE_CREDENTIAL, rule!!.userAuthenticationType); assertFalse(cloud.safeFingerprint); assertTrue(cloud.safeRemembered)
        cloud.setSafeScreenLock(false)
        assertNull(kept); assertNull("and the pair goes with the last switch", PhoneKeys220.keys[alias])
    }

    @Test fun `a key from before 2_2_0 is sealed again, unasked`() {
        cloud.secrets.putPlain(Cloud.SAFE_FINGER_ON, "1"); cloud.secrets.put(Cloud.SAFE_KEY, secret)
        val old = kept!!
        runBlocking { cloud.sealOldSafeKey() }
        assertTrue(old != kept && SafeLock.isKept(kept!!)); assertTrue("nobody was asked", Prompts220.asked.isEmpty())
        assertArrayEquals(secret, opened().first)
        val now = kept; runBlocking { cloud.sealOldSafeKey() }; assertEquals("once", now, kept)
    }
    @Test fun `also at the first unlock, if it hadn't been`() {
        cloud.secrets.putPlain(Cloud.SAFE_FINGER_ON, "1"); cloud.secrets.put(Cloud.SAFE_KEY, secret)
        cloud.openRememberedSafe(context); until("asked") { Prompts220.asked.isNotEmpty() }
        assertTrue(SafeLock.isKept(kept!!)); assertTrue(Prompts220.asked.single().crypto != null)
    }
    @Test fun `signed out while the old one is sealed again, nothing comes back`() {
        cloud.secrets.putPlain(Cloud.SAFE_FINGER_ON, "1"); cloud.secrets.put(Cloud.SAFE_KEY, secret)
        PhoneKeys220.wait = CountDownLatch(1)
        val sealing = kotlin.concurrent.thread { runBlocking { cloud.sealOldSafeKey() } }
        Thread.sleep(100); cloud.forgetSafe(); PhoneKeys220.wait!!.countDown(); sealing.join()
        assertNull(kept); assertNull(PhoneKeys220.keys[alias])
    }
    @Test fun `an old key nobody turned on is just gone`() {
        cloud.secrets.put(Cloud.SAFE_KEY, secret); runBlocking { cloud.sealOldSafeKey() }
        assertNull(kept)
    }

    /** A finger added on the phone, or its screen lock taken off: Android ends the pair. The Safe's own PIN is the way in. */
    @Test fun `ended by Android, the PIN is asked once and says why`() {
        cloud.openForTest(null, null, secret); cloud.setSafeFingerprint(true); settled(); cloud.openForTest(null, null, null)
        PhoneKeys220.keys.remove(alias)
        cloud.openRememberedSafe(context); until("locked") { cloud.safeState.value is SafePhase.Locked }
        assertTrue((cloud.safeState.value as SafePhase.Locked).error.contains("Enter the Safe's passphrase once"))
        assertTrue(Prompts220.asked.isEmpty()); assertNull(kept); assertFalse("no fingerprint key to tap until then", cloud.safeRemembered)
    }

    @Test fun `cancelled, or not this time, says what Android says`() {
        cloud.openForTest(null, null, secret); cloud.setSafeFingerprint(true); settled()
        assertEquals(null to null, opened { it.no(BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED, "Cancelled") })
        assertEquals(null to "Too many attempts", opened { it.no(BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT, "Too many attempts") })
        assertArrayEquals("and it opens the next time", secret, opened().first)
        // Not a way in on this phone any more: nothing is asked, nothing opens.
        phone(finger = false); assertEquals(null to null, opened()); assertTrue(Prompts220.asked.isEmpty())
        phone(finger = false, lock = true); assertEquals("sealed for the fingerprint alone", null to null, opened(finger = true, screenLock = true))
    }

    @Test fun `a phone that can't says so, and keeps nothing`() {
        PhoneKeys220.broken = true
        var said = ""
        cloud.openForTest(null, null, secret); cloud.setSafeFingerprint(true) { said = it }
        until("told") { said.isNotEmpty() }
        assertEquals("This phone can't keep a fingerprint key (ProviderException).", said); assertNull(kept); assertFalse(cloud.safeRemembered)
    }

    @Test fun `turned off or forgotten while it's being sealed, it stays off`() {
        for (off in listOf<() -> Unit>({ cloud.setSafeFingerprint(false) }, { cloud.setStrict(true) }, { cloud.forgetSafe() })) {
            PhoneKeys220.wait = CountDownLatch(1)
            cloud.openForTest(null, null, secret); cloud.setSafeFingerprint(true); assertTrue("shown as on at once", cloud.safeFingerprint)
            Thread.sleep(50); off()
            PhoneKeys220.wait!!.countDown(); PhoneKeys220.wait = null
            settled(); assertNull(kept); assertNull(PhoneKeys220.keys[alias]); assertFalse(cloud.safeRemembered)
            cloud.secrets.clear(Cloud.SAFE_STRICT)
        }
    }

    @Test fun `each account has its own`() {
        assertTrue(cloud.place.name(alias) == alias)
        cloud.openForTest(null, null, secret); cloud.setSafeFingerprint(true); settled()
        assertEquals(setOf(alias), PhoneKeys220.keys.keys.filter { "safe" in it }.toSet())
        SafeLock.forget(cloud.place); assertNull(PhoneKeys220.keys[alias])
    }

    // ---- The other alerts of the scan --------------------------------------------------------------------------------

    @Test fun `an app's game data goes into its own folder or nowhere`() {
        val obb = java.io.File("/storage/emulated/0/Android/obb")
        fun at(entry: String, pkg: String = "com.game") = dev.nostafobic.qefto.files.ApkInstaller.obbFile(obb, entry, pkg)?.path
        assertEquals("$obb/com.other/main.1.obb", at("Android/obb/com.other/main.1.obb"))
        assertEquals("$obb/com.game/main.1.obb", at("main.1.obb"))
        for (bad in listOf("../../DCIM", "..", "", "com", "com/../..", "/etc", "com.game/../x")) assertNull(bad, at("main.1.obb", bad))
        for (bad in listOf("com.game/..", "com.game/.", "com.game/", "../main.1.obb", "Android/obb/../main.obb")) assertNull(bad, at(bad))
    }

    @Test fun `Open on a notification goes through Qefto's own screen`() {
        val file = android.net.Uri.parse("content://media/external/downloads/7")
        val ask = OpenActivity.intent(context, file, "application/pdf", "Ticket.pdf")
        assertEquals("it names who gets it", android.content.ComponentName(context, OpenActivity::class.java), ask.component)
        val app = shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>())
        val screen = org.robolectric.Robolectric.buildActivity(OpenActivity::class.java, ask).create().get()
        val passed = app.nextStartedActivity
        assertEquals(android.content.Intent.ACTION_VIEW, passed.action); assertEquals(file, passed.data); assertEquals("application/pdf", passed.type)
        assertNull("whichever app opens such files", passed.component)
        assertTrue("the file may be read", passed.flags and android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION != 0); assertTrue(screen.isFinishing)
        // 2.2.1: what Qefto shows and plays itself stays here; a received photo went to another app.
        for (type in listOf("image/jpeg", "video/mp4", "audio/mpeg")) {
            org.robolectric.Robolectric.buildActivity(OpenActivity::class.java, OpenActivity.intent(context, file, type, "Holiday")).create()
            val own = app.nextStartedActivity
            assertEquals(type, android.content.ComponentName(context, OpenWithActivity::class.java), own.component)
            assertEquals(android.content.Intent.ACTION_VIEW, own.action); assertEquals(file, own.data); assertEquals(type, own.type)
        }
        // Nothing opens it: that's said, where nothing used to happen.
        app.checkActivities(true)
        val other = org.robolectric.Robolectric.buildActivity(OpenActivity::class.java, OpenActivity.intent(context, file, "x/y", "notes.xyz")).create().get()
        assertEquals("No app here opens notes.xyz.", org.robolectric.shadows.ShadowToast.getTextOfLatestToast()); assertTrue(other.isFinishing)
        app.checkActivities(false)
    }
}
