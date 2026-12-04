# RECALL: memory of the first PRISM session

Read this first in a new session, then `docs/FUTURE.md` (the plan) and `CLAUDE.md` (working rules). It summarises a long conversation so nothing important is lost.

---

## 1. Who and what

- **Owner:** nostafobic-dev (AKA ISeeBlueZz). Built PRISM V1.2.0-android and wrote a master audit of it (`docs/reference/v1.2.0-master-audit.md`), merging their own notes with Claude's and ChatGPT's reviews.
- **PRISM** = *Processing, Retrieval, Integration, Storage & Management*. An Android media app: download (yt-dlp), convert and edit (FFmpeg), Vault (MP4Vault V2 encrypted backups), local HTTPS **Hub** (pair browsers, share files, clipboard), **Broadcast** (stream media files to viewers with codes, watch party), Library + player.
- **License:** GPL-3.0 (the owner chose it; youtubedl-android is GPL-3.0).
- **Repo:** `nostafobic-dev/PRISM` on GitHub (**public**). The first session couldn't push and the owner uploaded zips. From the beta05 baseline on (Dec 2026), Claude pushes to its session branch and the owner wants the source pushed and the APK sent after every change.

## 2. How the owner likes to work

- Wants the **APK to test** and the **full source zip** (with assets) after each round, via file send.
- Tests on real phones (has Android 13 and Android 16 devices) and reports bugs in short messages.
- Wants plain explanations. They asked "what does debug version mean?" and "don't you have access?", so explain environment limits simply.
- Wants to be told **before** anything gets rebuilt from scratch. Prefers fixing over rewriting.
- Likes ambitious feature lists and said "add all" to every idea offered. Has limited tokens per session, so keep replies focused.
- Design taste: **iOS-27-style Liquid Glass**, black/silver with spectrum light, professional and compact controls (small label → small button), no Material/Pixel look, prism motion graphics. Considers the current glass **not yet 100 %**.

## 3. Timeline of this session

