// Removed from app/src/test/java/dev/nostafobic/prism/Beta79Test.kt in beta94 (see README.md). Not compiled.
// It sat inside class Beta79Test (Robolectric); it only needs CloudIndex, CloudOp and cloudDuplicates.

    @Test fun theCloudsDuplicatesAreFilesWithTheSameChecksum() {
        val index = CloudIndex()
        index.apply(CloudOp.MakeFolder("f", CloudIndex.ROOT, "Holiday", true), 1)
        fun file(id: String, parent: String, name: String, size: Long, sha: String, n: Long) =
            index.apply(CloudOp.AddFile(id, parent, name, size, "image/jpeg", 0, sha, true, null, listOf(n), at = n), n)
        file("a", CloudIndex.ROOT, "beach.jpg", 5000, "s1", 2)
        file("b", "f", "beach (1).jpg", 5000, "s1", 3)
        file("c", "f", "beach copy.jpg", 5000, "s1", 4)
        file("d", CloudIndex.ROOT, "song.mp3", 9000, "s2", 5)
        file("e", "f", "song.mp3", 9000, "s2", 6)
        file("x", CloudIndex.ROOT, "other.jpg", 5000, "s3", 7)
        file("z", CloudIndex.ROOT, "empty.txt", 0, "", 8)
        val groups = cloudDuplicates(index.all())
        // Biggest waste first; each group two or more of the same content; files without a checksum are left out.
        assertEquals(listOf(setOf("a", "b", "c"), setOf("d", "e")), groups.map { g -> g.map { it.id }.toSet() })
    }

