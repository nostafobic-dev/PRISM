# QEFTO skeleton: what is where, and what touches what

The map to read **instead of the source** when something breaks. Find the side (or shared part) the bug is in, read
only the files listed there, follow its **Links out** only if the bug crosses them, and run that side's tests. Leave
the other sides alone.

Written 2026-12-11 at `2.0.0-beta93` (versionCode 303), kept current since (now `2.0.0`). **Keep it current:** when a commit adds, moves, renames or
deletes a file, or makes one side call another, update this file in the same commit (CLAUDE.md asks for it).

Paths below are relative to `app/src/main/java/dev/nostafobic/qefto/` unless they start with `app/`, `docs/` or
`tools/`. Big files are listed with the function names to `grep -n "fun Name"` for, so you can read one part.

---

## 0. How to use it

[AGENTS.md](../AGENTS.md) directs Codex to the [session handoff](NEXT_SESSION.md), [shared project rules](../CLAUDE.md) and [skills](../.claude/skills/).

1. Name the side from what the owner saw: the side button in the top bar shows **Media**, **Hub**, **Cloud** or
   **Files**. The player, the design kit and the app frame are shared parts (sections 6 to 8).
2. Read that side's **Tabs → files** table, then only the files that own the symptom. **Section 9** (bug triage)
   maps common symptoms straight to files.
3. Check the side's **Links out**. If the bug is in a link (e.g. playing a cloud video = Cloud + Player), read both
   sides' files for that link only.
4. Run the side's tests (`--tests` filters below) while working; the full suite once before the commit.
5. Owner decisions that must not be undone are in `docs/NEXT_SESSION.md` › "How the owner works" and
   `docs/DECISIONS.md` (N-numbers). Grep DECISIONS for the feature before changing behaviour.

```
QeftoActivity (launcher aliases .MainActivity / .Icon<Theme>)
 └─ QeftoApp  (AppChrome.kt: top bar, side button, You sheet, mini player slot, notices into QeftoScaffold(notices = …))
     └─ QeftoShell (ui/shell/QeftoShell.kt: side turn, tab bar, page motion, mini player)
         ├─ Media  → DownloadScreen · QueueScreen · LibraryScreen
         ├─ Hub    → HubScreen (Hub · Share [Send · Receive · Clipboard] · Broadcast)
         ├─ Cloud  → CloudScreen (Cloud · Search · Backup)
         ├─ Files  → FilesScreen (Browse · Search · Clean · Apps)
         └─ You › Settings → SettingsPage (SettingsScreen.kt: the four sides' settings behind one switch, over the tab you were on; N-367)
 Separate activities: PlayerActivity (player), BroadcastActivity (studio), watch/WatchActivity (watch a broadcast),
 ShareActivity (quick download from the share sheet), HubSendActivity (send to the hub from the share sheet),
 OpenWith.kt: OpenWithActivity (Open with QEFTO: videos, songs → player; pictures → viewer) and CloudShareActivity
 (Upload to QEFTO Cloud from the share sheet) (beta97; rc34: `ShareAccount`, the account chip).
 Services: PlaybackService (player), DownloadService, HubService, ScreenCastService, cloud/CloudService.
```

The four sides and their tabs are declared in `ui/shell/Destination.kt` (`Side`, `Destination`); the tab → screen
dispatch is the `when (current)` in `QeftoApp` (`AppChrome.kt`).

---

## 1. App frame and app-wide state (shared by all sides)

