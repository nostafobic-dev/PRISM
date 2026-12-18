package dev.nostafobic.qefto

import dev.nostafobic.qefto.cloud.CameraBackup
import dev.nostafobic.qefto.files.FileKind
import dev.nostafobic.qefto.files.FileSort
import dev.nostafobic.qefto.files.PhoneFile
import dev.nostafobic.qefto.files.PhoneFiles
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.random.Random

/** The Files side's logic (N-41): kinds, sorting, duplicates by content, and folder backup keys. */
@RunWith(RobolectricTestRunner::class)
class FilesTest {
    @get:Rule val temp = TemporaryFolder()

    private fun file(name: String, size: Long = 1, modified: Long = 0, folder: Boolean = false) = PhoneFile("/x/$name", name, size, modified, folder)

    @Test fun kindsFromNames() {
        assertEquals(FileKind.Image, PhoneFiles.kind("a.JPG", "image/jpeg"))
        assertEquals(FileKind.Video, PhoneFiles.kind("clip.mp4", "video/mp4"))
        assertEquals(FileKind.Apk, PhoneFiles.kind("app.apk"))
        assertEquals(FileKind.Apk, PhoneFiles.kind("bundle.apks"))
        assertEquals(FileKind.Archive, PhoneFiles.kind("backup.7z"))
        assertEquals(FileKind.Document, PhoneFiles.kind("notes.pdf"))
        assertEquals(FileKind.Other, PhoneFiles.kind("data.bin"))
    }

    @Test fun sortKeysRoundTrip() {
        assertEquals(FileSort("size", true), FileSort.of("-size"))
        assertEquals("-date", FileSort.of("-date").key)
        assertEquals(FileSort("name", false), FileSort.of("whatever"))
    }

    @Test fun foldersStayOnTopWhicheverWayFilesSort() {
        val list = listOf(file("b.txt", 5), file("Zeta", folder = true), file("a.txt", 50), file("alpha", folder = true))
        assertEquals(listOf("alpha", "Zeta", "a.txt", "b.txt"), PhoneFiles.sorted(list, FileSort("name")).map { it.name })
        assertEquals(listOf("Zeta", "alpha", "a.txt", "b.txt"), PhoneFiles.sorted(list, FileSort("size", true)).map { it.name })
    }

    @Test fun duplicatesAreFoundByContentNotByName() = runBlocking {
        val bytes = Random(7).nextBytes(300_000)
        val one = temp.newFile("photo.jpg").apply { writeBytes(bytes) }
        val two = temp.newFile("copy of photo.jpg").apply { writeBytes(bytes) }
        // Same size, same first and last 64 KB, different middle: only the full hash can tell them apart.
        val trick = temp.newFile("photo-edited.jpg").apply { writeBytes(bytes.copyOf().also { it[150_000] = (it[150_000] + 1).toByte() }) }
        val other = temp.newFile("other.jpg").apply { writeBytes(Random(9).nextBytes(1234)) }
        val files = listOf(one, two, trick, other).map { PhoneFile(it.path, it.name, it.length(), it.lastModified(), false) }
        val groups = PhoneFiles.identical(files)
        assertEquals(1, groups.size)
        assertEquals(setOf(one.path, two.path), groups.single().map { it.path }.toSet())
    }

    @Test fun folderBackupKeysFollowTheFileAndSkipHiddenOnes() {
        val folder = temp.newFolder("Notes")
        File(folder, "a.txt").writeText("hello")
        File(folder, "sub").mkdirs(); File(folder, "sub/b.txt").writeText("world")
        File(folder, ".hidden").writeText("x")
        File(folder, ".cache").mkdirs(); File(folder, ".cache/c.txt").writeText("y")
        val files = CameraBackup.walk(folder)
        assertEquals(setOf("a.txt", "b.txt"), files.map { it.name }.toSet())
        val key = CameraBackup.folderKey(folder, File(folder, "sub/b.txt"))
        assertTrue(key, key.startsWith("dir:Notes/sub/b.txt:5:"))
    }
}
