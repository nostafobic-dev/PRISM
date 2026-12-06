package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import dev.nostafobic.prism.cloud.CloudIndex
import dev.nostafobic.prism.cloud.CloudOp
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.GlassTab
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.ToastState
import dev.nostafobic.prism.photos.PhotoAlbums
import dev.nostafobic.prism.ui.shell.Destination
import dev.nostafobic.prism.ui.shell.PrismScaffold
import dev.nostafobic.prism.ui.shell.Side
import dev.nostafobic.prism.ui.shell.TitleCollapse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * beta77 (owner: "sorts photos by many kinds … to our cloud and files side", N-170): the Albums section on the Files
 * home (off, sorting, sorted), an album's page, Move to album with a new album, Edit albums, Clean › Look-alikes and
 * the Cloud's albums. The image model is replaced by [FakeEyes]; Android's media index by [FakeMedia].
 * Pictures: app/build/screenshots/beta77-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta77Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val root get() = Environment.getExternalStorageDirectory()

    @Before fun fresh() {
        PhotoAlbums.reset()
        PhotoAlbums.eyes = { FakeEyes() }
        PhotoAlbums.sealer = { _ -> { bytes: ByteArray -> String(bytes) } to { text: String -> text.toByteArray() } }
        val context = compose.activity
        File(context.filesDir, "photos").deleteRecursively()
        context.getSharedPreferences(PhotoAlbums.PREFS, 0).edit().clear().commit()
        FakeMedia.rows.clear()
        Robolectric.buildContentProvider(FakeMedia::class.java).create("media")
        warmPictureDecoding(context.cacheDir)
    }

    @After fun done() {
        PhotoAlbums.reset()
        dev.nostafobic.prism.files.PhoneFiles.accessCheck = { android.os.Environment.isExternalStorageManager() }
    }

    /** A made-up photo: [color] fills it (the stand-in eyes read the corner), with shapes, and a face in the middle if asked. */
    private fun photo(path: String, color: Int, face: Boolean = false, png: Boolean = false, modified: Long = System.currentTimeMillis(),
        shapes: Int = path.hashCode()): File {
        val b = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(color)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = kotlin.random.Random(shapes)
        p.color = Color.argb(90, 0, 0, 0)
        repeat(3) {
            c.drawCircle(160f + r.nextFloat() * 400f, 120f + r.nextFloat() * 300f, 50f + r.nextFloat() * 90f, p)
            c.drawRect(r.nextFloat() * 500f, 260f + r.nextFloat() * 120f, r.nextFloat() * 500f + 140f, 470f, p)
        }
        if (face) { p.color = Color.WHITE; c.drawCircle(320f, 240f, 70f, p) }
        val file = File(root, path).apply { parentFile!!.mkdirs() }
        file.outputStream().use { b.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 90, it) }
        FakeMedia.rows += FakeMedia.Row(file, if (png) "image/png" else "image/jpeg", modified)
        return file
    }

    private fun phonePhotos() {
        val now = System.currentTimeMillis()
        photo("DCIM/Camera/dog.jpg", Color.rgb(230, 40, 40), modified = now - 1000, shapes = 7)
        // The same photo saved again, smaller: a look-alike, not an identical file.
        photo("DCIM/Camera/dog-again.jpg", Color.rgb(230, 40, 40), modified = now - 2000, shapes = 7, png = true)
        photo("DCIM/Camera/cat.jpg", Color.rgb(240, 60, 30), modified = now - 3000)
        photo("DCIM/Camera/hill.jpg", Color.rgb(40, 220, 60), modified = now - 4000)
        photo("DCIM/Camera/soup.jpg", Color.rgb(30, 60, 230), modified = now - 5000)
        photo("DCIM/Camera/me.jpg", Color.rgb(120, 110, 100), face = true, modified = now - 6000)
        photo("DCIM/Camera/desk.jpg", Color.rgb(150, 150, 150), modified = now - 7000)
        photo("Pictures/Screenshots/Screenshot_1.png", Color.rgb(235, 235, 240), png = true, modified = now - 8000)
    }

    private fun shot(name: String) {
        // Robolectric's clock hardly moves, so a page's fade-in waits on a delay only the test clock can pass.
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitFor(text: String) = compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun waitSorted(side: PhotoAlbums.Side = PhotoAlbums.Side.Phone) {
        compose.waitUntil(15_000) { PhotoAlbums.shelf(side).let { !it.running && it.work.value is PhotoAlbums.Work.Ready } }
        compose.waitForIdle()
    }

    private fun browser(prefs: Preferences = Preferences()) = compose.setContent {
        PrismTheme(spectrum = true, glass = GlassStyle()) {
            PrismScaffold(Side.Files, Destination.Files, listOf(GlassTab("files", "Browse", R.drawable.ic_folder)), {}, ToastState(), TitleCollapse(), {}, {}) { _ ->
                PhoneBrowser(prefs, "Browse", "Everything on this phone, by kind and by folder.")
            }
        }
    }

    @Test fun theFilesHomeOffersSortingThenShowsTheAlbums() {
        phonePhotos()
        browser()
        waitFor("Sort into albums")
        compose.onNodeWithText("Sort photos").performScrollTo()
        shot("beta77-files-albums-off")
        assertFalse(PhotoAlbums.isOn(compose.activity, PhotoAlbums.Side.Phone))
        compose.onNodeWithText("Sort photos").performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitSorted()
        waitFor("Pets & animals")
        listOf("Pets & animals", "Nature & travel", "Food & drinks", "Selfies & portraits", "Home & things", "Screenshots").forEach {
            compose.onNodeWithText(it).assertExists()
        }
        // Empty albums aren't shown.
        compose.onNodeWithText("People").assertDoesNotExist()
        compose.onNodeWithText("City & places").assertDoesNotExist()
        compose.onNodeWithText("3 items").assertExists() // the three animals
        compose.onNodeWithText("Screenshots").performScrollTo()
        shot("beta77-files-albums")
        val phone = PhotoAlbums.phone
        assertEquals("pets", phone.albumOf(File(root, "DCIM/Camera/dog.jpg").path))
        assertEquals("selfies", phone.albumOf(File(root, "DCIM/Camera/me.jpg").path))
        assertEquals("screenshots", phone.albumOf(File(root, "Pictures/Screenshots/Screenshot_1.png").path))
        assertTrue(PhotoAlbums.isOn(compose.activity, PhotoAlbums.Side.Phone))
    }

    @Test fun sortingShowsRealProgressAndStopKeepsWhatWasDone() {
        val now = System.currentTimeMillis()
        repeat(40) { photo("DCIM/Camera/p$it.jpg", Color.rgb(40, 220, 60), modified = now - it * 1000L) }
        val eyes = FakeEyes(slow = 120)
        PhotoAlbums.eyes = { eyes }
        browser()
        waitFor("Sort photos")
        compose.onNodeWithText("Sort photos").performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(15_000) { (PhotoAlbums.phone.work.value as? PhotoAlbums.Work.Sorting)?.done?.let { it >= 6 } == true }
        waitFor("Sorting photos")
        compose.onNodeWithText("Sorting photos").performScrollTo()
        compose.onAllNodesWithText(" of 40", substring = true).fetchSemanticsNodes().isNotEmpty().let(::assertTrue)
        shot("beta77-files-sorting")
        compose.onNodeWithText("Stop").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitSorted()
        val sorted = PhotoAlbums.phone.sortedCount()
        assertTrue("sorted $sorted", sorted in 6..39)
        assertTrue(eyes.closed)
        waitFor("${40 - sorted} items not in an album yet")
        // Sort now carries on with the rest only.
        PhotoAlbums.eyes = { FakeEyes() }
        compose.onNodeWithText("Sort now").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitSorted()
        assertEquals(40, PhotoAlbums.phone.sortedCount())
        compose.onNodeWithText("Sort now").assertDoesNotExist()
    }

    @Test fun anAlbumOpensAsAGridAndPhotosMoveToANewAlbum() {
        phonePhotos()
        browser()
        waitFor("Sort photos")
        compose.onNodeWithText("Sort photos").performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitSorted()
        waitFor("Pets & animals")
        compose.onNodeWithText("Pets & animals").performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription("dog.jpg").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("3 items", substring = true).fetchSemanticsNodes().isNotEmpty().let(::assertTrue)
        shot("beta77-album-page")
        // Select one, then More → Move to album → New album….
        compose.onNodeWithText("Select").performClick()
        compose.onNodeWithContentDescription("cat.jpg", substring = true).performClick()
        compose.onNodeWithText("1 selected").assertExists()
        compose.onNodeWithText("More").performClick()
        waitFor("Move to album")
        compose.onNodeWithText("Move to album").performClick()
        waitFor("New album…")
        shot("beta77-move-to-album")
        compose.onNodeWithText("Food & drinks").assertExists()
        compose.onNodeWithText("Pets & animals").assertExists() // the page title; the menu leaves the current album out
        compose.onNodeWithText("New album…").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Trip to Sylhet")
        compose.onNodeWithText("Create").performClick()
        compose.waitForIdle()
        val cat = File(root, "DCIM/Camera/cat.jpg").path
        val trip = PhotoAlbums.albums.value.custom.single()
        assertEquals("Trip to Sylhet", PhotoAlbums.albums.value.label(trip))
        assertEquals(trip, PhotoAlbums.phone.albumOf(cat))
        // It leaves this album's page as the album list changes.
        compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription("cat.jpg", substring = true).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithContentDescription("dog.jpg", substring = true).assertExists()
    }

    @Test fun editAlbumsRenamesHidesAndRemovesTheUsersOwn() {
        phonePhotos()
        browser()
        waitFor("Sort photos")
        compose.onNodeWithText("Sort photos").performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitSorted()
        val own = PhotoAlbums.add(compose.activity, "Receipts")
        compose.onNodeWithContentDescription("Edit albums").performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitFor("Edit albums")
        compose.onNodeWithText("Receipts").assertExists()
        shot("beta77-edit-albums")
        compose.onNodeWithContentDescription("Rename Food & drinks").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Food & drinks at home")
        compose.onNodeWithText("Rename").performClick()
        compose.waitForIdle()
        assertEquals("Food & drinks at home", PhotoAlbums.albums.value.label("food"))
        compose.onNodeWithContentDescription("Show Screenshots").performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue("screenshots" in PhotoAlbums.albums.value.hidden)
        compose.onNodeWithText("Hidden · 1 item").assertExists()
        compose.onNodeWithContentDescription("Remove Receipts").performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.onNodeWithText("Remove").performClick()
        compose.waitForIdle()
        assertFalse(own in PhotoAlbums.albums.value.all())
        // Back on the home: the renamed album shows, the hidden one doesn't.
        compose.activity.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        waitFor("Food & drinks at home")
        compose.onNodeWithText("Screenshots").assertDoesNotExist()
    }

    @Test fun cleanFindsLookAlikesAndKeepsTheBiggestOfEach() {
        phonePhotos()
        // "All files access", as the owner's phone has it.
        dev.nostafobic.prism.files.PhoneFiles.accessCheck = { true }
        assertTrue(dev.nostafobic.prism.files.PhoneFiles.granted)
        compose.setContent {
            PrismTheme(spectrum = true, glass = GlassStyle()) {
                PrismScaffold(Side.Files, Destination.FilesClean, listOf(GlassTab("clean", "Clean", R.drawable.ic_clean)), {}, ToastState(), TitleCollapse(), {}, {}) { _ ->
                    FilesScreen(GrabStore.get(compose.activity), Preferences(), Destination.FilesClean) {}
                }
            }
        }
        compose.onNodeWithText("Look-alikes").performClick()
        waitFor("Look-alike photos")
        compose.onNodeWithText("PRISM finds look-alikes while it sorts photos into albums, on this phone.").assertExists()
        compose.onNodeWithText("Sort photos").performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitSorted()
        waitFor("Find look-alikes")
        compose.onNodeWithText("Find look-alikes").performClick()
        waitFor("2 look-alikes", substring = true)
        shot("beta77-look-alikes")
        // dog.jpg and dog-again.jpg are the same picture; the smaller is picked to delete.
        val dog = File(root, "DCIM/Camera/dog.jpg")
        val again = File(root, "DCIM/Camera/dog-again.jpg")
        compose.onNodeWithText("Delete 1").performClick()
        compose.onNodeWithText("Delete").performClick()
        compose.waitUntil(10_000) { !dog.exists() || !again.exists() }
        assertTrue(dog.exists() != again.exists())
        waitFor("No look-alikes")
    }

    private fun waitFor(text: String, substring: Boolean) =
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }

    @Test fun theCloudSortsItsPhotosAndVideosFromPreviewsAndShowsItsAlbums() {
        val index = CloudIndex()
        index.apply(CloudOp.MakeFolder("f1", CloudIndex.ROOT, "Holiday", true), 1)
        index.apply(CloudOp.MakeFolder("f2", CloudIndex.ROOT, "Screenshots", true), 2)
        fun file(id: String, parent: String, name: String, mime: String, thumb: Long?, n: Long) =
            index.apply(CloudOp.AddFile(id, parent, name, 1000 + n, mime, 0, "sha$id", true, null, listOf(n), thumb = thumb), n)
        file("a", "f1", "beach.jpg", "image/jpeg", 50, 3)
        file("b", "f1", "boat.mp4", "video/mp4", 51, 4)
        file("c", "f2", "home.png", "image/png", null, 5)
        file("d", CloudIndex.ROOT, "notes.pdf", "application/pdf", null, 6)
        file("e", CloudIndex.ROOT, "song.mp3", "audio/mpeg", null, 7)
        val asked = mutableListOf<String>()
        val items = PhotoAlbums.cloudItems(index) { asked += it.id; null }.associateBy { it.id }
        // Photos and videos only; the folder path counts for the name rules; the file's checksum is its version.
        assertEquals(setOf("a", "b", "c"), items.keys)
        assertEquals("Screenshots/home.png", items.getValue("c").path)
        assertEquals("Holiday/beach.jpg", items.getValue("a").path)
        assertEquals("shaa", items.getValue("a").stamp)
        // Only files with a stored preview ask for it.
        kotlinx.coroutines.runBlocking { items.values.forEach { it.picture() } }
        assertEquals(listOf("a", "b"), asked.sorted())
        assertTrue(PhotoAlbums.cloudItems(null) { null }.isEmpty())
        // Sorted with stand-in previews (the real ones come from Telegram): a screenshot by its folder even without one.
        PhotoAlbums.sort(compose.activity, PhotoAlbums.Side.Cloud) {
            listOf(PhotoAlbums.Item("a", "shaa", "Holiday/beach.jpg") { Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) } },
                PhotoAlbums.Item("b", "shab", "Holiday/boat.mp4") { Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) } },
                items.getValue("c"))
        }
        waitSorted(PhotoAlbums.Side.Cloud)
        assertEquals("nature", PhotoAlbums.cloud.albumOf("a"))
        assertEquals("pets", PhotoAlbums.cloud.albumOf("b"))
        assertEquals("screenshots", PhotoAlbums.cloud.albumOf("c"))
        assertNull(PhotoAlbums.phone.albumOf("a"))
        // Signing out of the cloud forgets its albums.
        PhotoAlbums.forget(compose.activity, PhotoAlbums.Side.Cloud)
        assertNull(PhotoAlbums.cloud.albumOf("a"))

        // The Cloud home's Albums section (the shared one), with covers.
        fun cover(color: Int) = Bitmap.createBitmap(160, 120, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        val cards = listOf(AlbumCard("nature", "Nature & travel", 214, "n") { cover(Color.rgb(60, 140, 90)) },
            AlbumCard("people", "People", 96, "p") { cover(Color.rgb(170, 120, 100)) },
            AlbumCard("food", "Food & drinks", 41, "f") { cover(Color.rgb(200, 120, 40)) },
            AlbumCard("screenshots", "Screenshots", 388, "s", null))
        compose.setContent {
            PrismTheme(spectrum = true, glass = GlassStyle()) {
                PrismScaffold(Side.Cloud, Destination.Cloud, listOf(GlassTab("cloud", "Files", R.drawable.ic_cloud)), {}, ToastState(), TitleCollapse(), {}, {}) { _ ->
                    CloudHomeContent("ISeeBlueZz", 128, 6, "2.4 GB", mapOf("photos" to (402 to 900_000_000L)), emptyList(),
                        {}, {}, {}, {}, {}, albums = {
                            AlbumsSection(PhotoAlbums.Work.Ready(3), cards, "in your cloud", {}, {}, {}, {})
                        })
                }
            }
        }
        waitFor("Nature & travel")
        compose.onNodeWithText("Screenshots").performScrollTo()
        compose.onNodeWithText("3 items not in an album yet").assertExists()
        shot("beta77-cloud-albums")
    }
}
