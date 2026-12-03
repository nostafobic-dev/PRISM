# PRISM

**Processing, Retrieval, Integration, Storage & Management.** One Android app for your media:

- download video and audio with yt-dlp
- convert files for paired browsers with FFmpeg
- hide encrypted backups inside videos (MP4Vault V2)
- turn your phone into a private local hub: pair browsers, share files, broadcast your media files or share your screen live with anyone nearby, with a 15-second code

> **Status: `2.0.0-beta06`.** This rebuild of V1.2.0-android fixes every finding in the [V1.2.0 master audit](docs/reference/v1.2.0-master-audit.md) (F-01 … F-15) and moves the whole app onto PRISM's own Liquid Glass design system. beta06 adds:
> - **Live screen sharing** in Broadcast, with a code or for everyone on the Wi-Fi, with optional sound from apps.
> - A rebuilt player in the app and in viewers' browsers.
> - Touch that answers: controls sink and spring back, with haptic ticks.
>
> beta05 before it was a reliability pass (Vault tab, lighter tab switching, a real download notification, certificate guidance, opt-in phone-to-phone transfer).
>
> None of it has been checked on a phone yet; [docs/TEST_REPORT.md](docs/TEST_REPORT.md) lists what was tested here and what still needs a phone.

<p>
  <img src="docs/screenshots/hub.png" width="240" alt="Hub home: status card and bento grid of features">
  <img src="docs/screenshots/download.png" width="240" alt="Download screen in Liquid Glass">
  <img src="docs/screenshots/vault.png" width="240" alt="Vault tab: new vault, restore or verify, scan, history">
</p>

## What's inside

| Area | Highlights |
|---|---|
| **Download & Queue** | Analyze a link, pick format/resolution/bitrate/language/subtitles, live progress, cancel/retry/undo, quick share sheet. Queue filters **Active · Done · Failed**. **Playlists and channels** (pick items, one quality for all), **subtitles only**, **scheduled** downloads (later tonight, Wi-Fi only), and an offer to download a **copied link** |
| **Library & player** | Everything PRISM saved, with search and filters. A built-in player: songs lit by their cover, videos with tap, double-tap and swipe gestures, full screen, picture-in-picture, background audio, lock-screen controls, speed, repeat/shuffle, Up next and a sleep timer |
| **Vault** | Its own tab: hide files or a folder inside a video as an encrypted MP4Vault V2 backup, restore or verify with the passphrase, scan for vault videos, and keep a history. A finished video in the Queue opens **New vault** with that video chosen |
| **Hub** | HTTPS hub with its own private certificate, pairing codes and 4-hour sessions. A home grid opens Connect, Nearby, Share files, Broadcast, **Clipboard** and Devices pages |
| **Nearby** | Wi-Fi Direct **Send** / **Receive** modes, only one at a time, with **Stop**; asks for 5 GHz first. **Fast transfer (beta, opt-in)**: phone-to-phone, both ways, over an encrypted direct link (J-PAKE pairing code + TLS 1.3), with MB/s, time left, Cancel, Resume and a SHA-256 check |
| **Private files** | 15-second, single-use codes. **Show code** and **New code** are separate; **Done** never cancels a code, only **Cancel code** does; the code's status comes from the hub itself |
| **Broadcast** | Stream your video/audio **files** (single files or whole folders), or **share your screen live** (with optional sound from apps, never the microphone). Viewers open a link, enter a code (or join without one in **Everyone on Wi-Fi** mode) and get a polished web player with a file manager. **Watch party** keeps every viewer in sync with your remote. Keeps running in the background |
| **Look** | Liquid Glass everywhere (live blur and refraction for floating bars, intensity slider), PrismFx motion, controls that sink and spring back under a finger with haptic ticks, no Material components |
| **Security** | Every outbound request and redirect must reach a public address. Broadcast viewers get a separate role that can't use any other hub feature |

## Install

PRISM runs on **Android 11 to Android 16** and is built for Android 16. Pick one APK:

| APK | For | Size |
|---|---|---|
| `PRISM-2.0.0-beta06-arm64-v8a-optimized.apk` | Almost every phone from the last 7 years (64-bit ARM). **Start with this one** | ~66 MB |
| `PRISM-2.0.0-beta06-armeabi-v7a-optimized.apk` | Older or budget phones with a 32-bit ARM CPU | ~60 MB |
| `PRISM-2.0.0-beta06-universal-optimized.apk` | Any device, when you're not sure (contains all four) | ~205 MB |
| `…-x86_64-optimized.apk`, `…-x86-optimized.apk` | Emulators, Chromebooks, some tablets | ~67 MB |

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

```
app/
  engine/             FFmpeg preparation (16 KB-aligned libwebp) — prepare_ffmpeg.py
  motion/             Blender/Python sources of the intro film and PRISM Vector font
  src/main/java/dev/nostafobic/prism/
    design/           Liquid Glass kit: tokens, glass, backdrop + AGSL lens, controls, PrismFx, toasts
    ui/shell/         App frame: floating top bar and tab bar, pages
    *Screen.kt        Download, Queue, Library, Vault, Hub (+ pages), Settings
    FrameStats.kt     Frame-time summary per tab (JankStats), shown in Settings → Smoothness
    PlayerActivity    In-app player (Media3) + PlaybackService for background audio
    Playlists.kt, DownloadScheduler.kt  Playlist parsing; scheduled / Wi-Fi-only downloads (WorkManager)
    HubBoard.kt       Shared hub clipboard
    BroadcastActivity Native broadcast studio
    Hub*.kt           HTTPS server, access codes, library, runtime, service, ViewModel
    Broadcast*.kt     Broadcast sessions, viewer role, media sources
    NearbyLinks.kt    Wi-Fi Direct Send/Receive state machine
    NativeLink.kt, LinkReceiver.kt, LinkPanel.kt  Fast transfer (beta): J-PAKE pairing, TLS 1.3 link, receiver and its panel
    OutboundPolicy.kt Public-address rule for outbound requests
    ConvertCommand.kt Converter command builder, detection, progress (used by the hub's browser Convert)
  src/main/assets/hub/  Web hub (index.html, hub.js …) and broadcast player (watch.html/js/css)
  src/test/           Unit, HTTPS end-to-end, Robolectric and screenshot tests
docs/                 Roadmap, architecture, design language, decisions, test report
reference/v1.2.0/     Read-only V1.2.0 snapshot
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
