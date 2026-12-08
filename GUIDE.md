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

1. Copy the APK to the phone and open it. Use `PRISM-2.0.0-beta05-arm64-v8a-optimized.apk` for most phones, `…-armeabi-v7a-…` for older 32-bit phones, or `…-universal-…` if unsure (it works everywhere but is about 205 MB). It installs over beta04 and the debug APK and keeps your settings and queue. Use the **optimized** APK: the `…-debug.apk` ones are much slower because debugging is on. Allow *Install unknown apps* for your file manager or browser if Android asks.
2. The app is called **PRISM**, with package `dev.nostafobic.prism.debug`. It installs **next to** V1.2.0 (`dev.nostafobic.grab`), so you can compare the two. Data is not shared between them: set your download folder and cookies again in Settings.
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

The tabs are **Download · Queue · Library · Cloud · Hub**. Settings is the gear in the top bar.

**Opening PRISM again** (beta89): within six hours it opens on the tab you left; later, on the first one.

**Moving around** (beta78): swipe left or right anywhere on a page for the next or previous tab, or drag along the tab bar and let go over a tab. On a tab with two or three views (Broadcast: Go live / Watch, Share: Send / Receive, Files → Clean), tap the switch under the title or drag its highlight across.

### Download
- **Video / Audio / Shorts / Reels**: paste a link, **Analyze**, pick the quality and tap **Queue download**.
- **Playlist**: paste a playlist or channel link (a channel lists its Videos tab). Tick the items you want (up to 300), pick one quality, then **Queue N items**.
- **Subtitles only**: after analyzing, select subtitle tracks and tap **Save subtitles only**. They go to *Subtitles*.
- **When**: choose *Now*, *In 1 hour*, *Tonight, 1 AM* or *Tomorrow, 6 AM*, and/or **Wi-Fi only**. PRISM wakes itself up at that time, even if it's closed.
- **Song covers**: PRISM puts the video's thumbnail in MP3, M4A, Opus and FLAC files as their cover, and checks that it's there. WAV files can't hold one, so their cover appears only in PRISM. If a source has no picture, the song still saves and the Queue says "No cover art".
- **Copied links**: copy a link in another app, then open PRISM. A message offers **Download**. Turn this off in Settings → Downloads.

### Library
Everything PRISM saved in its download folder: filter by type, search, **Play all**. Tap a video or song to play it in PRISM's player:
- Songs show their cover large, and its colours light the screen. Drag the seek bar: a bubble shows the time under your finger.
- Audio keeps playing after you leave the app, with lock-screen controls.
- Videos: **tap** to show or hide the controls, **double-tap** the left or right side to skip 10 s (keep tapping to add more), the middle to play or pause. **Swipe up or down** on the left for brightness, on the right for volume. **Full screen** turns the phone sideways; turn it back by hand to leave.
- A video floats in picture-in-picture when you go home, with Previous, Play/Pause and Next.
- **Minimize**: swipe down (in full screen, the middle of the screen) or press Back: the video shrinks into a floating box over the page. **Drag the box up** (or tap it) to open the player again; drag it sideways to move it to the other corner, down to close it.
- **Resume**: a video (or long audio) opens where you stopped, with **Start over** for a few seconds. It keeps the audio track and speed you picked for it; repeat and shuffle stay too. Files → Settings → **Player memory** → **Forget what you watched** clears this.
- **Continue watching** at the top of the Library's Videos and Files → Videos, as big cards with a play button and how much is left; video cards show how far you got. **Group series** (Library, Files → Videos, the Cloud's videos) puts a show's episodes together.
- **Up next**: at the end of a video in a folder or series, the next one starts after 5 seconds; **Cancel** stays, **Play now** goes at once. Songs play straight on.
- **Subtitles** turn on by themselves, in your phone's language when the video has it (or the language you picked last). The **subtitles button** picks another track, **Off** (remembered for the next videos) or **Load a subtitle file**. Picture subtitles from Blu-ray and DVD rips show too.
- **⋯ → Playback**: speed, repeat, shuffle and a **sleep timer** (15–60 min with a 10-second fade, or "end of item"). The "Up next" list is below the player.

