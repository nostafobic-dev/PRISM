# Qefto privacy policy

**English** · [বাংলা](PRIVACY.bn.md)

Version 2026-12-18.3 · applies to Qefto 2.1.0 and later

Qefto is a free, open-source Android app by nostafobic-dev. It was called PRISM up to 2.0.0; nothing about your data changed with the name. This policy says, in plain words, what Qefto does with your data. It is not legal advice; if you publish or distribute Qefto yourself, have it reviewed for your country.

## The short version

- Qefto has **no servers, no Qefto accounts, no analytics and no ads**. The Qefto authors never receive your data, unless you send it to them yourself (for example, a log with a bug report).
- **Crash reports and the troubleshooting log stay on your phone.** If something goes wrong, Qefto writes down what happened, on the phone. Nothing is ever sent automatically: a report or log only leaves the phone if you share it yourself, with whoever you choose.
- Qefto only connects to the internet for the features you use: to download from a link, or to use your own Telegram (Cloud), including backups you turned on.
- Everything Qefto keeps stays on your phone, in Qefto's private storage or in the folders you choose.
- **Cloud** stores your files in **your own Telegram account** (or accounts: up to 5). Encrypted folders and the Safe are encrypted on the phone first, so Telegram can't read them.
- **Photo albums** are recognised on your phone, by an image model built into Qefto. No photo is sent anywhere to be recognised.
- You can delete everything: sign out of Telegram in Qefto, clear Qefto's storage, or uninstall it.

## What Qefto connects to, and when

