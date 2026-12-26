# Qefto user guide

**English** · [বাংলা](GUIDE.bn.md)

Everything Qefto can do, in plain words. New here? Install it first: **[INSTALL.md](INSTALL.md)**.

- [Finding your way around](#finding-your-way-around)
- [Media: download and play](#media-download-and-play)
- [The player](#the-player)
- [Cloud: your Telegram as an encrypted cloud](#cloud-your-telegram-as-an-encrypted-cloud)
- [The Safe](#the-safe)
- [Files: your phone's storage](#files-your-phones-storage)
- [Photo albums](#photo-albums)
- [Hub: share and stream to nearby devices](#hub-share-and-stream-to-nearby-devices)
- [Broadcast and screen sharing](#broadcast-and-screen-sharing)
- [Away from home: remote access](#away-from-home-remote-access)
- [You: themes, app lock and more](#you-themes-app-lock-and-more)
- [Troubleshooting](#troubleshooting)
- [Report a bug or ask for a feature](#report-a-bug-or-ask-for-a-feature)
- [Build it yourself](#build-it-yourself)
- [Glossary](#glossary)

---

## Finding your way around

Qefto has four **sides**. The logo at the top left shows which side you're on: **hold the Qefto logo**, then slide to another side or tap it. (A quick tap only shows "Hold to switch".)

<p><img src="docs/screenshots/sides.webp" width="820" alt="Hold the logo, slide to a side: the menu with Media, Hub, Cloud and Files around the logo"></p>

| Side | Tabs |
|---|---|
| **Media** | Download · Queue · Library |
| **Hub** | Hub · Share · Broadcast |
| **Cloud** | Cloud · Search · Backup |
| **Files** | Browse · Search · Clean · Apps |

- **Swipe** left or right on a page to go to the next or previous tab, or drag along the tab bar.
- **Your photo** (or the profile button) at the top right opens **You**: your accounts, **Settings**, language, themes, app icon, style, app lock, tips, the troubleshooting log and Qefto's version.
- **You → Settings** has the settings of all four sides behind one switch, or a sideways swipe; it opens on the side you're on.
- **Selecting:** hold a file to select it, then tap more, or keep your finger down and slide to select a whole run.
- **The round mark** at the top shows what's running (files being sent, copies, downloads, uploads, backups). Tap it for **[Transfers](#transfers)**, or hold it for a small window with **Cancel** for each task. A red dot means something didn't go.
- **Tips** point out what's new the first time you see it. Turn them off, or see each side's first walk again, in **You → Tips**. **You → About Qefto → Tour** shows the welcome tour again.

## Media: download and play

### Download a video or song

<p><img src="docs/screenshots/media.webp" width="820" alt="1: paste a link. 2: pick the quality. 3: watch it download"></p>

1. Copy a link (YouTube, or [one of many other sites](https://github.com/yt-dlp/yt-dlp/blob/master/supportedsites.md)).
2. Go to **Media → Download**, paste the link and tap **Analyze**.
3. Pick **Video** or **Audio**, the quality, and subtitles if you want them.
4. Tap **Queue download**.

**Faster ways:** share a link from another app to **Qefto**, or copy a link and open Qefto; it offers to download it (turn this off in You → Settings → Media).

**More options**
- **Playlists and channels:** paste the link, tick the items you want (the first 300, 50 at a time; **Load the next 300** is at the end of a longer list). The bar at the bottom says how many are chosen: tap its words for the format and quality, then **Queue**. **×** clears the picks.
- **Subtitles only:** after Analyze, pick subtitle tracks and tap **Save subtitles only**.
- **Later or on Wi-Fi only:** choose *In 1 hour*, *Tonight, 1 AM*, *Tomorrow, 6 AM* or a time of your own, and/or **Wi-Fi only**. Qefto wakes up by itself at that time, even if it's closed.
- **Song covers:** MP3, M4A, Opus and FLAC files get the video's picture as their cover.
- **Save folder, cookies, presets:** You → Settings → Media. Cookies are only needed for sites that ask you to sign in; they stay on your phone.

### Queue

**Active** (waiting, scheduled and downloading), **Done** and **Failed**. A failed or cancelled download can be **retried**. While something downloads, its notification shows the progress with **Cancel**.

### Library

Everything Qefto downloaded, by kind, with search. **Continue watching** at the top shows videos you didn't finish. **Group series** puts a show's episodes together. Hold items to share or delete them.

## The player

The same player opens videos and songs from Media, Files, Cloud and broadcasts.

- **Tap** to show or hide the controls. **Double-tap** the left or right side to skip 10 seconds (keep tapping for more), the middle to pause.
- **Swipe up or down** at the left edge for brightness, at the right edge for volume. **Swipe sideways** to move through the video.
- **Previous** and **Next** sit beside play.
- **Full screen:** the button, or turn the phone sideways.
- **Close:** Back, or the × at the top left, closes a video and stops it. Songs carry on in the song bar at the bottom.
- **Play as audio** (⋯ → Audio only) carries on with a video's sound like a song, with its picture off, so it uses less battery. **Play as video** brings the picture back. **Always play videos as audio**, in the same place, starts every video that way.
- **Picture-in-picture** when you go to the home screen, and **background audio** with lock-screen controls.
- **Resume:** videos (and long audio) start where you stopped, with a **Start over** button for a few seconds.
- **Subtitles** turn on in your phone's language when the video has it. The subtitles button picks another track, turns them off, or loads a subtitle file.
- **⋯** has speed, a sleep timer, repeat, shuffle and the file's details.
- **Up next:** the next video in a folder or series starts after 5 seconds (**Cancel** or **Play now**).

To clear what the player remembers: **You → Settings → Files → Forget what you watched**.

## Cloud: your Telegram as an encrypted cloud

Qefto can use **your own Telegram account** as cloud storage. Files go into a private channel called **Qefto Cloud** in your account. There's no Qefto server in between. (Qefto isn't made by or affiliated with Telegram.)

### Set it up (once)

<p><img src="docs/screenshots/cloud.webp" width="820" alt="1: connect Telegram. 2: see your files. 3: turn on backup"></p>

1. **Cloud → Connect Telegram**, read what Qefto will and won't do, and agree.
2. Sign in with your **phone number** and the **code** Telegram sends to your Telegram app, or tap **Sign in with a QR code instead** and scan it from Telegram on another device (Settings → Devices → Link Desktop Device). Enter your Telegram password if you use two-step verification; **Forgot password?** resets it with a code sent to your recovery email.
3. Choose a **passphrase**. This encrypts your files; it never leaves your phone.
4. Qefto shows a **recovery key once. Save it somewhere safe, away from the phone** (a password manager, or on paper). If you forget the passphrase, the recovery key is the only other way in.

> ⚠️ Without your passphrase or recovery key, **nobody** can open your encrypted files, not even you or the developer.

### Use it

- **Upload** files or whole folders, make **New folder**, open a folder by tapping it.
- Folders are **encrypted** by default. You can make a folder *unencrypted* after reading the warning (Telegram can then see those files); this can't be changed later.
- Hold a file for **Save** (to the phone), **Move**, **Share**, **Delete** and **More** (rename, details, move to the Safe, copy to another account, albums, star).
- **Search** finds files by name, in this account or all of them.
- **Backup** has a card for each upload, download and folder backup; tap one for its files. **Stop**, **Retry** and **Clear** are there too. Transfers keep going in the background. Files over 2 GB are split for the upload and joined again when you open them.
- **Clear copies after I leave** (You → Settings → Cloud → This phone) removes the copies of cloud files you opened, 10 minutes after you leave Qefto. It's off by default; files you saved stay.
- **Another phone:** sign in to the same Telegram account in Qefto and unlock with your passphrase to see the same cloud.

### Folder backup

**You → Settings → Cloud → Folder backup** uploads new files from the folders you pick (Camera, Screenshots, WhatsApp media…), with their sub-folders, encrypted. It checks when files change and every few hours, and never uploads the same file twice. With several accounts, you choose which account each folder goes to.

**Free up space** (You → Settings → Cloud) finds the files on your phone, of any kind, that have an exact copy in your cloud, and lists them with the largest first. Untick what should stay, then tap **Delete**: the ticked files go from your phone and stay in your cloud. **Bring back** downloads them again.

### More than one account

**You → Settings → Cloud → Add account** signs in to another Telegram account (up to 5). Each has its own cloud, passphrase and Safe. Tap the small account photo in a page's title, or swipe on your profile photo, to switch. You can **Move** or **Copy** files between accounts from a selection.

### Keep Qefto connected

Some phones pause apps in the background to save battery, which stops uploads. **You → Settings → Cloud → Keep Qefto connected** has **Allow**, which asks Android to let Qefto run, plus your phone maker's own switches. Where your phone tells Qefto whether one is on (Xiaomi, Redmi and POCO), the step says so.

### Signing out and starting over

- **You → Settings → Cloud → Sign out** removes the session and keys from this phone. Your files stay in Telegram.
- **Forgot your passphrase?** On the unlock page, **Use my recovery key**.
- **Lost both?** **Forgot it? → Start over…** makes a new, empty cloud. You choose whether the old "Qefto Cloud" channel is deleted or kept as "Qefto Cloud (old)". Encrypted files in the old one can't be opened by anyone.

### Your own Telegram app ID (only if asked)

The official Qefto release has its own Telegram app ID built in, so you can skip this. A copy of Qefto built without one asks for yours: open **my.telegram.org**, sign in, tap **API development tools**, create an app (title *Qefto*, short name *qefto*, platform *Android*) and copy **api_id** and **api_hash** into Qefto. It's kept encrypted on the phone.

## The Safe

A second lock inside the Cloud, for your most private files, with **its own PIN or password and recovery key**. The cloud's passphrase doesn't open it.

- Switch to it at the top of the Cloud. Unlock with your PIN/password, or your **fingerprint** after you turn that on in Safe settings.
- **Unlock with the phone's screen lock**, also in Safe settings, lets your phone's own PIN, pattern or password open the Safe. It's off at first, because anyone who knows it can then open the Safe.
- If only the fingerprint is on and a new one is added to your phone, the Safe asks for its PIN or password once.
- **Add here** picks files from your phone. Choose **Move** (the originals leave the phone once they're safely stored) or **Copy**.
- **Moving between the cloud and the Safe:** hold files → **More → Move to the Safe** (in the Safe, **Move to the cloud**). Each file is downloaded and uploaded again with the other key; the original goes only once the new copy is stored.
- Photos open inside Qefto, videos and songs in Qefto's player. Other files open in another app only after a warning, because that app gets an unencrypted copy.
- The Safe **locks** when you leave the Cloud, two minutes after you leave Qefto, or with **Lock now**. Screenshots are blocked while it's open.

## Files: your phone's storage

<p><img src="docs/screenshots/files.webp" width="820" alt="Browse by kind, photos sorted into albums, and a list of files that free up space"></p>

Qefto needs **All files access** for this side; it asks the first time.

- **Browse:** files by kind (Images, Videos, Audio, Documents, Archives, APKs), your places and folders, and how full your storage is. Hold files to **Copy**, **Move**, **ZIP**, share, upload to your Cloud or delete them. Big jobs show their progress in a notification with **Cancel**.
- **Search:** find files by name anywhere on the phone.
- **Clean:** **Large files** and **Duplicates** (files with exactly the same content). The oldest copy is kept; nothing is deleted until you tap **Delete** and confirm.
- **Apps:** back up the install file of any app to `Download/Qefto/Apps` or your Cloud. Tap an `.apk`, `.apks` or `.xapk` file to install it; Android asks you to confirm.
- **You → Settings → Files:** show hidden files, cleaning options, and **Forget what you watched**.

## Photo albums

Qefto can sort your photos into albums **on your phone** (nothing is sent anywhere): Selfies & portraits, People, Pets & animals, Food & drinks, Nature & travel, City & places, Home & things, Screenshots, Documents & cards.

1. Open **Files → Images** (your phone) or **Cloud → Photos** (your cloud), and tap **Albums** next to the title.
2. Tap **Sort photos**. You can watch the count, **Stop**, and carry on later.
3. New photos are sorted as they arrive.

- To move a photo: hold it → **More → Move to album**.
- The pencil renames, hides or adds albums. Your own album can be filled from folders you choose.
- **Forget albums** (You → Settings → Files or Cloud) turns it off and deletes what was sorted; your photos stay. The Safe is never sorted.

## Hub: share and stream to nearby devices

The hub turns your phone into a small private server for the devices around you: laptops, tablets, other phones. It works over **Wi-Fi or your phone's hotspot**, without the internet.

### Connect a browser (laptop, tablet, PC)

<p><img src="docs/screenshots/hub.webp" width="820" alt="1: start the hub. 2: type the pairing code in the browser. 3: share files"></p>

1. **Hub → Start**.
2. On the other device, open the link the phone shows in a browser on the **same Wi-Fi or hotspot**: the hub's name, `http://qefto.local:31125`. If the name doesn't open there, tap the link on the phone: under it are the addresses with numbers (like `http://192.168.1.20:31125`), which work on every network. Each has a QR code and Copy.
3. Type the **pairing code** from the phone, or scan the code's QR. The device stays paired for 4 hours.

Browsers on your network use plain `http://`, and the page says so. **Hub → Browser setup** has two switches for that:

- **Let browsers use https://** is for browsers that trust the phone's certificate. The steps for each kind of device are there.
- **Encrypted browsers only** is for a network you don't trust: browsers then get only `https://`. Those connected over `http://` are disconnected, and come back with a new pairing code.

**You see who joins:** Qefto shows the device's name and whether it's encrypted, with **Remove** beside it. When Qefto isn't open, it's a notification.

### Connect another phone with Qefto

On the second phone: **Hub → Join a hub**, then scan the first phone's pairing QR code, or type `qefto.local` (or its address) and its pairing code. The code proves both phones to each other without being sent, so a typed name is as safe as the QR code. Both phones need Qefto 2.1.0 or newer; a phone that still has PRISM can't join. Qefto phones always connect encrypted.

### Share

- **Send:** pick files, folders or apps and the devices to send them to. Search and sort work in every list.
- **Receive:** what's sent to you. Nothing arrives until you tap **Accept**. To take only some of it, tap the card first and untick the rest. Files are saved in *Received*.
- **Clipboard:** send a text or link to every paired device or only the ones you pick in **Send to**. They can **Copy** or **Open** it. It's on a phone that joined a hub too.
- **In a browser:** choose or drop as many files as you like on the page's **Send** form, folders too. **Save all** saves everything in a send you received.
- **From any app:** Share → **Send with Qefto Hub**.

### Transfers

Everything on its way, on one page: what you send and receive, backups, downloads, and files being moved or copied. To open it, tap the mark at the top that shows how far it all is.

- **One card for each send.** Its bar has a piece for each file. One that didn't go is short and red, with the reason below.
- **Tap a card for its files:** **Didn't go**, **Now**, **Next** and **Done**. **×** takes a file out before it goes, and **Retry** sends only what didn't go.
- The switch, or a sideways swipe, shows only **Sending**, **Receiving** or **Backup**.
- If the Wi-Fi drops for a moment, the send waits and goes on by itself.

## Broadcast and screen sharing

Every device on a hub can go live: the phone that runs it, a phone that joined it, and a browser. Only devices **paired with the hub** can watch; there are no public links.

### Stream your files

1. **Hub → Broadcast → Go live → Files**, give it a title, and a password if you want one, then pick **Videos** or a **Folder**. For subtitles, choose a folder that has an `.srt` file with the same name as the video.
2. Viewers open **Broadcast** on the hub's page (browser) or **Broadcast → Watch** in Qefto (phone). Everyone who is live is listed there. Yours opens with its list of videos and a full player.
3. **Videos** on your Broadcast page opens the list of what's on. Search and sort it, add more with **+**, or tick some and tap **Remove**: the others keep playing.
4. **Watch party:** choose a file and tap **Start watch party**. Your phone becomes the remote, and every viewer's player follows yours.
5. **Remove** beside a viewer takes them out; **Stop** ends it for everyone. It keeps going if you lock your phone.

**The password:** Qefto phones check it without sending it, not even to the hub. A browser has to send it, so on an `http://` page others on the Wi-Fi could read it. After five wrong tries a device waits a minute. To see it again, tap **Password** on your Broadcast page.

To go live from a phone that joined a hub, the hub's phone needs Qefto 2.2.0 or newer too.

### Share your screen live

1. **Hub → Broadcast → Go live → Screen**.
2. Pick a **quality**: 720p smooth (most Wi-Fi), 1080p sharp (text and slides) or 720p 60 fps (games).
3. **Share sound** sends what apps play, never your microphone.
4. Tap **Share my screen** and confirm Android's prompt. Viewers watch in Qefto, or in a recent Chrome, Edge, Safari or Firefox at the hub's `https://` address (**Hub → Browser setup**).

Some apps (banking, most streaming apps) show black, because they block screen capture.

### Go live from a browser

1. On the hub's page open **Broadcast**. Under **Go live from this browser** give it a title, and a password if you want one.
2. Tap **Videos → Choose videos**. They stay on that device, and go through the hub's phone to whoever watches. **Keep the page open:** closing it ends the broadcast.
3. To share a computer's screen, tap **This screen → Share this screen**. It works in Chrome, Edge and Brave, and only at the hub's `https://` address (**Hub → Browser setup**).

## Away from home: remote access

Qefto has no relay server of its own. To reach your hub when you're not on the same Wi-Fi, use **Tailscale** (free), or ZeroTier or WireGuard:

1. Install Tailscale on the phone and the other device, and sign in to both with the same account.
2. In Qefto: **Hub → Remote access → Listen on VPN networks**. It shows the hub's Tailscale address.
3. Open that address on the other device and pair with the code from the phone.

Only devices in your own Tailscale network can reach the hub. **Never open or forward a router port to the hub.** Privacy VPNs (1.1.1.1, Proton, Nord…) can't be used for this.

## You: themes, app lock and more

Tap your photo (top right).

<p><img src="docs/screenshots/themes.webp" width="820" alt="Twelve themes for day and night: the same Cloud page in several of them"></p>

- **Language:** English or বাংলা. The whole app changes at once, and so do the pages a browser opens on your hub.
- **Themes:** six for the day and six for the night, each with its own colours and titles. Choose one of each and Qefto switches with day and night, or stay on one.
- **App icon:** pick any theme's icon, or let it change with day and night. (Some launchers need Qefto added to the home screen again afterwards.)
- **Style:** motion, the tab bar, vibration, and **Effects**: *Auto* lowers the glass effects when the phone is slow, hot or low on battery; *Basic* turns off live blur.
- **App lock:** asks for your fingerprint, face or screen lock when Qefto opens, right away or after 1–10 minutes away.
- **Troubleshooting log:** turn it on or off, clear it, or **Share log** to attach to a bug report.
- **Last error report:** appears after a crash. **Copy report** to paste it into a bug report.
- **About Qefto:** the version you have, the welcome tour and the privacy policy.
- **About:** who makes Qefto, its source code and how to get in touch.

<p><img src="docs/screenshots/private.webp" width="820" alt="The Safe's PIN pad, the app lock and the privacy page"></p>

## Troubleshooting

<p><img src="docs/screenshots/help.webp" width="820" alt="Everything in You, a tip on the Files page, and the troubleshooting log with its Share button"></p>

### Downloads

| Problem | Try this |
|---|---|
| "Couldn't analyze" or a site stops working | Sites change often. Update Qefto when a new release comes out. For sites that need sign-in, import cookies in You → Settings → Media |
| Downloads stop in the background | **You → Settings → Cloud → Keep Qefto connected** → **Allow**, and your phone maker's battery switches |

### Cloud

| Problem | Try this |
|---|---|
| Uploads pause when the screen is off | **You → Settings → Cloud → Keep Qefto connected** |
| "Signed out" on your profile photo | The session was ended in Telegram (Settings → Devices). Sign in again; your files are still there |
| Forgot the passphrase | **Use my recovery key** on the unlock page |

### Hub

| What the other device shows | Why | Fix |
|---|---|---|
| "Your connection is not private" | The browser tried `https://` | Type the `http://` address the phone shows, or set up **Hub → Browser setup** |
| Typing the address without `http://` fails | The browser remembers an older `https://` address | Type `http://` once, or remove the old suggestion from the browser's history |
| "The hub now takes only encrypted browsers" | **Encrypted browsers only** is on in **Hub → Browser setup** | Open the `https://` address the page gives and pair again |
| "Took too long to respond" | The devices can't reach each other: guest Wi-Fi, "AP/client isolation" on the router, or different networks | Use the same normal Wi-Fi, or your phone's hotspot |
| Works on the hub phone only | One of the above | Check the rows above in order |

## Report a bug or ask for a feature

- **Bug:** open a **[bug report](https://github.com/nostafobic-dev/QEFTO/issues/new/choose)**. Attach the file from **You → Troubleshooting log → Share log**, and after a crash paste **You → Last error report → Copy report**. These stay on your phone until you share them; see the [privacy policy](PRIVACY.md#crash-reports-and-the-troubleshooting-log).
- **Idea:** open a **[feature request](https://github.com/nostafobic-dev/QEFTO/issues/new/choose)** and say what you want to achieve.
- **Security problem:** report it privately, as [SECURITY.md](SECURITY.md) explains.

**Never post** codes, passwords, passphrases, recovery keys or cookies anywhere.

## Build it yourself

You need **JDK 21**, the **Android SDK** (platform 36, build-tools 36.0.0) and **Python 3** (it prepares FFmpeg and yt-dlp's Python).

```sh
./gradlew :app:assembleDebug        # debug APKs (app/build/outputs/apk/debug/), package dev.nostafobic.qefto.debug
./gradlew :app:assembleOptimized    # fast test APKs, same package and public test key as debug
./gradlew :app:testDebugUnitTest    # every test; screen previews land in app/build/screenshots/
./gradlew :app:lintDebug            # fails if code needs a newer Android than 11 without a check
```

Debug and optimized builds use the **public test key** `app/debug.keystore`. Never sign anything you publish with it.

### Release build

`./gradlew :app:assembleRelease` builds `app/build/outputs/apk/release/app-<cpu>-release.apk` with the package `dev.nostafobic.qefto`. Two things come from outside git, either from `local.properties` (which git ignores) or from environment variables:

| What | `local.properties` | Environment variable |
|---|---|---|
| Release keystore | `qefto.releaseStoreFile=/path/to/release.jks` | `QEFTO_RELEASE_STORE_FILE`, or the file as base64 in `QEFTO_RELEASE_KEYSTORE_BASE64` |
| Keystore password | `qefto.releaseStorePassword` | `QEFTO_RELEASE_STORE_PASSWORD` |
| Key alias | `qefto.releaseKeyAlias` | `QEFTO_RELEASE_KEY_ALIAS` |
| Key password (if different) | `qefto.releaseKeyPassword` | `QEFTO_RELEASE_KEY_PASSWORD` |
| Telegram app ID (optional) | `qefto.telegramApiId`, `qefto.telegramApiHash` | `QEFTO_TELEGRAM_API_ID`, `QEFTO_TELEGRAM_API_HASH` |

Without the key, the release APKs come out **unsigned**; without a Telegram app ID, the app asks each user for their own. The build prints a `QEFTO:` warning for each. **Never commit a keystore, password or API hash.**

GitHub Actions can build test APKs and run the tests on demand: Actions → **Android build** → Run workflow.

## Glossary

| Word | Meaning |
|---|---|
| **Side** | One of Qefto's four parts: Media, Hub, Cloud, Files |
| **Hub** | Your phone's private server for paired browsers and Qefto phones nearby |
| **Pairing code** | A short code from your phone that lets a device use your hub for 4 hours |
| **Qefto Cloud** | The private channel in your Telegram where Qefto keeps your cloud files |
| **Passphrase / recovery key** | What encrypts your cloud. Keep the recovery key safe; it's the only way back in if you forget the passphrase |
| **Safe** | A second, separately locked area inside your cloud |
| **Transfers** | The page with everything being sent, received, backed up and downloaded |
| **Broadcast** | Streaming your files or screen to paired devices |
| **Watch party** | A broadcast where every viewer plays the same thing at the same moment |
| **APK** | Android's app file, which you install Qefto from |
