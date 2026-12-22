package dev.nostafobic.qefto

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.security.keystore.KeyGenParameterSpec
import androidx.test.core.app.ApplicationProvider
import dev.nostafobic.qefto.cloud.ChannelMessage
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudBackend
import dev.nostafobic.qefto.cloud.CloudCrypto
import dev.nostafobic.qefto.cloud.CloudEngine
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudIndexFile
import dev.nostafobic.qefto.cloud.CloudNode
import dev.nostafobic.qefto.cloud.CloudOp
import dev.nostafobic.qefto.cloud.forgetIndexes
import dev.nostafobic.qefto.cloud.knownIndex
import dev.nostafobic.qefto.cloud.openForTest
import dev.nostafobic.qefto.cloud.paced
import dev.nostafobic.qefto.cloud.saveIndex
import dev.nostafobic.qefto.cloud.saveSafeIndex
import dev.nostafobic.qefto.cloud.savedIndex
import dev.nostafobic.qefto.cloud.savedSafeIndex
import dev.nostafobic.qefto.files.FileKind
import dev.nostafobic.qefto.files.PhoneFile
import dev.nostafobic.qefto.files.PhoneFiles
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.Key
import java.security.KeyStoreSpi
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import java.security.cert.Certificate
import java.security.spec.AlgorithmParameterSpec
import java.util.Collections
import java.util.Date
import java.util.Enumeration
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.crypto.KeyGeneratorSpi
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