| Version | What happened |
|---|---|
| alpha01 (M0) | New project scaffold, own design system (no Material), docs, CI workflow, Robolectric screenshot tests |
| — | Owner said "fix all the bugs and build like instructed, send APK + source". Decision: port the V1.2.0 engine into the new project and fix every audit finding instead of rewriting (owner agreed implicitly) |
| beta01 | All audit findings F-01…F-15 fixed. Liquid Glass kit with AGSL backdrop. Native broadcast with web player and file manager. 66 tests |
| — | GPL-3.0 license added on request |
| beta02 | Bug: other devices got "didn't send any data" because the address had no `https://` (the UI had hidden the prefix). Fix: the hub detects plain HTTP and redirects to HTTPS; the UI shows the full URL |
| beta03 | Bug: "problem parsing the package" on Android 13 (minSdk was 36). Fix: minSdk 30 (Android 11), target 36, APKs per ABI + universal, version-gated fallbacks, lint NewApi guard, Android 11 render tests |
| beta04 | Added 11 features: Tools tab (trim/cut, extract audio/frame/GIF, compress, audio FX, tags & cover, subtitles add/burn/shift), Library + Media3 player, playlist/channel downloads, subtitles-only, scheduled + Wi-Fi-only downloads (WorkManager), copied-link offer, hub clipboard, broadcast watch party. 104 tests |
| beta05 | Owner's reliability brief (done in another session, arrived as a zip): Vault tab replaces Tools, lighter tab switching, download notification, covers, certificate guidance, TCP_NODELAY, opt-in Fast transfer, optimized APK (N-26). Owner: scrolling "Finally fixed" on build 206 |
| beta06 | Owner (new session): overwrite the repo with beta05 (`reference/` kept out, repo is public), reimagine the web and app players ("messy", "buttons and logo cheap"), add **screen sharing** to Broadcast (code or everyone on Wi-Fi; owner chose video + optional sound, two modes), make the UI feel interactive. Done: N-29 screen cast (MediaProjection → H.264 + playback-capture audio → framed HTTPS stream → WebCodecs), N-30 players and touch (liquid press, haptics). 132 tests |
| beta07 | Owner: Telegram cloud without servers (bot idea dropped: user signs in with own account via TDLib), Vault removed (owner keeps MP4Vault in a separate public repo), per-folder encryption with an unencrypted option, Safe (own passphrase + fingerprint, backed up), camera-roll backup, WAN = Tailscale for normal users + own tunnel/bore for advanced (owner used serveo/playit before), privacy policy. Done as N-31…N-36 in builds 209–213, pushed and APK sent after each. Next: full UI/UX pass ("still looks cheap"); ask for screenshots/reference apps first. 151 tests |
| beta08 | Owner sent reference screenshots (warm paper, white cards, black pills, floating tab bar with growing black pill, black hero card, violet vault card) and asked to reimagine everything with motion. Done: palette by role + light/dark (N-37), kit restyle, Cloud hero/Safe cards, entrance/count-up/float motion. Then the web pages, the player in both themes (216) and the owner's new 2D logo as app icon, in-app tile and drawn opening (217, N-38), and the press wash kept inside round and rounded surfaces (218). 162 tests |
| beta09 | Owner tested beta08 on a phone: wrong-code errors and a long "Finding your PRISM Cloud" in Telegram sign-in, Queue/Library icons alike, pages felt like a website (stretch at the edges, no transitions), wanted headings, a profile where Settings was, a file manager with cleaning and app backup, and "multiple sides like a prism". Done: four sides with their own tabs and settings (N-39), sign-in fixes and keys asked once per phone (N-40), Files side + folder and app backup (N-41), welcome tour, PRISM pull instead of the stretch. 180 tests |
| beta10 | Owner asked for an installer for app backups, audio/subtitle tracks, watching a friend's broadcast in the app, a leaner web hub (no download/queue/converter/library), no duplicates, the transfer-code "Expired" bug, 30 s codes, codes in boxes with copy buttons, no hold-to-copy, and the web seek-bar overlay. Done: N-42, N-43, N-44, player tracks. 185 tests |
| beta11 | Owner sent a 14-item bugs list (bugs.txt) after testing beta10. Done: hints neutral until typed, no home flash, logo tap/hold for sides (N-46), skip badge and landscape full screen, pull to refresh, Sign in on Cloud only, Telegram flood waits and stopping uploads, Safe crash and passphrase-after-restart fixes with a local error report (N-45), Safe PIN or password and app lock (N-48), Cloud kinds and backed-up marks, backup tab live only, and Hub Send/Receive phone to phone with QR codes, Nearby dropped (N-47). The player screenshot for item 6 never arrived |
| beta12 | The owner's first error report (You → Last error report) showed the Safe crash: `SecurityException` from `BiometricManager.canAuthenticate`, because `USE_BIOMETRIC` was never declared (Robolectric doesn't enforce permissions). Declared it, guarded every biometric call, added `ManifestPermissionsTest` |
| beta13 | Owner: "Cloud is unavailable · couldn't read your cloud's key" on every other restart. TDLib runs without a message database, so the key message is fetched from Telegram at each start, and both lookups (pinned, then a history scan that could stop early) swallowed their errors. Now the saved key opens the cloud when it belongs to the same channel (`keyStep`), the key message id is remembered, short limits are waited out, failures are recorded |
| beta14 | Owner asked about Telegram's waiting time, thought the sign-in method was the cause (it isn't), then sent Telefy Cloud's APK. Inspected with the SDK's `dexdump` (a downloaded decompiler was blocked): TDLib, unencrypted files one message each with Telegram previews, a channel per folder, flood waits handled quietly, an encrypted vault at 2 messages per file. Built N-49: entry in the file's caption, preview packs of ten, a self-adjusting gap; skipped Telegram previews and per-folder channels |
| beta15 | Owner: "Try again works, but the error still shows; fix it from the root" and asked for a log for beta builds. Root: TDLib runs without a message database, so right after start it isn't connected and doesn't know the channel; PRISM asked too early. Now it waits for `ConnectionStateReady`, loads the saved channel with `CreateSupergroupChat`, `OpenChat`s it, never calls an unloaded channel empty and never creates a second channel when unsure (`channelChoice`). Beta log `PrismLog` (N-51). Owner confirmed the cloud start is fixed |
| beta16 | Owner's first beta log: downloads failed with "rememberCoroutineScope left the composition" (they ran in the screen's scope) and AdAway with "Telegram says: Not found" (its part message is gone from the channel: a dangling entry). Downloads and saves moved to Cloud's scope; a 404 is checked against the channel's history before `CloudPartMissingException`; the upload rollback now always sends a Remove for an entry that may have gone out; previews three at a time (the log showed FLOOD_WAIT on small downloads) |
| beta17 | Owner wiped the app and tested again: new uploads still "missing". The second beta log showed every failing part id was temporary (low 20 bits = 1). Cause: since beta14 the entry rides in the file's caption; TDLib announces the message (and lists it in the history) while it's still sending, the watcher synced, and the entry was applied under the temporary id; the real one was then ignored. beta16's "AdAway's data is gone" was wrong. Fixed by skipping unsent messages in `texts()` and the watcher, rebuilding saved lists with unsent ids, and repairing before downloads. Owner confirmed it works |
| beta18 | Owner, about to back up files partly uploaded before, asked for a duplicate check by hash. Every entry already stored the plaintext SHA-256: uploads now skip a file when one of the same size anywhere in the space has the same SHA-256 (`CloudEngine.sameContent`); backups remember skipped keys locally. The owner also decided to keep asking for the Telegram app ID for now |
| beta19 | Owner forgot the Safe's password and lost its recovery key; asked to delete it with a warning. Built a delete that works while locked: the main engine picks the Safe's messages from the whole channel (`safeMessages`: Safe labels, plus files no main entry ever mentioned, older than 10 minutes; nothing at all if a main entry can't be read), keychains go first, a `SafeReset` entry tells other phones (acted on once per phone) |
| beta39 | Owner (recording on beta38): no more music flash, everything else tested fine, but the first play of a video is black in the full player while it plays fine in the mini player, and after opening the mini player full screen and minimizing again the mini player is black (reproducible). Media3 1.8.0's `PlayerSurface` calls `setVideoSurfaceView` once per view in a `LaunchedEffect` and never clears or reclaims; with the one shared `PlayerLink` controller, the last surface composed wins. beta38 made the full player compose its surface at once, so MainActivity's mini player (still started, paused, during the launch) composed its own after it and won; and the full player held the holder when it closed, so the mini player never got it back (this second half existed before). `VideoSurface` + `SurfaceArbiter`: full player rank 1 while STARTED (PiP), mini rank 0 while RESUMED, highest visible wins, handed back on release (N-88) |
| beta38 | Owner: "sent you the wrong video file, here's the correct one" (bug 4). The recording (beta36, PRISM's Library): close the mini player, tap a video, the music screen ("Player", "MP4 · Audio") flashes, then the video. beta37's name hint covers that flow. Media3 1.8.0's `MediaControllerImplBase.setMediaItemsInternal` masks only the timeline and position, so `currentTracks` and `videoSize` stay the last item's until the session reports: a video after a song still flashed the music screen, a song after a video the video screen, and the orientation could be fitted to the last video's size. `ScreenKind` trusts tracks/size only when reported while the item is current (N-87) |
| beta37 | Owner sent two images and two recordings on beta36: a square with sharp corners (a shadow cut by a fading layer: SwipeArt, GlassSelect/GlassDialog/GlassMenu, Toast and the shell's AnimatedContent faded through offscreen layers; now `ModulateAlpha`, `shadowSafeFade`, `SizeTransform(clip = false)`); the seek bar not draggable (two handlers, the tap one finished the scrub on move, slanted swipes went to the parent; one `awaitEachGesture` handler now); a video opening the music player first (the recording showed VLC; PRISM's flaw was the music layout until tracks were known, now a video file name means video layout). After the Snaptube report the owner chose NewPipe Extractor for YouTube with yt-dlp as fallback and concurrent fragments, and dropped prefetch on paste for privacy. NewPipe Extractor v0.27.1 from JitPack (SHA-256 pinned), `FastYouTube` builds MediaDetails and a yt-dlp info JSON (`--load-info-json`), 1.5–1.7 s first read, ~0.75 s after. Downloads from its links couldn't be checked in the container (egress IP rotates; yt-dlp's own downloads 403 there too); fallback covers failures (N-85, N-86) |
| beta36 | Owner: analysing takes a while; asked how Snaptube is so fast and whether a faster analyser is possible ("okay if not"). Found youtubedl-android adds `--no-cache-dir` unless a `--cache-dir` is given, so each run refetched YouTube's player JS and re-solved the signature challenges (QuickJS); and each download re-extracted the page. Now `--cache-dir cacheDir/yt-dlp`, the last 3 analyses' JSON reused by downloads via `--load-info-json` (20 min, falls back), `MediaEngine.warmUp` on the Download screen, in-flight analyses shared. Prefetching on paste or copy was left out: it would contact sites before the user asks, against the privacy policy's "only when you ask" (N-84) |
| beta35 | Owner: songs better but a random first song still takes noticeable time ("if there's a way, do it; else keep it"); videos open the music screen with "Couldn't reach your cloud" (screenshot: 1 of 2); the Analyze light has sharp corners outside the card (recording). Video root: readying the next of two big videos pushed kept readers over STREAMS_BYTES and released the playing one (DeleteFile). Readers now count users (CloudDataSource open/close, warm), eviction skips users and the two newest. Latency: needed range alone (limit = length), ahead requested after (priority 16), header + segment 0 in one range, UpdateFile wakes instead of 30 ms polls, warmNext on STATE_READY only, `warmConnection` from media lists. PrismFx clips to a shape (drawWithCache + clipPath), sweep 750 ms eased with a sin envelope and softer stops (N-82, N-83) |
| beta34 | Owner (screenshot of Files → Internal storage): make the Cloud Explorer 100% identical to the file explorer, same features except cloud-only ones; "with this, maybe the cloud side will be done", Hub next. Moved the Files explorer's pieces into `Explorer.kt` (GroupLabel, KindTile, PlaceRow, SortBar + tools, `ExplorerRow` behind FileRow, `SelectionBar`/`SelectionKey` behind SelectionActions, MenuRow, NameDialog, ConfirmDelete + note, `explorerSlide`, `entryDetail`, `fileKindIcon`). Cloud: `CloudFiles` (place = home / dir:<id> / kind:<key>, AnimatedContent, Back), `CloudHomeContent` (card, Safe, Kinds, Places), `CloudBrowse` (BrowseList's twin: title, path, chips with Upload here, rows via `CloudEntryRow`, selection, Save/Move/Share/Delete/More, Details, `CloudFolderPicker`, grid for Photos & videos), `sortCloud` (PhoneFiles.sorted's rules). Old CloudRow, Crumbs, CloudOrder, CloudKinds, CloudPlaces, MoveDialog removed (N-81) |
| beta33 | Owner: "yes, do the same for videos". Videos open through the same `prism-cloud://` path, queued with the list's videos; `VIDEO_AHEAD` 16 MiB (songs 4 MiB); kept readers capped at 6 and 1.5 GiB (N-80) |
| beta32 | Owner: cloud photos load fast, but songs lag: one at a time, Next doesn't work because each song downloads first; wants it smooth like YouTube Music or Spotify (some songs are big WAVs). Built streaming: `CloudReader` (random access, one 1 MiB segment per read via `CloudBackend.readRange`, `CloudCrypto.decryptSegment`, 3 segments in memory), `TelegramCloud.readRange` (DownloadFile with offset/limit async + GetFileDownloadedPrefixSize polling + ReadFilePart, re-asks after 4 s without progress, gives up at 2 min), `prism-cloud://` URIs with `CloudDataSource`/`PrismNetworkDataSource` in PlaybackService, the tapped list as the queue, `warmStream` for the next item, covers from Media3's artworkData, last 6 songs kept in TDLib's cache (N-79) |
| beta31 | Owner, sure of it: after updating, the Safe's lock type changes to password and has to be switched back in Safe settings. Found no code that changes it on a plain update; found two ways it was lost: `forgetSafe` (run when the log is re-read after signing in again, because sign-out clears `SAFE_RESETS`, and an old "Safe deleted" entry looks new) cleared `SAFE_TYPE` while the newer Safe keychain was found again; and a missing type always meant "password". Now `SafeLockTypes`: per-keychain types (hash of the wrapped key), never cleared by sign-out or forgetSafe, learned on every typed unlock (6 digits = PIN), legacy `SAFE_TYPE` migrated on the first keychain (N-78) |
| beta30 | Owner: remove the key icon and the green background from the hint; "that'll be it". `PasswordHint` is now "Hint:" muted and the hint in `PrismColors.Success` |
| beta29 | Owner: show the password step's hint on its own line, in green or another eye-catching colour ("Hint: MyNameMyName!"). `PasswordHint`: a green-tinted row with a key, "Hint:" muted and the hint in `PrismColors.Success` |
| beta28 | Owner ended PRISM's session from the Telegram app: PRISM didn't notice on opening and offered Try again; asked for a silent cloud check and a system check during the intro, a red critical mark on the account photo with a 1–2 word reason, and Log in with a 15 s timer instead of Try again. Also: after Sign in with QR code, the phone number never worked again (even after closing; only clearing data). Roots: `onAuth` ran `prepare()` inside the auth collector, so LoggingOut/Closed arrived late (conflated) and a prepare error won; TDLib refuses `SetAuthenticationPhoneNumber` in `WaitOtherDeviceConfirmation` and keeps that state in its database. Fixes: prepare in its own job; `Telegram.loggedOut`; `sessionEnded` (keys forgotten like Sign out, profile kept in memory with the mark); `restartSignIn` (TdApi.Destroy, fresh client, queued number); `Cloud.problem`; `SystemCheck`; network type to TDLib (N-75 to N-77) |
| beta27 | Owner: player sometimes black until reopened; buttons need visible feedback everywhere ("I tap download and have to check the backup page"); transfers showed in the folder; the Cloud's folders felt random, wanted a real explorer ("Cloud Explorer") and no phone browser on Cloud; "Hold to switch". Root of the black picture: two MediaControllers on one session, the mini player's clearing the surface for both; now `PlayerLink` shares one. `design/Feedback.kt`: `tapPulse`/`tapPop`, `FlyFx` (flights from the last touch to registered targets, landing bounces), toast tick/cross; `animateItem` on rows and tiles. Cloud home: Places with Cloud Explorer (title, crumbs, order chips, Upload here); SubTabs and Transfers removed from Cloud files (N-72 to N-74) |
| beta26 | Owner's notes after beta25 with a screen recording of the grid picking the photo below: `MediaGridTouch.tileAt` ignored `beforeContentPadding` (fixed, tested by tapping real tiles). Asked for an in-app picture viewer like Google Photos (`ImageViewer.kt`: drawn by hand to morph from the tile's crop, pager, pinch/double-tap zoom, swipe down, bars with Share / Open in… / Delete or Save; Safe pictures too), Files videos in PRISM's player with Open in another app in ⋮, spectrum switch and Smoothness removed (frame times into the beta log), lighter pull (top resistance 1.3), no @, account shortcut off the Cloud side (N-70, N-71) |
| beta25 | Owner's list after beta24 (screenshots of the cloud item sheet, ⋯ on rows, borderless Safe settings buttons): folders-only Cloud home, no ⋯ anywhere (hold to select in Cloud too, `CloudSelectionActions`, multi-move), small floating `GlassMenu`, Google Photos comfortable grid with tick selection and drag-select (`MediaGrid.kt`, `PrismLazyGridPage`), open-from-tile (`makeScaleUpAnimation`) and landing bounce, newest-first defaults (`fileOrder`, `CloudIndex.children`), folder backup replacing camera roll (`CameraBackup.migrate`, suggestions, MediaStore Files trigger), light-theme borders on bordered buttons, `ThemeSwitch` in the top bar. Privacy policy 2026-12-04.4 (N-66 to N-69) |
| beta24 | Owner: the menu's touch area too big (stray picks); tapping the logo always went to Hub (stale `next` captured by `pointerInput(Unit)`). New decision: no tap-to-switch, the logo only wiggles and buzzes to ask for a hold. Precise region hit test per piece; tour and hint updated (hint key `sideHoldHint` so it shows again); refresh three beats at 0.8 s (N-65) |
| beta23 | Owner's screen recording of beta22: the menu zoom was a straight, even move, the top bar's logo stayed visible, and nothing reacted to the finger. Rebuilt as `SidesMenu.kt`: `SidesMenuState` shared with the logo (custom gesture: tap → next side; hold → open and keep tracking the same finger), curved swing with twirl, staggered unfold with per-piece twist and overshoot, slide-to-pick with lift and ticks, drift and lean, drag-to-zoom-back. Frames checked in `sidesMenuMotion` (N-64) |
| beta22 | Owner liked beta21; asked for a Pixel-like fingerprint, the sides menu seamless (the tile was the seam), icons inside the pieces, the logo without its tile (ink, current side grey), livelier motion with crisp vibration that doesn't annoy, and hold-to-select like their file manager in PRISM's own style. `PrismHaptics` (one switch, 32 ms gap), `ShellBars` (pages take over the top bar and tab bar), `PhoneFiles.copyInto/moveInto/zip/freeName/sizeOf`, `FileSelectionTest` (N-61 to N-63) |
| beta21 | Owner tested beta20 and sent a list: pad/keyboard needed scrolling, Safe settings in Cloud settings, "Safe" twice, overlapping top-bar names, a logo-based side animation and zoom menu, a rhythmic refresh, app lock skipping the intro and a lock timer, Safe fingerprint only, a country list for sign-in without "send it another way", video in its own shape with a fullscreen animation and options in ⋮, no song list, swipe for next, YouTube-like minimize, Library video/audio only. All done in one release (N-57 to N-60); `MiniPlayer.kt`, `cloud/Countries.kt`, `drawSideGlyph`/`PrismSideMark` in PrismMark.kt. Privacy policy 2026-12-04.3 |
| beta20 | Owner asked for a built-in rounded number pad for the PIN and a Gboard-like keyboard for the password, with a warning for third-party keyboards. `design/SecureKeys.kt` (NumberPad, SecureKeyboard, PhoneKeyboard), `design/SecretEntry.kt`; PinField uses the pad; Safe setup, unlock, recovery and change use them. Privacy policy 2026-12-04.2 |

