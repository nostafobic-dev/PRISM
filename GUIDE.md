# PRISM guide

- [Install](#install)
- [Using PRISM](#using-prism)
- [What to test](#what-to-test)
- [Report a bug](#report-a-bug)
- [Request a feature](#request-a-feature)
- [Build it yourself](#build-it-yourself)
- [Glossary](#glossary)

---

## Install

1. Copy the APK to the phone and open it. Use `PRISM-2.0.0-beta04-arm64-v8a-debug.apk` for most phones, `…-armeabi-v7a-…` for older 32-bit phones, or `…-universal-…` if unsure (it works everywhere but is about 216 MB). Allow *Install unknown apps* for your file manager or browser if Android asks.
2. The app is called **PRISM**, with package `dev.nostafobic_dev.prism.debug` (since 2.0.0-beta05). It installs **next to** V1.2.0 (`dev.nostafobic.grab`) and next to beta04 and earlier (`dev.nostafobic.prism.debug`), so uninstall those when you no longer need them. Data is not shared between them: set your download folder and cookies again in Settings, and trust the Hub certificate again on your other devices.
3. Requirements: Android 11 or newer, any CPU type. Android 16 gets everything; see *Android versions* below.
4. Future debug builds are signed with the same key (`app/debug.keystore`), so they install over this one and keep your data. That key is public and only for testing; never sign a release with it.

## Android versions

Everything works on Android 11 and newer. A few effects need newer system features:

| Feature | Android 13–16 | Android 12 | Android 11 |
|---|---|---|---|
| Live glass blur behind the top and tab bars | ✅ with refraction | ✅ blur only | Frosted glass (no live blur) |
| Blurred app behind dialogs and the share sheet | ✅ | ✅ | Darker dim instead |
| Nearby Send/Receive permission | *Nearby devices* | *Location* (keep Location on) | *Location* (keep Location on) |
| Notification permission prompt | Asked once | Not needed | Not needed |

## Using PRISM

The tabs are **Download · Queue · Library · Vault · Hub**. Settings is the gear in the top bar.

### Download
- **Video / Audio / Shorts / Reels**: paste a link, **Analyze**, pick the quality and tap **Queue download**.
- **Playlist**: paste a playlist or channel link (a channel lists its Videos tab). Tick the items you want (up to 300), pick one quality, then **Queue N items**.
- **Subtitles only**: after analyzing, select subtitle tracks and tap **Save subtitles only**. They go to *Subtitles*.
- **When**: choose *Now*, *In 1 hour*, *Tonight, 1 AM* or *Tomorrow, 6 AM*, and/or **Wi-Fi only**. PRISM wakes itself up at that time, even if it's closed.
- **Copied links**: copy a link in another app, then open PRISM. A message offers **Download**. Turn this off in Settings → Downloads.

### Queue
- **Active** (the default) shows queued, scheduled, downloading and processing items. The red **✕** cancels one.
- **Done** has **Play**, **Share** and, for videos, **Create vault**.
- **Failed** also holds cancelled downloads; **Retry** starts them again, the grey **✕** removes them (with **Undo**).

### Library
Everything PRISM saved in its download folder: filter by type, search, **Play all**. Tap a video or song to play it in PRISM's player:
- Audio keeps playing after you leave the app, with lock-screen controls.
- A video floats in picture-in-picture when you go home.
- There's speed, repeat, shuffle, an "Up next" list, and a **sleep timer** (15–60 min with a 10-second fade, or "end of item").

### Vault
Hide encrypted files inside a video (MP4Vault V2). The video still plays normally; only the passphrase opens what's inside.
- **New vault**: choose a carrier video and a file (or **Choose a folder instead**), type the passphrase twice, add an optional encrypted note, and tap **Create vault**.
- From **Queue**, a finished video has **Create vault**: it opens here with that video already chosen.
- **Restore**: open a vault video and enter the passphrase to get the files back, or just **verify** that they're intact.
- **Scan**: find vault videos in a folder on this phone.
- **History** lists recent vaults; **Export history** saves it as a file.

### Settings
**Glass intensity** moves the glass from Clear to Tinted. **Spectrum light** turns the color accents on and off (so does the RGB chip in the top bar).

### Hub
Open **Hub → Start**. The home screen is a grid; each tile opens its own page:

- **Connect**: the hub address(es), **New pairing code**, and **Trust & certificate** (share or export the `.cer`, compare its fingerprint). On the other device, trust the certificate once, open the address and enter the code.
- **Nearby**: two phones, no router. Tap **Send** on one phone and **Receive** on the other. Only one mode runs at a time, and each has **Stop**. The sending phone also shows a Wi-Fi name and password that iPhones and PCs can join. For anything else, turn on your phone's own hotspot in Android settings.
- **Share files**:
  - **Send to a device**: pick a recipient and a file. They type the transfer code (2 minutes).
  - **Library**: **Add temporary copy** shares a copy with paired browsers until the hub stops. With **Require a private code** on, each viewer needs a code.
  - **Show code** opens the current code; **New code** replaces it. A code lasts **15 seconds** and works **once**. While the sheet is open, a new code appears when the old one runs out (the old one keeps working for 3 more seconds).
  - **Done** just closes the sheet; the code keeps working until it expires. **Cancel code** is the only thing that kills it.
  - **Stop sharing** (with confirmation) removes the copy. **Save a copy** keeps it in *Received*.
- **Broadcast**: opens the broadcast studio.
- **Clipboard**: type or paste text or a link and **Send to devices**. It appears on the phone and in every paired browser (the browser hub has a Clipboard pane too), where anyone can **Copy** or **Open** it. Cleared when the hub stops.
- **Devices**: paired browsers. **End session** disconnects one.

### Broadcast
1. **Hub → Broadcast** → enter a title → **Choose files** or **Choose a folder** (sub-folders keep their structure). To add subtitles, pick an `.srt` file with the same name as the video, or put it next to the video in the folder.
2. Leave **Require a viewer code** on unless everyone on the network may watch.
3. Share the link or show its QR. Viewers open it in a browser (they must trust the hub's certificate, same as pairing), enter their name and the code from **Show viewer code**.
4. Viewers get a file manager (folders, search, sort, grid/list, Play all, select several) and a player. The player has:
   - seeking, ±10 s, speed 0.5–2×, volume
   - full screen, picture-in-picture, background audio with lock-screen controls
   - a sleep timer, subtitles, repeat/shuffle, and resume where they left off
5. **Watch party**: choose a file and tap **Start watch party**. Your phone becomes the remote (**Play all / Pause all**, ±10 s, scrub, switch file) and every viewer's player follows within about a second. A viewer can tap **Watch on my own** to step out, and **Follow the host** to rejoin.
6. You can leave the screen or lock the phone; the broadcast keeps going. **Remove** disconnects one viewer; **Stop broadcast** ends it for everyone.

### Intro
The opening film always plays from the launcher and can't be skipped by tapping. It is still bypassed when Android animations are off, with TalkBack, and when PRISM opens from a share, a notification or the hub.

## Troubleshooting the hub

| What you see on the other device | Cause | Fix |
|---|---|---|
| "Didn't send any data" / empty page | Older builds: the address was opened with `http://` | Use the full `https://` address. Builds after beta01 redirect automatically |
| "Your connection is not private" | The device doesn't trust the hub's certificate yet | **Hub → Connect → Trust & certificate**: install the `.cer` on that device, then reload |
| "Took too long to respond" | The two devices can't reach each other: guest Wi-Fi or "AP/client isolation" on the router, or different networks | Use the same normal Wi-Fi, or **Nearby → Send/Receive**, or your phone's hotspot |
| Works on the host phone only | One of the above. The host phone always reaches itself | Check the three rows above in order |

## What to test

See [docs/TEST_REPORT.md](docs/TEST_REPORT.md): it lists everything proven by tests here and the checks that need your phone.

## Report a bug

```
Build:      2.0.0-beta04            (Settings → bottom card)
Phone:      model, Android version
Where:      tab / page / button
Steps:      1. … 2. … 3. …
Expected:   …
Actual:     …  (exact message text; for codes, the "Last failed attempt" line)
Every time? yes / sometimes / once
Other side: browser + device, if a second device was involved
```

Never send codes, passwords or vault passphrases in a report.

## Request a feature

Say what you want to achieve and who uses it (you on the phone, a paired browser, a broadcast viewer). I'll add it to [docs/ROADMAP.md](docs/ROADMAP.md) and note any decision in [docs/DECISIONS.md](docs/DECISIONS.md).

## Build it yourself

- Install JDK 21, the Android SDK with platform 36, and Python 3.
- `./gradlew :app:assembleDebug` builds `app/build/outputs/apk/debug/app-debug.apk`.
- `./gradlew :app:testDebugUnitTest` runs every test; screen previews land in `app/build/screenshots/`.
- Pushing to GitHub runs the same steps in Actions and attaches the APK and screenshots to the run.

## Glossary

| Term | Meaning |
|---|---|
| **Hub** | The phone's private HTTPS server for nearby browsers |
| **Pairing code** | Lets a browser become a trusted device for 4 hours (code lasts 2 min) |
| **Viewer code** | 15-second, single-use code for one private file or one broadcast viewer |
| **Send / Receive** | The two Wi-Fi Direct modes; only one runs at a time |
| **Broadcast** | Streaming your media files to viewers through a web player |
| **Watch party** | A broadcast mode where every viewer plays the same file at the same moment, controlled from the phone |
| **Liquid Glass** | PRISM's translucent, blurred, refracting material |
| **PrismFx** | Short light effects for toggles, starts, success and failure |