### Queue
Three filters: **Active** (queued, scheduled, downloading and processing), **Done** and **Failed**. Cancelled downloads are under **Failed**, where **Retry** puts them back in Active and **×** dismisses them (with Undo).
- **Play** opens a finished file in PRISM's player; the link icon shares it.
- While something downloads, the notification shows the item, its state, percent, speed and time left, with **Cancel**. Tap it to jump to that item in the Queue. If notifications are off, downloads still run; the Queue shows **Turn on** to fix it.

### Cloud
Your own Telegram account as cloud storage. There's no PRISM server: files go to a private channel called **PRISM Cloud** in your account. PRISM isn't made by or affiliated with Telegram.

**First time**
1. **Connect Telegram** and read what PRISM will and won't do, then **I understand**.
2. If PRISM asks for an **app ID**: open my.telegram.org in a browser, sign in with your number (the code arrives in your Telegram app), tap **API development tools**, fill in App title *PRISM*, Short name *prism*, Platform *Android*, and **Create application**. Copy **api_id** and **api_hash** into PRISM. You do this once; it stays encrypted on the phone.
3. Sign in with your phone number and the code Telegram sends (or **Sign in with a QR code** from another device: Telegram → Settings → Devices → Link Desktop Device). Enter your Telegram password if you have two-step verification.
4. PRISM creates the **PRISM Cloud** channel (muted and archived, so it stays out of your way).
5. Choose a **passphrase**. Then PRISM shows a **recovery key** once: copy or save it somewhere safe, away from the phone. Without the passphrase or the recovery key, encrypted files can't be opened by anyone, including you.

**Using it**
- **Upload** files, **New folder** (encrypted by default; you can make a folder unencrypted after reading the warning; this can't be changed later), tap a folder to open it, and the path at the top to go back.
- **⋯** on any item: **Open on this phone**, **Save to phone** (Downloads / PRISM / Cloud), **Rename**, **Move to…**, **Delete** (removes it from your Telegram for good).
- Encrypted files show a small lock. Telegram only ever receives scrambled data for them, with random names. Folder names are always private, even for unencrypted folders.
- Uploads and downloads keep going in the background, with a notification. Files over 2 GB are split into parts automatically.
- **Keep PRISM connected** (the card on the Cloud home, **Set up** or **Background**): **Allow** asks Android's own question to stop pausing PRISM to save battery; the steps above it open your phone maker's own switches.
- **Another phone**: sign in to the same Telegram account in PRISM and unlock with the passphrase (or recovery key) to see the same cloud.
- **Sign out of Telegram** forgets the session and the cloud's key on this phone. Your files stay in Telegram.

**Camera-roll backup** (in the Cloud tab, below your files)
- **Turn on**, allow access to photos and videos, choose what to back up and keep **Encrypt** and **Wi-Fi only** on unless you have a reason not to, then **Start**.
- New photos and videos go to **Camera roll / YYYY-MM**. PRISM checks when new ones appear and every few hours, waits while the battery is low, and never uploads the same photo twice.
- **Back up now** checks straight away. **Free up space** deletes from the phone the photos and videos that are already in your cloud; Android asks you to confirm first.
- It only runs while you're signed in and the cloud is unlocked on this phone.

**Safe** (switch at the top of the Cloud tab)
- A second lock for private documents, audio and videos, with **its own passphrase and recovery key**. The cloud's passphrase doesn't open it, and the main cloud can't see what's inside.
- **Add here** opens PRISM's own Files browser: tap files, or hold a folder to add all of it with its folders inside, then **Add** → **Move** (each original leaves the phone once it's stored) or **Copy** (the originals stay). **From another app** uses Android's picker.
- **Moving between the cloud and the Safe**: hold files or folders → **More → Move to the Safe** (in the Safe: **Move to the cloud**), pick the folder, read what will happen, **Move**. Each file is downloaded to the phone and uploaded again with the other key, so it takes about as long as both; the original is deleted only once the new copy is stored. Follow it on **Backup**. If the Safe is locked, PRISM opens it first.
- Photos open inside PRISM; videos and songs play in PRISM's player. Other kinds of files open in another app only after a warning, because that app gets a decrypted copy.
- **Opening the Safe on another phone**: it shows the keyboard first; if your Safe has a 6-digit PIN, tap **Use PIN instead**.
- **Forgot the cloud's passphrase?** On the unlock page, **Use my recovery key** opens it too. Lost both? **Forgot it?** → **Start over…** makes a new, empty cloud: you choose whether the old "PRISM Cloud" channel is deleted or kept in Telegram as "PRISM Cloud (old)" (files from normal folders can still be saved from it there), type DELETE and confirm with your screen lock. Encrypted files in the old cloud can't be opened by anyone.
- **Safe settings**: **Unlock with fingerprint** (on this phone), **Ask for both** (passphrase and fingerprint every time), **Lock now**. The Safe also locks when you leave the Cloud tab, or two minutes after you leave PRISM; uploads and moves already running finish first. Screenshots are blocked while it's open.

