# PRISM

**Processing, Retrieval, Integration, Storage & Management.** One Android app for your media:

- download video and audio with yt-dlp
- back up and organise files in your own Telegram, encrypted on the phone (PRISM Cloud)
- turn your phone into a private local hub: pair browsers, share files, broadcast your media files or share your screen live with anyone nearby, with a 15-second code

> **Status: `2.0.0-rc1`.** This rebuild of V1.2.0-android fixes every finding in the [V1.2.0 master audit](docs/reference/v1.2.0-master-audit.md) (F-01 … F-15). rc1 is the release candidate: the code is shrunk and optimized (the APK is about 13 MB smaller) and Android is told which parts to compile ahead of time, for smoother starts and tab switches. beta98 makes every tab tap move with your Motion style, shows the Day and Night icon question as one morphing tile, and drops PRISM's notices from the top as glass cards in your theme, with slim asks for incoming files. beta97 lets other apps open videos, songs and pictures in PRISM and upload anything to PRISM Cloud from the share sheet, moves a folder's files that are already in the cloud instead of sending them twice, stars folders, and picks a download time on a clock. beta96 makes cloud uploads carry on after PRISM is closed, lists every transfer in groups, says when Telegram slows uploads, adds Installed apps to Upload, asks before downloading files PRISM can't show, and frees the phone's space with the cloud (and brings it back). beta95 polishes the player: a smoother minimize from full screen, brightness and volume swipes upright, a rotate lock that holds the side, Continue watching for cloud videos, and subtitles that arrive from YouTube and from files. beta94 fixes the first part of the owner's list before the stable release: selecting inside a video group, deleting from the Library, web pages that follow the app's theme as it changes, taps right after pull to refresh, sharper Files previews, Clipboard inside Share, and player details. beta93 is the clean-up before the first stable release: code and libraries nothing used are out (Wi-Fi Direct is kept in `removed_features/`), with nothing new to use. beta92 gives Continue watching bigger cards with a play button and the time left. beta91 adds a ring in the top bar while files move between devices, announces texts and broadcasts like files, puts PRISM in Android's share sheet, shows the hub's web pages in your theme, and makes previews sharper. beta90 adds Up next between videos (a 5-second countdown with Play now and Cancel) (the seek-bar pictures it also added were dropped in beta91). beta89 makes minimizing and opening the player seamless (no flash; drag the floating box up to open), resumes videos where you stopped with their audio track and speed, adds Continue watching, white buttons in the pop-up window, a PRISM-mark spinner, Meniscus tabs in your theme's colours, pop-ups that grow from your tap and loading shapes in lists. beta88 moves files and folders between the cloud and the Safe (it explains first), adds whole folders to the Safe, asks Android in one tap to let PRISM run in the background, and fixes subtitles (tracks without the file's "default" mark, and picture subtitles). beta87 lets the app icon follow Day and Night (asked when you switch, or once when you choose Auto). beta86 gives the Signal theme its own midnight-and-orange icon and intro. beta85 adds an app icon for every theme, offered when you pick one, with Restore default icon. beta84 shows the speed and time left of transfers in the app and makes the Glass tab bar's pill zoom while you swipe along it. beta83 makes sending from a browser to the PRISM app start at once (the integrity check runs alongside) and shows the sender its progress. beta82 opens the hub in a browser with no certificate warning even when its address is typed without http:// (PRISM apps still always encrypt). beta81 notes on Remote access when a VPN like 1.1.1.1 can't be used to reach the hub. beta80 colours errors and toasts to suit each theme, tells buttons apart by what they do (marker links, chips, few borders), adds Use PIN instead to the Safe and a way to start the cloud over when its passphrase is lost. beta79 smooths the Meniscus drop, gives cards and buttons clearer looks in every theme, keeps subtitles just above the seek bar, finds exact duplicates on the phone and in the cloud, and sorts photos better (Documents & cards, Sort again, folders, new photos as they arrive). beta78 polishes the motion: still view headers, drag to switch on the tab bars and switches, a water-drop Meniscus bar, rolling numbers and more. beta77 sorts your photos into albums on the Files and Cloud sides, recognised on the phone itself, with look-alike clean-up. beta76 fixes a crash when changing tabs with the Meniscus bar and its look over the end tabs, and lets you swipe between tabs and views everywhere. beta75 keeps remote access to Tailscale only; the tunnels are kept in `removed_features/`. beta74 added a built-in SSH tunnel: PRISM opens a public port for the hub on your own server, with a key kept in the phone's Keystore. beta73 makes tabs glide: the new page comes a short way from its side as the old one fades out. beta72 opens PRISM's own Files browser from the Cloud's Upload, keeps Safe file names out of the media notification and lock screen, and tidies the cloud's log into one checked summary. beta71 lets browsers on Wi-Fi, the hotspot or a VPN open the hub over plain `http://` with no certificate warning (the page says it isn't encrypted and suggests the app); tunnels and PRISM phones stay encrypted. beta70 adds You → Style: choose how PRISM moves (Classic, Playful, Calm, Crisp, Electric), its icons (PRISM or Phosphor in five weights) and its tab bar (Glass or the new Meniscus), with any theme. beta69 makes broadcasts connect-first and the watch party live. beta68 scans QR codes live from the camera. beta67 makes status colours read in every theme. beta66 gives every theme its own opening, a compact theme picker and a sharper logo. beta65 adds nine themes beside Light and Dark (Sorbet, Crema, Linen, Matcha by day; Kiln, Polar, Afterhours, Signal, Voltage by night), each with its own colours, type, surfaces and a slowly moving backdrop, picked in You → Themes. beta64 slides pages side by side, smoothly, on every page change. beta63 tried a circle from the tap. beta62 adds Copy code to the pairing code window. beta61 lets Remote access see a connected VPN with the hub off. beta60 keeps the player's buttons still after Next and switches views and tabs without reloading the page. beta59 redesigns the Hub: phones join one hub once and share with anyone in it (Send with a file explorer and live progress, Receive with +), Broadcast gets its own tab, a hub mark shows on every side, and files sent to you are asked about in a notice at the top. beta58 leaves only Done on every code window. beta57 plays newly uploaded videos without a restart and keeps an upright video's shape after a wide one. beta56 fixes a crash when adding a folder to Folder backup and sends whole folders to the cloud from Files. beta55 asks before receiving files (a pop-up wherever you are, no transfer codes) and evens out rows of buttons. beta54 centres the web hub's tabs on phones. beta53 lets broadcast viewers pick the audio language and subtitles in the browser, keeps broadcasts to videos (more can be added while on air), gives the web hub a Receive page and the Hub its motion. beta52 shows the full-screen swipe zones only the first time. beta51 gives full-screen video three swipe zones (brightness, minimize, volume), shows a cloud document's progress while it opens, adds a Reconnect button and a guide to the phone maker's background settings, and reconnects the cloud sooner when the phone cuts it. beta50 shows videos two to a row in Files and Cloud too, splits the cloud's Photos and Videos, and lets songs stream right after their upload. beta49 fixes the Library closing PRISM (a pattern Android refused). beta48 stops the old mini bar flashing when the floating video box closes. beta47 floats minimized videos in a box the player shrinks into (like YouTube), shows Library videos two to a row with series grouped, and refines the lock and the player's motion. beta46 adds swipe to unlock (with the progress shown while locked) and a rotate lock to the player. beta45 lets the player jump in MKVs whose index it can't use, by searching them by time. beta44 makes videos saved without an index jumpable (downloads get one; the player fixes old ones). beta43 gives the player plain white subtitles, swipe to seek and a lock (like VLC and MX Player), puts backed-up folders at the top of the cloud, and shows song covers in the cloud. beta42 keeps the extension on downloads with long titles (Facebook) and fixes a rare crash when a phone-to-phone transfer stops. beta41 shows "10 seconds" in the skip button's place in portrait (taps add up). beta40 moved it off the button. beta39 keeps the video's picture on the player you can see (no more black full or mini player). beta38 opens videos straight on the video screen, whatever played before. beta37 reads YouTube links inside PRISM (NewPipe Extractor, about 1.5 s), downloads four pieces at once, keeps shadow corners round, and fixes the seek bar and videos opening the music screen. beta36 makes Analyze and downloads start sooner. beta35 fixes cloud videos, starts songs sooner and keeps the Analyze light inside its card. beta34 makes the Cloud Explorer the same explorer as the Files side. beta33 streams cloud videos too. beta32 streams songs from the cloud like a music app, with the folder as the queue. beta31 keeps the Safe's PIN setting (it no longer falls back to a password). beta30 shows the Telegram password hint on its own line, in green. beta28 notices a Telegram session ended elsewhere (Log in with a 15 s timer), marks problems on the account photo, and fixes phone sign-in after the QR code. beta27 adds the Cloud Explorer, visible feedback for every action, and fixes the player's black picture. beta26 adds PRISM's own Google Photos-style picture viewer and fixes the grid picking the wrong photo. beta25 adds a Google Photos-style photo grid with drag-to-select, folder backup in place of camera roll, small menus instead of ⋯, and a day/night switch in the top bar. beta24 switches sides by holding the logo only, with a precise sides menu. beta23 makes the sides menu a live logo you hold, slide and zoom. beta22 adds hold-to-select in the Files side (move, copy, ZIP, to the Safe), vibration in time with motion, a tile-less logo and a Pixel-style fingerprint. beta21 adds a mini player, video in its own shape, a logo that shows which side you're on, an app lock timer and a country list for sign-in, and fits the Safe's pad on screen. beta20 gives the Safe its own number pad and Gboard-style keyboard. beta19 can delete the Safe even when it's locked for good. beta18 skips uploads whose content is already in the cloud (SHA-256). beta17 fixes downloads of files uploaded since beta14 (temporary message ids). beta16 keeps cloud downloads going in the background and explains files whose data is gone. beta15 waits for Telegram's connection before opening the cloud and adds a beta log for testers. beta14 sends about a third as many messages to Telegram per backed-up file (one message per file, previews in packs, a self-adjusting gap). beta13 fixes "couldn't read your cloud's key" on every other start. beta12 fixes the Safe and app-lock crash (a missing biometrics permission). beta11 fixes the owner's bugs list: phone-to-phone **Send** and **Receive** with a QR code, a **PIN** for the Safe, an **app lock**, Safe and cloud stability and Telegram limits. beta10 lets you watch a friend's broadcast inside PRISM, installs .apk/.apks/.xapk files, adds audio and subtitle tracks to the player and trims the web hub. beta09 split PRISM into four sides (Media, Hub, Cloud and a new Files side with cleaning and app backup), fixes Telegram sign-in and asks for the passphrase once per phone. beta08 gave the whole app a new look: warm paper and white cards (or a dark theme), black pills, a floating tab bar, motion on every page, and a new logo and app icon. beta07 added:
> - **PRISM Cloud**: your own Telegram as an encrypted cloud and file manager, with no PRISM server, plus the **Safe** (its own passphrase and fingerprint) and automatic **camera-roll backup**.
> - **Remote access**: reach the hub away from home with Tailscale (or ZeroTier or WireGuard).
> - A plain-language **[privacy policy](PRIVACY.md)**, shown once before you start.
>
> beta06 added live screen sharing, rebuilt players and touch feedback.
> beta05 before it was a reliability pass (Vault tab, lighter tab switching, a real download notification, certificate guidance, opt-in phone-to-phone transfer).
>
> None of it has been checked on a phone yet; [docs/TEST_REPORT.md](docs/TEST_REPORT.md) lists what was tested here and what still needs a phone.

<p>
  <img src="docs/screenshots/hub.png" width="240" alt="Hub home: status card and bento grid of features">
  <img src="docs/screenshots/download.png" width="240" alt="Download screen in Liquid Glass">
  <img src="docs/screenshots/cloud.png" width="240" alt="Cloud tab: connect Telegram, encrypted on this phone, no PRISM server">
</p>

## What's inside

| Area | Highlights |
|---|---|
| **Download & Queue** | Analyze a link, pick format/resolution/bitrate/language/subtitles, live progress, cancel/retry/undo, quick share sheet. Queue filters **Active · Done · Failed**. **Playlists and channels** (pick items, one quality for all), **subtitles only**, **scheduled** downloads (later tonight, Wi-Fi only), and an offer to download a **copied link** |
| **Library & player** | Everything PRISM saved, with search and filters. A built-in player: songs lit by their cover, videos with tap, double-tap and swipe gestures, full screen, picture-in-picture, background audio, lock-screen controls, speed, repeat/shuffle, Up next and a sleep timer |
| **Cloud** | Your own Telegram as cloud storage, with no PRISM server: sign in with your account, and PRISM keeps a private **PRISM Cloud** channel as a file manager (folders, upload, previews, open, save, rename, move, delete). Each folder is **encrypted on the phone** (AES-256-GCM, key from your passphrase via Argon2id, plus a recovery key) or, if you choose, stored as is. Other phones on the same account see the same cloud after unlocking |
| **Photo albums** | On the Files and Cloud sides: **Sort photos** puts each photo and video in Selfies & portraits, People, Pets & animals, Food & drinks, Nature & travel, City & places, Home & things or Screenshots, recognised **on the phone** by a built-in image model (nothing is sent anywhere). Move photos between albums, rename, hide or add albums, and clear out **look-alikes** (bursts and re-saved copies) |
| **Hub** | HTTPS hub with its own private certificate, pairing codes and 4-hour sessions. Tabs: **Hub** (state, connecting, devices, remote access), **Share** (Send, Receive, Clipboard), **Broadcast** (Go live, Watch) and Settings |
| **Send & Receive** | Phone to phone on the same Wi-Fi or hotspot: **Receive** shows a QR code with a self-renewing pairing code and saves incoming files in Received; **Send** scans it (no camera permission) and uploads in chunks over HTTPS with a SHA-256 check. Not on Wi-Fi: shortcuts to Wi-Fi, the hotspot and remote access |
| **Private files** | 15-second, single-use codes. **Show code** and **New code** are separate; **Done** never cancels a code, only **Cancel code** does; the code's status comes from the hub itself |
| **Broadcast** | Stream your video/audio **files** (single files or whole folders), or **share your screen live** (with optional sound from apps, never the microphone). Viewers open a link, enter a code (or join without one in **Everyone on Wi-Fi** mode) and get a polished web player with a file manager. **Watch party** keeps every viewer in sync with your remote. Keeps running in the background |
| **Look** | Light (warm paper, white cards, black pills) or dark theme, a floating tab bar whose active tab grows into a pill, pages whose cards rise in, numbers that count up, controls that sink and spring back with haptic ticks; the player follows the theme too. No Material components |
| **Remote access** | Off by default. Reach the hub away from home through **Tailscale** (or ZeroTier/WireGuard): only your own devices can reach it, and pairing still needs the code from the phone. (The tunnels of earlier betas are kept in `removed_features/`.) |
| **Privacy** | No servers, accounts, analytics or ads; PRISM only connects when you ask. See [PRIVACY.md](PRIVACY.md) |
| **Security** | Every outbound request and redirect must reach a public address. Broadcast viewers get a separate role that can't use any other hub feature |

## Install

PRISM runs on **Android 11 to Android 16** and is built for Android 16. Pick one APK:

| APK | For | Size |
|---|---|---|
| `PRISM-2.0.0-rc1-arm64-v8a-optimized.apk` | Almost every phone from the last 7 years (64-bit ARM). **Start with this one** | ~77 MB |
| `PRISM-2.0.0-rc1-armeabi-v7a-optimized.apk` | Older or budget phones with a 32-bit ARM CPU | ~69 MB |
| `PRISM-2.0.0-rc1-universal-optimized.apk` | Any device, when you're not sure (contains all four) | ~256 MB |
| `…-x86_64-optimized.apk`, `…-x86-optimized.apk` | Emulators, Chromebooks, some tablets | ~77–81 MB |

**Optimized** APKs are release code that isn't debuggable, so they run at full speed. **Debug** APKs (`…-debug.apk`) are the same app with debugging on, which makes them noticeably slower. Both use the same package and public test key, so either one installs over the other and keeps your data.

If an APK says "problem parsing the package" or "app not installed", try the universal one. The package is `dev.nostafobic.prism.debug`, so it installs **next to** V1.2.0. Details are in [GUIDE.md](GUIDE.md).

## Build

You need JDK 21, Android SDK 36 and Python 3 (to prepare FFmpeg).

```sh
./gradlew :app:testDebugUnitTest   # 104 unit, HTTPS end-to-end and screenshot tests
./gradlew :app:assembleDebug       # one APK per CPU type + a universal APK in app/build/outputs/apk/debug/
./gradlew :app:lintDebug           # fails if code calls an API newer than Android 11 without a version check
```

GitHub Actions builds the APK and screenshots on every push (`.github/workflows/android.yml`).

## Repository map

File by file, per side, with the links between sides and a symptom → files table: [docs/SKELETON.md](docs/SKELETON.md).

```
app/
  engine/             FFmpeg preparation (16 KB-aligned libwebp) — prepare_ffmpeg.py
  motion/             Blender/Python sources of the old intro film (no longer shipped) and the PRISM Vector font
  src/main/java/dev/nostafobic/prism/
    design/           Design kit: palette and tokens, surfaces, controls, the PRISM mark, motion, PrismFx, toasts
    ui/shell/         App frame: floating top bar and tab bar, pages
    *Screen.kt        Download, Queue, Library, Cloud, Hub (+ pages), Files, Media settings
    AppChrome.kt      The sides frame: side button and picker, profile button and You sheet
    files/            Files side: phone storage, categories, duplicates, starred, app backup, app installer
    watch/            Watching another phone's broadcast in the app: pinned TLS client, live screen decoder
    cloud/            PRISM Cloud: encryption, folder log, engine, Telegram (TDLib) backend, transfers service
    FrameStats.kt     Frame-time summary per tab (JankStats), shown in Settings → Smoothness
    PlayerActivity    In-app player (Media3) + PlaybackService for background audio
    Playlists.kt, DownloadScheduler.kt  Playlist parsing; scheduled / Wi-Fi-only downloads (WorkManager)
    HubBoard.kt       Shared hub clipboard
    BroadcastActivity Native broadcast studio
    Hub*.kt           HTTPS server, access codes, library, runtime, service, ViewModel
    Broadcast*.kt     Broadcast sessions, viewer role, media sources
    PhoneSend.kt      Sending to another phone's Receive screen (pair, offer, chunks, SHA-256)
    QrScan.kt         QR codes read from one camera-app photo or a screenshot (zxing)
    CrashLog.kt, AppLock.kt  Local last-error report; app lock and its cover screen
    PrismLog.kt       Beta log for test builds (You → Beta log)
    OutboundPolicy.kt Public-address rule for outbound requests
    ConvertCommand.kt ffprobe detection and FFmpeg progress (used by broadcast tracks and the video index)
  src/main/assets/hub/  Web hub (index.html, hub.js …) and broadcast player (watch.html/js/css)
  src/test/           Unit, HTTPS end-to-end, Robolectric and screenshot tests
docs/                 Code map (SKELETON.md), roadmap, architecture, design language, decisions, test report
reference/v1.2.0/     Read-only V1.2.0 snapshot
licenses/             Third-party license texts
```

## Documents

[GUIDE.md](GUIDE.md) · [docs/SKELETON.md](docs/SKELETON.md) · [docs/FUTURE.md](docs/FUTURE.md) · [CHANGELOG.md](CHANGELOG.md) · [docs/ROADMAP.md](docs/ROADMAP.md) · [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) · [docs/DESIGN.md](docs/DESIGN.md) · [docs/DECISIONS.md](docs/DECISIONS.md) · [docs/TEST_REPORT.md](docs/TEST_REPORT.md)

## Credits

By nostafobic-dev (AKA ISeeBlueZz). The MP4Vault feature was removed in beta07; it lives on in [MP4Vault](https://github.com/nostafobic-dev/mp4vault) (V2 format by Mr. Root). PRISM Cloud uses [TDLib](https://core.telegram.org/tdlib); PRISM isn't made by or affiliated with Telegram.

PRISM includes:

- [youtubedl-android](https://github.com/yausername/youtubedl-android) 0.18.1, [yt-dlp](https://github.com/yt-dlp/yt-dlp), FFmpeg and QuickJS
- [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) v0.27.1 for YouTube links, with Mozilla Rhino, jsoup, nanojson and Protocol Buffers lite
- scrypt, and Termux's 16 KB-aligned ARM64 libwebp
- NanoHTTPD, Bouncy Castle, ZXing and Coil
- [LiteRT](https://github.com/google-ai-edge/LiteRT) 1.4.2 (TensorFlow Lite) and Google's EfficientNet-Lite0 image model, for photo albums sorted on the phone (Apache-2.0, `licenses/LiteRT-and-EfficientNet-Apache-2.0.txt`)
- [Phosphor Icons](https://phosphoricons.com) 2.1.1 for the icon styles (MIT, `licenses/Phosphor-MIT.txt`)
- the Geist typeface, plus the custom PRISM Vector and Inlay lettering
- the themes' typefaces from Google Fonts (Anton, Archivo, Archivo Black, Big Shoulders Display, Bricolage Grotesque, DM Sans, Fraunces, Instrument Sans, Instrument Serif, Manrope, Plus Jakarta Sans, Sora, Space Grotesk, Unbounded), all under the SIL Open Font License (`licenses/ThemeFonts-OFL.txt`)

## License

PRISM is free software, licensed under the **GNU General Public License v3.0** ([LICENSE](LICENSE)). You may use, study, share and modify it. If you distribute it or a modified version, you must do so under GPL-3.0 and make the corresponding source available.

Copyright © 2026 nostafobic-dev (AKA ISeeBlueZz). Third-party components keep their own licenses; see `licenses/`.
