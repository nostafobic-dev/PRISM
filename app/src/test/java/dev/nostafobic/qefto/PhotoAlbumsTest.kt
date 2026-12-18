package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import dev.nostafobic.qefto.photos.Album
import dev.nostafobic.qefto.photos.AlbumBook
import dev.nostafobic.qefto.photos.AlbumRules
import dev.nostafobic.qefto.photos.AlbumSet
import dev.nostafobic.qefto.photos.Faces
import dev.nostafobic.qefto.photos.Kind
import dev.nostafobic.qefto.photos.PhotoAlbums
import dev.nostafobic.qefto.photos.Sorted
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
        warmPictureDecoding(context.cacheDir)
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
        assertEquals(mapOf("animal" to 398, "food" to 74, "nature" to 72, "city" to 81, "person" to 51, "document" to 9, "thing" to 315), counts)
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
        // beta79 (owner: an admit card went into Food through "menu"): pages are documents.
        assertEquals("document", lines[labels.indexOf("menu")])
        assertEquals("document", lines[labels.indexOf("web site")])
        assertEquals("document", lines[labels.indexOf("envelope")])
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
        assertEquals(Album.Things, AlbumRules.decide(FloatArray(Kind.entries.size), Faces.None))
        // beta79: a page (an admit card, an ID) is a document even with a small portrait on it; a little "page" isn't.
        val admit = kinds(Kind.Document to 0.94f, Kind.Thing to 0.06f)
        assertEquals(Album.Documents, AlbumRules.decide(admit, Faces(1, 0.05f)))
        assertEquals(Album.Documents, AlbumRules.decide(admit, Faces.None))
        assertEquals(Album.Food, AlbumRules.decide(kinds(Kind.Food to 0.5f, Kind.Document to 0.4f, Kind.Thing to 0.1f), Faces.None))
        assertEquals(Album.Documents, AlbumRules.decide(kinds(Kind.Document to 0.45f, Kind.Thing to 0.5f, Kind.Food to 0.05f), Faces.None))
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
        // beta79: a picture's folder path is kept (for albums filled from folders) and read back; old lines without it still read.
        back.put("cloud-id", Sorted("1", Album.Nature, path = "Holiday/Day 1/beach.jpg"))
        val withPath = AlbumBook.read(back.text())
        assertEquals("Holiday/Day 1/beach.jpg", withPath.get("cloud-id")!!.path)
        val rule: (String) -> String? = { path -> if (path.startsWith("Holiday/")) "trip" else null }
        assertEquals("trip", withPath.albumOf("cloud-id", rule))
        assertEquals("nature", withPath.albumOf("cloud-id"))
        assertEquals(listOf("cloud-id"), withPath.members("trip", rule))
        // Sort again forgets what was sorted, never where you moved things.
        withPath.move("cloud-id", "c9")
        withPath.clearSorted()
        assertEquals(0, withPath.size)
        assertEquals(1, withPath.movedCount())
        // Another format (a later QEFTO, or a broken file) starts over.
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
        // beta79: your own albums can be filled from folders, phone and cloud kept apart; the deepest folder wins.
        var fed = set.toggleFolder(key, "phone:/storage/emulated/0/DCIM/Trip").toggleFolder(key, "cloud:Holiday")
        val (withTwo, inner) = fed.add("Day one", now = 2000)
        fed = withTwo.toggleFolder(inner, "phone:/storage/emulated/0/DCIM/Trip/Day 1")
        assertEquals(key, fed.folderAlbum("phone", "/storage/emulated/0/DCIM/Trip/a.jpg"))
        assertEquals(inner, fed.folderAlbum("phone", "/storage/emulated/0/DCIM/Trip/Day 1/b.jpg"))
        assertEquals(null, fed.folderAlbum("phone", "/storage/emulated/0/DCIM/Tripod/c.jpg"))
        assertEquals(key, fed.folderAlbum("cloud", "Holiday/x.jpg"))
        assertEquals(null, fed.folderAlbum("cloud", "/storage/emulated/0/DCIM/Trip/a.jpg"))
        assertEquals(fed, AlbumSet.read(fed.json()))
        // Choosing a folder again takes it away; removing the album drops its folders; built-in albums take none.
        assertEquals(null, fed.toggleFolder(key, "cloud:Holiday").folderAlbum("cloud", "Holiday/x.jpg"))
        assertFalse(key in fed.remove(key).folders)
        assertEquals(fed, fed.toggleFolder("food", "phone:/x"))
    }

    // ---------------------------------------------------------------------------------------------
    // Sorting
    // ---------------------------------------------------------------------------------------------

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


    @Test fun sortAgainKeepsMovesAndNewRulesSortEverythingAgainOnce() {
        PhotoAlbums.eyes = { FakeEyes() }
        val items = listOf(item("/a.jpg", Color.RED), item("/b.jpg", Color.GREEN))
        PhotoAlbums.sort(context, PhotoAlbums.Side.Phone) { items }
        waitDone(PhotoAlbums.Side.Phone)
        PhotoAlbums.move(context, PhotoAlbums.Side.Phone, listOf("/a.jpg"), "food")
        val eyes = FakeEyes()
        PhotoAlbums.eyes = { eyes }
        PhotoAlbums.sortAgain(context, PhotoAlbums.Side.Phone) { items }
        val until = System.currentTimeMillis() + 10_000
        while (eyes.seen.get() < 2 && System.currentTimeMillis() < until) Thread.sleep(10)
        waitDone(PhotoAlbums.Side.Phone)
        assertEquals("both looked at again", 2, eyes.seen.get())
        assertEquals("food", PhotoAlbums.phone.albumOf("/a.jpg"))
        assertEquals("nature", PhotoAlbums.phone.albumOf("/b.jpg"))
        // A book saved under beta77's rules is sorted again once (photos only, documents), moves kept.
        Thread.sleep(200)
        context.getSharedPreferences(PhotoAlbums.PREFS, 0).edit().putInt("rules", 1).commit()
        PhotoAlbums.reset(); PhotoAlbums.load(context)
        assertEquals(0, PhotoAlbums.phone.sortedCount())
        assertEquals("food", PhotoAlbums.phone.albumOf("/a.jpg"))
        PhotoAlbums.reset(); PhotoAlbums.load(context)
        assertEquals(2, context.getSharedPreferences(PhotoAlbums.PREFS, 0).getInt("rules", 0))
    }

    @Test fun onlyPhotosAreSortedOnTheCloudSide() {
        val index = dev.nostafobic.qefto.cloud.CloudIndex()
        index.apply(dev.nostafobic.qefto.cloud.CloudOp.AddFile("p", dev.nostafobic.qefto.cloud.CloudIndex.ROOT, "a.jpg", 10, "image/jpeg", 0, "s1", true, null, listOf(1L), thumb = 5), 1)
        index.apply(dev.nostafobic.qefto.cloud.CloudOp.AddFile("v", dev.nostafobic.qefto.cloud.CloudIndex.ROOT, "b.mp4", 10, "video/mp4", 0, "s2", true, null, listOf(2L), thumb = 6), 2)
        assertEquals(listOf("p"), PhotoAlbums.cloudItems(index) { null }.map { it.id })
    }
}
