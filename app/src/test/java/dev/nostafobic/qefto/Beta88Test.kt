package dev.nostafobic.qefto

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Looper
import android.provider.Settings
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import dev.nostafobic.qefto.cloud.ChannelMessage
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudBackend
import dev.nostafobic.qefto.cloud.CloudCrypto
import dev.nostafobic.qefto.cloud.CloudEngine
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudNode
import dev.nostafobic.qefto.cloud.CloudSource
import dev.nostafobic.qefto.cloud.CloudSpace
import dev.nostafobic.qefto.cloud.CloudTransfer
import dev.nostafobic.qefto.cloud.CloudTransferException
import dev.nostafobic.qefto.cloud.SafePhase
import dev.nostafobic.qefto.cloud.clearFinished
import dev.nostafobic.qefto.cloud.engineFor
import dev.nostafobic.qefto.cloud.lockSafe
import dev.nostafobic.qefto.cloud.moveAcross
import dev.nostafobic.qefto.cloud.openForTest
import dev.nostafobic.qefto.cloud.stopTransfers
import dev.nostafobic.qefto.cloud.uploadFolderInto
import dev.nostafobic.qefto.design.GlassToastHost
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.ToastState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * beta88 (owner): move files and folders from the cloud into the Safe and back ("let the user know what's happening"),
 * add whole folders to the Safe, Allow for the background in one tap, and "the subtitles aren't working in the video
 * player". Pictures: app/build/screenshots/beta88-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta88Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()
    private val context get() = compose.activity
    private val cloud get() = Cloud.get(context)
    private val toast = ToastState()

    @After fun reset() {
        // (Stop all also stops camera backup, whose WorkManager isn't there in tests; the moves are stopped first.)
        runCatching { cloud.stopTransfers() }
        cloud.clearFinished()
        cloud.openForTest(null, null, null)
    }

    /** Rows added since [before] (the Cloud is one per app, so earlier tests' rows can still be listed). */
    private fun newRows(before: Set<String>) = cloud.transfers.value.filter { it.id !in before }

    /** A Telegram channel in memory. [gate], when set, holds each upload until it opens; [failSends] refuses them. */
    private class Channel : CloudBackend {
        override val maxPart: Long = 1L shl 30
        val ids = AtomicLong(100)
        val texts = sortedMapOf<Long, String>()
        val documents = sortedMapOf<Long, Pair<String, ByteArray>>()
        val captioned = sortedMapOf<Long, String>()
        @Volatile var gate: CountDownLatch? = null
        @Volatile var waiting = CountDownLatch(1)
        @Volatile var failSends = false
        /** Everything Telegram could read: texts, captions, file names and contents. */
        val everything get() = synchronized(this) {
            texts.values.joinToString() + captioned.values.joinToString() + documents.values.joinToString { it.first + String(it.second, Charsets.ISO_8859_1) }
        }
        override suspend fun sendText(text: String) = ids.incrementAndGet().also { synchronized(this) { texts[it] = text } }
        override suspend fun sendFile(file: File, caption: String?, progress: (Long) -> Unit): Long {
            if (failSends) throw java.io.IOException("Network went away.")
            gate?.let { waiting.countDown(); it.await(20, TimeUnit.SECONDS) }
            progress(file.length())
            val bytes = file.readBytes()
            return ids.incrementAndGet().also { synchronized(this) { documents[it] = file.name to bytes; caption?.let { c -> captioned[it] = c } } }
        }
        override suspend fun captionLimit() = 1024
        override suspend fun messages() = synchronized(this) {
            (texts.keys + documents.keys).sorted().map { id -> ChannelMessage(id, texts[id] ?: captioned[id], id in documents, 0) }
        }
        override suspend fun fetch(id: Long, progress: (Long) -> Unit): File {
            val (name, bytes) = synchronized(this) { documents[id] } ?: throw CloudTransferException("missing")
            return File.createTempFile("qefto-dl", "-$name").apply { writeBytes(bytes); deleteOnExit() }
        }
        override suspend fun release(id: Long) {}
        override suspend fun delete(ids: List<Long>) { synchronized(this) { ids.forEach { texts.remove(it); documents.remove(it); captioned.remove(it) } } }
        override suspend fun texts(after: Long) = synchronized(this) { (texts + captioned).toSortedMap().filterKeys { it > after }.toList() }
        override suspend fun pinned(): Pair<Long, String>? = null
        override suspend fun pin(id: Long) {}
    }

    private fun source(name: String, bytes: ByteArray) =
        CloudSource(name, bytes.size.toLong(), "application/octet-stream", 1_700_000_000_000, { ByteArrayInputStream(bytes) })

    private class Setup(val cloudChannel: Channel, val safeChannel: Channel, val cloudEngine: CloudEngine, val safe: CloudEngine, val key: ByteArray)

    private fun setup(): Setup {
        val cloudChannel = Channel()
        val safeChannel = Channel()
        val key = CloudCrypto.randomKey()
        val cloudEngine = CloudEngine(cloudChannel, CloudCrypto.randomKey(), temp.newFolder())
        // rc15: retries kept short here (a failing Safe channel would otherwise take ~30 s of backoff to fail).
        val safe = CloudEngine(safeChannel, key, temp.newFolder(), safe = true, retry = dev.nostafobic.qefto.cloud.UploadRetry(attempts = 3, firstDelayMs = 10))
        cloud.openForTest(cloudEngine, safe, key)
        return Setup(cloudChannel, safeChannel, cloudEngine, safe, key)
    }

    /** The node at [names] from the top of [engine], or null. */
    private fun at(engine: CloudEngine, vararg names: String): CloudNode? {
        var parent = CloudIndex.ROOT
        var node: CloudNode? = null
        for (name in names) { node = engine.index.children(parent).firstOrNull { it.name == name } ?: return null; parent = node.id }
        return node
    }

    private fun bytesOf(engine: CloudEngine, node: CloudNode) = ByteArrayOutputStream().also { runBlocking { engine.download(node, it) } }.toByteArray()

    /** Runs the main thread (where a move's answer comes) until [check] holds. */
    private fun until(seconds: Int = 30, check: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000L
        while (!check()) {
            shadowOf(Looper.getMainLooper()).idle()
            if (System.currentTimeMillis() > end) fail("timed out")
            Thread.sleep(10)
        }
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun tap(text: String) = compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)

    /** The window and any dialog over it, in one picture (decorView.draw leaves dialogs out). */
    private fun shot(name: String): Bitmap {
        compose.waitForIdle()
        val root = context.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle {
            val canvas = Canvas(bitmap)
            root.draw(canvas)
            val global = Class.forName("android.view.WindowManagerGlobal")
            @Suppress("UNCHECKED_CAST")
            val views = global.getDeclaredField("mViews").apply { isAccessible = true }.get(global.getMethod("getInstance").invoke(null)) as List<View>
            views.filter { it !== root && it.isShown && it.width > 0 }.forEach { view ->
                canvas.drawColor(android.graphics.Color.argb(90, 0, 0, 0))
                canvas.save(); canvas.translate((root.width - view.width) / 2f, (root.height - view.height) / 2f); view.draw(canvas); canvas.restore()
            }
        }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bitmap
    }

    // --- Cloud ⇄ Safe ---------------------------------------------------------------------------

    @Test fun aFolderAndAFileMoveIntoTheSafeAndLeaveTheCloudOnlyOnceStored() {
        val s = setup()
        val beach = ByteArray(300_000) { (it * 7).toByte() }
        val day = "day one: the sea".toByteArray()
        val loose = "loose notes".toByteArray()
        val (trip, plainCount) = runBlocking {
            val trip = s.cloudEngine.makeFolder(CloudIndex.ROOT, "Trip", true)
            val notes = s.cloudEngine.makeFolder(trip.id, "Notes", true)
            s.cloudEngine.makeFolder(trip.id, "Empty", true)
            s.cloudEngine.upload(source("beach.jpg", beach), trip.id)
            s.cloudEngine.upload(source("day1.txt", day), notes.id)
            s.cloudEngine.upload(source("loose.txt", loose), CloudIndex.ROOT)
            trip to s.cloudEngine.index.all().size
        }
        assertEquals(6, plainCount)
        var result: Pair<Int, Int>? = null
        val before = cloud.transfers.value.map { it.id }.toSet()
        cloud.moveAcross(listOf(trip.id, at(s.cloudEngine, "loose.txt")!!.id), CloudSpace.Cloud, CloudSpace.Safe, CloudIndex.ROOT) { m, f -> result = m to f }
        // One row per file (and per empty folder), each saying where it's going.
        val rows = newRows(before)
        assertEquals(4, rows.size)
        assertTrue(rows.all { it.moveTo == "the Safe" })
        until { result != null }
        assertEquals(4 to 0, result)
        assertTrue(newRows(before).all { it.state == CloudTransfer.State.Done })
        // In the Safe, the same tree with the same contents.
        assertArrayEquals(beach, bytesOf(s.safe, at(s.safe, "Trip", "beach.jpg")!!))
        assertArrayEquals(day, bytesOf(s.safe, at(s.safe, "Trip", "Notes", "day1.txt")!!))
        assertArrayEquals(loose, bytesOf(s.safe, at(s.safe, "loose.txt")!!))
        assertTrue(at(s.safe, "Trip", "Empty")!!.folder)
        // Gone from the cloud, folders too.
        assertEquals(emptyList<CloudNode>(), s.cloudEngine.index.all().toList())
        // The Safe's channel shows no names or contents.
        assertFalse(s.safeChannel.everything.contains("beach"))
        assertFalse(s.safeChannel.everything.contains("day one"))
        // The temporary copies are gone.
        assertTrue(File(context.cacheDir, "move").listFiles().isNullOrEmpty())
    }

    @Test fun fromTheSafeBackToTheCloud() {
        val s = setup()
        val secret = "only mine".toByteArray()
        val node = runBlocking { s.safe.upload(source("diary.txt", secret), CloudIndex.ROOT) }
        val docs = runBlocking { s.cloudEngine.makeFolder(CloudIndex.ROOT, "Docs", true) }
        var result: Pair<Int, Int>? = null
        val before = cloud.transfers.value.map { it.id }.toSet()
        cloud.moveAcross(listOf(node.id), CloudSpace.Safe, CloudSpace.Cloud, docs.id) { m, f -> result = m to f }
        until { result != null }
        assertEquals(1 to 0, result)
        assertEquals("the cloud", newRows(before).single().moveTo)
        assertArrayEquals(secret, bytesOf(s.cloudEngine, at(s.cloudEngine, "Docs", "diary.txt")!!))
        assertTrue(at(s.cloudEngine, "Docs", "diary.txt")!!.encrypted)
        assertNull(at(s.safe, "diary.txt"))
    }

    @Test fun aFileThatCantMoveStaysWhereItWas() {
        val s = setup()
        val node = runBlocking { s.cloudEngine.upload(source("keep.txt", "keep me".toByteArray()), CloudIndex.ROOT) }
        s.safeChannel.failSends = true
        var result: Pair<Int, Int>? = null
        val before = cloud.transfers.value.map { it.id }.toSet()
        cloud.moveAcross(listOf(node.id), CloudSpace.Cloud, CloudSpace.Safe, CloudIndex.ROOT) { m, f -> result = m to f }
        until { result != null }
        assertEquals(0 to 1, result)
        assertNotNull("still in the cloud", s.cloudEngine.index.get(node.id))
        assertNull(at(s.safe, "keep.txt"))
        val row = newRows(before).single()
        assertEquals(CloudTransfer.State.Failed, row.state)
        assertTrue(row.error.isNotBlank())
    }

    @Test fun theSafeLockingMidMoveLetsItFinishThenForgetsTheKey() {
        val s = setup()
        val copyOfKey = s.key.copyOf()
        val files = runBlocking { (1..3).map { s.cloudEngine.upload(source("f$it.bin", ByteArray(50_000) { b -> (b + it).toByte() }), CloudIndex.ROOT) } }
        s.safeChannel.gate = CountDownLatch(1)
        var result: Pair<Int, Int>? = null
        cloud.moveAcross(files.map { it.id }, CloudSpace.Cloud, CloudSpace.Safe, CloudIndex.ROOT) { m, f -> result = m to f }
        assertTrue("the first upload is under way", s.safeChannel.waiting.await(20, TimeUnit.SECONDS))
        // The Safe locks (left the Cloud tab, or QEFTO went to the background): its screen closes at once...
        cloud.lockSafe()
        assertNull(cloud.engineFor(CloudSpace.Safe))
        assertTrue(cloud.safe.value is SafePhase.Locked)
        // ...but the running move keeps the key it started with: not wiped yet.
        assertFalse(s.key.all { it == 0.toByte() })
        s.safeChannel.gate!!.countDown()
        until { result != null }
        assertEquals(3 to 0, result)
        // Then the key is wiped from memory.
        until { s.key.all { it == 0.toByte() } }
        // Everything was stored with the real key: a fresh Safe opened with it finds all three, readable.
        val reopened = CloudEngine(s.safeChannel, copyOfKey, temp.newFolder(), safe = true)
        runBlocking { reopened.sync() }
        assertEquals(setOf("f1.bin", "f2.bin", "f3.bin"), reopened.index.children(CloudIndex.ROOT).map { it.name }.toSet())
        assertArrayEquals(ByteArray(50_000) { b -> (b + 2).toByte() }, bytesOf(reopened, reopened.index.children(CloudIndex.ROOT).first { it.name == "f2.bin" }))
        assertTrue(s.cloudEngine.index.all().none())
    }

    @Test fun aWholeFolderGoesIntoTheSafeAndMoveRemovesTheOriginals() {
        val s = setup()
        val folder = temp.newFolder("Holiday")
        File(folder, "a.txt").writeText("first")
        File(folder, "inner").mkdirs(); File(folder, "inner/b.txt").writeText("second")
        File(folder, ".nomedia").writeText("")
        cloud.uploadFolderInto(folder, CloudIndex.ROOT, CloudSpace.Safe, removeOriginals = true)
        // (Real threads: under a full test run's load this can take a while.)
        until(seconds = 60) { at(s.safe, "Holiday", "inner", "b.txt") != null && at(s.safe, "Holiday", "a.txt") != null && !File(folder, "inner").exists() }
        assertEquals("first", String(bytesOf(s.safe, at(s.safe, "Holiday", "a.txt")!!)))
        assertEquals("second", String(bytesOf(s.safe, at(s.safe, "Holiday", "inner", "b.txt")!!)))
        assertFalse(File(folder, "a.txt").exists())
        // Hidden files are left out, and stay on the phone.
        assertTrue(File(folder, ".nomedia").exists())
        assertNull(at(s.safe, "Holiday", ".nomedia"))
    }

    /** 371: the emptied folders were looked for once, after the first file of each folder, and stayed on the phone. */
    @Test fun aMovedFolderLeavesNoEmptyFoldersBehind() {
        val s = setup()
        val folder = temp.newFolder("Trip")
        listOf("day 1", "day 2/evening").forEach { inside -> File(folder, inside).mkdirs(); (1..3).forEach { File(folder, "$inside/$it.txt").writeText("$inside $it") } }
        File(folder, "nothing in it").mkdirs()
        // The first upload waits, so everything that wants a turn is in line before a second file has had one.
        s.safeChannel.gate = CountDownLatch(1)
        cloud.uploadFolderInto(folder, CloudIndex.ROOT, CloudSpace.Safe, removeOriginals = true)
        assertTrue(s.safeChannel.waiting.await(20, TimeUnit.SECONDS))
        until { cloud.transfers.value.count { it.name.endsWith(".txt") && (it.state == CloudTransfer.State.Waiting || it.state == CloudTransfer.State.Running) } >= 6 }
        Thread.sleep(200)
        assertEquals("nothing goes before it's stored", 6, folder.walk().count { it.isFile })
        s.safeChannel.gate!!.countDown()
        until(seconds = 15) { !folder.exists() }
        listOf("day 1", "day 2/evening").forEach { inside -> (1..3).forEach { n ->
            assertEquals("$inside $n", String(bytesOf(s.safe, at(s.safe, "Trip", *inside.split("/").toTypedArray(), "$n.txt")!!)))
        } }
    }

    @Test fun aFolderWithAFileThatStaysStaysToo() {
        val s = setup()
        val folder = temp.newFolder("Mixed")
        File(folder, "a").mkdirs(); File(folder, "a/one.txt").writeText("one"); File(folder, "a/.keep").writeText("")
        File(folder, "b").mkdirs(); File(folder, "b/two.txt").writeText("two")
        cloud.uploadFolderInto(folder, CloudIndex.ROOT, CloudSpace.Safe, removeOriginals = true)
        until { !File(folder, "a/one.txt").exists() && !File(folder, "b").exists() }
        assertTrue("a hidden file isn't sent, so it and its folder stay", File(folder, "a/.keep").exists())
        // Refused by Telegram: the file stays on the phone, in its folder.
        val refused = temp.newFolder("Refused")
        File(refused, "in").mkdirs(); File(refused, "in/three.txt").writeText("three")
        val before = cloud.transfers.value.map { it.id }.toSet()
        s.safeChannel.failSends = true
        cloud.uploadFolderInto(refused, CloudIndex.ROOT, CloudSpace.Safe, removeOriginals = true)
        until { newRows(before).singleOrNull()?.state == CloudTransfer.State.Failed }
        Thread.sleep(200)
        assertEquals("three", File(refused, "in/three.txt").readText())
    }

    @Test fun movingToTheSafeSaysWhatWillHappenFirst() {
        val s = setup()
        val trip = runBlocking {
            val trip = s.cloudEngine.makeFolder(CloudIndex.ROOT, "Trip", true)
            s.cloudEngine.upload(source("beach.jpg", ByteArray(2_400_000) { it.toByte() }), trip.id)
            s.cloudEngine.upload(source("sea.jpg", ByteArray(1_100_000) { it.toByte() }), trip.id)
            trip
        }
        runBlocking { s.safe.makeFolder(CloudIndex.ROOT, "Photos", true) }
        var closed = false
        compose.setContent {
            QeftoTheme(dark = true) {
                CompositionLocalProvider(LocalToast provides toast) {
                    Box(Modifier.fillMaxSize().background(QeftoColors.Background)) {
                        MoveAcross(cloud, listOf(trip.id), CloudSpace.Cloud, CloudSpace.Safe, close = { closed = true })
                        GlassToastHost(toast)
                    }
                }
            }
        }
        // First where in the Safe.
        compose.waitUntil(5_000) { shows("Move to the Safe") }
        shot("beta88-move-to-safe-where")
        tap("Photos")
        compose.waitForIdle()
        tap("Here")
        // Then what will happen, before anything does.
        compose.waitUntil(5_000) { shows("Move Trip to the Safe?") }
        assertTrue(shows("downloads each file to this phone, uploads it again encrypted with the Safe's key, and only then deletes it from your cloud"))
        assertTrue(shows("2 files, "))
        assertTrue(shows("It carries on if you leave this screen or Qefto."))
        shot("beta88-move-to-safe-explained")
        assertNotNull("nothing moved yet", s.cloudEngine.index.get(trip.id))
        tap("Move")
        assertTrue(closed)
        assertEquals("Moving Trip to the Safe. Backup shows how far it's got.", toast.current?.text)
        until { at(s.safe, "Photos", "Trip", "sea.jpg") != null && s.cloudEngine.index.get(trip.id) == null }
        until { toast.current?.text == "Moved Trip to the Safe" }
    }

    @Test fun movingOutOfTheSafeIntoAFolderThatDoesntEncryptWarns() {
        val s = setup()
        val node = runBlocking { s.safe.upload(source("passport.pdf", "scan".toByteArray()), CloudIndex.ROOT) }
        runBlocking { s.cloudEngine.makeFolder(CloudIndex.ROOT, "Public", false) }
        compose.setContent {
            QeftoTheme(dark = false) {
                CompositionLocalProvider(LocalToast provides toast) {
                    Box(Modifier.fillMaxSize().background(QeftoColors.Background)) {
                        MoveAcross(cloud, listOf(node.id), CloudSpace.Safe, CloudSpace.Cloud, close = {})
                    }
                }
            }
        }
        compose.waitUntil(5_000) { shows("Move to the cloud") }
        tap("Public")
        compose.waitUntil(5_000) { shows("Files here are stored as they are, not encrypted.") }
        tap("Here")
        compose.waitUntil(5_000) { shows("Move passport.pdf to your cloud?") }
        assertTrue(shows("they won't be encrypted in your cloud"))
        shot("beta88-move-to-cloud-plain")
    }

    @Test fun addingToTheSafeOffersCopyOrMoveForFolders() {
        compose.setContent {
            QeftoTheme(dark = true) {
                Box(Modifier.fillMaxSize().background(QeftoColors.Background)) {
                    SafeCopyOrMove("3 files and 1 folder", {}, copy = {}, move = {}, done = {}, folders = true)
                }
            }
        }
        compose.waitUntil(5_000) { shows("Add 3 files and 1 folder to the Safe") }
        assertTrue(shows("Folders keep their folders inside."))
        shot("beta88-safe-add-folder")
    }

    // --- Background ------------------------------------------------------------------------------

    @Test fun allowAsksAndroidsOwnQuestionInOneTap() {
        val asked = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        assertTrue(android.Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS in asked)
        val intent = BackgroundSteps.askUnrestricted(context)
        assertEquals(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, intent.action)
        assertEquals("package:${context.packageName}", intent.dataString)
        var opened = 0
        compose.setContent {
            QeftoTheme(dark = false) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(16.dp)) {
                    GuideSteps(PhoneMaker.Other, BackgroundSteps.of(PhoneMaker.Other, context), emptySet(), unrestricted = false,
                        open = {}, markDone = {}, openBattery = { opened++ })
                }
            }
        }
        assertTrue(shows("Tap Allow, then Allow in Android's question."))
        tap("Allow")
        assertEquals(1, opened)
        shot("beta88-background-allow")
    }

    // --- Subtitles -------------------------------------------------------------------------------

    @Test fun whichSubtitleTrackTurnsOnByItself() {
        val tracks = listOf(PlayerSubtitles.Track("0:0", "de"), PlayerSubtitles.Track("1:0", "en", forced = true), PlayerSubtitles.Track("2:0", "en"))
        // The phone's language, a full track before a "forced" one (signs only).
        assertEquals("2:0", PlayerSubtitles.pick(tracks, null, listOf("en")))
        // The language picked last time comes first.
        assertEquals("0:0", PlayerSubtitles.pick(tracks, "de", listOf("en")))
        // Off stays off.
        assertNull(PlayerSubtitles.pick(tracks, PlayerSubtitles.OFF, listOf("en")))
        // No match: one without a language, else the first full track.
        assertEquals("1:0", PlayerSubtitles.pick(listOf(PlayerSubtitles.Track("0:0", "fr"), PlayerSubtitles.Track("1:0", null)), null, listOf("bn")))
        assertEquals("0:0", PlayerSubtitles.pick(listOf(PlayerSubtitles.Track("0:0", "fr"), PlayerSubtitles.Track("1:0", "es")), PlayerSubtitles.ANY, listOf("bn")))
        assertNull(PlayerSubtitles.pick(emptyList(), null, listOf("en")))
        assertTrue(PlayerSubtitles.same("eng", "en"))
        assertTrue(PlayerSubtitles.same("en-US", "en"))
        assertFalse(PlayerSubtitles.same("und", "und"))
        assertFalse(PlayerSubtitles.same("bn", "en"))
    }

    /** Plays [file] (subtitles only) in the playback service's own player setup; returns the lines shown. */
    private fun play(file: String, remembered: String?, phone: List<String> = listOf("en")): List<String> {
        val exo = ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(androidx.media3.datasource.DefaultDataSource.Factory(context), QeftoExtractors()))
            .build()
        val seen = ArrayList<String>()
        // As the playback service sets its player up.
        exo.trackSelectionParameters = PlayerSubtitles.preferences(exo.trackSelectionParameters, remembered, phone)
        exo.addListener(PlayerSubtitles.AutoOn(exo, { remembered }, { phone }))
        exo.addListener(object : Player.Listener {
            override fun onCues(cueGroup: CueGroup) { cueGroup.cues.mapNotNull { it.text?.toString() }.forEach { seen += it } }
        })
        exo.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(javaClass.getResource("/subs/$file")!!.toURI()))))
        exo.prepare(); exo.play()
        // Until the file has played to its end (every subtitle had its turn), at most 30 s of real time: the player
        // decodes on its own thread in real time, so a fixed number of steps fell short on GitHub's slower machines.
        val deadline = System.nanoTime() + 30_000_000_000L
        var steps = 0
        while ((exo.playbackState != Player.STATE_ENDED || steps < 20) && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50)); Thread.sleep(3); steps++
        }
        exo.release()
        return seen
    }

    @Test fun subtitlesTheFileDoesntMarkDefaultNowShow() {
        // The owner's report: Media3 alone shows nothing for a track without the "default" mark (most MKVs).
        assertEquals(listOf("Hello from PRISM", "Second line"), play("subonly-nodefault.mkv", null))
        assertEquals(listOf("Hello from PRISM", "Second line"), play("subonly-default.mkv", null))
        // A phone in another language: the track is still turned on (once its tracks are known).
        assertTrue(play("subonly-nodefault.mkv", null, listOf("bn")).contains("Second line"))
        // Turned off in Audio and subtitles: they stay off for the next video.
        assertEquals(emptyList<String>(), play("subonly-nodefault.mkv", PlayerSubtitles.OFF))
    }

    @Test fun pictureSubtitlesAreDrawnOnThePicture() {
        val magenta = android.graphics.Color.rgb(255, 0, 255)
        val picture = Bitmap.createBitmap(120, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(magenta) }
        val cue = Cue.Builder().setBitmap(picture).setPosition(0.2f).setPositionAnchor(Cue.ANCHOR_TYPE_START)
            .setLine(0.75f, Cue.LINE_TYPE_FRACTION).setLineAnchor(Cue.ANCHOR_TYPE_START).setSize(0.6f).setBitmapHeight(0.1f).build()
        val image = CueImage.of(cue, 16f / 9)!!
        assertEquals(0.2f, image.left, 0.001f); assertEquals(0.75f, image.top, 0.001f)
        assertEquals(0.6f, image.width, 0.001f); assertEquals(0.1f, image.height, 0.001f)
        // Without a height, it keeps the picture's own shape on a 16:9 video.
        val free = CueImage.of(Cue.Builder().setBitmap(picture).setPosition(0.5f).setPositionAnchor(Cue.ANCHOR_TYPE_MIDDLE).setSize(0.5f).build(), 16f / 9)!!
        assertEquals(0.5f * 20 / 120 * 16 / 9, free.height, 0.001f)
        assertEquals(0.25f, free.left, 0.001f)
        assertNull(CueImage.of(Cue.Builder().setText("words").build(), 16f / 9))
        val actions = object : PlayerActions {
            override fun playPause() {}
            override fun seekTo(ms: Long) {}
            override fun skip(ms: Long) {}
            override fun next() {}
            override fun previous() {}
            override fun jump(index: Int) {}
            override fun cycleRepeat() {}
            override fun toggleShuffle() {}
            override fun setSpeed(speed: Float) {}
            override fun setSleep(minutes: Int) {}
            override fun pip() {}
            override fun close() {}
            override fun fullscreen(on: Boolean) {}
        }
        val clock = PlayerClock().apply { position = 83_000; duration = 214_000 }
        compose.setContent {
            QeftoTheme(dark = true) {
                PlayerUi(PlayerView("Movie", playing = true, video = true, shaped = true, aspect = 16f / 9, index = 0,
                    queue = listOf(QueueEntry(Uri.parse("content://media/1"), "Movie.mkv")), cueImages = listOf(image)),
                    clock, actions, null, null, false) { modifier ->
                    Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF1B3B6F), Color(0xFF6A2C70)))))
                }
            }
        }
        compose.mainClock.advanceTimeBy(5_000)
        val bitmap = shot("beta88-player-picture-subtitles")
        var count = 0; var sumX = 0L
        for (y in 0 until bitmap.height step 2) for (x in 0 until bitmap.width step 2) {
            val p = bitmap.getPixel(x, y)
            if (android.graphics.Color.red(p) > 230 && android.graphics.Color.green(p) < 30 && android.graphics.Color.blue(p) > 230) { count++; sumX += x }
        }
        assertTrue("the picture subtitle shows ($count)", count > 500)
        // Placed where the file says: from a fifth of the way across, 60% wide (centre at half the width).
        assertEquals(bitmap.width / 2f, sumX.toFloat() / count, bitmap.width * 0.03f)
    }
}