## 4. Current state (end of session)

- **Version:** `2.0.0-beta39`, versionCode 249 (state below was written at beta04; see CHANGELOG for beta05–08), package `dev.nostafobic.prism` (debug: `.debug`), minSdk 30, targetSdk 36.
- **Tabs:** Download · Queue · Library · Tools · Hub; Settings via the top-bar gear.
- **Tests:** 104 JVM/Robolectric tests, lint clean. Screenshots render to `app/build/screenshots/`.
- **Owner testing beta04.** Reported so far:
  1. Chrome: **"Your connection is not private"** on `https://<ip>:7743` (private CA not trusted by default).
  2. **File transfer slower than SHAREit.**
  3. Wants to **discuss WAN** next session.
  These are recorded with ideas in `docs/FUTURE.md` → "Known issues".
- **Next phases** (`docs/FUTURE.md`): fixes → full Liquid Glass → motion polish → optimization/low-end → open-source release → desktop (Windows/Linux/macOS) → WAN.

## 5. Key decisions (details in `docs/DECISIONS.md`)

- D-1…D-9 from the audit. Notable ones:
  - no hotspot button
  - 15 s single-use viewer codes, 120 s pairing/offers
  - **Done never cancels a code**; "Cancel code" does
  - "Stop sharing" with confirm
  - tap-to-skip removed from the intro (accessibility bypasses kept)
  - Stop Hub cancels jobs the hub started
