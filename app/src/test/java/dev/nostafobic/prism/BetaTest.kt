package dev.nostafobic.prism

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BetaTest {
    @get:Rule val temp = TemporaryFolder()
    private val phrase = "Fixture ধাপ 🗝".toCharArray()

    private fun fixture(name: String): File {
        val file = temp.newFile(name)
        javaClass.getResourceAsStream("/interop/$name")!!.use { source ->
            file.outputStream().use { source.copyTo(it) }
        }
        return file
    }

    @Test fun restoresPythonVaultWithUnicodePassphraseAndMetadata() {
        val original = fixture("payload.txt")
        val video = fixture("python-vault.mp4")
        val output = File(temp.root, "restored-data")
        val restored = VaultCodec.restore(video, output, phrase)
        assertEquals("payload.txt", restored.name)
        assertEquals("Interoperability · ফাইল", restored.note)
        assertArrayEquals(original.readBytes(), output.readBytes())
        assertEquals(restored, VaultCodec.restore(video, null, phrase))
    }

    @Test fun writesVaultForReferencePythonAppAndRejectsDamage() {
        val carrier = fixture("carrier.mp4")
        val payload = fixture("payload.txt")
        val output = File(temp.root, "kotlin-vault.mp4")
        val header = VaultCodec.create(carrier, payload, output, phrase, "ফাইল.txt", "Created in Grab 🗝")
        assertEquals(carrier.length(), header.videoBytes)
        assertTrue(output.readBytes().take(carrier.length().toInt()).toByteArray().contentEquals(carrier.readBytes()))
        val persisted = File("build/interop/kotlin-vault.mp4").apply { parentFile?.mkdirs() }
        output.copyTo(persisted, overwrite = true)
        assertThrows(IOException::class.java) { VaultCodec.restore(output, null, "incorrect".toCharArray()) }
        RandomAccessFile(output, "rw").use { file ->
            file.seek(header.videoBytes + 8)
            val byte = file.read()
            file.seek(header.videoBytes + 8)
            file.write(byte xor 1)
        }
        assertThrows(IOException::class.java) { VaultCodec.restore(output, null, phrase) }
    }

    @Test fun respectsRetryAfterAndUsesBackoffWhenAbsent() {
        val now = 1_800_000_000_000L
        assertEquals(now + 43_000, CaptionTiming.retryAt("43", now, 0))
        assertEquals(now + 20_000, CaptionTiming.retryAt(null, now, 0))
        assertEquals(now + 40_000, CaptionTiming.retryAt(null, now, 1))
        assertTrue(CaptionTiming.retryAt("Wed, 12 Jan 2028 14:00:00 GMT", now, 0) > now)
    }
}
