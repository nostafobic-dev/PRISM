// Removed from the app's tests in beta75 with the tunnels. As it was in beta74 (commit 951e280); not compiled. See ../README.md.
package dev.nostafobic.prism

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.apache.sshd.common.config.keys.KeyUtils
import org.apache.sshd.common.digest.BuiltinDigests
import org.apache.sshd.server.SshServer
import org.apache.sshd.server.forward.AcceptAllForwardingFilter
import org.apache.sshd.server.forward.RejectAllForwardingFilter
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PublicKey
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * beta74 (owner's plan step 4, N-166): the built-in SSH tunnel, end to end against a real SSH server (Apache MINA SSHD)
 * running in the test: the first connection asks to confirm the server's fingerprint, a confirmed one opens the public
 * port and visitors reach the hub's port, and a changed server key, an unknown phone key or a refused port stop it
 * without retrying.
 */
class Beta74Test {
    @get:Rule val temp = TemporaryFolder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val servers = mutableListOf<AutoCloseable>()

    @After fun close() { scope.cancel(); servers.forEach { runCatching { it.close() } } }

    private fun ecKey(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    /** A phone key the way PRISM uses one: it only hands out its public blob and signatures. */
    private fun phoneKey(pair: KeyPair = ecKey()) = object : SshKey {
        override val blob = SshWire.blob(pair.public as ECPublicKey)
        override fun signDer(data: ByteArray): ByteArray = Signature.getInstance("SHA256withECDSA").apply { initSign(pair.private); update(data) }.sign()
    }.also { keys[it] = pair.public }
    private val keys = HashMap<SshKey, PublicKey>()

    private fun freePort() = ServerSocket(0).use { it.localPort }

    /** The hub's stand-in: echoes every line back. */
    private fun echo(): Int {
        val server = ServerSocket(0, 50, java.net.InetAddress.getLoopbackAddress())
        servers += server
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val client = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { client.use { c -> c.getInputStream().copyTo(c.getOutputStream()) } }
            }
        }
        return server.localPort
    }

    private fun sshServer(allowed: PublicKey, forward: Boolean = true): SshServer = SshServer.setUpDefaultServer().apply {
        host = "127.0.0.1"; port = 0
        keyPairProvider = SimpleGeneratorHostKeyProvider(temp.newFolder().toPath().resolve("host.ser"))
        publickeyAuthenticator = org.apache.sshd.server.auth.pubkey.PublickeyAuthenticator { _, key, _ -> KeyUtils.compareKeys(key, allowed) }
        forwardingFilter = if (forward) AcceptAllForwardingFilter.INSTANCE else RejectAllForwardingFilter.INSTANCE
        start()
    }.also { s -> servers += AutoCloseable { s.stop(true) } }

    private fun hostFingerprint(server: SshServer) = KeyUtils.getFingerPrint(BuiltinDigests.sha256, server.keyPairProvider.loadKeys(null).first().public)

    /** Runs a tunnel until it settles in a state [done] accepts; returns every state it went through. */
    private fun run(target: SshTarget, local: Int, key: SshKey, pin: String?, done: (SshState) -> Boolean): Pair<SshTunnel, List<SshState>> {
        val states = CopyOnWriteArrayList<SshState>()
        val tunnel = SshTunnel(target, local, key, pin, bind = "127.0.0.1") { states += it }
        tunnel.start(scope)
        val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(20)
        while (states.none(done) && System.nanoTime() < until) Thread.sleep(50)
        return tunnel to states.toList()
    }

    @Test fun theTunnelAsksForTheFingerprintThenCarriesVisitorsToTheHub() {
        val key = phoneKey()
        val server = sshServer(keys[key]!!)
        val local = echo()
        val target = SshTarget("127.0.0.1", server.port, "prism", freePort())

        // First time: the server isn't known; the tunnel stops and shows its fingerprint, exactly as OpenSSH prints it.
        val (first, asked) = run(target, local, key, null) { it is SshState.Confirm }
        val confirm = asked.last() as SshState.Confirm
        assertEquals(hostFingerprint(server), confirm.fingerprint)
        assertTrue(confirm.type.isNotEmpty())
        first.stop()

        // Confirmed: the public port opens and a visitor there reaches the hub's port.
        val (tunnel, states) = run(target, local, key, confirm.fingerprint) { it is SshState.Open }
        assertEquals(SshState.Open("127.0.0.1", target.publicPort), states.last())
        Socket().use { visitor ->
            visitor.connect(InetSocketAddress("127.0.0.1", target.publicPort), 5_000)
            visitor.soTimeout = 5_000
            visitor.getOutputStream().write("hello hub\n".toByteArray()); visitor.getOutputStream().flush()
            assertEquals("hello hub", visitor.getInputStream().bufferedReader().readLine())
        }
        tunnel.stop()
    }

    @Test fun aChangedServerKeyAnUnknownPhoneKeyOrARefusedPortStopWithoutRetrying() {
        val key = phoneKey()
        val server = sshServer(keys[key]!!)
        val target = SshTarget("127.0.0.1", server.port, "prism", freePort())

        val (changed, a) = run(target, echo(), key, "SHA256:" + "A".repeat(43)) { it is SshState.Failed }
        assertEquals("hostkey", (a.last() as SshState.Failed).kind)
        assertFalse((a.last() as SshState.Failed).retrying)
        changed.stop()

        val stranger = phoneKey()
        val (refusedKey, b) = run(target, echo(), stranger, hostFingerprint(server)) { it is SshState.Failed }
        assertEquals("auth", (b.last() as SshState.Failed).kind)
        assertFalse((b.last() as SshState.Failed).retrying)
        refusedKey.stop()

        val closed = sshServer(keys[key]!!, forward = false)
        val (refusedPort, c) = run(target.copy(port = closed.port), echo(), key, hostFingerprint(closed)) { it is SshState.Failed }
        assertEquals("forward", (c.last() as SshState.Failed).kind)
        refusedPort.stop()
        // Stopped for good: no reconnecting in the background.
        Thread.sleep(400)
        assertTrue(c.none { it is SshState.Open })
    }

    @Test fun theSetupLineAndKeyFormatsAreOpenSsh() {
        val pair = ecKey()
        val key = phoneKey(pair)
        val line = SshWire.authorizedLine(key.blob, 8443)
        assertTrue(line, line.startsWith("restrict,port-forwarding,permitlisten=\"0.0.0.0:8443\" ecdsa-sha2-nistp256 AAAA"))
        assertTrue(line.endsWith(" PRISM"))
        // The same public key as OpenSSH would write it, and the same fingerprint.
        val parsed = org.apache.sshd.common.config.keys.PublicKeyEntry.parsePublicKeyEntry(SshWire.publicLine(key.blob, "x")).resolvePublicKey(null, null, null)
        assertTrue(KeyUtils.compareKeys(parsed, pair.public))
        assertEquals(KeyUtils.getFingerPrint(BuiltinDigests.sha256, pair.public), SshWire.fingerprint(key.blob))
        assertEquals(SshWire.ALG, SshWire.type(key.blob))
        assertEquals("ed25519", sshKeyFile("ssh-ed25519"))
        assertEquals("ecdsa", sshKeyFile("ecdsa-sha2-nistp256"))
        assertEquals("rsa", sshKeyFile("rsa-sha2-512"))
    }

    @Test fun signaturesBecomeSshsFormAndStillVerify() {
        val pair = ecKey()
        val key = phoneKey(pair)
        repeat(20) { n ->
            val data = "challenge $n".toByteArray()
            val ssh = SshWire.signature(key.signDer(data))
            val buffer = java.nio.ByteBuffer.wrap(ssh)
            fun string(): ByteArray = ByteArray(buffer.int).also { buffer.get(it) }
            assertEquals(SshWire.ALG, String(string()))
            val inner = java.nio.ByteBuffer.wrap(string())
            fun mpint(): BigInteger = BigInteger(ByteArray(inner.int).also { inner.get(it) })
            val r = mpint(); val s = mpint()
            assertTrue(r.signum() > 0 && s.signum() > 0)
            // Back to DER, it verifies with the public key.
            fun der(n: BigInteger) = n.toByteArray().let { byteArrayOf(2, it.size.toByte()) + it }
            val body = der(r) + der(s)
            val back = byteArrayOf(0x30, body.size.toByte()) + body
            assertTrue(Signature.getInstance("SHA256withECDSA").apply { initVerify(pair.public); update(data) }.verify(back))
        }
        assertEquals(Base64.getEncoder().encodeToString(key.blob), SshWire.publicLine(key.blob, "c").split(' ')[1])
    }
}

