# Handoff for the next session

Written 2026-12-03 at the end of a long session (beta05 → beta11). Read this first, then `docs/STATUS.md` (what's left and untested), `RECALL.md`, `docs/FUTURE.md` and `CLAUDE.md`.

## Where things are

- **Repo:** `nostafobic-dev/PRISM` (private since 2026-12-03, owner's choice). Work happens on **`main`** (owner, 2026-12-03). The earlier work branch `ccr-2e701641-hxseha` was fast-forwarded into `main` and is no longer used.
- **Last release:** `2.0.0-beta40`, versionCode **250**: the skip badge under its button in portrait (N-89). Cloud video streaming was reported broken and then confirmed working by the owner on beta39 (it already streams: 1 MiB segments, 16 MiB ahead; TDLib keeps fetched parts, capped at 6 files / 1.5 GB). Before it: beta39, versionCode 249: the video's picture on the visible player (`VideoSurface.kt`: `VideoSurface`, `SurfaceArbiter`; never use Media3's `PlayerSurface` with the shared `PlayerLink` controller, N-88). The owner tested beta37/38 and found everything else right. Before it: beta38, versionCode 248: a video opening on the music screen (`ScreenKind` in PlayerActivity.kt, N-87). Before it: beta37, versionCode 247: shadow-safe fades, the seek bar and the video layout (N-85); YouTube read in-process by NewPipe Extractor (`FastYouTube.kt`, yt-dlp fallback, checksum pin in `verifyNewPipe`), `--concurrent-fragments 4` (N-86). Privacy policy 2026-12-05.1. When NewPipe Extractor releases a fix for a YouTube change: bump `newpipe` in `gradle/libs.versions.toml`, update the two SHA-256 pins in `app/build.gradle.kts`, run `PRISM_LIVE_YOUTUBE=1 ./gradlew :app:testDebugUnitTest --tests '*FastYouTubeLiveCheck*'`. Before it: beta36, versionCode 246: faster Analyze and download (N-84). Before it: beta35, versionCode 245: cloud videos play (a playing stream is never evicted), songs start sooner, the effect light clipped to its card (N-82, N-83). Before it: beta34, versionCode 244: the Cloud Explorer is the Files side's explorer (`Explorer.kt` shared kit, `CloudFiles`/`CloudBrowse` in CloudScreen.kt, N-81). The owner says the Cloud side should be done with this; the Hub side is next. Before it: beta33, versionCode 243: cloud videos stream too (N-80). Before it: beta32, versionCode 242: cloud songs stream (`CloudReader`, `CloudStreams.kt`, N-79). Before it: beta31, versionCode 241: the Safe keeps its PIN (`SafeLockTypes`, N-78). Before it: beta30, versionCode 240: the password hint without its key icon and green panel (owner). Before it: beta29, versionCode 239: the Telegram password hint on its own green line (`PasswordHint`). Before it: beta28, versionCode 238: phone sign-in after the QR code (`Cloud.restartSignIn`, N-75), a session ended from Telegram noticed with its own step and a 15 s Log in ring (`CloudPhase.SignedOut`, N-76), the red mark and short reason on the account photo (`Cloud.problem`, `design/Alerts.kt`), and the quiet launch check (`SystemCheck.kt`, N-77). Privacy policy 2026-12-04.5. The owner says the Cloud side is almost done; next a few checks, then the Hub side. Before it: beta27, versionCode 237: the player's black picture fixed (N-72), feedback for every action (`design/Feedback.kt`, N-73), Cloud Explorer and Places (N-74). Before it: beta26, versionCode 236: PRISM's own picture viewer (`ImageViewer.kt`, N-70), the grid picking the wrong photo fixed (N-71), Files media in PRISM's player, spectrum switch and Smoothness removed, lighter pull, no @. Before it: beta25, versionCode 235: the owner's list after beta24 (N-66 to N-69): folders-only Cloud home, no ⋯ (hold to select + `GlassMenu`), Google Photos-style grid (`MediaGrid.kt`), open-from-tile animation, newest first, folder backup replaces camera roll, button borders, top-bar theme switch. The owner is tired and will report back one by one. Before it: beta24, versionCode 234: sides switch by holding the logo only; a tap reminds to hold (N-65). Before it: beta23, versionCode 233: the sides menu as a live logo (N-64, `SidesMenu.kt`). Before it: beta22, versionCode 232: the owner's beta21 notes (N-61 to N-63): Pixel-style fingerprint, tile-less logo, vibration in time with motion, hold to select files. Before it: beta21, versionCode 231: the owner's beta20 notes (N-57 to N-60): Safe fits without scrolling, its settings behind a gear, fingerprint only; the logo shows the side; app lock timer; country list; mini player and video in its own shape; Library video and audio only. Before it: beta20 (the Safe's own number pad and keyboard, N-56), beta19 (delete the Safe, N-55), beta18 (duplicates skipped by content, N-54), beta17 (files uploaded since beta14 download again, N-53, confirmed by the owner), beta16 (cloud downloads in the background, N-52), beta15 (cloud start fixed at the root, confirmed by the owner; beta log, N-50, N-51), beta14 (about a third as many Telegram messages per upload, N-49), beta13 (cloud opens when Telegram doesn't hand over the key), beta12 (Safe crash, missing `USE_BIOMETRIC`), beta11 (the owner's 14-item bugs list). All pushed, APK sent.
- **Next versionCode:** 251.
- **Built-in Telegram app ID: decided against for now** (owner, 2026-12-04: "a bit risky, keep it as it is"). PRISM keeps asking for the user's own app ID. If it comes back: environment variables `PRISM_TELEGRAM_API_ID` / `PRISM_TELEGRAM_API_HASH` (never in the repo or the chat), optional light hiding in the APK; Telefy Cloud and Telegram-based clients store theirs as plain text in the APK, and nothing inside an APK can be truly encrypted.
- **Next, after the owner's tests:** small UI touches, interactions and ease of use.
- `reference/` (old V1.2.0 source) is **not** in the repo (`.gitignore`); it's only in the owner's zips.

