# Qefto 2.1.0 release notes

**2.1.0** (versionCode 376), 2026-12-23. Compared with **2.0.0** (versionCode 351).

**PRISM is now Qefto.** Same app, same signature, new name and a new package (`dev.nostafobic.qefto`), so Qefto installs beside PRISM 2.0.0 instead of over it: sign in to Telegram again and set it up again. Your cloud stays as it is: Qefto opens the "PRISM Cloud" channel with the same passphrase and renames it "Qefto Cloud". A phone still on PRISM can't join a Qefto hub (it's told to install Qefto), and the other way round.

Qefto 2.1.0 fixes bugs found in PRISM 2.0.0 and adds new features.

## New

- **One Settings page.** You (top right) → Settings has the settings of all four sides behind one switch and opens on the side you're on. The Settings tab is gone from every side, and the bar with three tabs is shorter and centred.
- **Clear copies after I leave** (You → Settings → Cloud → This phone, off by default). Downloaded copies of cloud files (videos you played, files you opened) are cleared 10 minutes after you leave Qefto. Files you saved to your phone are never touched. If Android stops Qefto first, the copies are cleared the next time it starts, and Qefto tells you. With it off, Qefto keeps up to 512 MB of copies, as before.
- **Forgot your Telegram password?** The two-step verification step can now reset it with a code from Telegram, sent to your recovery email.
- **About** (You → About): who makes Qefto, its source code, how to support it and how to get in touch.
- **Pull to refresh on You → Settings → Cloud.**
- **One progress mark for everything that takes time.** Copies, moves, deletes, downloads, uploads, backups and files between devices all show in one round mark at the top. Tap it for a window with every task, how far it is and Cancel (or Cancel all). A task you start first shows a small pop-up with its progress, Hide and Cancel.
- **The Hub mark shows the hub's activity** (sending, receiving, live), and holding it opens a window with the hub's address, devices and broadcast, and its main buttons.
- **Solana** in About, for tips.
- **Play as audio** (in the video player's ⋮ → Audio only): the video's sound carries on like a song, on the song screen, with its picture off (nothing decoded, less battery); leave the player and it keeps playing with the song bar and the notification. **Play as video** brings the picture back. **Always play videos as audio** (same place) starts every video you open that way.
- **No minimize for videos.** Back, or the × at the top left, closes the player and stops the video; there's no small floating video box any more. A video still opens in its own shape (wide ones sideways in full screen, others upright), as in 2.0.0. Songs keep their screen and the song bar.
- **Previous and Next** sit beside play/pause (a double tap still skips 10 seconds), and "Resumed at … · Start over" sits on the time's row. The middle of the video no longer takes a swipe down (it minimized).
- **Phones pair by proving the code.** Typing a hub's address is now as safe as scanning its QR code, with no fingerprint to compare. The hub also has a name on your network, `qefto.local`, and a new default port, 31125.
- **Tips.** A short walk the first time you open each side, a small pointer the first time something new is on screen, cards in a few pages, and now and then a tip about something Qefto can do, never for what you already use. A tip closes only with its own buttons, and the page behind a walk holds still until then. Guide takes you there and lights the spot; You → Tips turns them all off.
- **Modern fonts** for Matcha and Murano (their serif titles looked old).
- **Effects** (You → Style): **Auto** (the default), **High**, **Balanced** or **Basic**. Auto lowers the costly glass effects (live blur, shadows, light edges) when Qefto's frames are slow to draw, the phone runs hot, memory is low or battery saver is on, and raises them again once things are smooth; the other three keep the level you pick. Basic has no live blur anywhere and a plain page without the weave. Auto starts at Balanced on phones whose maker doesn't declare a performance class.
- **Show the walks again** (You → Tips) brings back each side's first-visit walk.
- **The cloud mark on videos and photos.** Files › Videos and Images show which ones are already in your cloud, as documents did.
- **Your cloud is called Qefto Cloud.** Once Qefto opens it, the "PRISM Cloud" channel is renamed "Qefto Cloud" and its description says Qefto. A name or description you gave it yourself stays.
- **Downloads go to Download/Qefto.** The folder earlier test builds used, Download/QEFTO, is renamed once when Qefto starts, with everything in it; if Android won't allow the rename, Qefto still finds everything in it.
- **Qefto's labels in your cloud.** What Qefto writes in the channel says qefto (`qefto:key1:`, `qefto:op1:`, files ending in `.qefto`), and the old `prism:` labels are changed in the background, a few seconds apart, once the cloud is open. Old labels are read forever. PRISM 2.0.0 and test builds up to 2.1.0-rc5 read only the old ones, so update every phone that uses the cloud.

- **Free up space shows every file** it can delete from your phone, largest first, each with a tick, its folder and its size. Untick what should stay.
- **The hub says what it's doing.** Starting and Stopping show as soon as you tap, the hub's sign lights up and goes out with it, and the page no longer freezes while it stops. Wi-Fi advice comes only after the hub has looked for an address.
- **Send to is one line** in Hub → Share: "Everyone · 3 devices". Tap it to tick who gets the files. With nobody ticked, nothing is sent.
- **The hub shows one link,** `qefto.local`. Tap it for the address on this Wi-Fi and the one on a VPN, each with its own QR code.
- **Clipboard has Send to:** send a text to everyone or to the devices you pick, in the app, in a browser and on a phone that joined the hub.
- **Keep Qefto connected** knows more phone makers, opens their own autostart list, and on Xiaomi, Redmi and POCO phones says whether Autostart is on, where the phone tells.
- **A simpler broadcast page in a browser:** no Up next list beside the video and no select button. The next video still plays, and Repeat and Shuffle are in the player's settings menu.

### A calmer, more consistent look

- **New night themes.** Night has six themes, like the day: Dark and five new ones, **Orchid**, **Cobalt**, **Espresso**, **Radar** and **Jade**, each a dark page with calm cards a step lighter than it (Jade's a step darker), a softer bold colour on the main button and on what's chosen; Cobalt is an ink navy with a soft pink. Obsidian, Velvet, Tide, Aurora, Indigo, Cognac and Slate are gone (Qefto opens in Dark if one was yours). Calmer status colours, and the Safe card is a plain card with a coloured lock in every theme.
- **Fewer day themes:** Crema and Gallery are gone (Qefto opens in Light if one was yours). Day has Light, Linen, Matcha, Zest, Murano and Pitlane.
- **Changing the theme:** the theme's card lifts out of You and opens over the screen into the new theme, and leaves you on your page.
- **Buttons in frosted glass:** pills with words and circles with icons, as before, slimmer (40 dp; the space you can tap is still 48 dp); pressing tints them with a ripple from your finger instead of a squish and a pop; one thin edge with no shine (by night a faint line along the flat of the top); the main button stays solid and flat in your theme's bold colour, with no edge round it and only a hairline shadow. Switches slide across without bouncing. Cards, rows and tiles don't shrink under your finger any more: they tint as buttons do (photos darken a little). Notifications slide in and stop in their place, without a bounce.
- **No bounce anywhere.** Everything that moves slows into its place and stops there, at the speed it had: pages, sheets, rows arriving, the side menu, the theme change, the viewer, the player. The Glass tab bar's pill still glides, without the icon swelling; the Meniscus ball still rolls and stretches, without the splash. The red "something's wrong" mark rings once and holds still. **Motion styles:** Classic, Calm and Crisp (Playful and Electric are gone: Playful becomes Classic, Electric Crisp).
- **Sent.** Hub → Clipboard → Send, Send to devices in the share sheet and Add to queue answer once they've worked: a colour sweep across the button and a check with "Sent" ("Queued"), then back.
- **Share → Send stays until your files are delivered.** After Send the bar says "Waiting for Pixel to accept", then "Sending 3 files to Pixel" with a thin line filling along it, and "Sent" with the sweep and the check once every device has every file; then the tab bar comes back. If a device declines or the files don't get there, the bar stays and says why, with Retry for files that failed (not after a decline). × hides it; the files carry on in the Sending list.
- **Calm at night.** In the night themes, cards, buttons and pop-ups are solid steps of the page with a faint edge: nothing see-through, no shadows or glow, and every word reads at 4.5:1 or better. Dark's cards and buttons are solid too. The hub's pages in a browser follow.
- **Steps and messages move into place.** Choosing a save folder slides in the direction you go, so do the Safe's PIN, password and recovery key, and errors and progress lines unfold instead of popping in. Devices, viewers and shared texts that come while you look unfold too.
- **The Safe opens and locks** with a padlock that swings open or shut, your files coming up behind the lock or going back behind it. Your cloud opens the same way after you sign in, and the app lock lifts off when you unlock.
- **Blur behind pop-ups** stays while you're away from Qefto and comes back without a flash; a pop-up over another blurs that one.
- **Soft edges** where content scrolls inside a box (pop-ups, the hub and jobs windows, folder lists).
- **The spotlight** in walks and Guide lights the thing itself, in its own shape, with no ring or glow; **the jobs mark** grows in and fades out where it stands.
- **Still pages.** No more moving glows or sheen behind the pages, in any theme. Night themes keep their woven texture as before; by day it's finer and fainter.
- **Titles as they're spelled,** in the text colour: no more capitals in Crema, Zest, Pitlane, Gallery, Obsidian and Slate.
- **Every choice filled with the theme's colour:** chips, You → Style's choices, and a plate of it under the chosen theme and app icon (no white rings).
- **One filled button per card,** so the main action is clear (on the Hub card: Start, or Connect once you've typed an address and code).
- **Page explanations once.** The grey line under a page's title shows on your first visit, then only the title is left. Counts, paths and other live lines always show.
- **One text face, Host Grotesk,** in every theme and on the hub's pages in a browser. Each theme keeps its own face for titles. Numbers line up in columns, and Latin accents (ą, ł, ő, ş, ř…) match the rest of the text.
- **One icon style, Phosphor Light,** for everyone; the selected tab's icon is filled and the others stay outlined.
- **Folders and lists:** one sort button that opens the choices, and file lists as one card with thin lines, so about a quarter more files fit on a screen.
- **Joining a hub** starts with the scan; typing its name and code opens when you want it.
- **On small phones** the chosen tab's name is whole or its icon stands alone, words on buttons are never cut, and the top bar and titles are smaller.
- **The hub's pages in a browser:** a simpler pairing page with the logo over its title, solid cards and buttons in Dark, plain words ("Send", "Checked", "Check again"), and buttons big enough for a finger on touch screens.
- **Your logo in About.**

## Lighter and smoother

- **Cloud with many files:** with 10,000 files, saving the cloud's list uses about 12 MB of passing memory instead of 110, and opening it 18 MB instead of 95. Folders open, count, move and delete without going through every file.
- **Pictures** keep as much memory as suits your phone, and give it back when you leave Qefto. Previews are made as big as they're drawn.
- **Videos from the cloud or a hub** keep at most 32 to 96 MB ready, by phone (it was up to 144 MB).
- **Scrolling:** Balanced blurs a page under the top bar once instead of four times, and cloud photos and covers no longer load on the thread that draws the screen.

## Fixed

- **Installed apps sent to a browser** arrive as the app. Qefto deleted its copy as soon as the browser accepted, so Save file saved a small error file. "Sent" now means the browser has saved it.
- **Stop while receiving from a hub** really stops the download.
- **Broadcasts in a browser:** after leaving, Join again works with the first tap, and the hub page no longer comes without its design.
- **Play at a video's end** starts the same video again; it went on to the next one. The picture also keeps its shape under Up next.
- **Moving a folder into the Safe** no longer leaves empty folders on the phone.
- **Rows and pages that jumped:** Folder backup when a folder is turned on, the Safe's fingerprint switch, and names at the end of a row slide or fade in place.
- **A possible crash in Cloud** when a page was opened or scrolled just as an upload finished.
- **The Safe:** locking it in the instant its list was being saved could have stored that list under a blank key, in Qefto's private storage. A save now holds the right key until it's done, or doesn't happen.
- **The hub's pages in a browser:** a message no longer covers the "Not encrypted" note, the recipient list shows its arrow in every theme, and the Clipboard's form no longer touches the first item.
- **Sign-in:** after a wrong two-step password you can go **Back** to the phone number and use another account.
- **Folder backup with two Telegram accounts:** folders backed up to the account that isn't on screen now go up by themselves in the background, as they do with one account. They no longer wait until you open Qefto.
- **Permissions update by themselves:** after you allow All files access in Android's settings, Folder backup and Free up space see it as soon as you return.
- **Pull to refresh shows it worked:** the page fades and comes back with what's new, and the Cloud card's count runs again, even when nothing changed.
- **Themes:** in System mode, changing the theme that isn't showing no longer asks to change the app icon. In Day mode, changing the night theme no longer switches Qefto to night.
- **Video player:** the lock's swipe-to-unlock follows night themes' colour too, not only day themes'.
- **Smoother moves:** opening Download from the "Copied link" notice no longer leaves the old side on screen for a second, and the Hub mark slides smoothly when the receive ring finishes.
- **Blur:** a sheet's blurred background stays blurred after Android's folder picker (or another app) opens over Qefto.
- **Cloud card:** the Folder button is gone (make folders in the cloud's explorer). Upload and Sync have more room.
- **No more red dot for work that's running:** a backup or download no longer leaves a red dot by the Qefto logo on every side. Red dots only mark what waits for you.
- **Video player:** seeking by swipe or double tap shows only the loading mark, without the controls flashing.
- **Video player:** paused, a tap hides the controls; brightness and volume take the outer quarter of each side.
- **Pull to refresh:** the page takes no taps while it refreshes; the bars still work.
- **Files to and from other devices** show on the Hub mark only, not in the progress mark too.
- **Cloud photos:** opening one just as another finished loading could close Qefto. It no longer does.
- **Playlists and channels:** a list of 300 videos no longer slows the app. It shows its first videos while the rest is read, 50 at a time, and queueing all of it no longer freezes anything. **Queue** stays in reach in a bar at the bottom, and **Load the next 300** goes on with a longer list.
- **The tab bar** keeps its highlight on the tab on a slow page, and **lists** come in whole instead of cut at the foot.
- **App lock:** a hardware keyboard can no longer reach what's behind the lock screen. **TalkBack** reads the privacy page, the welcome tour and the lock line by line.
- **Screen share:** stopping it no longer freezes the page, and LIVE is easy to read in the light themes.
- **The folder list** when you choose where downloads go says "Phone storage" instead of "0", and its first row goes back up by one folder.
- **The hub's "Not encrypted" note** and the length on a video's picture are easy to read on a light page in a browser.
- **Deleting shows its progress:** deleting a big folder on the phone, or many items in the cloud, shows how far it is and can be cancelled. Cloud deletes are slow on purpose (Telegram's limits); before, nothing showed them.
- **Photo viewer:** pulling a photo down leaves an empty spot in the grid behind and the photo lands back in it, as in a gallery app, exactly in its tile and without a blink; going back again at once takes the photo away with its page; a photo grows out of its own tile when opened; a photo closed while zoomed in swipes again the next time.
- **The Safe's fingerprint unlock is off until you turn it on** (Safe settings → Unlock with fingerprint). Opening the Safe with its PIN or password no longer turns it on.
- **Video player:** Back from a video closes it without the song screen flashing, and the page you came from no longer shows beside a sideways video when ⋯ opens.
- **Cloud → Backup:** one **Backing up** card (it was two, Backing up and Transfers), slimmer, and every file the backup still has to send listed under Waiting, each with its own Stop.
- **Tips** no longer show over the side picker or a pop-up after you've moved on, and the spotlight fits the tab or card exactly.
- **Media → Save location:** Pick a folder is gone (Custom path does the same, and lists every folder). Choosing the top of internal storage or an SD card saves into a Qefto folder there.
- **The side picker** no longer switches sides when you hold the logo and let go without sliding, and it opens and folds quickly again.
- **You → About:** the person icon's head is whole again.
- **Video player:** swiping sideways moves through a video by its length and how fast you swipe (a slow swipe for fine steps, a quick one goes further, never more than 8 minutes a swipe), instead of 90 seconds for every video.

## Install

Download `QEFTO-2.1.0-arm64-v8a.apk` (or the universal APK if you're not sure) and install it. It installs beside PRISM, signed with the same key; once Qefto has your cloud, you can uninstall PRISM. Android 11 or newer.

## Check your download

SHA-256 of each APK of **2.1.0** (versionCode 376).

| File | SHA-256 |
|---|---|
| `QEFTO-2.1.0-arm64-v8a.apk` | `38ff3abd72359cb149a070d0a86122da37600c3c824f38c375c8ad53baf95e6a` |
| `QEFTO-2.1.0-armeabi-v7a.apk` | `97e843bc4aee02f8f631325200e5186de66570c2fd06a88c9e9b21de8ebdf08b` |
| `QEFTO-2.1.0-x86.apk` | `bdfdd5dac13e6a816cdede7eda7ebf9239981acdc681d2562518b074a9bbf3db` |
| `QEFTO-2.1.0-x86_64.apk` | `70ce9147dfbe4e28c6d768bf02dfea905d190d59b23706a0f5632263ee35c176` |
| `QEFTO-2.1.0-universal.apk` | `eaf00d5082a3ae728a6b8b04034e7a92e907f5a54875ae0fa209703f9ef75ab5` |

Every APK is signed with the same key as PRISM 2.0.0. Its certificate's SHA-256:

```
66:8D:15:A3:C0:6B:BA:7D:97:61:4A:BC:3B:8C:C7:61:65:20:10:8A:6E:80:A7:41:8D:B5:DA:B4:15:4D:F4:2F
```

Check a file with `sha256sum <file>` and the signature with `apksigner verify --print-certs <file>`, or with an app such as AppVerifier.