### Photo albums
On the **Files** home (your phone) and the **Cloud** home (your cloud), under Kinds.
- **Sort photos** starts it. PRISM looks at each photo on the phone itself (nothing is sent anywhere; videos aren't sorted) and puts it in an album: Selfies & portraits, People, Pets & animals, Food & drinks, Nature & travel, City & places, Home & things, Screenshots, Documents & cards. The count shows how far it is; **Stop** keeps what's done and **Sort now** carries on. New photos on the phone are sorted as they arrive, even while PRISM is closed; new photos in the cloud while the Cloud is open.
- **Sort again** (in the pencil's page, or Settings → Photo albums) sorts every photo afresh; photos you moved stay put.
- Tap an album to see it as the photo grid. To put a photo somewhere else: hold it, **More → Move to album**, and pick one or **New album…**.
- The **pencil** next to Albums: rename, hide (the photos stay), make your own album, remove your own. The **folder** button on your own album picks folders whose photos (sub-folders too) fill it; a new album asks for them straight away.
- **Duplicates** (Files → Clean → Duplicates, or Cloud → Places → Duplicates): files with exactly the same content. The oldest copy is kept; tap to change the picks, then **Delete**. **Look again** checks the phone again and says what it found.
- **Forget albums** (Files or Cloud → Settings) turns it off and deletes what was sorted. The Safe is never sorted.

### Settings
**App icon** (beta85, You → App icon): pick any theme's icon, or **Restore default icon**. **Change with day and night** (beta87) makes it follow the theme on screen; tapping Day or Night at the top asks, and choosing Auto asks once. Picking a theme in You → Themes also offers its icon; **Keep current** leaves the icon alone. PRISM stays open while the icon changes; some launchers take the old icon off the home screen, so add PRISM again from the app drawer.

**Glass intensity** moves the glass from Clear to Tinted. **Live blur** (Android 12+) blurs what scrolls under the top and tab bars; turn it off if scrolling feels slow. **Spectrum light** turns the color accents on and off (so does the RGB chip in the top bar). **Nearby → Fast phone-to-phone transfer** turns on the beta native transfer (off by default).

### Hub
Open **Hub → Start**. The home screen is a grid; each tile opens its own page:

- **Connect**: three steps.
  1. **Trust this phone**, once on each device. **Share certificate** or **Export .cer** sends PRISM's public certificate (`PRISM-Local-Hub.cer`). Pick the other device (Android, Windows, Mac, iPhone, Linux) to see its install steps, and compare the SHA-256 fingerprint shown in PRISM (**Copy** helps on a computer). Android and iPhone need a manual step in Settings; no app can install a certificate for you.
  2. **Open the address** in a browser on that device.
  3. **Enter a pairing code**.
- **Nearby**: two phones, no router. Tap **Send** on one phone and **Receive** on the other. Only one mode runs at a time, and each has **Stop**. The sending phone also shows a Wi-Fi name and password that iPhones and PCs can join, and the band (PRISM asks for 5 GHz first, which is faster). For anything else, turn on your phone's own hotspot in Android settings.
  - **Fast transfer (beta)**: turn on **Settings → Nearby → Fast phone-to-phone transfer** on both phones.
    1. Phone A: **Send**, then **New pairing code**.
    2. Phone B: **Receive**, **Join**, then type the code under **Fast transfer** and tap **Pair**. No certificate needs to be installed, and the code itself never travels over the air.
    3. **A to B:** on A, **Share files → Send to a device** and pick phone B. It shows a transfer code. On B, **Accept** with that code, then **Save**. The file lands in *Received* only after every byte matches the sender's checksum.
    4. **B to A:** on B, **Choose a file to send**. B shows a code. On A, open **Share files**, find the file under **Transfers**, tap **Enter code** and type it. B sends by itself (A shows a progress bar); then tap **Save to Received** on A.
    - Both directions show MB/s and time left. **Cancel** stops and deletes the partial copy. If the connection drops, pair again and tap **Resume** to continue where it stopped.
    - Files A shares in **Library** also appear on B; private ones need **Unlock** with their code.
- **Share files**:
  - **Send to a device**: pick a recipient and a file. They type the transfer code (2 minutes).
  - **Library**: **Add temporary copy** shares a copy with paired browsers until the hub stops. With **Require a private code** on, each viewer needs a code.
  - **Show code** opens the current code; **New code** replaces it. A code lasts **15 seconds** and works **once**. While the sheet is open, a new code appears when the old one runs out (the old one keeps working for 3 more seconds).
  - **Done** just closes the sheet; the code keeps working until it expires. **Cancel code** is the only thing that kills it.
  - **Stop sharing** (with confirmation) removes the copy. **Save a copy** keeps it in *Received*.
- **Broadcast**: opens the broadcast studio.
- **Clipboard**: type or paste text or a link and **Send to devices**. It appears on the phone and in every paired browser (the browser hub has a Clipboard pane too), where anyone can **Copy** or **Open** it. Cleared when the hub stops. A text from another device is announced (beta91): a notice with **Copy** in PRISM, a notification outside it; in a browser it counts on **Receive** and shows there.
- **The ring next to Hub** in the top bar fills while files move between devices (a number when several); tap it to open Share. **Retry** sends a failed or stopped file again. A saved file says **Saved to Received · Open**.
- **Send with PRISM Hub**: in any app, Share → Send with PRISM Hub, pick who, Send. A text goes on the hub's clipboard.
- **Web pages in your theme**: a browser in light mode shows your Day theme, in dark mode your Night theme.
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

**Share your screen**
1. **Hub → Broadcast → Screen**. Give it a title if you like.
2. **Who can watch**: **With a code** (each viewer enters the 15-second viewer code from your phone) or **Everyone on Wi-Fi** (anyone on this network with the link can watch, no code; use it only on a network you trust).
3. Pick a **Quality**: 720p · smooth for most Wi-Fi, 1080p · sharp for text and slides, 720p · 60 fps for games and fast motion.
4. **Share sound** sends what apps play (not your microphone). Android asks for permission the first time. Apps that block capture stay silent, and some (banking, most streaming apps) show black.
5. **Share my screen** → confirm Android's prompt. Share the link; viewers open it in a recent Chrome, Edge, Safari or Firefox. If you shared sound, they tap **Tap for sound** once.
6. Use your phone as usual: viewers see it live and the picture turns with the phone. **Remove** cuts one viewer off; **Stop sharing** (here or in the notification) ends it for everyone.

**In the viewer's browser:** controls float over the picture and hide while it plays. Click to play or pause, double-click for full screen; on a phone, tap to show the controls and double-tap the sides to skip 10 s. **⚙** holds repeat, shuffle and the sleep timer. Press **?** for keyboard shortcuts (Space, J/L, ←/→, ↑/↓, 0–9, F, M, C, P, N, < >).

### Intro
The opening film always plays from the launcher and can't be skipped by tapping. It is still bypassed when Android animations are off, with TalkBack, and when PRISM opens from a share, a notification or the hub.

## Away from home: remote access

PRISM has no cloud service or relay of its own. To reach the hub when you're not on the same Wi-Fi, use Tailscale (or ZeroTier or WireGuard) through **Hub → Remote access**. It's off until you turn it on, and every device still needs the pairing code that only the phone shows.

**Tailscale (recommended for everyone)**
1. Install Tailscale on the phone and on the device you'll use (laptop, tablet, another phone), and sign in to both with the same account.
2. In PRISM, **Hub → Remote access → Listen on VPN networks**. The page shows the hub's Tailscale address, for example `http://100.101.102.103:7743`.
3. On the other device, open that address in a browser and pair with the code from the phone (Tailscale already encrypts the way, so there's no certificate step), or join from a second PRISM phone.

Only devices in your own Tailscale network can reach the hub; nothing is opened to the internet. ZeroTier and WireGuard work the same way. VPNs that only protect your traffic on the internet (1.1.1.1, Proton, Nord…) can't be used for this: other devices can't reach the phone through them, and Remote access says so when one is on. Downloads, the Cloud and the hub on Wi-Fi work with any VPN. (Before beta07 PRISM deliberately ignored VPN networks; now it's your choice, and still off by default.)

**Good to know**
- **Never open or forward a router port to the hub** (and don't let UPnP do it).
- Speed depends on the phone's upload speed. Fast transfer is for two phones side by side and isn't used remotely.
- **Without anything on the phone:** a device at home can route your Tailscale network into the home network (a Tailscale *subnet router*, a ZeroTier managed route, or a WireGuard server on the router). Then open the phone's ordinary home address; give the phone a fixed address (DHCP reservation) so it doesn't change.
- Until beta74 PRISM also had tunnels (your own public address, bore, and an SSH tunnel to your own server). They were removed in beta75 to keep one simple, private way; their code is kept in `removed_features/remote-tunnels/` in case they come back.

## Troubleshooting the hub

| What you see on the other device | Cause | Fix |
|---|---|---|
| "Didn't send any data" / empty page | Older builds: the address was opened with `http://` | Use the full `https://` address. Builds after beta01 redirect automatically |
| "Your connection is not private" | The browser tried `https://` (since beta82 the hub turns that away, so this only shows when **Hub → Browser setup → Let browsers use https://** is on) | Open the `http://` address, or install this phone's certificate on that device (Browser setup) |
| Typing the address without `http://` fails, but it opens in a private tab | The browser remembers an old `https://` address of the hub (hubs used https before beta71) and autocompletes to it | Remove that suggestion from the browser's history (long-press it in the address bar's list, or clear history for that address), or type `http://` once |
| "Took too long to respond" | The two devices can't reach each other: guest Wi-Fi or "AP/client isolation" on the router, or different networks | Use the same normal Wi-Fi, or **Nearby → Send/Receive**, or your phone's hotspot |
| Works on the host phone only | One of the above. The host phone always reaches itself | Check the three rows above in order |

## What to test

See [docs/TEST_REPORT.md](docs/TEST_REPORT.md): it lists everything proven by tests here and the checks that need your phone.

## Report a bug

```
Build:      2.0.0-beta05-optimized (207)   (Settings → bottom card)
Phone:      model, Android version
Where:      tab / page / button
Steps:      1. … 2. … 3. …
Expected:   …
Actual:     …  (exact message text; for codes, the "Last failed attempt" line)
Every time? yes / sometimes / once
Other side: browser + device, if a second device was involved
```

Never send codes, passwords, cloud passphrases or recovery keys in a report.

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
| **Fast transfer** | Beta: two phones send each other files over an encrypted direct connection, without a browser |
| **Broadcast** | Streaming your media files to viewers through a web player |
| **Watch party** | A broadcast mode where every viewer plays the same file at the same moment, controlled from the phone |
| **Liquid Glass** | PRISM's translucent, blurred, refracting material |
| **PrismFx** | Short light effects for toggles, starts, success and failure |