- **Download.** When you analyze or download a link, Qefto contacts that website and the servers it uses for the video, audio, thumbnail and subtitles: through yt-dlp, or for YouTube videos through its built-in reader (NewPipe Extractor), which talks only to YouTube, without cookies or an account. Those sites see your IP address and the request, as they would in a browser. If you import cookies, they are kept only on your phone and sent only to the sites they belong to.
- **Cloud (Telegram).** Only after you tap **Connect Telegram** and agree, Qefto signs in to your Telegram account with Telegram's official library (TDLib) and talks to Telegram's servers. It signs in with Qefto's own Telegram app ID, which only tells Telegram that the sign-in comes from Qefto; it gives the Qefto authors no access to your account or your files. (A copy of Qefto built without that ID asks for your own, from my.telegram.org.) Once connected, Qefto reconnects each time it opens, to check that the session is still there and show any problem on your account photo. See "Cloud and the Safe" below.
- **Local hub.** The hub runs on your phone and is reached by devices on the same Wi-Fi or hotspot. Only devices paired with its code can use it. It doesn't contact the internet. While it runs, it answers devices on the same network that ask for its name, **qefto.local**, with this phone's address on that network (multicast DNS, the way printers and speakers are found); the answer holds only the name and the address. **Browsers on Wi-Fi, the hotspot or a VPN connect without encryption** (plain http://, since beta71), so they open the hub without a certificate warning; others on the same network could see what such a browser sends and receives, and the page says so. A browser's session then only works from the device address that paired. Qefto phones always connect encrypted (HTTPS, checked against the hub's own certificate); they say a short, fixed "QEFTO" hello first (the hub also takes the old "PRISM" one, so a phone still on PRISM is told to install Qefto) so the hub knows to encrypt. Browsers can use HTTPS too only if you turn on Hub › Browser setup › Let browsers use https:// and they trust that certificate; otherwise the hub turns their HTTPS attempt away and they use http://.
- **Joining another phone's hub** (Hub › Connect). Qefto connects only to the hub whose QR code you scan or whose name or address you type. A name (qefto.local) is looked up by asking the devices on your network. It pairs under this phone's name by proving it knows the hub's code without sending it, and the hub proves it knows it too (since 2.1.0), so Qefto accepts that phone's certificate only once the hub has proved the code (and, from a QR code, only if it's the certificate the code names). While you're connected (up to 4 hours, or until you disconnect or the hub's phone removes you), Qefto asks the hub about once a second for files offered to you and for its broadcast, and only talks to that hub.
- **Remote access** (off unless you turn it on): with **VPN networks** on, the hub also listens on this phone's address in your own Tailscale, ZeroTier or WireGuard network, so only devices in that network can reach it; that service is your own choice and its policy applies, and it encrypts the way between your devices. Qefto itself doesn't connect anywhere for this. (Until beta74 Qefto also had tunnels: your own public address, bore and an SSH tunnel. They were removed in beta75, and the settings and SSH key they kept on this phone are deleted.)
- **Links Qefto opens for you** (my.telegram.org, tailscale.com) open in your browser.

Qefto sends nothing anywhere else.

## What stays on your phone

- Your settings, download queue and history, and the files you download, in the folder you choose.
- Imported cookies (only if you import them), in Qefto's private storage. You can remove them in Settings.
- The hub's certificate authority and keys (in Android's Keystore), pairing sessions (in memory, up to 4 hours) and shared files.
- For Cloud: your Telegram session, the cloud's and the Safe's keys, the encrypted folder list, and temporary copies of files you open or upload. These are encrypted with a key held by Android's Keystore and live in Qefto's private storage. Qefto keeps no copy of your Telegram chats.
- **Remembered keys.** After you unlock the cloud, and the Safe, once on a phone, Qefto keeps their keys on that phone (sealed by Android's Keystore) so you don't type the passphrase again. The Safe still asks for your fingerprint, face or screen lock each time it opens. Uninstalling Qefto, clearing its data, signing out or "Forget the key on this phone" removes them; another phone asks for the passphrase or recovery key once.
- **Your Telegram name, @username and profile photo**, to show on the profile button. Kept in Qefto's private storage (name and username encrypted) and removed when you sign out. If the session is ended from another device, they are removed from storage too; the profile button keeps showing them, marked "Signed out", only until you sign in again or Qefto closes.
- **Last error report** (the crash report). See "Crash reports and the troubleshooting log" below.
- **Photo albums** (only after you tap Sort photos): which album each photo was sorted into and the folder it was in, your album names, the folders you chose to fill your own albums, and the photos you moved. In Qefto's private storage; the cloud's are encrypted with a key held by Android's Keystore.
- **What the player remembers** (beta89): for videos a minute or longer and audio 20 minutes or longer that you play in Qefto's player, the file's name, its length, where you stopped, and the speed and audio track you picked for it; also your speed, repeat and shuffle, the audio language you picked last, and the tab Qefto was last on. It's how a file resumes where you stopped and how Continue watching works. In Qefto's private storage; files from the Safe are never remembered. You → Settings → Files → **Forget what you watched** clears it (it was under You → Settings → Media until beta90).
- Android app backups are turned off for Qefto, so none of this goes into a phone or Google backup.

## Crash reports and the troubleshooting log

Qefto keeps a record of problems **on your phone**, so you can report a bug if you want to. It has no crash-reporting service (no Firebase Crashlytics, Sentry or anything like them). **Nothing is ever sent automatically**, to the Qefto authors or anyone else.

- **Crash report (You → Last error report).** If Qefto closes unexpectedly, or a background job fails in a way it shouldn't, Qefto saves that error's technical details (which can include a file name), Qefto's version, the Android version and the phone model in its private storage. Only the latest error is kept, even when the troubleshooting log is off. **Copy report** copies it so you can paste it into a bug report yourself; **Clear** deletes it.
- **Troubleshooting log (You → Troubleshooting log).** On by default; you can turn it off, clear it or share it there. It holds which screens and steps Qefto goes through, Telegram's connection state, transfers with their sizes and counts, the names of Telegram requests that failed with Telegram's answer, crashes and every error with its technical details. It also keeps warnings from Telegram's library, and the phone's state when Qefto opens: whether it's online and on what kind of network (Wi-Fi, mobile data…), free storage and memory, how much memory Qefto uses, why Android last closed it, whether the battery or data saver is on, the Android version and the phone model. It stays in Qefto's private storage (a few megabytes at most, older lines dropped).
- **What they never hold:** codes, passwords, passphrases, PINs, keys, cookies, phone numbers or message text. Qefto's own lines don't name files or folders; a crash's details, a warning from Telegram's library or a download error can include a file name or a web address.
- **Sharing is always your choice.** The log leaves the phone only when you tap **Share log**, and the crash report only when you copy it and paste it somewhere yourself. Share log opens Android's share sheet, where you pick the app and the person (for example, an email to the developer or a GitHub issue). The shared file is plain text you can read first; it also includes how smoothly screens drew and Android's own log of Qefto's process. Once you send it, the app you sent it with and the person who gets it have that copy, and their own privacy rules apply to it.

## Cloud and the Safe

- **Sign-in.** Qefto signs in to your Telegram account like any Telegram app. It appears in Telegram → Settings → Devices, and you can end it there or in Qefto at any time. If it's ended there (or by Telegram), Qefto notices the next time it connects, forgets the cloud's and the Safe's keys on this phone as Sign out does, and asks you to log in again. Your phone number and sign-in codes go only to Telegram. To preselect your country on the sign-in screen, Qefto reads the country of your SIM card (or your network or language setting); that stays on the phone.
- **What Qefto touches.** Qefto creates one private channel called "Qefto Cloud" in your account and reads and writes messages only there. If your account already has the "PRISM Cloud" or "Qefto Cloud" channel the app made under its old names, Qefto uses that one instead, and once it has opened it, renames it "Qefto Cloud" and changes the app's name in its description (a name or description you gave it yourself stays). If that channel has no photo, Qefto gives it Qefto's logo once; it never replaces a photo you chose, and one you remove stays removed. To find that channel again on another phone, it looks through your chat list for a channel with either name and checks its description; it doesn't open messages in your other chats and doesn't read your contacts. It reads your name (to show who is signed in) and whether you have Telegram Premium (which allows bigger files).
- **Encrypted folders and the Safe.** Files, file names and folder names are encrypted on your phone (AES-256-GCM, with keys made from your passphrase using Argon2id). Telegram, anyone who gets into your Telegram account, and the Qefto authors can't read them. Without your passphrase or recovery key, nobody can open them, including you. If you lose both, you can only start over with a new, empty cloud (see below). Telegram can still see how many files there are, their sizes and when they were uploaded, and anyone with access to your account can delete them.
- **Unencrypted folders** (only if you choose this for a folder) are stored as they are, so Telegram and anyone with access to your account can see their contents. Folder names stay encrypted.
- **Safe PIN or password.** You open the Safe with a 6-digit PIN or a password; either is turned into a key on the phone with Argon2id, like the passphrase. A PIN is quicker but much easier to guess than a password for someone who gets into your Telegram account, because the Safe's locked keys are stored there.
- **Qefto's own keypad and keyboard.** The Safe's PIN, password and recovery key are typed on Qefto's own number pad and keyboard, so no keyboard app sees them. If you switch to your phone's keyboard, Qefto checks which keyboard app is in use, only to warn you when it's from another company; that check stays on the phone.
- **When the Safe locks** (when you leave the Cloud tab, 2 minutes after Qefto goes to the background, or with Lock now), its screen closes at once and nothing in it can be opened until you unlock it again. Uploads and moves into or out of the Safe that are already running finish first, using the Safe's key in Qefto's memory until they're done; then the key is wiped from memory. Stop all in Backup stops them at once.
- **Sharp previews of cloud photos** (beta91). New photos' previews are stored with them in your cloud at up to 720 px (before beta91, 320 px), encrypted like the photos. When you open an older photo full screen, Qefto makes a sharp preview from it and keeps it on this phone, in Qefto's private storage, sealed with a key in Android's Keystore (never the Safe's photos); the newest 800 are kept, and signing out deletes them all.
- **Moving between the cloud and the Safe.** Telegram can't change how a file is encrypted where it is, so a move downloads each file into Qefto's private storage on the phone, uploads it again encrypted with the other key, deletes the temporary copy, and deletes the original only once the new copy is stored.
- **Fingerprint unlock** for the Safe uses Android's biometric system: only a strong fingerprint (or face) opens it, and the phone's screen lock (its PIN, pattern or password) only if you turn that on in the Safe's settings, where it's off at first; otherwise the Safe's own PIN or password. Deleting a Safe whose code is lost asks for your screen lock. Qefto never sees your fingerprint, face or screen-lock PIN; Android only tells Qefto that it matched.
- **More than one account** (up to 5, You → Settings → Cloud → Add account). Each account has its own sign-in, its own "Qefto Cloud" channel, keys, Safe and files on this phone, kept apart from the others'. Files go from one account to another only when you choose Move or Copy to that account, or pick that account for a folder backup or a share. An account you aren't using closes its connection to Telegram after 5 minutes of nothing to do, and its Safe locks. Signing out of one account removes only that account's session and keys from the phone.
- **Telegram's own terms and privacy policy** apply to everything stored in your Telegram account. Qefto isn't made by or affiliated with Telegram.

## App lock

Off unless you turn it on (You → App lock). Qefto then asks for your fingerprint, face or screen lock each time it opens (or comes back after the time you choose: right away, or after 1, 2, 5 or 10 minutes away), and shows only a cover until you unlock. The recent-apps view shows the cover instead of Qefto's screen. Android does the check; Qefto only learns that it matched.

## Folder backup

Off unless you pick folders (You → Settings → Cloud → Folder backup). Qefto then reads the files in those folders, with their subfolders, and uploads new ones to your Cloud as they are (to the Telegram account you pick for each folder), each folder at the top of your Cloud under its own name, encrypted. (Before beta43 they went under a "Folder backups" folder; Qefto moves those to the top once, without replacing anything.) It needs Android's "All files access" for this. It checks when files change and every few hours, and uploads each file once. (It replaced the camera-roll backup in beta25; a camera-roll backup that was on became a backup of the Camera folder.)

## Files and app backup

- **Files** shows, sorts, searches and cleans the files on your phone. It reads file names, sizes and dates from Android's file index and your folders, and compares files' contents on the phone to find duplicates. Starred files are a list of paths in Qefto's private storage. Nothing is sent anywhere unless you upload a file to your Cloud or share it.
- **Folder backup** (only for folders you pick) uploads their files to your Cloud, as described above.
- **App backup** sees the list of apps that appear in your launcher, to copy the install files of the apps you pick into Downloads / Qefto / Apps or your Cloud. The list stays on the phone.

## Photo albums

Off until you tap **Sort photos** (on the Files home for the phone, on the Cloud home for your cloud). Only photos are sorted, not videos.

- **On the phone, nothing sent.** Qefto looks at a small picture of each photo (Android's thumbnail, or for the cloud the preview already stored with the file) with an image model that is part of the app (Google's EfficientNet-Lite0, run by LiteRT, formerly TensorFlow Lite) and with Android's own face finder. Neither connects to the internet, and Qefto doesn't send your photos, their contents or the results anywhere. For the cloud, the previews are downloaded from your own Telegram, as when you browse it.
- **What it works out.** Which album each picture goes in (selfies and portraits, people, pets and animals, food and drinks, nature and travel, city and places, home and things, screenshots, documents and cards), from what the model sees, whether there are faces (not who they are: Qefto doesn't recognise or compare faces), file and folder names for screenshots, and the folders you chose for your own albums. It doesn't read the text on documents or cards: it only sees that the picture looks like a page or a card.
- **Where it's kept.** On this phone only: the phone's albums in Qefto's private storage, the cloud's encrypted with a key held by Android's Keystore. They aren't uploaded to your cloud, so another phone sorts its own. The Safe is never sorted.
- **New photos, even while Qefto is closed.** Once albums are on for the phone, Qefto asks Android to wake it briefly when new photos appear (not while the battery is low), to sort them the same way, on the phone. Nothing is sent. Forget albums stops it.
- **Duplicates** (Files → Clean, and Cloud → Duplicates) find files with exactly the same content: on the phone by comparing the files themselves, in the cloud by the checksums already stored with your files. Nothing is deleted unless you tap Delete and confirm.
- **Turning it off.** You → Settings → Files or Cloud → **Forget albums** turns albums off and deletes what was sorted, your moves included; your photos stay. Signing out of the cloud forgets the cloud's albums.

## Installing apps

Qefto can install an app file (.apk, .apks or .xapk) that you tap in Files or in your Cloud, for example an app you backed up. It uses Android's installer, and Android asks you to confirm every install. Qefto never installs anything on its own.

## Screen sharing and broadcasts

- **Screen sharing** shows your screen live to the devices paired with your hub, on your network (or through remote access if you turned it on). Android asks you each time. **Share sound** captures sound that other apps play (never the microphone); this is why Qefto asks for the "record audio" permission.
- **Sharing in a hub:** the devices paired with one hub (Qefto phones and browsers) can send each other files. Each file goes through the hub's phone: the device sending it uploads it there, and that copy is kept only until the recipient takes it, then deleted (files the hub's own phone sends are read where they are, never copied). The hub's phone therefore sees each device's name and the names and sizes of the files offered through it. Nothing is received until you tap Accept; accepted files are saved in Received. When Qefto isn't on screen, a notification says who wants to send you how many files (never their names). Once a file is saved, a notification says "Saved to Received" with its name and Open; on the lock screen it shows without the name (beta91).
- **Texts and broadcasts in a hub** (beta91): a text or link a device puts on the hub's shared clipboard, and a broadcast starting on the hub this phone joined, are announced like files, with nothing to accept: inside Qefto a notice at the top (Copy, Watch); otherwise a notification with the sender's name and the text, and Copy (Open for a link) or Watch. On the lock screen it shows only who sent it, never the text. The shared clipboard is kept in the hub phone's memory only and cleared when the hub stops; Copy puts the text on this phone's clipboard only when you tap it.
- **Send with Qefto Hub** (beta91): Qefto shows up in Android's share sheet. Files you share with it from another app are copied into Qefto's private storage (that app only lends them while the sheet is open), sent to the devices you pick, and the copies are deleted once they're sent or cleared from Share; a failed or stopped one is kept until then, so you can Retry it. Qefto refuses its own files and raw file paths there, so no other app can use the sheet to send what's private to Qefto. A shared text or link goes on the hub's clipboard.
- **The hub's pages in your theme** (beta91): the page a browser opens asks the phone for a stylesheet with Qefto's day and night theme colours and fonts. It contains only those; nothing about you. The QR code in Hub › Pairing code holds this phone's address, its certificate's fingerprint and the current pairing code, so show it only to people you want to connect.
- **Broadcasts** stream the files or the screen you choose to the devices paired with your hub, and nobody else: there are no broadcast links to share and no viewer codes. Viewers show on your phone under their device's name; you can remove anyone, and they can't come back into that broadcast. Nothing is stored after the broadcast ends.
- **Watching a broadcast in Qefto** uses this phone's connection to the hub (see "Joining another phone's hub"): Qefto joins the hub's broadcast under this phone's name and keeps that viewer session in memory until you leave. In a watch party it plays what the host plays, where the host is.

## Permissions and why

- **Internet, network and Wi-Fi state:** downloads, the hub, Cloud and remote access.
- **Wi-Fi multicast** (CHANGE_WIFI_MULTICAST_STATE, since 2.1.0): only while the hub runs, so the phone hears devices asking for the hub's name (qefto.local), the screen off too. Released when the hub stops; it uses a little more battery while held.
- **Notifications** (and, on Android 16, Live Updates): progress for downloads, transfers, backups, the hub and screen sharing, requests to send you files, files saved in Received, and texts and broadcasts from a hub.
- **Foreground services** (data sync, connected device, media playback, media projection, microphone): keep downloads, transfers, the hub, playback and screen sharing running when Qefto is in the background.
- **Photos and videos** (READ_MEDIA_IMAGES/VIDEO, or storage on Android 11–12): only for a camera-roll backup turned on in an old version of Qefto (before beta25). Qefto doesn't ask for it any more; folder backup uses All files access instead.
- **All files access** (for the Files side, folder backup, or a custom download folder that needs it): to see and manage files on the phone. Asked for only when you use these.
- **Seeing your apps** (apps that appear in the launcher): only to list them in Files → Apps for backup.
- **Install apps** (REQUEST_INSTALL_PACKAGES): only to install an app file you tap; Android asks you to allow it once and to confirm each install.
- **Record audio:** only for sharing other apps' sound during screen sharing.
- **Biometrics** (USE_BIOMETRIC): to ask Android for your fingerprint, face or screen lock when you open the Safe or use the app lock. Android does the check; Qefto never sees your fingerprint, face or screen-lock PIN.
- **Wake lock:** keeps the phone awake during long transfers and broadcasts.
- **Ignore battery optimizations** (REQUEST_IGNORE_BATTERY_OPTIMIZATIONS): only when you tap **Allow** in the background guide (Keep Qefto connected), Qefto asks Android's own question whether it may run in the background without battery limits, so uploads, Cloud's connection and the hub aren't paused. You answer in Android's dialog, and can change it back in Android's battery settings at any time. Nothing is read or sent.
- **Camera** (CAMERA): only for the live QR scanner, asked the first time you open it. Qefto reads the camera picture on the phone, frame by frame, to find a QR code and stops the camera as soon as it finds one or you close the scanner. It saves no photo or video and sends nothing anywhere. If you don't allow it, Qefto asks your camera app to take one photo instead (or you pick a screenshot), reads the code on the phone and deletes the photo straight away.

## Children

Qefto isn't directed at children and doesn't knowingly collect anything from anyone.

## Your choices

- Sign out of Telegram in Qefto to remove the session and keys from the phone (your files stay in your Telegram until you delete them there or in Qefto). With several accounts, sign out of each one on its own.
- Turn off folder backup, remote access or any hub feature at any time.
- Turn the troubleshooting log off or clear it (You → Troubleshooting log), and clear the crash report (You → Last error report → Clear). Neither is ever sent unless you share it.
- You → Settings → Files → **Forget what you watched** clears where you stopped in each file and the speeds and audio tracks picked for them.
- Forget photo albums (You → Settings → Files or Cloud) to turn them off and delete what Qefto sorted.
- **Start over** (Cloud → Forgot it?, when the passphrase and the recovery key are both lost): after a warning, typing DELETE and your phone's screen lock, Qefto either deletes the "Qefto Cloud" channel with everything in it (the Safe too), or keeps it in your Telegram renamed "Qefto Cloud (old)" if you choose, and makes a new, empty one. A kept channel is no longer opened by Qefto; files from its unencrypted folders can still be saved from it in Telegram.
- Take back the camera permission in Android's settings at any time; the QR scanner then uses your camera app instead.
- Clear Qefto's storage or uninstall it to remove everything Qefto kept on the phone.

## Changes and contact

If something important in this policy changes, Qefto shows the new version once before you continue. Smaller changes aren't shown; the current text is always in the app (You → About Qefto → Privacy) and on the project's GitHub page. Questions or reports: open an issue on the project's GitHub page (github.com/nostafobic-dev/Qefto). Security problems: report them privately, as the project's SECURITY.md explains, not in a public issue. Never post codes, passwords, passphrases or recovery keys anywhere.