/** beta74: the SSH panel on Hub › Remote access, filled in and failing (the server refused the key). Picture: beta74-remote-ssh.png. */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@org.robolectric.annotation.Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta74ScreenTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication()

    @After fun reset() { RemoteAccess.save(app, RemoteAccess.Settings()) }

    @Test fun theSshPanelShowsTheServerTheSetupLinesAndConnect() {
        RemoteAccess.load(app)
        RemoteAccess.save(app, RemoteAccess.Settings(sshServer = "vps.example.com", sshUser = "you", sshPublicPort = 8443))
        compose.setContent {
            dev.nostafobic.prism.design.PrismTheme(spectrum = true, glass = dev.nostafobic.prism.design.GlassStyle()) {
                dev.nostafobic.prism.ui.shell.PrismScaffold(dev.nostafobic.prism.ui.shell.Side.Hub, dev.nostafobic.prism.ui.shell.Destination.Hub,
                    listOf(dev.nostafobic.prism.design.GlassTab("hub", "Hub", R.drawable.ic_hub)), {}, dev.nostafobic.prism.design.ToastState(),
                    dev.nostafobic.prism.ui.shell.TitleCollapse(), {}, {}) { _ ->
                    RemotePage(HubSnapshot(running = true), back = {}, findVpns = { emptyList() })
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Copy setup line").assertExists()
        compose.onNodeWithText("Copy sshd line").assertExists()
        compose.onNodeWithText("Connect").performScrollTo()
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = android.graphics.Bitmap.createBitmap(root.width, root.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(android.graphics.Canvas(bitmap)) }
        val folder = java.io.File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        java.io.File(folder, "beta74-remote-ssh.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
}
