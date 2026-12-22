# QEFTO 2.1.0-rc16: checkup for low-spec phones, and design audit (2026-12-22)

The owner asked for a full checkup: code that can go, better logic so QEFTO is smooth and light on RAM on low-spec
phones, a full unslop investigation and a UI/UX plan. **Nothing was changed until the owner decided** (answers below).

How it was checked: the full test suite and an optimized build; reading the code; small measurements on the compiled
classes on a desktop JVM (marked *measured*; a slow phone takes several times longer); the test suite's screenshots;
the hub's web pages in Chromium at 390×844, 328×600 (DPR 3.9) and 1440×900. **No phone was used**, so RAM totals and
frame rates on a real low-spec phone are still unknown.

## Results

- **Tests:** the full suite passes: 1,000 tests, 0 failures, 1 skipped (it needs live YouTube). `Beta88Test`, which failed in rc16's run because of real-time waits under load, passed; it can still fail on a busy computer.
- **Lint and the optimized build** pass (arm64 APK 71 MB, not sent: it's rc16 unchanged).
- **What the APK is made of:** FFmpeg 31 MB, Python 12, Telegram's engine 9, QEFTO's code with its libraries 6, the photo
  model 5, yt-dlp 3. So removing code can't make the app noticeably smaller.

## A. Fix first

| # | What | Evidence | Fix | Size |
|---|---|---|---|---|
| A1 | **The cloud's file list can crash QEFTO.** Background work changes it while a screen reads it, with nothing in between (`cloud/CloudIndex.kt`; read on the main thread in `CloudHomePage.kt`, `CloudBrowse.kt`) | *Measured* with writes every 20 ms, far more often than in use: 14 of 1,270 reads and 6 of 63 saves failed (`ConcurrentModificationException`). A failed save is skipped silently | Screens read a finished copy that is swapped in whole | S |
| A2 | **The "Not encrypted" warning is hidden** on the hub's web page when a file is waiting: the message sits on top of it, at all three sizes (`hub.css`, z-index 4 over 3) | Rendered and measured | Stack them | S |

## B. RAM

| # | What | Evidence | Fix | Gain | Size |
|---|---|---|---|---|---|
| B1 | **The whole cloud list is one SharedPreferences text**, rewritten after every change (the Safe's without a pause between saves) and kept in memory while QEFTO runs | *Measured* at 10,000 files: about 110 MB of short-lived memory per save, 6 MB kept on top of the 6 MB list; at 30,000: 310 MB, 19 MB | Its own encrypted file, written piece by piece, at most every few seconds | Large with a big cloud | M |
| B2 | **Picture caches are the same size on every phone and aren't let go under pressure**: Files 64 MB, Cloud 48 + 16 MB per account | Code: only signing out, an account going to sleep or locking the Safe empties the Cloud's; nothing does when Android warns or QEFTO goes to the background | One budget sized to the phone, trimmed on warnings and in the background | Up to ~100 MB | M |
| B3 | **Previews are bigger than their tiles.** Files: 480 px short side; Cloud: 720 px. A tile on a 720 px screen is about 230 px | Code: a 4:3 photo is 1.2 MB (Files) or 1.6 MB (Cloud); about 0.4 MB would do | Decode to the tile's size | 3–4× per picture on 720p phones, less on sharper screens | S |
| B4 | **Cloud and hub videos can buffer up to ~131 MB** on the app's heap. Phone files stop near 20 MB | Media3's defaults, read from the library; reached by high-bitrate video only | A cap by phone (e.g. 24–32 MB on low-spec) | Up to ~100 MB while streaming | S |
| B5 | **Both themes' textures are made at every start**: 1024×1024, about 4 MB each, whatever the screen | Code (`CrashLog.kt`, `design/Textures.kt`) | Only the one on screen, at its density; none at Basic | 4–8 MB | S |
| B6 | Telegram's engine stays open for the account on screen while QEFTO is in the background | Code (`shouldSleep`); its RAM isn't measured | Close it after a few idle minutes, when nothing is transferring | Unknown | M |

## C. Smoothness

| # | What | Evidence | Fix | Size |
|---|---|---|---|---|
| C1 | **Balanced still draws the scroll edge's four blurs** each frame while scrolling, so it's nearly as heavy as High (`design/ScrollEdge.kt`). Its description ("One shared blur instead of one per button") says otherwise | Code | One blur at Balanced, a plain fade at Basic; High unchanged; correct the text | S |
| C2 | Files decodes up to 64 previews at once (Kotlin's default limit); the Library allows two | Code | The same limit | S |
| C3 | The photo grid is grouped by day twice, on the main thread, each time it's rebuilt | *Measured*: 4 ms each at 10,000 photos on a desktop | Once, in the background | S |
| C4 | Folder operations scan the whole cloud list once per subfolder | *Measured*: 70 ms at 10,000 files and 200 folders, 556 ms at 30,000 and 500 | Keep a list of each folder's children | S |
| C5 | Auto may start a phone at High from memory and cores alone | Code (`assessDevice`) | Start at Balanced unless the maker declares a performance class; frames still raise it | S |
| C6 | No measurements from a low-spec phone | – | Add memory use and slow-frame counts to QEFTO's own log (stays on the phone), then compare before and after | S |

## D. Code that can go

There is very little of it. R8 already leaves unreachable code out of the APK, so D1–D4 make the code simpler; they save almost no RAM.

| # | What |
|---|---|
| D1 | 11 declarations nothing uses, of about 12,000: `subtitleStreams`, `audioCodec` (`ConvertCommand.kt`), `toId` (`HubViewModel.kt`), `reorder` (`CloudAccounts.kt`), `PulseOutset` (`Feedback.kt`), `bloom` (`QeftoFx.kt`), `popFrom`, `finePop` (`Style.kt`), `noteTaps`, `screenBounds` (`TapOrigin.kt`), `pretty` (`WatchClient.kt`). Checked with comments left out; a name used twice for different things could still hide one |
| D2 | The light-cards system (`accentEdge`, `QeftoPalette.cards`, `OnCard`, `onCard`): no theme has used it since N-361 |
| D3 | Parameters that do nothing: `qeftoField(spectrum)`, `depth` and `lift` on the clickables |
| D4 | 25 more that only tests use; some are deliberate test hooks (`openForTest`, `resetForTest`), some look like leftovers (`SkeletonTiles`, `remuxArguments`, `movedCount`, `plainSize`). One by one |
| D5 | `removed_features/` (4.5 MB, never compiled). Git's history keeps it, but it's the easy way to restore a theme |
| D6 | `libs.versions.toml` says Media3 1.8.0; CameraX pulls in 1.9.0, which is what ships. Write the true version |

## E. Design audit (unslop)

**Verdict: light slop, so polish, not a redesign.** The 2.1.0 review's direction stays (UNSLOP-2.1.0.md):

- **Product.** One app for your own media on your phone: download it, keep it in your own Telegram, share it nearby, play it.
- **Character.** Private, handy, a little playful.
- **World.** A prism on a light table; glass, paper and film.
- **Moments.** The side picker, and your own pictures and videos.
- **Signature.** The four-shard mark.

App:

| # | Sign | Where | Fix |
|---|---|---|---|
| E1 | **Grey text too faint in Light, the default theme**: 3.7–4.4:1 (4.5 needed); hints in fields 2.1–2.5:1. All other themes pass for grey text | `Tokens.kt` `LightPalette` | Muted `#7A7974` → `#6B6A65` (4.5–5.4:1); hints in the muted grey, as at night |
| E2 | **Pickers have no visible edge** in Light (white on near-white) | Settings, `GlassSelect` | The text field's outline |
| E3 | **The folder toolbar wraps**, leaving one button alone on a second row | Cloud Explorer, `SortBar` | One "Date ↓" chip that opens the choices; tools stay in one row |
| E4 | **Every file is its own card**, about 83 dp each | `ExplorerRow` lists | One card with hairlines, 64 dp rows: about 30 % more files on a screen |
| E5 | The Library's search has the QR-scan icon | `LibraryScreen.kt:420` | The magnifier |
| E6 | "Files" is a side and also the Cloud's first tab; a message says "on the Files tab" | `Destination.kt` | Call the Cloud's tab "Cloud" |
| E7 | Joining a hub shows every way at once: scan, screenshot, address, code | Hub | Scan first; address and code behind "Type it instead" |
| E8 | "No duplicates" said three times on one screen | Clean | Drop the notice and the zero count |
| E9 | Album and photo pages: 4 dp between summary and chips, 16 dp elsewhere | `QeftoLazyGridPage` | 16 dp |
| E10 | The first-time swipe hint is drawn over the play button in full screen | `SwipeZones` | Hide the buttons while it shows |
| E11 | Four Settings tabs, one per side, plus You | every side | Optional: one Settings page with four sections |
| E12 | The night textures' blotches sit behind text and cost about 4 MB. They're the owner's choice (N-345) | Night themes | Optional: half as strong |
| E13 | Leftovers: the Safe card always says "and fingerprint", off by default since rc11; "All set!", "Folder" under every folder, the coloured glow under the Meniscus ball by day | `CloudHomePage.kt:325`, Tips, folder picker, `MeniscusTabBar` | Say what's on; remove the rest |

**On a small phone** (rendered at 360×640 dp with text at 1.3, and 320×568 for the hub; a temporary test, not kept). Only 2 of the
139 screen sizes the UI tests set are small phones, so these weren't caught:

| # | Sign | Where | Fix |
|---|---|---|---|
| E20 | The chosen tab reads "Bro…": five tabs don't leave room for its name | Files side | The icon alone when the name doesn't fit, or a shorter name |
| E21 | "Scan QR …" and "Screensh…" are cut off | Hub, Join a hub | One under the other when they don't fit |
| E22 | The top bar, title and explanation take 30–38 % of the screen before any content | every page | A smaller title and one-line bar on short screens |
| E23 | No small-phone pictures in the test suite | tests | Add the main screens at 360×640, text 1.3 |

Hub web pages:

| # | Sign | Fix |
|---|---|---|
| E14 | The plain Dark page still has three coloured glows and metallic gradient buttons; the app dropped them in N-328 | A flat page and solid buttons |
| E15 | Clipboard: the form and the first item touch (0 px) | The page's normal gap |
| E16 | "Create offer", "Verified by host" | "Send", "Checked" |
| E17 | Copy and Open are 36 px high, 28 px on the zoomed phone | 44 px |
| E18 | Titles set so tight that letters touch (−0.07 em; the app uses −0.03) | −0.03 em |
| E19 | "Your local hub." with a grey full stop and orbit rings; the idle broadcast card has a centred icon over left-aligned words | Remove the decoration; align |

## F. Rust in v3

Rust won't fix most of the RAM above: pictures, video buffers and blur are Android's memory and the graphics chip's, and
stay the same whatever language calls them. B2–B5 and C1 help v2 now and carry over. Good first pieces for Rust: the
cloud's file list with its saving and checkpoints (B1, C4), encryption and hashing, then transfers. Keep the interface in
Compose. Building the file list's new storage behind a small interface now (part 1) makes that swap easier.

## The owner's answers (2026-12-22, N-364)

1. **Part 1:** yes, start. The cloud list's own file, with the same encryption, included.
2. **C1, one blur at Balanced:** yes (High keeps the full effect). 3. **C5, Auto starts at Balanced** unless the maker
   declares a performance class: yes.
4. **E4, file lists as one card:** liked, but see the rule below. 5. **E11, one Settings page:** undecided, wants to see it.
6. **Test phone:** a Samsung from 2019, 6 GB RAM and 128 GB. Model and Android version not known yet. On Android 11 the live blur never
   runs (it needs 12), so C1 can't be judged there; memory, scrolling and the small-screen fixes can.

**Rule for part 3 and the visible half of part 4: before any UI/UX change, show the owner a before/after demo of every
change, one by one. The owner decides which go in; nothing visible is changed before that.**

## Plan (one part per session, one APK at the end)

1. **Safe and light: done** (2026-12-22, N-365, not built yet): A1, B1, B2, B3, B4, C2, C4, C6. Measured at 10,000 files, on a
   desktop: a save 110 → 12 MB of passing memory, opening 95 → 18 MB, listing every folder 70 → 1.5 ms.
2. **Smooth: done** (2026-12-22, N-366, not built yet): B5, C1, C3, C5. "None at Basic" (B5) is visible, so it waits for the
   owner's answer to its demo. C3 stays on the main thread: grouping 10,000 photos takes under 1 ms now. Then maybe an APK for a
   low-spec phone.
3. **App design: done** (2026-12-22, N-367, not built yet): the owner picked E2–E11, E13a–d, E20–E22 and Q1; E1, E12 and Q2 (an
   APK now) not. E11 is built, and the owner's three notes with it. `CheckupPicksTest`. The rest of this item is how it was handed
   over. E23 is in (`CheckupPart3Test`). The demo page
   with every picture: [part3-picks/](part3-picks/README.md) (also https://claude.ai/artifact/NWkRWepZQMt3WnuNpfdesB, private to
   the account that made it).
   - **Where the code is:** each change is real code on the branch `claude/busy-goodall-61iaq9`, commits named "Demo E…". Cherry-pick
     only what the owner picks onto `main`. Leave `CheckupPart3Demo.kt` (it draws the pictures) on the branch.
   - **More than one commit:** E4 `595ad54` `3bdeba1`; E6 `fa343d3` `3dbe9c9`; E7 `060e500` `0c4ed0f`; E10 `5bc976a` `c7e132f`; E13 `0d47dd0` `75fffbd`;
     E22 `42dc7ac` `6f220fd`. E11 is only a sketch, with no code.
   - **E13 without E4** conflicts in `CloudFolderPages.kt`: keep `main`'s side and turn `else "Folder"` into `else ""` in both rows.
   - **E13a–d share one commit:** if the owner picks only some, take the others out by hand.
   - **Old tests to follow a pick** (the branch's full suite: 1041 tests, 37 failures; 26 were E10's, 20 of them because it hid the
     buttons in upright videos too, fixed in `c7e132f`; `Beta90Test`'s Up next wait passed on the rerun):
     - E1: `CalmNightScreensTest.aFieldsHintReadsAtNight`. E7: `Beta59Test.theHubTabJoinsAnotherHubWhenOff`,
       `Design3Test.theHubCardHasOneFilledButton`. E8: `Beta79Test.lookAgain…` (the first search has no notice now; Look again keeps it).
     - E10 (full screen, first hint): `Beta46Test.lockedFullScreen`, `Beta79Test.subtitlesRise…`,
       `Rc10PlayerTest.fullScreenIsTheWideVideosButtonAgain`, `Rc24Test.theMenuHasAmbientMode…`, `Rc3List2Test.sidewaysTheNote…` and
       `previousAndNextTake…`: mark the hint as seen first.
     - E12: `Rc5List2Test.theNightThemesHaveRc22sTextureAgain`. E13b: `Part5bTest` (Linen, Orchid; "All set!").
     - E20: `Beta94Test.theGlassTabBarNeverSqueezesAnIcon` pins 50 dp tabs (N-225); icons keep their 22 dp, tabs go down to 44.
     - E22: `CheckupPart2Test.balancedBlursTheScrollEdgeOnce…` measures under a 64 dp bar on a short screen, where it's 48 now.
     - `CheckupPart3Demo.cloud` fails when another cloud test runs before it; alone it passes.
4. **Web and cleanup:** D1–D3 and D6 aren't visible and go straight in. For A2 and E14–E19 the owner said **yes to all
   eleven** (2026-12-22: A2, E14a, E14b, E15, E16a, E16b, E17, E18, E19a, E19b, E24), with one change to E19a (below); **done** (2026-12-22, N-368, not built yet). The rest of this item is how it was handed over. The page with every picture is [part4-picks/](part4-picks/README.md) (also
   https://claude.ai/artifact/Mh9P9nLSRHXHH7aHmu3KiD, private to the account that made it). E14 and E19 are split in two (a, b). Two are
   new: E16b ("Check again" in place of "Verify bytes") and E24 (the recipient list lost its arrow in Light and in the themes).
   - **Where the code is:** the branch `claude/funny-faraday-zxuysx`, one commit per change, named "Demo A2…", "Demo E…". Cherry-pick
     all eleven onto `main`, in the branch's order (checked 2026-12-22 against M407: together they merge without a conflict). On their own A2, E14a, E16a, E16b, E17 and E24 apply too; E14b, E15, E18,
     E19a (`hub.css`) and E19b (`themed.css`) can conflict with the lines next to them: keep both sides. E14b needs E14a.
   - **Checked with all eleven in:** `tools/hub/theme-check.mjs` and `send-check.mjs` pass; pairing and Send fit without scrolling at
     390×844 and 328×600; the message's slide (A2) measured, and at once with reduced motion. 88 unit tests of
     the touched areas pass on the branch, `Rc8Test` (it follows A2 in its commit) and `Rc18TextureTest` among them. Not on a phone.
   - **E19a, the owner's change** (their words): "One little fix: in E19a, the positioning and the texts in the desktop mode feels a little odd. So, here's the plan: First logo, right after logo, the Bold text: "Your local hub", and under that, that remaining texts."
     On the branch the desktop page has the title, the text, then the logo under them. Read as: on a computer the logo comes first, "Your
     local hub" stands beside it on the same line, and the text ("Pair this browser with Qefto…") goes under the title. The words stay
     as they are, and so does the phone's layout (the note is about desktop). In `index.html` `.art` comes after the text now, so it
     moves first in `.intro`; the phone's rules place it on their own. This version hasn't been drawn yet: look at it at 1280, 1400
     and 1920 px, at 660 to 900 px (the phone's layout starts at 650; between, the two columns are narrow and
     the title may not fit beside the logo), on the phone sizes, in Light, Dark and a theme with a wide title
     font, and send the owner a picture of it with the report.
   - **E19a as built (the owner, on seeing it beside the logo):** "don't put the text next to the logo. It doesn't seem good. The text will
     be placed right bottom of the logo", with a box drawn over the middle of the title. So: the logo on top, the title right under it,
     then the text, on one middle line. The phone is unchanged. The reading above (side by side) is not what they wanted.
   - **After the picks:** the two checks again, `*Rc8Test*` and `*Rc18TextureTest*`, a test for the picks, then the full suite.

B6, D4 and D5 only if the owner wants them.
