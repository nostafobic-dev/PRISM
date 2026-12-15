<div align="center">

<img src="docs/screenshots/logo.png" width="96" alt="PRISM logo">

# PRISM

**Your media, files and cloud in one private Android app.**

Download videos and music · Keep your files in your own encrypted cloud · Share and stream to devices nearby

[![Latest release](https://img.shields.io/github/v/release/nostafobic-dev/PRISM?label=download&color=2ea44f)](https://github.com/nostafobic-dev/PRISM/releases/latest)
[![Android 11+](https://img.shields.io/badge/Android-11%2B-3DDC84?logo=android&logoColor=white)](INSTALL.md)
[![License: GPL v3](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)
[![No tracking](https://img.shields.io/badge/tracking-none-black)](PRIVACY.md)

[**Download**](https://github.com/nostafobic-dev/PRISM/releases/latest) · [Install guide](INSTALL.md) · [User guide](GUIDE.md) · [Privacy](PRIVACY.md) · [What's new](CHANGELOG.md)

</div>

<p align="center">
  <img src="docs/screenshots/media.png" width="200" alt="Media side: download a link, pick the quality">
  <img src="docs/screenshots/cloud.png" width="200" alt="Cloud side: your files in your own Telegram, encrypted on the phone">
  <img src="docs/screenshots/files.png" width="200" alt="Files side: photo albums sorted on the phone">
  <img src="docs/screenshots/hub.png" width="200" alt="Hub side: share files and stream to paired devices">
</p>

---

## What is PRISM?

PRISM (**P**rocessing, **R**etrieval, **I**ntegration, **S**torage & **M**anagement) puts four everyday tools in one app. Tap the side button in the top bar to move between its four **sides**:

| Side | What it does |
|---|---|
| 🎬 **Media** | Paste a link from YouTube or [hundreds of other sites](https://github.com/yt-dlp/yt-dlp/blob/master/supportedsites.md) and download the video or just the audio, in the quality you pick. Whole playlists, subtitles, scheduled and Wi-Fi-only downloads. A full player for everything you saved. |
| ☁️ **Cloud** | Turns **your own Telegram account** into unlimited cloud storage with a real file manager. Files are **encrypted on your phone** before they're uploaded, so not even Telegram can read them. Includes the **Safe** (a second lock for your most private files), automatic **folder backup**, and up to 5 accounts. |
| 📁 **Files** | A fast file manager for your phone: browse, search, see files by kind, find **duplicates**, free up space, and back up your apps. |
| 📡 **Hub** | Turns your phone into a private server for the devices around you. **Send files** to a laptop or another phone, share a **clipboard**, **stream your videos** or **share your screen live**, even host a **watch party**. No cables, no internet, no account. |

And across the app:

- 🖼️ **Photo albums** sorted automatically, **on your phone** (people, pets, food, travel, screenshots, documents…).
- ▶️ **One player** for downloads, phone files, cloud files and broadcasts: gestures, picture-in-picture, background audio, subtitles, resume where you stopped.
- 🎨 **Many themes**, each with its own colours, fonts and app icon, following day and night if you like.
- 🔒 **App lock** with your fingerprint, face or screen lock.

## Private by design

- **No PRISM servers, no PRISM accounts, no analytics, no ads.** The developer never receives your data.
- **Your cloud is your own Telegram**, and encrypted folders use AES-256-GCM with a key made from your passphrase (Argon2id). Lose the passphrase *and* the recovery key, and nobody can open them, not even you.
- **The hub stays on your network.** Only devices that pair with a short code from your phone can use it.
- **Crash reports and the troubleshooting log stay on your phone.** Nothing is sent automatically; you decide if and with whom to share them.

The full, plain-language **[privacy policy](PRIVACY.md)** explains every connection, permission and file PRISM keeps.

## Install

1. Open the **[latest release](https://github.com/nostafobic-dev/PRISM/releases/latest)** on your phone.
2. Download **`PRISM-2.0.0-arm64-v8a.apk`** (right for almost every phone), or **`…-universal.apk`** if you're not sure.
3. Open the file and tap **Install**. Allow *Install unknown apps* if Android asks.

Requires **Android 11 or newer**. Step-by-step help, other APKs and fixes for install problems: **[INSTALL.md](INSTALL.md)**.

> **Using a 2.0.0 test build (rc or beta)?** The stable release is a separate app (`dev.nostafobic.prism`) and installs next to it. [Here's how to move over.](INSTALL.md#coming-from-a-test-build-20-rc-beta)

## Getting started

| I want to… | Go to |
|---|---|
| Download a video or song | **Media → Download**: paste the link, tap **Analyze**, pick a quality, **Queue download** |
| Use Telegram as my cloud | **Cloud → Connect Telegram**, sign in, choose a passphrase, **save the recovery key** |
| Back up my camera folder | **Cloud → Settings → Folder backup** |
| Send a file to my laptop | **Hub → Start**, open the address shown on your laptop's browser, type the pairing code |
| Find duplicates and free space | **Files → Clean** |

Everything else is in the **[user guide](GUIDE.md)**.

## FAQ

<details>
<summary><b>Is PRISM free?</b></summary>

Yes. It's free, has no ads and no in-app purchases, and its source code is open under the GPL-3.0 license.
</details>

<details>
<summary><b>Why isn't it on the Play Store?</b></summary>

Google Play doesn't allow apps that download videos from YouTube and similar sites. You install it from this repository instead; see [INSTALL.md](INSTALL.md).
</details>

<details>
<summary><b>Do I need a Telegram account?</b></summary>

Only for the Cloud side. Media, Files and Hub work without one.
</details>

<details>
<summary><b>Can Telegram or the developer see my cloud files?</b></summary>

Not the ones in encrypted folders (the default) or in the Safe: they're encrypted on your phone first. Telegram can see how many files you have and how big they are. Folders you deliberately make *unencrypted* are readable by Telegram. The developer has no access to your account at all.
</details>

<details>
<summary><b>I forgot my cloud passphrase.</b></summary>

Use your **recovery key** (shown once when you set up the cloud). If you've lost both, encrypted files can't be opened by anyone; **Cloud → Forgot it? → Start over** gives you a new, empty cloud.
</details>

<details>
<summary><b>Something went wrong. How do I report it?</b></summary>

Open a [bug report](https://github.com/nostafobic-dev/PRISM/issues/new/choose). In PRISM, **You → Troubleshooting log → Share log** gives you a file to attach. It never contains passwords, codes or keys.
</details>

## Build it yourself

You need **JDK 21**, the **Android SDK** (platform 36) and **Python 3**.

```sh
git clone https://github.com/nostafobic-dev/PRISM.git
cd PRISM
./gradlew :app:assembleDebug        # debug APKs in app/build/outputs/apk/debug/
./gradlew :app:testDebugUnitTest    # the test suite (about 15 minutes)
```

Release builds, signing and the optional built-in Telegram app ID: [GUIDE.md › Build it yourself](GUIDE.md#build-it-yourself). The code map is [docs/SKELETON.md](docs/SKELETON.md).

## Contributing

Bug reports, ideas and pull requests are welcome. Please read **[CONTRIBUTING.md](CONTRIBUTING.md)** first, and report security problems privately as described in **[SECURITY.md](SECURITY.md)**.

## Project documents

| Document | What's in it |
|---|---|
| [INSTALL.md](INSTALL.md) | Installing, updating and checking the APK |
| [GUIDE.md](GUIDE.md) | How to use every part of PRISM, troubleshooting |
| [PRIVACY.md](PRIVACY.md) | The privacy policy |
| [CHANGELOG.md](CHANGELOG.md) | What changed in each version |
| [SECURITY.md](SECURITY.md) | Reporting security problems |
| [CONTRIBUTING.md](CONTRIBUTING.md) | How to help, house rules for code |
| [docs/SKELETON.md](docs/SKELETON.md) | Code map: which file does what |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) · [docs/DESIGN.md](docs/DESIGN.md) · [docs/DECISIONS.md](docs/DECISIONS.md) | How it's built, the design language, and why things are the way they are |

## Credits

Made by **nostafobic-dev** (AKA ISeeBlueZz). PRISM Cloud uses [TDLib](https://core.telegram.org/tdlib); PRISM isn't made by or affiliated with Telegram. The MP4Vault feature of V1 lives on in [MP4Vault](https://github.com/nostafobic-dev/mp4vault) (V2 format by Mr. Root).

PRISM is built on these open-source projects:

- [youtubedl-android](https://github.com/yausername/youtubedl-android) 0.18.1, [yt-dlp](https://github.com/yt-dlp/yt-dlp), FFmpeg and QuickJS
- [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) v0.27.1 for YouTube links, with Mozilla Rhino, jsoup, nanojson and Protocol Buffers lite
- [TDLib](https://github.com/tdlib/td) (Telegram Database Library)
- [AndroidX Media3](https://github.com/androidx/media) (the player), Jetpack Compose and WorkManager
- scrypt, and Termux's 16 KB-aligned ARM64 libwebp
- NanoHTTPD, Bouncy Castle, ZXing and Coil
- [LiteRT](https://github.com/google-ai-edge/LiteRT) 1.4.2 (TensorFlow Lite) and Google's EfficientNet-Lite0 image model, for photo albums sorted on the phone (Apache-2.0, `licenses/LiteRT-and-EfficientNet-Apache-2.0.txt`)
- [Phosphor Icons](https://phosphoricons.com) 2.1.1 for the icon styles (MIT, `licenses/Phosphor-MIT.txt`)
- the Geist typeface, plus the custom PRISM Vector and Inlay lettering
- the themes' typefaces from Google Fonts (Anton, Archivo, Archivo Black, Barlow, Barlow Condensed, Bebas Neue, Big Shoulders Display, Bodoni Moda, Bricolage Grotesque, DM Sans, DM Serif Display, Figtree, Fraunces, Instrument Sans, Instrument Serif, Jost, Manrope, Newsreader, Outfit, Plus Jakarta Sans, Rubik, Space Grotesk), all under the SIL Open Font License (`licenses/ThemeFonts-OFL.txt`)

## License

PRISM is free software, licensed under the **[GNU General Public License v3.0](LICENSE)**. You may use, study, share and modify it. If you distribute it or a modified version, you must do so under GPL-3.0 and make the corresponding source available.

Copyright © 2026 nostafobic-dev (AKA ISeeBlueZz). Third-party components keep their own licenses; see [`licenses/`](licenses/).