- N-1 package `dev.nostafobic.prism` installs **next to** V1.2.0. Open question: switch to `dev.nostafobic.grab` + original key to update in place?
- N-2 no Material at all; N-6 GPL-3.0; N-8 public debug keystore committed (`app/debug.keystore`, password `android`). Release keys never go in git.
- N-12 real blur only on floating chrome; cards use the Static tier. The owner wants this improved (phase 2).
- N-14 tab layout; N-15 Media3; N-16 WorkManager; N-17 host-led watch party.
- D-3 says HTTPS only. Changing it (e.g. a plain-HTTP option to avoid the certificate warning) needs the owner's OK.

## 6. Architecture cheat sheet

- `design/` Liquid Glass kit:
  - Backdrop.kt: shared GraphicsLayer + blur + AGSL lens; real blur on 31+, lens on 33+
  - Controls.kt: buttons, toggle, field, segmented, select, sliders, range slider, dialog
  - PrismFx.kt, Toast.kt, GlassTabBar.kt
- Screens: DownloadScreen, QueueScreen, LibraryScreen, ToolsScreen, HubScreen (+ HubViewModel), VaultScreen, SettingsScreen, BroadcastActivity, PlayerActivity, ShareActivity.
- Engine:
  - MediaEngine: yt-dlp, FFmpeg, ffprobe, runTool, convert, cancel
  - ConvertCommand, MediaTools (pure command builders)
  - ConvertService and ToolService (foreground)
  - DownloadService, DownloadScheduler + ScheduledDownloadWorker, Playlists
  - OutboundPolicy (public-address and redirect checks)
