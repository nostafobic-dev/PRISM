package dev.nostafobic.prism

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import dev.nostafobic.prism.cloud.CloudIndex
import dev.nostafobic.prism.cloud.CloudOp
import dev.nostafobic.prism.photos.Album
import dev.nostafobic.prism.photos.AlbumBook
import dev.nostafobic.prism.photos.Sorted
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * rc2: the owner's item-1 look-alike loopholes. A: folders in a selection are no longer skipped (Share, Move to the
 * Safe on Files; Save and Share on Cloud). B: an album's pictures can leave it without being deleted. C: a selection
 * drops what's no longer listed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Rc2Test {
    @get:Rule val compose = createComposeRule()
    @get:Rule val temp = TemporaryFolder()

    @Test fun aPhoneFolderSharesWhatIsInsideIt() {
        val trip = temp.newFolder("Trip")
        java.io.File(trip, "a.jpg").writeText("a")
        java.io.File(trip, "Day 2").mkdir(); java.io.File(trip, "Day 2/b.jpg").writeText("b")
        java.io.File(trip, ".hidden").mkdir(); java.io.File(trip, ".hidden/c.jpg").writeText("c")
        java.io.File(trip, ".nomedia").writeText("")
        val loose = temp.newFile("note.txt")
        val got = phoneFilesOf(listOf(trip, loose, java.io.File(trip, "a.jpg"))).map { it.relativeTo(temp.root).path }.sorted()
        assertEquals(listOf("Trip/Day 2/b.jpg", "Trip/a.jpg", "note.txt"), got)
    }

    @Test fun aCloudFolderSavesItsFilesWithTheirFolders() {
        val index = CloudIndex()
        index.apply(CloudOp.MakeFolder("trip", CloudIndex.ROOT, "Trip", true), 1)
        index.apply(CloudOp.MakeFolder("day2", "trip", "Day 2", true), 2)
        index.apply(CloudOp.AddFile("a", "trip", "a.jpg", 10, "image/jpeg", 0, "", false, null, listOf(5)), 3)
        index.apply(CloudOp.AddFile("b", "day2", "b.jpg", 10, "image/jpeg", 0, "", false, null, listOf(6)), 4)
        index.apply(CloudOp.AddFile("n", CloudIndex.ROOT, "note.txt", 3, "text/plain", 0, "", false, null, listOf(7)), 5)
        val picks = listOf(index.get("trip")!!, index.get("n")!!, index.get("b")!!)
        val got = cloudFilesOf(index, picks).associate { (node, inside) -> node.name to inside }
        assertEquals(mapOf("a.jpg" to listOf("Trip"), "b.jpg" to listOf("Trip", "Day 2"), "note.txt" to emptyList<String>()), got)
        assertEquals("each file once, even picked twice", 3, cloudFilesOf(index, picks).size)
    }

    @Test fun aSavedFoldersPathCantClimbOut() {
        assertEquals(listOf("Trip", "Day 2"), GrabFiles.insideParts(listOf("Trip", "", "Day 2")))
        assertEquals(listOf("secret"), GrabFiles.insideParts(listOf("..", ".", "../../secret")))
        assertTrue(GrabFiles.insideParts(listOf("a/b", "c\\d")).none { '/' in it || '\\' in it })
    }

    @Test fun aPictureLeavesItsAlbumAndStays() {
        val book = AlbumBook()
        book.put("/p/1.jpg", Sorted("s", Album.Food, path = "/p/1.jpg"))
        book.put("/p/2.jpg", Sorted("s", Album.Food, path = "/p/2.jpg"))
        book.remove("/p/1.jpg")
        assertEquals(AlbumBook.NONE, book.albumOf("/p/1.jpg"))
        assertEquals(listOf("/p/2.jpg"), book.members("food"))
        // An album fed by its folder doesn't pull it back, and it survives being saved.
        val rule: (String) -> String? = { "c1" }
        assertEquals(AlbumBook.NONE, book.albumOf("/p/1.jpg", rule))
        val again = AlbumBook.read(book.text())
        assertEquals(AlbumBook.NONE, again.albumOf("/p/1.jpg"))
        assertTrue("still known (Move to album can put it back)", "/p/1.jpg" in again.ids())
        again.move("/p/1.jpg", "food")
        assertEquals("food", again.albumOf("/p/1.jpg"))
        assertFalse(AlbumBook.NONE in dev.nostafobic.prism.photos.AlbumSet().all())
    }

    @Test fun aSelectionDropsWhatIsGone() {
        val selected = mutableStateListOf("a", "b", "c")
        val present = mutableStateOf<List<String>?>(listOf("a", "b", "c", "d"))
        compose.setContent { PruneSelection(selected, present.value) }
        compose.waitForIdle()
        assertEquals(listOf("a", "b", "c"), selected.toList())
        present.value = null // loading: nothing is dropped
        compose.waitForIdle()
        assertEquals(3, selected.size)
        present.value = listOf("a", "c", "d") // b deleted elsewhere
        compose.waitForIdle()
        assertEquals(listOf("a", "c"), selected.toList())
        assertNull(selected.firstOrNull { it == "b" })
    }
}
