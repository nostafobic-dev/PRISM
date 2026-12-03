# Changelog

Newest first.

## 2.0.0-beta05 · in progress

Follows the owner's implementation brief: make PRISM dependable before adding polish.

**Changed**
- **New package name:** `dev.nostafobic_dev.prism` (test builds: `dev.nostafobic_dev.prism.debug`). Android treats it as a new app: it installs next to beta04 instead of replacing it, settings and history start fresh, and the Hub makes a new certificate.
- **Tabs:** Download · Queue · Library · **Vault** · Hub. Vault is its own tab now instead of a page inside Tools.
- Queue → **Create vault** opens the Vault tab straight into *New vault* with that video already chosen.
- **Queue filters:** Active · Done · Failed (no more *All*). Queue opens on Active, which includes queued and scheduled items. Cancelled downloads are under Failed, so they can still be retried or dismissed.
- **Queue cards are more compact:** less padding, a smaller thumbnail, a one-line title, and Cancel sits beside the title (✕ in red) instead of in its own row. A status line that only repeats the state is hidden.
- Queue builds only the rows on screen, so long queues stay smooth.
- **Smoother tab switching:** a short 150 ms cross-fade instead of fade + zoom (instant with *Remove animations* on). Each tab keeps its scroll position, filter and search when you come back.
- **Library opens instantly on revisits:** it shows the last list right away and refreshes it in the background; only visible rows are built; thumbnails are cached (bounded for low-RAM phones) and decode two at a time.
- **Frame timing** per tab in Settings → Diagnostics (and logcat tag `PrismFrames`), to compare smoothness on real phones.

**Removed**
- The **Tools** tab and its pages: Trim & cut, Extract, Compress, Audio tools, Tags & cover, Subtitles and the on-phone Convert page, with their background services.
- The Hub's **Convert** for paired browsers is unchanged; it uses the same converter as before.

**Test this**
- [ ] Install beta05: it appears as a second PRISM next to beta04. Set the download folder again; in the Hub, trust the new certificate on your other devices.
- [ ] The bottom bar shows exactly Download, Queue, Library, Vault, Hub.
- [ ] Vault: create, restore, verify, scan a folder, open a record's info, export history.
- [ ] Finish a video download, tap **Create vault** in Queue: Vault opens on *New vault* with that video as the carrier.
- [ ] Hub → paired browser → Convert a file: still works.
- [ ] Queue: only Active, Done and Failed show; cancel a download and find it under Failed with Retry; the red ✕ cancels the right item.
- [ ] Queue with 30+ items: scrolling is smooth and every button is easy to tap.
- [ ] Switch Download ↔ Library ↔ Queue ↔ Hub 20 times: no pause, blank frame or zoom; scroll down in Library, switch away and back, the position is kept.
- [ ] Settings → Diagnostics → Reset frame timing, switch tabs for a minute, reopen Diagnostics and send the *Frame timing* lines (with the phone model).

## 2.0.0-beta04 · 2026-12-02

**New**
- **Tabs:** Download · Queue · Library · Tools · Hub; Settings moved to the top bar.
- **Tools tab:**
  - **Trim & cut**, with a frame strip, a two-handle selector, keep or remove, and an optional exact cut.
  - **Extract** the audio (without re-encoding or to a new format), one frame (JPG/PNG), or a GIF.
  - **Compress** to a size (8–100 MB or custom).
  - **Audio tools**: loudness, cut silence, speed, pitch, volume.
  - **Tags & cover**.
  - **Subtitles**: add as a track, burn in (with Geist), or shift the timing.
  - Convert and Vault moved here.
  - Every tool runs in the background with progress, Cancel and Play/Open/Share.
- **Library & player:**
  - Everything PRISM saved, with filters, search and Play all.
  - Media3 player with background audio and lock-screen controls, picture-in-picture, speed, repeat/shuffle, a queue and a sleep timer.
  - Queue's **Play** opens it.
- **Playlist & channel downloads:** choose items, one quality for all, queue up to 300.
- **Subtitles only:** save the chosen tracks as files.
- **Scheduled downloads:** In 1 hour / Tonight 1 AM / Tomorrow 6 AM, and Wi-Fi only. Downloads that are queued or scheduled now survive the app closing.
- **Copied-link offer** when PRISM opens (can be turned off).
- **Hub Clipboard:** share text and links between the phone and paired browsers.
- **Watch party** for broadcasts: the phone is the remote and viewers stay in sync.

**Fixed**
- Queued downloads were marked "interrupted" when the app restarted; only downloads that were actually running are now.

**Test this**
- [ ] Trim a video with and without Exact cut; cut out a middle part; make a GIF; compress a video to 25 MB; burn in an SRT.
- [ ] Library: play a song, leave the app (it keeps playing), set a 15-minute sleep timer; play a video and press Home (picture-in-picture).
- [ ] Queue a 5-item playlist; schedule one download for In 1 hour with Wi-Fi only, close PRISM, and check it runs.
- [ ] Copy a YouTube link in another app, open PRISM: the Download offer appears once.
- [ ] Hub Clipboard between the phone and a browser; watch party with two viewers.

## 2.0.0-beta03 · 2026-12-02

