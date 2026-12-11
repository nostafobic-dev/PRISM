# Cloud duplicates (removed in beta94)

**What it was:** Cloud → Places → Duplicates (beta79). It listed files in the cloud with exactly the same content,
found from the SHA-256 PRISM stores with every file, picked every copy but the oldest, and deleted the picks.

**Why it went (owner, 2026-12-11):** "Remove the duplicate option from cloud → Places, as PRISM already checks it before
upload, there is no need of this option." An upload whose content is already in the cloud is skipped (beta18,
`Cloud.alreadyThere`), so new copies don't appear.

**Files here:**

- `CloudDuplicates.kt`: the `CloudDuplicates` page and `cloudDuplicates()` (from `CloudScreen.kt`), and the
  `DUPLICATES` place name (from `AlbumsUi.kt`).
- `CloudDuplicatesTest.kt`: `theCloudsDuplicatesAreFilesWithTheSameChecksum` (from `Beta79Test`).

**To put it back:**

1. Paste `CloudDuplicates` and `cloudDuplicates` back into `CloudScreen.kt` (above `MoveAcross`'s comment) and the
   `DUPLICATES` constant into `AlbumsUi.kt` (next to `ALBUMS`).
2. In `CloudHomeContent`'s place dispatch (`when` on `current`), add
   `current == DUPLICATES -> CloudDuplicates(cloud) { place = HOME }`.
3. In the Places panel, after the Cloud Explorer row, add
   `PlaceRow(R.drawable.ic_duplicate, "Duplicates", "Copies of the same file in your cloud") { open(DUPLICATES) }`.
4. Put the test back into `Beta79Test`.

The Files side's own Duplicates (Files → Clean) is separate and stays.
