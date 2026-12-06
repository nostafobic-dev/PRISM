package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import dev.nostafobic.prism.photos.Album
import dev.nostafobic.prism.photos.AlbumBook
import dev.nostafobic.prism.photos.AlbumRules
import dev.nostafobic.prism.photos.AlbumSet
import dev.nostafobic.prism.photos.Faces
import dev.nostafobic.prism.photos.Kind
import dev.nostafobic.prism.photos.LookAlikes
import dev.nostafobic.prism.photos.PhotoAlbums
import dev.nostafobic.prism.photos.PhotoEyes
import dev.nostafobic.prism.photos.PhotoPrint
import dev.nostafobic.prism.photos.Print
import dev.nostafobic.prism.photos.Sorted
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

/**
 * beta77 (N-170): photo albums, sorted on the phone. The rules, the look-alike prints, the saved book, and the sorting
 * run with stand-in eyes (the real model runs only on a phone: LiteRT has no desktop build). The model itself was
 * checked on test photos with LiteRT's Python build (tools/photos).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class PhotoAlbumsTest {
    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Before fun fresh() {
        PhotoAlbums.reset()
        PhotoAlbums.sealer = { _ -> { bytes: ByteArray -> "sealed:" + String(bytes) } to { text: String -> text.removePrefix("sealed:").toByteArray() } }
        File(context.filesDir, "photos").deleteRecursively()
        context.getSharedPreferences(PhotoAlbums.PREFS, 0).edit().clear().commit()
    }

    @After fun done() { PhotoAlbums.reset() }

    // ---------------------------------------------------------------------------------------------
    // The model and its label table, as shipped
    // ---------------------------------------------------------------------------------------------

    @Test fun theModelIsTheOneCheckedAndEveryLabelHasAGroup() {
        val model = context.assets.open("photos/kinds.tflite").use { it.readBytes() }
        assertEquals("aa03e4017f54fd5c743bd397b0a3e136fab0942f9c7cd715064a31ca3e4fc996",
            MessageDigest.getInstance("SHA-256").digest(model).joinToString("") { "%02x".format(it) })
        val lines = context.assets.open("photos/kinds.txt").bufferedReader().readLines().filter { it.isNotBlank() }
        assertEquals(1000, lines.size)
        val counts = lines.groupingBy { it }.eachCount()
        assertEquals(mapOf("animal" to 398, "food" to 75, "nature" to 72, "city" to 81, "person" to 51, "thing" to 323), counts)
        // Every line names a Kind (PhoneEyes reads them so).
        assertTrue(lines.all { l -> Kind.entries.any { it.name.equals(l, ignoreCase = true) } })
        // ImageNet's first labels are animals (tench, goldfish…), "plate" is food, "seashore" nature.
        // The model's metadata keeps its label list in a zip appended to it.
        val copy = File.createTempFile("kinds", ".tflite").apply { writeBytes(model); deleteOnExit() }
        val labels = java.util.zip.ZipFile(copy).use { zip ->
            zip.getInputStream(zip.getEntry("labels_without_background.txt")).bufferedReader().readLines().filter { it.isNotBlank() }
        }
        assertEquals(1000, labels.size)
        assertEquals("animal", lines[labels.indexOf("goldfish")])
        assertEquals("food", lines[labels.indexOf("plate")])
        assertEquals("nature", lines[labels.indexOf("seashore")])
        assertEquals("city", lines[labels.indexOf("traffic light")])
        assertEquals("person", lines[labels.indexOf("sunglasses")])
        assertEquals("thing", lines[labels.indexOf("laptop")])
    }

    // ---------------------------------------------------------------------------------------------
    // Rules
    // ---------------------------------------------------------------------------------------------

    @Test fun screenshotsAndScreenRecordingsAreKnownByName() {
        listOf("/storage/emulated/0/Pictures/Screenshots/IMG_1.png", "/storage/emulated/0/DCIM/Screenshots/a.jpg",
            "/storage/emulated/0/DCIM/Screenshot_20261206-101010_Chrome.jpg", "/storage/emulated/0/Movies/Screen recordings/x.mp4",
            "/storage/emulated/0/DCIM/ScreenRecorder/Screenrecorder-2026.mp4", "From phone/Screenshots/b.png", "screen_recording_2026.mp4",
        ).forEach { assertEquals(it, Album.Screenshots, AlbumRules.byName(it)) }
        listOf("/storage/emulated/0/DCIM/Camera/IMG_20261206.jpg", "/storage/emulated/0/Pictures/my screenshots of cats/a.jpg",
            "Holiday/beach.jpg", "/storage/emulated/0/WhatsApp/Media/WhatsApp Images/IMG-1.jpg",
        ).forEach { assertNull(it, AlbumRules.byName(it)) }
    }

    private fun kinds(vararg pairs: Pair<Kind, Float>) = FloatArray(Kind.entries.size).also { a -> pairs.forEach { (k, v) -> a[k.ordinal] = v } }

    @Test fun theAlbumComesFromFacesFirstThenTheStrongestGroup() {
        val dog = kinds(Kind.Animal to 0.7f, Kind.Thing to 0.3f)
        assertEquals(Album.Pets, AlbumRules.decide(dog, Faces.None))
        // A "face" on a dog is the dog's.
        assertEquals(Album.Pets, AlbumRules.decide(dog, Faces(1, 0.2f)))
        val room = kinds(Kind.Thing to 0.8f, Kind.City to 0.2f)
        assertEquals(Album.Things, AlbumRules.decide(room, Faces.None))
        // One or two big faces: a selfie or a portrait; small or many: people.
        assertEquals(Album.Selfies, AlbumRules.decide(room, Faces(1, 0.2f)))
        assertEquals(Album.Selfies, AlbumRules.decide(room, Faces(2, AlbumRules.PORTRAIT_EYES)))
        assertEquals(Album.People, AlbumRules.decide(room, Faces(1, 0.05f)))
        assertEquals(Album.People, AlbumRules.decide(room, Faces(5, 0.2f)))
        // Clothes add up to a person seen from behind.
        assertEquals(Album.People, AlbumRules.decide(kinds(Kind.Person to 0.4f, Kind.Thing to 0.6f), Faces.None))
        // "Thing" counts for less: a 45 % thing loses to a 30 % meal.
        assertEquals(Album.Food, AlbumRules.decide(kinds(Kind.Thing to 0.45f, Kind.Food to 0.3f, Kind.Nature to 0.25f), Faces.None))
        assertEquals(Album.Things, AlbumRules.decide(kinds(Kind.Thing to 0.7f, Kind.Food to 0.3f), Faces.None))
        assertEquals(Album.Nature, AlbumRules.decide(kinds(Kind.Nature to 0.5f, Kind.City to 0.4f, Kind.Thing to 0.1f), Faces.None))
        assertEquals(Album.City, AlbumRules.decide(kinds(Kind.City to 0.5f, Kind.Nature to 0.4f, Kind.Thing to 0.1f), Faces.None))
        // Nothing seen at all: home & things.
        assertEquals(Album.Things, AlbumRules.decide(FloatArray(6), Faces.None))
    }

    @Test fun theModelsScoresAreSummedIntoGroupShares() {
        val groups = intArrayOf(0, 0, 1, 5, 5)
        val scores = byteArrayOf(100, 50, 25, (200).toByte(), 25)
        val k = AlbumRules.kinds(scores, groups)
        assertEquals(150f / 400f, k[Kind.Animal.ordinal], 1e-6f)
        assertEquals(25f / 400f, k[Kind.Food.ordinal], 1e-6f)
        assertEquals(225f / 400f, k[Kind.Thing.ordinal], 1e-6f) // 200 is read as unsigned
        assertEquals(1f, k.sum(), 1e-5f)
        assertEquals(0f, AlbumRules.kinds(ByteArray(5), groups).sum(), 0f)
    }

    // ---------------------------------------------------------------------------------------------
    // Look-alike prints
    // ---------------------------------------------------------------------------------------------

    /** A made-up photo: a sky, a sun and a hill, with [shift] moving the scene and [seed] changing it. */
    private fun scene(seed: Int, w: Int = 640, h: Int = 480, shift: Float = 0f, tint: Int = 0): Bitmap {
        val r = Random(seed)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(Color.rgb(60 + r.nextInt(120) + tint, 120 + r.nextInt(100), 180 + r.nextInt(70)))
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(6) {
            p.color = Color.rgb(r.nextInt(256), r.nextInt(256), r.nextInt(256))
            c.drawCircle(w * r.nextFloat() + shift, h * r.nextFloat(), 40f + r.nextInt(120), p)
            c.drawRect(w * r.nextFloat() + shift, h * r.nextFloat(), w * r.nextFloat() + shift + 120, h * r.nextFloat() + 160, p)
        }
        return b
    }

    private fun jpeg(b: Bitmap, quality: Int, scale: Float = 1f): Bitmap {
        val s = if (scale == 1f) b else Bitmap.createScaledBitmap(b, (b.width * scale).toInt(), (b.height * scale).toInt(), true)
        val out = ByteArrayOutputStream().also { s.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
        return BitmapFactory.decodeByteArray(out, 0, out.size)
    }

    private fun print(b: Bitmap) = dev.nostafobic.prism.photos.PhotoPictures.print(b)

    @Test fun aRecompressedOrResizedCopyLooksAlikeButAnotherPhotoDoesNot() {
        val original = scene(1)
        val (hash, colour) = print(original)
        val (copy, copyColour) = print(jpeg(original, 45, scale = 0.4f))
        val (nudged, _) = print(scene(1, shift = 6f))
        assertTrue("copy ${PhotoPrint.distance(hash, copy)}", PhotoPrint.distance(hash, copy) <= 2)
        assertTrue("burst ${PhotoPrint.distance(hash, nudged)}", PhotoPrint.distance(hash, nudged) <= LookAlikes.MAX_DISTANCE)
        assertTrue(PhotoPrint.coloursClose(colour, copyColour))
        for (seed in 2..12) {
            val other = print(scene(seed)).first
            assertTrue("seed $seed ${PhotoPrint.distance(hash, other)}", PhotoPrint.distance(hash, other) > 12)
        }
    }

    @Test fun lookAlikesGroupTogetherAndScreenshotsAlsoNeedTheirPixels() {
        val a = Print("a", 0b1011L, 0x808080, shot = false)
        val b = Print("b", 0b1111L, 0x828282, shot = false)   // 1 bit from a
        val c = Print("c", 0b111111111L, 0x828282, shot = false) // 5 from b, 6 from a: joins through b
        val far = Print("far", -1L, 0x808080, shot = false)
        val red = Print("red", 0b1011L, 0xFF0000, shot = false) // same shape, other colour
        val s1 = Print("s1", 0L, 0xF0F0F0, shot = true)
        val s2 = Print("s2", 0L, 0xF0F0F0, shot = true)
        val s3 = Print("s3", 1L, 0xF0F0F0, shot = true)
        val asked = mutableListOf<String>()
        val groups = LookAlikes.groups(listOf(a, b, c, far, red, s1, s2, s3)) { x, y -> asked += x.id + y.id; setOf(x.id, y.id) == setOf("s1", "s2") }
        assertEquals(listOf(listOf("a", "b", "c"), listOf("s1", "s2")), groups)
        // Only screenshots ask for their pixels.
        assertTrue(asked.all { it.startsWith("s") })
        // A photo never joins a screenshot.
        assertEquals(emptyList<List<String>>(), LookAlikes.groups(listOf(Print("p", 0L, 0, false), Print("s", 0L, 0, true))))
        val stop = AtomicInteger()
        runCatching { LookAlikes.groups(listOf(a, b, c), checkpoint = { if (stop.incrementAndGet() == 2) throw IllegalStateException("stop") }) }
            .onSuccess { throw AssertionError("not stopped") }
    }

    @Test fun screenshotsNeedNearlyTheSamePixels() {
        val base = IntArray(120 * 240) { (it * 7) % 256 }
        val clock = base.copyOf().also { for (i in 0 until 60) it[i] = 255 - it[i] } // the status bar's clock changed
        val other = base.copyOf().also { for (i in 0 until 2000) it[5000 + i] = 255 - it[5000 + i] } // another message
        assertTrue(PhotoPrint.samePixels(base, clock))
        assertFalse(PhotoPrint.samePixels(base, other))
        assertFalse(PhotoPrint.samePixels(base, IntArray(10)))
    }

    // ---------------------------------------------------------------------------------------------
    // The book and the album list
    // ---------------------------------------------------------------------------------------------

    @Test fun theBookKeepsSortsAndMovesAndReadsBackWhatItWrote() {
        val book = AlbumBook()
        val odd = "/storage/emulated/0/DCIM/100%\tweird\nname.jpg"
        book.put("/a.jpg", Sorted("10|1", Album.Pets, 0x7FFF0000FFFF0001L, 0x123456))
        book.put(odd, Sorted("5|2", Album.Food, -2L, 0xABCDEF))
        book.put("/c.png", Sorted("1|1", Album.Screenshots))
        book.move("/a.jpg", "c1")
        assertEquals("c1", book.albumOf("/a.jpg"))
        assertEquals(mapOf("c1" to 1, "food" to 1, "screenshots" to 1), book.counts())
        val back = AlbumBook.read(book.text())
        assertEquals(3, back.size)
        assertEquals(Sorted("5|2", Album.Food, -2L, 0xABCDEF), back.get(odd))
        assertEquals(Sorted("10|1", Album.Pets, 0x7FFF0000FFFF0001L, 0x123456), back.get("/a.jpg"))
        assertEquals("c1", back.albumOf("/a.jpg"))
        assertFalse(back.get("/c.png")!!.printed)
        // Moving back to where it was sorted undoes the move.
        back.move("/a.jpg", "pets")
        assertEquals(0, back.movedCount())
        // A changed file is sorted again; a gone one is forgotten.
        assertTrue(back.needs(odd, "6|2"))
        assertFalse(back.needs(odd, "5|2"))
        back.move(odd, "c2")
        back.keepOnly(setOf("/a.jpg"))
        assertEquals(setOf("/a.jpg"), back.ids())
        assertEquals(0, back.movedCount())
        // Only prints of pictures that have one; a screenshot's print says so.
        assertEquals(listOf("/a.jpg"), back.prints(listOf("/a.jpg", "/c.png")).map { it.id })
        // Another format (a later PRISM, or a broken file) starts over.
        assertEquals(0, AlbumBook.read("something else\ni\tx").size)
        assertEquals(0, AlbumBook.read(null).size)
        assertEquals(1, AlbumBook.read(AlbumBook.HEADER + "\ni\t/x\t1\tpets\t0\t0\ni\tbroken\nm\tonly-two").size)
    }

    @Test fun albumsCanBeRenamedHiddenAddedAndRemoved() {
        var set = AlbumSet()
        assertEquals(Album.entries.map { it.key }, set.shown())
        assertEquals("Pets & animals", set.label("pets"))
        set = set.rename("pets", "  Our cats  ").show("screenshots", false)
        val (added, key) = set.add("Trip to Sylhet", now = 1000)
        set = added
        assertEquals("Our cats", set.label("pets"))
        assertFalse("screenshots" in set.shown())
        assertEquals(key, set.shown().last())
        assertEquals("Trip to Sylhet", set.label(key))
        // A second album made in the same moment still gets its own key.
        assertNotEquals(key, set.add("Another", now = 1000).second)
        // Names are kept short; built-in albums can't be removed, only hidden.
        assertEquals(AlbumSet.MAX_NAME, set.rename("food", "x".repeat(99)).label("food").length)
        assertEquals(set, set.remove("food"))
        val back = AlbumSet.read(set.json())
        assertEquals(set, back)
        assertEquals(listOf(key), back.custom)
        assertFalse(key in back.remove(key).all())
        assertEquals(AlbumSet(), AlbumSet.read("not json"))
    }

    // ---------------------------------------------------------------------------------------------
    // Sorting
    // ---------------------------------------------------------------------------------------------

    /** Stand-in eyes: red pictures are pets, green nature, blue food; a white dot in the middle is a face. */
    private class FakeEyes(val seen: AtomicInteger = AtomicInteger(), val slow: Long = 0) : PhotoEyes {
        var closed = false
        override fun kinds(picture: Bitmap): FloatArray {
            seen.incrementAndGet()
            if (slow > 0) Thread.sleep(slow)
            val c = picture.getPixel(2, 2)
            val k = FloatArray(6)
            when {
                Color.red(c) > 200 -> k[Kind.Animal.ordinal] = 0.9f
                Color.green(c) > 200 -> k[Kind.Nature.ordinal] = 0.9f
                Color.blue(c) > 200 -> k[Kind.Food.ordinal] = 0.9f
                else -> k[Kind.Thing.ordinal] = 1f
            }
            return k
        }
        override fun faces(picture: Bitmap) = if (picture.getPixel(picture.width / 2, picture.height / 2) == Color.WHITE) Faces(1, 0.2f) else Faces.None
        override fun close() { closed = true }
    }

    private fun flat(color: Int, face: Boolean = false) = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
        eraseColor(color)
        if (face) setPixel(32, 32, Color.WHITE)
    }

    private fun item(id: String, color: Int, stamp: String = "1", face: Boolean = false, path: String = id) =
        PhotoAlbums.Item(id, stamp, path) { flat(color, face) }

    private fun waitDone(side: PhotoAlbums.Side) {
        val shelf = PhotoAlbums.shelf(side)
        val until = System.currentTimeMillis() + 10_000
        while ((shelf.running || shelf.work.value is PhotoAlbums.Work.Sorting) && System.currentTimeMillis() < until) Thread.sleep(10)
        assertFalse("still sorting", shelf.running)
    }

    @Test fun sortingPutsEachPictureInItsAlbumAndOnlyLooksOnceAtEach() {
        val eyes = FakeEyes()
        PhotoAlbums.eyes = { eyes }
        assertFalse(PhotoAlbums.isOn(context, PhotoAlbums.Side.Phone))
        val items = listOf(item("/dog.jpg", Color.RED), item("/hill.jpg", Color.GREEN), item("/soup.jpg", Color.BLUE),
            item("/me.jpg", Color.DKGRAY, face = true), item("/desk.jpg", Color.GRAY),
            item("/Screenshots/s.png", Color.RED), PhotoAlbums.Item("/gone.mp4", "1", "/gone.mp4") { null },
            PhotoAlbums.Item("/Screen recordings/r.mp4", "1", "/Screen recordings/r.mp4") { null })
        PhotoAlbums.sort(context, PhotoAlbums.Side.Phone) { items }
        waitDone(PhotoAlbums.Side.Phone)
        val phone = PhotoAlbums.phone
        assertEquals("pets", phone.albumOf("/dog.jpg"))
        assertEquals("nature", phone.albumOf("/hill.jpg"))
        assertEquals("food", phone.albumOf("/soup.jpg"))
        assertEquals("selfies", phone.albumOf("/me.jpg"))
        assertEquals("things", phone.albumOf("/desk.jpg"))
        assertEquals("screenshots", phone.albumOf("/Screenshots/s.png"))
        // A video with no picture is left out, unless its name already says where it goes.
        assertNull(phone.albumOf("/gone.mp4"))
        assertEquals("screenshots", phone.albumOf("/Screen recordings/r.mp4"))
        assertEquals(PhotoAlbums.Work.Ready(1), phone.work.value)
        assertTrue(eyes.closed)
        assertEquals(5, eyes.seen.get()) // the screenshot isn't looked at by the model
        assertTrue(PhotoAlbums.isOn(context, PhotoAlbums.Side.Phone))

        // Again: only the new and the changed are looked at; the deleted is forgotten.
        val again = FakeEyes()
        PhotoAlbums.eyes = { again }
        PhotoAlbums.sort(context, PhotoAlbums.Side.Phone) {
            items.filter { it.id != "/desk.jpg" }.map { if (it.id == "/hill.jpg") item("/hill.jpg", Color.BLUE, stamp = "2") else it } +
                item("/cat.jpg", Color.RED)
        }
        waitDone(PhotoAlbums.Side.Phone)
        assertEquals(2, again.seen.get())
        assertEquals("food", phone.albumOf("/hill.jpg"))
        assertEquals("pets", phone.albumOf("/cat.jpg"))
        assertNull(phone.albumOf("/desk.jpg"))

        // Saved: a new start reads the same albums back.
        PhotoAlbums.reset()
        PhotoAlbums.load(context)
        assertEquals("pets", PhotoAlbums.phone.albumOf("/cat.jpg"))
        assertEquals(PhotoAlbums.Work.Ready(0), PhotoAlbums.phone.work.value)
        assertEquals(PhotoAlbums.Work.Off, PhotoAlbums.cloud.work.value)
    }

    @Test fun stopEndsSortingAtOnceAndKeepsWhatWasDone() {
        val eyes = FakeEyes(slow = 30)
        PhotoAlbums.eyes = { eyes }
        val items = (1..200).map { item("/p$it.jpg", Color.RED) }
        PhotoAlbums.sort(context, PhotoAlbums.Side.Phone) { items }
        val until = System.currentTimeMillis() + 10_000
        while (eyes.seen.get() < 8 && System.currentTimeMillis() < until) Thread.sleep(5)
        PhotoAlbums.stop(PhotoAlbums.Side.Phone)
        waitDone(PhotoAlbums.Side.Phone)
        val sorted = PhotoAlbums.phone.sortedCount()
        assertTrue("sorted $sorted", sorted in 8..30)
        assertTrue(eyes.closed)
        assertEquals(PhotoAlbums.Work.Ready(200 - sorted), PhotoAlbums.phone.work.value)
        // Kept on the phone too.
        PhotoAlbums.reset(); PhotoAlbums.load(context)
        assertEquals(sorted, PhotoAlbums.phone.sortedCount())
    }

    @Test fun aPhoneThatCantRunTheModelSaysSoAndNewPicturesWaitForTheRefreshGap() {
        PhotoAlbums.eyes = { throw UnsatisfiedLinkError("no libtensorflowlite_jni") }
        PhotoAlbums.sort(context, PhotoAlbums.Side.Phone) { listOf(item("/a.jpg", Color.RED)) }
        waitDone(PhotoAlbums.Side.Phone)
        assertTrue(PhotoAlbums.phone.work.value is PhotoAlbums.Work.Failed)
        // Refresh does nothing while albums are off, or so soon after a run.
        val eyes = FakeEyes()
        PhotoAlbums.eyes = { eyes }
        PhotoAlbums.refresh(context, PhotoAlbums.Side.Cloud) { listOf(item("c1", Color.RED)) }
        PhotoAlbums.refresh(context, PhotoAlbums.Side.Phone) { listOf(item("/a.jpg", Color.RED)) }
        Thread.sleep(100)
        assertEquals(0, eyes.seen.get())
        PhotoAlbums.phone.lastRun = 0
        PhotoAlbums.refresh(context, PhotoAlbums.Side.Phone) { listOf(item("/a.jpg", Color.RED)) }
        waitDone(PhotoAlbums.Side.Phone)
        assertEquals("pets", PhotoAlbums.phone.albumOf("/a.jpg"))
    }

    @Test fun theCloudsAlbumsAreSealedAndForgottenOnSignOut() {
        PhotoAlbums.eyes = { FakeEyes() }
        PhotoAlbums.sort(context, PhotoAlbums.Side.Cloud) { listOf(item("node1", Color.GREEN, path = "Holiday/beach.jpg")) }
        waitDone(PhotoAlbums.Side.Cloud)
        assertEquals("nature", PhotoAlbums.cloud.albumOf("node1"))
        val file = File(context.filesDir, "photos/cloud.sealed")
        assertTrue(file.readText().startsWith("sealed:"))
        assertFalse(File(context.filesDir, "photos/phone.tsv").exists())
        PhotoAlbums.forget(context, PhotoAlbums.Side.Cloud)
        assertFalse(file.exists())
        assertEquals(PhotoAlbums.Work.Off, PhotoAlbums.cloud.work.value)
        assertNull(PhotoAlbums.cloud.albumOf("node1"))
        assertFalse(PhotoAlbums.isOn(context, PhotoAlbums.Side.Cloud))
    }

    @Test fun movingAndTheUsersOwnAlbumsWorkOnBothSides() {
        PhotoAlbums.eyes = { FakeEyes() }
        PhotoAlbums.sort(context, PhotoAlbums.Side.Phone) { listOf(item("/a.jpg", Color.RED), item("/b.jpg", Color.RED)) }
        waitDone(PhotoAlbums.Side.Phone)
        val trip = PhotoAlbums.add(context, "Trip")
        PhotoAlbums.move(context, PhotoAlbums.Side.Phone, listOf("/a.jpg"), trip)
        assertEquals(listOf("/a.jpg"), PhotoAlbums.phone.members(trip))
        assertEquals(listOf("/b.jpg"), PhotoAlbums.phone.members("pets"))
        PhotoAlbums.edit(context) { it.rename(trip, "Trip 2026") }
        Thread.sleep(300) // the move is saved in the background
        PhotoAlbums.reset(); PhotoAlbums.load(context)
        assertEquals("Trip 2026", PhotoAlbums.albums.value.label(trip))
        assertEquals(trip, PhotoAlbums.phone.albumOf("/a.jpg"))
        PhotoAlbums.remove(context, trip)
        assertEquals("pets", PhotoAlbums.phone.albumOf("/a.jpg"))
        assertFalse(trip in PhotoAlbums.albums.value.all())
    }

    @Test fun lookAlikesComeFromTheSortedPrints() = runBlocking {
        PhotoAlbums.eyes = { FakeEyes() }
        val one = scene(1)
        val pictures = mapOf("/a.jpg" to one, "/a-copy.jpg" to jpeg(one, 40, 0.5f), "/b.jpg" to scene(2),
            "/Screenshots/1.png" to flat(Color.LTGRAY), "/Screenshots/2.png" to flat(Color.LTGRAY),
            "/Screenshots/3.png" to flat(Color.LTGRAY).apply { for (x in 0 until 64) for (y in 20 until 40) setPixel(x, y, Color.BLACK) })
        PhotoAlbums.sort(context, PhotoAlbums.Side.Phone) { pictures.map { (id, b) -> PhotoAlbums.Item(id, "1", id) { b } } }
        waitDone(PhotoAlbums.Side.Phone)
        val groups = PhotoAlbums.lookAlikes(PhotoAlbums.Side.Phone, pictures.keys) { pictures[it] }
        assertEquals(setOf(setOf("/a.jpg", "/a-copy.jpg"), setOf("/Screenshots/1.png", "/Screenshots/2.png")), groups.map { it.toSet() }.toSet())
    }
}
