# PRISM

**Processing, Retrieval, Integration, Storage & Management.** One Android app for your media:

- download video and audio with yt-dlp
- convert files with FFmpeg
- hide encrypted backups inside videos (MP4Vault V2)
- turn your phone into a private local hub: pair browsers, share files, and broadcast your media files to anyone nearby with a 15-second code

> **Status: `2.0.0-beta04`.** This rebuild of V1.2.0-android fixes every finding in the V1.2.0 master audit (F-01 … F-15; kept private) and moves the whole app onto PRISM's own Liquid Glass design system. Some items still need checking on a real phone; [docs/TEST_REPORT.md](docs/TEST_REPORT.md) lists them.

<p>
  <img src="docs/screenshots/hub.png" width="240" alt="Hub home: status card and bento grid of features">
  <img src="docs/screenshots/download.png" width="240" alt="Download screen in Liquid Glass">
  <img src="docs/screenshots/tools.png" width="240" alt="Tools tab: trim, extract, compress, audio, tags, subtitles, convert, vault">
</p>

## What's inside

| Area | Highlights |
|---|---|
| **Download & Queue** | Analyze a link, pick format/resolution/bitrate/language/subtitles, live progress, cancel/retry/undo, quick share sheet. **Playlists and channels** (pick items, one quality for all), **subtitles only**, **scheduled** downloads (later tonight, Wi-Fi only), and an offer to download a **copied link** |
| **Library & player** | Everything PRISM saved, with search and filters. A built-in player with background audio, lock-screen controls, picture-in-picture, speed, repeat/shuffle, a queue and a sleep timer |
| **Tools** | **Trim & cut** (lossless or exact), **Extract** audio / a frame / a GIF, **Compress** to a target size, **Audio tools** (loudness, speed, pitch, volume, cut silence), **Tags & cover**, **Subtitles** (add, burn in, fix timing), **Convert** and **Vault**. All offline, with progress and Cancel |
| **Hub** | HTTPS hub with its own private certificate, pairing codes and 4-hour sessions. A home grid opens Connect, Nearby, Share files, Broadcast, **Clipboard** and Devices pages |
| **Nearby** | Wi-Fi Direct **Send** / **Receive** modes, only one at a time, with **Stop** |
| **Private files** | 15-second, single-use codes. **Show code** and **New code** are separate; **Done** never cancels a code, only **Cancel code** does; the code's status comes from the hub itself |
| **Broadcast** | Stream your video/audio **files** (single files or whole folders) from a native screen. Viewers open a link, enter a code and get a full web player with a file manager. **Watch party** keeps every viewer in sync with your remote. Keeps running in the background |
| **Look** | Liquid Glass everywhere (live blur and refraction for floating bars, intensity slider), PrismFx motion with haptics, no Material components |
| **Security** | Every outbound request and redirect must reach a public address. Broadcast viewers get a separate role that can't use any other hub feature |

## Install

PRISM runs on **Android 11 to Android 16** and is built for Android 16. Pick one APK:

| APK | For | Size |
|---|---|---|
| `PRISM-2.0.0-beta04-arm64-v8a-debug.apk` | Almost every phone from the last 7 years (64-bit ARM). **Start with this one** | ~71 MB |
| `PRISM-2.0.0-beta04-armeabi-v7a-debug.apk` | Older or budget phones with a 32-bit ARM CPU | ~64 MB |
| `PRISM-2.0.0-beta04-universal-debug.apk` | Any device, when you're not sure (contains all four) | ~216 MB |
| `…-x86_64-debug.apk`, `…-x86-debug.apk` | Emulators, Chromebooks, some tablets | ~70 MB |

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

```
app/
  engine/             FFmpeg preparation (16 KB-aligned libwebp) — prepare_ffmpeg.py
  motion/             Blender/Python sources of the intro film and PRISM Vector font
  src/main/java/dev/nostafobic/prism/
    design/           Liquid Glass kit: tokens, glass, backdrop + AGSL lens, controls, PrismFx, toasts
    ui/shell/         App frame: floating top bar and tab bar, pages
    *Screen.kt        Download, Queue, Library, Tools (+ pages), Hub (+ pages), Vault, Settings
    MediaTools.kt     Tools-tab FFmpeg command builders; ToolService runs them
    PlayerActivity    In-app player (Media3) + PlaybackService for background audio
    Playlists.kt, DownloadScheduler.kt  Playlist parsing; scheduled / Wi-Fi-only downloads (WorkManager)
    HubBoard.kt       Shared hub clipboard
    BroadcastActivity Native broadcast studio
    Hub*.kt           HTTPS server, access codes, library, runtime, service, ViewModel
    Broadcast*.kt     Broadcast sessions, viewer role, media sources
    NearbyLinks.kt    Wi-Fi Direct Send/Receive state machine
    OutboundPolicy.kt Public-address rule for outbound requests
    ConvertCommand.kt Converter command builder, detection, progress
  src/main/assets/hub/  Web hub (index.html, hub.js …) and broadcast player (watch.html/js/css)
  src/test/           Unit, HTTPS end-to-end, Robolectric and screenshot tests
docs/                 Roadmap, architecture, design language, decisions, test report
reference/v1.2.0/     Read-only V1.2.0 snapshot (local only, not in git)
licenses/             Third-party license texts
```

## Documents

[GUIDE.md](GUIDE.md) · [docs/FUTURE.md](docs/FUTURE.md) · [CHANGELOG.md](CHANGELOG.md) · [docs/ROADMAP.md](docs/ROADMAP.md) · [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) · [docs/DESIGN.md](docs/DESIGN.md) · [docs/DECISIONS.md](docs/DECISIONS.md) · [docs/TEST_REPORT.md](docs/TEST_REPORT.md)

## Credits

By nostafobic-dev (AKA ISeeBlueZz). [MP4Vault](https://github.com/nostafobic-dev/mp4vault) uses the V2 format by Mr. Root.

PRISM includes:

- [youtubedl-android](https://github.com/yausername/youtubedl-android) 0.18.1, [yt-dlp](https://github.com/yt-dlp/yt-dlp), FFmpeg and QuickJS
- scrypt, and Termux's 16 KB-aligned ARM64 libwebp
- NanoHTTPD, Bouncy Castle, ZXing and Coil
- the Geist typeface, plus the custom PRISM Vector and Inlay lettering

## License

PRISM is free software, licensed under the **GNU General Public License v3.0** ([LICENSE](LICENSE)). You may use, study, share and modify it. If you distribute it or a modified version, you must do so under GPL-3.0 and make the corresponding source available.

Copyright © 2026 nostafobic-dev (AKA ISeeBlueZz). Third-party components keep their own licenses; see `licenses/`.