## How the owner works

- After **every** change: commit, push the branch, build, and send the optimized arm64 APK (`app/build/outputs/apk/optimized/app-arm64-v8a-optimized.apk`, renamed `PRISM-<version>-<code>-arm64-v8a-optimized.apk`).
- Update docs in the same commit: `CHANGELOG.md` (with **Test this**), `docs/ROADMAP.md`, `README.md`, `docs/DECISIONS.md` for choices, and this file.
- Ask the owner before anything that changes privacy, security, licensing, package ID or signing. Bump `PrivacyPolicy.VERSION` and copy `PRIVACY.md` to `app/src/main/assets/privacy.md` when the policy changes (a test checks both).
- The owner tests on a Xiaomi phone (HyperOS). It caches app icons per app; an old icon after an update is the phone's cache, not the APK.
- The owner gives short, direct feedback with screenshots; answer plainly, say what wasn't tested.
- **When something breaks, ask for the beta log** (You → Beta log → Share log, test builds only). It has every step, Telegram's connection state, failed Telegram requests and errors. Never log codes, passwords, passphrases, PINs, keys, phone numbers, message text or cloud file names (N-51).

## Build in the cloud container

```sh
export ANDROID_HOME=/root/android-sdk
# Maven Central often answers 429 here: route it through Google's mirror with the init script in tools/cloud/.
./gradlew --init-script tools/cloud/mirror.gradle :app:testDebugUnitTest :app:lintDebug :app:assembleOptimized --console=plain
```

- Robolectric screenshots land in `app/build/screenshots/*.png`; look at them after UI changes. Dialog windows (GlassDialog) aren't captured.
- Web pages: serve `app/src/main/assets/hub/` with `python3 -m http.server` and check them with Playwright (preinstalled Chromium) in both colour schemes.
- TDLib comes from JitPack (`com.github.tdlibx:td:1.8.56`), limited by `exclusiveContent` in `settings.gradle.kts` and pinned by SHA-256 in `app/build.gradle.kts` (`verifyTdlib`).

## The app today (code map)

- **App-wide:** `CrashLog.kt` (local last-error report, `PrismApplication`), `AppLock.kt` (app lock and cover).
- **Frame (N-39):** four sides in `ui/shell/Destination.kt` (`Side`, every tab), `ui/shell/PrismShell.kt` (3D side turn, tab slides, `TitleCollapse`), `ui/shell/Page.kt` (`PrismPage`, `LargeTitle`, `SubTabs`), `AppChrome.kt` (`PrismApp`, side button and picker, profile button, You sheet), `WelcomeTour.kt`, `design/PrismOverscroll.kt` (pull at the top instead of stretch).
- **Media side:** `DownloadScreen`, `QueueScreen`, `LibraryScreen`, `SettingsScreen.kt` (`MediaSettingsScreen`), `PlayerActivity`/`PlayerUi` (+ audio/subtitle tracks, subtitle files, cues).
- **Hub side:** `HubScreen.kt` (tabs Hub, Share = Send/Receive, Clipboard, Devices = Paired/Remote, Settings with port), `PhoneSend.kt` (sending to another phone's Receive screen, N-47), `QrScan.kt`, `HubRuntime`, `HubHttp`, `HubAccess` (codes: viewer 30 s, pairing/transfer 120 s), `BroadcastActivity`, `ScreenCaster`/`ScreenFeed`. Web pages in `assets/hub/` (hub: Send, Clipboard, Broadcast, Devices; `watch.*` is the broadcast player).
- **Watching another phone (N-44):** `watch/WatchClient.kt` (`WatchLink`, `WatchTrust` CA pinning + scoped cookies), `watch/LiveDecoder.kt`, `watch/WatchActivity.kt`.
- **Cloud side:** `cloud/` (`Cloud`, `CloudCrypto`, `CloudIndex`, `CloudEngine`, `Telegram`, `SafeLock`, `CameraBackup` incl. folder backup), `CloudScreen.kt` (setup, Files with Phone/Cloud switch, Search, Backup, Settings).
- **Files side (N-41, N-43):** `FilesScreen.kt`, `files/PhoneFiles.kt` (storage, categories, duplicates, starred, app backup), `files/ApkInstaller.kt` (+ `InstallReceiver`).
- **Design kit:** `design/` (palette and tokens, controls, `CodeBoxes` + `CopyButton`, `PrismMark`, motion helpers). No `androidx.compose.material*`.
- **Logo:** `tools/logo/` regenerates `design/PrismMark.kt`, the launcher vectors and the web `brand.png` from `tools/logo/prism-logo.png`.

## Next

1. The owner's phone test of beta11 (the bugs list); fix what they find. See `docs/STATUS.md`. The item 6 player screenshot never arrived; ask for it if the player still looks wrong.
2. Possible next features the owner may ask for: watch-party sync in the in-app viewer; deleting the unused Wi-Fi Direct code.
3. Before a public release: TDLib from official source, release signing with the owner's key (never in the repo), then open source and desktop per `docs/FUTURE.md`.
