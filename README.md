# PRISM

**Processing, Retrieval, Integration, Storage & Management.** One Android app for your media:

- download video and audio with yt-dlp
- back up and organise files in your own Telegram, encrypted on the phone (PRISM Cloud)
- turn your phone into a private local hub: pair browsers, share files, broadcast your media files or share your screen live with anyone nearby, with a 15-second code

> **Status: `2.0.0-rc39`** (release candidate). This rebuild of V1.2.0-android fixes every finding in the [V1.2.0 master audit](docs/reference/v1.2.0-master-audit.md) (F-01 … F-15). What changed in each version is in [CHANGELOG.md](CHANGELOG.md).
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
| `PRISM-2.0.0-rc39-arm64-v8a-optimized.apk` | Almost every phone from the last 7 years (64-bit ARM). **Start with this one** | ~72 MB |
| `PRISM-2.0.0-rc39-armeabi-v7a-optimized.apk` | Older or budget phones with a 32-bit ARM CPU | ~65 MB |
| `PRISM-2.0.0-rc39-universal-optimized.apk` | Any device, when you're not sure (contains all four) | ~232 MB |
| `…-x86_64-optimized.apk`, `…-x86-optimized.apk` | Emulators, Chromebooks, some tablets | ~72–75 MB |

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
  engine/             FFmpeg and Python preparation (16 KB-aligned libwebp, unused files left out) — prepare_engine.py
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
- the themes' typefaces from Google Fonts (Anton, Archivo, Archivo Black, Barlow, Barlow Condensed, Bebas Neue, Big Shoulders Display, Bodoni Moda, DM Sans, DM Serif Display, Figtree, Fraunces, Instrument Sans, Instrument Serif, Jost, Manrope, Newsreader, Outfit, Rubik, Space Grotesk), all under the SIL Open Font License (`licenses/ThemeFonts-OFL.txt`)

## License

PRISM is free software, licensed under the **GNU General Public License v3.0** ([LICENSE](LICENSE)). You may use, study, share and modify it. If you distribute it or a modified version, you must do so under GPL-3.0 and make the corresponding source available.

Copyright © 2026 nostafobic-dev (AKA ISeeBlueZz). Third-party components keep their own licenses; see `licenses/`.