- Hub:
  - HubService (wake/Wi-Fi locks), HubRuntime (actions, job registry)
  - HubHttp: TLS sniffing (peeks the first byte on Android, a JDK path in tests) and plain-HTTP redirect
  - HubAccess (codes, sessions), HubLibrary, HubBoard (clipboard), HubTls (private CA in Android Keystore)
  - BroadcastSession (BroadcastHub, viewer role, Party), BroadcastMedia
  - NearbyLinks (Send/Receive state machine)
- Web (`assets/hub/`): index.html, hub.js, transfer.js and ui.js for paired browsers; watch.html, watch.js and watch.css for the broadcast player.

## 7. Environment notes for Claude (cloud container)

- Android SDK isn't preinstalled. Install it with the command-line tools to `/root/android-sdk` (platform 36, build-tools 36.0.0), then `export ANDROID_HOME=/root/android-sdk`.
- **Maven Central often answers 429.** Use a Gradle init script, *passed on the command line* (writing to `~/.gradle/init.d` was refused), that swaps Central for Google's mirror:
  ```groovy
  def mirror = 'https://maven-central.storage-download.googleapis.com/maven2/'
  settingsEvaluated { s ->
      [s.pluginManagement.repositories, s.dependencyResolutionManagement.repositories].each { repos ->
          repos.removeIf { it.name == 'MavenRepo' }
          repos.maven { url mirror }
      }
  }
  ```
  Run: `./gradlew --init-script <file> :app:lintDebug :app:testDebugUnitTest :app:assembleDebug`