| File | What it owns |
|---|---|
| `QeftoActivity.kt` | The one real activity (launcher aliases point here). Intro, privacy agreement, app lock, welcome tour, then `QeftoApp`. `Incoming` (what opened it: shared link, queue, hub, copied link). |
| `AppChrome.kt` | `QeftoApp`: top bar (side button, `HubIndicator` (HubMark.kt), `JobsMark` (JobsMark.kt; 2.0.1 part 2: it took `TransferRing`'s place), `ThemeSwitch`, profile/You button; rc33: the account on screen's, a swipe on the profile button switches accounts, You's `AccountCard` lists the others), tab → screen dispatch, `YouSheet` (You: themes, style, app icon, app lock, vibration, beta log, tour, privacy; rc16: section cards in `YouCards`: `AccountCard`, Themes, App icon, Style, `LockCard`, About, error report, beta log), `LastPlace` (reopen on last tab), `BetaLogPanel`. Largest fan-out in the app: touch it only for frame-level bugs. |
| `ui/shell/Destination.kt` | `Side` and `Destination` enums: every side and tab, their order, icons, routes; N-367: Settings has `tab = false` (`Side.settings`), a page over a tab. |
| `ui/shell/QeftoShell.kt` | `QeftoShell`: side turn (rc11: `QeftoScaffold(instantTurn)` swaps a side at once under the sides menu's grown piece), `SideFace` tab paging/swipes, tab bar (Glass or Meniscus; N-367: `tabBarWidth`, shorter with three tabs, and `lit`, the tab a page like Settings lies over), mini player slot, the tip slot above it (2.0.1 part 5), `ShellBars` (a page's own top/bottom bars while selecting; 375, N-381: `leaving`, so a page that goes takes only its own bars with it), `ShellBarPill`/`ShellPill` (the look of such a bar: Share's Send, Download's Queue). |
| `ui/shell/Page.kt` | `QeftoPage`, `QeftoLazyPage`, `QeftoLazyGridPage` (page scaffolds with padding; the first two make room for the keyboard with `imePadding`, which needs the manifest's `adjustResize`, rc42), `SubTabs` (views inside a tab, e.g. Go live / Watch), `LargeTitle` (2.1.0 part 3: sentence case in `ink`, not `palette.title`; `summary` is a live line, `intro` a `PageIntro` explanation). Each page scaffold gives its page a `PageVisit` (`LocalPageVisit`). 374 (N-380): `PageRows`, a lazy page's items with the gap after each, and a card's rows without (`cardItems` needs a `QeftoLazyPage`) |
| `ui/shell/PageIntros.kt` | 2.1.0 part 3 (N7, N-330): `PageIntro(key, text)`, a page's explanation under its title; `PageIntros` remembers which pages were left after showing it (prefs `qefto.intros`); `PageVisit`/`rememberPageVisit` keep it for the whole visit (also when a list lets the title go off screen) and mark it read when the page is left, not on a rotation. Keys are per page (`download`, `hub.remote`, `files.clean`…), set where each page calls `LargeTitle`. |
| `SidesMenu.kt` | Hold the logo → the sides menu (live logo you slide to pick a side). rc11: frosted pieces (`glassPiece`, `SIDES_*`), the grow into the picked side (`SIDES_GROW_MS`, `SIDES_REVEAL_MS`, `SidesMenuState.instant`); rc12: `sidesFrame` (on the frame in `AppChrome.kt`) blurs it (`SidesMenuState.blur`) and records it (`SidesMenuState.frame`): the grow keeps a picture of the side being left, blurred round the growing piece, while the new side's page shows live inside it. 2.1.0 (N-359): the finger that held the logo hovers and picks only after the menu is open and it has slid past the touch slop (`ArmedSlide`); the springs' stiffness in `SIDES_OPEN_STIFFNESS`, `SIDES_FOLD_STIFFNESS`, `SIDES_REOPEN_STIFFNESS`, `SIDES_PULL_STIFFNESS`, `SIDES_LEAN_STIFFNESS` (damping 1). |
| `WelcomeTour.kt` | One-time tour of the four sides (also You → Tour). |
| `QeftoIntro.kt`, `QeftoIntroMotion.kt`, `IntroScenes.kt` | The opening animation per theme (`IntroStyle`, `drawIntro`), skip/timeouts. rc12: the seven new themes' openings end on their app icons (`sheen`, `behind`); rc19: the seven night themes' too; 2.1.0 rc3 list part 7: the five night sets' (`orchid` … `jade`; rc19's in `removed_features/night-themes-2.1.0/`); N-361: they draw with `introPalette` (the owner's bold or card colour where the icon has it), so they still end on their icons. |
| `SplashLooks.kt` (+ `res/values*/splash_looks.xml`) | Launch screen colour of the next theme. Generated (rc12) by `tools/logo/splash.py` from `Looks.kt`: run it after adding or removing a theme (`Beta66Test`). |
| `AppIcons.kt` (+ `res/values/app_icons.xml`, manifest aliases) | Theme app icons: aliases on/off, Day/Night following, the prompts (beta98: `DayNightTile`, one tile sweeping day → night, in the Day/Night question). Icons generated by `tools/logo/icons.py`. rc12: `moveOffRetired` moves a phone off a removed theme's alias (those aliases stay in the manifest, off). rc16: `AppIconSettings` shows the icon in use large and a row (`iconOrder`, `iconColumns`, 48 dp cells) that opens to every icon; N-363: the icon in use on a plate of the theme's colour (`IconCell`), no white ring. |
| `ThemeGallery.kt`, `ThemeGrow.kt`, `StylePicker.kt` | You → Themes (rc16: day/night previews, `ThemeChip` sized from its own height, `themeColumns`; 2.1.0 rc3 list part 6: `ThemeFaceMarks`, the preview's face, shared with the grow's card; the previews' places on screen for the grow; N-363: the chosen preview smaller on a plate of the app's theme colour, `THEME_CHOSEN_SCALE`, no white ring); the theme change's grow (rc3 list part 6, N-338: `ThemeGrow` state from `AppChrome` via `LocalThemeGrow`, `ThemeGrowWindow` over QEFTO and You, `themeGrowFrame` (the old theme's picture), `ThemeGrowScene`, `themeGrowRect`/`Corner`/`Face`; You closes with `LocalSheetClose` and stays closed after rc10, N-352: `ThemeGrowHost` runs the window and offers the icon over the page) and You → Style (Motion, Tab bar; the Icons row went in the 2.1.0 rc3 list's part 1: Phosphor Light for everyone, `QeftoStyle.set`; 2.1.0, N-341: Effects, `EffectsChoice` from `EffectQuality.kt`, Auto's level now from `EffectQuality.autoLevel`; N-363: `Frame` draws a choice as the kit's chip does, the chosen one `ButtonTone.Chosen` (the theme's colour), no white ring; `FilledChoiceTest`). |
| `AppLock.kt` | App lock cover + biometric check. rc16 (N-283): the time away is kept on disk with the boot count (`Away`, `shouldLock`, `processStarted`/`screenStarted`/`screenStopped`), so Lock after holds when Android closes QEFTO in the background; `AppLock.confirm` for the cover's own check. rc28 (N-301): `AppLockGate` clears the covered screens' semantics and provides `LocalCovered` (design/Sheet.kt: `QeftoSheet` and `QrScan` leave their windows out while covered); `QuickLockGate` for the share-sheet windows (`HubSendActivity`, `CloudShareActivity`). rc38: the cover's logo is the theme's app icon (`AppIconImage`, `AppIcons.kt`). |
| `PrivacyScreen.kt` (+ `app/src/main/assets/privacy.md` = `PRIVACY.md`) | Policy shown once; `PrivacyPolicy.VERSION` must bump with any policy change (`PrivacyTest` checks both copies match and the version). rc28 (N-301): `PrivacyAgreement` is a full page (no pop-up); `QeftoActivity` composes `QeftoApp` only after Agree; `PrivacyPolicy.askFirst` sends the share-sheet windows to QEFTO until it's agreed to. `Rc28Test`. |
| `Models.kt` | `Preferences` (every setting) and `GrabStore` (SharedPreferences `grab` + the download queue flow), `DownloadJob`, formatting helpers. Adding a setting = field + read + write here. |
| `Storage.kt` | `GrabFiles`: save locations (Downloads/QEFTO, picked folder), `publish` into shared storage (rc2: `inside` sub-folders, cleaned by `insideParts`), rc17: `begin` → `PendingSave` (a file written at its offsets straight into its folder, then `finish`ed or `abandon`ed), `freeSpace` (bytes free where a destination saves), Uri helpers (`fromUri`, `uriFor`, `open`, `mimeType`); `sanitizeName`. |
| `CrashLog.kt` | `QeftoApplication` (app class: crash report, beta log, vibration setting; 2.0.1: `CopiesAutoClear.install`). |
| `AboutDialog.kt` | 2.0.1 (owner, item 13): You → About (`YouCards`' last card opens `AboutDialog`): `About` (the owner's links, Binance Pay ID, BNB Smart Chain and (part 2) Solana addresses, bio), `AboutCards`; the first card's picture is the owner's logo `res/drawable/owner_logo.xml` (from `tools/logo/owner-logo.svg`). `Release201Test`, `Part2Test`, `Rc3List1Test`. |
| `QeftoLog.kt` | The beta log, shown as You → Troubleshooting log (every build since rc26, N-299). Never log codes, passwords, keys, names, message text (N-51). |
| `SystemCheck.kt`, `FrameStats.kt` | Phone check during the opening (into the beta log); JankStats per tab (each frame also goes to `EffectQuality.frame`). |
| `PictureMemory.kt` | N-365: how much memory pictures may take: `PictureBudget` (by the phone's memory), `PreviewCache`, `PreviewSize` (Row, Tile, Half, Full: how big a preview has to be where it's drawn), giving back on `onTrimMemory`, `decode`. Used by Files, Cloud, the Library and the apps list. |
| `MemoryLog.kt` | N-365: Qefto's memory in the log (tag `memory`): 10 s after the start, when Android asks for memory back, and as the log is shared; why Android last closed Qefto. |
| `PlayerBuffer.kt` | N-365: the ceiling on a streamed video's buffer, by phone (`PlaybackService`, `WatchActivity`). |
| `EffectQuality.kt` | 2.1.0 adaptive effect quality (N-341, `docs/redesign/ADAPTIVE-QUALITY-PROMPT.md`): the engine. `EffectsChoice` (You → Style → Effects: Auto, or a locked level; `Preferences.effects`, set by `GrabStore` through `choose`), `DeviceSignals`/`assessDevice` (where Auto starts, read once per process, no benchmark; N-366: Balanced at most without a performance class), `EffectGovernor` (Auto's decisions on a clock of its own: windows of 120 frames, slow-to-draw frames only, down after 2 slow windows, up one step after 10 calm ones and `restoreWait`, which doubles on a quick fall back; heat, memory and battery saver as ceilings: `thermalCeiling`, `memoryCeiling`), `EffectQuality` (installed by `QeftoActivity`, `PlayerActivity`, `BroadcastActivity`; listeners only while a screen is started; the learned level kept in `qefto.effects`; `describe()` for the beta log's Smoothness part). Hands the level to the kit's `QeftoEffects` (`design/Effects.kt`). |
| `BackgroundGuide.kt`, `PhoneMaker.kt` | "Let QEFTO run in the background" guide per phone maker, Reconnect, one-tap battery Allow. 373: `BackgroundStep.list`/`apps` (a maker's autostart list, looked for in its own app; the packages are in the manifest's `<queries>`), `MakerSwitches` (what a Xiaomi says about Autostart and the lock in recent apps). |
| `OpeningProgress.kt` | Despite the name, shared: progress ring/bar of a cloud file being opened (`OpeningRing`, `OpeningBar`). |
| `TabDots.kt` | rc8: red dots on tabs and their sections (`TabDots` book per place, `Looking(place)` marks a place seen; drawn by `GlassTab.dot`, `SubTabs(dots = …)` and the side button). 2.0.1 part 2 (item 11): only what waits for you lights one (`DotSources`: files asking to come in, a live broadcast); running work shows in the jobs mark instead. |
| `Jobs.kt` | 2.0.1 part 2 (owner, item 3): every job someone waits on, all sides, as one list (`Jobs.all`, `WorkJob`, `JobKind`, `JobStop`): `hubJobs` (`Sharing`), `fileJob` (`files/FileJobs`), `downloadJob` (`GrabStore.downloads`), `cloudJobs` (`Cloud.ownedTransfers`, `CameraBackup.pass`), and `Jobs.track` for work no list holds (`Cloud.deleteMany`). `JobRuns` counts "3 / 12" over a run; `Jobs.stop` cancels (what's done stays done). `markedJobs`: what the jobs mark shows, all but the hub's transfers (rc3 list item 17: those are on the hub mark only; `HubWindow` gets the whole list). |
| `JobsMark.kt` | The top bar's jobs mark (`JobsMark`: ring of all jobs, the newest's icon, a dot when several; rc3 list part 5, N-337: grows in and shrinks out in place, `JobsMarkEnter`/`JobsMarkExit`), its window (`JobsWindow`: each job, Cancel, Cancel all; grows out of the mark) and the pop-up for a job the user starts (`JobPopup`: "3 / 12" circle, Hide into the mark, Cancel), drawn by `JobsLayer` above the app; `JobsUi` (anchor, open, which job pops up: `look`); `JobPopup.wait` (371: how long a job runs before its pop-up: a cloud delete 0, a phone delete 150 ms, others 700). |
| `HubMark.kt` | The top bar's hub mark (`HubIndicator`, moved from AppChrome.kt; 2.0.1 part 2, item 4: `hubActivity` says Sending/Receiving %, Live or Hub/Joined) and, on a hold, `HubWindow` (address, devices, broadcast, files; Share, Broadcast, Open Hub, Copy address, Stop/Disconnect). |
| `Tips.kt` | 2.0.1 part 5 (item 12, N-321): the tip list (`Tips.all`: words, catch-up words after Later, `TipGuide`, `fits`/`done` on `TipFacts`), the rules (`Tips.choose`: none on launch 1, the backup tip on launch 2, then one per `GAP_MS` at random), what was said and done (`TipBook`, prefs `qefto.tips`; `Tips.used` from the features), the switch (`Tips.on`, You → Tips) and `TipCard`. `QeftoApp` picks one and shows it in `QeftoScaffold(tip)`. 2.0.1 part 5b (N-322): titles and marks (`Tip.kind`), Guide's spot (`Tip.spot`, `TipGuide.Here`), the first-visit walks (`Tips.walks`, by side), floating tips (`Tips.pages`), moments (`Tips.moments`, `Tips.say`), inline cards (`InlineTip`, `Tips.inlineOpen`), what's been seen (`Tips.seen`/`markSeen`; rc3 list part 6: `walkAgain`/`walked`, You → Tips → Show the walks again), `TipCard` on the kit (371: solid, closes only with its buttons) and `TipLayer` (the tips that point at a spot, over the frame; 2.1.0 rc14, N-358: it waits while `tipCovered()` and follows its spot with `FollowTipSpot`/`TipAnchors.refresh` in `design/TipKit.kt`; N-369: and while the keyboard is up, `rememberKeyboardUp`). 2.1.0 (371, N-372): `Tips.due` puts everything due on a side into one `TipWalk` (`Tips.turning` first, on a first start; floating tips are its last steps; `marks`: what counts as seen once it's over). |
| `TipStage.kt` | 2.1.0 (371, N-372): when the tips over a page come and what holds the page for them: `TipStage` (`walk` on screen, `due`, `holding`, `inView`, `settled`: the spot and the side's page (`FACE_SPOT`, `QeftoShell.kt`) stand still; `TIP_HOLD_MS`: the longest a page is held for a spot that isn't there), `StageTips` (runs it from `AppChrome.kt`), `Modifier.heldFor` (touches on the page), `HoldBack` (Back). |
| `IncomingFiles.kt`, `ShareNotices.kt` | Hub notices shown on every side (see Hub); rc4: drawn in the frame's chrome above the toasts (`QeftoScaffold(notices = …)`), above the picture viewer while it's open. |
| `TransferNotices.kt` | rc4: the notification helpers every transfer shares (`LiveUpdate.promote`, `shortBytes`, `bytesLine`, `paceLine`) and the hub's sending/receiving notifications (`HubTransferNotices`, started by `Sharing.attach` and `HubService`). |

**Links out:** every side's screen; `cloud/Cloud` (profile photo, problem mark), `MiniPlayer` (player: the song bar; the box and `PlayerMorph` went in 2.1.0, N-352), `HubService`
(hub indicator); the jobs mark (2.0.1 part 2) reads `Sharing`, `files/FileJobs`, `GrabStore.downloads`, `cloud/Cloud.ownedTransfers` and `CameraBackup.pass`, and cancels through each (`Jobs.stop`). **Tests:** `ScreenshotTest`, `SidesScreenshotTest`, `SidesFixTest` (N-359/N-360: a held finger picks only after a slide once open, the opening and fold times, the About card's icon whole, `sidesfix-*.png`), `Android11ScreensTest`, `DestinationTest`,
`Beta60Test`, `Beta63Test`, `Beta65Test`, `Beta66Test`, `Beta70Test`, `Beta73Test`, `Beta76Test` (every tab, random
walk), `Beta78Test`, `Beta85Test`, `Beta86Test`, `Beta87Test`, `QeftoIntroTest`, `BrandScreenshotTest`, `PrivacyTest`, `Part6Test` (2.0.1 part 6, the rename: package and name, nothing shown still says PRISM, the cloud's kept labels, the PRISM Cloud still found, both hellos, a PRISM phone told to install QEFTO, the lettering's letters),
`BetaLogTest`, `ManifestPermissionsTest`, `Rc42Test` (QeftoActivity and BroadcastActivity resize for the keyboard), `Rc3Test` (App icon grid), `Rc4Test` (toast and notice cards), `Rc5Test` (sheets), `Rc16Test` (app lock timing, theme previews, icon row, You's cards), `Rc18Test` + `Rc18TextureTest` (textures: strengths against each theme's words, parallax, strips lined up, the hub's texture, pictures `rc18-<theme>-{page,popup}.png`), `Rc21Test` (the texture still while a page scrolls, frosted see-through cards, cards turned in the 3D turn left out, the soft tile seamless, `rc21-frost-<theme>.png`), `Rc22Test` (no frosted patches from a page not shown yet, the pull mark's colour, the scroll edge blur at rest and scrolled, `rc22-edge-<theme>-*.png`), `Rc19Test` (the night themes: eight each, retired ones open as Dark and their icon moves, palettes, fonts and kinds apart, openings end on their icons, `rc19-intro-<theme>.png`, `rc19-gallery.png`), `Rc25Test` (the theme's colour on video: the buffering mark and the Continue watching bar, `rc25-spinner-*.png`, `rc25-continue-watching.png`; no buzz and a still picture while the app is composed behind every opening; the glass bar's icons never smaller or turned and no tab squeezed on quick changes, `rc25-tab-quick-changes.png`; Matcha, Zest, Murano and Pitlane against `docs/redesign/theme-roles.json`).

---

## 2. Media side (Download · Queue · Library)

| Tab | Screen | Engine / helpers |
|---|---|---|
| Download | `DownloadScreen.kt` (analyze a link, pick format/quality/subtitles, playlists) | `MediaEngine.kt` (yt-dlp + FFmpeg processes: analyze, download, cancel = destroy process), `FastYouTube.kt` (YouTube via NewPipe Extractor, yt-dlp fallback), `Playlists.kt`, `OutboundPolicy.kt` (public addresses only, every redirect), `DownloadProgress.kt` (parses yt-dlp lines), `Artwork.kt` (song covers), `MediaIndex.kt` (adds an index so videos can jump) 374 (N-379): a lazy page; `DownloadModel.read`/`arrive` (a list as it's read), `ListHead`, `PlaylistRow`, `ShowMore`; `Playlists.Reading` reads yt-dlp's lines, `MediaEngine.stopListing`. 375 (N-381): `QueueBar` (in the tab bar's place while something in a list is chosen; its words, `listChoice`, open Format and quality), `ReadOn` and `DownloadModel.readOn` (the next 300: `Playlists.places`, `PlaylistDetails.next`/`followedBy`) |
| Queue | `QueueScreen.kt` (Active · Done · Failed, retry/cancel) | `GrabStore.downloads` (`Models.kt`), `DownloadScheduler.kt` (later / Wi-Fi only, WorkManager), `DownloadService.kt` (the download notification) |
| Library | `LibraryScreen.kt` (saved files, video grid, Continue watching; beta94: hold to select, Share/Delete via `SelectionTop` (`FilesScreen.kt`), `SelectionBar`/`ConfirmDelete` (`Explorer.kt`), `MediaLibrary.delete`) | `VideoCards.kt` (`VideoTile`, `ContinueCard`), `VideoGroups.kt` (series grouping), `PlaybackMemory.kt` (resume points), `Artwork.kt` |
| You › Settings › Media | `SettingsScreen.kt` (N-367: `SettingsPage`, the one page for all four sides; `MediaSettingsScreen`: save folder (`DestinationDialog`; 373: steps that slide; 375: a lazy list of every folder), offer copied links, download presets, site cookies, diagnostics and temp clean-up) | `Storage.kt`, `Models.kt` |

Also on this side: `ShareActivity.kt` (share a link from another app → quick download sheet), `ConvertCommand.kt`
(ffprobe detection and FFmpeg progress parsing only; the converter itself was removed in M93, it now serves
`BroadcastTracks`).

**Links out:** Player (section 6) from Library (`PlayerActivity.open`; the rc3 list's Library-then-phone page went in N-352); `BroadcastSession`/`BroadcastTracks` reuse `MediaEngine`'s FFmpeg;
`Storage.kt`. yt-dlp binary: `app/src/main/res/raw/ytdlp` (overrides the library's copy on purpose). FFmpeg and yt-dlp's Python come from
`app/engine/prepare_engine.py` (+ `engine_archive.py`: 16 KB-aligned WebP; since rc36 only what FFmpeg, ffprobe,
Python and QuickJS load or yt-dlp imports, worked out from the ELF files; N-310). `MediaEngine.libraryPath` gives
QEFTO's own FFmpeg runs Python's library folder first, as youtubedl-android does.
**Tests:** `AnalyzeSpeedTest`, `FastYouTubeTest` (`FastYouTubeLiveCheck` only with `QEFTO_LIVE_YOUTUBE=1`),
`PlaylistScheduleTest`, `DownloadNoticeTest`, `Rc4Test` (download notification), `QueueCardsTest`, `ArtworkTest`, `ConvertCommandTest`,
`OutboundPolicyTest`, `Beta42Test`, `Beta44Test`, `Beta47Test`, `Beta49Test` (ICU regex scan), `Beta50Test`,
`VideoGroupsTest`, `Rc36Test` (the engine archives' kept and left-out files, FFmpeg's library path).

---

## 3. Hub side (Hub · Share · Broadcast)

### Screens

| Tab | Screen (in `HubScreen.kt` unless named) | Helpers |
|---|---|---|
| Hub | `HubHome` (start/stop, devices, connect; 373: the link card is `HubLinks.kt`: `hubLinks` which ones and in what order, `HubLinks` one link that opens the others; 371: `HubSign` in `HubSign.kt`, the page dimmed and still while it starts or stops), `StartHubButton` (the other pages' Start), `JoinForm`, `PairSheet`, `QrDialog`/`QrImage`, `NoWifiCard`, `RemotePage` (Remote access), `BrowserSetupPage` | `HubViewModel.kt` (snapshot every 1.5 s while changing; 371: `turn`, the last one kept while the hub stops), `QrScan.kt` (live camera scanner, photo fallback), `HubTrust.kt` (certificate trust), `RemoteAccess.kt` (VPN/Tailscale only), `PhoneSend.kt` (joining: `connect` → `HubName.reach` → `pake`) |
| Share | `ShareScreen.kt` (`ShareTab`: views Send explorer (rc6: each place a page of its own in a `PageSwitch`, Send to pinned still, 371: one line that opens `SendToSheet` in `SendTo.kt`; N-356/N-357: after Send its bar follows the batches until delivered, `SendFollowBar` from the pure `sendState`) · Receive list (Retry) · Clipboard (beta94: `ClipboardPage` from `HubScreen.kt`, passed in; 373: `JoinedClipboard`, the same page over `Sharing` on a phone that joined a hub)) | `Sharing.kt` (rooms: `HostRoom`, `JoinedRoom`, `ShareRoom`; 371: `Phase.Ready`, `SendCopies`, the copies made for sending), `SendTo.kt` (who gets it, their order), `PhoneSend.kt` (HTTPS client to another QEFTO phone), `IncomingFiles.kt` (accept/decline notice), `ShareNotices.kt` (`TransferRing`, `RoomNotices`, `ReceivedNotice`, `ShareActionReceiver`, `ShareNav`), `design/TransferRate.kt`, `HubBoard.kt` (the clipboard view's in-memory board; 373: `Clip.to`, `targets`, `list(who)`/`json(who)`: each device is told only what's for it) |
| Broadcast | `SubTabs` Go live / Watch, `WatchPage` | `BroadcastActivity.kt` (studio), `BroadcastSession.kt` (items, viewers, watch party), `BroadcastMedia.kt` (picked files → items), `BroadcastTracks.kt` (FFmpeg audio/subtitle prep for browsers), screen cast: `ScreenCaster.kt` → `ScreenFeed.kt` → `ScreenCastService.kt` (373: `CastTurn`, `turn`: Starting and Stopping; the closing off the main thread), its sign `CastSign` in `HubSign.kt`; watching in the app: `watch/WatchActivity.kt`, `watch/WatchClient.kt`, `watch/LiveDecoder.kt` |
| You › Settings › Hub | `HubSettingsPage` (port, privacy, access) | `Models.kt` (`hubPort`, `browserTls`, …) |

Share sheet entry: `HubSendActivity.kt` (any app → send to hub devices; copies into `cache/share-sheet`).

### Server engine (no UI)

```
HubService (foreground service; 371: `switch` = Starting/Stopping from the tap, opens and closes off the main thread, one after the other)
   ── owns ──> HubRuntime (routes: state/action, rooms, broadcasts, themes)
                                               ├─ HubHttp   NanoHTTPD server: /api/* (cookie qefto), /api/b/<id>/* (viewer cookie qefto-b),
                                               │            static pages, /theme.css, /font/*.ttf; plain http on LAN, TLS when asked
                                               ├─ HubHello  "~QEFTO/1" before TLS from QEFTO apps (beta82)
                                               ├─ HubTls    CA + certificate, which interfaces it covers
                                               ├─ HubAccess pairing codes, sessions, devices, rate limits; 2.0.1 part 4: phones'
                                               │            J-PAKE runs (`PakeDesk` in HubPake.kt, `POST /api/pake`), `oldPhoneAt`
                                               ├─ HubPake   EC J-PAKE on the code, confirmations bound to the served chain, sealed key
                                               ├─ NameResponder (HubName.kt) `qefto.local` by multicast DNS, multicast lock (373: `settled`, which the hub's start waits for);
                                               │            the joining phone's `HubName.ask`/`reach`; port 31125 (`movedHubPort`)
                                               ├─ HubLibrary offered/received files, 8 MiB chunks, SHA-256 as pieces arrive;
                                               │            371: what was downloaded (`Covered`), `letGo` (a sender's copy may go)
                                               │            rc17: space check (`capacity`, `noRoomMessage`), no size cap
                                               ├─ HubReceived files this phone accepts written straight into Received (rc17,
                                               │            `ReceivedPlace` → `GrabFiles.begin`); half-written ones removed at the next start
                                               ├─ HubBoard  clipboard
                                               └─ WebThemes the phone's themes as CSS for the web pages; rc18: their textures
                                                            (`/texture/<key>.webp` from `Textures.pageBitmap`, `HubRuntime.texture`)
```

### Web pages (`app/src/main/assets/hub/`)

| File | Role |
|---|---|
| `index.html`, `hub.js`, `ui.js`, `hub.css` | The browser hub (pair, Send/Receive, Clipboard, broadcast banner) |
| `transfer.js`, `digest.js` | Browser uploads in 8 MiB pieces; SHA-256 in a worker (no WebCrypto on http://) |
| `watch.html`, `watch.js`, `watch.css`, `live.js` | Broadcast player, watch party, live screen (WebCodecs) |
| `themed.css`, `theme.js` | Theme rules applied with `/theme.css` variables from `WebThemes.kt` (the theme the phone shows now; N-362: the main buttons in `--primary`/`--on-primary`, the accent, since 374 at night too; `tools/hub/theme-check.mjs` checks a night set's cards solid and Pair off-white); `theme.js` (rc18: also puts in the `.qefto-texture` layer, under the glows; still since rc21) swaps the stylesheet when an `/api/` answer's `X-Qefto-Theme` tag changes (beta94) |
| `brand.png`, `host-grotesk.woff2`, `wordmark.woff` | Assets (2.1.0 part 4: Host Grotesk's variable font for the plain Light and Dark pages and the Watch page, where Geist was; a theme's pages load `/font/theme_host_grotesk_*.ttf` from `WebThemes`); `brand.png` is generated by `tools/logo/`, `wordmark.woff` by `app/motion/add_inlay_letters.py` |

Check pages with `python3 -m http.server` in that folder + Playwright (Chromium is preinstalled), both colour schemes;
`node tools/hub/send-check.mjs` checks browser sending; `node tools/hub/big-send-check.mjs` sends a sparse 9 GiB file (rc17); `node tools/hub/clip-check.mjs <out-dir>` checks Clipboard's Send to at three sizes, by day and night (373);
`node tools/hub/watch-check.mjs <out-dir>` plays a made-up broadcast in Chromium in all 12 themes at three sizes (371; run `*Rc18TextureTest*` first, it writes the themes). `node tools/hub/theme-check.mjs` checks the textures on the pages at three sizes (rc18; run `*Rc18TextureTest*` first) and where the pairing page's mark, title and text stand (N-368). `CheckupWebPicksTest` keeps the rules of the owner's eleven picks (N-368: the dock with the note and the messages, Dark's solid cards, the plain words, finger-sized targets, the mark first, the picker's arrow).

**Links out:** Files (Send's explorer uses `Explorer.kt` + `files/PhoneFiles.kt`), Media (`MediaEngine` FFmpeg for
broadcast tracks; `PlayerActivity`/`PlaybackService` inside `WatchActivity`), frame (`HubIndicator`/`HubWindow` in `HubMark.kt`, its transfers on the hub mark only (`Jobs.kt` `hubJobs`, kept out of the jobs mark by `markedJobs`),
notices on every side via `IncomingFiles`/`ShareNotices`; rc4: send/receive notifications via `TransferNotices.kt`).
**Tests:** `LocalHubTest`, `TestHub` (helper), `PlainHttpTest`, `PrivateCodeTest`, `HubAddressTest`,
`HubLifecycleTest`, `HubTrustTest`, `RemoteAccessTest`, `BroadcastTest`, `BoardPartyTest`, `ScreenFeedTest`,
`PhoneTransferTest`, `WatchTest`, `Beta53Test`, `Beta55Test`, `Beta59Test`, `Beta60RemoteTest`, `Beta62Test`,
`Beta68Test`, `Beta69Test`, `Beta71Test`, `Beta75Test`, `Beta81Test`, `Beta82Test`, `Beta83Test`, `Beta84Test`,
`Beta91Test`, `Rc4Test` (sending/receiving notifications), `Rc17Test` + `Rc17SaveTest` (space check and message, files over 8 GiB, straight into Received, clean-up),
`SendBarTest` (N-356: Share › Send's bar after Send, `sendbar-*.png`), `Part4Test` (J-PAKE pairing over real TLS, a wrong code, someone in the middle, old phones and hubs, the name's Host, mDNS answers and lookup; plain JVM: under Robolectric HubHttp takes its Android path), `Part4PortTest`, `Part4ScreensTest` (`part4-pair.png`, `part4-browsers.png`).

---

## 4. Cloud side (Cloud · Search · Backup)

### Screens (package `dev.nostafobic.qefto`, one file per part; bucket list 4, 2026-12-12)

| File (lines) | What it holds |
|---|---|
| `CloudScreen.kt` (200) | `CloudScreen` (entry, tab switch), `CloudNav`, `CloudHome` (home ↔ explorer ↔ Safe), `CloudFiles`; shared places and kinds (`dirPlace`, `UPLOAD`, `CLOUD_KINDS`, `BACKUP_FOLDERS`, `kindOf`) |
| `CloudSignIn.kt` (440) | `CloudGate`, `CloudSetup`, `SetupStep`, `Welcome`, `ConsentDialog`, `AppIdStep`, `PhoneStep`, `CountryPicker`, `CodeStep`, `PasswordStep`, `QrStep`, `SignedOutStep`; small pieces `Feature`, `Working` |
| `CloudPassphrase.kt` (200) | `NewPassphraseStep`, `RecoveryStep`, `UnlockStep`, `ForgotCloud`, `StartOverDialog` |
| `CloudHomePage.kt` (280) | `CloudHomePage`, `CloudHomeContent` (starred, special folders), `HeroCard`, `SafeCard`; albums: `CloudAlbumsUpkeep` (the home still sorts new uploads), `CloudAlbums` (rc37: the Albums page, place `ALBUMS`, from Photos' title), `CloudAlbumsEdit` (pieces shared in `AlbumsUi.kt`) |
| `CloudBrowse.kt` (430) | `CloudBrowse`: the explorer (rows, picking, open/play, folder tools). One function: grep inside it. rc38: the selection's bars and actions are `CloudSelectionTools` |
| `CloudSelection.kt` (280) | rc38 (N-312): `CloudSelectionTools`, a selection's top bar and Save · Move · Share · Delete · More with their dialogs (rename, details, the Safe, another account, albums, star), shared by `CloudBrowse` and `CloudSearchPage` |
| `CloudBrowseParts.kt` (220) | `CloudEntryRow`, `CloudVideoCard`, `sortCloud`, `cloudDate`/`cloudKind`, `cloudFilesOf`, `NewFolderDialog`, `CloudFolderPicker`, `cloudLibraryItem`, `savedNote` |
| `CloudUploadPicker.kt` (180) | `CloudUploadPicker` (Files browser as picker), `FolderUpload`, `FolderTwinsGate` |
| `CloudSafeScreens.kt` (380) | `SafeGate`, `SafeSetup`, `SafeLocked`, `ForgotSafe`, `DeleteSafeDialog`, `SafeSettingsDialog`, `ChangeSafeSecret`, `SafeCopyOrMove`, `MoveAcross` (cloud ↔ Safe) |
| `CloudSearchPage.kt` (190) | Search tab: `CloudSearchPage`; rc33: This account / All accounts (`searchClouds`, `SearchWhere`); rc38: hold to select (one account's picks, drag to pick a run, `CloudSelectionTools` with More → Show in folder; Move to the Safe via `CloudScreen`'s `CloudNav.toSafe`) |
| `CloudBackupPage.kt` (400) | Backup tab (rc33: the account chip in its title): `BackupPage` (rc3: Active · Done · Failed by `BackupView`; rc34: every account's transfers, `Cloud.ownedTransfers`, Stop/Retry/Clear to each row's account; 2.1.0 rc14: Waiting lists `CameraBackup.queue` too, `QueuedLine` with its Stop → `CameraBackup.skip`), `FolderBackupPanel` (rc34: each folder's account chip, "Backed up to @handle"; 371: `BackupStatus`, always as tall, and what comes with the first folder in `Unfold`s), `TransfersSummary` (Stop all = every account; 2.1.0 rc14: also the automatic backup's card, one "Backing up" card, N-358), `TransferCard`, `TransferLine` (rc26: its own Stop → `Cloud.stopOne`; rc34: `TransferAccounts`, the account's photo, both for a move between accounts), `TransferGroupTitle` |
| `CloudFolderPages.kt` (140) | Full-page folder choices: `BackupFolderPage`, `PhoneFolderPage`, `CloudFolderPage` |
| `CloudAccountsUi.kt` (250) | rc33 (N-307): the account on screen for screens (`rememberShownCloud`, `rememberAccounts`), `stepAccount`, `accountColour`, `accountNamed` ("Sign out of @handle"), the account chip in page titles (`accountChip`), `AccountsSheet`, `AccountRow`, `addAccount`, `AddingPanel` (Cancel while adding), the same place in the next account (`samePlace`, `CarriedPlace`); rc34 (N-308): `AccountChipOf` and `AccountPickSheet` (a folder's account, the share sheet's), `SendToAccount` (Move/Copy to another account: account, its cloud opened, folder, last look), `otherAccountLabel` |
| `CloudSettingsPage.kt` (230) | You › Settings › Cloud: `CloudSettingsPage`, `CloudSettingsContent` (folder list, Tidy now, sign out, start over), `PhoneSpacePanel` (Free up space, Bring back, this phone's backups) |
| `FreeUp.kt` | 371 (N-374): Free up space's list. `FreeUp` (what was found, largest first; `stay` the unticked, `going` what Delete deletes), `FreeUpSheet` (`QeftoListSheet`, All files, five then Show all) |

### Engine (`cloud/`)

`Cloud` is one class spread over several files (N-265): `Cloud.kt` holds its state, start-up and constants; each
part file adds its functions as extensions (`fun Cloud.upload(…)`), so `cloud.upload(…)` reads as before. A caller
outside `cloud/` imports each function it uses (`import dev.nostafobic.qefto.cloud.upload`).
rc32 (N-305/N-306): one `Cloud` per Telegram account. `Cloud.of(context, id)` is an account's; `Cloud.get(context)` is
the account on screen (`CloudAccounts.shown`). Each keeps its state under its own names (`cloud.place`, an
`AccountPlace`: the first account, id `0`, keeps the names from before; others add `-<id>`). Background work names
its account: streams by the address's `?a=`, folder backup by `CloudAccounts.backupAccount`, the notification over
`Cloud.allTransfers()`. rc33 (N-307): screens take the account on screen with `rememberShownCloud()`
(`CloudAccountsUi.kt`); `CloudScreen` keys its pages by account; switching is `CloudAccounts.show`/`step`, signing
out of one `CloudAccounts.signOut`.

```
Cloud.kt (330 lines; the types every screen uses: CloudPhase, CloudSpace, SafePhase, CloudTransfer, CloudProblem;
          the Cloud class's state, init, changed(), constants)
 ├─ CloudAccounts.kt    rc32: the accounts (list, on screen, add/remove up to 5, `resumeAll`), `AccountPlace` (each
 │                      account's names), idle sleep (`watchSleep`, `sleep`, `busyNow`), `close`; rc33: `step` (next
 │                      or previous), `colour` (the ring), `signOut` (another comes on screen first), `checkTwin` (the
 │                      same Telegram account twice, `duplicates`), `signedIn`; rc34: `remove` stops the account's
 │                      backed-up folders (`CameraBackup.forgetAccount`), `busyNow` counts files moving to it
 ├─ CloudAcross.kt      rc34 (N-308 Part C): across accounts: `named`, `knownIndex` (open or saved list),
 │                      `backedUpAnywhere`/`sameContentElsewhere` (backup "treated as one"), `otherAccounts`,
 │                      `sendToAccount` (move/copy to another account), `bringBackEverywhere`
 ├─ CloudConnection.kt  link health (problem mark), the phone's network, reconnect/resume, starting TDLib, app ID
 ├─ CloudAuth.kt        Telegram sign-in: phone, code, password, email, QR; error wording (friendly)
 ├─ CloudChannel.kt     opening the cloud: find or make the channel, its key message, create/unlock/recovery,
 │                      engineFor, refresh; keyStep and channelChoice; rc42: the channel's photo, QEFTO's default
 │                      logo, once the cloud is open (giveChannelPhoto, channelPhoto)
 ├─ CloudAccount.kt     profile, logout, session ended, start over; tidying the log (tidyLog, loadTidy)
 ├─ CloudSafe.kt        the Safe: set up, unlock (passphrase, PIN, recovery, fingerprint), settings, reset, lock
 ├─ CloudFolders.kt     makeFolder, rename (rc26: a taken name refused, `takenNote`, one at a time on `folderOps`),
 │                      move, delete, deleteMany (2.0.1 part 2: one job on the jobs mark, `Jobs.track`), moveAcross (cloud ↔ Safe), ensureFolder, search, location
 ├─ CloudUploads.kt     upload, uploadFiles, uploadFolder(Into), uploadSources (rc34: `elsewhere`, other accounts'
 │                      content), previews sent after
 ├─ CloudDownloads.kt   fetchToCache (rc26: its own `downloadGate`, beside the upload `queue`), streams (streamReader,
 │                      warmStream, nodeFor), safeImage, save, saveAll; rc26: trimTelegramCache (TDLib's cache; rc34: 512 MB shared, `telegramCacheShare`)
 ├─ CloudTransfers.kt   transfer list: jobs, stopTransfers, retry, clearFinished, journal/resumeUploads,
 │                      duplicates, folderTwins, bringBack, deletePhoneBackups; rc26: stopOne/stoppable (one row's
 │                      Stop), dropSharedCopy (a share-sheet copy goes once its upload ends)
 ├─ CloudPreviews.kt    thumbnail, cover/coverFor, preview of an upload, sharp previews, songCover
 ├─ Telegram.kt      TDLib client (TelegramCloud), flood waits; the only file that talks to Telegram
 ├─ UploadResumption.kt rc15: UploadRetry (bounded retries, which failures keep parts), UploadStops (the user's stop), SourceChangedException
 ├─ UploadJournals.kt   rc15: versioned upload journals (part hashes, pending), find/claim, the plan when the cloud opens (carry on, leave for backup, abandon after 7 days)
 ├─ UploadTrace.kt   rc14: each upload part's timing for the beta log (tag `upload`): wait, pace, start, send MB/s, finish; speed-limit notices, flood waits, failures; never names, paths, content or keys
 ├─ CloudEngine.kt   uploads/downloads over CloudBackend (Telegram or in-memory in tests), checkpoints (compact);
 │                   UploadResume/UploadJournal: an upload's place after each part, carried on after QEFTO closed (beta96)
 ├─ CloudIndex.kt    the folder tree as an encrypted log of operations (CloudNode, CloudOp); N-365: safe to read from any thread, what it hands out is a copy
 ├─ CloudIndexFile.kt N-365: the tree kept on this phone, a file per account and one for its Safe (chunks, `epoch`: a sign-out during a save), `paced` saves, `saveIndex`/`savedIndex`/`saveSafeIndex`/`savedSafeIndex`/`forgetIndexes`
 ├─ CloudCrypto.kt   Argon2id, AES-256-GCM STREAM, recovery key
 ├─ DeviceSecrets.kt Keystore-wrapped small secrets (app ID, TDLib key, master key; the list's file key)
 ├─ SafeLock.kt, SafeLockTypes.kt  fingerprint unlock for the Safe; PIN vs password per keychain
 ├─ CameraBackup.kt  folder backup (WorkManager: hourly check + new-file wake-up, `ensureScheduled` at start, rc13), skip already-uploaded files, the "Backup complete" notice;
 │                   2.1.0 rc14: `queue` (a pass's files not started) and `skip` (one passed over this time), for Backup's Waiting list;
 │                   rc20: the running pass's notification (`backupNotice`, `Pass`: bar, bytes, speed, Stop = `CameraBackupStopReceiver`); 2.0.1 part 2: `pass` (the jobs mark);
 │                   rc34: each folder's account (`Settings.accounts`, `accountOf`, `withFolder`, `forgetAccount`), every account checked first
 ├─ PhoneSpace.kt    Free up space (exact copies), Bring back list, this phone's backups (beta96)
 ├─ CloudStars.kt    starred cloud folders (ids, this phone; beta97); rc32: one per account (`cloud.stars`)
 ├─ CloudStreams.kt  qefto-cloud:// data source: play songs/videos from the cloud, decrypted in memory; rc32: `?a=<account>`, `cloudFor(uri)`
 ├─ CloudService.kt  foreground service while transfers run (`noticeRows`: a folder backup's rows are on the backup's own notification, rc20; 376, N-382: it alone decides when to stop, and only for the newest start it was handed, `lastStart`)
 └─ Countries.kt     calling codes for sign-in
```

**Links out:** Player (`CloudStreams` ← `PlaybackService`/`PlayerActivity`/`MiniPlayer`; Safe items show as
"From the Safe"), Files (`Explorer.kt`, `PhoneBrowser` as upload picker, `PhoneFiles` kinds, `AlbumsUi.kt`,
`VideoCards.kt`), photos (`photos/PhotoAlbums` cloud albums, cleared on sign-out), design (`SecretEntry`,
`SecureKeys`, `PinField`: QEFTO's own keyboards for secrets), `BackgroundGuide` (Reconnect), `files/ApkInstaller`
(install from cloud).
**In Bangla (N-387):** the engine's steps, errors and backup lines are written in English (`msg`) and told where they're shown (`told`, `stepText`); `Country.shown` names a country.
**Tests:** `CloudTest` (engine, crypto, index, backup; in-memory backend), `BanglaCloudScreensTest`, `BanglaSafeScreensTest` (every page in Bangla), `SafeScreensTest`, `SafeLockTypesTest`,
`SecureKeysTest`, `Beta28Test`, `Beta34Test`, `Beta35Test`, `Beta51Test`, `Beta56Test`, `Beta72Test`, `Beta77Test`,
`Beta79Test`, `Beta80Test`, `Beta88Test`, `Rc3Test` (Backup's views), `Rc20Test` (the folder backup notification),
`Rc26Test` (downloads beside uploads, taken names, one row's Stop, QEFTO's storage), `Rc26UiTest` (a held card's lift shadow stays outside see-through cards; the Cloud card's compact buttons at large text),
`Rc32Test` (accounts: separate state, the first account's old names, stream addresses, add/remove, sleep, every account's transfers),
`Rc33Test` (switching by a swipe on the top bar's photo and the chip, Settings' switch button and Add account, Cancel and sign-out of one, the same place, Search all accounts, colours, the same account twice),
`Rc34Test` (each folder's account and "treated as one", a signed-out account's folders, Backup's every-account list, the share sheet's chip, the shared Telegram cache, Free up space in every account, backed-up marks, Move/Copy to another account),
`Final371FreeUpTest` (371 part 4, N-374: Free up space's ticks, its list at three sizes, the whole way from Cloud's settings: an unticked file is never deleted; `371-freeup-*.png`),
`Rc37Test` (Albums beside Photos' title, the Albums page; also play marks centred, see Player),
`Rc38Test` (hold to select in Search, its bars, Show in folder, delete; also Files' Search and the lock screen's icon),
`TipGuardTest` (2.1.0 370, N-369; 371, N-372: a tap in every frame of the first run, beside a tip and on its buttons too early; Back, the keyboard, Android's notification question), `Final371TipsTest` (371 part 2, N-372: the page held from its first frame, a side's turn, a spot that never comes, floating tips, the daily card, the motion frame by frame, the lit button, large text sideways, nothing see-through at Basic; `371-tip-*.png`),
`Final371PlayerTest` (371 part 1, N-371: a real player on two small videos, Play and Next at the end, the ended video's shape), `Final371JumpsTest` (371 part 1: the delete window, folder backup, row values, the Safe's settings, Playback; `371-*.png`),
`Final371ShareTest`, `Final371JoinedShareTest` (371 part 3, N-373: an installed app to a browser and to a phone over a connection that breaks, when a copy goes, Stop), `Final371HubServiceTest`, `Final371HubPageTest` (Starting and Stopping, a slow closing, a restart, the page meanwhile, the sign; `371-hub-*.png`), `Final371SendToTest` (who gets it, the list; `371-sendto-*.png`),
`Final376LeaveTest` (376, N-384: one connection kept for request after request, as a browser does: leaving, joining again, refused requests, "not modified"), `Final376MotionTest` (376, N-383: the Safe opening and locking frame by frame, its files never without the screenshot block and never there after a lock out of sight, the cloud opening, the app lock's cover, rows that come later; `376-*.png`), `ServiceStopTest` (376, N-382: a start on its way isn't lost when a service stops: the cloud's, downloads', file jobs'), `Final375Test` and `Final375ScreensTest` (375, N-381: a list's next 300, what its bar says, the bar and its pop-up, every folder in Custom path; `375-*.png`), `Final374ShareTest` (Videos in the theme's colour, hundreds of files in Share; `374-*.png`), `Final373CastTest` (Starting and Stopping a screen share, the page meanwhile; `373-cast-*.png`), `Final373ClipboardTest` (a text for some, who's told what; `373-clip-*.png`), `Final373GuideTest` (the makers, their lists, what a phone says; `373-guide-*.png`), all N-375, `Final373NameTest` and `Final373PicksTest` (the hub's links and name, the clipboard on a joined phone, Change folder, the motions frame by frame, LIVE; `373-pick-*.png`; N-377),
`Rc13ListTest` (2.1.0 rc14, N-358: one Backing up card, every waiting backup file with its Stop; also the player's close, its solid window, tips waiting and following their spot, a storage's top saving into Qefto; `rc13list-*.png`),
`Rc42Test` (the channel's photo: QEFTO's default logo, its colours and the round crop; also the keyboard, see App frame). `Release201Test` (2.0.1-rc1: password Back/Forgot, an account that backs up folders stays awake, the copies' 10-minute timer, a video known by its name, themes, night accents on white, About).

---

## 5. Files side (Browse · Search · Clean · Apps)

| Tab | Screen (in `FilesScreen.kt` unless named) | Helpers |
|---|---|---|
| Browse | `FilesScreen` (entry), `AccessGate` (All files access), `PhoneBrowser`/`PhoneBrowserContent`, `BrowseHome` (kinds, places, `StorageCard`; rc37: `PhoneAlbumsUpkeep` sorts new photos, the albums are `PhoneAlbums`, a page of Images, place `ALBUMS`), `BrowseList` (folder rows, picking), `PhoneSelectionTools` (rc38: a selection's bars and actions, move/copy/ZIP/to the Safe/upload, shared with Search), `FolderPicker`, `SelectionTop`, `SelectionActions`, `FileRow`, `PhoneAlbums`, `PhoneAlbumsEdit` | `files/PhoneFiles.kt` (listing, kinds, sort, search, star, media, duplicates), `Explorer.kt` (explorer kit shared with Cloud and Share), `MediaGrid.kt` (photo grid with drag-select; N-366: `MediaGroups`/`rememberMediaGroups`, the days grouped once), `DragSelect.kt` (rc35: hold and move to pick a run in the video cards and rows), `ImageViewer.kt` (picture viewer), `VideoCards.kt`, `AlbumsUi.kt` |
| Search | `FilesSearchPage` (rc38: hold to select, `PhoneSelectionTools`) | `PhoneFiles` |
| Clean | `CleanPage`, `LargeFiles`, `Duplicates` | `PhoneFiles` (checksums) |
| Apps | `AppsPage`, `AppRow` (back up APKs) | `files/ApkInstaller.kt` (install .apk/.apks/.xapk, `InstallReceiver`) |
| Copy · Move · ZIP · Delete (from `BrowseList`, Search and Clean) | `FilesScreen.kt` (`PhoneSelectionTools`: asks, then says how it went) | `files/FileJobs.kt` (rc20: `FileJobs` runs them on QEFTO's own scope, one at a time; `FileJobService` + `fileJobNotice`: the notification with bar, bytes, speed, Cancel; 2.0.1 part 2: `delete`, `Running.finished` for the jobs mark), `files/PhoneFiles.kt` (`copyInto`, `moveInto`, `zip`, `deleteCounting` count their bytes) |
| You › Settings › Files | `FilesSettingsPage` (hidden files, Player memory › Forget what you watched, cleaning) | `Models.kt` (`showHidden`, `fileSort`, `largeMb`), `PlaybackMemory.kt` |

Photo albums (used by Files and Cloud): `photos/Albums.kt` (rules, books), `photos/PhotoAlbums.kt` (sorting runner,
background `AlbumSortWorker`, phone/cloud items), `photos/PhotoModel.kt` (LiteRT model `assets/photos/kinds.tflite` +
`kinds.txt`, FaceDetector; tests use stand-ins in `PhotoTestKit.kt`).

**Links out:** Cloud ("Upload to Cloud", "To the Safe", backed-up marks via `cloud/Cloud` + `CloudIndex`), Player
(videos and songs open in `PlayerActivity`), Hub (`Explorer.kt` is also Share's Send explorer).
**Tests:** `FilesTest`, `FileSelectionTest`, `Rc20Test` (copy/move/ZIP jobs and their notification), `ImageViewerTest`, `Rc10ViewerTest` (a photo lands in its tile, the tile takes over in the same frame, an opening waits for its own picture), `ClosingPhotoTest` (375: a closing photo leaves with its page, frame by frame; `375-photo-*.png`), `Part5Test` (2.0.1 part 5: the cloud mark on video cards and photo tiles, item 21's empty tile and landing, the grid following the viewer), `PhotoAlbumsTest`, `Beta34Test`, `Beta56Test`,
`Beta77Test`, `Beta79Test`, `Beta89Test` (explorer parts), `Rc38Test` (hold to select in Search).

---

## 6. Player (shared: Media Library, Files, Cloud, Hub's Watch)

```
open: PlayerActivity.open(context, uris, names, index)      (Library, Files, Cloud, notices)
PlayerActivity (PiP actions: pipKeys) ── hosts ──> PlayerUi (stateless screen: controls, gestures, lock, subtitles, Up next card)
      │                        ├─ PlayerDetails.kt (⋯ › Details: PlayingFile.find, the file's size, place and date on its
      │                        │   side; VideoDetails; DetailsSection. 2.1.0, N-352: was PlayerPage.kt, the page under the
      │                        │   picture, its shelf of other videos and the Library's order, all gone)
      │                        ├─ design/Media.kt (seek bar, buttons, SwipeToUnlock), SwipeZones.kt
      │                        ├─ PlayerAmbient.kt (rc23/rc24: ambient mode, the frame's colours glowing around the picture)
      │                        └─ VideoSurface.kt (SurfaceArbiter: one picture owner, FULL/MINI; never Media3's PlayerSurface;
      │                            the full player and PiP draw into a SurfaceView, the bar's small picture a TextureView)
      └─ PlayerLink (in PlaybackService.kt: the shared MediaController)
2.1.0 (owner after rc10, N-352): back to 2.0.0's player. A video opens in its shape (wide: sideways full screen; else
upright filling the screen; the full-screen button for a wide one); Back and × close it and stop it (no page, box or
minimize). Play as audio (⋯ › Audio only): the video track off in the player's TrackSelectionParameters (`audioOnly`,
`videoOff` in PlayerActivity.kt), `PlayerView.asAudio` shows the song screen with Play as video; Always play videos as
audio (`qefto.player` `alwaysAudio`) is applied as PlayerActivity.open's items are set. Songs (and videos as audio)
keep the song screen; ⌄, Back or a swipe down leave it for the song bar.
PlaybackService (MediaSessionService: background audio, notification, sleep timer, SafeMedia hides Safe names)
 ├─ PlaybackMemory.kt  resume point, audio track, speed, repeat/shuffle, Continue watching
 ├─ UpNext.kt          5-second countdown between videos; `controls` (N-371): the media session's player, Play at a video's end = again
 ├─ QuickSeek.kt       2.1.1 (N-390): every jump in a video, the picture following the finger; QuickRenderers (its decoder's speed)
 ├─ PlayerBuffer.kt    how much is kept ready ahead, and the 12 s behind
 ├─ PlayerSubtitles.kt tracks without "default", picture subtitles (CueImage); OwnTracks (N-391): a track picked is the file's own
 ├─ MatroskaSeeking.kt MKV without a usable index (QeftoExtractors): its own index first, else a search by time
 ├─ MkvIndex.kt        2.1.1 (N-392): finds that index (IndexHunt), reads it (MkvIndex, Ebml)
 └─ cloud/CloudStreams qefto-cloud:// sources
MiniPlayer.kt (the song bar above the tab bar while something plays outside the player: rc3 swipe down closes; a video
as audio shows as a song, `MiniState.asAudio`; the floating video box went in N-352) + PlayerHandoff.kt (`VideoHandoff`:
the picture's view and copies of its frame for ambient mode)
```

Media side also has `MediaIndex.kt` (Fix for unjumpable videos). Pictures use `ImageViewer.kt`, not the player.
**Tests:** `PlayerScreenshotTest`, `Part5Test` (2.0.1 part 5: swipe-to-seek by length and speed, `SwipeSeek`; 2.1.1: `SwipeSeek.place`, a small swipe's 3 to 7 seconds, N-389), `FilmPlayerTest` (2.1.1: a real player and controller: picture subtitles again and again, swipe after swipe, MKVs with their index elsewhere), `QuickSeekTest`, `MkvIndexTest`, `Part5bTest` (2.0.1 part 5b: tip kit, walks, floating tips, inline cards, moments, the six themes' fonts), `Beta38Test`, `Beta39Test`, `Beta41Test`, `Beta43Test`, `Beta44Test`,
`Beta45Test`, `Beta46Test`, `Beta47Test`, `Beta48Test`, `Beta51Test`, `Beta52Test`, `Beta57Test`, `Beta79Test`,
`Beta80Test`, `Beta88Test`, `Beta89Test`, `Beta90Test`, `Rc3Test` (unlock knob), `Rc23Test` (edge swipes, zoom to
fill, ambient mode), `Rc24Test` (ambient mode in full screen, mirrored copies, the menu), `Rc31Test` (N-304: no spin after a turn, jump cuts on every
full-screen window; a long track name keeps the section title on one line; the subtitle picked per video,
`PlaybackMemory.saveSubtitle`/`PlayerSubtitles.Choice`), `Rc37Test` (play marks centred on
Continue watching and round buttons), `Part3Test` (seeks show only the loading mark), `Rc3List2Test` (2.1.0 rc3 list part 2:
Details in ⋯, Previous/Next in the middle, the buttons whole while
fading, the resume note on the time's row, Phosphor Light and Fill only), `Rc3List3Test` (2.1.0 rc3
list part 3: a tap hides the controls when paused), `Rc10PlayerTest` (2.1.0, N-352: × and Back close a video upright and in
full screen, the middle's swipe down does nothing, the full-screen button for a wide video, ⋯ › Audio only, the song screen
as audio with Play as video, `audioOnly`/`videoOff`, the page, box and minimize gone; `rc10player-*.png`), `Rc3List4Test` (2.1.0 rc3 list part 4: QEFTO's own blur under pop-ups, kept after leaving and coming back, About over You blurring You and handing it back under the finger, a button's close easing it away; soft edges on scrolling boxes and the player's page; `rc3list4-*.png`), `Rc3List5Test` (2.1.0 rc3 list part 5: the spotlight's white line glowing in the theme's colour over a darker screen, the circle round a tab, the jobs mark growing in and shrinking out in place, and at once with Remove animations; `rc3list5-*.png`), `Rc3List6Test` (2.1.0 rc3 list part 6: Crema and Gallery gone, opening as Light with Light's icon; Show the walks again; the theme grow's card, its pictures, You back where it was, no grow with Remove animations or for the other half; `rc3list6-*.png`), `Rc3List7Test` (2.1.0 rc3 list part 7: the six night themes, the owner's exact colours, words on page and cards, the edges, `OnCard`, the seven retired opening as Dark with Dark's icon, faces, openings ending on their icons, the hub's card rules; `rc3list7-*.png`). For mid-animation checks set
`compose.mainClock.autoAdvance = false` before the click.

---

## 7. Design kit (`design/`, shared by everything)

Rules: no `androidx.compose.material*`, ever; spacing `QeftoSpace`, radii `QeftoRadius`, colours `QeftoColors`, text
`Qefto.type`; read animated values in layout/draw lambdas. Extend the kit instead of styling locally.

| File | What |
|---|---|
| `Tokens.kt`, `Type.kt`, `Theme.kt` | Tokens (colours by role, spacing, radii), typefaces (2.1.0 part 4: `HostGrotesk`, the text face of every theme and Light's and Dark's titles; Geist went to `removed_features/fonts-2.1.0/`), `QeftoTheme` / `Qefto` locals (2.1.0, N-341: `LocalEffects` from `QeftoEffects`; at Basic `LocalGlassStyle`'s quality is `Static`, so no live blur anywhere) |
| `Effects.kt` | 2.1.0 adaptive effect quality (N-341): the kit's side. `EffectLevel` (Basic < Balanced < High), `Effects` (what a level may draw: `buttonBlur`, `frostedWeave`, `highlight`, `shadow`, `heldDepth`, `liveBlur`; N-366: `edgeSteps`, the scroll edge in several blurs or one), `LocalEffects` (High where nothing sets it: tests, previews), `QeftoEffects` (the level shown, set by the engine `EffectQuality.kt`). Read by `ButtonGlass.kt` (and `buttonShadow`), `Sheet.kt` (`sheetBlur`), `Theme.kt`. |
| `Looks.kt`, `Tones.kt`, `Silk.kt` | Themes (`QeftoLook`, `QeftoLooks`, 12 palettes, six by day and six by night since 2.1.0 rc3 list part 7 (N-339: rc19's seven night themes went, the owner's five night sets came, made by `docs/redesign/tools/night_sets.py`; N-359/N-361, the calmer night: no light cards (what drew them, `OnCard` and `QeftoPalette.cards`, went with the checkup's D2), the sets' cards a step of the page (`surface`, `well`, `heroRaised`), the bold colour toned, the main button's `primaryFill`/`onPrimaryFill` (off-white at night, the accent by day; N-362: also the keyboard's Done, the song screen's play button, the tour's centre pieces and the hub pages' `--primary`; icon wells such as the account's initials and Cloud's hero mark are the well at night), all from `docs/redesign/tools/night_sets.py` (the demo's start: `night_unslop.py`); Crema and Gallery went in part 6, N-338), fonts (2.1.0 part 4: `ThemeType` holds each theme's display face; its text is Host Grotesk; no icon style per theme); rc12: `QeftoLooks.retired`/`kept` open a removed theme as Light or Dark; 2.1.0: the seven night palettes come from `docs/redesign/tools/night_palettes.py`, then run `tools/logo/icons.py` and `splash.py`), card tones, the Safe card's lock colour (`safeKey`), the page's backdrop (`qeftoBackdrop`; rc18: the texture over it; 2.1.0 part 2: still and one colour, no silk, glows or sheen; the opening draws the same) |
| `Style.kt`, `PhosphorIcons.kt` (generated: `tools/icons/`) | Motion/Tab bar choices, `IconStyle` (QEFTO's own, Phosphor Light, Fill; 2.1.0 rc3 list part 2: Regular, Bold and Duotone gone); icon lookup (2.1.0 part 4: `PhosphorIcons.filled`, the selected tab's icon in `GlassTabBar` and `MeniscusTabBar`, `QeftoIcon(filled = true)`); rc30 (N-303): `fineSpring`/`FINE_SETTLE` and `MotionStyle.fine*()`, springs for 0…1 shares (page, side, sheet, viewer, press, progress) that ease to the end instead of jumping the last 1 %; N-354: Classic, Calm and Crisp only (Playful and Electric retired, `MotionStyle.of`), every spring in the app critically damped, `QeftoEase` the one ease-out curve for timed motion |
| `Lang.kt`, `Dates.kt`, `BanglaFont.kt` | 2.1.1 (N-387): the language. `tr("English {}", part)`, `msg` (a text kept in a list or enum, shown with `tr`; one saved, thrown or logged in English, shown with `told`; N-388), `trAs` (an English word that needs another Bangla one here), `num` (a written number in the language's digits), `latinDigits` (a Bangla keyboard's digits, for a number or code that's typed), `Dates.kt` (times, days, how long ago, languages' names), `QeftoLang` (which language, its lines from `res/raw/lang_bn.tsv`, written by `docs/redesign/bangla/tools/lang.py`; what a translated text says in English, for a toast's glyph). The Bangla face behind each theme's own (`forText`). `LangTest`, `BanglaScreensTest`, `BanglaMediaScreensTest.kt` (`BanglaPages`: draws a page and finds words left in English, cut or broken; Media's and the player's pages), `BanglaCloudScreensTest.kt` (the Cloud side's and the Safe's), `File.inEnglish()` in `LangTest.kt` (a source file without its `tr(…)`, for tests that look words up in the code) |
| `Primitives.kt` | `QeftoText`, `QeftoIcon`, press wash, basic clickable |
| `ButtonGlass.kt` | 2.1.0 buttons (N-340, the owner's prompt: Material geometry × frosted glass, no bubble): every button's surface and press. `ButtonTone` (Glass, Accent (the main action: `primaryFill`), Chosen (a chosen option: the accent; N-361), Danger, Plain); at night (N-361) Glass and Danger are a solid `well` with the hairline and the top light, no blur, weave, tint or shadow; `buttonSurface` (the theme's surface thinned (`BUTTON_FROST_*`) and tinted toward its words, a hairline whose top catches the light and dims while held; `frostedSpot` on the glass themes' weave; `live` = a real blur (`rememberFrost`, `BUTTON_BLUR`) where the button floats over the recorded app: `chromeTint`, the top bar's; `card` = in the card's colours, solid on a light-card theme's page; Accent: solid, no edge (rc5 list item 4, N-343), a small `glassShadow` by day that lowers while held), `rememberButtonPress` + `buttonFeedback` (a tint of the word colour and a ripple from the finger, `BUTTON_PRESS_IN_MS`/`OUT_MS`, `ButtonEase`; a focus ring; no scale; `touch = false`: the focus ring only, for the tab bar and the segmented control, rc5 list items 5–6), `buttonClickable` (both for hand-made buttons; `onLongClick`), `InsetRoundedShape` (the Chip kind drawn 36 dp in 48). Shapes: `QeftoRadius.button`/`buttonCompact`/`iconButton`/`fab` (`Tokens.kt`), fully round since the rc5 list (item 1, N-343): pills and circles. Sizes (N-344): `ButtonSize` (`Regular` 40 dp, 44 dp stretched, 16 dp ends; `Tip` 34 dp, 14 dp ends; `shape(wide)` for a spotlight round one), `LocalButtonSize` (`TipBody`'s actions set `Tip`), `slimButton` (after `clickable`, before the surface: the pill drawn in the middle of the 48 dp tap box; `ButtonPress.origin` for the ripple). 2.1.0 (N-341): its costly parts follow `LocalEffects` (`Effects.kt`): the live blur, the weave, the top light, the shadows (`buttonShadow`, the FAB's) and the held easing; `BUTTON_FROST_BASIC` for glass themes at Basic. |
| `Controls.kt` (935 lines) | Panels, buttons by action (`ButtonKind`: Primary, Secondary, Danger, Quiet, Link, Chip; 2.1.0, N-340: drawn by `ButtonGlass.kt`; the rc5 list, N-343: pills, `GlassIconButton` and `GlassFab` circles, `GlassSegmented` a pill whose pill highlight glides without stretching, `SEGMENT_INSET`, its options without a press tint; `GlassToggle` on: no edge), `ErrorNote`/`WarningNote`, toggle, field, segmented, select, progress, slider, dialogs, menus, `PairGrid` (371: options two by two, one column where a label doesn't fit: Playback), `SeriesBack` (rc7: a series' small "‹ All videos" chip), rc29: `ChoiceRow` (one choice of a few as a full-width row, radio role, ticked when in use; Save location), rc37: `GlassPillButton` (the wide `GlassIconButton`: glass, an icon and a word; `GlassIconButton` centres a play triangle) |
| `Interaction.kt`, `QeftoFx.kt`, `Feedback.kt`, `DrawnCheck.kt`, `TapOrigin.kt` | `qeftoClickable`/`qeftoCombinedClickable` (N-350: no squish or lift anywhere; cards, rows and tiles press with `ButtonGlass.kt`'s `buttonFeedback`, tint and ripple, as buttons do since N-340; `liquidPress` and `pressShadow` are gone; `QeftoMotion`'s depths stay as arguments only), 371: `Modifier.resting` (dimmed and not tappable for a moment), `RoundTick` (DrawnCheck.kt: a list's round tick, on, off or some; `TickRow`: the whole line, for Send to and Free up space), haptics (rc6: `QeftoHaptics.tapped` ticks every tap unless its action buzzes its own way; `qeftoClickable` and the kit's buttons use it), motion moments, rings/fly icons, drawn tick, pop-ups growing from the tap; N-354: `SentFx`/`rememberSentFx` (a send-like button's success sweep over its pill and its check with "Sent", `GlassButton(sent =)`), `QeftoFx.confirm()` (success's buzz without a sweep) |
| `Textures.kt` (+ `res/raw/texture_linen.webp` and `texture_linen_night.webp`, generated: `tools/textures/textures.py`) | N-366: only the theme on screen's is kept, at the size the screen draws it (`tilePx`, `load(density)`); the rc5 list (Q3, N-345): the night themes have theirs again, rc22's coarser tile (`texture_linen_night`) at rc22's strengths (the five sets solved to change their page as Dark's does); 2.1.0 part 2 (N3): the day themes' finer tile at half strength; rc22 (N-290): every theme draws Linen's tile, each at its own strengths; rc18 (N-286): each theme's texture (`Textures.all`: tile, size, light/shade strengths; `overlay`, `overlayBitmap`, `pageBitmap` for the hub), `rememberTexture`, `drawTexture` (lined up with the window; still since rc21, rc18's scroll parallax removed), `pageSurface` (the top bar's and tab bar's strips), `faintTexture` (the pop-up's glass); rc21 (N-289): frosted cards: `softBitmap` (the tile blurred as much as the chrome's glass, wrapping round; `LoadedTexture.soft`, glass themes only), `FrostedField` (where see-through cards lie; the field draws the soft tile there, `LocalFrostedField`, provided by the shell and Broadcast), `frostedSpot` (the node `glass()` puts on a see-through card); rc22: the frost follows each page's fade while tabs change (`LocalPageShown`, `FrostedField.Frost`; rc30: `Frost.pages`, outlines added with `addCard`, no `Path.op` per frame, `MAX_FROST_PAGES`) |
| `Glass.kt`, `Backdrop.kt` | Surfaces (`glass`; rc28 (N-301): `glass(button = true)` for button tiles (kinds, Hub's tiles, albums), raised as in Dark in every theme (`buttonFill`, `BUTTON_FILL_FLOOR`); rc27 (N-300): a card is `raisedCard`, the page's weave showing through it (`CARD_FILL_*`), `cardSheen`, `litEdge` and a `glassShadow` (`CARD_SHADOW_*`); `raised = false` for chips, icon buttons, fields, floating bars, fallbacks (`control = true`: a chip or select, the well at night); N-361 (the calmer night): at night every card, tile, control and floating bar is `nightBlock` (solid `surface` or `well`, `NIGHT_HAIRLINE`, no shadow, sheen or weave), `chromeGlass` included, and the pop-ups too (N-362, `Sheet.kt`'s `sheetGlass`); rc21: a see-through card in a glass theme tells the field to frost the texture under it, `frostedSpot`; rc12: `glassShadow`, a shadow drawn outside a see-through shape only (rc30: made once per shape and size in `Shadows`, an LRU; a press shadow at the first press), on the pop-up glass, tab bar, notice card and the selection/Send bars; rc7: rc5's frost taken back, N-262; rc11: see-through on a pop-up's glass, `LocalOnGlass`; `chromeGlass`: the frosted tab bar and mini player, `CHROME_*`; `chromeTint`: the top bar's glass-tinted pills and buttons) and the blurred backdrop the notice card samples (`FrostSource`, `drawFrost` with `grey`, `frost`; rc10: `backdropUpper` records the shell's top bar for the card's blur, `rememberFrost(spread, tame)`, `frostPin`) |
| `TipKit.kt` | 2.0.1 part 5b (N-322): the tip kit from the owner's sheet: `TipKind` + `TipMark` (bulb, QEFTO mark, i/✓/! on the theme's accent/success/caution), `tipColor`/`tipInk`, `TipBody`, `TipAction`, `TipBubble` (a solid card with a tail, `TipBubbleShape`; always whole on the screen, grows out of its spot), `TipInline` (striped card), `TipSpotlight` (every tip on a spot (`SpotTip`): the dim `SPOTLIGHT_DIM` with the spot cut out, dots, Skip/Next; the rc5 list, item 3, N-343: the hole is the element itself in its own shape, `spotlightHole`, no line or glow (rc3 list part 5's `spotlightRing`/`spotlightGlow` and a tab's 56 dp circle are gone); the bubble keeps `SPOTLIGHT_GAP` from it; 371, N-372: only its buttons close it, a tap beside it lights up the main one (`GlassButton(lit)`, `buttonLit`), its motion is `TipLight` and `TIP_*_MS`; `blockTouches` and `rememberTipReady` (`TIP_GUARD_MS`): its buttons answer once it's all there; `SpotRoom`: a tall card is lit only between the bars), `tipAnchor(id, shape)` + `TipAnchors` (`of`, `wholeOf`, `topOf`, `shapeOf`)/`LocalTipAnchors` (spots by name, root coordinates, and each one's outline; tab bars (a tab's lit pill), Files' storage card, Cloud's backup card and Free up space, Albums, the QEFTO mark, the day/night switch) |
| `Sections.kt` | rc16 (N-282): a section as its own card: `SectionCard` (header with icon (or a `picture` in its own colours, `SECTION_PICTURE`), title, detail, value or chevron; rc31: the value at most `VALUE_SHARE` of the row, `atMostShare`), `SectionHeader`, `SectionLabel` (a part of a section: small icon, name, choice), `Unfold` (373: its moving part alone is `Unfolding`; 371: rows that come and go with an option, eased, the page or sheet moving with them), `sectionSurface`/`sectionShape` (on a page a card; on a pop-up's glass a lighter film with a hairline, corners parallel to the pop-up's). Used by You (`YouCards`), Audio and subtitles, Playback, Safe settings and every side's Settings page. N-360: `SectionHeader`'s tappable row is not clipped (its pill clip cut the top left off the icon on a two-line row; the press stays in its shape through `buttonFeedback`). |
| `SteadyBars.kt` | rc35 (N-309): `steadyStatusBars`, `steadyNavigationBars`: the system bars' room whether they show or not, for the shell's bars, pages, notices and the mini player (and the player's box target), so bars sliding in after full screen or the picture viewer never move them |
| `Glide.kt` | 374 (N-380): motion that holds on a slow phone and with long content. `Chase` (a value after a moving target, the spring's exact step: the Glass tab bar's pill, pop-ups' heights), `WithinScreen`/`heightSpring` (what's beyond the screen is passed over at once: `Unfold`, `ViewSwitch`), `glidingHeight` (a pop-up's window onto its content; `ViewSwitch(last = true)` for a long list at its end) |
| `ViewSwitch.kt` | 373 (N-377): what a page or a pop-up shows changing in place. `ViewSwitch` (one view slides or fades into another's place, the height glides), `NoteUnder`/`NoteFold` (an error or warning that unfolds with its gap), `PairOrOne`/`GivingWay` (a row's second control gives way to the first; from the hub's join form), `rememberLast` (what a part still shows while it folds away), `clipHeight`, 376: `ComingRows` (a few rows that come and go while they're looked at; a long list has `animateItem`); 374: its height goes through `heightSpring` (`Glide.kt`) |
| `Sheet.kt` | 371 (N-374): `SheetWindow` is the window every pop-up is in, `QeftoListSheet` a pop-up with a lazy list whose title and buttons stay put. 373: `QeftoStepSheet` a pop-up of steps that slide (Save location, Upload a folder); 375: `scrolls` leaves a step to its own lazy list (`sheetList`), `sheetIsShort` says there's little room. rc5: `QeftoSheet`, rc16: `sectioned` (cards closer to the edges, `SHEET_SECTIONED_SIDE`; 371: `SHEET_HANDLE_ROOM` beside a side panel's grab bar), every pop-up (`GlassDialog`, `GlassMenu`, `GlassSelect`'s choices): slide-up sheet, a right side panel in landscape, drag/pull/tap/Back to close (rc7: a solid card over a plain shade, `SHEET_SHADE`); rc11: a floating glass card (`SHEET_GAP`, `SHEET_RADIUS`) over a blur (`SHEET_BLUR`; 2.1.0 part 4, N-336: QEFTO's own, `OwnBlur` on the page or the pop-up below, `SheetStack`, `sheetBlur`, `release` after a button's close, `SHEET_HAND_BACK_MS`; no `FLAG_BLUR_BEHIND`), the shade cut out under the card, `sheetGlass` (light glass by day; N-362, the calmer night: a night pop-up is `nightBlock` in `surface`, no shadow or faint texture, and rc11's dark film (`behindLight`, `brightestBands`, `filmFor`) went), `glassPalette`, `LocalOnGlass` (outlined chips in `Controls.kt`, film fields; false on a night pop-up, which draws as the page), `LocalInSheet` (N-362: any pop-up, glass or not: its section cards' corners and entrance), `SheetBlurForTests`; rc3 list part 6: `LocalSheetClose` (what's in a pop-up closes it with its own move), `QeftoSheet(scroll =)` |
| `ScrollEdge.kt` | rc22 (N-290): `scrollEdgeBlur`, on the shell's pages: a page scrolled up under the top bar blurs (four copies, 2–28 dp, mixed by height) and dims the higher it goes, after the owner's ColorOS recordings; live blur only (the shell keeps its solid top strips otherwise); `EDGE_*`. 2.1.0 part 4 (N-336): `softEdges` (ScrollState, LazyListState, or px hidden above/below): soft top and bottom edges for any scrolling box (blur and fade, the fade alone without live blur; `SOFT_EDGE`, `SOFT_AT_EDGE`, `hiddenAbove`/`hiddenBelow`), on pop-ups, the player's page, `GrowWindow`, lists inside pop-ups. N-366: `EdgeSteps`: High mixes every copy (`FullEdgeBlur`, `FullSoftBlur`), Balanced one (`OneEdgeBlur`, `OneSoftBlur`) |
| `LockTurn.kt` | 376 (N-383): the padlock that swings open or shut over the Safe as it opens and locks |
| `GlassTabBar.kt`, `MeniscusTabBar.kt`, `PageMotion.kt`, `QeftoOverscroll.kt` | Tab bars (rc11: frosted, `chromeGlass`; the Meniscus bar's dark wash `MENISCUS_WASH`), page switch/glide/swipe (376: `PageMotion.Open`, for what a lock or a permission stands before; rc6: `HeaderPin` keeps several marks, so a view's own pages can pin their band under the view switch's; `rememberPartSlide`/`partSlide` glide a part of a list that changes in place, a series among the videos), pull mark (beta98: the pill's edges, zoom and pops take the Motion style's springs, `PillEdges.lead/trail(style)`; segmented switches in `Controls.kt` use `motion.tab()`); rc22: `PageFrame` provides its page's fade (`LocalPageShown`) for the frost; 375: and where the page is now (`LocalPagePlace`, a `PagePlace`), for something drawn over the whole app that belongs to it, `pullMarkColor` (the pull mark and end dots in the theme's colour); 2.0.1: a refresh fades the page to `REFRESH_VEIL` and back, `PullRefresh.round`/`refreshRound()` (`CountUp` counts again, panels read their state again) |
| `Toast.kt`, `Banner.kt`, `Alerts.kt` | rc7: one ColorOS 17 card for toasts and notices, the same in every theme (`NoticeBody`, `NoticeColors` `NoticeLight`/`NoticeDark` by the phone's dark mode, `NoticeType`, round call buttons for accept/decline, the only frost left; rc8: sideways-only `dragToDismiss`; rc9: measured from the owner's ColorOS 16/17 screenshots: `noticeGlass` (blur `NOTICE_BLUR` with colours boosted `NOTICE_VIVID` via `rememberFrost(blur, saturation)`, an even `NoticeColors.glass` wash, a hairline of light top and bottom, grey shadow), the `NOTICE_*` sizes, `NoticeTime` (time + arrow, opens cut-short words), `CallBody` (ColorOS's red/green call buttons), grey pills as wide as their words, `noticeEnter`/`noticeExit`/`noticeSwap` (no bounce); rc10: the motion from the owner's ColorOS recording (`noticeEnter` spring, `dragToDismiss` with velocity, `NOTICE_FLING`/`NOTICE_FAR`), `pressGlow` on the pills and call buttons; `NOTICE_SIDE`/`NOTICE_UNDER_BAR` in `Banner.kt` for the margins); Toasts (rc4: one at a time, the newest morphing into the card showing; `ToastGlyph`, `toastParts` title/line, `FloatingCard` shared with notices, `GlyphTile`, `NoticePill`, `glyphInk`; the host sits at the top in `QeftoShell` and `BroadcastActivity`), top notices (`TopBanner(actions = BannerAction…, framed)` on the same card: the compact ask used by `IncomingFiles`), error/warning marks and notes |
| `GrowWindow.kt` | 2.0.1 part 2: `GrowWindow` (a compact card that grows out of a top-bar mark and back, `anchorBounds`), `PopCard` (a centred pop-up that leaves into a mark or fades); moves read in placement (`placeWithLayer`) |
| `Media.kt`, `Skeleton.kt`, `TransferRate.kt` | Player controls (rc32: `playGlyphShift`; rc37: `PlayGlyph`, the play triangle centred in any round button), loading skeletons, speed/time left |
| `AccountChip.kt` | rc33 (N-307): `AccountChip` (32 dp account photo in its colour ring, a swap mark, 48 dp touch), `accountRing`, the swipe that switches accounts on a photo (`swipeToSwitch`, `swipeShown`, `SwipeSwitch`); the colours are `QeftoColors.account` in `Tokens.kt` |
| `ClockDial.kt` | A 12-hour clock face with one draggable hand (beta97: Pick a time…) |
| `CodeBoxes.kt`, `PinField.kt`, `SecureKeys.kt`, `SecretEntry.kt` | Code boxes and copy, QEFTO's own PIN pad and keyboard |
| `QeftoMark.kt` (generated: `tools/logo/`, keep `QeftoMark.kt.in` in step) | The logo |

**Tests:** `CheckupPicksTest` (N-367: Settings over the tab, the three-tab bar's width, the sort sheet at the screen's foot, the join form's opening, no weave at Basic; `picks-*.png`), `CheckupPart3Test` (E23: every tab of the four sides, a phone folder and a cloud folder at 360×640 with text at 1.3: a heading on each, nothing tappable past the sides; `small-*.png`), `CheckupPart2Test` (N-366: one blur at Balanced beside High, one texture at the screen's size, days grouped once and as before in four time zones; `checkup2-*.png`), `NoBounceTest` (N-354: every motion style's damping 1, the scan for underdamped springs and `snapTo(1.x)` pops, the tab bars without pop or splash, the red mark still, `sent-*.png`: the Sent button's sweep and check in all 12 themes), `EffectQualityTest` (2.1.0 effects, N-341: Auto's decisions on a fake clock, where it starts, ceilings, a locked level, the shadow per level, `effects-*.png` per theme, You → Style), `Rc8CardsTest` (N-350: rows keep their size under the finger and after it, the press tints and fades, a picked file row keeps its size), `Rc7ButtonsTest` (N-349: no light round a glass button's top or round ends, the main action flat with a hairline shadow, the switch without stretch or overshoot), `ButtonGlassTest` (2.1.0 buttons: every kind in all 12 themes on a card, the page and a picture, `buttons-*.png`; pills, not N-340's 12 dp corners; a press tints without shrinking and leaves no ring), `Rc5List1Test` (the rc5 list part 1, N-343: no edge on the night sets' bold fills, no press tint on tabs and segments and none left by a swipe, the spotlight's hole the element itself, `rc5list1-*.png`), `Rc5List2Test` (the rc5 list part 2, N-344/N-345: buttons drawn 40, 44 and 34 dp in a 48 dp tap area, the night themes' texture again by rc22's rule with their light cards plain, the player's page from the shelf, full screen upright's swipe up giving the page back; `rc5list2-*.png`), `PressWashTest`, `Beta67Test` (contrast), `Beta78Test`, `Beta80Test` (buttons, toasts, errors in every
theme), `Beta84Test`, `Beta89Test` (skeleton, tap origin), `Rc3Test` (pull mark and end dots in their gaps), `Rc5Test` (sheets, side panel), `Rc28Test` (the privacy page can't be skipped, a wrong Safe PIN stays on the pad, button tiles show the texture like Dark in every theme, words on them, `rc28-*.png`), `Rc30Test` (page, bar and press springs end without a jump, a pushed page glides into place, shared shadows, frost without `Path.op`, Linen's and Velvet's fonts, `rc30-files-*.png`), `Rc29Test` (Back from a place returns to the Files home, no Downloads kind or Starred row, the trail, Cloud's trail and Search, Save location's rows, settings cards' full-width buttons, `rc29-*.png`), `Rc6Test` (a tick per tap, cards sink, series glide, Send's places slide), `Rc7Test` (one card in every theme, no shake, solid cards, no glow by the profile picture, the series chip, the notice's 10 s, stops aren't failures, cloud saves), `Rc9Test` (the notice card's ColorOS proportions, pills, arrow; pictures over dark and light scenes in both modes), `Rc10Test` (the card's blur over the top bar, entrance, swipe rules, round shadow while swiped, held-button glow; Share's narrower incoming card), `Rc11Test` (frosted chrome in six themes and both bars, the sides menu frosted and its grow, floating glass pop-ups and their readable dark glass, the solid fallback and landscape panel, the notice tile in the card's middle, every QEFTO icon in the middle of its box), `Rc27Test` (raised cards: words over every texture, the weave through a card and not a chip; compact kinds and their words on a narrow phone with large text; Dark's violet Safe; the Albums label's gap), `Design1Test` (2.1.0 design part 1: the night themes' 60/30/10 in OKLCH, one toned set of status colours, the plain Safe card, `design1-cloud-<theme>.png`, `design1-safe-<theme>.png`), `Design2Test` (part 2: every night page one colour and still, a day page still with its weave, no glow on the home card, a song without a cover plain, no texture at night and a finer, half-strength one by day, the hub's pages follow; `design2-*.png`), `Rc3List1Test` (2.1.0 rc3 list part 1: About's logo and words, the code button whole on a narrow phone with large text, no Library count line, Phosphor Light whatever was saved, the jobs mark without the hub's transfers; `rc3list1-*.png`; the refresh lock is in `Beta94Test`, Sign out's place in `Rc33Test`). Look at `app/build/screenshots/*.png` after UI changes.

---

## 8. Cross-side links (read both sides only for these)

| Shared file | Used by | A change here can break |
|---|---|---|
| `Explorer.kt` | Files, Cloud, Hub Share, Media Library (selection bar, delete dialog, rc2: `PruneSelection`; rc27: `KindGrid`/`KindItem`/`KindTile`, the compact kinds on the Cloud and Files homes and Share's Send; rc29: `PlaceTrail`/`rememberPlaceTrail`, where Back goes in the Files browser and `CloudFiles`) | rows, selection bar, menus on four sides, kinds, Back's trail |
| `VideoCards.kt`, `VideoGroups.kt` | Media Library, Files, Cloud | video grids, series grouping |
| `AlbumsUi.kt`, `photos/*` | Files, Cloud | albums on both sides (rc37: `AlbumsTitleButton` beside Photos'/Images' title, `AlbumsPage`) |
| `ImageViewer.kt`, `MediaGrid.kt` | Files, Cloud, frame | picture viewing, photo grids |
| `DragSelect.kt` | Files, Cloud, Media Library (rc35, N-309) | move a finger to select: `rememberDragSelect` + `dragSelect` on the list, `dragSelectable(key)` on each card or row, `EdgeScroller` (also used by `MediaGrid.kt`), `edgeSpeed`, `swept` 374: `asSet`, a selection to look things up in |
| `files/PhoneFiles.kt` | Files, Cloud (upload, kinds), Hub Share, photos | listings everywhere |
| `PhoneBrowser` (`FilesScreen.kt`) | Files, Cloud upload picker | picking files to upload |
| `MediaEngine.kt` | Media, Hub (broadcast tracks, screen cast), `MediaIndex` | downloads and broadcasts |
| Player (section 6) | Media, Files, Cloud, Hub Watch | playback everywhere |
| `cloud/CloudStreams.kt` | Cloud, Player | cloud playback |
| `PlayerDetails.kt` (`PlayingFile.find`) ← `files/PhoneFiles.kt` (`category`), `cloud/` (the account's index), `CloudBrowseParts.kt` (`cloudDate`) | Player ← Files, Cloud | ⋯ › Details' size, place and date (N-352; the page's shelf went) |
| `CloudAccountsUi.kt` (`rememberShownCloud`, `AccountRow`), `design/AccountChip.kt` | Cloud, frame (top bar, You), Files (backed-up marks), Open with (share sheet's `ShareAccount`) | which account a screen shows, switching |
| `cloud/CloudAcross.kt` (`knownIndex`, `backedUpAnywhere`), `cloud/PhoneSpace.kt` (`copiesIn`) | Cloud (folder backup, Free up space), Files (`BackupMarks`: every account's files) | what any account on the phone already has |
| `IncomingFiles.kt`, `ShareNotices.kt` | Hub, frame (all sides) | notices, `transferTotals` |
| `TabDots.kt` | frame ← Hub (`Sharing`: files asking, broadcast); Share, Broadcast sections | red dots |
| `Jobs.kt`, `JobsMark.kt` | frame ← Hub (`Sharing`), Files (`FileJobs`), Media (downloads), Cloud (transfers, backup pass, `deleteMany`) | the jobs mark, its window, the pop-up |
| `HubMark.kt` | frame ← Hub (`HubService`, `PhoneSend`, `Sharing`) | the hub mark and its window |
| `Tips.kt` (`Tips.used`) | frame; called from Player (`PlayerUi.kt`), Cloud (`CloudBrowse`, `CloudSettingsPage`, `CloudSafeScreens`), Files (`FilesScreen` Clean, `AlbumsUi`), Hub (`ShareScreen` Clipboard), `DragSelect.kt`; reads Cloud (`CameraBackup`, `CopiesAutoClear`, the accounts' indexes) and `AppLock` | tips: what's already used, where Guide goes (`ShareNav.clipboard`) |
| `ImageViewerState.showing` (`ImageViewer.kt`) → `MediaTile`, `ViewerFollow`/`MediaGridTouch.reveal` (`MediaGrid.kt`) | Files, Cloud (photo grids and albums) | item 21: the tile left empty while its picture is open, the grid kept on it |
| `LocalPagePlace` (`design/PageMotion.kt`) → `ImageViewerState.page` (`ImageViewer.kt`), given by `FilesScreen.kt` and `CloudBrowse.kt` | Files, Cloud | 375 (N-381): a closing photo leaves with its page |
| `design/GrowWindow.kt` | frame (jobs mark, hub mark) | `GrowWindow` (a card grown out of a mark), `PopCard` (centred, leaves into a mark) |
| `Models.kt` (`Preferences`, `GrabStore`) | everything | settings, queue |
| `Storage.kt` | Media, Hub, Cloud, Files | where files are saved |
| `StorageTidy.kt` | frame (start), Cloud (`pruneOpened`, `SHARED`) | rc26: QEFTO's own storage: share-sheet copies and upload scratch left behind removed at start, opened copies capped, the beta log's "QEFTO's storage" line |
| `OpeningProgress.kt` | Cloud, Files, design | open progress rings |

---

## 9. Bug triage: symptom → files

| Symptom | Read |
|---|---|
| Taps ignored after pull to refresh (or taken while it refreshes: the page is locked then, `PullNode.onPointerEvent`), the pull mark, the bottom dots (or their colour), the page's fade while it refreshes | `design/QeftoOverscroll.kt` (`QeftoOverscroll`, `PullToRefresh`, `pullMarkColor`, `REFRESH_VEIL`, `refreshRound`) |
| Pages under the top bar: blurred at rest, too sharp or too dim when scrolled, a band behind the bar | `design/ScrollEdge.kt` (`scrollEdgeBlur`, `EDGE_*`), `ui/shell/QeftoShell.kt` (where it's put, `TitleCollapse`, the strips kept without live blur); `Rc22Test` |
| Content cut by a hard line where a box scrolls (a pop-up, a list in a pop-up), or soft where it shouldn't be | `design/ScrollEdge.kt` (`softEdges`, `SOFT_EDGE`), the box's own `softEdges(...)` before its scroll (`Sheet.kt`, `GrowWindow.kt`); `Rc3List4Test` |
| Crash when switching sides/tabs, wrong tab after swipe | `ui/shell/QeftoShell.kt`, `design/PageMotion.kt`, the tab bar in use (`design/GlassTabBar.kt` / `design/MeniscusTabBar.kt`), `AppChrome.kt` (dispatch) |
| A red dot that won't go, or is missing | `TabDots.kt` (rules, sources), `AppChrome.kt` (feeds it, tab seen), the section's screen (`ShareScreen.kt`, `HubScreen.kt` Broadcast) |
| Top bar progress mark: a job missing or wrong, "3 / 12" off, Cancel does nothing, the pop-up shows (or not), the mark popping in or out with no motion | `Jobs.kt` (each side's `…Job(s)`, `JobRuns`, `Jobs.stop`), `JobsMark.kt` (`JobsUi.look`: which job pops up; `JobPopup.wait`: how soon; `JobsMarkEnter`/`JobsMarkExit`, `JOBS_MARK_*`), `design/GrowWindow.kt` (grow and shrink) |
| Hub mark's words, or its hold window | `HubMark.kt` (`hubActivity`, `HubWindow`) |
| A page's grey explanation under its title shows again, never shows, or goes too soon; a count or path under a title missing | `ui/shell/PageIntros.kt` (`PageIntros`, `PageVisit`), `ui/shell/Page.kt` (`LargeTitle`'s `summary` vs `intro`, the scaffolds' `LocalPageVisit`), the page's own `LargeTitle` call (its `PageIntro` key) |
| A tip shows too often, for something already used, or not at all; its words; Guide goes to the wrong place | `Tips.kt` (`Tips.all`, `choose`, `facts`, `used` callers in §8), `AppChrome.kt` (when one is picked, `tipGuide`), `ui/shell/QeftoShell.kt` (the slot); `Part5Test` |
| A tip closes without its buttons, or its buttons don't answer; its motion; the button that lights up | `design/TipKit.kt` (`TipSpotlight`, `TIP_GUARD_MS`, `rememberTipReady`, `blockTouches`, `TipLight`, `TIP_*_MS`), `design/ButtonGlass.kt` (`buttonLit`), `Tips.kt` (`TipCard`); `TipGuardTest`, `Final371TipsTest` |
| A tip comes late, not at all, or in the middle of a scroll; the page doesn't answer (held for a tip) | `TipStage.kt` (`due`, `holding`, `settled`, `inView`, `TIP_HOLD_MS`), `Tips.kt` (`Tips.due`), `AppChrome.kt` (`tipQuiet`, `tipCovered`, `tipWalked`); `Final371TipsTest` |
| Something that floats over a page is see-through where nothing is blurred (Basic effects, Android 11) | `design/Backdrop.kt` (`chromeGlass`, `floatsSolid`), `design/Glass.kt` (`solid`); `Final371TipsTest` |
| A spotlight, floating tip or inline card in the wrong place, a hole the wrong shape or size, the wrong colour in a theme, or showing again | `design/TipKit.kt` (`TipBubble` placement, `TipSpotlight`, `spotlightHole`, `tipColor`/`tipInk`), `Tips.kt` `TipLayer` (`TAB_SPOT`, the hole's shape from `TipAnchors.shapeOf`), the spot's `tipAnchor` and the shape it passes (page file), `Tips.kt` (`walks`, `pages`, `seen`, `inlineOpen`), `AppChrome.kt` (which shows when); `Part5bTest`, `Rc5List1Test` |
| A photo closing: no empty spot in the grid, it doesn't land in its tile (or lands beside it, or the tile blinks after), the grid doesn't follow | `ImageViewer.kt` (`showing`, `LANDED`, `loaded`, `PULL_*`, the drop's offset), `MediaGrid.kt` (`MediaTile`'s alpha, `ViewerFollow`, `reveal`, `boundsOf`/`tileAt` with the grid's side padding `start` from `rememberMediaGridTouch`), the grid's `boundsOf` in `FilesScreen.kt`/`CloudBrowse.kt`; `Part5Test`, `ImageViewerTest`, `Rc10ViewerTest` |
| Android closes Qefto with "startForegroundService() did not then call startForeground()", or a transfer's notification stays with nothing moving | `cloud/CloudService.kt`, `DownloadService.kt`, `files/FileJobs.kt` (`FileJobService`), `HubService.kt`: `stopSelf(lastStart)`, never a bare `stopSelf()`; `ServiceStopTest` |
| A photo stays on the page that comes when its own page leaves (Back twice, quickly) | `ImageViewer.kt` (`away`, `staying`, `closedAt`), `design/PageMotion.kt` (`PagePlace`), `page =` where the viewer is opened; `ClosingPhotoTest` |
| A page's own bar (Send, Queue, a selection) missing, left behind, or the tab bar over it | `ui/shell/QeftoShell.kt` (`ShellBars.leaving`), the page's `DisposableEffect` on `LocalShellBars`; `Final375ScreensTest`, `SendBarTest` |
| Sideways swipe on a video moves too little or too much | `SwipeZones.kt` (`SwipeSeek`, `SwipePace`), `PlayerUi.kt` (the horizontal drag in `VideoStage`); `Part5Test` |
| Top bar, You sheet, hub mark, theme switch | `AppChrome.kt` (+ `ThemeGallery.kt`, `StylePicker.kt`, `AppIcons.kt`) |
| Picking a theme: the card's lift or grow wrong, a flash between themes, You coming back after it (it shouldn't since rc10's list), the icon question missing after | `ThemeGrow.kt` (`ThemeGrowHost`, `ThemeGrowWindow`'s steps, `ThemeGrowScene`, `themeGrowRect`), `ThemeGallery.kt` (`pick`: when it grows), `AppChrome.kt` (`themeGrow`, `themeGrowFrame` on the frame), `design/Sheet.kt` (`LocalSheetClose`); `Rc3List6Test` |
| Opening / splash / launcher icon | `QeftoActivity.kt`, `QeftoIntro.kt`, `IntroScenes.kt`, `SplashLooks.kt`, `AppIcons.kt`, manifest aliases |
| The keyboard leaves a blank band above it, or pushes the top under the status bar | `AndroidManifest.xml` (`windowSoftInputMode="adjustResize"` on `QeftoActivity`, `BroadcastActivity`; rc42), `ui/shell/Page.kt` (`imePadding`), `design/Sheet.kt` (sheets: their own window) |
| Analyze or a download closes QEFTO, or "The download engine couldn't start" | `MediaEngine.kt` (`init`: a `LinkageError` becomes a message), `app/proguard-rules.pro` (rc39: the zip extra fields youtubedl-android's unpacking makes by reflection), `app/build.gradle.kts` (`checkEngineKeeps`, `prepareEngine`); the engine unpacks again whenever `libpython.zip.so`/`libffmpeg.zip.so` change size; `Rc39Test` |
| Subtitles missing after a download, Save subtitles only | `MediaEngine.kt` (`fetchCaption`, `downloadCaption`, `captionByYtDlp`, `CaptionText`), `FastYouTube.kt` (`asVtt`) |
| A loaded subtitle file doesn't show | `PlayerActivity.kt` (`subtitlePicker`, `chooseLoadedSubtitle`), `PlayerSubtitles.kt` |
| Link won't analyze / download fails / wrong format | `DownloadScreen.kt`, `MediaEngine.kt`, `FastYouTube.kt` (YouTube), `OutboundPolicy.kt`, `DownloadProgress.kt` |
| Download notification, scheduled downloads (Pick a time…) | `DownloadService.kt`, `DownloadScheduler.kt` (`When.Custom`, `customAllowed`), `DownloadScreen.kt` (`WhenRow`, `PickTimeDialog`), `design/ClockDial.kt` |
| Open with QEFTO / Upload to QEFTO Cloud from other apps | `OpenWith.kt`, manifest filters, `PlayerActivity.open` (ClipData grant) |
| Folder upload asks about files already in the cloud | `cloud/CloudTransfers.kt` (`folderTwins`), `cloud/CloudUploads.kt` (`uploadFilesIn` moves), `CloudUploadPicker.kt` (`FolderTwinsGate`, `FolderUpload`), `FilesScreen.kt` (`sendToCloud`) |
| Starred folders (rc29: no Starred list; starred folders in Places) | Files: `files/PhoneFiles.kt` (`Starred`), `FilesScreen.kt` (`BrowseHome`, folder tools); Cloud: `cloud/CloudStars.kt`, `CloudHomePage.kt` (`CloudHomeContent` starred), `CloudBrowse.kt` (folder tools, More) |
| A long list lags, or its first rows come late (a channel, hundreds of files in Share); queueing many freezes | `DownloadScreen.kt`, `Playlists.kt` (`Reading`), `MediaEngine.kt` (`analyzePlaylist`), `Models.kt` (`GrabStore.saveJobs`), `ShareScreen.kt` (`SendingPanel`, `ReceivedList`); `Final374Test`, `Final374ScreensTest`, `Final374ShareTest` |
| Rows cut or a gap between them; a pop-up or a part of a page that jumps, shoots up or waits; the tab bar's pill off its tab | `ui/shell/Page.kt` (`PageRows`), `Explorer.kt` (`cardItems`), `design/Glide.kt`, `design/GlassTabBar.kt` (`PillEdges`); `Final374ScreensTest` |
| Queue rows, retry, cancel | `QueueScreen.kt`, `Models.kt` (`DownloadJob`, `GrabStore`), `MediaEngine.kt` (cancel) |
| Library list, Continue watching (also Files and Cloud videos) | `LibraryScreen.kt`, `VideoCards.kt` (`ContinueWatching`, `continuing`), `PlaybackMemory.kt`; cloud: `CloudBrowseParts.kt` (`cloudLibraryItem`) |
| Video black (or a black bar picture) | `VideoSurface.kt` (`SurfaceArbiter`), `PlayerActivity.kt` (`VideoSurface(..., texture = true)`), `MiniPlayer.kt` (the bar's MINI picture) |
| A video closing, not closing, or minimizing; Play as audio / Play as video / Always play videos as audio wrong | `PlayerActivity.kt` (`minimize`, `stop`, `playAsAudio`, `audioOnly`, `videoOff`, `refresh`'s `asAudio`), `PlayerUi.kt` (`BackHandler`, the × in `VideoStage`, `PlaybackOptions`' Audio only, `AudioLayout`'s chip), `MiniPlayer.kt` (`MiniState.asAudio`); `Rc10PlayerTest` |
| A swipe on the video does the wrong thing (brightness/volume, the middle), or a video opens in the wrong shape or turns when it shouldn't | `PlayerUi.kt` (`videoZone`, the vertical drag in `VideoStage`), `SwipeZones.kt`, `PlayerActivity.kt` (`refresh`'s `fitted`, `lockOrientation`, `PlayerRotation`) |
| Drag to select: doesn't start, picks the wrong run, edge scroll too slow/fast | `DragSelect.kt` (`dragSelectLayer`, `EdgeScroller`, `edgeSpeed`, `EDGE_*`), the page's `rememberDragSelect` entries (`FilesScreen.kt` `BrowseList` and `FilesSearchPage`, `CloudBrowse.kt`, `CloudSearchPage.kt`, `LibraryScreen.kt`), `MediaGrid.kt` (`mediaGridTouch`) for photos |
| ⋯ › Details wrong (size, where, added) | `PlayerDetails.kt` (`PlayingFile.find`, `DetailsSection`), `PlayerActivity.kt` (`loadWhere`) |
| Player controls, gestures (swipe zones upright and full screen; rc23: swipes from the top/bottom edge left to the system, `fromSystemEdge`, `systemEdgeBands`), lock (`SwipeToUnlock`, `accentOnWhite`), skip, Up next | `PlayerUi.kt` (`VideoStage`), `design/Media.kt`, `SwipeZones.kt`, `UpNext.kt` (`controls`: Play and Next at a video's end); the picture's shape: `PlayerActivity.kt` (`ScreenKind.sizeOf`), `MiniPlayer.kt` (`MiniState.next`), `Final371PlayerTest`; rotate lock: `PlayerActivity.kt` (`PlayerRotation`, `lockOrientation`) |
| Zoom to fill (pinch only), ambient mode (glow upright and in full screen's bars, ⋯ switch; frames not read: beta log) | `PlayerUi.kt` (`VideoStage`: `fillScale`, `pinchFill`, `ZoomNote`; `PlaybackOptions`), `PlayerAmbient.kt` (`rememberAmbientLight`, `AmbientGlow`, `mirrorEdges`, `AmbientLog`), `PlayerActivity.kt` (`frame`, `setAmbient`, prefs `ambient`), `PlayerHandoff.kt` (`VideoHandoff.capture`) |
| Seeking fails in a file, or a film from the cloud takes long to open where it was left | `MatroskaSeeking.kt`, `MkvIndex.kt` (the log's "MKV of … min" lines), `MediaIndex.kt`; `Beta45Test`, `MkvIndexTest`, `FilmPlayerTest` |
| A swipe or jump in a video sticks, flickers or loses its sound | `QuickSeek.kt`, `PlayerUi.kt` (`follow`, `letGo`, `WAIT_MS`), `PlayerActivity.kt` (`seekTo`, `clock`), `PlayerBuffer.kt`; `QuickSeekTest`, `FilmPlayerTest` |
| A video stops at once with an error when opened again | the log's "Playback error"; `PlayerSubtitles.kt` (`OwnTracks`); `FilmPlayerTest` |
| Subtitles / audio tracks | `PlayerSubtitles.kt`, `PlaybackMemory.kt`, `PlayerActivity.kt` (track menus) |
| Notification / lock screen / PiP buttons | `PlaybackService.kt` (`SafeMedia`: Safe names hidden), `PlayerActivity.kt` (`pipKeys`) |
| Hub won't start / address / certificate | `HubService.kt`, `HubRuntime.kt`, `HubTls.kt`, `HubScreen.kt` (`HubHome`, `startHub`) |
| Start or Stop freezes, flickers, stays on Starting or Stopping, or gives Wi-Fi advice too soon | `HubService.kt` (`run`, `open`, `close`, `HubSwitch`), `HubViewModel.kt` (`snapshot`), `HubScreen.kt` (`HubHome`), `HubSign.kt`; `Final371HubServiceTest`, `Final371HubPageTest` |
| A sent file arrives broken or as JSON, "sent" too early or never, a copy that stays behind | `Sharing.kt` (`outgoingStep`, `tidy`, `SendCopies`), `HubLibrary.kt` (`Covered`, `reached`, `letGo`, `KEEP_COPY_MS`), `HubHttp.kt` (`/api/received/`), `assets/hub/transfer.js` (`gone`); `Final371ShareTest` |
| Send to: the order, the ticks, who gets it | `SendTo.kt`, `ShareScreen.kt` (`SendPage`), `design/DrawnCheck.kt` (`TickRow`, `RoundTick`); `Final371SendToTest`. Clipboard's (373): `HubBoard.kt` (`targets`, `seenBy`), `HubScreen.kt` (`ClipboardPage`), `HubRuntime.kt` (`clip`), `assets/hub/hub.js` (`renderClipTo`), `assets/hub/transfer.js` (`targets`); `Final373ClipboardTest`, `tools/hub/clip-check.mjs`; on a joined phone `Sharing.kt` (`JoinedRoom.clip`, `clipTo` in the hub's state, `postText`), `Final373NameTest` |
| Browser can't pair / warning page / http vs https | `HubHttp.kt` (`session`, `upgrade`, `plainHttp`), `HubHello.kt`, `HubAccess.kt`, `assets/hub/hub.js` |
| Phone ↔ phone send/receive, join a hub | `Sharing.kt`, `PhoneSend.kt`, `HubLibrary.kt`, `IncomingFiles.kt`, `ShareScreen.kt` |
| A phone can't pair: "That code didn't work", "Install QEFTO…" (a PRISM phone or hub, 2.0.1 part 6: `HubHello.LEGACY`, `X-PRISM`), a new code after a wrong one | `PhoneSend.kt` (`pake`, `pakeStep`), `HubPake.kt` (`PakeDesk`), `HubAccess.kt` (`pairingSecret`, `failedPairing`, `oldPhoneAt`), `HubHttp.kt` (`/api/pake`, `/api/pair`), `HubScreen.kt` (`PairSheet`, `JoinForm`) |
| `qefto.local` doesn't open, opens the wrong hub, or comes in after the address (373) | `HubName.kt` (`NameResponder`, `settled`, `HubName.ask`/`reach`), `HubService.kt` (`awaitName`), `HubRuntime.kt` (`names`, `nameUrl`, `vpnUrls`), `HubLinks.kt`, `HubHttp.kt` (`localNames`), `HubTls` SANs |
| Browser → phone upload slow or stuck | `assets/hub/transfer.js`, `digest.js`, `HubLibrary.kt` (`chunk`, `finish`) |
| "Not enough free space" from the hub, a big file refused, a half-written file in Received | `HubLibrary.kt` (`capacity`, `noRoomMessage`, `accept`/`cancel` with the sink), `HubReceived.kt`, `Storage.kt` (`GrabFiles.begin`, `PendingSave`, `freeSpace`), `HubRuntime.kt` (`autoSave`) |
| Received notice / Retry | `ShareNotices.kt`, `Sharing.kt` |
| Send/receive notification, Live Update chip, "18 MB / 2.98 GB" in any transfer notification | `TransferNotices.kt` (`HubTransferNotices`, `LiveUpdate`), `ShareNotices.kt` (`ReceivedNotice`, `ShareActionReceiver`), `DownloadService.kt`, `DownloadProgress.kt`, `cloud/CloudService.kt` (`cloudNotice`) |
| Share sheet "Send with QEFTO Hub" | `HubSendActivity.kt` |
| Broadcast studio / files / tracks | `BroadcastActivity.kt`, `BroadcastSession.kt`, `BroadcastMedia.kt`, `BroadcastTracks.kt` |
| Screen cast; its start or stop freezes, or stays on Starting or Stopping (373) | `ScreenCaster.kt` (`end`), `ScreenFeed.kt`, `ScreenCastService.kt` (`begin`, `end`, `turn`), `BroadcastActivity.kt` (`TurnLine`, `OnAir`), `HubSign.kt` (`CastSign`), `assets/hub/live.js`; `Final373CastTest` |
| In a browser a request fails for no reason, a page comes without its design, "Can't reach the host" though the hub is on | `HubHttp.kt` (`serve`, `emptied`, `useGzipWhenAccepted`): what one request leaves on the connection spoils the next; `BroadcastSession.kt` (`closeWires`); `Final376LeaveTest`, `tools/hub/leave-check.mjs` |
| Web player / watch party | `assets/hub/watch.js`, `watch.html`, `watch.css`, `BroadcastSession.kt` (`Party`); 371: `tools/hub/watch-check.mjs` (the list's name, what plays next, the search bar and the length on a picture in every theme) |
| Watching in the app | `watch/WatchActivity.kt`, `watch/WatchClient.kt`, `watch/LiveDecoder.kt` |
| QR scanner | `QrScan.kt` |
| Remote access / VPN notes | `RemoteAccess.kt`, `HubTls.kt`, `HubScreen.kt` (`RemotePage`) |
| Web page too big, too small or scrolls on a phone | rc8: the end blocks of `assets/hub/hub.css` and `watch.css` (root size from the screen; every other length in rem; upright touch screens take the phone layout) |
| Web pages' colours/fonts, page not following the app's theme | `WebThemes.kt`, `HubRuntime.theme`, `HubHttp` (`X-Qefto-Theme`), `assets/hub/themed.css`, `theme.js` |
| Telegram sign-in, flood waits, session ended | `cloud/Telegram.kt`, `cloud/Cloud.kt` (phases), `cloud/CloudAuth.kt`, `cloud/CloudAccount.kt` (`sessionEnded`), `CloudSignIn.kt` (setup steps) |
| Passphrase, unlock, "couldn't read your key" | `cloud/CloudChannel.kt`, `cloud/CloudCrypto.kt`, `cloud/DeviceSecrets.kt`, `CloudPassphrase.kt` (`UnlockStep`) |
| A new, empty cloud made although the account has one (from PRISM too) | `cloud/CloudChannel.kt` (`findChannel`), `cloud/Cloud.kt` (`CHANNEL_TITLES`, `marked`: "QEFTO Cloud"/"PRISM Cloud" and both markers); the cloud's data labels keep "prism" on purpose (N-323) |
| The channel still called "PRISM Cloud", or a name the user chose was changed | `cloud/CloudChannel.kt` (`nameChannel`, once per channel: secret `channelNamed`), `cloud/Cloud.kt` (`renaming`, `LEGACY_DESCRIPTION`, `RENAMED_DESCRIPTION`); N-324 |
| Qefto closed by Android, too much memory, previews that flash or look soft | the log's `memory` lines (`MemoryLog.kt`), `PictureMemory.kt`, `PlayerBuffer.kt` |
| Cloud folders wrong / missing / duplicates (or gone after a restart: `cloud/CloudIndexFile.kt`) | `cloud/CloudIndex.kt`, `cloud/CloudEngine.kt`, `cloud/CloudFolders.kt`, `cloud/CloudChannel.kt` (`refresh`) |
| Upload/download stuck or slow, speed in the notification | `cloud/CloudEngine.kt`, `cloud/Telegram.kt` (`TelegramLimits.slowed`), `cloud/CloudService.kt` (`cloudNotice`), `cloud/CloudTransfers.kt`, `cloud/CloudUploads.kt`, `cloud/CloudDownloads.kt` |
| Upload didn't carry on after QEFTO closed, parts left in Telegram | `cloud/CloudEngine.kt` (`upload` resume, `abandon`, `PartWriter`), `cloud/CloudTransfers.kt` (`journal`, `resumeUploads`), `cloud/CloudCrypto.kt` (`encrypt` prefix) |
| Free up space / Bring back / this phone's backups | `FreeUp.kt` (the list, what's ticked), `cloud/PhoneSpace.kt`, `cloud/CloudTransfers.kt` (`bringBack`, `deletePhoneBackups`), `CloudSettingsPage.kt` (`PhoneSpacePanel`); `Final371FreeUpTest`, `Beta96Test` |
| Empty folders left on the phone after a move into the Safe, or a folder gone that shouldn't be | `cloud/CloudUploads.kt` (`uploadFolderInto`, `dropEmptied`); `Beta88Test` |
| Cloud song/video won't play | `cloud/CloudStreams.kt`, `PlaybackService.kt` |
| Safe (PIN, fingerprint, move in/out) | `cloud/SafeLock.kt`, `cloud/SafeLockTypes.kt`, `cloud/CloudSafe.kt`, `cloud/CloudFolders.kt` (`moveAcross`), `CloudSafeScreens.kt`, `design/SecureKeys.kt`; how it opens and locks: `CloudScreen.kt` (`CloudHome`, `NoScreenshots`), `design/LockTurn.kt`; `Final376MotionTest` |
| Folder backup | `cloud/CameraBackup.kt`, `CloudBackupPage.kt` (`FolderBackupPanel`; the page jumping as a folder is turned on: `BackupStatus`, `design/Sections.kt` `Unfold`, `Final371JumpsTest`), `CloudFolderPages.kt`; which account / sent twice across accounts: `cloud/CloudAcross.kt`, `cloud/CloudUploads.kt` (`elsewhere`); an account off screen not backing up (2.0.1): `CameraBackup.accountsBackingUp` (kept awake by `CloudAccounts.shouldSleep`/`resumeAll`), `retrySoon` |
| Move or copy to another account | `CloudAccountsUi.kt` (`SendToAccount`), `CloudSelection.kt` (menu), `cloud/CloudAcross.kt` (`sendToAccount`) |
| Folder backup notification (bar, "3 of 40 files", Stop), shown twice | `cloud/CameraBackup.kt` (`CameraBackupWorker`, `backupNotice`, `notification`, `CameraBackupStopReceiver`), `cloud/CloudService.kt` (`noticeRows`), `cloud/CloudTransfers.kt` (`dropBackupRows`) |
| Copy/move/ZIP of phone files: no progress, stops when the screen is left | `files/FileJobs.kt` (`FileJobs`, `FileJobService`), `FilesScreen.kt` (`PhoneSelectionTools`), `files/PhoneFiles.kt` |
| Folder backup only runs with Back up now (nothing goes up by itself) | `cloud/CameraBackup.kt` (`schedule`, `ensureScheduled`, `stop` must keep the automatic jobs while backup is on), `CrashLog.kt` (`QeftoApplication` calls `ensureScheduled`), the phone's battery limits (`BackgroundGuide.kt`, shown in `FolderBackupPanel`) |
| An interrupted upload starts over, sends parts again, or a changed file is mixed with old parts | `cloud/CloudEngine.kt` (`upload`/`uploadOnce`, `PartWriter` hashes), `cloud/UploadResumption.kt`, `cloud/UploadJournals.kt`, `cloud/CloudTransfers.kt` (`withJournal`, `resumeUploads`), `cloud/CloudUploads.kt`; DECISIONS N-281; `Rc15Test` |
| QEFTO takes a lot of storage (Android's Data / Cache) | the beta log's `storage` lines (`StorageTidy.kt`), `OpenWith.kt` (`copyIn` → share-cloud), `cloud/CloudTransfers.kt` (`dropSharedCopy`), `cloud/CloudDownloads.kt` (`trimTelegramCache`, cloud-open), `CloudSettingsPage.kt` (Clear downloaded copies, Clear copies after I leave), `cloud/CopiesAutoClear.kt` (2.0.1: the 10-minute timer after leaving QEFTO, `CopiesClearWorker`, cleared at the next start if Android stopped QEFTO) |
| Cloud uploads slow (measure first) | beta log lines tagged `upload` (`cloud/UploadTrace.kt`, fed by `CloudEngine.upload`, `TelegramCloud.sendFile`/`awaitSent`, `Telegram.patiently`, the speed-limit listener in `CloudChannel.kt`); DECISIONS N-280 |
| Connection drops in the background; a guide step opens the wrong screen (the log's `guide` lines say which) | `BackgroundGuide.kt`, `PhoneMaker.kt` (`BackgroundSteps.open`, `found`, `MakerSwitches`), the manifest's `<queries>`; `Final373GuideTest`; `cloud/CloudConnection.kt` (`reconnect`) |
| Files list / access / sort / star | `FilesScreen.kt` (`BrowseList`, `AccessGate`), `files/PhoneFiles.kt`, `Explorer.kt` |
| Back from a folder lands on the wrong page (Files or Cloud) | `Explorer.kt` (`PlaceTrail`), `FilesScreen.kt` (`PhoneBrowserContent`: `open`, `back`), `CloudScreen.kt` (`CloudHome`'s trails and Search's `FROM_SEARCH` step, `CloudFiles`: `go`, `up`) |
| Clean: large files, duplicates | `FilesScreen.kt` (`CleanPage`, `Duplicates`), `files/PhoneFiles.kt` |
| Apps backup / install APK, Cloud → Upload → APKs (rc3: Not installed / Installed, `ApkView`) | `FilesScreen.kt` (`AppsPage`, `CloudAppsPicker`, `PhoneBrowserContent`), `files/PhoneFiles.kt` (`installedApks`), `files/ApkInstaller.kt`; `CloudUploadPicker.kt` |
| Photo albums wrong or slow | `photos/PhotoAlbums.kt`, `photos/PhotoModel.kt`, `photos/Albums.kt`, `AlbumsUi.kt` |
| Picture viewer | `ImageViewer.kt`, `MediaGrid.kt` |
| Photos under the wrong day, or the grid slow while picking | `MediaGrid.kt` (`groupByDay`, `MediaGroups`), `rememberMediaGroups` in `FilesScreen.kt` and `CloudBrowse.kt`; `CheckupPart2Test` |
| A colour/contrast issue in one theme | `design/Looks.kt`, `design/Tokens.kt`, `design/Tones.kt` |
| A night theme (Dark, Orchid, Cobalt, Espresso, Radar, Jade): words hard to read on a card or button, a card or button not a solid step of the page, a shadow or the weave under one, the main button not in the theme's colour (374, N-378), a bright colour outside the selection (N-361) | `design/Looks.kt` (the palettes; solve with `docs/redesign/tools/night_sets.py`), `design/Glass.kt` (`glass`'s night branch, `nightBlock`), `design/ButtonGlass.kt` (`buttonSurface` at night, `Accent`/`Chosen`), `design/Controls.kt` (field, segmented), `design/Backdrop.kt` (`chromeGlass`), the tab bars; pop-ups: `design/Sheet.kt` (`sheetGlass` at night); a hand-made main action or icon well: grep `QeftoColors.Accent` (`PrimaryFill` for a main action, the well for an icon well); the hub's pages: `WebThemes.kt`, `themed.css`; `CalmNightTest`, `CalmNightScreensTest` (every side, pop-ups, the gallery at night), `Rc3List7Test` |
| Effects: a level that doesn't change, changes too often, or draws wrong (Auto, High, Balanced, Basic) | `EffectQuality.kt` (`EffectGovernor`'s constants, `assessDevice`, the listeners), `design/Effects.kt` (what each level draws), `design/ButtonGlass.kt`, `design/Theme.kt` (Basic → `GlassQuality.Static`); `EffectQualityTest` |
| A text in the wrong language, its Bangla words or digits, a missing Bangla letter; a date or "ago" in the wrong one | `design/Lang.kt`, `design/Dates.kt`, `design/BanglaFont.kt`, `docs/redesign/bangla/bn.tsv` then `tools/lang.py`; the first language: `Lang.first`; the switch: `YouCards` (`AppChrome.kt`), `TourLanguage` (`WelcomeTour.kt`) |
| Button / toast / dialog looks (a button's shape, glass, edge light, shadow, press, ripple, focus ring: `design/ButtonGlass.kt`, `ButtonGlassTest`, `Rc7ButtonsTest`) | `design/ButtonGlass.kt`, `design/Controls.kt`, `design/Toast.kt`, `design/Banner.kt`, `design/Backdrop.kt` (`frost`), `design/Alerts.kt` |
| A theme's texture (too strong or faint, words hard to read on it, a band under the bars, moving when it should hold still, missing on the hub's pages), or sharp through a see-through card (not frosted), or frosted patches on the wrong page while tabs change | `design/Textures.kt` (`Textures.all` strengths, `softBitmap`, `FrostedField`, `frostedSpot`, `LocalPageShown`, `pageSurface`), `design/Glass.kt` (`glass`), `design/Silk.kt` (`qeftoBackdrop`), `design/PageMotion.kt` (`PageFrame`'s fade), `ui/shell/QeftoShell.kt` (strips, `LocalFrostedField`), `tools/textures/textures.py` (the picture), `WebThemes.texture`, `assets/hub/theme.js`; `Rc21Test`, `Rc22Test` |
| Pop-up / sheet / menu / dropdown behaviour (slide, drag to close, landscape panel, blur behind, glass, words hard to read on it; the blur gone or flashing after another app, a pop-up over another one) | `design/Sheet.kt` (`QeftoSheet`, `sheetGlass`, `OwnBlur`, `SheetStack`; `Rc3List4Test`; at night `CalmNightScreensTest`), `design/Controls.kt` (`GlassDialog`, `GlassMenu`, `GlassSelect`, `GlassChoiceChip` on glass) |
| Tab bar / mini player glass, the top bar's glass buttons | `design/Backdrop.kt` (`chromeGlass`, `chromeTint`), `design/GlassTabBar.kt`, `design/MeniscusTabBar.kt`, `MiniPlayer.kt`, `AppChrome.kt` |
| Sides menu (hold the logo): blur behind, pieces, the grow into a side | `SidesMenu.kt`, `AppChrome.kt` (`sidesFrame` on the frame), `ui/shell/QeftoShell.kt` (`instantTurn`) |
| A square or box inside see-through glass (a shadow showing through) | `design/Glass.kt` (`glassShadow`, not `Modifier.shadow` under glass) |
| A move that flicks or jumps as it ends (page, side, sheet, viewer, progress bar, press bounce) | the spring's `visibilityThreshold`: `fineSpring`/`MotionStyle.fine*()` in `design/Style.kt` for 0…1 shares; `design/PageMotion.kt` (`pageShare`), `design/Interaction.kt` (`QeftoMotion`), `design/Controls.kt` (`progressSpring`); `Rc30Test` |
| Something jumps as an option brings or takes a row with it; a row's value that starts in the wrong place | `design/Sections.kt` (`Unfold`, `SectionLabel`), `design/ViewSwitch.kt` (373: a view, an error or a second control that changes in one frame); `Final371JumpsTest` and `Final373PicksTest` read such moves frame by frame |
| A row that comes or goes while the page is open pops in or out | `design/ViewSwitch.kt` (`ComingRows`), or `animateItem` in a lazy list; never `entrance()`, which is for a page that has just opened |
| A hitch as a page opens or Back starts | first-frame work on the UI thread: `design/Glass.kt` (`Shadows`), `design/Textures.kt` (`FrostedField.area`), the new page's composition; `Rc30Test` |
| An icon off the middle of its button | its vector in `res/drawable/ic_*.xml` (Phosphor's come from `tools/icons/phosphor.py`); `Rc11Test.everyQeftoIconSitsInTheMiddle` |
| The notice card's look (ColorOS 16/17, the same in every theme) or its blur | `design/Toast.kt` (`FloatingCard`, `NoticeBody`, `NoticeColors`, `NOTICE_*`, `noticeGlass`), `design/Backdrop.kt` (`rememberFrost(blur, saturation, spread, tame)`, `drawFrost`, `backdropUpper`), margins `design/Banner.kt` (`NOTICE_SIDE`) used by `ui/shell/QeftoShell.kt` (which also records the top bar for the card's blur) |
| App lock | `AppLock.kt`; its cover lifting off: `Final376MotionTest` |
| Crash on the phone only with a regex | ICU vs JVM regex: escape braces (`Beta49Test` scans literals) |

---

## 10. Build, test and release pipeline

- Build files: `build.gradle.kts`, `settings.gradle.kts` (JitPack only for TDLib and NewPipe), `gradle/libs.versions.toml`,
  `app/build.gradle.kts` (version, build types `debug`/`release`/`optimized`, ABI splits, SHA-256 pins
  `verifyTdlib`/`verifyNewPipe`/`verifyLitert`, rc39: `checkEngineKeeps` after R8 (the engine's zip extra fields keep their constructors), APK excludes), `app/proguard-rules.pro` (R8 keeps: since rc1 R8 runs
  on `release` and `optimized`, names kept; code reached by name from native code or reflection needs a rule here,
  guarded by `Rc1Test`), `app/src/main/baseline-prof.txt` (startup profile for QEFTO's interface, rc1; list a new
  screen file there).
  - After a change to rules or libraries: build `assembleOptimized`, then check the APK's classes with
    `dexdump` (build-tools) and `app/build/outputs/mapping/optimized/usage.txt` (what R8 removed).
- Cloud container: `export ANDROID_HOME=/root/android-sdk` (install the command-line tools if missing; see
  `docs/NEXT_SESSION.md` › "Build in the cloud container"); add `--init-script tools/cloud/mirror.gradle` when Maven
  Central answers 429.
  - Focused: `./gradlew :app:testDebugUnitTest --tests '*Beta88Test*' --console=plain`
  - Full: `./gradlew :app:testDebugUnitTest --console=plain`, then `./gradlew :app:lintDebug :app:assembleOptimized --console=plain`
  - APK to send: `app/build/outputs/apk/optimized/app-arm64-v8a-optimized.apk` →
    `QEFTO-<version>-<code>-arm64-v8a-optimized.apk`.
- Code scanning: `.github/workflows/codeql.yml` (what it skips: `.github/codeql.yml`): JavaScript, Python and the workflows on every push to `main`; the app's Kotlin once a week and by hand, compiling only the debug version (GitHub's Default setup builds three at once and runs out of memory; it must stay off, or these results are refused).
- CI: `.github/workflows/android.yml` ("Android build"), never on a push (owner, N-243): started by hand (Actions → Android build → Run workflow: arm64 only / all phone types (four per-CPU APKs) / universal / none, tests on or off), on pull requests into `main` (tests and lint) and Mondays 03:17 UTC (tests and lint). It builds the optimized APK (uploaded first, kept 7 days); reports and screenshots only when a test fails (3 days). From a session: `gh api -X POST repos/nostafobic-dev/qefto/actions/workflows/android.yml/dispatches -f ref=main -f "inputs[apks]=arm64 only" -F "inputs[tests]=false"`.
- Generators: `tools/logo/` (logo, launcher vectors, `brand.png`, theme icons; `owner-logo.svg` (+ `owner-logo.png` to compare) is the owner's personal logo for About, N-332, not QEFTO's; its vector is `res/drawable/owner_logo.xml`), `app/motion/add_inlay_letters.py` (2.0.1 part 6: Q E F T O in the Inlay lettering, `qefto_inlay.ttf` and the hub's `wordmark.woff`), `app/motion/build_vector_font.py` (`qefto_vector.ttf`), `tools/icons/phosphor.py`,
  `tools/photos/kinds.py`, `tools/textures/textures.py` (rc18: the themes' textures; `--preview DIR`), `tools/hub/send-check.mjs`,
  `tools/hub/big-send-check.mjs`, `tools/hub/theme-check.mjs`, `tools/hub/watch-check.mjs`, `tools/hub/clip-check.mjs`, `tools/hub/leave-check.mjs` (376: what the broadcast page says as you leave and come back).
- For the current list of release documents to update, follow [Ground rules](../CLAUDE.md#ground-rules).
- **Stable release (2.0.0, N-316):** `./gradlew :app:assembleRelease` → `app/build/outputs/apk/release/app-<abi>-release.apk`,
  package `dev.nostafobic.qefto` (no suffix), signed by `signingConfigs.release` from `local.properties` `qefto.release*` or
  `QEFTO_RELEASE_*` (keystore path or `QEFTO_RELEASE_KEYSTORE_BASE64`, decoded to `app/build/signing/`); Telegram app ID from
  `QEFTO_TELEGRAM_API_*`; 2.0.1 part 6: each also from its old name (`prism.*`, `PRISM_*`, where the owner's key and app ID are kept; `oldName`/`environmentSetting`). A `QEFTO:` warning at configuration time when either is missing. Publish as a GitHub release
  `v<version>` with `QEFTO-<version>-<abi>.apk` assets, their SHA-256 and the certificate's SHA-256 in the notes.
- Repository documents for people (2.0.0): `README.md`, `INSTALL.md`, `GUIDE.md`, `PRIVACY.md` (= `app/src/main/assets/privacy.md`),
  `SECURITY.md`, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, `.github/ISSUE_TEMPLATE/` (bug, feature, links), `.github/pull_request_template.md`;
  `release_note.md` (the next GitHub release's text), `.gitattributes` (what GitHub's language bar counts). The logo is `docs/screenshots/logo.png` (from `tools/logo/qefto-logo.png`; no document shows it since the README got its banner). The release badge (shields.io) shows only while the repo is public.
- **The store listing** (`fastlane/metadata/android/en-US/`, read by F-Droid): title, descriptions, `changelogs/<versionCode>.txt` (at most 500 characters, one per release) and eight pictures and a banner: `ReadmeShotsTest.store*` draws the screens, `tools/readme/hub-page.mjs store` the browser, `tools/readme/store.mjs` lays them out (claims, colours, what is lifted out), `tools/readme/store.py` writes the files (`--check`: lengths, sizes, the current versionCode's changelog). The steps are at the top of `store.mjs`.
- **The documents' pictures** (`docs/screenshots/*.webp`, used by README, INSTALL and GUIDE), in the store listing's style: `ReadmeShotsTest` draws the app's screens with made-up files (skipped unless `QEFTO_README_SHOTS=1`) and `tools/readme/hub-page.mjs` the browser's pairing page (after `Rc18TextureTest.theHubMakes*`), all into `app/build/screenshots/readme-*.png`; `tools/readme/pages.mjs` lays them out (the banner, the README's four tiles, the themes, the guide's rows of three, and GitHub's social preview, which isn't in the repo); `tools/readme/shots.py` packs them (45 KB a picture, 400 KB in all; `--check` checks sizes, links and alt text). `tools/readme/draw.mjs` is what `pages.mjs` and `store.mjs` share: the phone, the lifted piece, the logo's pieces, the drawing. Commit a picture only when it's final: git keeps every version.

## 11. Removed features (not compiled)

`removed_features/` keeps code taken out of the app, each with a README to restore it: `remote-tunnels/` (own tunnel,
bore, SSH; beta75), `wifi-direct/` (Wi-Fi Direct + Fast transfer; M93) and `cloud-duplicates/` (Cloud → Places →
Duplicates; beta94) and `themes-rc11/` (Sorbet, Polar, Afterhours, Signal; rc12) and `themes-rc19/` (Kiln, Voltage, Modena, Grove, Fizz;
rc19) and `themes-2.1.0/` (Crema, Gallery; 2.1.0 rc3 list part 6) and `night-themes-2.1.0/` (Obsidian … Slate; part 7) and `fonts-rc30/` (Linen's and Velvet's old fonts; rc30) and `fonts-2.0.1/` (the six serif themes' old fonts; 2.0.1). Gradle never builds that folder.

## 12. Project roadmap

| Stage | State |
|---|---|
| beta01 → beta92 | Done: the four sides, themes, player, hub, cloud, files, albums (history: `RECALL.md`, `CHANGELOG.md`, `docs/ROADMAP.md`) |
| beta93: clean-up before stable | Done (M93, N-218: Wi-Fi Direct to `removed_features/`, dead code and unused libraries out; leftovers finished 2026-12-11) and this map (N-219) |
| beta94: the owner's list, batch 1 (fixes) | Done (N-220…N-227) |
| beta95: batch 2 (player) | Done (N-228…N-230) |
| beta96: batch 3 (cloud transfers) | Done (N-231…N-234) |
| beta97: batch 4 (new features) | Done (N-235…N-237) |
| beta98: batch 5 (design) | Done (N-238…N-240) |
| rc1: release candidate (item 13: R8 on, startup profile) | Done (N-241); waiting for the owner's phone test |
| rc2: item-1 loopholes | Done (N-242); the owner tested it (rc2 test list, 14 items) |
| rc3: rc2 list, batch A (fixes: 1, 2, 3, 6, 9, 12, 13, 14) | Done (N-244…N-250); waiting for the owner's phone test |
| rc4: rc2 list, batch B (toasts, notifications, Live Updates, hub notices: 4, 5, 11) | Done (N-252…N-255); waiting for the owner's phone test |
| rc5: rc2 list, batch C (slide-up frosted sheets, frosted glass: 7, 8) | Done (N-256…N-258); waiting for the owner's phone test |
| rc2 list, batch D (tap feel: 10) | Left; the owner's answers are N-251 |
| Stable release steps | Left (owner's decisions of 2026-12-08 in `docs/NEXT_SESSION.md`): the owner's phone test of rc1; release signing with the owner's own key from a GitHub secret (never in the repo); app ID `dev.nostafobic.qefto`; TDLib built from Telegram's source in GitHub Actions; signed release on a tag |
| After stable | Open-source release, then desktop, then new features (`docs/FUTURE.md`) |