**Runs on Android 11 to 16** (was Android 16 only, which caused "problem parsing the package" on older phones).
- Minimum Android 11 (API 30); still targets and is tuned for Android 16 (API 36).
- APKs for every CPU type: ARM64, 32-bit ARM, x86_64 and x86, plus one universal APK. The ARM64 build keeps the 16 KB-aligned libraries Android 15/16 phones need.
- Fallbacks on older versions:
  - live glass blur needs Android 12 (refraction needs 13), so Android 11 gets frosted glass
  - dialogs and the share sheet use a deeper dim where the system can't blur
  - the silver intro filter uses a layer paint before Android 12
  - Wi-Fi Direct asks for Location on Android 11–12 and for Nearby devices on 13+
  - notifications are only asked for on 13+
  - the Wi-Fi Direct receiver and file reads use compatible calls
- Build safety: lint now fails the build if code calls an API newer than Android 11 without a version check, and 7 new tests render the main screens on an Android 11 runtime (74 tests in total).

## 2.0.0-beta02 · 2026-12-02

**Fixed**
- Opening the hub address without `https://` showed "didn't send any data" on other devices. The hub now recognises plain HTTP on its port and redirects to the `https://` address (same page and path). Encrypted connections are unchanged.
- The Hub home shows the full `https://` address instead of hiding the prefix.
- GUIDE: troubleshooting table for connecting other devices.

## 2.0.0-beta01 · 2026-12-02

The full app on the rebuild: every V1.2.0 feature, every audit finding fixed, and Liquid Glass throughout.

**Fixed (audit IDs)**
- **F-01 Wi-Fi Direct**: hosting and finding are two exclusive modes, Send and Receive, each with a Stop button. Switching modes first shuts down the old one and waits for Android to confirm (3 s at most). The hotspot button and the silent fallback to a hotspot are gone. The sending phone shows the group's Wi-Fi name and password. Turning Wi-Fi Direct off is handled, errors use plain words, and the broadcast receiver is no longer exported.
- **F-02 Private codes**:
  - Lifetimes: 15 s for file and viewer codes, 120 s for pairing and offers. An offer's lifetime no longer depends on its code.
  - Re-opening the code sheet shows the same code; **New code** is a separate action.
  - **Done** never cancels a code; **Cancel code** does.
  - The status shown (Active, Used, Expired, Cancelled, Replaced) comes from the hub, and the last failure reason is shown on the phone.
  - Browser countdowns no longer depend on the phone's clock, and codes avoid look-alike characters.
  - A file you picked as private stays private even if the screen rotates while the file picker is open.
  - New tests run the whole private-file unlock over real HTTPS.
- **F-03 Outbound requests**: one policy allows only public addresses (IPv4 and IPv6, including addresses hidden inside IPv6). It is checked on every redirect, for hub links and for subtitle downloads.
- **F-04 Converter**:
  - Inspects each file before converting, so audio-only → video and silent video → audio give a clear message up front.
  - Reads more formats: TS, FLV, WMV/ASF, MPEG, AIFF and AMR.
  - MKV keeps every audio and subtitle track; audio outputs keep cover art.
  - Uses your bitrate and resolution settings.
  - Shows real progress, and Cancel (in the app or the notification) stops FFmpeg within about 1 s. It also stops cleanly when Android's time limit hits, so it never gets stuck as "busy".
  - Gives each file its own result, checks free space before starting, needs less temporary storage, and keeps read access to every file in a long batch.
- **F-05**: Stop Hub cancels downloads and conversions the hub started. Your own queue is not touched.
- **F-06 Library**: **Add temporary copy** says what it does. **Stop sharing** asks first. New **Save a copy**.
- **F-07 Server**: a clean "Hub is busy" (503) when overloaded. Media and page files reuse connections and are cached, so seeking is smoother.
- **F-08**: the Hub no longer redraws its whole screen every 0.7 s. Pages show "Start the hub" instead of going blank.
- **F-09**: web null-safety fix; docs match the app.
- **F-10**: the Hub is a home grid that opens Connect, Nearby, Share files, Broadcast, Convert and Devices.
- **F-11 Broadcast**:
  - Streams your media files (not camera or microphone).
  - Viewers get their own role: they can watch the broadcast and nothing else. Each needs a 15 s single-use code; you can cap the number of viewers; access lasts 4 hours.
  - Files stream straight from storage, with thumbnails, durations and SRT subtitles.
  - Viewers get a web player with full controls and a file manager.
  - The phone stays awake (and Wi-Fi at full speed) only while someone is watching.
- **F-12**: a native broadcast studio that keeps running in the background. The old in-app web studio, WebRTC, and the camera and microphone permissions are gone.
- **F-13 / F-14 Look**:
  - Liquid Glass with live blur and refraction on the floating bars, toasts and dialogs, and a **Glass intensity** setting.
  - PrismFx motion with haptics, which becomes simple fades when Android animations are off.
  - Material components are removed entirely; buttons size to their labels, layouts use grids, tab bar and top bar float.
- **F-15 Intro**: tapping no longer skips the intro.

**Other**
- PRISM is now licensed under GPL-3.0 (`LICENSE`).
- The web hub and the broadcast player use the same glass design as the app.
- 66 automated tests, up from 11: units, real HTTPS end-to-end flows, Robolectric, and screenshots of every main screen.

## 2.0.0-alpha01 · M0 Foundation · 2026-12-02

The new project, design tokens, floating glass tab bar, docs and CI.