- Robolectric installs Conscrypt JVM-wide, which broke the real-HTTPS tests intermittently. Fixed with `forkEvery = 1` (one JVM per test class).
- Android's SDK lacks `SSLSocketFactory.createSocket(Socket, InputStream, boolean)`. HubHttp peeks with `Os.recvfrom(MSG_PEEK)` on Android and uses that JDK overload via reflection only in tests (with the `SunJSSE` provider).
- The bundled FFmpeg includes libass, fontconfig, x264, lame, opus, vorbis, vpx, aom, dav1d and webp.
- Web pages can be tested in Chromium with Playwright against a small Node mock server (it worked for the player, file manager and watch party).
- `npx --yes` was refused (downloads packages); use preinstalled tools.

## 8. Things not to forget

- Every APK so far is a **debug build** signed with the public debug key. A public release needs the owner's own key (decision pending).
- `reference/v1.2.0/` (old source snapshot) is **not in the public repo** (owner's decision, Dec 2026; it's in `.gitignore`). It exists only in the owner's zips.
- Never assume "same Wi-Fi" in new features (WAN is coming). Keep security checks in HubAccess, BroadcastHub and OutboundPolicy.
- Update CHANGELOG (with "Test this"), README, GUIDE, TEST_REPORT and DECISIONS in the same commit as the code.