/**
 * The checkup's part 1 (N-364, N-365; docs/redesign/CHECKUP-2.1.0.md): the cloud's list read by the screens while
 * uploads change it, kept on the phone in a file of its own, pictures that suit the phone and are given back, and a
 * ceiling on a streamed video's buffer.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class CheckupPart1Test {
    @get:Rule val temp = TemporaryFolder()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val cloud get() = Cloud.get(context)

    @After fun reset() { cloud.openForTest(null, null, null); cloud.forgetIndexes(); Security.removeProvider("AndroidKeyStore") }

    private fun file(id: String, parent: String, name: String, n: Int) = CloudOp.AddFile(id, parent, name, 1000L + n, "image/jpeg", 1_700_000_000_000 + n,
        "%064x".format(n), true, ByteArray(32) { (it + n).toByte() }, listOf(0L), thumb = 5L, width = 40, height = 30, source = "$name|$n", at = 1_700_000_000_000 + n,
        thumbAt = n * 10L, thumbLength = 10)

    /** A cloud with folders in folders and names of every kind. */
    private fun tree(files: Int = 300): CloudIndex = CloudIndex().apply {
        val random = Random(4)
        val folders = mutableListOf(CloudIndex.ROOT)
        for (i in 0 until 25) { val p = folders[random.nextInt(folders.size)]; apply(CloudOp.MakeFolder("d$i", p, "ফোল্ডার $i", i % 3 != 0, 100L + i), i + 1L); folders += "d$i" }
        for (i in 0 until files) apply(file("f$i", folders[random.nextInt(folders.size)], if (i % 2 == 0) "ছবি $i.jpg" else "IMG_$i.jpg", i), 100L + i)
        // What isn't the usual: no key, no hash, several parts, no preview, a video.
        apply(CloudOp.AddFile("odd", "d1", "plain file", 3, "", 0, "not a hash", false, null, listOf(7, 0, 9), durationMs = 61_000, at = 0), 9_000)
        apply(CloudOp.Move("f3", "d2"), 9_001); apply(CloudOp.Rename("f4", "renamed 🎈.jpg"), 9_002); apply(CloudOp.Remove("d5"), 9_003)
    }

    private fun text(index: CloudIndex) = index.json().toString()
    private fun wrap(key: ByteArray): (ByteArray) -> ByteArray = { CloudCrypto.seal(key, it, "t") }
    private fun unwrap(key: ByteArray): (ByteArray) -> ByteArray? = { runCatching { CloudCrypto.open(key, it, "t") }.getOrNull() }

    // -- The list, read while it changes ------------------------------------------------------------------------------

    @Test fun screensReadTheListWhileUploadsChangeIt() {
        val index = tree(3_000)
        val stop = AtomicBoolean()
        val failed = AtomicReference<Throwable>()
        val written = AtomicInteger()
        val writer = Thread {
            runCatching {
                while (!stop.get()) {
                    val n = written.incrementAndGet()
                    index.apply(file("w$n", "d1", "w$n.jpg", n), 20_000L + n)
                    if (n % 5 == 0) index.apply(CloudOp.Move("w$n", "d2"), 20_000L + n)
                    if (n % 7 == 0) index.apply(CloudOp.Remove("w$n"), 20_000L + n)
                }
            }.onFailure(failed::set)
        }.apply { start() }
        val until = System.currentTimeMillis() + 2_500
        var reads = 0
        while (System.currentTimeMillis() < until && failed.get() == null) {
            // As the Cloud home, a folder's page, the search and a save do.
            index.all().count { it.folder }; index.children("d1").size; index.usage(); index.descendants(CloudIndex.ROOT).size
            index.path("f1"); index.freeName("d1", "w1.jpg"); index.sources().size
            if (reads++ % 20 == 0) {
                val (last, all) = index.whole()
                assertTrue("a saved list never claims a message it lacks", all.none { it.message > last })
            }
        }
        stop.set(true); writer.join()
        assertNull(failed.get())
        assertTrue("it was changed meanwhile ($written changes, $reads reads)", written.get() > 100 && reads > 20)
    }

    /** What's handed out stays as it was; the folders' own lists always agree with going through the whole cloud. */
    @Test fun foldersAreListedAsGoingThroughTheWholeCloudWould() {
        val index = tree()
        val before = index.all()
        val size = before.size
        fun check() {
            val all = index.all()
            fun plainChildren(p: String) = all.filter { it.parent == p }.map { it.id }.toSet()
            fun plainUnder(p: String): Set<String> = all.filter { it.parent == p }.flatMap { listOf(it.id) + if (it.folder) plainUnder(it.id) else emptySet() }.toSet()
            for (f in all.filter { it.folder }.map { it.id } + CloudIndex.ROOT) {
                val kids = index.children(f)
                assertEquals(plainChildren(f), kids.map { it.id }.toSet())
                assertEquals("folders first", kids.sortedByDescending { it.folder }.map { it.folder }, kids.map { it.folder })
                val under = index.descendants(f)
                assertEquals(under.size, under.toSet().size)
                assertEquals(plainUnder(f), under.toSet())
                val files = all.filter { it.id in plainUnder(f) && !it.folder }
                assertEquals(files.sumOf { it.size } to files.size, index.usage(f))
            }
        }
        check()
        val random = Random(9)
        repeat(150) { i ->
            val all = index.all()
            val any = all[random.nextInt(all.size)]
            val folder = all.filter { it.folder }.random(random)
            index.apply(when (i % 4) {
                0 -> CloudOp.Move(any.id, folder.id)
                1 -> CloudOp.MakeFolder("n$i", folder.id, "New $i", true)
                2 -> if (any.folder && index.descendants(any.id).size > 20) CloudOp.Rename(any.id, "kept") else CloudOp.Remove(any.id)
                else -> file("m$i", folder.id, "m$i.jpg", i)
            }, 10_000L + i)
        }
        check()
        assertEquals("a list handed out earlier doesn't change", size, before.size)
        assertEquals(index.all().map { it.id }, CloudIndex.read(index.json()).all().map { it.id }.let { read -> index.all().map { it.id }.filter { it in read } })
    }

    // -- The list's own file ------------------------------------------------------------------------------------------

    @Test fun theListComesBackExactlyAsItWasSaved() {
        val key = CloudCrypto.randomKey()
        for (index in listOf(CloudIndex(), tree(), tree(3_000))) {
            val f = File(temp.root, "list/cloud")
            CloudIndexFile(f).write(index, wrap = wrap(key))
            val back = CloudIndexFile(f).read(unwrap(key))
            assertNotNull(back)
            assertEquals(text(index), text(back!!))
            assertEquals(index.last, back.last)
            // It goes on from there as the first does.
            for (i in listOf(index, back)) i.apply(CloudOp.MakeFolder("later", CloudIndex.ROOT, "Later", true, 5), 99_999)
            assertEquals(text(index), text(back))
            assertEquals(listOf("cloud"), f.parentFile!!.list()!!.toList())
        }
    }

    @Test fun aDamagedShortenedOrForeignListIsNoList() {
        val key = CloudCrypto.randomKey()
        val f = File(temp.root, "cloud")
        assertNull("none yet", CloudIndexFile(f).read(unwrap(key)))
        CloudIndexFile(f).write(tree(3_000), wrap = wrap(key))
        val good = f.readBytes()
        assertTrue("several chunks", good.size > 3 * 64 * 1024)
        assertNull("another key", CloudIndexFile(f).read(unwrap(CloudCrypto.randomKey())))
        for (at in listOf(0, 5, 40, good.size / 2, good.size - 1)) {
            f.writeBytes(good.copyOf().also { it[at] = (it[at] + 1).toByte() })
            assertNull("byte $at changed", CloudIndexFile(f).read(unwrap(key)))
        }
        for (size in listOf(0, 3, 60, good.size / 2, good.size - 1)) {
            f.writeBytes(good.copyOf(size))
            assertNull("cut to $size", CloudIndexFile(f).read(unwrap(key)))
        }
        // Names, ids and keys can't be read in it.
        val raw = String(good, Charsets.ISO_8859_1)
        assertFalse("IMG_1.jpg" in raw || "image/jpeg" in raw || "d1" in raw && "plain file" in raw)
        f.writeBytes(good)
        assertNotNull(CloudIndexFile(f).read(unwrap(key)))
    }

    /** Signing out while the list is being saved: it isn't put back afterwards. */
    @Test fun aListForgottenWhileItWasSavedStaysForgotten() {
        val f = File(temp.root, "cloud")
        val file = CloudIndexFile(f)
        file.write(tree()) { file.delete(); it }
        assertFalse(f.exists())
        assertEquals("nothing half-written either", emptyList<String>(), temp.root.list()!!.toList())
        val since = file.epoch
        file.delete()
        file.write(tree(), since) { it }
        assertFalse(f.exists())
        file.write(tree()) { it }
        assertTrue(f.exists())
    }

    @Test fun savesComeTogetherAndTheLastChangeIsAlwaysInOne() = runBlocking {
        val asked = Channel<Unit>(Channel.CONFLATED)
        val changes = AtomicInteger()
        val saved = Collections.synchronizedList(ArrayList<Int>())
        val job = launch(kotlinx.coroutines.Dispatchers.IO) { asked.paced(soonMs = 20, everyMs = 120) { saved += changes.get() } }
        repeat(60) { changes.incrementAndGet(); asked.trySend(Unit); delay(5) }
        delay(500)
        job.cancel()
        assertEquals("the last change is saved", 60, saved.last())
        assertTrue("60 changes, ${saved.size} saves", saved.size in 2..8)
    }

    // -- Cloud and Safe -----------------------------------------------------------------------------------------------

    private class NoChannel : CloudBackend {
        override val maxPart: Long = 1L shl 30
        override suspend fun sendText(text: String) = 1L
        override suspend fun sendFile(file: File, caption: String?, progress: (Long) -> Unit) = 1L
        override suspend fun captionLimit() = 1024
        override suspend fun messages() = emptyList<ChannelMessage>()
        override suspend fun fetch(id: Long, progress: (Long) -> Unit): File = throw java.io.IOException("none")
        override suspend fun delete(ids: List<Long>) = Unit
        override suspend fun release(id: Long) = Unit
        override suspend fun texts(after: Long) = emptyList<Pair<Long, String>>()
        override suspend fun pinned(): Pair<Long, String>? = null
        override suspend fun pin(id: Long) = Unit
    }

    private fun engine(index: CloudIndex, safe: Boolean = false) = CloudEngine(NoChannel(), CloudCrypto.randomKey(), temp.newFolder(), safe = safe, index = index)

    @Test fun aListAnOlderVersionKeptMovesToTheFile() {
        Security.addProvider(PhoneKeys())
        val old = tree()
        cloud.secrets.put(Cloud.INDEX, text(old).toByteArray())
        assertEquals("the older version's list is read", text(old), text(cloud.savedIndex()!!))
        cloud.openForTest(engine(cloud.savedIndex()!!), null, null)
        cloud.saveIndex()
        assertNull("it no longer sits in the settings", cloud.secrets.plain(Cloud.INDEX))
        assertEquals(text(old), text(cloud.savedIndex()!!))
        // Asleep, the account's list is still known (the backup asks for it).
        cloud.openForTest(null, null, null)
        assertEquals(text(old), text(cloud.knownIndex()!!))
        cloud.forgetIndexes()
        assertNull(cloud.savedIndex())
    }

    @Test fun theSafesListIsOnlyEverUnderTheSafesKey() {
        val key = CloudCrypto.randomKey()
        val list = tree()
        val zeros = ByteArray(32)
        // From an older version.
        cloud.secrets.putPlain(Cloud.SAFE_INDEX, CloudCrypto.b64(CloudCrypto.seal(key, text(list).toByteArray(), Cloud.SAFE_INDEX_PURPOSE)))
        assertEquals(text(list), text(cloud.savedSafeIndex(key)!!))
        val held = key.copyOf()
        cloud.openForTest(null, engine(list, safe = true), held)
        cloud.saveSafeIndex()
        assertNull(cloud.secrets.plain(Cloud.SAFE_INDEX))
        assertEquals(text(list), text(cloud.savedSafeIndex(key)!!))
        assertNull(cloud.savedSafeIndex(zeros))
        // Locked: the key is wiped where it stands. A save that comes then writes nothing, least of all under zeros.
        cloud.safeIndexFile.delete()
        cloud.openForTest(null, engine(list, safe = true), null)
        held.fill(0)
        cloud.saveSafeIndex()
        assertNull(cloud.savedSafeIndex(zeros))
        assertNull(cloud.savedSafeIndex(key))
    }

    // -- Pictures -----------------------------------------------------------------------------------------------------

    @Test fun picturesTakeWhatSuitsThePhone() {
        val mb = 1024 * 1024
        fun files(total: Long, low: Boolean = false) = PictureBudget.of(total, low).files / mb
        assertEquals("8 GB as before", 64, files(7_700))
        assertEquals("6 GB", 47, files(5_700))
        assertEquals("4 GB", 30, files(3_700))
        assertEquals("2 GB", 16, files(1_900))
        assertEquals("Android Go", 16, files(3_700, low = true))
        assertEquals("unknown", 16, files(0))
        assertEquals(PictureBudget(64 * mb, 48 * mb, 16 * mb), PictureBudget.of(12_000, false))
        assertEquals(6 * mb, PictureBudget.of(1_900, false).safe)
    }

    @Test fun previewsAreAsBigAsWhereTheyShow() {
        // 720 px wide (low-spec), 1080, 1280, and a tile's 4:3 photo in memory.
        assertEquals(240, PreviewSize.Tile.px(720, 2f))
        assertEquals(368, PreviewSize.Tile.px(1080, 2.75f))
        assertEquals(432, PreviewSize.Tile.px(1280, 3f))
        assertEquals(368, PreviewSize.Half.px(720, 2f))
        assertEquals(112, PreviewSize.Row.px(720, 2f))
        assertEquals(Int.MAX_VALUE, PreviewSize.Full.px(720, 2f))
    }

    private fun bitmap(w: Int, h: Int) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)

    @Test fun aBiggerPreviewServesASmallerPlaceNeverTheOtherWay() {
        val cache = PreviewCache(10 * 1024 * 1024)
        val row = bitmap(150, 112); val tile = bitmap(320, 240)
        cache.put("a", row, 112)
        assertSame(row, cache.get("a", 112))
        assertNull(cache.get("a", 240))
        cache.put("a", tile, 240)
        cache.put("a", row, 112)
        assertSame("the smaller one doesn't take its place", tile, cache.get("a", 112))
        assertEquals(tile.byteCount, cache.bytes)
        assertEquals("a small picture is all there is", Int.MAX_VALUE, PictureMemory.serves(bitmap(100, 80), 240))
        assertEquals(240, PictureMemory.serves(tile, 240))
    }

    @Suppress("DEPRECATION")
    @Test fun picturesAreGivenBackWhenAndroidAsks() {
        assertNull(PictureMemory.shareFor(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE))
        assertEquals(0.5f, PictureMemory.shareFor(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW))
        assertEquals(0f, PictureMemory.shareFor(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL))
        assertEquals(0.25f, PictureMemory.shareFor(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
        assertEquals(0f, PictureMemory.shareFor(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND))
        assertEquals(0f, PictureMemory.shareFor(ComponentCallbacks2.TRIM_MEMORY_COMPLETE))
        val one = bitmap(256, 256) // 256 KB
        val cache = PictureMemory.previews("test", 4 * 1024 * 1024)
        repeat(16) { cache.put("p$it", bitmap(256, 256), 256) }
        assertEquals(16 * one.byteCount, cache.bytes)
        // As Android tells the app when Qefto leaves the screen.
        (context as android.app.Application).onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        assertEquals(4 * one.byteCount, cache.bytes)
        assertNotNull("the last ones seen stay", cache.get("p15", 256))
        assertNull(cache.get("p0", 256))
        assertTrue(PictureMemory.describe(), "test 1" in PictureMemory.describe())
        (context as android.app.Application).onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
        assertEquals(0, cache.bytes)
    }

    @Test fun aPhotosPreviewIsMadeForTheTileItIsIn() = runBlocking {
        val f = File(temp.root, "photo.jpg")
        bitmap(2_000, 1_500).apply { eraseColor(0xFF3366AA.toInt()) }.let { b -> f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
        val photo = PhoneFile(f.path, f.name, f.length(), f.lastModified(), false)
        assertEquals(FileKind.Image, photo.kind)
        fun Bitmap.short() = minOf(width, height)
        val tile = PhoneFiles.thumbnail(context, photo)!!
        assertEquals("this screen is 720 px wide", 240, tile.short())
        assertSame("kept", tile, PhoneFiles.thumbnail(context, photo))
        assertSame("good for a row too", tile, PhoneFiles.thumbnail(context, photo, PreviewSize.Row))
        assertEquals("an album's cover is made bigger", 368, PhoneFiles.thumbnail(context, photo, PreviewSize.Half)!!.short())
        assertEquals("never bigger than before", 480, PhoneFiles.thumbnail(context, photo, PreviewSize.Full)!!.short())
        // The cloud's previews, from their bytes.
        assertEquals(240, PictureMemory.decode(f.readBytes(), 240)!!.short())
        assertEquals(1_500, PictureMemory.decode(f.readBytes(), Int.MAX_VALUE)!!.short())
        assertNull(PictureMemory.decode("not a picture".toByteArray(), 240))
    }

    // -- The player and the log ---------------------------------------------------------------------------------------

    @Test fun aStreamedVideoKeepsWhatSuitsThePhone() {
        val mb = 1024 * 1024
        assertEquals(32 * mb, PlayerBuffer.most(2_800, false, 256L * mb))
        assertEquals(32 * mb, PlayerBuffer.most(5_700, true, 512L * mb))
        assertEquals(56 * mb, PlayerBuffer.most(5_700, false, 512L * mb))
        assertEquals(96 * mb, PlayerBuffer.most(11_000, false, 512L * mb))
        assertEquals("a quarter of what Qefto may use", 48 * mb, PlayerBuffer.most(5_700, false, 192L * mb))
        assertEquals(16 * mb, PlayerBuffer.most(1_000, false, 48L * mb))
        // Both players take it, in place of Media3's own.
        val main = File("src/main/java/dev/nostafobic/qefto")
        for (name in listOf("PlaybackService.kt", "watch/WatchActivity.kt")) assertTrue(name, "PlayerBuffer.of(" in File(main, name).readText())
    }

    @Test fun theLogHasSizesAndNoNames() {
        shadowMemory()
        val line = MemoryLog.describe(context, "files 12, cloud 3")
        assertTrue(line, Regex("""Qefto \d+ MB \(Java \d+, native \d+, graphics \d+, code \d+, other \d+\) · heap \d+ of \d+ MB · pictures \(MB\): files 12, cloud 3 · phone \d+ of \d+ MB free.*""").matches(line))
        assertEquals("the phone was out of memory", MemoryLog.reason(android.app.ApplicationExitInfo.REASON_LOW_MEMORY))
    }

    private fun shadowMemory() {
        val am = context.getSystemService(ActivityManager::class.java)
        org.robolectric.Shadows.shadowOf(am).setMemoryInfo(ActivityManager.MemoryInfo().apply { availMem = 900L shl 20; totalMem = 2_800L shl 20 })
    }

    /** Android's Keystore, which isn't there on a computer: keys by name, in memory. */
    private class PhoneKeys : Provider("AndroidKeyStore", 1.0, "test") {
        init {
            put("KeyStore.AndroidKeyStore", Store::class.java.name)
            put("KeyGenerator.AES", Maker::class.java.name)
        }
        class Store : KeyStoreSpi() {
            override fun engineGetKey(alias: String, password: CharArray?): Key? = keys[alias]
            override fun engineLoad(stream: InputStream?, password: CharArray?) = Unit
            override fun engineContainsAlias(alias: String) = alias in keys
            override fun engineAliases(): Enumeration<String> = Collections.enumeration(keys.keys)
            override fun engineSize() = keys.size
            override fun engineIsKeyEntry(alias: String) = alias in keys
            override fun engineIsCertificateEntry(alias: String) = false
            override fun engineGetCertificateChain(alias: String): Array<Certificate>? = null
            override fun engineGetCertificate(alias: String): Certificate? = null
            override fun engineGetCertificateAlias(cert: Certificate?): String? = null
            override fun engineGetCreationDate(alias: String): Date = Date(0)
            override fun engineSetKeyEntry(alias: String, key: Key?, password: CharArray?, chain: Array<out Certificate>?) = Unit
            override fun engineSetKeyEntry(alias: String, key: ByteArray?, chain: Array<out Certificate>?) = Unit
            override fun engineSetCertificateEntry(alias: String, cert: Certificate?) = Unit
            override fun engineDeleteEntry(alias: String) { keys.remove(alias) }
            override fun engineStore(stream: OutputStream?, password: CharArray?) = Unit
        }
        class Maker : KeyGeneratorSpi() {
            private var name = ""
            override fun engineInit(random: SecureRandom?) = Unit
            override fun engineInit(params: AlgorithmParameterSpec?, random: SecureRandom?) { name = (params as KeyGenParameterSpec).keystoreAlias }
            override fun engineInit(size: Int, random: SecureRandom?) = Unit
            override fun engineGenerateKey(): SecretKey = SecretKeySpec(CloudCrypto.randomKey(), "AES").also { keys[name] = it }
        }
        companion object { val keys = HashMap<String, SecretKey>() }
    }
}
