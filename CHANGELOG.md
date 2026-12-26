# Changelog

Newest first.

## 2.2.1 (385) · 2026-12-26

A round of fixes from using 2.2.0, and a Broadcast page that fits more. Not tried on a phone yet.

**New**
- **A broadcast's password while it's on.** It has a row of its own: the eye shows it, and it can be copied or changed. A broadcast without one can get one, and it can be taken away again. Who is watching stays; everyone who comes after needs the new one. It works for files and for a shared screen, on your own hub and on one you joined.
- **The same when you broadcast from a browser.** On the hub's page, a broadcast that's on now shows its password in a row of its own (see, copy, add, change, remove), and its videos have a page: search them, order them, see which are being watched, add more, or tick some and remove them. The rest keeps playing. Your browser's Back returns to the broadcast.

**Fixed**
- **A file saved from the Safe arrives, also when the Safe locks on the way.** Leaving the Safe locked it, and that deleted the half-downloaded file, so the save failed once everything was down. Saves you started now finish. The Safe still locks at once: its key is wiped from memory, nothing in it can be opened, and the copy made on the way goes as soon as the file is saved.
- **App files go to the installer you use.** With another installer on the phone, Qefto asks once which one to use and remembers it (You → Settings → Files → Installing apps). If Android already has it as the default, Qefto uses it without asking. App files in the Safe always use Android's own.
- **Swipe to unlock in the player starts anywhere on the bar.** The lock goes to your finger as it lands and stays right under it, and it unlocks the moment you reach the end, without letting go; a quick swipe is enough. A touch near the end alone doesn't unlock.
- **Unlocking a video is one smooth step.** The lock jumped back to the start and stood there for a moment while the controls came in over it. Now it stays where your finger took it, the bar goes, and the controls come in. While you swipe, the player no longer rebuilds itself with every movement, which made the lock trail behind.
- **Photos stay in Qefto.** A photo you found with Cloud → Search was downloaded without a sign and then opened in another app. It opens in Qefto's own viewer now, like everywhere else: at once, with a swipe to the other photos the search found, and with Save, Delete and **Open in another app** on hand. The keyboard makes way for it, in Files' search too.
- **Open on "Received a file"** shows a picture, and plays a video or song, in Qefto. Other files still go to the app you open them with.
- **A jump in a video plays on at once.** After a swipe, a double tap or the seek bar the new picture was there and then stood still for a moment: the video waited until the phone's sound had started again, up to 350 ms. The picture goes on now, and the sound comes in with it a moment later, in step. It holds for videos on the phone and for what's already loaded of one from the cloud or a hub.
- **One look through the whole app for small faults of one kind:** a tap that works without a sign, a failure nobody is told of, the same thing done differently in two places. Sixteen of them:
  - **Cloud → Search asks before it downloads a document,** shows how far it is on Backup and says when the file is on the phone already, as the explorer does. App files and **Open in another app** show their progress on the row. It all happened without a sign.
  - **A song or video from a search has the others it found after it,** in the cloud and in Files, so Next works. It played alone.
  - **"Moved" in the cloud is said once it has moved.** Without internet it was said too, and nothing had moved. Many files show as one job with Cancel.
  - **Deleting a photo in the viewer waits for the cloud's answer.** The photo left as if deleted and was back later. A photo that couldn't be deleted, there or on the phone, says so.
  - **Messages stand over the photo viewer.** "Saved" and the like were behind the picture.
  - **An upload from Files that can't start says why.** "Uploading…" stood there, and nothing came.
  - **App backups that can't reach the cloud say so.** They were saved on the phone and called uploaded.
  - **Tapping a song in a list of thousands** plays it; the list was more than Android passes on, which could close Qefto.
  - **A photo deleted in the viewer leaves Files' search** at once, and a photo opened there grows from its row.
  - **A name already used on the phone** is named as you type it, for a new folder and when you rename, as in the cloud. "photo" can become "Photo" now.
  - **Open in another app** says that a photo or video is still being fetched from the cloud first.
  - **Sharing** says when some files couldn't be downloaded and are left out, and when there are too many for one go.
  - **Links** (a text from another device, Tailscale, Telegram's page) say when no app on the phone opens them.
  - **Free up space, Delete this phone's backups and Duplicates** no longer say that there is nothing when the check itself broke off.
  - **A wrong QR code and a log that couldn't be prepared** look like faults, not like news.
  - **A document no app opens** says that in your language, not in Android's words.
- **Stop for the file going now,** in Transfers and on the hub's page in a browser: for a backup, a send and what you're receiving. The rest goes on. Before, only files still waiting could be taken out.
- **The hub's mark and the transfer notifications count the whole send.** They showed the file going right now and began again at 0 with each one, while the card beside them counted all of it.
- **The hub's notification no longer says that sharing is on when no device can reach it.** Without Wi-Fi, hotspot or VPN it says so. If you then close Qefto from recents, the hub stops and the notification goes. A phone that broadcasts on someone else's hub does the same.
- **In Bangla, the Wi-Fi button keeps its icon** when the hub's phone isn't on Wi-Fi. Any row of buttons now shares its room so that no icon is lost where all of them fit.

**Changed**
- **The switch between a page's views is slim and stands beside the title,** so the page starts about a row higher: Broadcast, Share, Clean, Library, Queue and Backup. Where the names don't fit there (Transfers, Settings, larger text, a small phone) it's a slim row under the title. It slides and can be dragged as before, and takes a tap a little above and below it.
- **Stop stands beside the broadcast's title,** which leaves more of the page for the videos and viewers.
- **The order of a broadcast's videos is at the bottom left,** across from +, and the search has its row for itself. The page you watch on has it there too, in the app and in a browser. On a phone's browser the search has a row for itself, so the tools take two rows, not three.
- **The hub's addresses have a copy button and no QR code.** The pairing code's QR carries the address too: a phone's camera opens the page with the code filled in.
- **A photo from the cloud opens at once.** The preview you tapped grows to the whole screen straight away and turns sharp when the photo is down. Before, the screen was black with a loading mark until then. The photos beside it are fetched after it, not along with it, so the one you tapped has the connection to itself. A photo that can't be fetched keeps its preview and says so; the loading mark used to stay forever.
- **A video from the cloud opens on its preview,** in its own shape, instead of on a black screen, and its start is asked for when you tap, not once the player is there. Songs too.
- **A video on the phone opens sooner.** Qefto reads its shape while the player opens; the tap used to stand still for that, up to a quarter of a second.
- **Picking photos and videos is smoother.** The circles and ticks no longer rebuild every tile on the screen with each frame: 2 or 3 frames of the motion do that work now, where it was 14 to 20.
- **Remote access stands above the devices** on the Hub page, so a long list of them doesn't push it down.
- **Privacy policy:** the point on when the Safe locks now also names files being saved from it to the phone: they finish, with only their own key. Nothing else in it changed, so Qefto doesn't ask you to agree again.

**Test this**
- **The view switch:** on Broadcast, Share, Clean, Library, Queue and Backup it should stand beside the title; on Transfers and Settings in a row under it. Tap it, drag its highlight, and try it in Bangla.
- **The password:** go live without one, watch from a second device, then add one with **Add**. The second device should go on watching; a third should be asked. Show it with the eye, copy it, change it: the third device, if it leaves and comes back, should be asked again. Then remove it. The same with a shared screen.
- **The order button:** Broadcast → Videos, bottom left. Also while watching someone's broadcast, and on the page a browser watches on.
- **From a browser:** open the hub's page on a computer → Broadcast → pick a few videos. Add a password, show it, copy it, change it and remove it while another device watches: that device should go on. Open the videos, search, change the order, add one, then tick two and remove them. Tick all of them: it should ask before it stops.
- **First opening from the cloud:** a photo, a video and a song you haven't opened on this phone before, on Wi-Fi and on mobile data. The photo should grow from its tile at once and turn sharp by itself. Swipe to the next one before it's sharp. The video should show its preview, then play without a black moment between. The same in the Safe. Then a photo with the internet off: its preview, and that it couldn't be opened.
- **A photo from a search:** Cloud → Search, type part of a photo's name and tap it: it should open in Qefto, and a swipe should bring the next one found. Close it and the search should be as you left it. The same in Files → Search.
- **Jumping in a video:** swipe to seek and double-tap, a few times in a row, at 1080p and 1440p, with the phone's speaker and with Bluetooth headphones: the picture should go on without a stop, and lips and words should match within a second. Then the same at 2×, and once while paused, then play.
- **Documents in Cloud → Search:** tap a PDF: Qefto should ask, then show it on Backup and open it. Tap it again: it's on the phone already. Tap a song: Next should play the next one found.
- **Without internet** (flight mode): move a file in the cloud, delete a photo from the viewer, and send a file from Files to the cloud. Each should say that it didn't work, and nothing should have changed.
- **The photo viewer:** save a cloud photo from it: "Saved" should show over the picture.
- **Files:** make a folder with a name that's there already, and rename "photo" to "Photo". In Files → Search open a photo and delete it: it should leave the list.
- **A received file:** send one photo to this phone over the hub and tap the notification; then one video, and one PDF. The first two should open in Qefto, the PDF in your usual app.
- **A phone video:** open a wide one and an upright one from Files and from the Library: each in its own shape from the start, as before, and sooner after the tap.
- **Picking:** hold a photo in a full grid, tick a few and leave with ✕: the circles should come and go without a stutter. The same with videos.
- **The Safe:** save a big file from it, go to Cloud → Backup while it downloads, and wait: it should end under Done and be in Downloads/Qefto/Cloud. Then the same with three files at once.
- **An app file:** tap an APK in Files and one in your Cloud. Qefto should ask once which installer to use, then open that one each time. Change it in You → Settings → Files. An `.apks` or `.xapk` too.
- **Unlock:** lock a video, then swipe from the middle of the bar to its end; from the lock itself; with a quick flick; and let go half way. The lock should be under your finger all the time, and the controls should come in without the lock going back first. Try it with the video playing, upright and in full screen.
- **Stop one file:** back up a folder with a few big videos, open its card in Transfers and tap Stop on the one under Now: the next should start. The same while sending several files to another phone, while receiving, and from a computer's browser.
- **The mark:** send ten photos: the percent at the top, in the notification and on the card should agree and only go up.
- **The hub without Wi-Fi:** start the hub, turn Wi-Fi off and look at the notification. Then close Qefto from recents: the notification should go. With Wi-Fi on, closing Qefto should leave the hub running, as before.
- **Bangla:** the hub's page with Wi-Fi off: three buttons, three icons.
- **Pairing:** scan the pairing code's QR with another phone's camera app: its browser should open the hub with the code filled in.

## The guides for 2.2.0 · 2026-12-26 · no new build

2.2.0 is out, so the pages describe it now. The app isn't changed.

**Changed**
- **User guide,** in English and in Bangla: going live from any phone or browser, with a password; a broadcast's list of videos; the **Transfers** page; taking only some of the files you're offered; who joined your hub; **Encrypted browsers only**; the Safe with the phone's screen lock; the language.
- **README and the store listing** name the new parts of the Hub, and that Qefto is in English and in Bangla.
- **Install guide and bug report form:** the file names and the example version are 2.2.0's.
- **Security policy:** 2.2.x gets security fixes. 2.1.x doesn't any more; 2.2.0 installs over it.
- **Two pictures are drawn again,** in both languages: Share with the new card for a send, and You with the language switch.

**Test this**
- On GitHub, open the guide in English and in Bangla and read Hub, Transfers and Broadcast with the app beside it: each menu should be named as in the app.
- README → Hub → **More** opens, in both languages.

## 2.2.0 (381) · released 2026-12-26

**380 is replaced by this one:** the same, with the points under Security.

What was going to be 2.1.1 is **2.2.0** (the owner: with this many new features and security fixes, "the version jump should be v2.1.0→v2.2.0"). It holds everything in the test builds 2.1.1-rc1 to rc3 below, and these:

**Fixed**
- **A video in picture-in-picture no longer shows a second time in the app's bar.** The bar stood under the floating window with the same video, and closing the bar emptied the player: the window froze, and opened as a song screen where nothing worked.
- **Whatever ends the video, its window or its player screen closes too,** instead of staying behind with nothing to play.
- **Tapping another video while one floats plays the new one.** It used to bring the old one back.
- **✕ on the floating window stops the video,** as ✕ in the player does. Its sound used to go on in the app's bar. For sound only, there's Play as audio.
- **A sideways swipe changes the view in Settings** (Media, Hub, Cloud, Files) **and in Transfers** (All, Sending, Receiving, Backup). It only pulled the page a little.

**Security** (after GitHub's code scan of the project)
- **The Safe's key on this phone is locked by your fingerprint itself.** With fingerprint or screen-lock unlock on, Android now opens that key, and only right after your fingerprint (or the phone's screen lock, if you turned that on). A phone that already has it on changes over by itself, with nothing to do. The Safe's PIN, password and recovery key work as always.
- **A new fingerprint added to the phone doesn't open the Safe,** when only the fingerprint is turned on. The Safe asks for its PIN or password once and says why; after that every fingerprint on the phone opens it again.
- **Open on a notification** (a received file, a link) goes through Qefto itself, and says so when no app can open it. Nothing used to happen then.
- Two checks are stricter where the scan asked for it: where an .xapk's game data may go, and what a chosen video's address may stand for on the hub's page.

**Changed**
- **Transfers has an icon of its own,** two arrows, down and up, in place of Share's. What you send has an arrow up, as what you receive has one down.

**Test this**
- **The Safe first:** if fingerprint unlock is on, just open the Safe with your finger after updating. Lock it and open it again. Then in the Safe's settings turn "Unlock with fingerprint" off and on, and try the screen-lock switch too: each way should open it, and the PIN or password always.
- With only the fingerprint on, add another fingerprint in Android's settings: the Safe should ask for its PIN or password once and say that the fingerprints changed. After that a finger opens it again.
- Receive one file with Qefto in the background and tap the notification: it should open as before. The same with Open on a link from the hub's clipboard.
- Play a video from the Library and tap the picture-in-picture button. Only the floating window should show, no bar above the tabs. Try its Pause, Next and full-screen buttons.
- While it floats, tap another video in the Library: that one should open and play.
- Float a video again and close it with the window's own ✕: the sound should stop and no bar should come.
- Play a video, go to the home screen (it floats), then open Qefto again: no bar either.
- Play a song and leave the player: its bar should be there as always. The same for a video with ⋯ › Play as audio.
- You → Settings: swipe left and right across the page. Then the same in Transfers (tap the mark at the top while something is sent, or right after).
- In Settings › Cloud › Folder backup, open a folder to pick: a swipe there should not leave the page.

## 2.1.1-rc3 (379) · 2026-12-25 · test build

A safer hub, and what the privacy policy says about it. Everything else is as in the test build below.

- **It updates your own Qefto** (signed with your release key, as rc2 was) and keeps its files, settings and accounts.
- **Put it on every phone you test with.** A phone with rc2 that broadcasts on the hub doesn't know the new switch.

- **The privacy policy says what happens when a browser broadcasts:** its videos or screen, names, small pictures and password pass through the hub's phone, in memory only. The one exception is a temporary copy, made when someone watching in a browser picks another audio track or subtitles inside a video, and deleted after the broadcast. The policy isn't shown again.
- **The policy also says** that others on the same network could "see or change" what a browser on http:// sends and receives, and what the new switch does. It isn't shown again for this either.
- **A safer hub, all four points.** Not tried on a phone yet.
  - **A switch, "Encrypted browsers only",** in Hub › Browser setup, off at first. While it's on, browsers get only https://, which is encrypted. A typed http:// address leads to https://, and the addresses and the QR code say https:// too. Turning it on asks first if browsers are connected over http://, then disconnects them; they come back with a new pairing code. Qefto phones connect as before, and a phone that broadcasts on your hub follows the switch. On a VPN's address http:// stays, because the VPN encrypts it.
  - **You see who joins your hub, and can remove them there.** "Windows PC joined your hub", with what it is ("Browser · not encrypted", "Browser · encrypted" or "Qefto phone · encrypted") and Remove. In Qefto it comes down from the top for 3 seconds. Outside Qefto it's a notification that stays. The pairing window says it itself, with Remove, instead of "1 paired".
  - **What a device you remove was watching stops at once.** It used to play on until its page next asked the hub something.
  - **One device can't fill the hub any more.** The hub takes 64 connections in all, and one device could hold every one of them, so nobody else got in. Now a device gets half at most. A browser needs 6 to 12, a Qefto phone about a dozen.
  - **A long list of videos on the Watch page loads its pictures four at a time.** A fast scroll used to ask for all of them at once.
  - **The warning about http:// says others could "see or change" what you send,** not only see it: on the page in the browser and in Hub › Browser setup, in English and in Bangla.

**Test this**
- You → About Qefto → Privacy: find "Broadcasting from a browser", in English and in Bangla.
- **The hub under load:** from a computer's browser send 40 files or more, and watch a broadcast in a second tab while they go. Both should run as before, and another phone should still connect.
- **A long broadcast:** put 50 or more videos on air, open Watch on another phone and scroll fast to the end and back. Every picture should come, in small groups.
- **The warning:** open the hub's `http://` address in a browser and read the note at the bottom; it goes after 5 seconds. Then Hub › Browser setup, the yellow text.
- **Encrypted browsers only:** pair a computer's browser over `http://`, then turn the switch on in Hub › Browser setup. It should name that browser and ask; after Turn on, the open page says where to go, with a link. Open the link, pass the browser's warning (or install the certificate first) and pair again. Then type the `http://` address: it should lead to `https://`. A Qefto phone on the hub should stay connected all along. Turn "Let browsers use https://" off: both go off and `http://` works again.
- **The switch and a broadcast:** let a second Qefto phone broadcast on the hub while the switch is on, and watch it in a browser: the page should be `https://` (that phone's address gets a warning of its own unless the certificate is installed).
- **With Tailscale:** the switch on, open the hub at its Tailscale address over `http://`. It should still open.
- **Who joined:** pair a browser with the pairing window open (a row with Remove), with Qefto open on another page (the notice from the top, 3 seconds) and with Qefto in the background (a notification that stays). Try Remove in each. Then stop the hub: its notifications should go.
- **Bangla:** the same in Bangla, above all "এনক্রিপশন নেই · ব্রাউজার" on the notice.

## 2.1.1-rc2 (378) · 2026-12-25 · test build

Your list after 2.1.1-rc1, all three parts in one build: Transfers, every phone and browser can broadcast, and the fixes. Each part has its own **Test this**.

- **It updates your own Qefto** (it's signed with your release key, as 2.1.0's test builds were) and keeps its files, settings and accounts. Android doesn't go back to an older version without uninstalling, so 2.1.0 can't be put back over it. 2.1.1-rc1 was an app of its own beside it: it stays, and can be uninstalled.
- **Put it on every phone you test with.** Going live from a joined phone needs it on the hub's phone too.

**The list after 2.1.1-rc1, part 3 of 3: Transfers**

Not tried on a phone yet.

**Added**
- **One card for each send, not one for each file.** Its bar has a piece for each file, as wide as the file is big. One that didn't go is short and red, with the reason in words below. The same card is used in Share › Send and Receive, in Cloud › Backup and on the hub's page in a browser.
- **A send to several devices has a bar for each of them,** so you see who has it, who is still being asked and who declined.
- **A page for all of it: Transfers.** The mark at the top of the app opens it: what is being sent, received and backed up, downloads, and files being moved or copied, each as a card. Show all of it, or only Sending, Receiving or Backup.
- **Tap a card for its files:** Didn't go, Now, Next and Done. There you can take a file out of a send before it goes, or send again only what didn't go.
- **Take only some of what you're offered.** Open the card, untick what you don't want and tap Accept. The sender sees those as left out, not as failed.
- **The mark stays while something didn't go,** with a red dot, until you've looked at Transfers.
- **Several files at once from a browser.** Choose or drop as many as you like, folders too. They go two at a time and are one card. If the hub's phone doesn't answer for a while, the page waits and goes on by itself. If the page is opened again in the middle, choose the same files and they go on from where they were.
- **Save all** in a browser, for a send of several files.

**Changed**
- **A tap on the mark for running jobs opens Transfers.** Its small window with Cancel for each job is now on a hold. The hub's mark opens Transfers while files are on their way or something didn't go, and the hub's page otherwise.
- **What's finished is one line,** below what's going, with Clear for all of it.
- **Backup** has a card for each folder. Active, Done and Failed are as they were.
- **Pause and Check again are gone from the browser's page.** Stop and Retry do the same, and every file is still checked when it arrives.
- **Older versions:** a phone or hub on 2.1.0 still sends and receives. Its files are put together in one card as well as Qefto can tell.

**Fixed**
- **A short gap in the Wi-Fi no longer fails a send from a phone.** It waits up to two minutes for the hub and goes on from where it was, also when the gap comes at the very end of a file.

**Test this** (two phones with this build, and a computer)
- **Send 20 or more photos and a big video** from one phone to the other: one card on both sides, with a piece for each file. Open it while it's going: Now, Next and Done should follow. Take one out under Next with **×**.
- **Send to two devices at once.** Accept on one and decline on the other: the card should show each.
- **Take only some:** on the receiving phone open the card, untick two and tap Accept.
- **Something that doesn't go:** turn the receiving phone's Wi-Fi off for a few minutes in the middle, then on again. The card should say what didn't go and why, and Retry should send only that. The mark at the top should keep a red dot until you open Transfers.
- **A short gap:** Wi-Fi off for about 20 seconds in the middle, then on: the send should go on by itself.
- **The computer:** on the hub's page drop several files, and a folder, on the Send form. While they go, open the page again and choose the same files. Then send a few files to the computer and use **Save all**.
- **Backup:** let a folder back up, open its card, and look at Done and Failed. Stop one file and the whole folder.
- **Moving files:** move a few big files in Files and open Transfers from the mark; hold the mark for the small window.
- **Look at the cards** in a light and a dark theme, in Bangla, and with your phone's larger text.

**The list after 2.1.1-rc1, part 2 of 3: every phone can broadcast, and browsers too**

Not tried on a phone yet.

**Added**
- **Go live on every phone.** Until now only the hub's phone could broadcast. A phone that joined the hub can too, with videos or its screen, and the hub's phone can watch the others. Each device has one broadcast at a time. A phone's videos go straight from that phone to whoever watches, not through the hub's. The hub's phone needs this version too; on an older one, Go live says so.
- **A password, if you want one.** Set it before you go live, and show it again on the Broadcast page to tell someone. Between phones it's never sent, not even to the hub: each side proves that it knows it, as when you pair. Once right, it isn't asked for again until that broadcast ends. After five wrong tries a device waits a minute.
- **Watch lists everyone who is live,** with a picture, how many videos, who's watching, and whether it asks for a password. With a password no picture is shown.
- **In a browser too:** the hub's page lists who is live and opens each one. A password is typed there; on an http address the page says that others on the Wi-Fi could read it.
- **Go live from a browser.** The hub's page → Broadcast has a form for it: a title, a password if you want one, and Choose videos. The videos stay on the computer: the page sends each piece through the hub's phone as someone watches it, so keep the page open. Closing it ends the broadcast; the browser asks first. Works on any phone, tablet or computer that joined the hub in a browser.
- **Share a computer's screen** the same way, with its sound where the browser can give it. Browsers allow that only over https, so on http the page gives the address to open instead. Chrome, Edge and Brave can; a browser that can't says so.

**Fixed**
- **A live screen didn't open in a browser:** the Watch page said "Can't reach the host". This was so in 2.1.0 too, for a phone's screen.
- **A screen that was stopped** could look like a lost connection to who was watching in the app. They're now told that it's over.

**Changed**
- **You're told when anyone on the hub goes live,** not only the hub's phone.
- **The privacy policy** says what a broadcast on a hub you joined tells the hub's phone, and how the password is checked (You → About Qefto → Privacy). It isn't shown again.

**Test this** (two phones with this build, better three, and a computer)
- **Phone A** runs the hub, **phone B** joins it. On B: Broadcast → Go live → Videos. On A: Broadcast → Watch shows B's broadcast within a moment; open it and play a video. B's page should show A as a viewer.
- **Both at once:** go live on A too. B's Watch shows A's, and A's shows B's.
- **Password:** on B stop, set a password and go live again. On A type a wrong one first, then the right one. Leave and open it again: it shouldn't ask.
- **Browser on the computer:** open the hub's page → Broadcast. Watch B's broadcast, with and without a password, over http; and over https if you've set that up: there should be no warning for B either.
- **B's screen:** share it, and watch it on A and in the browser.
- **B with its screen off** for a few minutes while A watches: it should play on. B's notification has Stop.
- **B leaves:** turn off B's Wi-Fi while A watches: B should go from A's list within about 15 seconds. Turn it on again: it should be back by itself.
- **Remove A** on B's Broadcast page: A is told and can't come back in.
- **Videos from the computer:** on the hub's page → Broadcast, choose two or three videos, one of them big. Watch them on a phone and jump around in the long one. Try it with a password too. Then close the computer's page: the browser should ask, and the phone should say that the broadcast is over.
- **The hub's phone with its screen off** while another phone watches the computer's videos: they should play on.
- **The computer's screen:** open the hub's page over https (Hub → Browser setup) → Broadcast → This screen. Watch it on a phone and in another browser. Share a browser tab with sound as well, and a small window that you then make bigger: the phone's picture should follow. Over http the page should give you the https address.
- **A phone's screen in a browser** (over https): this is the fault above, so it should show now.

**The list after 2.1.1-rc1, part 1 of 3: the fixes**

The videos' own page came after the owner tried the demo. Part 3 (a new look for the sending, receiving and backup lists) follows. Not tried on a phone yet.

**Added**
- **The phone's PIN, pattern or password can open the Safe.** A new switch in the Safe's settings, "Unlock with the phone's screen lock", off until you turn it on: anyone who knows your phone's PIN can then open the Safe. It works with the fingerprint or without one. "Ask for both" turns it off, and a phone without a screen lock always asks for the Safe's own PIN or password. The privacy policy's sentence about this says the same now; nobody is asked to agree again.
- **Search and sorting in Share › Send**, in every place: by name, date or size, up or down. Each place keeps its own order.
- **A broadcast's videos have a page of their own.** The Broadcast page keeps one card: how many are on, how many are being watched, and a few pictures. Tap it for the list. There you can search by name, sort by name, size or length, and tick videos to take them out together: those stop for whoever watches them, the others keep playing. Before, the whole broadcast had to be started again. An eye on a picture shows how many are watching that video. Add more with **+**. If you tick all of them, Qefto asks whether to stop the broadcast.
- **Search and sorting on the app's Watch page** too. What plays next follows the list as you see it.
- **The language changes along a soft line** that runs down the screen in half a second, the new words above it, on the page and on the pop-up over it. With Android's animations off it changes at once.

**Changed**
- **Images and videos in Share › Send are grids**, as in Files: photos by day with the day's own tick, videos as cards with their length.
- **The files of a broadcast are a grid of pictures** in the app's Watch page, with length and size.

**Fixed**
- **A device that has gone no longer shows as connected.** After 12 seconds without a sign of life its dot turns grey with "not answering, last here …", and it no longer counts as connected; when it comes back it's green again without pairing. A browser page that is closed, and a phone that taps Disconnect, go at once. The other way round too: when the hub's phone goes away, the phones that joined it say "The hub isn't answering" instead of showing its broadcast as live.
- **A wide video opens sideways from the start.** The player used to open upright and turn after the first picture. Qefto now reads the shape before the player opens, or remembers it from the last time.
- **Done in You is in the theme's colour again.**
- **The privacy policy no longer promises more than Qefto does.** It says now that Qefto shows a new version once when something important in it changes; smaller changes aren't shown. Nobody is asked to agree again.
- **In Bangla:** পেজ and বাটন instead of পাতা and বোতাম, everywhere.

**Test this**
- **Share › Send:** open Images, then Videos; sort by size, then by name; search for a file, tick two in different places and send them.
- **Devices:** connect a phone and a computer to the hub. Close the browser page: it should go grey within a moment. Turn the phone's Wi-Fi off: grey within about 15 seconds; turn it on again: green, without pairing.
- **The hub's phone goes away:** with a phone joined, stop the hub or turn off its Wi-Fi. The joined phone should say that the hub isn't answering, and find it again by itself.
- **Broadcast a folder with many videos,** watch one on another phone and one in a browser. On the first phone tap **Videos**: the two should have an eye on them. Search for the one the other phone plays, tick it, search for another, tick that too, and tap **Remove**. The other phone should say that the host took it out; the browser should keep playing.
- On that page, add a video with **+**, sort by length, and tick everything: Qefto should ask before it stops the broadcast.
- **On the watching phone,** search and sort, then play one and let it go on to the next.
- **Player:** open wide and upright videos from Files, the Cloud, Continue watching and a broadcast, with the phone held upright. Each should open in its own shape. The very first time with a broadcast file, Qefto may still have to turn.
- **You:** change the language there and back. Look at Done in a few themes.
- **The Safe:** open it, then its settings: turn on "Unlock with the phone's screen lock", tap Lock now and open it again with your phone's PIN, pattern or password. Try it with the fingerprint switch on and off, and cancel once: the Safe's own PIN should still work. Turn the switch off: the Safe should no longer take the phone's PIN.

**Part 7: the documents and pictures in Bangla**

**Added**
- **README, install guide, user guide and privacy policy in Bangla** on GitHub, each with a link to its English page. The menus are named exactly as in the app.
- **In the app, "Read the full policy" and You › About Qefto › Privacy open the Bangla text** when Qefto is in Bangla. It's a translation of the same version, so nobody is asked to agree again; it says that the English text counts if the two ever differ.
- **The store listing in Bangla:** descriptions, what's new, eight pictures and the banner.
- Every picture in these pages is drawn again from the app in Bangla.

**Fixed** (in English too)
- Before the first start, on a small phone with large text: the two buttons under the privacy page stand one under the other, so "Agree and continue" isn't cut.

**Test this**
- On GitHub, open the README and tap **বাংলা** at the top: read it on your phone and a computer, tap the four tiles and the links to the guide and the policy.
- In the app in Bangla: **প্রোফাইল → Qefto সম্পর্কে → গোপনীয়তা** is in Bangla from top to bottom; change to English and it's in English. Qefto doesn't ask you to agree again.

## 2.1.1-rc1 (377) · 2026-12-24 · test build

Qefto in Bangla: the whole app, and the pages a browser opens on the hub. This build is for the player first (**Films in the player**, just below).

- It installs beside your Qefto as an app of its own and leaves yours alone, so it starts empty: allow all files access, then open the film from Files once before trying Continue watching. The other way round, updating an older test build keeps that one's settings.
- Built without the Telegram app ID, which wasn't in this session's settings: **Cloud asks for one of your own** (my.telegram.org) before you can sign in.

**Films in the player** (in English too)

**Fixed**
- **A long film opens again from Continue watching**, from Files and from the Cloud. With picture subtitles (as on a Blu-ray) it played the first time and stopped at once, black, every time after, until Qefto was closed. Any subtitle picked before could do the same.
- **Swipe after swipe, the picture follows your finger.** It stood still for up to a second and a half after each swipe, longer when the next one came before it had moved, and the sound was gone for two. Now the picture moves while your finger does, and playing goes on where you let go. The seek bar, the 10-second buttons and a double tap go the same way.
- **Jumps in an MKV go straight to their place.** In many films the list that says where each moment is sits where the player didn't look, so it searched the whole film for every jump: from the Cloud, 12 to 17 seconds before a 2.6 GB film opened where it was left. Qefto finds that list now. In a film that has none, the picture no longer waits for the next scene after a jump.

**Changed**
- The loading mark over a video shows only when it really waits (after half a second), so it no longer flashes at every jump.
- The last 12 seconds stay in memory, so a small swipe back is as quick as one forward (not on a phone with little memory).

**Test this**
- Open the long film from Continue watching in Files, close it, open it again a few times. Then the same from the Cloud's Continue watching: it should start within a few seconds.
- In that film swipe five or six times quickly, forward and back, upright and in full screen, then let it play: picture and sound should go on at once, together.
- Turn its subtitles off and on, and pick another audio track, then swipe again.
- A short video from Files and one from the Cloud: opening, swiping and the 10-second buttons, as before.
- If something still sticks, send the log (You › Troubleshooting log): it now says how each film's jumps are found ("its index found…").

**Swipe to seek is finer** (in English too)

**Changed**
- **A small swipe on a video moves it 3 to 7 seconds** (about 7 mm to 1.5 cm of finger), in a video of any length and however quick the finger is. It jumped 10 to 15 seconds and more, and further the longer the video. A longer swipe picks up from there: one across the whole screen still goes as far as before.

**Test this**
- Play a long video and swipe a little to the side, slowly and quickly, upright and in full screen: the time moves 3 to 7 seconds. Then swipe across the whole screen: it still goes minutes.

**Part 6: the Hub, Share and Broadcast**

**Added**
- In Bangla now: the **Hub** with its pairing, Browser setup (every step for Android, Windows, Mac, iPhone and Linux) and Remote access, **Share** (Send, Receive, Clipboard), **Broadcast** and watching one, the QR scanner, and sending to the hub from another app.
- Also their notifications, and what a hub or another phone answers when something fails.
- **The pages a browser opens on the hub are in your phone's language**, words, buttons, messages and letters, as they already wear its theme. A browser that's open keeps its language until it's reloaded.
- The names Android shows in the share sheet and Open with (**Qefto ক্লাউডে আপলোড**, **Qefto হাব দিয়ে পাঠান**…) follow the phone's own language.
- Stays as it is: names of devices, files and folders, addresses and pairing codes, and other systems' menus (Settings › Security…).

**Changed** (in English too)
- "1 file" for one file in a broadcast (it said "1 files").
- On a small phone, or with large text: the Hub card's button stands under its words, which no longer squeeze into a thin column, and while files go the mark at the top shows just "50%", so the page's name beside it stays.
- TalkBack reads a watch party's time in the app's language.

**Fixed** (in English too)
- Sending a file no longer says "Not accepted within 5 minutes" the moment it's offered. It could, now and then, when the phone was just asking the hub what's new; the other device was still being asked, and what it answered went nowhere.

**Test this**
- In Bangla: start the hub, open **পেয়ারিং কোড**, **ব্রাউজার সেটআপ** and **দূরবর্তী সংযোগ**.
- Open the hub's address in a computer's or another phone's browser, pair it with a wrong code and then the right one, send a file each way and a text, and watch a broadcast there.
- Another phone with Qefto in English joined to a hub in Bangla (and the other way round): each shows its own language, errors too.
- Share something from another app: the names in the share sheet, on a phone set to Bangla.

**Part 5: Files**

**Added**
- In Bangla now: the whole Files side. **Browse** with its kinds, places and folders, what a selection does (copy, move, ZIP, rename, delete, share, to the Cloud and the Safe), **Search**, **Clean** with large files and duplicates, **Apps**, and Files' settings.
- Also the notification while files are copied, moved, packed or deleted, and what happens when you install an app file.
- Stays as it is: names of files and folders (Download, DCIM, Apps, App backups) and what Android itself says about an install.

**Test this**
- In Bangla: open Files, a folder, hold a file and go through **আরও**; copy something big and look at the notification.
- **ক্লিন**: pick a large file (you needn't delete it), then **ডুপ্লিকেট খুঁজুন**.
- **অ্যাপ**: pick one and save it to the phone. Install an APK from a folder and cancel it.

**Part 4: Cloud and the Safe**

**Added**
- In Bangla now: signing in to Telegram, the passphrase and the recovery key, the Cloud's home, its files, photos and albums, everything you do with a selection, Upload, Search, Backup, the Cloud's settings, Free up space, the Safe with its setup, lock and settings, **Keep Qefto connected** for every phone maker, and **Upload to Qefto Cloud** in other apps' share sheet.
- Also the notifications of the cloud, the folder backup and files going between devices, and what Telegram or Qefto says when something fails.
- Countries are listed by their Bangla names, and found by either name.
- A phone number, a sign-in code or a recovery key typed with a Bangla keyboard's digits works.
- Stays as it is: names of files, folders and people, the channel's name (Qefto Cloud), Telegram's and Android's own menus (Settings → Devices), recovery keys, and DELETE where you type it to confirm.

**Changed** (in English too)
- **A narrow phone with larger text:** links, the words under a selection's buttons, "3 selected" and Qefto's own keyboard are never cut: a link drops its icon, or the words are a little smaller. Buttons that don't fit side by side go one under the other.

**Test this**
- In Bangla: open Cloud, a folder, hold a file and try **আরও**, then **বিস্তারিত**.
- Open the Safe with a wrong PIN, then the right one, and look at its settings.
- Cloud → Backup while something uploads, and the notification.
- Cloud → Settings from top to bottom, with **জায়গা খালি করুন** and **Qefto সচল রাখুন**.
- If you sign in again on some phone: the country list, and the code typed with a Bangla keyboard.

**Part 3: Media and the player**

**Added**
- In Bangla now: **Download**, **Queue** and **Library**, Media's settings, Change folder, the quick download from another app's share sheet, the download notifications, and the whole player with its menu and Details.
- What a download is doing or why it failed, times, dates ("২৪ ডিসেম্বর"), how long ago, and the names of languages are in Bangla too, on a phone in any language. Downloads that were in the Queue before the switch change with it.
- Stays as it is: titles, names of files and folders, MP4 and other kinds of file, MB and GB, and what a site itself answers when it refuses a download.

**Changed** (in English too)
- **Pop-ups:** a button that doesn't fit beside the others goes on its own line, whole. On a narrow phone with larger text the last one was cut.
- **Switches with several words** (Video · Audio · Shorts · Reels · Playlist) set them a little smaller when one wouldn't fit; "Playlist" was cut.
- **Queue:** a finished download's note may take two lines, and its subtitle button goes under the others where it doesn't fit.

**Test this**
- In Bangla: paste a link, look at the qualities and subtitles, set a time with **সময় নির্বাচন করুন…**, then watch the download in the Queue and in the notification.
- Queue two or three downloads, then change the language in You: the Queue's words change too, the titles don't.
- Paste a wrong link and a private video's link: Qefto's own messages are in Bangla, the site's own stay in English.
- Play a video and a song: the times, **⋯** and Details, a subtitle file you load, the sleep timer.
- Set the phone's text to its largest and open Download, the Queue and the player's **⋯**: no cut words.

**Part 2: the language, the frame, You and the first start**

**Added**
- **বাংলা.** Pick English or বাংলা in **You → Language**, or on the first page of the welcome tour, beside the logo. The whole app changes at once, with no restart. On a new install, a phone in Bangla starts in Bangla. An update keeps English.
- In Bangla now: the sides and tabs, the top bar and its messages, You with everything in it, the tips, the welcome tour, the page before you start (its short version), App lock, the hub's and the running jobs' small windows, Qefto's own keyboard.
- Bangla letters are Anek Bangla in every theme, with Bangla digits. Sizes keep GB and MB; version numbers, codes and addresses keep 0-9. Names of files, folders and people are never translated.
- **A tip, once,** for someone whose phone has Bangla while Qefto is in English.

**Changed**
- **Hold the logo:** each side's name stands beside its piece and follows its edge.
- **Buttons in a row** break onto a second line where a word wouldn't fit (a narrow phone, larger text), instead of cutting the word. In English too.
- **You** on a narrow phone: the size of your cloud goes under its label when both don't fit.

**Test this**
- You → Language → বাংলা, then look at the tabs, the top bar and all of You, by day and by night. Then English again.
- You → About Qefto → Tour: switch EN and বাং beside the logo on the first page.
- Hold the logo in both languages: each name follows its piece's edge, and turns with it.
- Set the phone's text to its largest and look at You again: no cut words.
- A file, folder or person with a Bangla name shows the same as in your other apps.

## The GitHub page · 2026-12-23 · no new build

The repo's page and guides, written again for people who have never heard of Qefto. The app isn't changed.

**Changed**
- **README:** a banner, four tiles that open their sections (Media, Cloud, Files, Hub), short numbered steps, and one section for developers at the end. It's about a third shorter than its first version.
- **Pictures** match the store listing's: the app's real screens, with made-up files, on the themes' colours. The step-by-step ones are in the guide and the install page. All of them together are 362 KB (`tools/readme/`).
- **Guide:** hold the logo to change sides (it said tap), no more Minimize, **Play as audio**, today's Broadcast buttons, `Download/Qefto`, Qefto 2.1.0 on both phones to join a hub.
- **Release notes** for 2.1.0 are short. The long version's points are in the entries below.
- PRISM's and QEFTO's old names are gone from every document people read, except where they explain the move or are part of a real name (links, APK files, `QEFTO_…`).

- **Obtainium:** README and the install guide say how to be told about new versions.
- **Store listing** for F-Droid: name, descriptions, what's new, eight designed pictures and a banner (`fastlane/`).

**Test this**
- On your phone with Obtainium installed: the install guide's **Add Qefto to Obtainium** opens it with Qefto's address filled in, and it finds 2.1.0.
- Open the README on GitHub, on a computer and on your phone, in light and dark. Look at every picture, and tap the four tiles: each goes to its section.
- Follow one step list from the README in the app, word for word: Media, Cloud, Hub.
- After the 2.1.0 release is live: **Download APK** on the README opens Qefto 2.1.0, not PRISM.

## 2.1.0 (376) · 2026-12-23 · final, waiting for your test

The crash from your log of 375, leaving and rejoining a broadcast in a browser, and the motion that was missing, the Safe's first. It replaces 370 to 375, which weren't released, and installs over them: your data stays. Everything in 375 below is in it.

**Changed**
- **The Safe opens and locks.** A padlock swings open as the lock's page gives way and your files come up behind it. Locking, it swings shut and the lock closes in front of them. The fingerprint prompt waits until the padlock has shut; it used to cover the page the moment you tapped **Lock now**. The Safe's own steps ("Unlocking…", the PIN again after a wrong one) give way to each other too.
- **The same for what else opens.** Your cloud opens behind the last sign-in step, Files behind Android's permission, the hub's Browsers page behind Start. Switching accounts glides to the other account's page.
- **The app lock** lifts off once you unlock, and you can use Qefto under it from the first moment. Locking still covers everything at once.
- **What comes while you look unfolds, and folds away when it goes:** the hub's devices, a broadcast's viewers and files, shared texts, files being sent. They popped in and out.
- **Parts that changed in one frame:** the card on top of Albums (Sort photos, how far it is, Sort now), Broadcast → Watch, joining a broadcast, Backup's card with Stop all, what Download found, "Nothing here" and "No matches" in lists, and You's connection problem with Reconnect.

**Fixed**
- **Qefto closed while you looked at cloud photos and deleted others.** Each photo that has to be fetched starts the background service that keeps transfers going, and the last one to finish stopped it. If you opened the next photo in that same moment, its start was lost, and Android closes an app for that. The service now stays when another start is on its way. Downloads in Media and copying, moving or deleting files on the phone had the same gap; both are closed.
- **Join again needed two taps in a browser, and the hub page could come without its design.** Not your phone's memory: the hub. Leaving a broadcast cut the browser's connection before the answer, and what was left over from it spoiled the next request, so Join again said "Can't reach the host", or the hub page came without its stylesheet. Now leaving is answered, and nothing is left over from any request.
- **A page or file could fail now and then in a browser.** When the browser already had the hub's files, each "nothing new" answer carried a few bytes too many, and at a bad moment they broke the next request.
- **"Pair this browser first" after leaving,** though the browser was paired. The page now says "You left". A broadcast left in one tab also plays on in another, and someone the host removes is told so.
- **Very long transfers in the background.** Android gives this kind of service six hours a day while Qefto isn't on screen, and closes an app that doesn't stop in time. The cloud's service and the one for files on the phone now stop when Android says so. The transfer goes on for as long as Android leaves Qefto running, but its notification goes.
- **The Safe's files can't be captured while they leave the screen either.** The block on screenshots ended the moment you locked it or went Back, with the files still sliding away. If the Safe locks while Qefto is in the background, you come back to the lock at once, without the motion.

**Test this**
- **You → About** reads `2.1.0 (376)`.
- Cloud → Safe: unlock it with your fingerprint, then with the PIN or password. Its settings → **Lock now**: the padlock shuts, then the fingerprint prompt comes. Type a wrong PIN once.
- Lock Qefto (You → App lock) and unlock it. With two accounts, switch between them on the Cloud tab.
- Broadcast in a browser: leave with the button at the top right and tap **Join again**, five times in a row; one tap each time. Then leave, open the hub page and look at its design.
- Hub: connect a second phone or a browser while you look at the hub's page, then end it. Clipboard: send a text and remove it.
- Cloud → Photos: delete ten or so photos, and while they go, open others and swipe quickly from one to the next. Pick photos you haven't opened before, so they have to be fetched. Go back and open more, for a minute.
- The same while a folder backup or an upload runs.
- What was in 375, if you haven't tried it yet: its **Test this**, below.

## 2.1.0 (375) · 2026-12-23 · replaced by 376

Your three picks after 374, and the photo that stayed on screen when you went back twice quickly. It replaces 370 to 374, which weren't released, and installs over them: your data stays.

**Changed**
- **Queue is always in reach.** While anything in a playlist or channel is chosen, a bar stands in the tab bar's place: "300 chosen" over "MP4, best quality", with **Queue** at the end. Tap its words for the format, the quality and when to start. **×** clears the picks and brings the tab bar back, and so does queueing.
- **More than 300 videos.** At the end of a list that goes on, **Load the next 300** reads the next ones and ticks them. It says how many have come, and **Stop here** keeps those. yt-dlp has to go past the earlier ones again, so the next ones take a few seconds longer each time.
- **Every folder is in Custom path.** It stopped at the first 30. The list makes only the rows you see, and going back up returns to the spot you left. On a small screen, sideways, or with large text, the path field scrolls away with the folders, so there's room for them.

**Fixed**
- **A photo stayed on the next page for a moment** when you closed it and went back again at once. It's drawn over the whole app, and it kept shrinking into the spot where its tile had been. It leaves together with its page now, in Files and in the cloud.
- **The tab bar could come back over a bar** (Send, a selection, and now Queue) when the page you had just left finished moving away.

**Test this**
- **You → About** reads `2.1.0 (375)`.
- Files → Images, or Cloud → Photos: open a photo, then go back twice, as fast as you can. Try it a little slower too, and by pulling the photo down and then going back.
- Media → Download → Playlist → your channel link → Analyze. The bar comes with the first videos; Queue answers once the list is read. Tap the bar's words and change the format: the line under "300 chosen" follows.
- Tap ×, then tick two videos, then switch to Library and back.
- Scroll to the end: Show 50 more, then **Load the next 300**. Try **Stop here** half way, and load again.
- Queue them: the app goes to Queue and the tab bar is back.
- You → Settings → Media → Change folder → Custom path → Phone storage: scroll to the last folder, open one, and go back up. Turn the phone sideways there.

## 2.1.0 (374) · 2026-12-23 · replaced by 375

Your list after testing 373, the app lock fix kept from last time, and the three TalkBack fixes. It replaces 370 to 373, which weren't released, and installs over them: your data stays. What was found, and four choices waiting for you: `docs/redesign/374-report/`.

**Changed**
- **A channel's 300 videos.** The page makes only the rows on your screen, about ten, instead of all 300 with their pictures. It shows 50 at first and **Show 50 more** at the end; the ones not shown are chosen too, and it says how many.
- **The first videos show while the rest is still being read,** with "60 so far…" and **Stop here**, which keeps what has come. Before, nothing showed until all 300 were read.
- **The tick** on those rows is Qefto's round one, as in Free up space and Send to.
- **Main buttons at night** are in the theme's colour: gold in Jade, green in Orchid and Radar, pink in Cobalt, cyan in Espresso. They were off-white since rc15. The hub's web pages follow, and so does **Play now** in the player, which was white in every theme.
- **The day and night icon** in "Change the app icon with day and night?" goes round without a break: night comes over day, then day over night, always from the same corner.

**Fixed**
- **The tab bar's pill** flew off both ends of the screen when a page was slow. It now lands on its tab however slow the page is.
- **Queueing or cancelling a long playlist** froze the app: the whole queue was saved again for each video. It's saved once now, and not again every second while a download runs.
- **Lists in Share, Files and the cloud:** the foot of each row was cut off while the list faded in, then came back.
- **Share → Videos, Documents, Folders and the rest:** rows stand in while the list is read, instead of a bar that came and went.
- **Change folder and other pop-ups** shot up and stopped dead when a long list opened, and waited before they came down. They move at one pace both ways now, and so does everything that unfolds on a page.
- **Three more loops** had a seam: the mark and the sorting tiles in the welcome tour, and the arrows when you double-tap to skip in the player.
- **Sending or receiving hundreds of files:** Share made a row for each at once. It makes only what you see; Sending shows 20 and then 50 more at a time, with what's moving on top.
- **Selecting thousands of files** in Files, the cloud and the Library no longer gets slower with each one picked.
- **App lock:** with a hardware keyboard connected, Tab and Enter could reach and press buttons behind the lock screen, and a text field kept its cursor. Nothing behind it can be reached now.
- **The first-run privacy page, the welcome tour and the app lock with TalkBack:** each was one button. Now they read line by line, and the tour says which page you're on.

**Test this**
- **You → About** reads `2.1.0 (374)`.
- Media → Download → Playlist → your channel link → Analyze. The first videos show early; scroll fast up and down, untick a few, tap Show 50 more, then switch tabs back and forth. The black pill stays in the bar.
- The same with **Stop here** half way.
- Queue 300 videos: the app goes to Queue at once. Then Cancel all from the progress mark.
- Hub → Share → Videos, Folders and Documents, and Files: rows come in whole.
- You → Settings → Media → Change folder → Custom path → Phone storage, and back up.
- You → choose Auto for day and night, and look at the icon in the question.
- Each night theme: Broadcast, Download and the pop-ups. Is any button still white?
- If you have a Bluetooth keyboard: lock Qefto, press Tab a few times and Enter. Only Unlock answers.
- With TalkBack on: the privacy page after a fresh install, the welcome tour, and the app lock.
- On a weak phone, if you can borrow one: the 300 videos again.

## 2.1.0 (373) · 2026-12-23 · replaced by 374

Your five points after testing 372, in two parts. Each part has its own **Test this**. It replaces 370, 371 and 372, which weren't released, and installs over them: your data stays.

### Part 1 · Keep Qefto connected, the screen share and the clipboard (your points 1, 3 and 4)

**Changed**
- **Keep Qefto connected (1)** names many phone makers now, then says which one yours is. Meizu, ZTE, nubia and Lenovo phones have their own steps too, and Black Shark has Xiaomi's.
- **The autostart step (1)** opens the maker's own autostart list and never App info. If your phone has moved that list, Qefto looks for it in the maker's own app. If there's none it may open, the step says what to search for and the button opens your phone's settings.
- **Checks (1):** on Xiaomi, Redmi and POCO phones the guide says whether Autostart is on, and whether Qefto is locked in recent apps, where the phone tells. Other makers don't show apps either one, so there a step is still ticked once you open or mark it.
- **Screen share (3):** Starting and Stopping show from your tap, with a sign that lights up outwards and goes out inwards like the hub's. The page stays in place, dimmed, and changes once when it's done. Stopping a broadcast of files looks the same.
- **Clipboard (4)** has Send to, in the app and in a browser. In the app it's the same list as on Send: Everyone, or the devices you tick. In a browser you pick Everyone or one device. A text for some is shown only to them and to its sender, and each text says who got it.

**Fixed**
- **Stopping the screen share (3)** froze the page twice for about a fifth of a second.

**Test this**
- You → Settings → Cloud → Keep Qefto connected → **Turn on Autostart** (its name depends on the phone): your phone's list opens, not App info. If it's still the wrong page, send me You → Troubleshooting log: it says which screen opened.
- On a Xiaomi phone: turn Autostart off and on there and come back. The step says "Your phone says it's off" or "on". The same for the lock in recent apps.
- Broadcast → Screen → Share my screen, then Stop, also from the notification. It says Starting and Stopping, nothing freezes, and the page changes once.
- Stop the share, then start another one straight away.
- Clipboard with two devices connected: send a text to one of them. The other one doesn't get it. Then the same from a browser, and once to Everyone.
- In a browser, pick a device in Clipboard and disconnect it: the page asks who gets it, and doesn't send to everyone instead.

### Part 2 · the hub's link, Change folder and the other places (your points 2 and 5, and your picks)

**Changed**
- **The hub's link (2):** one link, `qefto.local` if the hub has that name. A tap opens the others right under it: the address on this Wi-Fi, and the one on a VPN. Each has its own QR code and Copy. The hub says Starting until it knows its name, so nothing comes in later. If it can't have the name, the address simply stands there.
- **Change folder (5)** slides: Custom path comes in from the right, Back goes back to the left, and the folders do the same as you go into one or back up. The pop-up's top moves with it.
- **The folder list (5)** says "Phone storage" instead of "0", and an SD card has its name. The first row goes back up by one folder and says where you are, like "In Phone storage › Movies".
- **The Safe:** PIN, password and recovery key slide into each other's place. The same where you set up the Safe and where you unlock your cloud with its passphrase or recovery key.
- **Upload a folder:** the check for files already in your cloud and its answer are one pop-up now. It was two, and the first one was cut off.
- **Download, and its presets in Settings:** Bitrate gives way as Format takes the whole row, for a format that has none.
- **What comes and goes on a page** unfolds and folds: errors and warnings, Free up space's progress, the buttons of Photo albums, the hub port's "Back to 31125", what's being sent in Send files, the bar under Reconnect, "Reading files…" in Broadcast, a finished transfer's bar, and the steps of sharing to the cloud from another app.
- **Keep Qefto connected:** Allow fades into "Off for Qefto" once it's allowed.
- **The privacy page:** the full policy slides in and the short version back.
- **Clipboard (4)** is on phones that joined a hub too, with the same Send to. There you can take back your own texts. If the hub phone has an older Qefto, a text for some isn't sent, because that hub would show it to everyone; Qefto says so.

**Fixed**
- **LIVE (3)** can be read in the light themes: dark red instead of pale pink. Over a video its pill is darker, so a white picture doesn't wash it out.
- **The Safe:** after a wrong password, switching to the PIN said "Wrong PIN" though you hadn't typed one. The error goes when you switch.
- **qefto.local** answers as soon as it's shown. For its first two seconds it answered nobody.
- **With only a VPN on**, the hub no longer shows `qefto.local`, which can't be opened over a VPN.

**Test this**
- Start the hub a few times: the name is there the moment it's running, and nothing moves after that. Tap it: the addresses open under it. Open `qefto.local` on a computer straight away. Then once with your VPN on.
- With the hub running, open the QR code of the name and of an address with another phone's camera.
- You → Settings → Media → Change folder → Custom path: go into two folders, back up with the first row, then Back. Pick one with Use folder.
- Lock the Safe and switch between PIN, password and recovery key. Type a wrong one: the line unfolds.
- Upload a folder that has files already in your cloud.
- Download a song and change its format to FLAC or WAV and back.
- On a phone that joined another phone's hub: Share → Clipboard. Send a text to one device, one to everyone, and remove yours.
- Broadcast your screen in a light theme and look at LIVE.
- The same with Android's animations off: everything changes at once.

## 2.1.0 (372) · 2026-12-23 · replaced by 373

Your twelve points after testing 370, and tips and Playback, in four parts. Each part has its own **Test this**. It replaces 370 and 371, which weren't released, and installs over them: your data stays.

### Since 371

**Fixed**
- **The broadcast page in a browser:** a video's length and the CC mark on its picture are white in every theme. In the light themes they were dark on dark.
- **The guide** says what Free up space does now: files of any kind, with a tick for each. It still said photos and videos only.

**Test this**
- Open a broadcast in a browser with a light theme: the length on each picture is easy to read.

### Part 1 · the player and the small jumps (your points 1, 2, 3, 5, 12 and 14)

**Fixed**
- **Play at a video's end (12):** while Up next counts down, Play starts the same video again and closes the card. It went on to the next video. It's the same after you tap Cancel, and from the notification, the song bar, the pop-out window and a headset. Play now, Next and the countdown still go on to the next one.
- **Next at a video's end** plays the next video. From the player's own button, the notification or a headset it opened it paused.
- **The squeezed picture under Up next (12):** as a video ends, Android's player lets go of it and says its size is 0 × 0, and Qefto then drew it as if it were 16:9. It keeps its own shape now, in the player and in the song bar.
- **Delete progress (1):** deleting from the cloud shows its window at once, at 0 of N. Deleting on the phone shows it too, unless it's over in a blink.
- **Folder backup (2):** turning a folder on or off no longer shakes the page. The status always takes the same height, and the Wi-Fi and charging switches unfold and fold. With two accounts, a folder's row stays as tall when its account's photo comes in.
- **Values at the end of a row (3)**, like the theme's name in You: a new one appears where it stands, not a little to the left first. The same for the hub's switch, and the profile button's width follows its words.
- **Unlock with fingerprint (5):** "Ask for both" unfolds and folds, and the pop-up's top moves with it.

**Changed**
- **Playback (14):** the options on top stand two by two, as wide as the cards under them, and "Open in another app" is "Open in…". With three options the last one takes the row. At a large text size they stand in one column, so no word is cut. In a light theme an option that's off has an outline, like the other chips there.
- **Pop-ups with the phone sideways:** the cards keep clear of the grab bar, and there's less empty space over the title.

**Test this**
- Play the first of two videos to its end. While Up next counts, tap Play: the same video starts again and the card goes. Let it end again and tap Cancel, then Play: again the same one. Then once more with Play now, and once letting the countdown run out: the next one plays.
- The same from the notification and from the pop-out window's Play button.
- Do it with a video that isn't 16:9 (one filmed upright, or a very wide one): the picture keeps its shape under the card.
- Delete a few files from the cloud: the window opens at once with "0 / N". Delete one small photo on the phone: no window flashes up. Delete a big folder there: it shows.
- You → Settings → Cloud → Folder backup: turn the first folder on and off a few times, and watch while it starts, backs up and finishes. Nothing jumps. If you use two accounts, turn on a second folder too.
- You: change the theme and look at the name at the end of the row.
- The Safe's settings: Unlock with fingerprint on and off.
- ⋯ in the player, upright and in full screen, for a video and for a song. Then again with your phone's largest text size.

### Part 2 · tips (your points 13 and 6)

**Changed**
- **Tips come at once (13):** there's no wait before a tip any more. From the moment one is due, the page takes no taps or swipes, so what the tip points at can't move away. After you switch sides, it comes as the turn ends. If the thing it points at doesn't show up within 0.7 seconds, the page works again.
- **All of them in one go:** on a first start, "Turn Qefto's sides" is the first step of the walk, then the side's own steps, then any other tip on that page.
- **Only the buttons close a tip:** Got it, Next and Skip. A tap beside a tip closes nothing, and Got it (or Next) lights up for half a second. Back does nothing either, because a swipe from the screen's edge counts as Back. The buttons work once the tip is fully there, so a tap already on its way can't press Got it.
- **The same tip everywhere:** the tips for Folder backup, Free up space and Albums dim the page too now. They have no ✕ and don't go by themselves.
- **Motion:** a tip grows out of what it points at, the lit spot slides to the next one, and the tip shrinks back into it at the end. With Android's animations off, it just appears.
- **The daily tip card** comes without a wait, and only its buttons close it: no swipe, no timer. The page behind it keeps working. It doesn't come when you open Qefto from a shared link or a notification.
- **Show the walks again** (You → Tips) starts with "Turn Qefto's sides" too, so you can see the whole first start without clearing Qefto's data.
- With large text, a tip shows all its words. If the screen is too short for them, they scroll above the buttons.

**Fixed**
- **See-through at Basic (6):** the daily tip card is solid in every theme and at every effects level. With nothing blurred (Basic effects, Android 11, or Live blur off), the tab bar, the mini player and the bars for picking and sending files are solid too in Linen, Matcha and Murano, where the page showed through them.
- A walk that was cut off, because Qefto was closed or a notification opened another page, comes again instead of counting as seen.

**Test this**
- You → Tips → Show the walks again, close You, and tap and swipe the page straight away: nothing moves, the tip is there, and it only goes with its buttons. Tap beside it: Got it (or Next) lights up. Swipe Back: nothing.
- Go through all the steps, then switch to Hub, Cloud and Files: each walk comes as the turn ends. Swipe while the page is still turning.
- For the real first start (this signs you out of Cloud and removes your settings), clear Qefto's data. Answer Android's notification question with the first tip under it.
- The Folder backup, Free up space and Albums tips show once each, so you only see them where you haven't yet, or after clearing the data.
- The daily card comes at most once a day. Swipe it, leave it alone for a minute, and use the page behind it: it stays until you tap ✕, Never show or Guide.
- You → Style → Effects → Basic, in Linen, Matcha or Murano: scroll a list under the tab bar and pick a few files. Nothing shows through.
- Android's "Remove animations" on: tips appear and go at once, and a tap beside one still lights up the button.

### Part 3 · the hub (your points 9, 10 and 11)

**Fixed**
- **An installed app arrives in a browser as the app (10).** Qefto makes a copy of the app to send it, and deleted that copy as soon as the browser said yes. Save file then saved an error message as a small JSON file. The copy stays now until it has been read to its end and for five minutes after, or until the offer ends. After that the hub's page shows "Saved" without the Save file button.
- **"Sent" is said once the file is there.** For a browser that means saved, not accepted. Until someone taps Save file there, Share says "Waiting for Firefox to tap Save file", then "Firefox is saving it" with its progress.
- **App to app:** a connection that breaks near the end goes on where it stopped, and only the last step runs again if saving fails. The same app sent twice in a row no longer shares one file. Copies left behind when Qefto was closed are cleared when it starts.
- **Stop while receiving** on a phone that joined a hub stops the download and tells the sender. It went on in the background before.
- **Stop no longer freezes the page (11).** The hub closes in the background. The same goes for Stop in Settings › Hub, in the notification and in the hub's window, and for a new port.
- **No wrong Wi-Fi advice on Start (11).** "Join Wi-Fi…" and the Not on Wi-Fi card come only after the hub has looked for an address. A hub with another problem, like a port that's in use, says that.
- **A new port:** the new hub waits until the old one is closed. Before, the old one could delete the new one's files.

**Changed**
- **Starting and Stopping (11)** show at the tap. The hub's sign lights up from the dot outwards while it starts and goes out from the edge inwards while it stops. The rest of the page stays as it is, dimmed, and changes once, when the hub is on or off. You can tap Stop while it starts. The light that swept over the card on Start is gone; the sign shows it now.
- **The other Start buttons** (Broadcast, Clipboard, Browser setup, Remote access) say "Starting…" too, and why if the hub can't start.
- **Send to (9)** is one line, "Everyone · 3 devices". Tap it for the list: Everyone (also devices that join later), then Qefto phones, then browsers, by name, each with a round tick. Unticking one keeps the others. With nobody ticked, Send is off; it went to everyone before. A device that leaves goes from the list, and if it was the only one ticked, nobody is.
- "Send with Qefto" in Android's share sheet lists devices in the same order. It still has its buttons and still means everyone when none is picked.

**Test this**
- Share an installed app with a browser: accept there, wait ten seconds, then tap Save file. The app is saved with its full size and installs. On the phone, the line goes from waiting to saving to sent.
- The same with two browsers, and saving in only one of them: the other one keeps waiting. Then Stop on the phone.
- Send an app to a Qefto phone, then the same app again straight away. Try it once more and turn Wi-Fi off and on near the end.
- Start the hub: "Starting…" shows at the tap, the sign's waves light up outwards, and no Wi-Fi advice flashes by. Stop: "Stopping…" at once, and the page scrolls meanwhile.
- Stop from the notification, from Settings › Hub and from the hub's window (hold the Hub mark). Change the port with a browser connected: the hub comes back on the new one.
- Start and Stop quickly one after the other, a few times. It ends as your last tap says.
- Start without Wi-Fi: the advice comes after the start.
- Send to with a phone and two browsers: untick one, untick all, tick Everyone. Let a browser leave while the list is open.
- Android's "Remove animations" on: the sign changes colour only.

### Part 4 · Free up space and the web broadcast (your points 4, 7 and 8)

**Changed**
- **Free up space (4)** lists every file it found, largest first, each with a round tick, its folder, its size and a small picture (photos, videos and apps). Untick what should stay on your phone. The title, the count and the red button follow the ticks, and with nothing ticked Delete is off. The five largest show first, then **Show all N files**. The title and the buttons stay where they are while the list scrolls. A long name keeps its ending.
- **The broadcast in a browser (7):** no Up next beside the video and no select button. The list is called "All videos", or "All files" if there are songs in it. At a video's end the next one still plays, and Repeat and Shuffle are in the player's settings menu.

**Fixed**
- **The search bar on that page (8)** is one piece in every theme. In the named themes the field drew a second box inside the bar.
- **Moving a folder into the Safe** leaves no empty folders on the phone. Qefto looked for them before the last files were gone. A folder that still has a file in it stays, also when that file is a hidden one.

**Test this**
- You → Settings → Cloud → Free up space: untick two files, look at the title and the red button, then Show all, scroll to the end and untick one more. Delete. The unticked files are still on the phone. Then Bring back.
- The same page again: Cancel deletes nothing. Untick All files: Delete is off.
- Watch a broadcast in a browser on a computer and on a phone: no Up next, no select button. Let a video end: the next one plays. Turn on Repeat and Shuffle in the settings menu.
- Search on that page in a few themes (You → Style, while the page is open).
- Files: move a folder with a few folders inside into the Safe. The folder is gone from the phone when the last file is in.

## 2.1.0 · 2026-12-22 · final, waiting for your test

The app of 2.1.0-rc17 with two corrections, under its final version number (build 370; 369, which you tested, had the first one only). If your test finds nothing, this same APK is the one to release. Everything new since PRISM 2.0.0 is in `release_note.md`.

**Fixed**
- **Privacy policy:** six lines still sent you to the old Settings tabs ("Cloud → Settings"); they say You → Settings now. Only the directions changed, so Qefto doesn't ask you to agree again.
- **A stray tap no longer makes a first-run tip vanish** (370). The first tip ("Turn Qefto's sides") already took taps for half a second before it was drawn, so a tap in that moment closed it for good; the walk through each side could be closed the same way as it came up. Now taps do nothing while a tip fades in, its own buttons work as soon as it's in, and a tap on the empty space round it (for the walk, Back too) closes it half a second later. From a tip's first sight that's about 0.8 seconds in all.
- **Tips wait for the keyboard** (370): a tap in the link box just before the walk began left its tip hidden behind the keyboard. It comes once the keyboard closes.

**Test this**
- It installs over 369, and your data stays. You → About Qefto says 2.1.0 (370).
- **Tips:** the first tip needs a fresh start (clear Qefto's data or reinstall: that signs you out of Cloud and removes your settings). Agree to the privacy policy, then tap about on the page as the tip comes: it stays. Wait a second and tap the empty space: it closes. The same for the walk after it, which you can see without a fresh start: You → Tips → Show the walks again.
- The same walk, but tap the link box right after closing You: the tip comes once the keyboard is gone.
- You → About Qefto → Privacy: the directions for folder backup, accounts, albums and what the player remembers lead to the right place.
- Everything under 2.1.0-rc17 below: each of its four parts has a **Test this**.
- One round of the everyday things: download a video, play it, upload to and open from Cloud, a folder backup, send a file over the Hub to a phone and to a browser, the Safe, app lock.

## 2.1.0-rc17 · 2026-12-22 · test build

The checkup's four parts in one build. Each part has its own **Test this**.

### Part 1 · safer and lighter on memory (the checkup, `docs/redesign/CHECKUP-2.1.0.md`)

**Fixed**
- **A possible crash in Cloud:** opening or scrolling a Cloud page at the very moment an upload finished could close Qefto. The pages now read a finished copy of your cloud's list that nothing changes underneath.
- **The Safe's saved list:** locking the Safe in the instant its list was being saved could have stored that list (the files' names and their keys) under a blank key. It would have sat in Qefto's private storage, which other apps can't open, and needed very unlucky timing. A save now holds the right key until it's done, or doesn't happen, and a list stored that way is replaced the next time you unlock the Safe.
- App icons in Files › Apps were never let go once shown.

**Lighter**
- **Cloud's list** is kept in its own encrypted file, written piece by piece and at most every few seconds. With 10,000 files a save uses about 12 MB of passing memory instead of 110, opening the cloud 18 MB instead of 95, and the copy that stayed in memory (6 MB) is gone. It moves over by itself the first time you open Cloud.
- **Pictures** keep what suits the phone: as before with 8 GB of memory, about a quarter of that with 2 GB. When you leave Qefto most of them are given back, and all of them when Android runs short.
- **Previews** are made as big as the tile, cover or row they're drawn in on your screen, not one size for every phone: about a quarter of the memory on a 720p phone.
- **Videos from the cloud or a hub** keep at most 32 to 96 MB ready, by phone (it was up to 144 MB on every phone).

**Smoother**
- Cloud photos and song covers are no longer decoded on the thread that draws the screen, and Files makes a few previews at a time, not dozens.
- Folders in a big cloud open, count, move and delete without going through every file you have.

**In the log** (You → Troubleshooting log): how much memory Qefto uses and the phone has left, and why Android last closed Qefto. The privacy policy says so.

**Test this**
- Cloud: open it (the first time after the update it moves its list over): everything is there. Close Qefto fully and open it again: still there, at once.
- While a few files upload, scroll through Cloud, its photos and folders: nothing closes or jumps.
- The Safe: unlock, add a file, lock it straight away, unlock again: the file is there.
- Photos in Files and Cloud, album covers and Continue watching: as sharp as before on your phone. **Tell me if any look soft.**
- Leave Qefto for another app and come back: the pictures on screen are still there.
- On the Samsung: use it for a few minutes (Files' photos, Cloud, a cloud video), then You → Troubleshooting log → share it with me.

### Part 2 · smoother (the checkup)

**Smoother**
- **Effects · Balanced** blurs a page under the top bar once instead of four times while you scroll, and the soft edges in pop-ups once instead of three times. It looks nearly the same: words fade a little more than they blur. High keeps every step, and Basic is unchanged.
- **Auto starts at Balanced**, not High, on phones whose maker doesn't declare a performance class to Android. It still goes up to High by itself after a minute or two of smooth use, and remembers that for the next start.
- **Photos in Files and Cloud** are sorted into days once when they change. It was done twice each time you picked a photo or a bar came or went.

**Lighter**
- **The page's weave:** only the theme on screen keeps its picture, at your screen's own size. The day and night ones were both kept, 4 MB each: now 2 MB in all on a 720p phone, about 3.6 on most 1080p ones, 4 on sharper ones. It looks the same.

**Fixed**
- Picking a theme could show the last theme's weave on the new page for a moment.
- You → Style: Balanced's description now says what it does ("One light blur under the top bar, none behind its buttons; light and shadows stay still").

**Test this**
- You → Style → Effects → **Balanced**: scroll a long page in Files or Cloud. It goes soft and fades under the top bar, much as at High. Open a pop-up with a long list and scroll it: its edges fade out, nothing is cut off. Switch between High and Balanced: does Balanced look good enough to you?
- **Auto** after the update: its title may say Auto · Balanced; it should reach High on a fast phone after a few minutes of use.
- Tap day/night in the top bar a few times, and pick another theme: the weave may come a blink after the colours, never the wrong one.
- Files → Images and Cloud → Photos with many photos: the days are right, holding and sweeping to select is smooth, and Back returns you to where you were in the grid.

### Part 3 · app design (the checkup): your picks

**Your three notes**
- **Joining a hub:** Screenshot and Type it instead have icons, as Scan QR code has. Type it instead unfolds the name, the code and Connect smoothly, and its button fades out while Screenshot takes the middle. On a small phone with large text the two stand one under the other, so both keep their icon.
- **Sides with three tabs (Media, Hub, Cloud):** the tab bar is shorter and in the middle, with its tabs about as far apart as the four on Files, in both bars (Glass and Meniscus). Going to Files it widens smoothly. With larger text it grows, so a name isn't cut.
- **The sort list** slides up from the bottom of the screen, like every other pop-up in Qefto. It already did: the demo's picture was cut close around it, which made it look like a window in the middle.

**New**
- **One Settings page** for the whole app: You (top right) → Settings. Media, Hub, Cloud and Files are behind one switch, and it opens on the side you're on. Back, or the lit tab, returns to where you were. The Settings tab is gone from every side.
- **Folders have one sort button** ("Date ↓") that opens the choices, and the folder's buttons stay in one row.
- **File lists are one card with thin lines**, so about a quarter more files fit on a screen: folders, search, Large files, duplicates, sending, and choosing a folder.

**Clearer**
- Joining a hub starts with the scan; typing the name and code opens when you want it.
- Pickers (Video format, Sort by…) have an outline by day, as text fields do.
- The Library's search shows a magnifier. The Cloud's first tab is called Cloud.
- "No duplicates" is said once. The notice stays for Look again.
- The Safe's card says "fingerprint" only when it's on. The tip says "Backup is on" in place of "All set!". No "Folder" under every folder when you choose one.
- The first time a video goes full screen, the buttons wait until the swipe hint has gone. A tap ends it.
- Photo pages have the same room above their buttons as other pages, and the Meniscus ball has no coloured glow by day.

**On small phones**
- The chosen tab's name is whole, or its icon stands alone. Words on buttons are never cut: the icon goes first.
- On screens under 700 dp tall the top bar and titles are smaller.

**Lighter**
- **Effects · Basic** has a plain page without the weave, and gives its memory back. The hub's pages in a browser keep theirs.

**Not changed (your no):** Light's grey text, the night textures' strength.

**Test this**
- You → Settings from each side: it opens on that side's settings. Switch between the four, then go back: you're on the tab you left.
- Turn from Media to Files and back, with the Glass bar and with the Meniscus bar: the bar widens and shortens smoothly. Is three tabs' width right for you?
- Hub: tap Type it instead. The form should unfold in one smooth move.
- A folder in Files and in Cloud: tap the sort button; the list comes up from the bottom. Scroll a long folder and hold to select a few files.
- You → Style → Effects → Basic: the page turns plain. Balanced brings the weave back.
- The first full-screen video after a fresh install: the hint shows alone, then the buttons.

### Part 4 · web pages and cleanup (the checkup): your picks

**The hub's web pages** (what a browser opens from Local Hub), all eleven you picked
- **Pairing page:** the rings, the line of light and the grey full stop are gone. On a computer the logo is on top, "Your local hub" right under it and the text under that, all in the middle, as you marked it. A phone keeps the logo at the right of the words.
- **Dark** is a flat page with solid cards, tabs, fields and buttons, in the app's own Dark colours; the chosen tab is off-white with dark words. The player page has the flat page and solid main buttons too, and keeps its glass.
- **The "Not encrypted" note** is no longer covered: a message about a waiting file sits above it, and slides down once the note has gone.
- **Plain words:** "Send" in place of "Create offer", "Checked" in place of "Verified by host", "Check again" in place of "Verify bytes".
- **On touch screens** buttons, tabs, fields and the × are big enough for a finger. With a mouse nothing changes.
- Titles' letters don't touch any more.

**Fixed**
- The recipient list shows its arrow again in Light and in the themes.
- Clipboard: the form and the first item no longer touch.
- The Broadcast card's icon starts where its words do, and its dot is one colour while a broadcast is on.

**Cleanup, nothing to see:** code that nothing used any more is out: eleven leftovers, everything that drew light cards on dark pages (no theme has had them since rc15), and settings on buttons and pages that no longer did anything. Media3 is written down as 1.9.0, the version Qefto already shipped with.

**Test this**
- Local Hub on, then open its address on a computer: the logo is above "Your local hub", with the text under it. Try Light, Dark and a theme (Cobalt's title takes two lines).
- The same address on a phone: pairing fits without scrolling, and the logo is at the right, as before.
- Pair, then from another device send this browser a file while the "Not encrypted" note shows: both can be read, and the message comes down after the note.
- Send, Receive and Clipboard on a phone: Copy, Open, Save and Check again are easy to hit. Check again on a received file says it's the same file.
- Send: the recipient list has its arrow, in Light and in a theme.
- Start a broadcast: the dot on the Broadcast card is one colour.
- In the app nothing should look or feel different from the cleanup. If a card, a pop-up, a button or a night theme's colours look off anywhere, tell me where.

## 2.1.0-rc16 · 2026-12-21 · test build

**Every choice filled with the theme's colour (your screenshots of You → Style: "why some new option's selection ui are different? There's only white border … make them all same")**
- **You → Style:** the chosen Motion (Classic, Calm, Crisp), Tab bar (Glass, Meniscus) and Effects (Auto, High, Balanced, Basic) are now filled with the theme's colour, with dark words, like every other chip (Lock after, a player's speed). They had only a white ring round them. The others look like the other chips too.
- **Themes and App icon:** a picture can't be filled, so the chosen theme preview and the app icon in use now sit a little smaller on a plate of the theme's colour, in place of the white ring. The theme's own check stays in its corner.
- Jade keeps its darker cards (your word after rc15).

**Test this**
- You → Style in a night theme and a day theme: the chosen Motion, Tab bar and Effects are filled with the theme's colour; tap another and the fill moves to it.
- You → Themes: the chosen day and night themes sit on a plate of the theme's colour; App icon: the icon in use does too.

## 2.1.0-rc15 · 2026-12-21 · test build

**The side picker (your recording and words after rc14: "fix the mistouch of sides switching … the side option showing animation was a little bit faster before, now it feels slow and sloppy")**
- Holding the logo and letting go without sliding no longer switches sides. Your thumb was still on the logo when the picker opened, and the piece under it counted as chosen, so letting go picked it: a side you didn't want, or the picker flashing open and shut when it was the side you were on. Now your finger picks nothing until the picker is fully open and you then slide it on purpose. Let go without sliding and the picker stays open: tap a side, slide to one, or tap outside (or Back) to close it.
- Sliding onto a side and letting go still picks it, once the picker is open. A slide made while it's still flying out doesn't count.
- The picker opens and folds about as quickly as before rc12 again: open in about a quarter of a second (it took nearly half a second since rc12), folded in about a fifth. It still settles without bouncing.

**You → About's icon (your screenshot: "left side of its head it cut")**
- The person's head is whole again. The card's tappable row was cut to a pill shape, and on a row with two lines the pill's round end clipped the top left of the icon. The row isn't cut any more, and pressing it looks the same.

**Test this**
- Hold the logo and keep your thumb still until the picker is open, then let go: nothing changes and the picker stays open. Try it from each side, with your thumb on different parts of the logo. Then tap a side: it switches.
- Hold the logo, wait for it to open, slide onto another side and let go: that side. Slide onto the side you're on and let go: the picker folds.
- Hold the logo and let go at once, while it's still flying out: it stays open and nothing changes.
- Open and close the picker a few times: about as quick as rc11, with no bounce.
- You → About: the icon's head is a whole circle, in a day theme and a night theme.

**Calmer night themes (your words after rc14: the night sets' light cards and bright colours "hurt the eyes in a dark environment"; you chose "Unslop with the darker Cobalt page (unslop strict)"). Part 2 of 3: the colours and the controls; part 3 checks every screen and the hub's pages**
- **No more light cards at night.** In Orchid, Cobalt, Espresso, Radar and Jade a card is now one step lighter than the page (Jade's a step darker, see below), in the page's own colour, with a faint edge. Buttons, fields, chips and icon circles are one step lighter again. Nothing is see-through and nothing casts a shadow; depth comes from those steps.
- **The bright colour is calmer and kept for what's chosen.** Each set keeps its colour but softer and lighter (Orchid's lime, Cobalt's pink, Espresso's cyan, Radar's green, Jade's yellow): the lit tab, a switch that's on, a chosen chip, the lit option of a two-way switch, a progress bar. Their dark words on it read easily.
- **The main button is off-white with dark words** (Start hub, Save, the round + button, a dialog's main answer), in the five sets and in Dark. By day nothing changes.
- **Cobalt is now ink navy** (near-black with a blue tint) with the soft pink, as in the demo. Its weave was re-tuned for the darker page, its launch screen and app icon follow it (the icon keeps its ice tile, its mark is the navy now). The theme list calls the moods "Ink navy, soft pink spark", "Plum night and a soft lime", "Espresso and a soft cyan", "Midnight navy and soft green" and "Deep jade and soft gold"; the names stay.
- **Dark's cards and buttons are solid** (the weave no longer shows through them), with the same faint edge and no shadow. Its colours are as they were.
- **The tab bars at night** are a solid step above the page with a faint edge: the Glass bar keeps its soft shadow, the drop bar (Espresso, Jade) loses the glow under the ball. The tabs you're not on are a little brighter.
- **Every word reads.** Every text colour, the quieter grey words and the green, amber and red notes included, reads 4.5:1 or better on the page, on a card and on a button. Jade's page is a mid green, so its cards are a step darker than the page instead of lighter: lighter cards would have turned all its words and notes pale, its error pink almost the colour of ordinary text. Now they keep their colours and read better than on the page. Its warning colour is amber now (its peach sat too close to its error pink).
- A risky button at night (Delete, Sign out) is a normal button with red words and a red edge; a red tint under the words made them harder to read.
- The opening of each night theme still ends on its app icon in the icon's colours.

**Test this (calmer night, part 2)**
- Pick each night theme (Orchid, Cobalt, Espresso, Radar, Jade, then Dark) and look at Files → Browse and Hub in a dark room: cards a little lighter than the page, buttons a little lighter again, a thin faint edge round them, no light cards, nothing glowing. Compare with the demo's Unslop look.
- The main buttons (Start hub, the round + in Share → Receive, a dialog's main answer) are off-white with dark words; the lit tab, switches that are on and chosen chips are the softer colour.
- Read the small grey words on a card and inside a button in Jade and Espresso: still clear. In Jade, say whether the darker cards look right to you (the other way, lighter cards, made its text pale).
- Cobalt: ink navy page, the launch screen the same navy, the app icon (if you use Cobalt's) an ice tile with a navy mark.
- Dark: cards solid (no weave through them), buttons too. Light and the day themes look exactly as before.

**Calmer night themes, part 3 of 3: every screen, the pop-ups and the hub's pages**
- **Pop-ups are solid at night too.** Menus, dialogs, pickers and the You sheet were dark glass: a black film over the blurred app, made thicker wherever something bright was behind it. In the five sets and Dark they're now a solid step above the page with the same faint edge as the cards, so they look the same over a bright video or a dark page. The app behind is still blurred and shaded. What's on them matches the page: buttons, fields and chips a step lighter again, the chosen chip in the softer colour, the main answer off-white. By day pop-ups stay glass.
- **The other main buttons are off-white at night too:** Done on the Qefto keyboard (where you type a passphrase), the big play button on the song screen, and the two centre pictures of the welcome tour.
- **Quiet circles at night:** your account's initials (top right and in You) and the cloud mark on Cloud's big card are a quiet circle with light letters, not the bright colour, which stays for what's chosen.
- A field's grey hint ("Paste a video link", "Find an app") is a little brighter at night so it reads on the field.
- **The hub's web pages:** in Orchid, Cobalt, Espresso, Radar and Jade the main buttons (Connect to Qefto, the broadcast page's buttons) are off-white with dark words, like the app. Cards, the header and the tabs were already solid steps, and the lit tab keeps the softer colour. With plain Dark the pages keep their own dark look, as before.
- Every side's tabs, the theme list and its grow card were checked in all six night themes: no light or see-through cards left.

**Test this (calmer night, part 3)**
- At night (each of the five sets and Dark), open a pop-up over a video and over a page: Playback (⋯ on the song screen), a menu (⋯ on a file), You, Themes. Solid, a step lighter than the page, a faint edge, no dark glass, and the same over the video as over the page. Chips, fields and the main answer as on the page.
- A day theme: pop-ups are glass as before.
- Signed in to Cloud, at night: your initials (top right, You) and the cloud mark on Cloud's big card are quiet circles with light letters.
- Type a passphrase with the Qefto keyboard at night: Done is off-white with dark words. Play a song: the big play button is off-white.
- Media → Download at night: the link field's hint reads easily.
- The hub's page on a computer or another phone, in Cobalt and Jade: Connect to Qefto is off-white; Cobalt's page is the navy.

## 2.1.0-rc14 · 2026-12-21 · test build

**The player (your recording and screenshot after rc13)**
- Back (or ×) from a video no longer flashes the song screen. Closing stopped the player first, and for a split second it read the stopped video as a song while the window was still leaving. Now the screen keeps showing the video, and the time bar keeps its place, until the window is gone.
- Opening ⋯ on a sideways video no longer shows the page underneath (the Library's back button, "items", "Name") in the strip beside the picture, with ambient mode on or off. The player's window was see-through, left over from the floating video box that went in rc11, so the page you came from showed wherever the player let it. The window is solid black now. The page underneath also stops drawing while a video plays, which saves a little battery.

**Cloud → Backup: one card, every waiting file, slimmer (your words: "merge Transfers and Backing up … show all pending back up files too as a list, with a stop icon")**
- **One card.** "Backing up" and "Transfers" are now one card. It says **Backing up** while folder backup runs (with "9 uploaded · 2 to go"), **Transfers** for uploads and downloads you started yourself, and **Automatic backup** with its last check when nothing is moving. It has one bar, the bytes ("858 MB of 0.94 GB"), the speed and time left, **Stop all** and Telegram's notes. The bytes and the time left now count the files still to start, not only the one going.
- **Every waiting file.** Under **Waiting** you now see every file the backup still has to send, each with its size and a red square **Stop**, not only the file going now (under **Now**). Stop on a waiting file skips it this time round. Like Stop on the running file, it isn't forgotten: the next check (every hour, a new file, or Back up now) tries it again.
- **Slimmer.** The cards have less padding (12 dp top and bottom) and closer lines, the backup's mark is smaller, and waiting rows sit closer together.

**Tips (your screenshot of the Queue tip over the side picker)**
- A tip that was about to show no longer appears after you've gone somewhere else. It waits while the side picker, a pop-up, the hub's or the tasks' window, a theme change, You or the photo viewer is open, then checks again before it shows. One already showing hides while one of those is open and comes back after.
- The spotlight now cuts out the tab or card as it's drawn. A spot measured in the middle of a move (a side turning, a tab growing into its pill) kept that smaller size, so you saw a small circle under a bigger tab. A tip now measures its spot again until it stops moving.

**Media → Settings → Change folder (your words: "Both does the same thing, so remove pick a folder option")**
- **Pick a folder** is gone. **Downloads / Qefto** and **Custom path** are left. If you picked a folder with it before, Qefto still saves there, and it shows ticked in the list until you choose another.
- In Custom path, choosing the top of internal storage (or of an SD card) now saves into a new **Qefto** folder there, made when you tap Use folder. Before, files landed loose at the top. The sheet says so before you tap. A folder you go into or type (like Movies) is used as it is.

**Test this**
- Play a video, then press Back: it closes straight to the page, without the song screen flashing. Try it upright and sideways, and with × at the top left. A song still goes to the song bar.
- Turn a wide video sideways and open ⋯, with ambient mode on, then off: the strip beside the picture stays black.
- Open a video from the Library and come back: the Library is where you left it. Do the same with something playing in the song bar, and with Pop out.
- Cloud → Backup while folder backup runs: one **Backing up** card with "uploaded · to go", the bar, the bytes, speed and time left, and Stop all. Under Now, the file going; under Waiting, every other file with its size and a red square. Tap one waiting file's square: it leaves the list and the backup carries on with the next. Stop all stops everything.
- Upload a file yourself from Cloud → Files while no backup runs: the card says **Transfers**. When nothing moves: **Automatic backup** with its last check.
- Show the walks again (You → Tips), go to a side, then open the side picker right away (hold the logo) before the walk shows: no tip over the side picker. Close it and stay: the walk comes after a moment.
- Same, but tap another tab, or turn to another side, during the wait: the walk shows only where it belongs, and its spotlight fits the tab or card exactly.
- Media → Settings → Change folder: two choices, no Pick a folder. Custom path → Storage roots → Internal storage: the sheet says it saves in a new Qefto folder there. Tap Use folder and download something: it lands in Internal storage/Qefto. Pick Movies instead: it lands in Movies.

## 2.1.0-rc13 · 2026-12-21 · test build

**Share → Send stays until your files are delivered (your words after rc12: "Keep Share's Send bar until delivered")**
- After you tap Send in Share, the Send bar stays where the tab bar goes and says what's happening: "Waiting for Pixel to accept" until they say yes, then "Sending 3 files to Pixel" with how far it is, and a thin line along the bottom of the bar fills as it goes. Send stays on the bar but can't be tapped again.
- When every device you sent to has every file, the colour sweep crosses Send, Send turns into a check and "Sent", and the bar says "Sent to Pixel". About a second and a half later the tab bar comes back. The buzz comes then, not at the tap.
- If a device says no or the files don't get there, the bar stays: "Pixel declined", or "Didn't reach Pixel" with the reason, or "Sent to 1 of 2" with why the other didn't get them. A short red shimmer runs over it once. **Retry**, in Send's place, sends what failed or was stopped again. A declined file has no Retry, as in the Sending list. The bar stays until you tap Retry or ×.
- **×** hides the bar at any time. The tab bar comes back and the files carry on in the Sending list, as before. If you stop the files from the list (Stop, Stop all), the bar goes too.
- Picking more files while some are still sending brings back the plain Send bar for the new ones. The others carry on in the list.
- The "Sending … to …" message at the tap is gone (the bar says it now).
- On a narrow screen or with larger text, the bar's first line can take two lines so the device's name shows. The line along the bottom still shows how far it is.

**Test this**
- Share → Send: pick two files and send them to one device. The bar says "Waiting for (device) to accept". Accept on the other device: "Sending 2 files to (device)" and the line fills. When both are there: the sweep, the check and "Sent", then the tab bar.
- Send again and decline on the other device: "(device) declined", a red shimmer, no Retry. × hides it.
- Send and leave the question unanswered on the other device for 5 minutes: "Didn't reach (device)" and "Not accepted within 5 minutes", with Retry. Tap Retry and accept this time: back to Sending, then Sent.
- With two devices connected, send to Everyone; accept on one and decline on the other: "Sent to 1 of 2" and "(device) declined".
- Send a big file and tap × while it's sending: the tab bar is back and the file carries on in the list. Send another and tap Stop in the list: the bar goes.
- While something is sending, pick another file: the plain Send bar is back for it.
- With TalkBack on: it reads Waiting, Sending, then Sent (or declined) as they change.
- In a light and a dark theme, and on your phone's larger display size: the device's name shows on the bar.

## 2.1.0-rc12 · 2026-12-21 · test build

**No bounce anywhere (your final prompt before 2.1.0, after the motion preview: "Loved your picks"; bucket list 7)**
- Everything that moves now slows into its place and stops there. Nothing goes past it and springs back: rows and cards arriving, pages, sheets, the side menu opening and picking a side, the picked theme lifting to the middle, the photo viewer's zoom, the player's controls and cover, the QR scanner locking on, the tick when a file opens, the slider's thumb, the ring round a chosen theme or style. The speeds are the same. Without the overshoot each move finishes sooner.
- **Tab bars.** Glass: the pill's two edges still glide to the tab you pick, the front edge first. The icon no longer swells and settles. Meniscus: the ball still rolls, stretches into a drop with its tail and rounds up again. It arrives without the splash (no wobbling dip, ripple, squash or flash), and the new tab's icon fades in over a short grow instead of popping up from small.
- **The red "something's wrong" mark** (on your account picture, in the top bar, at Cloud sign-in) fades and grows in, sends out one ring, then holds still. It used to pulse for as long as it was on screen.
- **Sent.** Send-like buttons answer once the other side has what you sent. A colour sweep runs across the button, and its words turn into a check and "Sent" for a moment, then back. The buttons: **Hub → Clipboard → Send**; **Send to devices**, when you share a text or link with Qefto Hub from another app (that sheet now stays open for about a second so you see it); **Add to queue** in Quick download, which says "Queued" (that sheet waits too). Back or a tap outside still closes a sheet at once. The sweep now reads as clearly in light themes as in dark ones.
- Sending files still closes the sheet or the Send bar at once: the files show in Share as they go, each with its check when it's delivered.
- The colour sweep no longer runs across whole cards (a phone pairing, starting or adding to a broadcast, a link's download options). You feel the buzz instead.
- Nothing bounces where it lands: a tab icon or the logo that something flew into, or a photo's tile when you come back to the page.
- **Motion styles:** Playful and Electric are gone from You → Style → Motion. Classic, Calm and Crisp are left, and they now differ only in speed. If you had Playful you're on Classic now; Electric, on Crisp.
- Unchanged: pop-ups growing from where you tapped, page slides, progress bars, rolling numbers, loading shapes, things you drag, and the plain fades with Android's Remove animations on.

**Test this**
- Switch tabs on the Glass bar, slowly and quickly: the pill glides over and stops, and the icon doesn't swell. You → Style → Tab bar → Meniscus, then switch tabs: the ball rolls and stretches, then sits still in its dip, with no splash or flash; the new icon fades in.
- You → Style → Motion: three choices (Classic, Calm, Crisp). Try each: pages, sheets and rows arrive at that style's speed, none of them going past and back.
- Hold the logo for the side menu and pick a side; open and close a few sheets; pick another day theme in You: each move stops in its place.
- Hub → Clipboard: type something and tap Send: the sweep crosses the button, then the check and "Sent", then Send again.
- In another app, share a link with "Send with Qefto Hub" (with the hub connected): tap Send to devices. The sweep and "Sent" show on the button, then the sheet closes about a second later. Share a link with Qefto's Quick download and tap Add to queue: the same, with "Queued".
- Do both in a light theme and a dark one: the sweep is easy to see in both.
- Pair a phone, or add videos to a broadcast: no colour sweep across the card, just the buzz.
- If something needs you (a red mark on your account picture or in the top bar): it rings once and stays still.

## 2.1.0-rc11 · 2026-12-21 · test build

**A photo closes back into its tile without a jump (your recording after rc10, with your gallery's for comparison)**
- Pulled down and let go, a photo now shrinks back into its own tile exactly. Before, it landed 16 dp to the left of it (the page's side margin wasn't counted), its tile then stayed empty for about a fifth of a second, and the tile came back in its real place: the misplace, blink and replace you saw.
- The tile takes the photo back in the very frame the photo lands, so nothing flickers.
- Opening a photo grows it out of its tile again. Before, opening the photo next to the one you'd just looked at emptied its tile and darkened the page for about a tenth of a second with nothing in it, then the photo popped in half grown (from the wrong spot, the same 16 dp off).
- A tap near a tile's left edge opens that tile; it could open the one before it.
- The same in Files (Images, albums) and the Cloud (Photos, albums).

**Test this**
- Cloud → an album with a few photos: open the first one, pull it down a little and let go: it flies back into its own tile and the tile is just there, with no empty spot or flicker. Try it on the second and third photos too (they sit further from the left).
- Open the first photo, close it, then open the second: it grows out of its own tile straight away, with no empty, darkening moment first.
- Swipe to another photo in the viewer and pull it down: it lands in that photo's tile.
- Files → Images: the same.

**Your list after rc10, part 1 of 2 (the player is part 2, below)**
- **The Safe's fingerprint unlock is off until you turn it on.** Opening the Safe with its PIN or password no longer turns it on by itself: Safe settings → Unlock with fingerprint, when you want it. If it came on by itself before, it's off after this update and the Safe asks for its PIN or password once; "Ask for both", which you'd have turned on yourself, stays on.
- **Changing the theme no longer brings You back.** The picked theme still lifts and opens over the screen; then you're on the page you were on. If the theme has its own app icon, the "Use the … icon too?" question comes up over the page.
- **A photo you close while zoomed in swipes again next time.** Pressing Back while zoomed in on a photo left that photo unable to swipe to the next one the next time you opened it.

**Test this (part 1)**
- Cloud → the Safe: open it with your PIN or password, then the gear: Unlock with fingerprint is off. Lock it and open it again: it asks for the PIN or password, no fingerprint. Turn the switch on, lock, open: your fingerprint opens it.
- You → a day theme you're not using: it grows over the screen and you're left on your page, with no You sheet. With a theme that has an icon, the icon question shows over the page.
- Files → Images: open a photo, double tap to zoom in, press Back. Open the same photo again and swipe sideways: it goes to the next one.

**Your list after rc10, part 2 of 2: the player back to 2.0.0's, and Play as audio**
- **A video opens straight in its shape again,** as in 2.0.0: a wide one turns the screen sideways, full screen; a tall one fills the screen upright. The page under the picture with other videos (the YouTube-like page) is gone, and so is the Library-then-phone order it set.
- **No minimize at all.** There's no floating video box, no swipe down to shrink a video, and no ⌄ that shrinks it. **Back, or the × at the top left, closes the player and stops the video**, upright or in full screen.
- Also gone from YouTube's way: swiping up or down between the page and full screen, pulling the page down by its title, the drop when leaving full screen, and the run of single taps that kept skipping 10 s after a double tap (a double tap still skips 10 s; a single tap shows or hides the controls).
- **Kept:** ambient mode, pinch to zoom to fill, Previous/Next in the middle, "Resumed at … · Start over", subtitles and the tracks sheet, Details in ⋮, picture-in-picture, the lock and rotate lock, the Safe's rules.
- The full-screen button is there for a wide video (or in full screen), as in 2.0.0; turning the phone sideways with Android's auto-rotate on goes full screen too.
- Swipes: brightness on the left, volume on the right, as before; the middle's swipe down does nothing now (sideways still jumps through the video anywhere).
- **Play as audio (new, in ⋮ → Audio only):** the video's sound carries on like a song: the song screen shows (the video's cover or one of its frames), its picture is off so nothing is decoded (less battery), and leaving the player keeps it playing with the song bar and the notification. **Play as video** (on the song screen and in ⋮) brings the picture back.
- **Always play videos as audio (new switch, same place):** every video you open after that starts as audio. It's remembered.
- Songs are unchanged: the song screen, swipe down or ⌄ for the song bar.

**Test this (part 2)**
- Open a wide video: it opens sideways in full screen. Press Back: the player closes and the video stops (no box, no song bar). Open it again and tap the × at the top left: the same.
- Open a tall (upright) video: it fills the screen upright. Swipe down the middle: nothing happens. Swipe up or down on the left and right edges: brightness and volume.
- A wide video upright (rotate lock on, or after the Upright button): the full-screen button turns it sideways; Upright brings it back.
- ⋮ → Audio only → Play as audio: the song screen shows, the sound goes on. Press Home or ⌄: it keeps playing with the song bar and the notification. Open it from the bar and tap Play as video: the picture is back (a wide one turns sideways again).
- ⋮ → turn on Always play videos as audio, close the player, open another video from Files or the Cloud: it starts as audio. Turn it off: videos open as videos again.
- Double tap the sides: 10 s back or ahead each time; a single tap after that just shows or hides the controls.

## 2.1.0-rc10 · 2026-12-21 · test build

**No bounce on notifications (your ask after rc9)**
- A notification (a message at the top, a question such as Install, a call from another phone) still drops in from above, but slows into its place and stops there: it no longer goes past it and springs back.
- When a new message takes the place of the one showing, the card stays still and only its words change: no small shrink and grow.
- The pop-up a task shows when it starts (its progress, Hide and Cancel) grows in and stops, without going past its size.
- Unchanged: swiping a notification away, it easing back after a short drag, it leaving upwards.

**Test this**
- Copy a video's link in another app, then open Qefto: the "Copied link from …" message drops in and stops in its place, no bounce. If another message comes while it shows, the card stays still while its words change.
- Start a download or a copy for the first time in a while: the pop-up with Hide and Cancel grows in without overshooting.
- Pair another phone and send files: the Accept / Decline card drops in without a bounce.

## 2.1.0-rc9 · 2026-12-21 · test build

**No squish on cards and rows (your ask after rc8, after the before/after pictures)**
- Cards, rows and tiles no longer shrink under your finger or spring back past their size: Files' Photos and Videos tiles, file and folder rows, Library rows, video cards, settings and choice rows, menu items and the options of a drop-down, the side picker, the theme and icon tiles, the mini player, albums, the Safe card. They tint under your finger with a soft ripple from where you touched, as the buttons do since rc8, and fade back when you let go.
- A held card no longer grows a shadow under it.
- Photos and videos in the grid darken a little under your finger instead of shrinking.
- Selecting files: a picked file row keeps its size; its tick comes in without bouncing. A picked photo or video card still sits a little smaller (so you can see what's picked), now easing there without the bounce.
- Unchanged: the light tick you feel on every tap, the chosen theme's ring, the tab bar.

**Test this**
- Files: hold the Videos tile: it tints where your finger is and stays the same size, with no shadow rising under it; let go, it fades back without bouncing. The same on a file row and on You's rows (Night, Motion…).
- Media → Library: hold a row, then a video card: no shrinking, a tint instead.
- Files → Images: hold a photo: it darkens slightly and doesn't shrink. Hold one until selecting starts, then tap a few: each picked photo shrinks a little and its tick comes in smoothly, without a bounce.
- Files → a folder: hold a file to select, tap another: the row stays its size and the tick comes in smoothly.
- With a keyboard or TalkBack, a focused card shows a ring as buttons do.

## 2.1.0-rc8 · 2026-12-20 · test build

**Buttons without the air bubble (your ask after rc7, with your buttons prompt again)**
- Shapes, sizes and places are as in rc7; only how buttons are lit and how they move changed.
- Glass buttons (Copy, Sort again, Albums, the round icon buttons, the top bar's buttons, chips) lost the white light that curved round their top edge and round ends, which made a flat button look puffed up like a bubble. Each has one thin edge, the same all the way round. By night a faint line of light lies along the flat part of the top edge only; round buttons have none.
- The main button (Start, Unlock, Connect…) is flat colour: no shine along its top, and by day only a hairline shadow under it instead of a soft one that lifted it off the card. The floating + button's shadow is smaller.
- A switch's knob slides straight across and stops (200 ms): it no longer stretches like a drop while you hold it or on its way, overshoots, or flashes rainbow light when turned on.
- Red buttons (Delete, Sign out) have a fainter red edge; the round play button over a video a fainter ring.
- Unchanged: the frosted glass, the tint and ripple under your finger (no shrinking), the Effects levels (You → Style).

**Test this**
- Light and Linen: look at Download's Screenshot/Analyze, the Hub card's Scan QR code and the round buttons in the top bar. No bright rim along the top or round the ends; a flat grey pill with one thin edge.
- Dark and a night set (Cobalt or Jade): the glass buttons have only a faint line on the flat of their top; the round ones none.
- A main button by day (Start on the Hub card): solid colour without a shine; it sits on the card rather than floating above it. Hold it: it tints, without shrinking.
- You → turn any switch on and off: the knob slides across and stops without bouncing, stretching or a colour flash. With Remove animations on, it jumps.
- Files: select a file → Delete: the red Delete in the question has a quieter edge; so has Stop the hub (hold the Hub mark while the hub runs).

## 2.1.0-rc7 · 2026-12-20 · test build

**The download folder is called Qefto (your ask after rc6)**
- New downloads go to **Download/Qefto**. The folder you have, Download/QEFTO, is renamed once when Qefto starts, with everything in it. Settings shows "Downloads / Qefto", also if you chose it before.
- If Android won't let Qefto rename it (for example without All files access), it keeps its old name on disk, and Qefto still finds and shows everything in it: every lookup ignores capitals.
- README's first lines no longer spell PRISM's old acronym.

**Test this**
- Install over rc6 and open Qefto once. In a file manager, Download has **Qefto**, holding everything that was in QEFTO, and no QEFTO beside it.
- Media → Library still lists your older downloads and plays them. Download something new: it lands in Download/Qefto and shows at the top of the Library.
- Download a video you already have: Qefto says it's already there instead of saving a second copy.
- Where you choose the download folder, the first choice reads "Downloads / Qefto" and is ticked if it was yours.

## 2.1.0-rc6 · 2026-12-20 · test build

Your rc5 list (2026-12-20), in three parts, then one APK. **Part 1 (the kit):** buttons back to their old shapes with rc5's glass and press kept (item 1), no edge round the bold colour on the night sets (item 4), no press tint on the tab bar (item 5) or the segmented control (item 6), and the spotlight lights the thing itself (item 3). **Part 2:** slimmer buttons (your addition), the night themes' texture back (item 2), the player's page starting at the other videos (item 7) and the swipe up from full screen upright (item 8). **Part 3:** the name written Qefto (item 10), then the cloud's labels (item 9).

**Shapes (item 1)**
- Buttons with words and chips are pills again (Start, Scan QR code, Screenshot, Connect, Analyze, Next, the profile button). Icon buttons, the day/night button, the floating + button, the PIN pad's keys, the fingerprint button, a call notice's Accept and Decline, and the player's round buttons (play/pause, the box's play and close) are circles again. The segmented control is a pill with a pill inside.
- What rc5 gave them stays: the glass, the light along the top edge, the small shadow by day, the tint and ripple under your finger with no squish, and the Effects levels.

**No edge (item 4)**
- On Orchid, Cobalt, Espresso, Radar and Jade the bold colour has no thin edge round it any more: the main button, the chosen tab's pill, a switch that's on, and the bold buttons on the hub's pages. Progress bars keep the deeper shade that reads.

**No press tint on tabs and segments (items 5, 6)**
- Holding a tab in the tab bar no longer shows a grey round patch; the pill sliding over is the answer.
- Holding an option in a segmented control (Video/Shorts/Audio, Send/Receive) shows no grey patch either, so nothing touches the highlight; a swipe across leaves nothing behind. With a keyboard, the focused tab or option still shows a ring.

**The spotlight (item 3)**
- A walk step or Guide lights the thing itself: the hole is exactly the storage card, the button or the tab, in its own shape, with no white line or glow round it. A tab's hole is its pill, as it looks when it's chosen. The rest of the screen is dimmed as in rc5 (70 %).

**Test this**
- Download in Dark and in a night set: Screenshot and Analyze are pills, the day/night and profile buttons circles, the Video/Shorts/Audio switch a pill in a pill. Hold Analyze: it tints and ripples, without shrinking.
- The Hub card: Start and Scan QR code are pills; Join a hub: Connect is a pill. A PIN screen: the keys and the fingerprint button are circles. The video box: its play and close are circles.
- Hold a tab you're not on (Jade, Files → Clean's neighbour, picture 5): no grey patch. Tap it: the pill slides over as before.
- Download with Shorts chosen: hold Reels or Audio, no grey patch beside the highlight. Swipe from Shorts across to Audio and let go: nothing stays on Shorts.
- Jade, Orchid, Espresso or Radar: the chosen tab's pill, a switch turned on (any Settings page) and Unlock/Start have no dark edge. Cobalt: the pink buttons on the blue page have no light edge. The hub's page in a browser with a night set on: Connect has no edge.
- You → Tips → Show the walks again, then open Files (Cobalt, picture 4): the first step lights exactly the storage card, its rounded corners and nothing round it; a step on a tab lights that tab's pill. Try a Guide on a tip card too.

### Part 2

**Slimmer buttons (your addition: "the 'Got it' button feels too big … slim and compact them")**
- Buttons with words are drawn 40 dp tall (they were 48), 44 dp when they run across their card (Connect Telegram, Stop the hub, Sign out, Add account, Unlock…), and 34 dp in a tip: Got it, Next, Skip, Never show and Guide, and the Got it on the sides hint. The space your finger can tap is still 48 dp, so they're as easy to hit.
- Unchanged: icon buttons, chips, the top bar's pills, the segmented control, notice buttons and the player's keys.
- A walk step on a button (Albums, Free up space) lights the slimmer pill exactly.

**Night textures (item 2, your Q3: "as they were before")**
- Dark, Orchid, Cobalt, Espresso, Radar and Jade have their woven texture again: the coarser weave from before 2.1.0 (the day themes keep their finer one), as strong on Dark as before, and as strong on each night set's page as on Dark's. It holds still, and the words read on it as before.
- On the page only: the night sets' light cards stay plain; Dark's cards let the weave through softly, as before 2.1.0.
- The hub's pages in a browser follow: the night sets' pages, and plain Dark in a browser set to dark mode.

**The player's page (item 7, your Q5)**
- Under the picture the page starts with the other videos. The title, the series place ("2 of 12 · Dark"), the grey line and the Audio & subtitles button are gone from it. Audio & subtitles stays on the picture's controls and in ⋯; the title shows on full screen's top row and in ⋯ › Details. Nothing was added over the picture.

**The swipe up from full screen upright (item 8, recording 12-43-05)**
- Pull the page down by its top to go full screen upright, then swipe up the middle: the page comes back, still upright, the picture rising to the top (it turned the screen sideways). The swipe was still doing what it does on the page.

**Test this (part 2)**
- Any tip with Got it (a page's first visit, or You → Tips → Show the walks again): Got it, Next and Skip are small pills; tap just above or below Got it's pill and it still counts.
- Download: Analyze is 40 dp tall. Cloud → Settings: Sign out, Add account and Keep Qefto connected run across the card at 44 dp, as do a dialog's buttons side by side (Cancel and Delete) and Join a hub's Screenshot. The sides hint (hold the logo) has a small Got it.
- Dark, then each night set: the page shows the weave (look at an empty part of Files or Cloud), it doesn't move when you scroll, and the words read. Orchid, Cobalt, Espresso, Radar, Jade: the light cards are plain. The hub's page in a browser with a night set on (and plain Dark with the browser in dark mode): the weave is there.
- Play a video from Files: under the picture the page starts with the other videos; no title, no grey line, no Audio & subtitles button. Show the controls: the subtitles button is on the picture.
- A wide video: pull the page down by its top (full screen upright, the picture in the middle of black), then swipe up from the lower middle: the page comes back upright, the screen doesn't turn. Swipe up the picture on the page: full screen as before (sideways for a wide video).

### Part 3

**The name (item 10, your Q1 A: "like app name")**
- The app is called **Qefto** wherever its name is a word: under the icon, in sentences, notifications, the share sheet (Qefto player, Send with Qefto Hub, Upload to Qefto Cloud), the media controls, the hub's pages and their tab titles, the privacy policy, and Telegram's list of your sessions ("Qefto · your phone").
- The logo keeps its capitals: the opening's lettering, the small QEFTO above the side's name, and the hub page's heading. Their lettering has only those five letters.
- Your cloud's channel becomes **Qefto Cloud**, once, the next time Qefto opens it, with its description in the new words; a name or description you gave it yourself stays. "QEFTO Cloud" and "PRISM Cloud" are still found. Start over's kept channel is now called "Qefto Cloud (old)".
- The hub's certificate is named Qefto Local Hub when it's made (the file you share is Qefto-Local-Hub.cer). One you already installed keeps working under its old name.
- Kept in capitals: the download folder, **Download/QEFTO**, and its name in Settings. Android finds files in it by the exact name, so a renamed folder would hide everything you've already downloaded from the Library.
- The privacy policy has the new name and no new version: nothing about your data changed, so you aren't asked to agree again.

**The cloud's labels (item 9, your Q2 C, picture 9)**
- What Qefto writes in the channel now says qefto: the pinned key message `qefto:key1:…`, the captions under files `qefto:op1:…` (the Safe's `qefto:sop1:`), and new encrypted files end in `.qefto`.
- Your existing cloud is relabelled once it opens: the description's marker and the pinned key message first (each checked with Telegram before it counts), then every older caption and entry, one every 3 seconds while Cloud is open. Only the label changes; the message and its file stay. It carries on where it stopped the next time Cloud opens. A message Telegram won't let Qefto edit stays as it is.
- Files sent before keep `.prsm` at the end of their name: Telegram changes a file's name only by sending it again. Old labels are read forever, so nothing is lost either way.
- As you chose: PRISM 2.0.0 and Qefto up to rc5 read only the old labels, so a phone still on one of them won't see what's added from now on. Update every phone that uses this cloud to rc6.

**Test this (part 3)**
- The icon on the home screen and in recent apps says Qefto. The opening still draws QEFTO in its lettering; so does the small mark above the side's name.
- Share a video from another app: the sheet offers Qefto player and Upload to Qefto Cloud. Play a song: the notification's controls say Qefto.
- Open Cloud: after it opens, the channel in Telegram is called Qefto Cloud and its description says Qefto (give it a minute). Rename it in Telegram, close and open Qefto: your name stays.
- A computer's browser on the hub: the tab says Qefto · Local Hub, the heading still QEFTO, the button Connect to Qefto.
- Download something: it's saved in Download/QEFTO as before, and the Library still shows your older downloads.
- Cloud: open it and leave it open for a few minutes (more for a big cloud). In Telegram, the Qefto Cloud channel: the pinned message starts with qefto:key1:, and the captions under the files, oldest included, change from prism:op1: to qefto:op1: one by one. Your files and folders are all still in Qefto, and they open.
- Upload a file: in Telegram its name ends in .qefto and its caption starts with qefto:op1:. Close Qefto in the middle of the relabelling and open Cloud again: it carries on.
- With the Safe set up: open it, then (only with a test Safe you can spare) Delete the Safe from its settings: only the Safe's messages go, old and new labels alike.

## 2.1.0-rc5 · 2026-12-20 · test build

Your rc3 bug list (2026-12-19), parts 4–7, then one APK after your bubble-effect prompt. **Part 4:** the blur behind pop-ups (item 2) and soft edges where content scrolls (item 4). **Part 5:** the spotlight's ring (item 3), the ring round a tab (item 15) and the jobs mark's motion (item 14). **Part 6:** Crema and Gallery removed, the theme change's grow (item 13) and Show the walks again. **Part 7:** your five night themes, with light cards (the rest of item 13). **Buttons (2026-12-20):** your button prompt (Material shapes, frosted glass, no bubble); **Effects (2026-12-20):** your adaptive quality prompt, as You → Style → Effects.

**The blur behind pop-ups (item 2)**
- QEFTO now blurs what's behind a pop-up itself, the whole time it's open, instead of asking Android to. Leave QEFTO with You open (home, recents) and come back: the page behind is still blurred. Open another app over QEFTO from a pop-up (Save location → Pick a folder) and come back: no flash.
- A pop-up over another one blurs that one: About over You blurs You (the page stays blurred under both). Pull About down and You comes back into focus under your finger, smoothly, instead of popping in sharp at the end.
- Closing a pop-up with a button (Done, Cancel, a menu row) takes it away at once, as before, but the blur behind now eases away over a fifth of a second instead of snapping off.
- As before, in battery saver (or where Android's blur setting is off) and on Android 11, pop-ups are a solid card with no blur.

**Soft edges (item 4)**
- Where content scrolls inside a box, it goes soft at the box's top and bottom like the pages do under the top bar: it blurs and fades out toward the edge instead of being cut by a line. An edge only goes soft while there's more to scroll that way.
- In every pop-up (You's cards under the "You" title and above Done), on the player's page (under the picture, and at the bottom of the screen), in the hub's and the jobs' windows, in the folder lists of Move and Copy, the country list, the upload list, the privacy page and the broadcast page.

**The spotlight (items 3 and 15)**
- The walk through a side (and Guide on a tip) rings its spot as in your sheet: a white line with soft edges, glowing outward in your theme's bold colour and fading out over about 20 dp. The screen around it is darker (70 % black, was 58 %). Light's bold colour is its black ink, which wouldn't show on the dark screen, so Light glows white, as Dark does.
- Round a tab, the ring is a true circle, 56 dp wide, round the tab's icon. It was a pill round the tab's whole slot, 76 dp tall.

**The jobs mark (item 14)**
- It grows and fades in where it stands, over about 0.4 s, and its ring fills from empty to how far the jobs are. It no longer slides over the day/night button beside it as it comes.
- When everything is done, after its tick, it shrinks and fades away where it stands, over about 0.4 s. It used to vanish in under a tenth of a second.
- With Remove animations on, it comes and goes at once.

**Themes (item 13, your Q8 and Q9)**
- Crema and Gallery are gone, with their app icons. Day has Light, Linen, Matcha, Zest, Murano and Pitlane. If one of them was your day theme, QEFTO opens in Light; if your app icon was one of theirs, it changes to Light's at the next start, and QEFTO stays on your home screen.
- Picking a theme in You → Themes that shows now: its card lifts out of You and springs to the middle of the screen, a little past and back, while You slides away. Then the card opens over the whole screen into the new theme, the new theme showing live inside it and the old one outside until it's gone, on the same curve and time as the side change's grow (0.44 s). Then You comes back, scrolled to where you were, and the theme's app icon is offered then, as before.
- A theme for the other half (a night theme picked by day) still just becomes your night theme, with the note saying when it shows. With Remove animations on, the theme changes at once and You stays open.

**Show the walks again (your word after part 5)**
- You → Tips has a **Show the walks again** button under Show tips. It brings back the short walk each side gives on your first visit, so you can see the new ring: close You and the side you're on walks again; each other side walks the next time you open it. It turns tips on too (the walks need them). Once tapped it reads "Walks show again on each side" until a side has walked. Floating tips and the tip cards you've seen don't come back.

**Your night themes (part 7: item 13, your Q8, and "you don't need to add 7 night theme, only add these")**
- Night now has six themes, like the day: Dark and your five sets, named Orchid (plum, lilac cards, lime buttons), Cobalt (cobalt blue, ice cards, hot pink), Espresso (espresso brown, crema cards, cyan), Radar (midnight navy, steel cards, radar green) and Jade (deep jade, parchment cards, sun yellow). Each uses your three colours exactly: the page, the cards and others, the buttons.
- Obsidian, Velvet, Tide, Aurora, Indigo, Cognac and Slate are gone. If one was your night theme, QEFTO opens in Dark; if your app icon was one of theirs, it changes to Dark's at the next start, and QEFTO stays on your home screen.
- The cards are light on a dark page, so words on a card are dark (a deep shade of the page's colour: plum on lilac, espresso on crema) and words on the page are light. Pop-ups (You, menus, dialogs), the tab bar, the mini player, chips, fields, tips and the hub's web pages are the card colour too, with the same dark words. The round buttons in the top bar stay a raised dark, so their light icons read.
- Buttons are your bold colour with dark words. Where the bold colour hardly shows against what's under it (lime on lilac, cyan on crema, green on steel, yellow on parchment; and Cobalt's pink on its blue page), the button, the chosen tab's pill, a toggle that's on and a chosen chip get a thin dark edge (light on Cobalt's page), as you picked in Q8.
- On a card, a colour-only mark (a progress bar, the Safe's lock, a check) uses a deeper shade of the bold colour so it reads there (olive for Orchid's lime, teal for Espresso's cyan).
- Every word is 4.5:1 or better on its page or card (the main words 7:1 or better), and the status colours (connected, warning, error) 4.5:1 on both.
- Each has its own title face (reused from the themes they replace: Syne, Unbounded, Epilogue, Overpass, Lexend), its own opening that ends on its app icon, its app icon and launch colour. No texture at night, as before.


**Buttons (your prompt of 2026-12-20; STATUS › Bucket list 7)**
- Buttons are rounded rectangles now, not capsules: 12 dp corners for buttons with words, 10 for chips, links and a notice's answers, 14 for icon buttons, 16 for the + button and a call card's answers. Their sizes and 48 dp touch areas are as before.
- Icon buttons (search, ⋯, close, the player's controls, the PIN pad's keys, the fingerprint key, the day/night switch) are rounded squares instead of circles. Account photos and the jobs ring stay round.
- Glass: a button other than the main one is the theme's card colour, partly see-through, tinted a little toward the theme's words, with a fine edge whose top catches the light. Over a picture you see the picture through it. On Linen, Matcha and Murano the page's weave under a button is frosted. The top bar's buttons blur what scrolls under them for real (Android 12 and later, with blur on). Everywhere else nothing is blurred per button: they sit on cards, where a blur would show nothing and cost battery.
- The main button stays solid in your theme's bold colour, so its words always read, with a faint light along its top edge and, by day, a small soft shadow.
- In the night sets with light cards (Orchid, Cobalt, Espresso, Radar, Jade), icon buttons, pill buttons and chips stay in the card colour even on the dark page, solid, as in part 7.
- Pressing: the button tints with its own word colour and a soft ripple spreads from your finger (about a tenth of a second in, a fifth of a second out). Nothing grows, shrinks or bounces any more: beta27's ring round a tapped button, the squish and the icon's pop are gone. The main button's shadow and the top light dim while you hold it. A keyboard or remote gets a ring round the focused button.
- Notices: their answer buttons and the call card's round buttons lost the glow and the line that ran round the edge while held.
- The Send/Receive switch: its highlight is a rounded rectangle that glides to the other side without stretching, squashing or overshooting.
- The day/night switch opens and folds without a bounce; its symbols cross-fade instead of popping in.
- Unchanged on purpose: cards and list rows (they still sink a little under your finger), text fields and dropdowns (still round-ended, your answer), switches, the tab bar and the Meniscus ball, pop-ups and the notice cards themselves.

**Test this (buttons)**
- Light and Dark, then a night set (Cobalt) and Linen: look at a Settings page, Files' sort chips and icon buttons, the Hub card and You. Buttons should look like rounded frosted keys, not bubbles; the main button solid; the words readable on every button.
- Press and hold any button: it darkens or lightens a little with a ripple from your finger, no shrink. Let go: it fades back. Tap quickly: the press still shows.
- Hold a main button (Unlock, Start) by day: its shadow sinks a little.
- Open a photo or a video page with buttons over the picture: the glass buttons show the picture through them, and their words read.
- Scroll a page under the top bar (Android 12+, blur on): the day/night switch and the profile button blur what passes under them.
- Get a notice with answer buttons (a hub request, a received file): hold one; no glow, no line runs round it.
- Share → Send/Receive: tap and drag the switch; the highlight glides without stretching.
- Open the Safe: the PIN pad's keys are rounded squares; press one, it tints.
- Turn on Remove animations (Android's developer or accessibility settings): pressing still tints, no ripple.

**Effects (your adaptive quality prompt of 2026-12-20)**
- You → Style has a new row under Tab bar: **Effects: Auto, High, Balanced, Basic**. Auto is the default and decides by itself; picking High, Balanced or Basic locks it there and nothing automatic changes it. On Auto the row's title shows where it is now (Auto · High).
- **High:** the buttons as the part above made them: the top bar's buttons blur what scrolls under them, the frosted weave under buttons on Linen, Matcha and Murano, the light along their top edges, the main button's shadow by day, and the light and the shadow easing down while you hold a button.
- **Balanced:** the top bar's buttons stop blurring on their own (one blur each) and show the blur the top bar already has under them. The light and the shadow stay but no longer move while you hold a button.
- **Basic:** no live blur anywhere: the tab bar, the top bar's edge, notices, pop-ups and the sides menu take the solid glass Android 11 phones always have. Buttons are your theme's colours, nearly solid on Linen, Matcha and Murano, with their fine edge but no top light and no shadows.
- At every level pressing still tints with a ripple, a keyboard still gets a focus ring, and words, icons and contrast are the same. The level never changes your theme, and your theme never changes the level.
- How Auto decides: it starts from what the phone says about itself (its maker's performance class, the memory Android gives each app, the phone's memory and cores together, never memory alone, and no test run at start), or from the level it settled on last time. While you use QEFTO it watches the frames it already measures: when drawing them (not QEFTO's own work, such as a page opening) keeps them late in two stretches of about 120 frames in a row, it steps down one level. It steps back up one level only after ten smooth stretches and at least a minute at the lower level; if it has to come down again within three minutes, it waits twice as long the next time. One dropped frame never changes it.
- It also steps down at once when the phone gets hot (moderate: Balanced, severe: Basic), when Android says memory is low, and to Balanced while battery saver is on, then climbs back one step at a time. These listeners run only while a QEFTO screen is open.
- Not measured on a phone yet: no claim that anything got faster. The exported beta log's Smoothness part now says which level its frame numbers were drawn at, and each change Auto makes is in the log with why.

**Test this (effects)**
- You → Style: the Effects row under Tab bar, Auto chosen; its title says Auto · High (Auto · Balanced is possible on a mid-range phone; it should reach High within a few minutes of smooth use).
- Pick **Basic**: the tab bar, the top bar and notices turn solid at once, buttons lose their shadow and top light, your theme stays. Open About: nothing blurred behind it. Pick **High**: all of it comes back.
- Pick **Balanced** and scroll a page under the top bar: the day/night switch and the profile button show the top bar's blur, not a second one of their own. Hold Unlock or Start by day: its shadow stays put.
- Back on **Auto**, turn on battery saver: the title says Auto · Balanced. Turn it off and use QEFTO for a couple of minutes: back to High. Lock **High** and turn battery saver on: it stays High.
- Use QEFTO on Auto for a while, then export the beta log: its Smoothness part starts with an Effects line, and any change Auto made is listed with why. Exporting once at High and once at Basic after the same scrolling gives the numbers to compare.

**Test this**
- You → Themes → Night theme: six previews. Pick each of Orchid, Cobalt, Espresso, Radar and Jade at night (or switch to Night at the top): the page is your colour, the cards your second colour with dark words, the buttons your bold colour. Look at Settings pages, Files → Apps, the Cloud home (its storage card and the Safe card), Library and the Hub.
- Open You, a menu (⋯) and a dialog in one of them: the pop-up is the card colour, its words dark. With the blur on, the pop-up is a lightly see-through card colour.
- The tab bar: the card colour, its icons dark, the chosen tab's pill in the bold colour with a thin dark edge (Orchid, Espresso, Radar, Jade). Cobalt's pink buttons on the blue page have a thin light edge.
- A switch turned on in Settings: the bold track with its edge. Download something and watch a progress bar on a card: the deeper shade, readable.
- Turn the theme's app icon on (You → App icon): each new icon is there; the opening (close QEFTO and start it again) ends on it.
- If your night theme was one of the seven that went: QEFTO opens in Dark, and You → Themes no longer lists it.
- Open the hub's page in a browser with a night set on: its cards are the card colour with dark words, the Connect button edged.
- You → Tips → Show the walks again, then close You: the side you're on walks you through, with the new white ring glowing in your theme's colour. Open the other sides: each walks once. The button reads "Walks show again on each side" until then.
- You → Themes: pick another day theme (by day). The card lifts to the middle, bounces a little, and opens over the screen into the new theme; You comes back where you were, and the app icon question comes up. Check that nothing flashes between the old theme and the new one, and that the status bar's icons are readable at the end.
- Pick the theme already on: nothing grows. Pick a night theme by day: no grow, the note says when it shows.
- If your day theme was Crema or Gallery: after updating QEFTO opens in Light, and You → Themes no longer lists them. If your app icon was Crema's or Gallery's, it's Light's after the first start.
- The ring: a side's walk shows only the first time you open that side, so after updating you'll only see it where you haven't been yet (or after QEFTO's data is cleared); Guide on a tip card rings its spot the same way. Check that the line is white, the glow is your theme's colour (white in Light and Dark), and that the Clean, Search, Backup, Share, Broadcast, Queue and Library tabs get a small circle, not a pill.
- Start a copy or a download: the jobs mark grows in beside the day/night button without crossing it, its ring filling as it comes. Let it finish: the tick shows, then the mark shrinks away where it is.
- Open You and leave QEFTO (home button), then come back: the page behind You is still blurred ("41 GB used" not readable). Do the same from Recents.
- Media → Settings → Save location → Pick a folder, then come back: the blur behind the pop-up doesn't flash off and on.
- You → About QEFTO: You is blurred behind About. Pull About down slowly: You sharpens as you pull, and stays when About is gone. Open About again and tap its button to close it: You sharpens quickly but smoothly.
- Scroll You: the cards fade and soften under the "You" title and above Done; at the very top, the first card has a sharp top.
- Open a video and scroll its page: the rows soften and fade just under the picture; the bottom of the screen fades too until you reach the end.
- Turn on battery saver and open You: a solid card, nothing blurred, as before.

## 2.1.0-rc4 · 2026-12-19 · test build

Your rc3 bug list (2026-12-19), in parts; one test APK after part 3 (your Q12). **Part 1:** items 1, 5, 6, 7, 17, 19 and the hub's "Not encrypted" note. **Part 2:** the player's page and controls (items 8, 9, 12, 18) and the unused icon weights. **Part 3:** the player's swipes and moves (items 8, 9, 11, 16, 20, 21, 22), matched to your YouTube recordings.

**About (item 1)**
- Your logo, the folded kingfisher, stands in About's first card in place of the person icon (from your SVG, whole, in its six blues).
- The paragraph starts "I'm currently 19." (your name and AKA are just above it); the line under the title says "AKA ISeeBlueZz · I made QEFTO".
- "QEFTO's code ↗" and "My projects ↗" are one under the other, so neither is cut to "QEFTO's code…" any more.

**Library (item 5)**
- No "0 videos and 0 songs. Other files are in Files." line at the end of the page.

**Pull to refresh (item 6, your Q10)**
- While a page refreshes (the mark turning, the page greyed) it takes no taps and doesn't scroll; it answers again as soon as the mark lands. The top bar and the tab bar stay usable the whole time. (Since beta94 a tap went through during the refresh.)

**Icons (item 7)**
- You → Style has no Icons choice any more: every icon is Phosphor Light, for everyone (the selected tab's icon stays filled). If you had picked another style, QEFTO forgets it. Notices keep QEFTO's own icons, as before.
- The "Your way" tip says Style changes motion and the tab bar.

**The jobs mark (item 17, your Q11)**
- Files going to or coming from other devices show on the hub mark only ("Sending 45%", and in its window). The jobs mark, its window and its pop-up leave them out.

**Cloud Settings (item 19)**
- "Sign out of Telegram" (or "Sign out of @name") is out of This phone: it's the last button on the page, below Add account, with no sentence under it (its confirmation still says what signing out does).

**The player's page (item 8, your Q4–Q5)**
- Under the video: its title (with "2 of 12 · Dark" above it in a series), one line of length, picture, size and age, and the **Audio & subtitles** button. The folder line ("Download › QEFTO › Video"), the Subtitles, 1×, Loop, Sleep, Pop out and Open with buttons, the time-left card and the Details card are gone.
- Speed, sleep timer, repeat and shuffle are in the video's ⋯ menu as before, and **Details** is now its last section (file, where it is, size, picture, sound, subtitles, added). Pop out is the picture-in-picture button at the top; Open in another app is in ⋯.
- The picture glows down into the page, as YouTube's ambient mode: the colours at the bottom of the frame spread softly under it and fade out about one picture's height down, following the scene. Softer by day than by night, and never strong enough to make the title or the grey line under it hard to read (it holds back on a very bright or very dark frame). The ⋯ menu's Ambient mode switch turns it off with the rest.

**Opened from the Library (item 9, your Q6)**
- The page lists two groups: **Library** ("Plays first": your downloads) and then **On this phone** ("Plays after your Library": the phone's other videos), each with a series' episodes together in watching order. The player plays them in that order: the Library's videos, then the phone's. Before, it went round the Library's videos only while the page listed everything.
- Tapping any of them plays it from its place in that order. The video playing never stops while the order is set up.

**The controls (item 12)**
- Previous and Next are where −10 and +10 were, beside play/pause, on the page and in full screen. A double tap on either side still skips 10 seconds (its badge stands where Previous or Next is). Next is dimmed when nothing follows; Previous starts the video over when it's a few seconds in.
- No 1× button on the bottom row (speed is in ⋯), and no Previous/Next there any more: the row is the time, Audio & subtitles and full screen.
- The round buttons in the middle are whole while they fade in and out on the page (their tops were cut by a straight line).

**"Resumed at … · Start over" (item 18)**
- It sits in the middle of the bottom row, on the time's line, instead of near the top; the controls stay up while it shows (about 5 seconds). Where the row is too narrow for both (the page's small picture), the time steps aside until it goes; on a narrow phone with large text the two buttons on the right step aside too. A song's note is where it was.

**Icons**
- The Regular, Bold and Duotone Phosphor icons, unused since part 1, are out of the app (321 files); Light and Fill stay.

**Minimizing into the box (items 8, 11, 20, your Q7; YouTube's 13-34-25)**
- Swipe the picture down: it comes with your finger, its top under it, staying large at first; the page under it goes down with it and fades to black, then the app behind comes out of the dark. Let go and it carries on, at your finger's speed, getting smaller on its way down to the bottom corner, its corners rounding the whole way in one move; the app is fully lit as it lands, then the box's pause and close come in.
- A fifth of the way is enough now (it was a third), or a light flick (about half as fast as before).
- An upright video's box goes to the bottom corner too, at the right size (it flew to the right edge near the top, by the "Videos" header, and then vanished), and every box lands exactly where it stays: the box's place was worked out inside the picture's own area, not the screen, and was 15 dp off in size.
- The picture is drawn with the rest of the screen now (a TextureView), so it moves, fades and rounds its corners in the same frame as everything around it.

**Opening the box (item 11)**
- Tap the box: it starts growing up towards the page at once, the app going dark under it, while the player opens; the player then carries on from wherever the box got to, at the same speed, so there's no pause and no jump. Swipe the box up: it moves up the same way under your finger; let go a fifth of the way up (or flick) and it opens, short of that it goes back down.

**Changing your mind (item 16)**
- Swipe down towards the box and back up in the same move: the video goes back to its page (it used to go full screen). Let go while moving up and it never minimizes.

**Full screen (items 8, 9, 21, 22; YouTube's 13-25-37)**
- Pull the page down by its title (from the top of the page): the picture goes down with your finger to the middle of the screen, the page fading to black; let go and it's full screen upright, the video in the middle of black. Swipe the picture up and the page comes back.
- Swipe up on the picture: it follows your finger towards full screen. A tall video fills the screen upright; for a wide one the page goes black and the picture moves to the middle first, then the screen turns, so the turn is over black (there was white round the turning picture: Android's turn takes its background from the screen's edges, and the light page was there). The full-screen button and turning the phone sideways do the same; the page itself stays upright, as YouTube's.
- A wide video in full screen upright: its full-screen button turns it sideways.
- Full screen upright (a tall video): a swipe up gives you the page back too, not only a swipe down.
- Pulling down in sideways full screen: the picture goes down with your finger, square, a little smaller, on black; its edge no longer shimmers (the picture and its rounded frame used to move on different frames, and the picture's corner poked out).

**The picture's swipes (items 8, 9, 16)**
- On the page there are no brightness or volume swipes any more: anywhere on the picture, down goes to the box and up to full screen.
- In full screen, brightness and volume are the outer quarter on each side (they were thirds); the middle half is for leaving.
- Paused, a tap on the picture hides the controls too (they stayed up as long as it was paused); pausing still brings them up.

**The hub's "Not encrypted" note**
- On the hub's plain Light page in a browser, the floating note had brown words on a dark brown band (1.9:1). It's Light's cream band again (words 7.4:1); Dark and the themes' pages are as they were (all checked at 4.5:1 or more).

**Test this**
- You → About: your logo beside "Hi, I'm Farhan", nothing cut at its corner; "AKA ISeeBlueZz · I made QEFTO"; the paragraph starts "I'm currently 19."; both GitHub buttons show their whole names, also with large text.
- Media → Library: no count line at the bottom.
- Pull down a Cloud, Files, Library or Hub page to refresh it: while the mark turns, taps on the page do nothing and it won't scroll; the QEFTO mark, the theme switch, You and the tab bar still work. When the mark lands, the page answers at once.
- You → Style: Motion and Tab bar only. The icons everywhere are thin (Phosphor Light); the tab you're on has its icon filled.
- Send files from the Hub to another device: the hub mark says "Sending …"; no jobs ring appears and no pop-up. A download or a file copy still shows in the jobs mark as before.
- Cloud → Settings: scroll to the end: Add account, then Sign out under it; no sentence under Sign out. Signing out still asks first.
- Open the hub in a browser on a phone or computer set to light mode over Wi-Fi (http://): the "Not encrypted" note at the bottom is a cream band with brown words, easy to read; in dark mode it's the dark band with light words.
- Open a video from Files: under it, the title, one grey line and Audio & subtitles, then the other videos. No folder line, no row of small buttons, no time-left card, no Details card. ⋯ → scroll down: Details with the file, where it is and the picture.
- Play a colourful video upright, by night and by day: its colours glow softly into the page under the picture and fade out; the title and the grey line stay easy to read. ⋯ → Ambient mode off: the page is plain.
- Media → Library → a video: the page shows "Library · Plays first", then "On this phone · Plays after your Library". Let it run to the end of the Library's last video: the next one is the phone's first. Tap a phone video on the page, then press Next: the one after it in the list plays.
- On the page and in full screen: Previous, play/pause, Next in the middle; no −10/+10 and no 1×. Double tap the right side: "10 seconds" stands where Next is. Tap to hide the controls, tap again: the round buttons come and go without their tops cut.
- Open a video from Files and swipe the picture down slowly: it follows your finger, large at first, the page going dark, then the app shows through. Let go a fifth of the way down: it flies to the bottom right corner, getting smaller and rounder in one move, and the box stays there with its pause and close. Do it with an upright (tall) video from the Cloud too: same corner, and the box stays.
- Swipe down a little and let go: it goes back to the page. Swipe down far and back up, then let go: back to the page, not full screen.
- Tap the box: it grows up to the page at once, no pause. Swipe it up slowly: it comes up under your finger; short of a fifth it goes back down, past it the player opens from there.
- On the page, pull down from the title: the picture goes to the middle of a black screen. Swipe it up: the page is back.
- A wide video on the page in Light: swipe up on the picture (or tap full screen, or turn the phone): the page goes black first, then the screen turns, with no white round it. A tall video: swipe up fills the screen upright; swipe up again gives the page back.
- In sideways full screen, pull the picture down slowly: square, on black, no shimmering edge; let go and you're back on the page.
- On the page, swipe up and down near the left or right edge of the picture: no brightness or volume. In full screen, brightness and volume work only near the edges (a quarter each side).
- Pause, then tap the picture: the controls hide; tap again: they're back.
- Open a video you stopped part-way: "Resumed at … · Start over" shows at the bottom, in the middle of the time's row, for about 5 seconds; Start over goes back to the beginning.

## 2.1.0-rc3 · 2026-12-19 · test build

**2.0.1 is now 2.1.0** (your call, 2026-12-18: a big update). The 2.0.1-rc1 and rc2 test builds below are its first two builds; this is the third, 2.1.0-rc3 (versionCode 354). Signed with your key like rc2, so it installs over it. Not a release: you're still looking for bugs. It holds the cloud's new name and all four parts of the 2.1.0 design.

After rc2, your ask: the cloud PRISM made gets QEFTO's name too.

**Your PRISM Cloud becomes QEFTO Cloud**
- Once QEFTO has opened your cloud, it renames the "PRISM Cloud" channel to "QEFTO Cloud" in your Telegram, and the channel's description now says QEFTO. Telegram shows a small "channel renamed" notice in it; the cloud ignores it.
- Only PRISM's own words change: if you named the channel or wrote its description yourself, that stays. It's done once per channel on each phone, so a name you give it later stays too.
- A phone still on PRISM keeps finding the renamed channel (the hidden mark in its description is unchanged).
- Privacy policy 2026-12-18.3: says so. It shows once when you open QEFTO.

**Test this**
- Open QEFTO and unlock your cloud (or just open Cloud if it's unlocked). Within a few seconds, in Telegram, the channel is called **QEFTO Cloud**, its info says "Private storage for the QEFTO app…", and there's a "channel renamed" notice in it. In QEFTO, your folders and files are all there.
- Close and open QEFTO: nothing changes again. Rename the channel in Telegram to something of your own, open QEFTO: your name stays.
- With a second account whose cloud PRISM made: it's renamed when you switch to it.
- If you still have PRISM on a phone: open its Cloud. It still opens the renamed channel.

**The night themes, by your 60 / 30 / 10 rule** (2.1.0 design, part 1 of 4)
- Obsidian, Velvet, Tide, Aurora, Indigo, Cognac and Slate are rebuilt. **60 %:** the page is near-black with only a hint of the theme's colour. **30 %:** cards, wells, sheets and the tab bar are a lighter dark in the theme's own colour (smoked bronze, plum, deep teal, violet night, navy, leather, blue slate). **10 %:** the accent is as bold as the day themes': molten gold, champagne, cyan, mint, saffron, cherry, signal yellow, with near-black words on it.
- Page titles are the text colour at night (Obsidian, Velvet and Tide painted them in the accent). (The CAPS went in part 3, below.)
- Status colours (done, paused, error) are one toned set instead of neon: green, amber and red, and where a theme's accent already is that colour, its neighbour (Cognac's errors are orange beside its cherry; "paused" is orange or yellow beside gold, champagne, saffron and yellow; Aurora's "done" is lime beside its mint). Dark uses the same set; the rest of Dark is unchanged.
- **The Safe card** is a plain card like the others on the page, in every theme; the colour is only on its lock (violet in Light and Dark).
- The seven night themes' app icons and launch screens take their new colours.
- (The glows and the texture went in part 2; titles, buttons and page explanations in part 3; the font and the tabs' icons in part 4, below.)
- **Your pick:** Host Grotesk (from Mona Sans, Host Grotesk and Schibsted Grotesk, `docs/redesign/img/fonts-2.1.0.jpg`) became QEFTO's one text face in part 4; each theme keeps its display face for titles.

**Test this** (night themes)
- You → Style, by night: pick each of the seven night themes. Cloud: a near-black page, cards in the theme's colour, one bold Upload button, the title in white (not gold, champagne or cyan). Download, Hub and Files: the same.
- Cloud → the Safe card: a plain card with a coloured lock, in every theme you try (Light and Dark: a violet lock).
- Something that shows a status, e.g. Cloud → Backup paused until Wi-Fi, a finished download, a failed one: green, amber/orange/yellow and red read clearly and don't look like buttons.
- You → Style → App icon, pick a night theme's icon: the home-screen icon is in the new colours. Close QEFTO and open it again: the launch screen is the new near-black, and the opening ends on that icon.
- Light and the day themes look exactly as before (only the Safe card changed).

**Still pages: no glows, no sheen, no texture at night** (2.1.0 design, part 2 of 4)
- The moving silk is gone from every theme: no drifting glows of the theme's colours and no sheen sliding across. Every page is its own colour and holds still, also under the opening animation. Dark's two faint coloured glows (blue at the left, rose lower down) went with them.
- The Cloud and Files homes' big card has no glow of the accent behind its number any more: one tone, like the other cards.
- **No texture at night:** Dark and the seven named night themes draw no weave, so the near-black page from part 1 really is near-black. The hub's pages in the browser follow (no texture at night, and no glows behind a theme's page).
- **By day the weave is finer and half as strong:** a thread every 2 dp where it was 3, and less of the grey cloudiness, in Light and every day theme (the hub's pages too).
- A song without a cover shows a plain card in the theme's colour with a music note, where a pink-violet-blue-green gradient was, and the screen around it no longer lights up violet. Songs with a cover still light the screen in the cover's colours.

**Test this** (still pages)
- You → Style, by night: Dark and each named night theme. Every page is one calm near-black, with nothing drifting or sliding across it, even if you watch it for a minute. Cards are the theme's colour; nothing glows.
- Cloud and Files: the big card with the number is one even colour, no soft glow behind the number.
- By day: Light, Linen and one more day theme. The weave is still there but fine and faint; words read as before.
- Close QEFTO and open it: the opening plays on the plain page.
- Play a song without a cover (a voice note or a plain MP3): a plain card with a note, no colourful gradient, no violet light. A song with a cover lights up as before.
- Open the hub in a browser while QEFTO is in a night theme: a plain dark page, no texture, no glows. In a day theme: the faint weave.

**Calmer titles, one filled button, explanations once** (2.1.0 design, part 3 of 4)
- **Titles as they're spelled:** Crema, Zest, Pitlane, Gallery, Obsidian and Slate no longer shout page titles in capitals ("Download", not "DOWNLOAD"), in the app and on the hub's pages in a browser. Each theme keeps its own title font.
- **Titles in the text colour in every theme:** Pitlane's titles are carbon instead of violet; Matcha's and Murano's are their text colour (a touch darker). The colour is left for what you can tap.
- **One filled button per card.** Hub, when the hub is off: **Start** is the filled one; **Scan QR code** is now a soft button like Screenshot beside it. Once you've typed an address and a code to join another hub, **Connect** becomes the filled one and Start steps back.
- The same rule in two windows: "Keep QEFTO connected" fills **Allow** while Android may still pause QEFTO, and **Done** only after that; **You** fills Connect Telegram, Log in again or Reconnect when the account card shows one, and Done otherwise.
- **Page explanations once:** the grey line under a page's big title ("Paste a link, choose the quality and QEFTO saves it on this phone.") shows the first time you open that page. Once you leave the page, it's gone for good and only the title is left. 30 pages work this way, on every side.
- Lines that tell you something live stay on every visit: Queue's and Backup's counts, a folder's path, the number of items or albums, your account's name, "To Docs." on the Upload picker.
- Scrolling down a long page and back doesn't count as leaving it, and neither does turning the phone; going into a folder of a folder picker does.

**Test this** (titles, buttons, explanations)
- You → Style: pick Crema, then Pitlane, then (by night) Obsidian or Slate. Page titles read "Download", "Hub", "Cloud"… in normal letters, in the text colour (Pitlane's aren't violet any more). Open the hub in a browser on a computer: its titles aren't in capitals either.
- Hub, with the hub off: only Start is filled. Type an address (e.g. 192.168.1.5) and an 8-character code under Join a hub: Connect fills and Start goes soft. Clear the code: Start fills again.
- You (tap your photo) without Telegram connected: Connect Telegram is filled, Done isn't. With the cloud connected and fine: Done is filled.
- Keep QEFTO connected (Cloud's Set up, or Background beside Reconnect): while Allow shows, Done is soft; once battery optimization is off for QEFTO, Done is filled.
- After installing, open Download: the grey line under the title is there. Go to Queue and back: it's gone, and it doesn't come back after closing QEFTO. Do the same on a few pages of each side (Hub, Remote access, Files → Clean, Cloud → Settings).
- Queue and Backup: with nothing in them, the line explains the page the first time; with jobs, they always show "2 active · 1 done · 0 failed".
- On a long page with an explanation (Files → Apps, Cloud → Search), scroll down and back up: the line is still there until you leave the page. Turn the phone sideways on Download during the first visit: it stays.

**One text face, Host Grotesk, and filled selected tabs** (2.1.0 design, part 4 of 4)
- **Host Grotesk** (your pick) is the text of every theme now: Light and Dark, the eight day themes and the eight night themes, everything but the page titles. Each named theme keeps its own title face (Crema's Archivo Black, Pitlane's Barlow Condensed, Tide's Quicksand…); Light and Dark set their titles in Host Grotesk too. The QEFTO wordmark and the opening are unchanged.
- Three weights instead of a mix: regular to read, medium for small captions (they were semi-bold), semi-bold for headlines and buttons. Its figures all have one width, so counts, sizes and times line up and don't jitter as they change.
- It covers Polish, Czech, Turkish, Hungarian and the other Latin languages, so file names with ą, ł, ő, ş, ř keep the same letters.
- The hub's pages in a browser use it too: the plain pages, each theme's pages and the Watch page.
- **Icons:** they never changed with the theme. Your pick in You → Style → Icons (QEFTO's own, or Light, Regular, Bold, Fill or Duotone) draws every theme, and it stays (your choice). What's new: with any of the five Phosphor styles, the **selected tab's icon is filled** (in the Glass bar's pill and the Meniscus bar's ball) while the others stay outlined. QEFTO's own icons have no filled version, so with them the tabs look as before.
- QEFTO's earlier text faces (Geist and the fourteen themes' own) are out of the app, kept in the repository.

**Test this** (Host Grotesk, filled tabs)
- Light: Download, Cloud, Files and Hub. All text is Host Grotesk (an open, calm grotesk; a "g" with one loop), titles too. Nothing is cut short where it fitted before, and buttons read as before.
- Pick Crema, Pitlane, then (by night) Tide and Cognac: the titles keep the theme's own face; everything under them is Host Grotesk.
- Files → a folder with sizes and dates, Cloud → Backup with counts: the numbers sit in neat columns.
- Rename a file to something like "Łódź, Kraków ąę" or "Şişli": the letters match the rest of the name.
- You → Style → Icons: pick Regular. The selected tab's icon is filled; tap another tab: it fills and the old one goes back to an outline. Do it with the Meniscus bar too (the icon in the ball is filled). Pick QEFTO: the tabs look as before.
- Open the hub in a browser (plain Light or Dark, then a theme): its words are Host Grotesk; pairing still fits on a phone without scrolling.

## 2.0.1-rc2 · 2026-12-18 · test build

The second test build of 2.0.1, and the first named **QEFTO**: PRISM's new name, with a new package, so it installs beside PRISM (see "PRISM is now QEFTO" below before you start). Signed with your key, like 2.0.0 and rc1. Not a release: you're still looking for bugs. It holds parts 2 to 6 of your list. Part 2: one progress mark for everything that takes time, the Hub mark's activity and window, no red dot for running work, and the Solana address. Part 3: videos open on their own page, like YouTube. Part 4: phones pair by proving the code, the hub's name `qefto.local` and its new port, 31125. Part 5: tips, a photo pulled down lands back in its spot in the grid, the cloud mark on Files' videos and photos, and swiping through a video by its length and your finger's speed. After it, your tip designs (floating tips, inline cards, spotlights, info/success/warning marks, more tips) and modern fonts for the six serif themes. Part 6: PRISM is now QEFTO.

**One progress mark for everything that takes time (3)**
- The receive ring at the top is now the mark for every job you wait on, on every side: files going to or coming from other devices, copying, moving, compressing and deleting phone files, downloads, cloud uploads, downloads and moves, folder backups, and deleting cloud items. Its ring fills with all of them together and its icon shows the newest. A small dot under the icon means several are running.
- Tap it and it grows in place into a small window. Each job shows what it's on, "3 / 12" and the percent, and a red ✕ to cancel it. **Cancel all** is at the bottom. Cancelling keeps what's done: files already copied or deleted stay that way, the rest stops. Tap a job to open its page (Queue, Share, Backup or Files).
- A job you start shows a pop-up in the middle first: a circle with "3 / 12" (or the percent) in it, what it's doing, **Hide** (the box shrinks into the mark) and **Cancel**. Tapping outside it or Back also hides it. If the job ends while it's open, the circle closes with a tick and the box goes into the mark.
- No pop-up for a job that's over in under a second (its toast says how it went), files coming in from another device, folder backups, or a job whose own page is on screen (a download on Queue, a send on Share, an upload on Backup). Opening a cloud file keeps its own ring.
- Deleting phone files (Browse, and Clean's large files and duplicates) is now a job like copy and move: one file at a time, with the notification, so a big folder shows how far it is and can be cancelled.
- Deleting cloud items now runs one after another as one job with Cancel. It's slow on purpose (Telegram limits how fast messages can be deleted), and now you can see it. Before, it said "Deleted" at once while the work went on unseen.
- The "Copying…", "Moving…" and "Compressing…" toasts are gone: the pop-up says it.

**The Hub mark shows what the hub is doing (4)**
- Its words follow the hub: "Sending 45%" or "Receiving 30%" with a small filling ring in place of the dot, "Live" with a red dot while a broadcast runs, otherwise "Hub" or "Joined".
- Hold it and it grows into the hub's window: the address (or the hub you joined), the devices in it, the broadcast (with how many are watching, on your own hub), files on their way, and **Share**, **Broadcast**, **Open Hub**, **Copy address** and **Stop the hub** (**Disconnect** when you joined one). A tap still opens the Hub tab.

**No red dot for running work (11)**
- Your screenshots: a red dot sat by the QEFTO logo on every side through a whole cloud backup. Red dots now only mark what waits for you: files asking to be accepted, and a broadcast to watch. Downloads, transfers and backups show in the progress mark instead. The dots on Queue, Backup › Active and Share › Send are gone with it.

**About: Solana (13)**
- You → About → Support QEFTO has a third address: Solana (SOL and other tokens), with Copy and a "Send only on Solana" warning.

**A video opens on its own page, like YouTube (10)**
- Every video now opens upright, wide ones too: the picture at the top, its page below. The page shows the series place ("2 of 3 · Dark") and the name, then how long it is, its quality, size and date, and where it is. Then quick buttons (Subtitles, speed, Loop, Sleep, Pop out, Open with), how much is left and the time it ends, and **Details**: tap it for the file, folder, size, picture and sound formats, subtitles and date.
- Below that, your other videos, two per row: the phone's when you play from Files or the Library, the Cloud's when you play from the Cloud, the broadcast's when you watch one. A video in a series shows its series first, in watching order, then "More videos". The one playing is ringed and says "Playing". Tap another and it plays on the same page; a series then plays on in order.
- Full screen: the button at the picture's bottom right (it's there for every video now), or swipe up on the picture. A wide video turns the phone sideways; one filmed upright fills the screen upright.
- Swipe down, Back or the ⌄ button go one step at a time: full screen → the page → the small box at the bottom right. Full screen never jumps straight to the box any more. From the box, a video grows back onto its page.
- Seeking by swipe or double tap shows only the loading mark: the controls no longer flash. Keep tapping the same side after a double tap and each tap skips 10 seconds more, as on YouTube, with the controls left alone.

**Phones pair by proving the code (PAKE)**
- Joining another phone's hub, the code itself now proves both phones: neither sends it, each shows it knows it (EC J-PAKE). The proof also covers the certificate the hub showed, so a device in between can't pass itself off as the hub. A typed address is now as safe as the QR code, and the step "compare this fingerprint with the other phone" is gone.
- A wrong code ends that code at once and the hub's pairing window shows a new one with a note ("A phone tried a code that didn't match"), so each code gets one try. Browsers are unchanged: they type the code, with the same limits as before.
- Both phones need this version. A phone on QEFTO 2.0.0 or older that tries to join is told "Update QEFTO on this phone", and the hub's pairing window says "Update QEFTO on the other phone". Joining a hub that runs 2.0.0 or older says the same about that phone.
- Browsers keep the certificate step for https:// (Hub › Browser setup), with a note saying why: a browser can't check the code the way a QEFTO phone does.

**The hub's name, qefto.local, and port 31125 (18)**
- The hub's default port is 31125 (was 7743). A phone still on 7743 moves to 31125 by itself, once; a port you chose stays.
- The hub has a name on your network: **qefto.local**. Browsers on computers and phones can open `http://qefto.local:31125`, and Hub › Join a hub takes `qefto.local` instead of the numbers (the port can be left out). The Hub tab, the pairing window and Browser setup show it above the address.
- QEFTO finds the name itself, so joining by name works on Android 11 too. Where a network blocks names (some routers do), the address with numbers below it always works. A second hub on the same network becomes qefto-2.local.
- The name needs one new permission, given at install with no question: "change Wi-Fi multicast state". It lets the phone hear other devices asking for the name while the hub runs, the screen off too, and is let go when the hub stops. The privacy policy says so and shows itself once again.

**Tips (12)**
- Now and then a small card rises above the tab bar with something QEFTO can do, like "Did you know QEFTO can back up your files for you?". Three buttons: **Later** (it goes, and when that tip comes back another day it says it in other words), **Never show** (that tip alone, for good) and **Guide** (takes you there). Tips about the player's gestures have nowhere to take you, so they say **Got it**. A sideways swipe sends the card away, like Later; left alone, it goes by itself after 25 seconds.
- None on the first launch. The second launch shows the backup tip; after that at most one a day, picked at random from those that fit, and only once QEFTO has been open a few seconds with nothing else going on (no video playing, no picture open, no sheet).
- A tip never shows for something you already use: backup on, automatic clearing on, two accounts, a theme picked, App lock on, the Safe set up, something downloaded, the player's swipes used, and so on. "Stream from the cloud" waits until a video or song is in your cloud, and "Free up space" until something is backed up.
- **You → Tips** turns them off (on by default). The list of 21 tips went to you first; their words are easy to change.

**Your tip designs (after part 5)**
- Every tip now has your sheet's look: a short title, the words, a ✕ in the corner, 24 dp corners, the theme's glass and soft shadow, and it fades in with a slight rise. Its mark says what kind it is: the QEFTO mark for something QEFTO does, a bulb for a knack (gestures), a blue **i** for good to know, a green **✓** when something worked, an amber **!** for a heads-up.
- Colours come from the theme you're on: your sheet's blue is Linen's accent; Obsidian's tips are gold, Matcha's green, and so on. Where a theme's colour would be hard to read as words, its text colour is used.
- **The tip card** (above the tab bar) keeps its rules from part 5. The ✕ is **Later**; **Never show** and **Guide** (or **Got it**) are under the words.
- **Spotlight (onboarding):** the first time you open each side, QEFTO dims the screen but for one spot, rings it in the accent and says what it is: Files (storage, Clean, Search), Cloud (Backup, Search), Hub (Share, Broadcast), Media (Queue, Library). Step dots, **Skip** and **Next**; Back or a tap on the dim ends it. Once per side, ever.
- **Guide** now rings what it talks about once you're there: Folder backup, Free up space, the QEFTO mark (hold it for all sides) and the day/night switch.
- **Floating tips (contextual):** the first time something new is on screen, a small glass tip points at it: Cloud's Folder backup, Free up space, and the Albums button. **Got it**, the ✕, or it goes by itself after 15 seconds.
- **Inline cards (persistent):** Clean says nothing is deleted until you pick it and confirm (until you close it). Files' home warns when this phone has under a tenth of its space free, with **Clean** one tap away; closed, it comes back a week later if space is still short.
- **Moments:** the first time you turn on a folder backup, an **All set!** card says new files go up by themselves.
- At most one tip on screen at a time, and a launch with a spotlight or a floating tip gets no tip card. All of it follows **You → Tips**.
- **More tips:** Search on Files, Search on Cloud, the QEFTO mark's hold, the day/night switch, You → Style, pull to refresh on Cloud, and Library (29 in all).

**Modern fonts for six themes (after part 5)**
- The serif title fonts are gone (none was really italic, but they looked old): Matcha now uses Outfit, Murano Sora (and Outfit for its words, which were a serif too), Gallery Space Grotesk, Obsidian Unbounded, Indigo Lexend and Cognac Epilogue. Titles are about as wide as before. The hub's web pages follow.

**A photo pulled down lands back in its spot (21)**
- Your recordings: pulling a photo down to close it now leaves an empty block where its tile was in the grid behind, and the photo shrinks into that block and fills it as it lands, as in your gallery app. Cloud → Photos, Files → Images and every album.
- The page shows through sooner as you pull (clear by a third of the screen), the photo follows your finger sideways too and shrinks more, a quick flick down closes it however short, and a pull let go early eases back smoothly.
- Swipe to another photo in the viewer and the grid behind keeps that photo in view, so it still has its spot to land in. The grid holds still under the photo you opened.
- Back closes the photo the same way: it shrinks into its spot (it only faded before).

**The cloud mark on videos and photos (your list, 1)**
- Files › Videos and Images (and the albums) now show the small cloud mark for what's already in your cloud, as Documents, APKs and Archives did: beside a video's name, and in the corner of a photo's tile. Audio rows already had it: if a song you backed up shows none, its name or size differs in the cloud (tell me which).

**Swiping through a video follows its length and your speed (your list, 2)**
- A swipe across the whole screen used to move 90 seconds, whatever the video. Now it moves a share of the video that grows with its length: about 36 s on a 1-minute clip, 1:54 on 10 minutes, 3:00 on 25 minutes, 6:34 on 2 hours (never more than the video).
- How fast you swipe changes it: a slow, careful swipe moves half that, for fine steps; a quick one up to 1.8 times. Beyond a quick flick it goes no further (the speed limit), and one screen's width never moves more than 8 minutes (the sensitivity limit), so no swipe races through a film. A 25-minute episode: 1:30 slow, 3:00 normal, 5:24 quick for a full width.

**PRISM is now QEFTO (14)**
- Every name is QEFTO: the app's name under its icon, the opening, the lettering, notices, Android's settings, the hub's pages, the troubleshooting log, the privacy policy and the code. The lettering was cut for P, R, I, S and M only; Q, E, F, T and O are new, drawn the same way (the same weight, the slanted ends of S, the rounding of P, R's leg for Q's tail). The mark stays as it is.
- The package is `dev.nostafobic.qefto` now, so QEFTO installs as a new app beside PRISM, signed with your key as before. Nothing moves over by itself: sign in to Telegram again, pair the hub again, set your theme and settings again. What PRISM downloaded stays in Download/PRISM; QEFTO saves to Download/QEFTO.
- Your cloud stays as it is. QEFTO finds the "PRISM Cloud" channel PRISM made, opens it with the same passphrase or recovery key, and leaves its name alone; a new cloud is called "QEFTO Cloud". The labels inside the cloud's files keep the old name on purpose: renamed, no cloud made before would open.
- A phone still on PRISM that joins a QEFTO hub is told "Install QEFTO on this phone", and the hub's pairing window says a phone with PRISM tried. The other way doesn't work: a PRISM hub turns a QEFTO phone away ("couldn't be verified"), so put QEFTO on both phones.
- The hub's certificate is QEFTO's, so a browser set up to trust PRISM's hub (Browser setup) needs it again.
- About › the code links to github.com/nostafobic-dev/qefto: rename the repository on GitHub to QEFTO (Settings › General › Repository name), and the old address forwards to it.
- Privacy policy 2026-12-18.2: the new name, and that QEFTO keeps using a "PRISM Cloud" channel. Nothing else changed.
- For building: the release key and Telegram app ID are read from `QEFTO_*` (or `qefto.*` in local.properties), and still from the old `PRISM_*` / `prism.*` names, so nothing needs renaming.

**Test this**
- Files: copy a big folder. After a moment the pop-up shows "x / y" and the percent. Tap **Hide**: it shrinks into the round mark at the top. Tap the mark: it grows into the window, with the copy and its ✕.
- Start a second copy and a cloud upload, then tap the mark: three rows, and a small dot under the mark's icon. Tap ✕ on one, then **Cancel all**: what was copied stays, the rest stops.
- Delete a big folder in Files, and 30 or more items in the Cloud: both show the pop-up and their progress. **Cancel** halfway leaves the rest in place, and the toast says it stopped.
- Start a download: QEFTO goes to Queue and no pop-up shows. Change sides: the mark shows the download.
- Turn the hub on and send a file to another device: the Hub mark says "Sending x%" with a small ring. Start a broadcast: "Live" with a red dot. Hold the mark: its window opens with the address, devices, broadcast and the buttons. Copy address and Broadcast work, and Stop the hub stops it.
- Run a folder backup and change sides: no red dot by the QEFTO logo, and the mark shows "Backing up …".
- Have another device send you a file: Share and Receive still get a red dot while it asks to be accepted.
- You → About: the Solana address copies.
- With ColorOS's larger text, and with the phone on its side: both windows fit, and scroll when they're taller than the screen.
- Play a video from Files: it opens upright, picture at the top, details below, then other videos two per row. Scroll the page: the picture stays put above it.
- Play an episode of a series: "2 of 3 · …" above the name, the series first, then More videos. Tap the next episode: it plays on the page, and the one after follows when it ends.
- Play a video from the Cloud: the other videos are your cloud's, with their pictures. Open one from a broadcast in Watch: the broadcast's videos.
- Swipe up on the picture (or tap the button at its bottom right): a wide video goes sideways in full screen, an upright one fills the screen. Swipe down: back to the page. Swipe down again: the box. Back does the same steps. Tap the box: back on the page.
- Double tap the right side, then tap it a few more times: each tap skips 10 s, only the loading mark shows, no controls flashing.
- Tap **Details** and tap it again: it opens and closes. With ColorOS's larger text, the page's text and buttons fit.
- Open QEFTO: the privacy policy shows once (the new permission). Then Hub: the address now ends in :31125, with http://qefto.local:31125 above it.
- Two phones on this version: on the second, Hub › Join a hub, type `qefto.local` and the first phone's code, then Connect. It connects with no fingerprint to compare. Do it again with the address with numbers, and by QR code.
- Type a wrong code: "That code didn't work…", and the first phone's pairing window shows a new code with a note. The new code works.
- On a computer on the same Wi-Fi, open http://qefto.local:31125 and pair with the code. If the name doesn't open there, say which computer and router: the address with numbers still works.
- Turn on the hotspot on the hub phone and join from a phone on that hotspot by name: it finds the hotspot's address.
- Open QEFTO a second time (close it from recents first): after a few seconds the backup tip rises above the tab bar (if backup is off). **Guide** opens Cloud › Backup. Close and open QEFTO again: no tip the same day.
- Over the next days (one tip a day at most): tap **Later** on one; when it comes back, it says other words. **Never show**: that one stops, and a toast says You › Tips turns them all off. You → Tips off: none show.
- Swipe a tip card sideways: it slides away. Play something: no tip appears while the mini player shows.
- Cloud → Photos (and Files → Images): open a photo, pull it down slowly. The grid shows through with an empty block where its tile is; the photo follows your finger, left and right too. Let go: it shrinks into the block and the tile is back. A short pull let go eases back; a quick flick down closes it.
- In the viewer, swipe a few photos along, then pull down: the grid has scrolled to that photo and it lands in its tile.
- Files → Videos and Images: backed-up ones show the small green cloud (beside a video's name; bottom left on a photo's tile).
- Play a long video (an hour or more) in full screen and swipe slowly across: the readout moves a few minutes at most. Swipe quickly: it goes further, but never more than 8 minutes for a full width. Try a 2-minute clip: a full slow swipe moves well under a minute.
- Open each side for the first time after updating: a spotlight walks you through it (2 or 3 steps). Try **Skip**, **Next**, Back, and a tap on the dim. It doesn't come back for that side.
- Cloud → Backup, Cloud → Settings and Files → Images: the first time, a small tip points at Folder backup, Free up space and Albums. Check it sits beside the right thing on your phone, with ColorOS's larger text too.
- On a tip card, tap **Guide** on the backup tip (or wait for the QEFTO-mark or day/night tip): once there, the spot it talks about is ringed.
- Files → Clean: the blue card at the top; close it and it stays closed. Turn on a folder backup for the first time: after the toast, an **All set!** card.
- Switch through all themes with a tip on screen (or a spotlight): colours follow each theme, words stay readable.
- Install this APK: it shows up as a second app, **QEFTO**, beside PRISM. Open it: the opening spells QEFTO in the lettering, the privacy policy shows once, and Android's app info says QEFTO.
- Cloud: sign in to Telegram. It finds your PRISM Cloud and asks for its passphrase; your folders, files, photos and the Safe (its PIN) are all there, and a cloud video streams. In Telegram the channel is still "PRISM Cloud".
- Add a Telegram account that never had a cloud: its new channel is "QEFTO Cloud", with the mark as its photo.
- Hub with two phones on QEFTO: pair by code and send a file. If one phone still has PRISM: joining the QEFTO hub from it says "Install QEFTO on this phone…", and the hub's pairing window says a phone with PRISM tried.
- A computer on the same Wi-Fi: the hub's page says QEFTO in the lettering, in the tab's title too.
- Look around (You, About, notices for downloads, backups and the hub, the share sheet's "Upload to QEFTO Cloud"): QEFTO everywhere; only your old channel's name says PRISM.
- Download something: it lands in Download/QEFTO.
- Before you uninstall PRISM: check nothing you need is only inside PRISM (its downloads in Download/PRISM stay after uninstalling).
- Matcha, Murano, Gallery, Obsidian, Indigo and Cognac: page titles in the new fonts, nothing cut short (try Cloud's longer titles), and on the hub's web pages.

## 2.0.1-rc1 · 2026-12-18 · test build

The first test build of 2.0.1, the bug-fix release after 2.0.0. It's not a release: you're still looking for bugs. It's signed with your own key, like 2.0.0, so it installs over your 2.0.0 and keeps everything. You sent 20 items; this build fixes 12 of them. The others are bigger and come in the next test builds, one batch per session: the progress icon and window (3, 4, 11), the YouTube-style player (10), pairing by code that proves the host (PAKE) plus `qefto.local` and port 31125 (18), tips (12), and the rename to QEFTO (14).

**Two-step verification: Back and Forgot password (1)**
- After a wrong password, **Back** appears beside **Forgot password?**. It goes back to the phone number, so you can switch to another account. Before a wrong try, only Forgot password shows, as you asked.
- **Forgot password?** asks Telegram to mail a code to the account's recovery email (the screen shows which address, partly hidden). Type the code, then a new password (or none) and an optional hint, and you're in. An account without a recovery email is told so; then the only way is to wait for Telegram's reset or sign in elsewhere.

**Opening Download from a notice no longer hangs (2)**
- Your recording: on another side, the "Copied link" notice's Download turned to Media, but the old side stayed on screen for about a second. It was faded only down to 10 % until the turn fully settled. It now fades out by 70 % of the turn, so the new side shows at once.

**The blur stays when another app opens over PRISM (5)**
- Your recording: Save location → Pick a folder opened Android's folder picker; coming back, the page behind the sheet was sharp for half a second. Android drops a window's blur while another app is in front. The sheet now blurs the page itself while PRISM is behind another app, so the blur is there when you come back. This covers every sheet that opens another app (folder and file pickers, Android settings, share).

**Clear downloaded copies 10 minutes after you leave (6)**
- Cloud → Settings → This phone → **Clear copies after I leave** (off at first). When it's on, the copies of cloud files PRISM downloaded to play or open (videos you streamed, files you opened) are cleared 10 minutes after you leave PRISM. Files you saved to the phone are never touched. Coming back sooner keeps them, and something still uploading or playing keeps its copies until it stops.
- Android doesn't tell an app it was cleared from recents, so the timer starts when PRISM leaves the screen. If Android stops PRISM before the 10 minutes are up, the copies are cleared the next time PRISM starts, and a notice says so.
- When it's off, nothing changes: PRISM keeps up to 512 MB of copies and trims them every few hours. The switch says so.

**The hub mark moves smoothly (7)**
- Your recording: when the receive ring finished, it vanished at once and the Hub mark jumped about 45 px, then shook. The ring now shrinks away as the Hub mark slides over, on one smooth spring, and the space between them goes with it.

**Themes: the icon question and the switch to night (8)**
- In System mode, changing the theme that isn't on screen (the day theme at night) no longer asks to change the app icon. The icon is offered only for the theme you can see.
- In Day mode, picking a night theme no longer switches PRISM to night. It's saved for later, and a notice says when it shows ("…when you pick Night at the top right", or "…when the phone is in dark mode" in System).

**The player's lock takes night themes' colour too (9)**
- The lock's swipe-to-unlock kept a grey colour on night themes, as their accents are light and don't show on white. It now uses a deeper shade of the night theme's own colour, so it matches like the day themes do.

**Pull to refresh shows that it refreshed, and permission notes update by themselves (17)**
- Every page with pull to refresh now fades while the PRISM mark turns, then comes back in with what's new, even when nothing changed. The Cloud card's file count counts up again.
- Cloud → Settings can now be pulled to refresh too (it couldn't before).
- After you allow **All files access** in Android's settings, Folder backup and Free up space notice it as soon as you come back. No tab change needed. The background check (battery) did this already.
- Lock in recents and autostart can't be read by any app on Android, so the guide still ticks those when you open their settings from it.

**Folder backup with two accounts (16)**
- From your log: folder backup ran for the account on screen, but a second account was put to sleep after 5 minutes off screen. A backup for it then had no connection, so new files waited until you opened PRISM.
- An account that backs up folders now stays awake like the one on screen, and is woken when PRISM starts.
- A backup that finds its account still connecting tries again 2 minutes later (up to 5 times), instead of waiting for the next periodic check.
- Two accounts' backups take turns, so they no longer cancel each other. The log now says how long each account took to be ready.

**An offline cloud video minimizes as a video (19)**
- Your recording: offline, a cloud video that hadn't loaded yet minimized into the audio bar. Before any picture has loaded, PRISM now goes by the file's name, so it minimizes into the video box.

**The cloud card loses its Folder button (15)**
- Upload and Sync share the row. New folders are made in the cloud's explorer.

**About (13)**
- You → **About**, right below Troubleshooting log: a short paragraph about you, buttons to PRISM's code and your projects on GitHub, your Binance Pay ID and BNB Smart Chain address (each with Copy, and a warning to send only on BEP20), and Telegram, X and email. Every button that leaves PRISM shows ↗.
- The Solana address isn't in yet: the one you sent (`0xAf72…`) is a BNB Smart Chain address, and Solana addresses look different. Send the Solana one and it goes in.

**Tests**
- `Release201Test` (10): Back and Forgot password, the side turn's fade, when a theme shows, night accents on white, an account that backs up stays awake, video known by its name, the 10-minute timer (leaving, coming back, a start after PRISM was stopped), and the About page.

**Test this**
1. Install `PRISM-2.0.1-rc1-arm64-v8a.apk` over 2.0.0. App info says 2.0.1-rc1; you're still signed in and unlocked.
2. Cloud → Add account → phone number → code → type a **wrong** password: **Back** appears next to Forgot password. Tap Back: you're at the phone number again. (Forgot password: try it only on an account with a recovery email you can read.)
3. On Files, copy a video link in another app, come back, tap **Download** on the notice: Media opens at once, with no second of the old side.
4. Media → Settings → Save location → Pick a folder → back out of Android's picker: the page behind the sheet stays blurred.
5. Cloud → Settings → This phone → turn on **Clear copies after I leave**. Play a cloud video, leave PRISM for 11 minutes (home screen, don't close it), come back: Clear downloaded copies shows a smaller size. Then play one, swipe PRISM out of recents, wait 11 minutes and open it: the copies are gone (if Android stopped PRISM, a notice says it cleared them as it started).
6. Share → Receive from another phone: when the ring finishes, the Hub mark slides over smoothly.
7. You → Themes, in **System** at night: change the **day** theme: no icon question, a notice says when it shows. In **Day** mode, change the **night** theme: PRISM stays in day.
8. On a night theme, lock the video player: the swipe-to-unlock is in the theme's colour.
9. Pull down on Cloud's home: the page fades, the mark turns, the page comes back and the file count counts up. Pull down on Cloud → Settings too.
10. With All files access off: Cloud → Settings → Folder backup → Allow all files access → turn it on → Back: the warning is gone at once.
11. With two accounts, turn on a folder backup for the account that's **not** on screen. Close PRISM, take a photo in that folder, wait a few minutes: it goes up without opening PRISM.
12. Turn off Wi-Fi and data, play a cloud video, minimize: it becomes the video box, not the audio bar.
13. You → About: the buttons open GitHub, Telegram, X and your email app; Copy copies the Pay ID and the address.

## 2.0.0 · 2026-12-15 · stable

**PRISM 2.0.0 is the first stable release.** It's rc42's app, unchanged: you tested rc42 on your phone and found no bugs. You asked: "fix the github repo. Readme.md, installation, guide, screenshots … change the package name and check if the privacy policy needs to change or not for latest rc42 … I would like to keep the logging system, but privacy policy says no crash reporting … clear this type of statements … upload rc42 (with a fresh version code) as stable release."

**A real app, not a test build**
- Version **2.0.0**, code **351**.
- The stable app's package is **`dev.nostafobic.prism`** and it's signed with **your own release key**. The test builds (debug and optimized) keep `dev.nostafobic.prism.debug` and the public test key, so the two install side by side. Moving from rc42 means signing in and unlocking the cloud once in the stable app; INSTALL.md explains it.
- The release build reads the key from `local.properties` or the environment (`PRISM_RELEASE_*`, the keystore as a path or base64), never from git. Without it the release APKs come out unsigned and the build says so; the same for the built-in Telegram app ID (`PRISM_TELEGRAM_API_*`).
- The release has PRISM's Telegram app ID built in (from this build environment, like the test builds), so Cloud goes straight to the phone number; nobody has to visit my.telegram.org.
- One test (`Rc33Test`) assumed every build asks for an app ID; it now expects the right first step for both kinds of build. Full suite: 775 tests; the only other failure, `Beta88Test` (a 30-second timeout while the machine was busy), passes on its own.

**Privacy policy 2026-12-15.1** (PRISM shows it once)
- **Crash reports and the log, said plainly.** The old short version said "no crash reporting", which wasn't the whole truth: PRISM does record crashes, on the phone. It now says what really happens: a crash is saved on the phone (You → Last error report) and in the troubleshooting log; nothing is ever sent automatically; it leaves the phone only when you copy or share it yourself, to whoever you choose. PRISM still has no crash-reporting service.
- Brought up to date with rc27–rc42: several Telegram accounts (up to 5, each kept apart), each folder backup's account, the channel photo (rc42), PRISM's own Telegram app ID, Live Updates, and the photos permission only kept for old camera-roll backups.
- Security problems now go to a private report (SECURITY.md).

**The GitHub repository, ready to be public**
- A new **README** (what PRISM is, screenshots, install in three steps, privacy, FAQ), a step-by-step **INSTALL.md** (which APK, unknown apps, Play Protect, moving from a test build, checking an APK is genuine, install problems) and a rewritten **GUIDE.md** for today's four sides.
- **SECURITY.md**, **CONTRIBUTING.md**, **CODE_OF_CONDUCT.md**, bug and feature forms for issues, and a pull-request checklist.
- New screenshots from the app as it is now (taken out of the README again after the release, at your word: popular apps' READMEs go without them; the logo stays).

**Test this**
1. Install `PRISM-2.0.0-arm64-v8a.apk` from the release. It installs **next to** rc42 (two PRISM icons); App info says version 2.0.0.
2. Open it: the tour, then the privacy page. Read the short version: the second point is about crash reports and the log staying on the phone. Agree.
3. Cloud → Connect Telegram: PRISM doesn't ask for an app ID; sign in, unlock with your passphrase; your files are there.
4. You → Troubleshooting log → Share log: Android's share sheet opens and nothing is sent until you pick an app.
5. Once all is well in 2.0.0, uninstall the rc42 app.
6. On GitHub (once it's public): the README shows the logo, badges and screenshots; Issues → New issue offers the bug and feature forms.

## 2.0.0-rc42 · 2026-12-15

On `main`, after rc41 (you tested it on your phone and it's merged). rc40's minimize work is still only on its own branch, `rc40-minimize`. You asked: "prism cloud channel doesn't have a channel picture. So, use prism's default logo as backup channels picture", and, with a screenshot of the phone sign-in: "there a space while the keyboard appears while entering phone number. And the upper part got overlapped to phones status bar."

**Your PRISM Cloud channel shows PRISM's logo**
- In Telegram, the PRISM Cloud channel had no photo, just a plain letter. It now gets PRISM's default logo (the white mark on the dark tile, as in the original app icon), whatever icon or theme you use in PRISM.
- This happens on its own once your cloud is open: right after you set it up on a new account, or the next time you open PRISM for an existing channel. It's done once per channel. If you set your own photo for the channel, PRISM never replaces it, and if you remove the logo, it stays removed.
- If Telegram can't take the photo right then (offline, or it asks PRISM to wait), PRISM tries again the next time the cloud opens.
- Telegram shows a "channel photo updated" line in the channel, as it does for any photo change. PRISM's file list ignores it.

**No gap above the keyboard, nothing under the status bar**
- Your screenshot: while you typed the phone number, a blank band sat between the page and the keyboard, and the top of the page (the PRISM Cloud logo and the line under it) slid under the phone's status bar.
- The cause: PRISM didn't tell Android how to make room for the keyboard. So Android moved the whole window up, and the page also made room for the keyboard. With both, the top went under the status bar and an empty band was left above the keyboard.
- Fixed: only the page makes room now, and the window stays put. This covers every page in PRISM with a text box (sign-in, passphrase, Download's link box, searches, Hub settings, the clipboard), not just the sign-in, and the Broadcast window's title box too.
- New tests check the logo picture (size, colours, fits Telegram's round crop) and that PRISM's windows make room for the keyboard this way.

**Test this**
1. Install over rc41. Open Cloud on a signed-in account and wait until your files show. In Telegram, open the archive: **PRISM Cloud** has PRISM's logo as its photo.
2. In You → Style, pick another theme or app icon, then close and reopen PRISM: the channel keeps the default logo.
3. If you use a second account, switch to it in Cloud: its channel gets the logo too once it opens.
4. Cloud → Add account (or sign out of one and sign in again), then tap the **Phone number** box: the keyboard opens with no empty band above it, the top bar stays below the status bar, and you can still scroll to **Next**.
5. Type a code, then on the next steps type a passphrase: the same, no band and nothing under the status bar.
6. Media → Download: tap the link box and type. Do the same in Cloud → Search, Files → Search and Hub → Settings → Port: each box stays visible above the keyboard.
7. Rename something (a sheet with a text box): the sheet still sits right above the keyboard.

## 2.0.0-rc41 · 2026-12-15

On its own branch, `theme-title-fit`, built from rc39 (rc40's minimize work stays on `rc40-minimize`). The owner, with a screenshot of the Cloud's Photos: "can you fix this "Photos" text? … Affected themes are: crema, pitlane, gallery, aurora … the albums button adopts and make space ("Albums" text gone, only icon). But it doesn't happen with the mentioned themes."

**PHOTOS keeps one line beside Albums**
- Your screenshot: the title broke into "PHOTO" and "S" while the Albums button kept its word.
- The cause: the button checks whether the title, the word and the account photo fit on the line, and drops the word when they don't. The check left out the gap between the title and the button, so a title that came within that gap of the end kept the word and was squeezed onto two lines. It depended on the theme's face, the phone's width and the text size, which is why only some themes showed it on your phone.
- Fixed: the check counts the gap. Where the title needs the room, the button shows the albums icon alone, as it already did in the other themes. The same button on the Files side's Images is fixed too.
- A new test goes through every theme at three phone widths and five text sizes, with and without a second account, and fails if the word stays beside a title on two lines.
- Still a limit: on a narrow phone with two accounts, Zest, Obsidian and Slate can't fit PHOTOS even beside the icon alone, so the title still wraps there.

**Test this**
1. Install over rc39 (this build doesn't have rc40's minimize changes). In You → Style pick **Crema**, open Cloud → Photos: PHOTOS on one line, with the Albums icon alone beside it if the word doesn't fit.
2. Do the same in **Pitlane**, **Gallery** and **Aurora**.
3. Tap the Albums icon: the Albums page opens.
4. On the Files side, open Images in the same themes: the title stays on one line there too.
5. Pick a theme that was fine before (Light or Dark): the word "Albums" still shows when there's room.

## 2.0.0-rc39 · 2026-12-15

The owner, with rc38's log and an older one: "Now I can't download anything, the app crashes when I click on analyse button … Maybe, it's because … we tried to compact the app by removing unnecessary codes. Cause before that, it was fine."

**Analyze works again**
- Your log: Analyze closed PRISM with `NoClassDefFoundError: …ExtraFieldUtils`, caused by "AsiExtraField is not a concrete class". It happened while yt-dlp was unpacking its Python.
- The cause: yt-dlp's library unpacks Python and FFmpeg with a zip library that creates some of its parts by name while it runs. When the release build trims unused code (R8), it couldn't see those uses, so it removed what's needed to create them. The unpacking then failed and PRISM closed.
- Why it showed up now: yt-dlp unpacks again only when the archive's size changes. Your phone had both unpacked long ago, so this never ran. rc36 made the archives smaller (the "compacting" you mention), so every phone had to unpack again and hit the fault. Downloads went through the same unpacking, so they failed too.
- Fixed: the build keeps those parts. Each release build now checks that they're still there after trimming, and the build stops if they aren't, so this can't ship again.
- And if the download engine ever can't start, Analyze shows "The download engine couldn't start on this phone…" instead of closing PRISM, and the log keeps the cause.
- Nothing else changed: the smaller archives from rc36 stay.

**Test this**
1. Install over rc38 and open Download. Paste a YouTube link and tap **Analyze**. The first time takes a few extra seconds while the engine unpacks; then the video's details should show.
2. Download it as a video, then on the **Audio** tab as MP3 (the MP3 is made by FFmpeg, which the same unpacking sets up).
3. Try a link from another site (for example a public Instagram, X or Facebook video). Those always go through yt-dlp.
4. Close PRISM from recent apps, open it again and analyse another link: it should be quick now, with no unpacking.

## 2.0.0-rc38 · 2026-12-15

The owner, with a recording and a screenshot, before the stable build: "When I search for a file and hold it, it doesn't select, instead it navigates to its folder … add hold to select feature in search section too … do whatever I want (download, move, share, everything that a normal select option allows)" and "the logos in the lock screen stays the default dark and light mode logo, they don't change if the theme is changed."

**Hold to select in Search**
- Your recording: holding a result on the Cloud's Search opened the folder it's in (Download, with 75 items), so the file was lost among the others. On the Files side's Search a hold did nothing.
- Now, on both sides, holding a result picks it, as in any folder. Tap other results to pick them too; keep your finger down after the hold and move it to pick a run of results. The keyboard closes so the actions show.
- The top bar shows how many and how big, with Select all; Back or the × ends it.
- The actions are the folder's own, the same code: on the Cloud, **Save**, **Move**, **Share**, **Delete** and **More** (Open in another app, Rename, Move to album, Move to the Safe, Move or Copy to another account, Star, Details, Invert selection); on Files, **To cloud**, **Move**, **Copy**, **Delete** and **More** (Share, Star, Compress to ZIP, Move to album, Rename, Details, Move to the Safe, Invert selection).
- What the hold used to do is still there: pick one result on the Cloud, then **More → Show in folder**.
- Move's folder list starts in the folder the picks are in, when they're all in one.
- After a delete or a move, the results update in place (no grey placeholder rows).
- With **All accounts**, a selection is one account's: picking a result from another account says so. Switching between This account and All accounts ends the selection.
- On the Cloud, **Move to the Safe** from Search opens the Safe (to unlock it, or set it up) with the picks waiting, as from a folder.

**The lock screen's logo follows your theme**
- The lock screen showed the plain PRISM tile: dark on light themes, light on dark ones, whatever theme you'd chosen.
- It now shows the theme's own app icon, as in Settings' App icon list: Velvet's on Velvet, Linen's on Linen, and so on, by day and by night.

**Test this**
1. Cloud › Search: type a name, hold a result. It should be ticked, with "1 selected" at the top and Save, Move, Share, Delete, More at the bottom, and the folder should not open.
2. Tap two more results: "3 selected". Try **Save**, then **Share**, then **Move** into another folder; each should work as it does in a folder.
3. Pick one result, **More → Show in folder**: its folder opens, as a hold did before.
4. Pick a result and **Delete** it: it leaves the results.
5. Hold a result and, without lifting your finger, move down: the results in between get picked.
6. Files › Search: type at least two letters, hold a result, then try **Copy**, **More → Compress to ZIP** and **Delete**.
7. With two accounts: Search › All accounts, pick a result of one account, then tap one of the other: a note should say to pick from one account at a time.
8. Turn on **Lock PRISM** (tap your photo at the top › App lock), pick a colourful theme (Velvet, Matcha…) and lock PRISM: the logo on the lock screen should be that theme's icon. Switch Day/Night and check both themes.

## 2.0.0-rc37 · 2026-12-15

The owner, with a recording and two screenshots: "Full screen→minimize. There is no animation/transition while switching", "the pause button on the continue watching listed videos doesn't feel centered", and "put albums inside photos section, both for Cloud and files side … This will keep the ui clean and minimalistic."

**Full screen → minimize glides into the box**
- Your recording: after the cut from full screen to the page, the box only faded in where it sits, a little small at first, then popped to its size. It was finishing an entrance that had been paused while the player covered the page.
- Now the box starts where the upright player shows the video (as wide as the screen, in its middle), then glides down into its corner, its corners rounding and its shadow coming as it lands. Its pause and close buttons come in over the last part. It's the player's grow out of the box, the other way.
- The screen's turn itself stays a cut, as you asked in rc31: nothing spins.
- Remove animations (Android's developer options) puts the box straight in its corner.

**Play marks in the middle**
- Continue watching's play mark sat about 3.5 dp right of its circle's middle: a fixed 3 dp nudge on top of the icon set's own lean. It's now placed by the triangle's own measure, as the player's button has been since rc32, in every icon style.
- The same for the floating box's play button (when paused) and the round play button of the songs' mini bar.

**Albums inside Photos**
- The Cloud's Photos and the Files side's Images have an **Albums** button beside their title. It opens the Albums page: Sort photos the first time, then your albums two to a row, with Edit albums beside the page's title.
- The Cloud and Files homes no longer have an Albums section. New photos are still sorted in the background as the home opens, as before.
- Back from an album goes to Albums, and from Albums to Photos (or Images).
- With large text, or the account chip beside it too, the button shows only its icon, so the title keeps one line.

**Test this**
1. Play a wide video in full screen, then swipe down (or press Back). After the screen turns, the video should glide from the middle of the page into the box in the corner, with no fade at the corner.
2. Do it again from Cloud › Videos and from Files › Videos; also with the phone held upright and auto-rotate on.
3. Videos page: the play mark in each Continue watching card sits in the middle of its circle. Pause the floating box: same for its play mark. Play a song and pause it: same for the mini bar's play button.
4. Cloud › Photos: tap **Albums** beside the title. Sort photos if you hadn't; open an album, go Back (Albums), Back again (Photos).
5. Files › Images: the same.
6. Cloud and Files homes: no Albums section. Take a new photo, open the Files home, then Images › Albums: it's sorted into an album.
7. With two Cloud accounts: Photos shows Albums and the account chip; switching account on the Albums page stays on Albums.
8. Turn on large text (or ColorOS's larger text): Photos' title stays on one line, Albums shows as an icon if it can't fit with its word.

## 2.0.0-rc36 · 2026-12-15

The owner's stable audit: "look for … code that is slowing the app or trash code that can be removed/shrunk safely". The owner said yes to the three safe items (no bigger changes before stable). Nothing on screen changes.

**Smaller download engine**
- FFmpeg's folder no longer carries the 59 files no FFmpeg or ffprobe library loads: the GLib object system and its type files, extra FFTW precisions, HarfBuzz add-ons, the V4L helper plugins, static libraries and a header. Worked out from the libraries themselves for each CPU type, not from a list of names.
- Python's folder no longer carries QuickJS's 6 MB static library and the parts of Python yt-dlp never imports (test modules, lib2to3, curses, readline, venv, xmlrpc, wsgiref, dbm), with the terminal libraries only they used.
- The build now stops if anything kept would miss a library it needs.
- On a 64-bit ARM phone: about 18 MB less in the unzipped engine (9.9 MB FFmpeg, 8.4 MB Python), and 6.4 MB less both in the APK and in the copy of its libraries Android unpacks: about 31 MB less in all.
- The first Analyze or download after updating unpacks the engine again, once (a few seconds longer).

**FFmpeg's library path**
- PRISM's own FFmpeg and ffprobe runs (a song's cover, companion art, the player's Fix, the file check, a broadcast's audio languages and subtitles) now find their libraries the way yt-dlp's runs do: Python's folder first, then FFmpeg's. This FFmpeg needs five libraries only Python's folder has, so those runs could fail to start before.

**Test this**
1. Update over rc35 (don't uninstall). Note PRISM's app size in Android's Settings › Apps › PRISM › Storage before and after: about 30 MB smaller once the first download has run.
2. A YouTube video in HD (picture and sound joined): it downloads and plays with sound.
3. A song as MP3: it has its cover in the player and in another music app.
4. A link that isn't YouTube (e.g. Vimeo, SoundCloud or X): Analyze shows its formats and the download finishes.
5. If a video says it was saved without an index and can't jump, tap Fix in the player: it finishes and the video jumps again.
6. Broadcast a video with two audio languages and subtitles; in the browser, switch the language and turn subtitles on.

## 2.0.0-rc35 · 2026-12-15

The owner, with three recordings: "Move finger to select… with a seamless scrolling animation and with an optimal sensitivity", "the full screen→minimize animation still not seamless… a little screen shaking/stuttering", and face recognition with a People section (questions first; not built yet).

**Move a finger to select**
- Like Google Photos: hold a photo, video, series card or file row. It's picked and selecting starts, as before. Keep your finger down and move it: everything between that item and your finger is picked, in reading order. Move back and what's no longer between is unpicked again. What you had picked before stays as it was.
- Hold something already picked and move: the run is unpicked instead.
- While selecting, you don't need the hold: drag sideways first, starting on an item, and the run is picked at once. Dragging up or down still scrolls.
- Near the top or bottom of the list, the page scrolls by itself. It starts slowly, so you can pick a row or two. It speeds up the deeper your finger goes (fastest over the top bar or the bottom bar) and the longer you stay there. It stops when your finger leaves the edge or lifts. One soft tick for each change, never a buzz.
- Works in Files (photos, Videos and series, every folder's rows), the Cloud (the same) and Media › Library (videos, series, songs). The photo grids had a simpler version since beta25; they now scroll the same way and take the sideways start too.

**Full screen → minimize without the shake**
- Your recording showed two things. First, the picture sped into place and stopped dead, then sat on black for about 0.2 s while Android turned the screen and drew the page. Second, right after the cut the page jumped up by the status bar's height for about 0.05 s, then dropped back.
- The jump: the full-screen player hides the status and navigation bars, and they slide back in as PRISM comes forward. PRISM's top bar, pages, notices and tab bar followed them frame by frame. They now keep the bars' room whether the bars show at that moment or not, so nothing moves. The same goes for the picture viewer, which hides the bars too.
- The pause: the player now leaves as soon as you let go. The picture carries on from your finger's speed and slows to rest just as the page comes. How long that takes is learned on your phone each time, so a quick phone and a slow one both land smoothly. Back and the minimize button do the same from a standstill.

**Face recognition (People)**
- Not built yet. Questions about it are in the chat, and the plan is in NEXT_SESSION › Face recognition plan.

**Test this**
- [ ] **You → About PRISM** reads `2.0.0-rc35 (343)`.
- [ ] Files › Videos: hold a video, keep your finger down and move it across and down. Every video between is picked, and moving back unpicks them. Lift: the selection stays.
- [ ] Keep moving to the bottom bar: the list scrolls by itself, slowly at first, faster further down and the longer you stay. Move back up a little and it stops.
- [ ] While selecting, drag sideways from a video (no hold): a run is picked. Drag straight up or down: it scrolls, nothing is picked.
- [ ] The same in a folder's rows (Files › Browse), Files › Photos, a series, the Cloud's Videos and Photos, and Media › Library.
- [ ] Hold a picked item and move: the run is unpicked and the rest stays picked.
- [ ] Full screen video, swipe down the middle and let go (slow, then a quick flick): the picture keeps moving and settles as the page comes. No pause on black, and the page and the top bar don't jump. Try Back and the minimize button too.
- [ ] Do it three or four times: from the second time on it should match your phone's timing even better.
- [ ] Open a picture in the viewer, tap to hide its bars, then go back: the page underneath doesn't jump.

## 2.0.0-rc34 · 2026-12-15

The owner: "Now part C" (several accounts, part C: backup and transfers across accounts, with moving and copying between accounts that they said yes to).

**Folder backup, one list for the phone**
- Cloud › Settings › Folder backup is still one list. With two or more accounts, each folder you back up shows its account's small round photo on its row: tap it to choose which account the folder goes to. A folder you turn on goes to the account on screen.
- Looking from another account, a folder says "Backed up to @handle".
- Your accounts count as one: before a file goes up, PRISM checks every account on this phone (the file's name, size and date, and its content). A file any account already has isn't uploaded again, so the same photo never ends up in two accounts. Backup says "Same file already in @ada's cloud, skipped".
- Changing a folder's account: what's already backed up stays where it is; new files go to the account you picked.
- Signing out of an account stops the folders that went to it, so their files don't start going to another account on their own.
- Folders turned on before rc34 go to your first account, as before.

**Backup shows every account**
- Backup lists the transfers of every account. With two or more accounts each row starts with its account's photo; a file moving to another account shows both photos with an arrow.
- Stop on a row stops that file in its own account. Stop all, Clear and Retry all work for every account. The notification already counted every account.

**Move or copy to another account**
- Why: the suggestion you said yes to: "select in one account, Move to @other".
- Select files or folders in the Cloud, then More → **Move to @bea** or **Copy to @bea** (with three or more accounts: "another account", then pick one). The other account's cloud opens if it was resting, you pick a folder there, then confirm.
- Each file is downloaded to the phone and uploaded to the other account, encrypted with that account's key. A move deletes it from this account only once it's there; a copy leaves this account's file alone. Folders come with everything inside. One row per file on Backup, with both photos.
- Not offered in the Safe: the Safe's files stay behind its own lock.

**Upload to PRISM Cloud from other apps**
- The share sheet uploads to the account on screen. With two or more accounts it shows that account's photo and name; tap the photo to pick another. The last folder used is remembered for each account.

**Space on this phone**
- Free up space looks in every account's cloud for exact copies of phone files. Bring back downloads each file from the account that has it (an account that's resting wakes for it).
- Telegram's cache (videos you streamed) stays under 512 MB for all accounts together: each account keeps its share.
- The cloud marks on the Files side count every account's files.
- "Delete this phone's backups" with two or more accounts stops only the folders going to that account.

**Test this**
- [ ] **You → About PRISM** reads `2.0.0-rc34 (342)`.
- [ ] With one account, Folder backup, Backup and the share sheet look as before.
- [ ] Cloud › Settings › Folder backup with two accounts: turn on a folder. Its row shows the account on screen's photo. Tap the photo, pick the other account: the toast says where it now goes.
- [ ] Switch accounts: the folder says "Backed up to @handle" (the other account).
- [ ] Put a photo that one account already has into a folder that backs up to the other account, then Back up now: Backup shows "Same file already in @…'s cloud, skipped", and the other account doesn't get it.
- [ ] Start an upload in each account: Backup lists both, each with its photo. Stop one row: only that one stops. Stop all stops both.
- [ ] Select a file in the Cloud → More → **Copy to @other**, pick a folder, Copy: it shows on Backup with both photos; switch accounts: the file is there, and the first account still has it.
- [ ] Same with **Move to @other** and a folder: it arrives with what's inside and leaves the first account.
- [ ] Share a picture from Gallery → Upload to PRISM Cloud: the sheet shows the account on screen; tap its photo, pick the other, Upload: it goes to that account.
- [ ] Settings → Free up space finds copies from both accounts; Bring back returns them.

## 2.0.0-rc33 · 2026-12-15

The owner: "Start part B" (several accounts, part B: switching and adding, with the colour ring and searching every account at once that they said yes to).

**Switching accounts**
- Why: your words for the feature: "switch between multiple accounts with one click", "swipe account bar (upper right corner) to switch accounts like google", "a compact account switch in the cloud's explorer, videos, pictures, documents and everywhere".
- Swipe on your photo in the Cloud side's top bar, sideways or up and down: the next account's photo and name slide in, with a tick. Swiping the other way goes back. A tap still opens You.
- With two or more accounts, a small round photo sits at the top right of Files, a folder, Photos, Videos, Audio, Documents, Search and Backup. With two accounts a tap switches to the other; with more, it opens the list of accounts. A swipe on it works too.
- The page swaps to the same place in the other account: a folder is found there by its path (Trips › 2024), Photos stays Photos; a folder the other account doesn't have shows its home.
- The account you leave locks its Safe. Each account keeps its own Safe, with its own PIN or password and fingerprint.
- Each account has a colour, a thin ring round its photo (blue, green, amber, violet, pink, teal), the same in every theme and kept when accounts come and go. With one account there's no ring and no chip, so nothing changes.

**Adding an account, and Settings**
- Cloud › Settings: the account card has a round switch button on its right. It lists the accounts (the one on screen ticked, a red mark on one with a problem, "Asleep" for one resting) and Add account.
- **Add account** at the bottom of Settings: the new account's sign-in opens on Files (phone, code, password or QR, then its own passphrase or recovery key). Your other accounts stay signed in and unlocked. Cancel (or Back) gives up and puts the account you were on back on screen.
- With two or more accounts, the actions say which account they're for: **Sign out of @handle** (that account leaves PRISM, the next one comes on screen, its files stay in Telegram), **Forget @handle's key on this phone** (the others stay unlocked), and Start over names the account whose cloud starts over.
- Signing in to an account that's already on this phone signs the second copy out again and says "@handle is already on this phone".
- You: the account card shows the account on screen with its ring and lists your other accounts; a tap switches.

**Search all accounts**
- Search has "This account" and "All accounts" (with two or more accounts). All accounts searches every account's cloud at once, on this phone, and each result says whose it is ("@bea · Cloud / Receipts"). Opening a folder from another account switches to it. The Safes aren't searched.

**Also**
- The red dots on the Cloud tabs count every account's transfers. The cloud's photo albums are sorted again from the account on screen after a switch. The "backed up" marks on the Files side follow the account on screen (part C makes them every account's).
- Folder backup still goes to your first account; part C (rc34) lets each folder choose.

**Test this**
- [ ] **You → About PRISM** reads `2.0.0-rc33 (341)`.
- [ ] With one account, nothing looks different: no ring, no small photo on the pages, "Sign out of Telegram" as before.
- [ ] Cloud › Settings → **Add account** at the bottom: the sign-in opens; sign in with your second Telegram account, choose its passphrase (or enter it, if it already has a PRISM Cloud). Your first account stays signed in (switch back: no passphrase asked).
- [ ] Start adding a third and press Cancel (or Back): you're back on the account you were on, and the list has two.
- [ ] Swipe left, right, up and down on your photo in the top bar: the accounts change with a slide and a tick. A tap opens You.
- [ ] Open a folder that both accounts have (same names), then tap the small photo at the top right: the other account opens in that folder. A folder only one has: the other opens on its home.
- [ ] In the Safe of one account, switch: the other account opens on its cloud, and going back the first Safe asks to unlock.
- [ ] Search → All accounts: results from both, each with its @handle. Open a folder from the other account: PRISM switches to it.
- [ ] Settings → switch button: both accounts, the one on screen ticked. **Sign out of @second**: you're on the first, still signed in; the second is gone from the list. Add it back afterwards.
- [ ] Sign in to the same Telegram account twice: "… is already on this phone", and the list keeps one.
- [ ] After a few minutes on one account, the other shows "Asleep" in the list; switch to it: it opens in about a second. (If you can, send the beta log afterwards: it says how much memory the second account's Telegram takes.)

## 2.0.0-rc32 · 2026-12-15

The owner (with a screenshot of the paused player): "Start building part a for multi account feature. And, the pause button of prisms video player doesn't look centralized fix it too." Their answers to the plan's suggestions: yes to searching every account at once, moving or copying between accounts, a colour ring per account, and an idle account going to sleep.

**The play button, centred**
- Why: measured in your screenshot. The play triangle sat about 3.5 dp right of the ring's centre. The icon sets draw their triangle right of the middle already (to look centred on its own), and PRISM pushed it a little further, so the two added up.
- Now each icon style's triangle is placed by its own measure: its box sits a twelfth of its width right of the centre, half way between "box centred" (looks too far left) and "point of balance centred" (looks too far right). The same button is on the video player and on a song's player page. The pause bars were already centred.

**Several accounts, part A: the engine (nothing new on screen yet)**
- Why: the first of three parts. Each Telegram account needs its own sign-in, keys, folder list, Safe and files on this phone, and PRISM kept one of each.
- Now each account keeps its own: its Telegram session and files, its cloud's keys and cached folder list, its Safe (with its own fingerprint key), starred folders, previews, opened copies, upload places and Free up space list. The account you have keeps everything where it always was, so updating changes nothing and signs nothing out.
- The phone's Telegram app ID is shared by every account.
- Playing from the cloud: an address now says which account it's from. Your account's addresses stay exactly as they were, so Continue watching keeps playing them.
- An account that isn't on screen and has nothing to do for 5 minutes closes its connection to Telegram to save memory and battery (its Safe locks). It opens again by itself in about a second for a video, a backup, an upload to carry on, or when you switch to it.
- The cloud's notification and its Stop all count every account's transfers.
- Folder backup keeps going to your first account until part C lets each folder pick its own.
- Up to five accounts. Adding, switching and signing out of one come in part B (rc33).

**Test this**
- [ ] **You → About PRISM** reads `2.0.0-rc32 (340)`.
- [ ] Pause a video (in full screen and in the small player): the play triangle looks centred in its ring. Try it with two icon styles (**You → Style → Icons**, e.g. Light and PRISM).
- [ ] After updating, open Cloud: you're still signed in and unlocked, your folders, stars, previews and Safe are as before (Safe: PIN or password and fingerprint still open it).
- [ ] A video in **Continue watching** that you started from the cloud before updating still plays from where you left it.
- [ ] Upload something and lock the screen: the notification shows it and Cancel stops it. Folder backup still runs.
- [ ] **Settings → Clear downloaded copies** and **Free up space / Bring back** work as before.

## 2.0.0-rc31 · 2026-12-14

The owner (with a screen recording and two screenshots): "Fix the transition effect while minimizing a video, the screen should stay static without showing any transition effect or black flash screen that feels like stuttering. Look for similar issues and fix them all. Also, the audio text went vertical suddenly … This is only happening with the larger ones. … Also, prism doesn't remember which subtitle I used last time (talking about individual video)." The same message asked for several Telegram accounts at once: that is planned (N-305) and is built from rc32, in parts.

**Minimizing a sideways video, and opening it again from the small box**
- Why: measured frame by frame in your recording. Android's part was already a quick cut; the turn you saw was PRISM's own. After the screen turned upright, PRISM drew the picture as it had been (turned on its side, full size) on black and spun it into place, and only then did the page appear and the picture shrink into the box. Opening the box again grew the video upright, waited about a second on black, then turned and spun again.
- Now nothing spins after any turn of the screen: the picture is simply in its new place (also when you tap full screen, or turn the phone).
- Minimizing from full screen: the picture keeps going down and in as you let go, and the app is there with the small box holding the video. No upright step on black, no turn.
- Tapping or swiping up the small box of a wide video opens it in full screen at once, showing the box's picture until the video draws. Upright videos still grow out of the box as before.
- PRISM's main screen and the broadcast watch screen ask Android for a cut instead of its turning picture too, so coming back from a sideways video (or turning the phone) doesn't show the old screen turning over black.

**A long audio track's name**
- Why: in Audio and subtitles, the chosen track's name sits beside "Audio". It was allowed to take the whole row, so "Audio" was squeezed into a column of letters.
- Now the name takes at most half the row and ends in "…"; the title keeps its line. The same in every settings section that shows its choice at the end (themes, the app lock's delay).

**The subtitle you picked, per video**
- Why: PRISM remembered only one subtitle language for all videos. A video with two English tracks (full and SDH), a track you chose for that one video only, Off for one video, or a subtitle file you loaded came back as something else.
- Now each video keeps its own: the exact track (by language, name and which of the look-alikes), Off, or the subtitle file you loaded from the phone (while the phone still lets PRISM read it). Other videos still start in the language you picked last.

**Test this**
- [ ] **You → About PRISM** reads `2.0.0-rc31 (339)`.
- [ ] Play a wide video (it goes full screen). Swipe down the middle or press Back: the picture drops and you're on the page with the small box playing. No turning picture, no spin, no black moment.
- [ ] Tap the small box: the video is in full screen at once. Same with a swipe up on the box. With the rotate lock on, or an upright video, it grows out of the box as before.
- [ ] In full screen, tap the full screen button off and on, and turn the phone (auto-rotate on): the picture is in its new place without spinning.
- [ ] A broadcast you watch: full screen on and off, no turning picture over black.
- [ ] Audio and subtitles on the video with the long track names: "Audio" on one line, the track's name cut short with "…".
- [ ] Pick the second English subtitle (or Off) in one video, close it, play another video, then open the first again: it's back on the one you picked. Load a subtitle file into a video, close and reopen it: the file is on again.

## 2.0.0-rc30 · 2026-12-14

The owner: "Our stable version is almost ready, now we need to work on smoothness. 1. The transitions are not seamless, it feels like there's a tiny stutter before ending transition (video attached). 2. Similar stutter detected in the progress bar of the storage info card (video attached). 3. Look for similar lags, stutter across the app and fix and ensure a seamless navigation and a smooth experience. 4. I don't like the fonts of linen and velvet, they looks cheap, use bold, modern fonts."

**The stutter at the end of every page change**
- Why: measured frame by frame in your recording (120 Hz). A page slid in smoothly, each frame moving a little less, then the very last frame jumped about 11 px into place. Every spring stops once it's within 1 % of where it's going and jumps the rest. For a move measured in pixels that's nothing, but a page's move is a share of the screen's width, so that last 1 % was 1 % of the width.
- Now those moves finish to within half a pixel, so the page eases into place with nothing left to jump. Same for: going deeper and back in every explorer, switching tabs, turning to another side, pop-up sheets rising, the picture viewer opening, zooming and closing, the sides menu, the player shrinking to its small box and back, its zoom to fill, the welcome tour, the Cloud and Files photo grids' landing, the transfer ring, the notice card's pop, the Hub's Start/Stop button and the player's middle controls.
- Pressing: every card and button springs back when you let go, and that bounce was cut off a third of the way through (the same 1 % rule on its size), ending with a small jump at the card's edges. It finishes the whole bounce now.

**The storage card's bar**
- Why: the same. Your recording shows it growing about 1 px a frame, then the last 7 px in one frame.
- Now it eases to its end. It's also drawn without rebuilding the card on every frame of its fill. The progress bars for downloads and transfers end the same smooth way.

**Lags found and fixed elsewhere**
- Opening a page (and Back): every raised card drew its own soft shadow the first time it appeared, on the screen's own thread, and a card that lifts when pressed drew a second one that only shows while held. The Files home built about 18 as Back began, which is the short freeze at the start of Back in your recording. Cards of one size now share one shadow, made once and kept, and a press's shadow is made the first time you press. Lists build them once instead of for each row that scrolls in.
- See-through themes (Linen, Matcha, Murano, Obsidian, Velvet, Tide, Aurora): while a page moved, the textured background worked out the outline of every card on both pages again on every frame, with slow shape maths. It now just adds the outlines together, which costs next to nothing.

**Linen and Velvet: bold, modern fonts**
- Linen: Bricolage Grotesque ExtraBold for titles, Manrope for everything else (was Instrument Serif and Instrument Sans).
- Velvet: Plus Jakarta Sans ExtraBold for titles, Figtree for everything else (was Cormorant Garamond italic and Mulish).
- The Hub's web pages use them too when the phone shows one of these themes. Fonts under the SIL Open Font License, as before.

**Test this**
- [ ] **You → About PRISM** reads `2.0.0-rc30 (338)`.
- [ ] Files: open a kind (Images) and go back, several times. The page should glide all the way into place with no flick at the end. Same going into folders, Cloud's explorer and Settings pages.
- [ ] Switch tabs (tap and swipe) and turn to another side from the sides menu: no flick as they settle.
- [ ] Files home: the storage bar grows and stops smoothly each time you come back to Browse.
- [ ] Back to the Files home from a kind: it starts moving straight away, without the short freeze.
- [ ] Press and release a kind tile or album card: it sinks and springs back fully, no tick at the end.
- [ ] Open and close a pop-up (⋯ on a file), the picture viewer (tap a photo, pinch, double-tap, swipe down), the sides menu.
- [ ] You → Themes → Linen, then Velvet: page titles in heavy modern lettering, everything else in a clean sans. Open the Hub's page in a browser while in each: the same fonts.
- [ ] A see-through theme (Aurora or Linen): switch tabs and go in and out of pages; the cards' frosted look is as before.

## 2.0.0-rc29 · 2026-12-14

The owner: "Remove File→Kinds→Downloads section, and remove Files→Places→Starred section. Also, if I navigate to Files→Places→Download and press back, it goes back to internal storage, where it should be in the files home page. Fix this type of loophole. And I have sent you an poorly organized button structure screenshot [the Save location sheet]. Fix it and search for similar issues across the app. Also, if you find similar loopholes in the cloud side … fix them too."

**Files home**
- Kinds: Downloads is gone (Places → Download is the same folder). The six kinds left fill three even rows.
- Places: the Starred row and the list it opened are gone. Folders you star still show in Places, a tap away. A starred file keeps its star in lists.

**Back goes where you came from**
- Why: Back climbed to the parent folder, wherever a folder had been opened from. Places → Download, then Back, went to Download's parent, Internal storage.
- Now every explorer remembers the page each place was opened from, and Back (or the title's back arrow) returns there. Places → Download → Back is the Files home again. Download → Holiday → Back is Download, then the home. A folder you reach by going in from Internal storage still climbs back the way you went in.
- Files: Download, Camera and your starred folders under Places; the Upload picker behind Cloud's Upload (it's the same browser).
- Cloud: a starred folder or a backup folder (Folders backed up, Camera backup, App backups, From phone) under Places used to go back to the top of the cloud (Cloud Explorer); now it goes back to the Cloud home. A folder opened from Search (or a file held there to show its folder) goes back to Search, with the Files tab where it was before. Upload here and Edit albums go back the same way.

**Buttons laid out evenly**
- Save location: Downloads / PRISM, Pick a folder and Custom path were three buttons of three widths under "Current · …". They're one set of full-width rows now: an icon, a line saying what each does, and a tick on the one in use (the picked folder's name or the typed path shows under it). The two that lead to another step show an arrow. TalkBack reads them as a set of choices, the one in use selected. Custom path's folders are rows too, not buttons of every width.
- Searched the app for the same thing: a stack of buttons of mixed widths, or a lone button as wide as its words in a card where everything else fills the width. Made full width: Media › Settings (Change folder, Diagnostics and cleanup), Files › Settings (Allow / Review in Android settings, Forget what you watched), Hub › Settings (Back to 8080, Stop the hub, now with its stop icon), Cloud › Backup › Folder backup (Allow all files access, between two full-width buttons) and Hub › Share › Receive (Stop, where Accept and Decline fill the width). The rest already lined up (Cloud › Settings, the Safe's settings, the sign-in steps, button pairs).

**Test this**
- [ ] **You → About PRISM** reads `2.0.0-rc29 (337)`.
- [ ] Files › Browse: no Downloads among the kinds, no Starred in Places. Star a folder (open it, tap the star): it shows in Places.
- [ ] Places → Download → Back: the Files home. Places → Download → a folder → Back → Back: Download, then the home. Internal storage → Download → Back: Internal storage. The title's back arrow does the same.
- [ ] Cloud › Files: a starred folder or Folders backed up under Places → Back: the Cloud home. Cloud › Search, open a folder → Back: Search again.
- [ ] Cloud › Files › Upload, then Places → Download in the picker → Back: the picker's home; Back again: where you pressed Upload.
- [ ] Media › Settings › Change folder: three even rows, the one in use ticked; pick a folder and reopen: it's ticked with its name. Custom path lists folders as rows.
- [ ] Media, Files and Hub › Settings: each card's button is as wide as the card.

## 2.0.0-rc28 · 2026-12-14

The owner, before stable: "check for deep security risk test one last time before stable release … after the start up page, the homepage appears for a fraction of a second before showing privacy policy … I can skip the privacy policy? Though the app doesn't work after that … in the default dark mode, the options buttons are less blurry, and on the other theme, they are full blurry … make every theme's options buttons like the default dark theme. Don't touch the tab bar … typing a wrong pin automatically switches to password and says it's a wrong password where it's a wrong pin."

**The privacy policy, a page of its own**
- Why the home showed first: the policy was a pop-up over the home screen, so the home appeared as the tour ended and the pop-up slid up over it.
- Why it could be skipped: a pop-up closes when dragged down, tapped outside or backed out of. Agreeing was the only way it was meant to go, so it went from view while its empty window stayed over PRISM and took every touch. That's why nothing worked afterwards.
- Now it's a full page in the tour's look: the tour ends straight into it (the opening fades into it when only the policy is new), its words rise in, and Agree and continue and Close PRISM sit at the bottom. Nothing drags it away. Back goes from the full policy to the short version, then closes PRISM, like Close PRISM. PRISM's home isn't even drawn until you agree, then the page fades out over it.
- Before you agree, PRISM doesn't read the clipboard, and its share-sheet entries (quick download, Send with PRISM Hub, Upload to PRISM Cloud) open PRISM on the privacy page instead of doing anything. Quick download used to look the link up straight away. A shared link waits and is offered once you agree.

**A wrong Safe PIN stays a PIN**
- Typing a PIN shows "Unlocking…" for a moment, which took the PIN pad away, and the choice of pad or keyboard was kept on the pad's page. It came back as this phone's default, the keyboard, until a PIN had opened the Safe once. The choice is now kept above that step. The message names what you typed: "That PIN doesn't open the Safe." (six digits) or "That password doesn't open the Safe."

**Option buttons see-through in every theme**
- The see-through themes (Tide, Obsidian, Velvet, Aurora, Linen, Matcha, Murano) frosted the texture under every card, and the bold themes covered it almost fully, so only Dark and Light showed it through their buttons.
- Photos, Videos, Audio and Documents (Cloud, Files, Share's Send), Hub's tiles and the album cards now show the texture through them as Dark's do, in each theme's own colours, quieter than on the page. Tide's tile shows as much of its weave as Dark's (measured). Gallery's covers a little more (87 % instead of 80 %) so its quietest grey still reads at 4.5:1. Bigger cards (the Telegram Cloud card, settings sections) keep their theme's look. The tab bar is untouched.

**Security check before stable** (everything else checked out: the hub's server, pairing and sessions, the cloud's and the Safe's encryption, the downloader's command line, the log, secrets on the phone, notifications)
- App lock: a pop-up left open when PRISM locked is a window of its own and sat above the lock cover, readable and usable. Pop-ups (and the QR scanner) now hide while PRISM is locked and come back after you unlock. Screen readers can no longer read or press what's under the cover.
- App lock: Upload to PRISM Cloud in the share sheet listed every cloud folder by name without asking. It and Send with PRISM Hub now ask for your fingerprint, face or screen lock first while PRISM is locked; turning it down closes them.
- Watching or sending to another phone: the other phone's certificate authority, once you confirmed its fingerprint, was trusted for every secure connection PRISM makes. A phone you'd watched could have stood in for other sites PRISM reaches (thumbnails, subtitles, YouTube pages) from the same Wi-Fi. It's now trusted only for that phone's own address.
- .xapk installs: the game-data folder named inside the file wasn't checked, so a crafted file could put a `.obb` file outside Android/obb. Only a package name is taken now.
- Opened Safe files: their readable copies were deleted when the Safe locked, but stayed if Android closed PRISM with the Safe open. They're also deleted at the next start now.
- Known and unchanged (decided before): a 6-digit Safe PIN is easier to guess than a password for someone who has your Telegram account (the setup screen says so, N-48); the fingerprint for the Safe is checked by Android's prompt, and the kept key is protected by the phone's keystore without being tied to the fingerprint itself.

**Test this**
- [ ] **You → About PRISM** reads `2.0.0-rc28 (336)`.
- [ ] Clear PRISM's storage (or install fresh) and open it: opening, tour, then the privacy page, with no glimpse of the home in between. Drag down on it, tap around it: it stays. Read the full policy, press Back (short version), Back again (PRISM closes). Open again and Agree: the page fades into the home.
- [ ] Before agreeing, share a YouTube link to "PRISM quick download": PRISM opens on the privacy page; after Agree the link is offered.
- [ ] Safe: tap Use PIN instead, type a wrong PIN: the pad stays, "That PIN doesn't open the Safe." Then type the right PIN.
- [ ] Tide (and another see-through theme, and a bold one such as Cognac): Cloud › Files. The weave shows through Photos, Videos, Audio and Documents as in Dark; the tab bar is as before.
- [ ] App lock on ("When I leave"): open any pop-up (a file's ⋯), go home, come back: only the lock cover shows; unlock and the pop-up is back.
- [ ] App lock on: share a photo to "Upload to PRISM Cloud" from the gallery: the fingerprint is asked before the folder list shows; cancel and it closes.
- [ ] Hub › Connect to another PRISM phone, send a file and watch a broadcast: both still work.

## 2.0.0-rc27 · 2026-12-14

The owner, with a picture of Cloud › Files in Dark: "Can you compact every buttons that looks like a box shape? … you can place the texts beside the icon … No matter how we upgrade the background, it'll still look cheap, cause the option buttons are cheap too. We need to do something for them so that they seamlessly adopt the bg."

**Cards that belong to the page**
- Why they looked cheap: every card was an opaque slab of one grey with the same grey line all round it. Over the woven background that reads as stickers on fabric: the weave stops dead at every edge, and nothing says where the light comes from.
- Now each card is raised out of the page instead. The page's weave carries on through it, quieter (about a third as strong), so card and page are one material. The edge catches light at the top and fades away towards the bottom where the flat grey line was, a faint sheen sits along the top, and a soft shadow sets the card on the page.
- In every theme: Light and Dark as above; the bold themes (Crema, Zest, Pitlane, Gallery, Indigo, Cognac, Slate) keep their solid colour blocks, with only a hint of the weave, the lit edge and the shadow; the see-through themes keep their frosted cards and gain the shadow.
- This isn't rc5's frost, which rc7 took back: nothing is blurred and nothing follows the cards as you scroll, so it costs nothing. Chips, icon buttons, fields, the selection and Send bars that float over lists, pop-ups and the QR code's frame stay solid, so words over moving content stay sharp. Every theme's words on cards were measured over the weave at its lightest and darkest and still read (body text at least 4.5:1).

**Compact buttons**
- Photos, Videos, Audio and Documents (Cloud and Files homes) and Share's Send kinds are compact tiles with the icon beside the words: 64 dp tall instead of 112, so the four take about 100 dp less. A long name ("Installed apps") goes on to a second line between its words. On a narrow phone with large text (ColorOS's bigger text included) they go one to a row, so no word is cut short.
- Albums: the picture fills the card edge to edge and is lower (it sat in a frame inside the card, a box in a box), with the name and count under it.
- Hub's Remote access card and the Safe card are lower too, with closer edges.

**Small things**
- Dark's Safe card was a grey gradient (it took Dark's white accent). It's a deep violet now, as in Light; themes with an accent of their own keep theirs.
- "Albums" floated well above its cards because its row was as tall as the pencil button. It now sits as close to its cards as "Kinds" to its tiles; the pencil is still 48 dp to touch.

**Test this**
- [ ] **You → About PRISM** reads `2.0.0-rc27 (335)`.
- [ ] Dark (your theme): Cloud › Files. Photos, Videos, Audio, Documents are low tiles with the icon beside the words; look closely at a card: the weave runs through it faintly, its top edge is lighter than its bottom edge, and it casts a soft shadow. The Safe card is violet.
- [ ] Scroll Cloud › Files and Files › Browse quickly: no stutter compared with rc26.
- [ ] Files › Browse and Hub › Share › Send: the kinds are compact; "Installed apps" wraps to two lines and its row grows with it.
- [ ] Set Android's font size to the largest: the kinds go one to a row, no word cut off.
- [ ] Albums: the pictures fill the cards' tops; "Albums" sits close to its cards and the pencil still opens Edit albums.
- [ ] Hub › Remote access is a low card.
- [ ] Try Light, Cognac and Obsidian: cards look raised in each; words read on every card.
- [ ] Hold a tile and start a swipe (rc26's fix): no box inside it.

## 2.0.0-rc26 · 2026-12-14

The owner's batch before stable: "I can't see/download any photos/videos/any files while uploading anything. Can it be fixed or is it telegram restriction? … it allows the user to create multiple folders with under same name … there is no individual stop uploading button in the backup section … what's the reason behind this huge storage consumption?" (Android: Data 8.37 GB, Cache 0 B).

**Photos, videos and downloads open while something uploads**
- Not a Telegram limit: PRISM ran downloads on the same one-at-a-time queue as uploads, so opening a photo waited for the whole upload (your log: nine photos held for 100 s by a 4.7 GB backup, all done within 10 s of Stop). Downloads now have their own lane, three at a time, beside the upload. Telegram sends and receives over separate connections.

**One name per folder**
- New folder and Rename say "A folder called “Photos” is already here. Choose another name." as you type (any mix of capitals counts), and Create or Rename stays off until the name is free. Two quick taps on Create no longer make two folders.
- A folder or file moved next to one with the same name takes "Name (2)".

**Stop one transfer**
- Every waiting or running upload and download in Backup (Active) has its own Stop. Only that file stops; the rest carry on. A stopped upload's parts already sent are removed from Telegram, as with Stop all. A folder-backup file you stop is tried again on the next backup run.

**PRISM's storage**
- What filled it: a file shared into PRISM Cloud from another app is copied into PRISM first, so its upload can carry on after PRISM closes. If that upload was carried on after a restart, or stopped, the copy stayed for good, and Clear cache can't reach it (your log: an 8.8 GB video at 12:16; 8.23 GiB plus about 140 MB of PRISM's own data is the 8.37 your phone shows). The copy now goes when its upload finishes or stops, and copies nothing uses any more go when PRISM starts. **Your 8 GB comes back the first time you open rc26.**
- The cache (what Clear cache removed, about 16 GB by your log's free space) was Telegram's copies of videos you streamed and files PRISM opened. Telegram's cache is now trimmed to 512 MB every six hours when nothing is moving, copies of opened cloud files are kept up to 1 GB (newest first), a file saved to Downloads doesn't keep a second copy in the cache, and upload scratch files left by a PRISM that closed mid-way are removed at start.
- Cloud › Settings › This phone: "Clear downloaded copies" shows how much they take and also empties Telegram's cache.
- The beta log now says where PRISM's storage goes at each start ("PRISM's storage: files … · cache …", folder names only).

**No box inside a held card**
- In the see-through themes (Linen, Matcha, Murano, Obsidian, Velvet, Tide, Aurora), holding a big tile (Photos, Videos … on Files, Cloud and Share), an album or the Safe card (as at the start of a swipe) showed a square-cornered dark box inside it: Android's shadow under the card, which treats it as solid. The lifted card's shadow is now drawn only outside it and sinks with it. Dark and Light have solid cards, so it never showed there.

**Smaller buttons on the Cloud card**
- Upload, Folder and Sync are 48 dp pills with the icon beside the word, like PRISM's other buttons (they were 84 dp tiles with the icon above). On a narrow phone with large text the icon steps aside so the word stays whole, and with very large text the three stack one under another.

**The log stays in the stable release**
- You → Beta log is now **You → Troubleshooting log**, and it's in every build, the stable release too (it was in test builds only). Same rules: on by default, on the phone only until you share it, never codes, passwords, keys, phone numbers or message text. The privacy policy says so (version 2026-12-14.1), so PRISM shows it once more after this update. Its storage line names only PRISM's own folders.

**Test this**
- [ ] **You → About PRISM** reads `2.0.0-rc26 (334)`.
- [ ] Android's Settings › Apps › PRISM › Storage: open PRISM once, wait a minute, look again: Data is back to a few hundred MB.
- [ ] Start a big upload (a long video), then open a few cloud photos and a video, and save one file: they open and save while the upload goes on.
- [ ] Cloud explorer: New folder with the name of a folder already there (try other capitals too): the dialog says so and Create stays off. Rename a folder to a sibling's name: the same.
- [ ] Upload three files; in Backup › Active tap Stop on the second (waiting), then on the first (running): only they stop; the third uploads. Stop a folder-backup file: the backup goes on with the next.
- [ ] Cloud › Settings › This phone: the Clear downloaded copies button shows a size; tap it: the size drops.
- [ ] In Linen or Aurora: put a finger on the Photos tile on the Files tab and hold it, then swipe up: the tile sinks with a soft shadow under its edges and nothing dark shows inside it. The same on an album and on Cloud's Safe card.
- [ ] Cloud: the card's Upload, Folder and Sync are slim pills in one row, and each still opens what it did. With Android's largest text size they stack and every word reads whole.
- [ ] After updating, the privacy policy shows once (version 2026-12-14.1) and its log section says the stable release keeps it. You → Troubleshooting log: size, toggle and Share log work as before.

## 2.0.0-rc25 · 2026-12-14

The owner's batch of 2026-12-13 (› rc25 plan in NEXT_SESSION): "in pitlane theme, the video buffering logo animates in white colour, while it should be purple/violate. Also, to video watching-time indicator in continue watching list (check the other themes too). Also, the app opening animation lags just before it finishes it (when vibrates) … It's like a mini stutter. … I can still notice some stuttering while switching tabs/sides. One more thing, when I swipe to switch tabs, some buttons got smaller and curved. Fix them (example: the broadcast tab logo in hub)." And: fix the four themes whose colours are hard to read (Matcha, Zest, Murano, Pitlane) with the colours in `docs/redesign/theme-roles.json`. No redesign work (N-293). Decisions N-294 to N-298.

**Your theme's colour on videos, never white**
- The buffering mark in the player, the seek bar, the up-next ring and the "how far you got" bar on Continue watching and the video cards now use your theme's colour, made light enough to read over a dark picture. It used to fall back to white when the theme's colour was dark (Pitlane's violet, Crema's and Linen's blue, Gallery's and Cognac's red, Zest's purple).
- Themes whose colour is already bright keep it as it is. Light and Dark (grey accents) keep their blue and white.

**Matcha, Zest, Murano and Pitlane are easier to read**
- Their page, card, line and text colours and their accents come from the generated colour roles: every text colour reads at 4.5:1 or more on the page, cards and wells, and the accent at 3:1.
- Matcha's accent is now pink, Murano's jade, Zest's a deeper purple, Pitlane's a deeper violet. The splash screens follow.

**The opening ends smoothly**
- The app behind the opening is now built only once every opening has stopped moving (1.72 s), and the opening waits for a few smooth frames before it fades. It used to be built at 1.2 s, in the middle of the movement, which made the hitch you saw.
- The vibration at the end is gone: it came from the closed sides menu saying "landed" when the app was built.
- Aurora's stars and light now ease to a stop, Matcha's bubbles finish sooner, and six openings land their name by 1.7 s instead of up to 1.9 s.

**Switching tabs and sides is smoother**
- Measured first: during every tab change and side turn, the tab bar's colour change made the app rebuild the bar on each of about ten frames. Now only the icon and the word are redrawn. Building the new page or side once, at the start of the move, is the cost that remains.

**Tab icons no longer shrink or tilt**
- When a tab lights up, its icon used to start at 70 to 80 % of its size and turned (the "smaller and curved" look), and on two quick changes in a row the new tab could squeeze its icon and clip it round. Now the icon only grows a little and settles, upright, and a tab is never narrower than its icon.
- The tab's name fades in once its pill has room, instead of being cut mid-word while the pill grows.

**Test this**
- [ ] **You → About PRISM** reads `2.0.0-rc25 (333)`.
- [ ] Pitlane: play a video on a slow connection (or seek far ahead): the buffering mark is violet, not white. Continue watching's bar is violet too. Try Crema, Linen, Gallery and Cognac as well.
- [ ] Matcha, Zest, Murano and Pitlane (You → Style): text on pages, cards and pop-ups reads clearly; buttons use the new accent.
- [ ] Open PRISM from the launcher a few times, in two or three themes: the opening runs to its end without a hitch and without a buzz.
- [ ] Switch tabs by tapping and by swiping, and turn between sides: the moves look smoother than in rc24.
- [ ] In the Hub, swipe quickly from Share to Broadcast and back: no icon gets smaller or tilts; the lit tab's name fades in.

## 2.0.0-rc24 · 2026-12-13

The owner, after trying rc23: "Zoom to fill works, ambient mode doesn't. Investigate it and remove the zoom to fill button from the three dot menu." Decision N-292.

**Ambient mode now shows in full screen too**
- What was wrong: PRISM turns a wide video sideways into full screen by itself, and rc23 kept the glow to the upright view, as YouTube does. So it hardly ever showed: only when a wide video was turned back upright, or around a tall video.
- Now the black bars beside the video in full screen glow too, each in the colour of the picture next to it.
- The glow is now a soft reflection of the picture's nearest half on each side (it used to be one stretched copy). The light right beside an edge matches the picture there, and colours from the far side of the frame never show.
- It fades out while the screen turns and comes back at the picture's new place.
- If your phone can't read the video's frames, ambient mode can't show. When **You → Beta log → Keep a detailed log** is on, the log now says so ("Ambient mode: the picture's frame couldn't be read" or "… read all black"), so a log you send tells us.

**Zoom to fill: the pinch only**
- **⋯ → Zoom to fill** is gone from the menu; spread or pinch two fingers as before.

**Test this**
- [ ] **You → About PRISM** reads `2.0.0-rc24 (332)`.
- [ ] Play a colourful wide video; it turns sideways into full screen. The black bars at the left and right glow softly in the colours of the picture beside them, and change with the scenes without flicker.
- [ ] Turn the phone upright (or tap the upright button): the glow fades while the screen turns, then shows above and below the video.
- [ ] Zoom to fill with a pinch: the picture covers the bars. Pinch back: the glow is there again within a second.
- [ ] **⋯** has **Ambient mode** but no **Zoom to fill**. Ambient mode off: plain black bars, upright and in full screen; it stays off after closing the player.
- [ ] If the bars stay black with ambient mode on: turn on **You → Beta log → Keep a detailed log**, play a video for a few seconds, then **Share log**.
- [ ] Playing stays smooth with the glow on (120 Hz).

## 2.0.0-rc23 · 2026-12-13

The owner: "Hey, can you add YouTube's ambient mode and zoom to fill feature? And also, when I try to pull down the control center or notification panel, the volume/brightness changes. Can you fix that too?" Decision N-291.

**Pulling down the notification panel or control centre no longer changes brightness or volume**
- In full screen the bars are hidden, and the swipe that brings them back also reached the player: from the top left it changed the brightness, from the top right the volume, from the middle it began to minimize the video.
- A swipe that starts at the top edge of the screen (the status bar's height and a little more) is now left to the phone, upright and in full screen. So is one that starts at the bottom edge (home and recents), and a slanted pull doesn't seek either. The same swipes a little further in work as before.

**Zoom to fill, as on YouTube**
- In full screen, spread two fingers on the video: it grows to fill the whole screen, its edges cropped, and "Zoomed to fill" shows for a moment. Pinch in to see the whole picture again ("Original"). The picture follows your fingers and settles when they lift; a pinch never counts as a swipe or a tap.
- A tall video watched upright zooms the same way.
- It stays as you left it for the next videos and when you turn the phone, until the player closes. Upright, a wide video always shows whole (as YouTube does).
- No pinch needed: **⋯ → Zoom to fill** turns it on or off wherever it applies.

**Ambient mode, as on YouTube**
- Upright, the video's own colours now glow softly into the black above and below it (or beside a tall video), following the scenes: a small copy of the picture is taken every second while it plays, blurred, and faded in over the last.
- Full screen keeps its black bars, as YouTube does.
- It's on by default; **⋯ → Ambient mode** turns it off (remembered).

**Test this**
- [ ] **You → About PRISM** reads `2.0.0-rc23 (331)`.
- [ ] Play a wide video in full screen. Pull the notification panel down from the top left, then the control centre from the top right, then from the middle: brightness, volume and the video stay as they were (no brightness or volume bar appears, the video doesn't start to shrink).
- [ ] Swipe up from the bottom edge to go home in full screen: no volume or brightness change. Back in the player, swipe up or down a little further in on the left and right: brightness and volume still change.
- [ ] Upright, pull the notification panel down over the player: nothing changes in the player.
- [ ] In full screen, spread two fingers on the video: it fills the screen and "Zoomed to fill" shows. Pinch in: the whole picture again, "Original". Try it while the controls show and while they're hidden; a two-finger touch doesn't pause, skip or seek.
- [ ] Zoomed, play the next video and turn the phone upright and back: still zoomed in full screen, whole upright.
- [ ] **⋯ → Zoom to fill** in full screen does the same as the pinch.
- [ ] Upright, play a colourful video: its colours glow above and below it and change with the scenes, without flicker. Pause and jump: the glow follows the new picture.
- [ ] **⋯ → Ambient mode** off: plain black around the video; close and open the player: still off. Turn it back on.
- [ ] Minimize a zoomed video and a glowing one to the floating box: the picture shrinks cleanly, nothing spills outside the box.
- [ ] Playing stays smooth with the glow on (the owner's 120 Hz phone).

## 2.0.0-rc22 · 2026-12-13

The owner, with a recording of a tab change and two of ColorOS (Weather and the app drawer): "Fix this blur issue while changing tabs. And no more different texture. Make every theme's texture like linen. Also, I want you to implement the swipe up blur effect on the upper part of the screen like the video I sent you. Make the swipe up effect exactly like them (compare them after implementation). And change the refresh icon colour according to theme. Now, it's always white." And earlier: "Yes, reword the upload note". Decision N-290.

**Changing tabs: no more frosted patches on the wrong page**
- Since rc21, the background blurs its texture under see-through cards (Obsidian, Velvet, Tide, Aurora, Linen, Matcha, Murano). While a tab changed, the page coming in already blurred it at full strength before it showed, and the page going out kept doing so while it faded. In the recording, the page being left showed soft blurry patches shaped like the new page's cards.
- Each page now tells its cards how much of it shows while it glides in or out (and while sides turn). The background blurs under them only that much, so the frost fades in and out with its page.

**One texture, Linen's, in every theme**
- Every theme now has Linen's fine woven texture, at the same size. Each theme's strength is set so the weave stands out about as much on its page as on Linen's (a little more on the night themes' dark pages, as Cognac's did). Words read on it as before (checked for every theme; Zest's and Pitlane's darkest threads are a touch lighter so their grey text keeps 4.5:1).
- The 15 other textures are gone from the app (about 2.3 MB smaller); the hub's web pages get the same weave.

**Pages blur and dim under the top bar as they scroll up, like ColorOS**
- Measured from the recordings and matched: what scrolls up under the top bar gets softer the higher it goes. A row just under the bar is softened but still reads, higher up it blurs into a dim haze under the bar and the status bar, and the bar's own words stay sharp. Only the page blurs; the background and its texture stay as they are, as ColorOS's wallpaper does.
- At rest nothing is blurred: the zone ends where pages start, and reaches further down once the page has scrolled.
- It replaces the solid strip of page colour behind the top bar. Phones without live blur (Android 11, low-memory phones, blur turned off) keep the strip.

**Pull to refresh in the theme's colour**
- The PRISM mark that turns while a page refreshes (and the three dots at a page's end) took the text colour, which is white in every night theme. It now takes the theme's own colour: Cognac's cherry, Aurora's mint, Velvet's peach, Tide's cyan, Pitlane's violet… (another of its colours where that one wouldn't stand out on the page). Dark keeps white, its own colour.

**The upload speed-limit note says what's going on**
- When Telegram slows this account's uploads, the transfers list used to say Telegram does this "to free accounts from time to time". That wasn't right: Telegram slows accounts without Premium once they have uploaded a lot (tens of GB), and Premium lifts it. The note now says so: "Telegram is limiting this account's upload speed. It does this to accounts without Telegram Premium once they have uploaded a lot; Premium lifts it. PRISM keeps going at the speed Telegram allows."

**Test this**
- [ ] **You → About PRISM** reads `2.0.0-rc22 (330)`.
- [ ] In **Aurora** (then Velvet, Tide, Obsidian), switch between Cloud's tabs by tapping and by swiping. No blurry patches appear on the page being left or before the new page shows; the cards' frost comes and goes with their page.
- [ ] Look through a few themes, day and night: each has the same fine weave as Linen, about as visible, and the words read on it.
- [ ] Scroll a long page (Cloud › Search results, Files, Library) up slowly. Rows going under the top bar soften, then blur and dim under the bar and the status bar; the bar's words and buttons stay sharp. At the top of a page at rest, its title is sharp.
- [ ] Compare with the Weather app or the app drawer: the same feel.
- [ ] Pull a page down to refresh in a night theme: the PRISM mark is in the theme's colour, not white.
- [ ] Scrolling stays smooth with the blur (the owner's 120 Hz phone).
- [ ] A big upload on an account Telegram is slowing: Cloud › Transfers shows the new words under the progress bar, and uploads keep going by themselves.

## 2.0.0-rc21 · 2026-12-13

The owner: "the blur effect isn't properly implemented in the new themes … everything's okay on the older day themes and default night theme is okay too. And, can you remove the texture move when scrolling? Also, uploads become so slow, it stops every 2-3 seconds. It says telegram is limiting the upload speed … Investigate this first. Find root cause. Check if it's an app side error or not." Decision N-289.

**Frosted cards in the glass themes**
- Obsidian, Velvet, Tide and Aurora draw their cards (and You's and Settings' section cards) as see-through tinted glass, but nothing behind a card was blurred. Since rc18 put a texture behind the pages, it showed through every card **sharp**: clear glass, not frosted. On a dark card it stood out about four times as much as on a light one, which is why the day themes looked fine.
- Now the page blurs its texture under those cards, as much as the tab bar's glass blurs. A card shows a soft glow of the texture and the theme's colours, like frosted glass. Around the cards the texture stays sharp. It follows the cards as you scroll.
- The day glass themes (Linen, Matcha, Murano) get the same frosting; their light cards hid most of the texture anyway, so they change little. Indigo, Cognac, Slate (solid cards), Dark and the other day themes are unchanged.
- Checked theme by theme: the tab bars, mini player, pop-ups and notice card were already blurring the same way in every theme, and are unchanged.

**The texture holds still**
- The theme's texture no longer moves when you scroll (rc18 moved it at a quarter of the scroll). Pages now scroll over a still texture. The hub's web pages too.

**Uploads: "Telegram is slowing uploads" (investigated, no change)**
- The stop-and-go (a burst, then a 2–3 s pause) is Telegram limiting the account, not a PRISM error. Telegram tells free accounts to wait a few seconds between pieces once they have uploaded tens of gigabytes. TDLib waits and carries on by itself, and PRISM shows the notice when Telegram says so. Telegram Premium lifts the limit (Telegram's default figure: uploads up to 10× faster). PRISM's side was checked: it prepares the next part while one uploads and sends nothing twice. Two uploads at once wouldn't help, since the limit is per account.

**Test this**
- [ ] **You → About PRISM** reads `2.0.0-rc21 (329)`.
- [ ] Pick **Aurora** as the night theme (then Velvet, Tide, Obsidian) and open **Cloud**, **You** and **Settings**. The texture behind each card is soft and blurred while it's sharp around the card, and the card's words read as before.
- [ ] Scroll a long page in one of them. The texture behind stays still, and the blurred patch stays exactly under each card as it moves.
- [ ] Hold the logo and switch sides. During the turn a card may show the sharp texture for a moment; once the turn ends the cards are frosted again.
- [ ] Day: **Linen**, **Matcha**, **Murano** look as before or slightly softer under the cards. **Indigo**, **Cognac**, **Slate**, Dark and the other day themes look as in rc20.
- [ ] Open a pop-up (e.g. the player's Playback) in a night theme. It's blurred as before.
- [ ] Open the hub's page in a browser and scroll it. The texture stays still.
- [ ] A big upload on a free Telegram account that has already uploaded a lot still goes in bursts with "Telegram is slowing uploads". That's expected (Telegram's limit); it keeps going on its own.

## 2.0.0-rc20 · 2026-12-13

The owner: "add a progress notification for automatic folder backup. Now, it doesn't show a live progress bar for folder backup. Look out if it lacks somewhere else, and fix it." Decision N-288.

**Folder backup shows its progress**
- While a backup pass uploads, its notification reads like the other transfers': **"Backing up 3 of 40 files"**, the file going now and how much of the whole pass is done ("IMG_2041.jpg · 1.05 GB / 4.00 GB"), the speed and time left by PRISM's name, a **bar for the whole pass**, and **Stop**. Before, it only said "Uploading 3 of 40".
- **Stop** stops this pass only: backup stays on, and the next check (hourly, or a new file) carries on. The file it was sending leaves Backup's list (a stop isn't a failure).
- While files go up it asks to be a **Live Update** (Android 16: a chip with the percentage in the status bar); the minute spent looking for new files doesn't.
- On the lock screen it says only "Backing up to PRISM Cloud", no file names. Tapping it opens Cloud.
- A backup's files no longer also show on the cloud transfer notification (one notification, not two).

**Copy, Move and Compress to ZIP in Files** (the other place without progress)
- They had no progress anywhere, and **leaving the Files screen stopped them** halfway. They now keep going when you leave the screen or PRISM, one at a time in the order you asked.
- One that takes more than a moment shows a notification: "Copying 3 items to Download", the item going and "1.20 GB / 3.40 GB", the speed and time left, the bar, and **Cancel** (a half-copied file is removed; the originals stay). "Copying stopped" says so in PRISM.
- Checked and already fine: downloads, cloud uploads and downloads (with Bring back, Save all, folder uploads and the Apps backup), and the hub's sending and receiving all had live bars.

**Test this**
- [ ] **You → About PRISM** reads `2.0.0-rc20 (328)`.
- [ ] Turn on Folder backup for a folder with a few big files (or tap **Back up now**), then pull down the notification shade: "Backing up 1 of N files", the file's name, "x MB / y GB" for all of them, the speed and time left, and a bar that fills across the whole backup (not once per file).
- [ ] On Android 16, while it uploads: a status bar chip with the percentage (if your phone shows Live Updates).
- [ ] Lock the phone while it backs up: the lock screen shows "Backing up to PRISM Cloud" without file names.
- [ ] Tap **Stop** on it: the notification goes, Backup's list doesn't show the file as failed, Folder backup is still on, and the next backup carries on by itself.
- [ ] While a backup runs, upload a file yourself from Cloud: the cloud notification shows your upload (waiting, then going), and the backup keeps its own notification.
- [ ] **Files:** copy a large video (1 GB or more) or a big folder to another folder, then leave Files (or PRISM): the notification shows the bar, bytes and speed, and the copy finishes. Try Move to another storage and Compress to ZIP too.
- [ ] Tap **Cancel** on that notification: it stops, no half-copied file is left in the target folder, and PRISM says "Copying stopped".
- [ ] A small copy (a few photos) finishes without a notification flashing up.

## 2.0.0-rc19 · 2026-12-13

Part C of the owner's batch (NEXT_SESSION › rc17–rc19 plan): night gets as many themes as day. Decision N-287.

**Removed**
- **Kiln, Voltage, Modena, Grove and Fizz** (the owner: "Remove all the night themes except default one"). They are kept in `removed_features/themes-rc19/` with a note on how to bring one back. A phone that used one opens in **Dark**; a phone whose app icon was one of them gets the Dark icon at the next start (PRISM never disappears from the launcher).

**New: seven night themes**, so day and night have eight each. Each has its own fonts (your picks), colours, surface, motion, icons, tab bar, app icon, splash colour, opening, texture and hub web theme:
- **Obsidian:** volcanic black, smoked glass and molten gold. Cinzel titles in capitals and Hanken Grotesk. Glassy ripples. The opening: ripples on black glass, then gold rises through the mark.
- **Velvet:** aubergine, blush and champagne. Cormorant Garamond italic titles and Mulish. Deep velvet folds. The opening: two drapes part.
- **Tide:** deep teal, sea foam and glowing cyan. Quicksand titles and Nunito Sans. Water caustics. The opening: water rises in the tile, the mark bobs up.
- **Aurora:** night sky, star white and a mint glow. Syne titles and Inter. Aurora ribbons and star dust. The opening: stars, sweeping ribbons, the mark lights up piece by piece.
- **Indigo:** indigo dye, raw cotton and saffron. Zilla Slab titles and Work Sans. Shibori rings. The opening: a saffron cloth unfolds, then stitches run under the name.
- **Cognac:** dark leather, cream and cherry. Young Serif titles and Karla. Pebbled leather. The opening: a cherry seal drops and spreads, the mark is pressed in.
- **Slate:** wet slate, chalk and signal yellow. Overpass titles in capitals and Public Sans. Cleft slate layers. The opening: slate layers stack, a yellow sign flips over them.

**Changed**
- **Cognac's cherry is a shade deeper** (#D8304A, planned as #E0344B) so its white button words read at 4.5:1.
- **Tide and Aurora** both glow cyan-green, as planned. They are kept apart: Tide is teal with a cyan accent and rounded type; Aurora is navy with a mint accent and wide type.

**Test this**
- [ ] **You → About PRISM** reads `2.0.0-rc19 (327)`.
- [ ] **You → Themes, Night:** eight themes: Dark, Obsidian, Velvet, Tide, Aurora, Indigo, Cognac, Slate. Kiln, Voltage, Modena, Grove and Fizz are gone.
- [ ] If your night theme was one of the removed five, PRISM opens in **Dark**. If your app icon was one of them, it is the Dark icon after PRISM's next start, and PRISM is still in the launcher.
- [ ] Pick each new night theme (Night at the top). Check its page, a pop-up, the tab bar and a long list while scrolling: the texture is clear, the words read easily (also the grey ones), and the buttons' words are legible.
- [ ] Close PRISM from recents and open it in each new theme: the splash screen is the theme's colour, and the opening ends on that theme's app icon.
- [ ] **You → App icon:** the seven new icons are there; choose one: the launcher shows it.
- [ ] Open the hub in a browser with a new night theme on: the page has its colours, fonts and texture.

## 2.0.0-rc18 · 2026-12-13

Part B of the owner's batch (NEXT_SESSION › rc17–rc19 plan): a texture for every theme that stays, clear like the owner's example. Decision N-286.

**New**
- **Every theme has its own texture** behind its pages (N-286). Each is an original seamless picture made by a new script (`tools/textures/textures.py`: numpy, no outside images or AI services):
  - **Light:** paper with pale fibres;
  - **Crema:** a soft latte-foam swirl;
  - **Linen:** woven linen;
  - **Matcha:** washi paper with long fibres;
  - **Zest:** citrus-peel dimples;
  - **Murano:** marble veins;
  - **Pitlane:** carbon fibre;
  - **Gallery:** raw canvas;
  - **Dark:** satin folds.
  Kiln, Voltage, Modena, Grove and Fizz leave in rc19 (N-284), so they get none.
- **It moves when you scroll**, at a quarter of the page's speed, as if it sat further back. With Remove animations on, it stays still.
- **It runs on under the top bar and the tab bar** (no flat band of colour there), and the frosted tab bar and notices blur it like the rest of the page.
- **Pop-ups show a faint copy** (15 %) on their glass.
- **The hub's web pages have it too**, behind the hub and the broadcast page: the same texture, on the phone's theme (plain Light and Dark follow the browser's light or dark mode). It moves with the page's scrolling and stays still when the browser or phone asks for less motion. The phone sends each texture once a day at most (26–96 KB).

**Changed**
- **How strong each texture is:** as strong as each theme's words allow at the texture's darkest and lightest spots: body text at least 4.5:1, quieter grey text and titles at least 3:1 (Rc18Test checks every theme). No theme's colours needed changing for this.

**Test this**
- [ ] **You → About PRISM** reads `2.0.0-rc18 (326)`.
- [ ] Go through the themes (Light, Crema, Linen, Matcha, Zest, Murano, Pitlane, Gallery, and Dark at night): each page shows its texture plainly, and the words on it read easily, also the grey ones.
- [ ] Scroll a long list (Library, Hub): the texture moves up more slowly than the list. With Android's Settings › Accessibility › Remove animations on, it stays still.
- [ ] Look at the top bar and the tab bar while scrolling: the texture runs on under them without a band, and moves with the rest.
- [ ] Open a pop-up (e.g. Save to): a faint copy of the texture shows on its glass.
- [ ] Open the hub in a computer's browser: the page shows the phone's theme with its texture; scrolling moves it. Change the theme on the phone: the page follows.
- [ ] Switch between your day and night themes a few times: the texture is there at once, without a flash.

## 2.0.0-rc17 · 2026-12-13

Part A of the owner's batch (NEXT_SESSION › rc17–rc19 plan): a file over 8 GB sent from a browser said "There is insufficient storage for this file." Decision N-285.

**Fixed**
- **Big files from the hub's web page are no longer refused** (N-285). The hub had two limits behind that one message:
  - **A largest file of 8 GiB** (8.59 GB). It's gone. Any size goes, as long as there's room.
  - **Twice the file's size free.** A file this phone accepted was first saved in PRISM's cache, then copied into Received, so for a moment it needed its size twice. Now it's written **straight into Received** while it arrives, so it needs its size once. Until it's all in and checked, it's hidden from other apps (a Downloads file) or a hidden `.part` file (a folder chosen with All files access); then it gets its name, " (1)" added if that's taken. Stopped, declined or failed transfers remove it, and so does the next start of PRISM if PRISM was closed half-way. A folder whose app can't be written this way (some cloud folders) is filled the old way, by a copy at the end.
- **The message says which problem it is**, with sizes the way Android writes them:
  - on the web page and on a PRISM phone sending to this one: "The host phone doesn't have enough free space for this file: it needs 9.66 GB and has 5.97 GB free.";
  - for a file passing through the host phone to another device (it's still kept there for a moment): "… to pass this file on: …";
  - if the phone fills up while the file arrives, the same message says how much was still to come.
  The space is checked where the file is going (Received's storage, an SD card if Received is there), less what other transfers still need and 32 MB kept for the phone.
- The web page already handled files past 8 GiB: `tools/hub/big-send-check.mjs` sends a sparse 9 GiB file through the real page in Chromium (pieces past 2, 4 and 8 GiB at their right places, the page's SHA-256 matching the file's).

**Test this**
- [ ] **You → About PRISM** reads `2.0.0-rc17 (325)`.
- [ ] Start the hub, pair a computer's browser and send the ColorOS zip (over 8 GB) to the phone; accept it. It arrives, is checked, and shows "Saved to Received" with its name. Downloads › PRISM › Received has it once, at its full size.
- [ ] While it's arriving, look in Files or Downloads › PRISM › Received: it doesn't show (or only as a hidden `.part` file if Received is a folder chosen with All files access) until it's done.
- [ ] Send a file bigger than the phone's free space: the web page says how much it needs and how much is free, in GB, before anything is sent.
- [ ] Send a big file, and halfway through decline it on the phone (or close the browser tab and wait until it disconnects): nothing half-written stays in Received.
- [ ] From another PRISM phone joined to this hub, send a file bigger than this phone's free space: the sending phone's row shows the same message.

## 2.0.0-rc16 · 2026-12-13

The owner's three points: the app lock's timer, theme chips too small for what's drawn in them, and the example "You" screen's layout (each part its own section) across You and the pop-ups and settings pages where it fits. Decisions N-282 and N-283.

**Fixed**
- **App lock: Lock after 1, 2, 5 or 10 min works** (N-283). PRISM kept the time it went to the background only in memory. When Android closed PRISM in the background to save memory (ColorOS does this within seconds), coming back counted as a fresh start and locked at once. The time is now kept on the phone with its boot count, so the delay holds even after Android closed PRISM. It still always asks:
  - after the phone restarted;
  - after PRISM was closed from the recent apps (where Android reports it) or backed out of;
  - after a crash.
  It counts the phone's uptime, not the clock, so changing the time can't stretch it.
- **App lock: "When I leave" no longer locks again right after you unlock with your PIN.** The screen-lock page counted as leaving PRISM. Turning the lock on had the same problem.
- **Theme chips: nothing inside overlaps any more.** Eight chips shared one row, about 35 dp each on a phone, with a fixed "Aa" and a coloured pill inside that ran into each other (more so with larger text). Each theme is now a small preview of its screen, four to a row (three on a very narrow pop-up). It shows the page colour, "Aa" in the theme's font and a little tab bar in its card and accent colours. Everything inside is sized from the preview itself, whatever the phone's text size. The chosen one has a ring and a check inside its corner.

**Changed**
- **You is made of sections** (N-282), following the owner's example picture:
  - **The account** has your photo, name, handle and how the cloud is ("Connected", or the problem with Reconnect). It also shows what's stored ("In your cloud · 12.4 GB · 312 files"). The whole top row opens Account and cloud settings (chevron), except on the Cloud side.
  - **Themes** has Day theme (sun) and Night theme (moon) with the new previews.
  - **App icon** shows the icon in use large, with its name and what it's doing (on your home screen, or "Linen by day, Grove by night"). Below it is a row of icons: the one in use, your day and night themes' icons, then **+9**, which opens every icon in place. Each icon has a full 48 dp cell. Then **Change with day and night** and **Restore default icon**.
  - **Style**, with Vibration now in it.
  - **App lock**, with Lock after.
  - **About PRISM**, then the last error report and the beta log when there are any.
- **The example's mistakes were left out:**
  - a storage bar out of a made-up 50 GB (PRISM Cloud has no limit);
  - a green online dot beside a "connected" chip that says the same;
  - a check badge cut off by its card's corner;
  - "Current selection" beside a "Selected" chip;
  - a "Restore defaults" button that doesn't say what it restores;
  - chevrons on rows that open nothing;
  - a "Manage …" caption that looked like a link;
  - a subtitle written for designers.
- **The same sections elsewhere:**
  - **Pop-ups:** Audio and subtitles (Audio, Subtitles), Playback (Speed, Sleep timer, Order) and Safe settings (Unlocking, The Safe).
  - **Settings pages:** each side's Settings page gets icons in its section headers. Media's Site cookies is now its own section.
  - **New in the design kit:** `SectionCard`, `SectionHeader`, `SectionLabel`, `ToggleRow(icon = …)` and `GlassDialog(sectioned = true)`. On a pop-up, sections are a step lighter than its glass and have a hairline edge, with corners parallel to the pop-up's.
- **New icons:** palette (Themes) and vibrate (Vibration), drawn for PRISM, with their Phosphor versions for the other icon styles.

**Test this**
- [ ] **You → About PRISM** reads `2.0.0-rc16 (324)`.
- [ ] **App lock** on, **Lock after 2 min**. Go to the home screen, open a few heavy apps, and come back within a minute: PRISM opens without asking. Wait more than 2 minutes and come back: it asks.
- [ ] Same setting: close PRISM from the recent apps and open it again. Note whether it asks (it should, where ColorOS tells Android it was removed from recents).
- [ ] **Lock after: When I leave.** Lock PRISM, then unlock with your PIN instead of your fingerprint: it opens and stays open.
- [ ] **You → Themes:** the previews are four to a row with nothing overlapping, in the day and the night theme, also with the phone's largest text size. Tap one: the ring and the check move to it, and its name shows beside Day theme or Night theme.
- [ ] **You → App icon:** the icon in use is large with its name. Tap **+9** and every icon opens below. Pick one: you're asked first, as before.
- [ ] **You:** each part is its own card. The account card's row opens Account and cloud settings (not on the Cloud side). "In your cloud" shows the size and number of files once the cloud is open.
- [ ] Player → ⋯ → **Playback**, and **Audio and subtitles**; Cloud → Safe → **Safe settings**: their parts are cards.
- [ ] Each side's **Settings** page: section headers have icons. Media → Settings has **Site cookies** as its own card.

## 2.0.0-rc15 · 2026-12-13

Phase 1 of the upload investigation: an interrupted upload no longer sends again what it already sent. Part sizes, the order of parts, encryption and the cloud's format are unchanged. Decision N-281.

**Changed**
- **Interrupted uploads carry on from where they stopped** (N-281):
  - **What keeps the parts:** network loss, Android stopping a backup job, PRISM being closed, or a temporary Telegram error. The parts already in your cloud channel stay there, with PRISM's note of where the upload was. The next attempt sends only the parts not sent yet:
    - **Retry** on Backup, or uploading the same file to the same folder again;
    - the next start of PRISM, for an upload PRISM was closed during;
    - the next backup run, for a backup.
  - **What still deletes them:** **Stop all**, turning folder backup off, a changed file, or Telegram refusing the upload for good. The parts are deleted, as before.
- **Backups carry on across runs:** a large backup Android stops part-way continues in the next run, instead of starting over every time.
- **A failed part is tried again:** up to 5 tries, waiting 2, 4, 8 and then 16 s, and always at least as long as Telegram asks. A wait Telegram asks for of more than 5 minutes stops the upload with its parts kept. A refusal (for example no permission to post) isn't retried.
- **A changed file is never mixed with old parts:**
  - Each part sent is fingerprinted (SHA-256). When an upload carries on, PRISM rebuilds the parts already sent from the file and checks each fingerprint, including the part that was going out when it stopped.
  - If anything differs, the old parts are deleted and the file goes up again with a completely new encryption key and nonce prefix.
  - Downloads still check the whole file's SHA-256.
- **Old upload notes are cleaned up:** an upload not carried on for 7 days has its parts deleted when the cloud opens. Notes from before rc15 (without fingerprints) and damaged ones are cleared once.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-rc15 (323)`.
- [ ] Upload a big file (2 GB or more) and turn on airplane mode half-way. When it fails, turn the network back on and tap **Retry** on Backup: the progress starts from where it was, not from 0.
- [ ] Upload a big file and close PRISM from the recent apps half-way. Open PRISM again: the upload carries on from its last part. The beta log has "already sent match the file: carrying on from part N".
- [ ] Put a big file in a backed-up folder. Let the backup start, then turn Wi-Fi off (with Wi-Fi only on) so Android stops it. Turn Wi-Fi back on: the next run carries on instead of starting over.
- [ ] Start a big upload and tap **Stop all**: it stops and nothing is left behind (the beta log says its parts are deleted).
- [ ] Download a file that carried on after an interruption: it opens fine (its SHA-256 is checked on the way).

## 2.0.0-rc14 · 2026-12-13

Phase 0 of the upload performance investigation (the owner's 10 GB uploads): the beta log now times every part of every cloud upload, so a slow upload can be measured on the phone. Logging only: uploads work exactly as before (part sizes, order, retries, encryption). Decision N-280.

**Changed**
- **Upload timing in the beta log** (N-280, tag `upload`): each upload gets a short random tag (like `u3fa2`) and these lines:
  - **start:** size, encrypted or not, part size, number of parts, and parts already sent if it carries on.
  - **per part:** its size, then where its time went: waiting for the part (reading and encrypting it), PRISM's gap between messages, TDLib starting, sending (with its MB/s), and Telegram storing it; plus speed-limit notices, flood waits and repeat sends during it.
  - **done:** total size and time, overall and sending speed, idle time split into those parts, speed-limit notices (first and last time) and flood waits.
  - **failed / stopped:** at which part, after how long, why (Telegram's code, or the kind of error), and how many parts already sent are deleted (as today).
  - **speed-limit notice:** each time Telegram limits upload speed, with its number; notices less than 10 s apart share one line.
  
  No line has a file's or folder's name, a path, the file's content, a key or anything about you.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-rc14 (322)`.
- [ ] Upload a large file (1 GB or more) to the cloud and let it finish. You → Beta log → **Share log**: the log has lines with `upload u…: start`, one `part N/M` line per part with `send … (… MB/s)`, and `done` at the end; no file or folder names.
- [ ] Stop an upload part-way (Stop all): a `stopped during part …` line.
- [ ] Uploads behave exactly as in rc13 (same speed, same parts, Retry and carrying on after PRISM was closed).

## 2.0.0-rc13 · 2026-12-13

The owner's report: folder backup didn't run by itself while it was on, only with Back up now. Decision N-279.

**Fixed**
- **Folder backup runs by itself again** (N-279): "Stop all" on the cloud transfer notice also cancelled the automatic check and the wake-up for new files, even though folder backup stayed on, and nothing set them up again until a setting was changed (Back up now brought back only the wake-up). Now "Stop all" stops what is uploading and keeps the automatic backup; PRISM also sets the automatic backup up again whenever it starts, so a phone already in that state recovers on the update.
- **The automatic check runs every hour** (was every six hours), on Wi-Fi (unless Wi-Fi only is off), when the battery isn't low (and on the charger if you chose that), for files the wake-up misses. New photos, videos and files still wake it within about half a minute to ten minutes.

**Changed**
- **Folder backup says when the phone holds PRISM back** (N-279): when Android limits PRISM's battery use, Cloud → Backup → Folder backup says new files may wait until you open PRISM, with **Let PRISM run in the background**, which opens the same guide as the Cloud home (this phone maker's settings and Android's battery setting). The note goes once PRISM is allowed.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-rc13 (321)`.
- [ ] Cloud → Backup with a folder on: if the orange note "This phone limits PRISM in the background…" shows, tap **Let PRISM run in the background**, follow the steps (Battery: Unrestricted, and your phone's auto-start setting), come back: the note is gone.
- [ ] Put a new file (or take a photo) into a backed-up folder, leave PRISM (don't open it), wait 10–15 minutes on Wi-Fi: the file is in the cloud without tapping Back up now (the folder line says "Checked … ago").
- [ ] While a backup uploads, tap **Stop all** on the cloud notice: it stops. Add another file later without opening PRISM: it still goes up by itself.
- [ ] Leave a file you added while PRISM was closed for an hour or so on Wi-Fi: it goes up by itself even if the wake-up missed it.

## 2.0.0-rc12 · 2026-12-12

The owner's rc11 batch, second half, plus two fixes from their rc11 phone test: four themes out and seven new ones in, no box inside see-through glass, and the side picker's grow showing the new side's page. Decisions N-276…N-278.

**Changed**
- **Seven new themes** (N-276), from the owner's palette shots, each with its own fonts, surfaces, motion, tab bar, intro, app icon, launch colour and hub web pages:
  - **Zest** (light): lemon yellow, charcoal, electric lavender; heavy rounded capitals (Rubik).
  - **Murano** (light): rose marble, oxblood, jade glass; a fine Didone (Bodoni Moda) with a quiet text serif (Newsreader).
  - **Pitlane** (light): dove grey, carbon, electric violet; condensed racing capitals (Barlow Condensed).
  - **Gallery** (light): raw linen, bottle green, crimson; tall serif capitals (Instrument Serif) with Jost.
  - **Modena** (dark): dark brick, bone, Miami blue; a heavy serif (DM Serif Display).
  - **Grove** (dark): forest, stone cream, electric orange; tall condensed capitals (Bebas Neue) and a checker strip in its intro.
  - **Fizz** (white words on orange): tangerine, white, acid lime; round heavy letters (Outfit) and a sticker-style intro; its icon is a lime tile, so it isn't a second orange beside Grove's.
- **Sorbet, Polar, Afterhours and Signal are gone** (N-276; kept in `removed_features/themes-rc11/`). If you had one chosen, PRISM opens in Light (Sorbet) or Dark (the other three); if your launcher icon was one of theirs, it changes to the Light or Dark icon the next time PRISM starts, and PRISM stays on your home screen.

**Fixed**
- **A square box inside the glass pop-ups** (N-277, the owner's landscape Playback shot): it was Android's shadow showing through the see-through glass (Android leaves a box-shaped hole inside the shadow it draws). The shadow is now drawn only outside the shape, on the pop-ups, the tab bar, the notice card and the selection and Send bars.
- **The side picker's grow showed a blank colour** (N-278): the piece you pick now opens like a window onto the new side's page, live, while the side you left stays blurred around it until the piece covers the screen.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-rc12 (320)`.
- [ ] Open the player's ⋯ (Playback) in landscape and in portrait, in a dark and a light theme: no lighter square inside the card, only a soft shadow outside it. Check the tab bar, a long-press menu and a notice too.
- [ ] Hold the PRISM logo and slide to another side: the piece grows with the new side's page inside it (not a plain colour); the old side stays blurred around it, then the page is there. Settings → Accessibility → Remove animations: it just fades.
- [ ] You → Theme: Zest, Murano, Pitlane and Gallery under Day; Modena, Grove and Fizz under Night; Sorbet, Polar, Afterhours and Signal are gone. Pick each new one: its colours, fonts and tab bar; say yes to its icon and check the home screen.
- [ ] Close PRISM fully and open it in each new theme: the launch colour, then its own intro ending on its icon (Zest's juice, Murano's jade light, Pitlane's streaks, Gallery's brush strokes, Modena's headlight, Grove's cloud and checker strip, Fizz's lime bands).
- [ ] If the phone was on Polar, Afterhours, Signal or Sorbet before updating: PRISM opens in Dark (Light for Sorbet), and the launcher icon becomes the Dark (or Light) one after the first start; PRISM is still on the home screen.
- [ ] Open the hub's web page in a new theme: its colours and fonts.

## 2.0.0-rc11 · 2026-12-12

The owner's rc11 batch, first half (glass, the side picker, pop-ups, icons): frosted glass back on the floating parts, a side picker that blurs the app and grows into the side you pick, every pop-up a floating glass card, and icons in the middle of their buttons. The themes (four out, seven in) are the next release. Decisions N-273…N-275.

**Changed**
- **The tab bar is frosted glass** (N-273): the page shows through it, blurred, under a thin wash of the theme's colour, with a hairline of light round its edge. The Meniscus bar is smoky dark glass the same way, dark enough that its white icons always read. The mini player above it is frosted too. The top bar's round buttons and pills (day/night, the profile, the hub mark, the transfer ring) are glass-tinted with the same light edge; nothing is blurred behind them, because the top bar keeps pages from showing through it. Page cards stay solid. On phones without live blur (Android 11, low-memory phones, or live blur off) everything stays solid as before.
- **The side picker (hold the PRISM logo)** (N-273): the app behind blurs as the logo opens (much more than the notice card) and is shaded (dark themes) or veiled in white (light themes), instead of the theme's plain background. The four pieces are frosted glass, the side you're on darker, the names all in the theme's ink.
- **Picking a side grows its piece into the page** (N-273): the piece you pick grows from where it is until it covers the screen, turning into the page colour, while the others shrink and fade; the new side is underneath and shows through as it fades (about half a second, no bounce). The prism turn stays for the other ways of changing sides. With Android's animations off, the picker simply fades away over the new side.
- **Every pop-up is a floating glass card** (N-274): menus, choices, questions and the player's Playback sheet float 16 dp from the screen's edges with every corner round (a right side panel in landscape, floating too). Android blurs the app behind (it grows as the card comes up), the app is shaded outside the card only, and the card is glass over the blur: dark glass with white words in dark themes, light glass with dark words in light themes, a hairline of light round the edge. Chosen chips and buttons keep the theme's colour; the others are outlines; fields and wells on the card are see-through. In dark themes the card checks how bright the app behind it is (every 1.5 s, a video changes) and darkens its glass, band by band from its top, just enough that the white words stay readable: over a bright video frame the glass there goes darker, over a dark page it stays as light as in the owner's example. Titles keep the theme's display font. Where Android can't blur (battery saver, some phones, Android 11) the card is the theme's solid colour over the shade.

**Fixed**
- **The notice card's tick sat high** (N-275, the owner's "App icon now matches Signal." shot): on a card without buttons the icon tile and words sat 4 dp above the card's middle (the handle's room below pushed them up). They're in the middle now; the card keeps its size.
- **Icons off the middle of their buttons** (N-275): every icon was measured in all six icon styles. PRISM's own close cross was lopsided (its crossing 1.3 dp left of centre: every ✕ button), and the key, flash-off, music, paste, queue and Wi-Fi icons sat 0.8–1.7 dp off; all are in the middle now. The cloud-with-tick on Cloud's tab bar measured centred (also on the owner's Kiln screenshot), so it's unchanged.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-rc11 (319)`.
- [ ] Cloud → Videos (or any busy page), scroll so thumbnails pass behind the tab bar: they show through it, blurred and coloured, the icons still clear. Try You → Style → Meniscus too: dark smoky glass, white icons readable over a light page.
- [ ] Play something so the mini player shows: it's frosted the same way. The top bar's moon and profile pill look like glass, with a thin light edge.
- [ ] Hold the PRISM logo: the app blurs behind as the logo opens; the pieces are frosted, your current side's piece darker. Try a light and a dark theme.
- [ ] Slide onto another side and let go (or tap its name): its piece grows over the screen and the new side appears under it. Holding the logo and letting go on your own side just folds it home.
- [ ] Settings → Accessibility → Remove animations on: picking a side fades the picker away over the new side, no grow.
- [ ] Open the player's ⋯ (Playback): a floating card with round corners on all sides, the video blurred behind it, Normal and Off in the theme's colour, the other chips as outlines, white words readable even over a bright video. Drag it down: it goes. Turn the phone sideways: a floating panel on the right.
- [ ] A menu (long-press a file) and a choice list (a dropdown in settings) in a light theme: light glass with dark words.
- [ ] Battery saver on, open a pop-up: the card is solid (Android stops blurring), words readable.
- [ ] Copy a link: the toast's tick tile is in the middle of the card, top to bottom.
- [ ] The ✕ on buttons (Stop selecting, Close player, dismiss): centred in its circle.

## 2.0.0-rc10 · 2026-12-12

The owner's notice refinement (a real ColorOS heads-up, the Hub and Share screens, a screen recording): stronger blur, the card's motion from the recording, a glow on held buttons, the square shadow fixed, a narrower incoming card in Share. Decision N-271.

**Changed**
- **Stronger, real blur** (N-271): the card blurs about twice as much, takes in what's just around it, and blurs the top bar too (the top bar's icons showed sharp through it). In dark mode a bright page behind is toned down first, its colours kept, so the white words stay readable over a light page.
- **The card moves like ColorOS's** (N-271, from the owner's recording, frame by frame): it drops in whole from above and settles with ColorOS's slight give (about 10 dp past its place and back), with no fade or shrink. While you drag it, it follows your finger one to one (it trailed at about half speed before) and doesn't fade. Let go after a flick, or past 60 % of its width, and it flies off that side at your finger's speed; otherwise it eases back in 0.15 s.
- **A held notice button glows** (N-271): Install, Cancel, Reply, Accept…: a soft glow round the button and a thin bright line running round its edge from the top; both fade when you let go. The call card's red and green buttons glow in their own colour.
- **Share → Receive: the incoming file card is narrower**, centred, 16 dp further in on each side (8 dp on narrow screens); a long file name wraps onto up to three lines.

**Fixed**
- **The sharp-cornered shadow behind the card while swiping it** (the owner's Hub shot): the card faded as it moved, and the fade drew it through an offscreen box that cut its soft shadow square. It no longer fades, so the shadow stays round. (In the owner's ColorOS shot, the orange square at the card's lower left is the file manager's folder icon behind ColorOS's own card, not a shadow.)

**Test this**
- [ ] **You → PRISM** reads `2.0.0-rc10 (318)`.
- [ ] Copy a link: the card drops in from above the screen and settles with a slight give, no fade. The top bar's avatar and buttons under it melt into soft colour, nothing sharp shows through.
- [ ] Drag the card sideways slowly: it stays under your finger, solid, its shadow round at the corners. Let go a third of the way: it eases back. Drag it most of the way: it goes. A quick short flick to either side: it goes too.
- [ ] Hold a pill (Undo on a toast, Accept/Decline on files offered to this phone): a soft glow and a thin line run round it; let go: they fade, and the tap still works.
- [ ] Phone in dark mode, PRISM in a light theme: the card is dark grey glass with readable white words over the light Hub page.
- [ ] Hub → Share → Receive with a file offered: the card sits further in from the sides, centred; Decline and Accept side by side; a long name wraps.

## 2.0.0-rc9 · 2026-12-12

The owner's ColorOS notification card: rebuilt from three ColorOS 16/17 screenshots (Telegram, WhatsApp, a Messenger call), measured pixel by pixel. Decision N-270.

**Changed**
- **The notice card is ColorOS's floating notification** (N-270): real glass. The app behind shows through, blurred (about as much as on ColorOS) with its colours kept lively, under an even light wash (dark wash in the phone's dark mode) instead of the nearly solid card. A hairline of light runs along its top and bottom edges, it has a soft grey shadow instead of the coloured glow, 24 dp corners, and it is wider (18 dp from the screen's sides, 10 dp under the status bar) and lower: one line of title with "Just now" and a thin arrow at its side, one line of message (the arrow opens the rest, the card easing to its new height), the handle at the bottom.
- **The card's buttons are ColorOS's grey pills** (N-270): each as wide as its word, side by side under the message, a light film over the glass with the word in the card's ink (they were filled with the theme's colour since rc8). Accept-or-decline questions (files sent to this phone) are ColorOS's call card: a round icon and the soft red and green round buttons. The icon tile keeps the theme's colour.
- **No bounce:** the card glides down from the top and back up, a newer message cross-fades into it, and a half swipe eases back.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-rc9 (317)`.
- [ ] Copy a link on a busy page (a video grid, Cloud's photos): the card drops in from the top without a bounce; the page shows through it, blurred, its colours still visible; a thin light line along the card's top and bottom edges, none down the sides; no coloured glow. Compare it with a real ColorOS notification arriving at the same time.
- [ ] The same in the phone's dark mode (Settings → Display): a grey glass with white words.
- [ ] A toast with an action (Remove from queue → Undo): Undo is a grey pill as wide as its word, under the message.
- [ ] A long message: one line, cut with "…", and an arrow beside "Just now"; tap it: the card grows smoothly to show it all; tap again: back.
- [ ] Files offered to this phone: a round icon and red ✕ / green buttons at the right, like an incoming call; Accept and Decline still work; the card goes after 3 seconds.
- [ ] A notice and a toast at once: two cards, 8 dp apart. Swipe one sideways: it flies off; a short swipe eases back without a bounce.
- [ ] On a phone without live blur (Android 11 or older), if you have one: the card is the solid light or dark card, words readable.

## 2.0.0-rc8 · 2026-12-12

The owner's rc8 list (red dots, the notice card, the hub's web page, swiping the card) and the bucket list's item 4: the two biggest files split into small ones. Decisions N-265…N-268.

**Added**
- **Red dots where something is going on** (N-266): a tab gets a red dot while something new runs or waits for your answer there, and loses it once you go to that tab: Hub → Share (files offered to this phone, files coming in or going out), Hub → Broadcast (the hub you joined is live), Media → Queue (downloads; its count turns red), Cloud → Backup (uploads and downloads). Inside the tab, the section gets its own dot until you open it: Share's Send and Receive, Broadcast's Watch, Backup's Active. The sides button (top left) has a dot while a tab on another side does.

**Changed**
- **The notice card is frosted glass with a glow** (N-267): the app shows through the card, blurred, most solid at the top and clearer towards the bottom, as on ColorOS 17; it glows softly in the theme's colour and has a light rim. On phones older than Android 12 (no live blur) it's the solid card with the theme's colour rising from its lower half.
- **The card's buttons are in the theme's colour** (N-267): Accept, the pills (Copy, Undo…) and the icon tile take the theme's accent (with its own text colour, or the other way round when the accent wouldn't show on the card); Decline stays red, or grey with a red ✕ in themes whose colour is red already. Error cards keep their red tile.
- **The notice at the top goes after 3 seconds** (was 10): files still wait on Hub → Share → Receive.
- **The hub's web page fits the screen** (N-268): sizes follow the screen instead of fixed pixels, so the page looks the same on every phone and browser, whatever the phone's text size (on ColorOS a larger text size zoomed the page and made it scroll). A phone held upright always gets the phone layout (also in "Desktop site" mode); the header, titles, cards and fields are more compact on phones and computers, so Send and pairing fit without scrolling. The broadcast player page follows the screen the same way.
- **"Not encrypted" on the web page goes by itself after 5 seconds**, or at once with its ✕; it floats at the bottom instead of pushing the page down.
- **The notice card only moves sideways:** it follows your finger left and right and flies off past a line; up and down does nothing, so a slip of the finger doesn't drag it around.
- **Cloud's code is in small files, one part each** (N-265): the Cloud screen (2,758 lines) is now twelve files (sign-in, passphrase, home, the explorer, upload picker, Safe, Search, Backup, Settings…), and the cloud engine (2,493 lines) eleven (connection, sign-in, opening the cloud, account, Safe, folders, uploads, downloads, transfers, pictures). Every line moved unchanged; each file says at its top what it covers, and `docs/SKELETON.md` maps them. The app works the same.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-rc8 (316)`.
- [ ] Be on Media, and send files to this phone from another device: Hub's tab isn't showing, so the sides button (top left) has a red dot; open Hub: Share has a dot; open Share: its dot goes and Receive has one; open Receive: gone.
- [ ] Start a download, then go to another tab: Queue's count is red; open Queue: back to its usual colour.
- [ ] Upload a file to Cloud and leave Backup before it starts: Backup has a dot; open Backup on Done: Active has a dot; tap Active: gone.
- [ ] Join a hub that is broadcasting: Broadcast has a dot, and Watch inside it.
- [ ] Trigger a toast (copy a link) on a busy page: the card is frosted (the page shows through, blurred, more towards the bottom), with a soft glow in the theme's colour around it. Try it in Light and in the phone's dark mode.
- [ ] Files offered to this phone: Accept is in the theme's colour, Decline red (grey with a red ✕ in Sorbet or Kiln); the card goes after 3 seconds.
- [ ] On your ColorOS phone and the HyperOS one, open the hub's address in Brave (plain http://): "Not encrypted" floats at the bottom and goes after 5 seconds (or tap ✕); Send fits without scrolling, the same size on both phones. Pairing on a new browser fits too. Try Brave's "Desktop site": still the phone layout.
- [ ] On a computer: the page is compact, Send and pairing fit in the window. Open a broadcast: the player looks as before, on the phone two files a row.
- [ ] Drag the card up or down: it doesn't move. Drag it sideways a thumb's width or more: it flies off; less, and it springs back.
- [ ] One pass through Cloud: it opens (or signs in and unlocks), Files → a folder, upload a file and a folder, download and open one, play a song and a video, Search finds a file, Backup lists the transfers (Stop all, Retry), Settings → Tidy now.
- [ ] The Safe: unlock (PIN or passphrase, fingerprint), move a file into it and back out, lock it.
- [ ] From other sides: Files → Upload to Cloud, Open with PRISM / Upload to PRISM Cloud from another app, a cloud video in the mini player.

## 2.0.0-rc7 · 2026-12-12

The owner's rc6 test list: fixes and taking frosted glass back. Decisions N-261…N-264.

**Fixed**
- **Cloud: "Saved 0 of 1" while the file was downloading.** Saving from the cloud (the download button on chosen files, or Save in the picture viewer) ran on the screen that asked, so leaving it (to watch the download on Backup) ended the count as a failure while the download went on. The cloud now runs the saves itself and says how they went when they finish, wherever you are; a file you stopped is never counted as failed (N-261).
- **A download or upload you stop isn't put under Failed** (N-261): in Cloud → Backup, Stop all (and the Safe being reset) takes the stopped rows away instead of leaving them under Failed; in Media → Queue, a download you cancel leaves the queue. Only a real failure stays under Failed with Retry; a download Android stops (its time limit for background work) is one. Downloads stopped by an older version, kept as Cancelled, are left out. Hub sharing already showed your own stops as "stopped", not failed.

**Changed**
- **No left-right shake anywhere:** the error toast's tile, the PIN boxes after a wrong PIN, the red error lines, the failure light effect, Kiln's intro and the logo's nudge no longer shake or swing sideways. A wrong PIN still buzzes.
- **The notice at the top goes by itself after 10 seconds** (files offered to this phone, a text from another device, a broadcast starting), as if swiped away: files still wait on Hub → Share → Receive (N-264).
- **Frosted glass is gone, except on the notification card** (N-262): the tab bar (Glass and Meniscus), the strips behind the top bar and the tab bar, the mini player, the sheets, cards, wells, chips and buttons are solid again, as before rc5. The sheets still slide up (and in from the right in landscape); the app behind is only shaded now, not blurred.
- **No blurred colour near the profile picture** in any theme: the theme's glow that drifted around the top right corner (and Dark's violet glow there) is gone; the glows lower down stay.
- **Toasts and notices are ColorOS 17 notification cards, the same in every theme** (N-262): a light card (or a dark one when the phone is in dark mode, as on ColorOS), whatever PRISM's theme; the phone's own font; a rounded icon tile (blue, red for an error) with a white glyph; a bold title with "Just now" at its side (and an arrow that opens a message cut short); the message under it; grey pill buttons under it; a handle. Files offered to this phone get a red and a green round button at its side, like a call (✕ declines, ↓ accepts). The card is the only frosted glass left: the app behind shows through it blurred and in grey, so no theme tints it.
- **A series' back button is a small chip** (N-263): in Files → Videos, Cloud's videos and Media → Library, an opened series shows "‹ All videos" as a small chip above its title instead of a second big round back button like the one that leaves Videos.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-rc7 (315)`.
- [ ] Cloud: choose a file, tap the download button, then go to Backup at once: no "Saved 0 of 1"; when it's done, "Saved to Downloads / Cloud". Start another and tap Stop all on Backup: the row goes (not under Failed), and no error card.
- [ ] Media → Download a video, then cancel it in Queue: it leaves the queue; Failed stays empty.
- [ ] Type a wrong Safe PIN: the phone buzzes, the boxes don't shake. Make an error card appear (e.g. a wrong passphrase): its tile doesn't shake.
- [ ] Send files to this phone from another device: the card at the top shows ✕ (red) and ↓ (green) at its side; leave it: it goes after 10 seconds, and the files wait in Hub → Share → Receive.
- [ ] Switch between a few themes (Light, Dark, Voltage, Kiln…) and trigger a toast (copy a link): the card looks the same in each, light; turn on the phone's dark mode: it's the dark card in every theme.
- [ ] The tab bar, mini player, top strip and menus (⋯ in the player, a dropdown) are solid, not frosted; scroll a long page: nothing blurred shows under the top bar or tab bar.
- [ ] In a theme with a glowing backdrop (Voltage, Sorbet, Kiln), look at the top right corner by the profile picture: no coloured glow there.
- [ ] Files → Videos (or Cloud's videos, or Media → Library) with "Group series" on: open a series: a small "‹ All videos" chip above its title takes you back; the big round button still leaves Videos.

## 2.0.0-rc6 · 2026-12-12

Batch D of the owner's rc2 test list: how a tap feels (item 10), as the owner chose it (N-251: squish, tick and slide). The last of the four batches. Decisions N-259, N-260.

**Changed**
- **A light tick on every tap** (item 10): buttons, icon buttons, rows, cards, kind tiles, the + button, a photo in a grid, even the tab or switch view already chosen. Where a tap already had its own buzz (a switch turning on, a choice, "Done" confirming, a wrong PIN), that one plays instead of the tick, never both. You → Vibration still turns them all off (N-259).
- **Everything tappable squishes:** cards and rows sink a little further under the finger than before, so it shows past your fingertip; the kind tiles (Images, Videos… in Share and Files), album cards and the Safe's card now sink like the rest instead of growing toward the finger; the labels of the switches (Send / Receive / Clipboard), the choices in a dropdown's sheet and the playlist rows in Download squish too (N-259).
- **A page that changes slides in from its side** (Hub → Share → Send first): in Send, a kind (Images, Videos, Documents, Installed apps, APK files) or a folder comes in from the right and going back comes in from the left, as on Files; the title, the Send / Receive / Clipboard switch, Send to and what's being sent stay still above it. A series opened in Files → Videos, Cloud's videos or Media → Library glides in from the right (and all the videos back from the left), keeping your place in the list. The Safe slides in from the right from the cloud (and back from the left), and so does the upload picker's Installed apps (N-260).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-rc6 (314)`.
- [ ] Hub → Share → Send: tap Images: a light tick, the tile sinks under your finger, and the Images page slides in from the right while Share, the switch and Send to stay still; tap the back arrow (or Back): the kinds slide in from the left. Open Folders, then a folder, then back twice: each deeper one from the right, each back from the left.
- [ ] Still in Send, tap Receive, then Send: the title and switch stay; only what's below moves.
- [ ] Tap buttons around the app (Save, Stop, Copy, the ✕ of a field, the + in Receive): each gives one light tick and squishes. Turn a switch on in Settings: its own on-buzz, not a tick as well.
- [ ] Files → Videos (or Cloud's videos, or Media → Library) with "Group series" on: tap a series: it glides in from the right; back: all the videos glide in from the left, where you were in the list.
- [ ] Cloud → the Safe's card: the Safe slides in from the right; back: the cloud comes back from the left.
- [ ] You → Vibration off: no taps buzz.
- [ ] Android settings → Accessibility → Remove animations on: pages change at once, nothing slides.

## 2.0.0-rc5 · 2026-12-11

Batch C of the owner's rc2 test list: slide-up frosted sheets and frosted glass (items 7, 8), as the owner chose them (N-251). Batch D (tap feel) follows. Decisions N-256…N-258.

**Changed**
- **Every pop-up is a slide-up frosted sheet** (item 7): menus (the player's ⋯ Playback, More, album menus), choices (dropdowns such as quality), questions ("Delete this?"), You's panels and every other window that popped up in the middle now rise from the bottom as one floating card of frosted glass, with a handle. The app behind is blurred by the phone (Android 12 and later, when battery saver allows it) and shows through the sheet's glass. **Drag it down** by its top, or pull its content down from the top, and let go past a quarter (or flick) to close it; a tap outside or Back closes it too. Typing in one (Rename, New folder) lifts it above the keyboard (N-256).
- **In landscape** (the player full screen, a tablet), the sheet slides in from the **right**: full height, about 40 % of the width, the video still showing on the left; drag it to the right to close (N-256).
- **Frosted glass across the app** (item 8):
  - **Real blur under everything floating:** the tab bar (Glass and Meniscus), the strip behind the status bar and the top bar, the strip behind the tab bar, the mini player, toasts and notices: the page scrolling under them shows through blurred in the theme's colour (Android 12 and later; the solid look stays elsewhere) (N-257).
  - **Frosted tints everywhere else:** cards, wells, chips, the soft buttons (Copy, Stop…), unchosen filter chips and the chosen segment are glass of your theme's own colour: see-through, a faint light along the top and a rim that fades downwards. In Voltage, Sorbet, Crema and Kiln the cards are glass of their own colour over the glowing page. **The accent stays solid:** primary buttons, the chosen tab and chosen chips (N-258).
  - Each theme keeps its words as readable as on its solid colours: where the page's glow behind a card is bright, the card keeps more of its colour (a test checks every theme, card and well, over the brightest glow).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-rc5 (313)`.
- [ ] Play a video upright, tap ⋯: the Playback sheet rises from the bottom over a blurred player; drag it down by its handle: it follows your finger and closes past a quarter; open it again and let go early: it springs back.
- [ ] Turn the video to landscape, tap ⋯ and Audio & subtitles: each slides in from the right, the video still showing on the left; drag right to close.
- [ ] Files → a file → More: the menu is a sheet at the bottom; Rename: the sheet sits above the keyboard as you type.
- [ ] Any "Delete this?" question: a sheet; tap outside it: it slides away.
- [ ] Scroll a long list (Library, Files): under the top bar and the tab bar the list shows through blurred, in the theme's colour; the mini player too.
- [ ] Switch to Voltage, Sorbet, Kiln and Polar: cards are glass of the theme's colour with the page's glow behind; Open/Accept buttons stay solid; text reads everywhere.
- [ ] With battery saver on: sheets show over a darker shade instead of a blur, and stay readable.

## 2.0.0-rc4 · 2026-12-11

Batch B of the owner's rc2 test list: toasts and notifications (items 4, 5, 11), as the owner chose them (N-251). Batches C (slide-up frosted sheets, frosted glass) and D (tap feel) follow. Decisions N-252…N-255.

**Changed**
- **Toasts are one floating card, ColorOS 17-style** (item 4): frosted glass in your theme's colours (the app shows through, blurred, on Android 12 and later), a tile whose glyph says what happened (a tick, copy, bin, cloud upload, download, star, share, lock, move, an info mark, or a cross that shakes for errors), a **bold title** and a **softer line** under it ("Nothing to share" / "The folders are empty."), the action as a pill (Undo, Open), and a handle. **One at a time:** a newer message takes the place of the one showing; its glyph and words change in place with a small bounce, nothing stacks (N-252).
- **PRISM's own notices are the same card** (item 5): files sent to this phone, a text from the hub, a broadcast starting: the glyph tile, a bold title with "Just now" at its side, the message, and the answers as pills under it (Decline in red, Accept in your accent; Copy, Open, Watch). A notice and a toast showing together stack, the notice first, never on top of each other. Swipe either up or aside to put it away (N-253).
- **Notifications read like Brave's** (item 5): downloads, cloud transfers and hub transfers show what is moving as the title, **"18 MB / 2.98 GB"** under it, the **speed and time left** beside PRISM's name, the bar, and **Cancel**. PRISM Cloud's notice no longer runs over three lines, and on the lock screen it no longer names the file (N-254).
- **Live Updates** (Android 16 and later, item 5): those three ask to be Live Updates: a chip with how far it is in the status bar, and a place at the top of the shade and the lock screen (ColorOS and HyperOS show them their own way; the phone's settings decide). This adds Android's normal permission for it, POST_PROMOTED_NOTIFICATIONS: nothing to allow, nothing private.
- **Sending and receiving in the notification shade** (item 11): one notification per direction, "Sending 3 files to Pixel" and "Receiving a file from Laptop", with the file going now, how much of all of them is done, the speed, time left, the bar and Cancel. When they're through: "Sent 3 files to Pixel" with Open (to Share), and "Received 3 files" with Open, in the same place. On the lock screen without the names. A tap opens Share on Send or Receive (N-255).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-rc4 (312)`.
- [ ] Copy a link, delete a file, star one, then quickly do two more things: one card drops from the top; each new message morphs into it (new glyph and words, a small bounce); swipe it up: it flies away.
- [ ] A message with a hint (Files → More → Share with nothing picked): a bold title and a softer line under it.
- [ ] An error (open a file no app opens): a cross in a red tile that shakes.
- [ ] Scroll a list under a toast: the list shows through it, blurred, in the theme's colour. In Voltage, Sorbet and Dark too.
- [ ] Send files to this phone from another device: the notice card asks, with Decline and Accept pills and "Just now"; tap Accept, and the "Receiving…" toast sits under any next notice, not on it.
- [ ] Download a video, upload to the cloud, and send a file to another phone with PRISM in the background: each notification shows the name, "x MB / y GB", the speed and time left at the top, and Cancel works. On Android 16 (ColorOS 17, HyperOS 3) a chip with the percent shows in the status bar.
- [ ] Receive 3 files with PRISM closed: "Receiving 3 files from …" with progress, then "Received 3 files" with Open in the same place.
- [ ] Lock the phone during a cloud upload or a hub transfer: the lock screen doesn't show the file names.

## 2.0.0-rc3 · 2026-12-11

Batch A of the owner's rc2 test list: the fixes (items 1, 2, 3, 6, 9, 12, 13, 14). Batches B (toasts and notifications), C (slide-up frosted sheets, frosted glass) and D (tap feel) follow, one build each, as the owner chose (N-251). Decisions N-244…N-250.

**Changed**
- **Pull to refresh:** the PRISM mark appears in the empty space the pull opens above the page again (it sat one gap too low, on the page's title), and the three dots at the bottom sit in the space below the last row (they sat on its text). In pop-ups (You), the mark no longer lands on your name (N-244).
- **Cloud → Settings → Space on this phone:** the red button reads **Delete this phone's backups**.
- **Cloud → Backup** has **Active · Done · Failed** under its title, like Media → Queue: Active shows the automatic backup, the summary, Now and Waiting; Done lists what finished, with Clear; Failed lists what failed or was stopped, with Retry all and Clear (N-245).
- **You → App icon:** the icons share the sheet's width (at most their old size), so the last one is never squeezed on any phone or display size (N-246).
- **Player lock:** the unlock knob is white, with the lock in your theme's colour (Voltage's cobalt, Polar's coral, Sorbet's cherry…) (N-247).
- **Cloud → Upload → APKs** has two views under its title, **Not installed** (the APK files on the phone; those whose app is already on the phone say "Installed") and **Installed** (your apps, uploaded as their install files). The Installed apps button left the top of Upload; without All files access it stays there, since APKs can't be opened then (N-248).
- **A song's mini bar:** swipe it down to close it and stop the music, as the floating video box does (N-249).
- **Minimizing a video** takes a deliberate swipe: the picture only follows after a short distance, and it minimizes past a third of the screen's height, or with a quick, firm flick down. A small swipe settles back (it used to go at about an eighth) (N-250).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-rc3 (311)`.
- [ ] Cloud (and Files, Library): pull down: the mark builds in the empty space under the top bar, above the page. Scroll to the end and pull up: the dots show below the last card, not on it. Open You and pull it down: the mark shows above your name, not on it.
- [ ] Cloud → Settings → Space on this phone: the button reads "Delete this phone's backups" on one line.
- [ ] Cloud → Backup: upload a few files: they show under Active; when done, under Done (Clear empties it); stop one: it shows under Failed with Retry all.
- [ ] You → App icon on the ColorOS phone: the last icon is the same size as the others.
- [ ] Play a video, lock it: the knob is white with the lock in the theme's colour; swipe to unlock.
- [ ] Cloud → Upload → APKs: Not installed lists the APK files (an installed app's file says "Installed"); Installed lists your apps; pick two and upload.
- [ ] Play a song, minimize: swipe the mini bar down: it slides away and the music stops.
- [ ] A video, upright and full screen: a small swipe down the middle settles back; a long one (a third) or a quick flick minimizes.

## 2.0.0-rc2 · 2026-12-11

The release candidate again, with the three loopholes found next to the owner's item 1 fixed (N-242).

**Changed**
- **Folders in a selection are no longer skipped.** Files → More → Share shares the files inside picked folders (up to 500 at once); Move to the Safe moves picked folders whole, with their sub-folders. Cloud → Save saves picked folders with their folders kept (Downloads / PRISM / Cloud / Trip / Day 2 …); Share shares their files (up to 100, since each is downloaded first).
- **Remove from album:** in an album (Files or Cloud), More → Remove from album takes the pictures out of it without deleting them; they stay in Photos, and Move to album puts them back in one. Delete in an album now says it deletes the pictures themselves, not only from the album.
- **Selections stay true:** after a refresh, or a file deleted on another phone or by another app, the selection drops what's gone, so its count and Select all are right (Files, Large files, Duplicates, Cloud, Library).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-rc2 (310)`; everything in rc1's Test this list (it wasn't tested yet).
- [ ] Files: pick a folder and a file → More → Share: the share sheet gets the folder's files too. Pick a folder → More → Move to the Safe: it shows in the Safe with its sub-folders, and leaves the phone.
- [ ] Cloud: pick a folder with a sub-folder → Save: Downloads / PRISM / Cloud has the folder and sub-folder. Save it again: nothing is copied twice. Pick a folder → Share.
- [ ] Open an album → pick two photos → More → Remove from album: they leave the album, still in Photos; Files → Images → hold one → More → Move to album puts it back. Delete in an album: the dialog says it deletes them.
- [ ] Select a few files in Cloud, delete one of them from another phone (or a file in Files with another app), pull to refresh: the count drops.

## 2.0.0-rc1 · 2026-12-11

Release candidate: the last item of the owner's list before stable (13: "sudden fps drops, specially when you open the app after a while and switch tabs … maybe we didn't shrink the code (R8)"). It wasn't shrunk: every beta skipped R8 on purpose until a build could be checked on a phone (N-26). This is that build.

**Changed**
- **Shrunk and optimized with R8:** the APK carries only the code PRISM reaches, optimized (one 11 MB code file instead of six, about 48 MB together); unused resources are gone too. The arm64 APK is 77 MB (was 90). Names are kept, so crash logs read as before (N-241).
- **A startup profile:** PRISM's opening, frame, design kit, the four sides' pages and the player are listed for Android to compile ahead of time, so the first start and the first visit to each tab after a while no longer run on the interpreter. For an APK installed by hand, the phone compiles it when it's idle (charging, screen off), so it shows from the day after installing (N-241).

**Test this** (R8 can only break things on the phone, so this is a full round)
- [ ] **You → PRISM** reads `2.0.0-rc1 (309)`; it installs over beta98 and keeps everything.
- [ ] **Cloud:** it opens and lists; upload a file, download one, stream a video and a song; the Safe opens.
- [ ] **Media:** analyze a YouTube link and download it (video, then audio only, with subtitles); a link from another site; a scheduled download.
- [ ] **Hub:** turn it on, open the web page, send files browser → phone and phone → browser; phone → phone; broadcast.
- [ ] **Files:** photo albums sort, scan a QR code, install an APK, Folder backup runs.
- [ ] **Player:** full screen, minimize, subtitles, the notification's buttons.
- [ ] **Smoothness:** the day after installing (after a night on the charger), open PRISM and switch tabs: no stutter.

## 2.0.0-beta98 · 2026-12-11

Batch 5 of the owner's list before the stable release: design.

**Changed**
- **Tab taps follow your Motion style everywhere:** the Glass tab bar's pill (its edges and its zoom), the tab icon's pop, the Meniscus bar's icon and every segmented switch (Send · Receive · Clipboard, the views, the settings' choices) move with the style picked in You → Style (Classic, Playful, Calm, Crisp, Electric), not one fixed spring (N-238).
- **The app icon's Day and Night question** shows one icon tile that sweeps from the day icon to the night icon and back, with a horizon line crossing it, instead of the sun and moon emoji (N-239).
- **Notices like iOS:** PRISM's messages drop in from the top as glass cards in your theme (a check or a red cross, one or two lines); a new one comes on top and up to three show at once; swipe one up (or sideways) to put it away (N-240).
- **Compact asks:** a phone sending you files asks in one slim card at the top ("Pixel 8 sends 2 files", the names and size under it) with Decline and Accept; texts and live broadcasts arrive the same way, with Open, Copy or Watch (N-240).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta98 (308)`.
- [ ] You → Style → Motion: pick Playful, tap between tabs (Glass and Meniscus) and a switch like Share's Send · Receive: they bounce; pick Calm: they glide without bouncing.
- [ ] Pick a theme with its own icon, then Auto: the question shows one tile sweeping between the two icons, no emoji.
- [ ] Save a cloud file, then make an error (open a file that's gone): the notices drop from the top, newest on top; swipe one up.
- [ ] Send files from another phone: the ask is one slim card at the top with Decline and Accept.

## 2.0.0-beta97 · 2026-12-11

Batch 4 of the owner's list before the stable release: new features.

**Changed**
- **Open with PRISM:** videos, songs and pictures from other apps can open in PRISM (its player, or its picture viewer) (N-235).
- **Upload to PRISM Cloud** is in Android's share sheet for any file: pick the folder (the last one used comes first) and Upload; it carries on in the background and after PRISM is closed (N-235).
- **Uploading a folder whose files are already in your cloud:** PRISM lists them (with where each one is now), and the ticked ones move into the new folder instead of being uploaded twice; untick one to leave it where it is (N-236).
- **Starred folders** on both sides: star a folder from its page (or More → Star), and it shows under Places on Browse (Files) and on the Cloud's home (N-236).
- **A download time you pick:** When → Pick a time… opens a clock: today, tomorrow or the next days (up to 72 hours ahead), AM or PM, and drag the hand round in 5-minute steps; it reads out the time and how far off it is (N-237).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta97 (307)`.
- [ ] In another app (Gallery, a file manager), open a video, a song and a picture: PRISM is in the list and opens each.
- [ ] Share a file to **Upload to PRISM Cloud**: pick a folder, Upload; it shows on Cloud → Backup.
- [ ] Upload a folder that has a file already in your cloud: you're asked, with where it is; it moves in, the rest go up.
- [ ] Star a folder on Files and one on Cloud: each shows on its home's Places; unstar it.
- [ ] Media → Download → When → Pick a time…: set tomorrow 2:35 AM on the clock; the queue says when it starts.

## 2.0.0-beta96 · 2026-12-11

Batch 3 of the owner's list before the stable release: cloud transfers.

**Changed**
- **Uploads carry on after PRISM is closed:** an upload keeps its place after each part it sends; when PRISM opens again it goes on from the next part (the parts already in Telegram stay part of the file). One that can't go on (the file changed or can't be read any more) has its sent parts deleted from Telegram, so nothing broken is left behind. A transfer notice left from before is cleared when PRISM opens (N-231).
- **Backup lists every transfer, grouped:** a summary card (how far everything is, speed and time left, Stop all), then **Now** (with each file's speed and time left), **Waiting** (one line each, all of them), **Failed** (with **Retry all**) and **Done** (folded; Show to see them) (N-232).
- **Slow large uploads explained:** when Telegram limits this account's upload speed (it does this to free accounts from time to time, which gives the stop-and-go pattern), Backup and the notification say so; PRISM can't lift it (N-231).
- **The upload notification** shows the speed and time left, updated about once a second (N-231).
- **Back up now** starts at once even with "Only while charging" on (the automatic runs still wait for the charger) (N-231).
- **Cloud → Upload → Installed apps:** pick installed apps and their install files go into the folder you're uploading to (N-233).
- **Opening a cloud file PRISM can't show** (a PDF, a ZIP…) asks first, then saves it in Downloads / PRISM / Cloud with its progress on Backup, and opens it; one already there opens at once (N-233).
- **Cloud → Settings → Space on this phone:** **Free up space** deletes phone files that have an exact copy in your cloud (checked by content); **Bring back** downloads them to where they were; **Delete this phone's backups from the cloud** removes what this phone's folder backup uploaded and turns Folder backup off (N-234).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta96 (306)`.
- [ ] Upload a big file from Files (a few GB), then close PRISM from recents mid-way and open it again: once the cloud opens it carries on from where it was, not from the start; the old notification is gone.
- [ ] Upload a folder of many files: Backup shows them all under Waiting; Done folds; a failed one comes back with Retry all.
- [ ] While uploading, the notification shows the speed and time left; if Telegram slows the upload, Backup says so.
- [ ] Folder backup with Only while charging on, not charging: Back up now starts.
- [ ] Cloud → Upload → Installed apps: pick one: it uploads to that folder.
- [ ] Tap a PDF in the cloud: it asks, downloads (progress on Backup), opens. Tap it again: it opens from the phone.
- [ ] Cloud → Settings → Free up space: it lists what has a copy in the cloud; delete; then Bring back puts them back. Delete this phone's backups: they leave the cloud, Folder backup is off.

## 2.0.0-beta95 · 2026-12-11

Batch 2 of the owner's list before the stable release: the player.

**Changed**
- **Full screen → minimize is smoother:** the picture's frame of that moment covers it while the screen turns upright (no stretched or tilted frames), and the floating box stays unseen until the picture lands in it (its black square used to show under the moving picture) (N-228).
- **Upright videos take the same swipes as full screen:** up and down on the left third for brightness, on the right third for volume; the middle third's swipe down shrinks the player to the box, as before (N-228).
- **The rotate lock** keeps full screen on the side it's on: turning the phone over no longer flips it (it used to turn between both landscape sides) (N-229).
- **Continue watching in the cloud:** the cloud's videos you stopped part-way show at the top of its Videos, as on Files → Videos; a tap carries on where you stopped (not for the Safe) (N-229).
- **YouTube subtitles:** when a subtitle's own address gives nothing (YouTube's now come back empty), PRISM asks yt-dlp for that language itself, for downloads with subtitles and for Save subtitles only (N-230).
- **Loading a subtitle file** into a video shows that file's subtitles (the video's own track in your language used to win, so nothing seemed to happen) (N-230).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta95 (305)`.
- [ ] Play a wide video full screen, swipe down in the middle (or Back): it turns upright with a still picture and lands in the box with no black square showing first.
- [ ] Upright video: swipe up and down on the left side: brightness; right side: volume; middle, swipe down: it goes to the box.
- [ ] Full screen with the rotate lock on: turn the phone upside down (landscape the other way): the picture doesn't flip. Lock off: it flips as before.
- [ ] Cloud → Videos: a video you stopped part-way shows under Continue watching; a tap carries on.
- [ ] A YouTube video with subtitles: download it with a subtitle picked (and try Save subtitles only): the subtitles are there.
- [ ] Player → Audio & subtitles → Load a subtitle file (an .srt): its lines show.

## 2.0.0-beta94 · 2026-12-11

The first batch of the owner's list before the stable release: what was broken or missing in features that already exist.

**Changed**
- **Selecting a series:** inside a group, Select all and Invert pick only that group's videos (they used to pick every video, so deleting removed the ones outside the group too). Group cards can be selected: hold one, or tap it while selecting, to pick or drop all its videos. Files, Cloud and the Library (N-220).
- **Media → Library:** hold a video or song to select (it used to only share); the tab bar becomes **Share** and **Delete**. A file Android doesn't let PRISM delete by itself (one from before a reinstall) is asked about by Android (N-220).
- **The hub's web pages** show the theme PRISM shows right now (Day, Night, or Auto with the phone), whatever mode the browser is in, and an open page switches within about two seconds when you change it in the app; no reload, no clearing data (N-221).
- **Pull to refresh:** taps work again at once (the page ignored them until the refresh finished, sometimes about 20 seconds), pushing the page up while it refreshes closes the gap, and the mark turns twice instead of three times. The same fix covers the bottom of every list (N-222).
- **Sharper pictures on the Files side:** previews are made from the photo itself (they used the small preview a camera stores inside the photo, stretched), at 480 px on the short side (N-223).
- **Cloud → Places → Duplicates is gone** (PRISM already skips a file whose content is in the cloud); its code is kept in `removed_features/cloud-duplicates/` (N-224).
- **Meniscus tab bar:** every tab's ball in the theme's accent, like the Glass tab bar's (each tab had its own colour) (N-224).
- **Hub has four tabs:** Clipboard is now Share's third view (Send · Receive · Clipboard). The Glass tab bar no longer squeezes icons: the quiet tabs keep their size and a long label on the lit one is cut short (N-225).
- **Player:** the sleep timer marks the time you picked (it only dimmed Off) and says "Stops at 4:07 pm"; the play/pause button no longer goes blank after you tap or drag the seek bar; the swipe-to-unlock knob, the brightness and volume bars, the video's seek bar and the locked progress line are in your theme's bright colour instead of white (N-226).
- **Saving from the cloud** checks Downloads / PRISM / Cloud first: a file with the same name and size already there isn't downloaded again ("Already on your phone") (N-227).
- **Folder backup** says "Backup complete" (or "Backup paused", with what's left) in a notification you can swipe away when a pass ends, instead of leaving "Uploading x of y" (N-227).
- **Notifications:** PRISM asks for permission once, when it first opens after the tour and the privacy policy (it used to ask only when the hub started) (N-227).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta94 (304)`.
- [ ] Files → Videos (and Cloud videos, and Media → Library) with **Group series** on: open a group, hold a video, **Select all**: only that group's videos are picked; Delete removes only those. Back on all videos, hold a group card: all its videos are picked; tap it again: dropped.
- [ ] Media → Library: hold a video or a song → it's selected; Share and Delete work; Select all picks what the page shows.
- [ ] Start the hub, open the page in a browser, then change the theme (or Day/Night at the top) in PRISM: the page changes within a few seconds without reloading. A browser in dark mode shows PRISM's day theme when PRISM shows its day theme.
- [ ] Files → Browse: pull down to refresh, and while the mark turns, push the page up and tap a folder at once: it opens. The mark turns twice.
- [ ] Files → Images: previews look as sharp as the Cloud's.
- [ ] Cloud → Places has no Duplicates row.
- [ ] You → Style → Tab bar → Meniscus: every tab's ball is the same colour.
- [ ] Hub: four tabs; Share → Clipboard sends text as the Clipboard tab did. Glass tab bar: swipe along it; no icon gets smaller.
- [ ] Player: Playback → Sleep timer → 15 min is marked; tap or drag the seek bar of a song: play/pause stays visible; lock the screen: the unlock knob and the brightness/volume bars are in the theme's colour.
- [ ] Cloud: Save a file twice: the second time says it's already on your phone, and no "(1)" copy appears.
- [ ] Folder backup: when it finishes, the notification says Backup complete.
- [ ] A fresh install (or clear data) asks for notifications after the privacy policy.

## 2.0.0-beta93 · 2026-12-11

The clean-up before the first stable release (the owner: clean up any unnecessary code), finished in a second session after the first one stopped at its usage limit. Nothing new to use: the app is the same as beta92 with less inside.

**Changed**
- **Wi-Fi Direct and Fast transfer** (unused since beta11) moved out of the app into `removed_features/wifi-direct/`, with notes to bring them back. PRISM no longer asks for permission to change Wi-Fi settings and no longer declares the Wi-Fi Direct hardware feature (N-218).
- **Code nothing used is gone:** the hub's old code sheets and picker, the browser's old download and tool paths, the file converter (and its line in Media → Settings), unused design pieces, an unused folder-backup helper and colour. Two unused libraries and data files Bouncy Castle and protobuf never read left the APK (N-218).
- **For whoever works on PRISM next:** `docs/SKELETON.md` maps which file does what on each side and which files the sides share, so a bug on one side can be fixed without reading the others (N-219).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta93 (303)`.
- [ ] It installs over beta92 and keeps everything: settings, theme, the cloud signed in, the Safe, downloads.
- [ ] One quick pass per side: **Media** (analyze and download a link, play it, Library), **Hub** (start it, a browser pairs and sends a file, phone to phone, a broadcast), **Cloud** (opens, upload, download, a song plays), **Files** (browse, Clean, Apps).
- [ ] Media → Settings: no line about "the converter" under Download presets.
- [ ] Everything in beta92's and beta91's **Test this** below.

## 2.0.0-beta92 · 2026-12-08

The owner didn't like beta91's tinted band behind Continue watching and chose "Just bigger cards" from four ideas (an ambient glow from the video's picture, a big resume card, bigger cards, a glow under each card).

**Changed**
- **Continue watching** has no background now; its cards are bigger than the page's others (280 dp wide, so the next one peeks past the screen's edge), with a play button on the picture, a thicker bar for how far you got and how much is left ("23 min left") under the title (N-217).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta92 (302)`.
- [ ] Library → Videos and Files → Videos: Continue watching shows big cards with a play button, "… min left" and the bar; no coloured band; the cards scroll past the right edge; a tap carries on where you stopped.
- [ ] Everything in beta91's **Test this** below.

## 2.0.0-beta91 · 2026-12-08

The owner's last test before the first stable release: drop the seek previews, a Continue watching band "like YouTube", series grouping and sharper previews everywhere, a few small fixes, and sharing that keeps you posted (the owner: "if I'm in other tabs, I can't track the progress"; "none of these happens if a broadcast or clipboard text is sent").

**Changed**
- **Seek previews are gone** (the owner: "drop it"); the seek bar and the sideways swipe show the time as before (N-209 withdrawn).
- **Continue watching** is a band tinted in your theme's colour that runs to both edges of the screen; its cards scroll past the edge instead of stopping at the page's margin (N-210).
- **Group series** is in Files → Videos and the Cloud's videos too, not only the Library (N-211).
- **Player memory** (and **Forget what you watched**) moved from Media → Settings to **Files → Settings**.
- **Sharper previews** (N-212): the phone's tiles are drawn from a 420 px picture (was 144 px), with a cache sized by memory instead of a count. New cloud photos and videos store a 720 px preview (was 320 px); an older cloud photo gets a sharp preview the first time you open it full screen, kept on the phone (sealed; the newest 800; deleted on sign-out).
- **Back up now** (Cloud → Settings) says what really happened: "Nothing new to back up. Everything is in your cloud." or "Backing up 12 new files", not "Backing up your folders" every time.
- **The hub's web pages follow your phone's theme** (N-214): in a browser in light mode they take your day theme's colours and fonts, in dark mode your night theme's (Light and Dark keep the pages as they were).
- **The web player** loads with the PRISM mark (its pieces lighting in turn, as in the app), and **+10 s / −10 s** no longer float "10 seconds" over the button: the arrow turns and springs back, and quick taps add up inside it (20, 30…) (N-215).

**Removed**
- Files → Apps → **Show system apps** (it showed nothing useful).

**Added**
- **A transfer ring** next to the hub mark in the top bar (N-213): it fills as files go between devices, both ways; with several at once it shows how many. Tap it to open Share on Receive or Send. A tick when they're done.
- **Texts and broadcasts are announced like files** (N-213), with nothing to accept. In PRISM a notice slides down: "Text from Laptop" with **Copy** (and **Open** for a link), or "Pixel is live" with **Watch**. Outside PRISM, a notification does the same (the lock screen shows only who sent it). On the web page, a new text counts on **Receive** and shows there with Copy; a broadcast puts a dot on **Broadcast** and a **Watch** banner over the other pages. Share → Receive in the app lists the texts too.
- **Saved to Received · Open**: a notification once a received file is saved; several within a minute are counted.
- **Retry** on a send that failed or that you stopped (Share → Send), to the same devices.
- **Send with PRISM Hub** in Android's share sheet (N-216): share files (one or many) or a text from any app, pick who gets them, Send. Files are copied into PRISM first and the copies deleted once sent.
- Privacy policy **2026-12-08.1** (PRISM shows it once): texts in notifications, share-sheet copies, sharp cloud previews kept on the phone, the theme the pages ask for.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta91 (301)`; the new privacy policy shows once.
- [ ] Library → Videos and Files → Videos: Continue watching is a tinted band edge to edge, the cards go past the right edge and scroll.
- [ ] Files → Videos and Cloud → a folder's videos: **Group series** groups a show's episodes; opening a group lists them; Back returns.
- [ ] Files → Settings has **Player memory** with Forget what you watched; Media → Settings no longer does.
- [ ] Files → Images/Videos and the Cloud: tiles look sharp. Open an old cloud photo full screen, go back: its tile is sharp now.
- [ ] Files → Apps: no Show system apps switch.
- [ ] Cloud → Settings → Back up now with nothing new: "Nothing new to back up…"; take a photo, tap again: "Backing up 1 new file".
- [ ] Send a big file between two devices and go to another side: the ring next to Hub fills; tap it: Share opens on the right tab.
- [ ] From the browser, put a text on the Clipboard: the phone shows "Text from …" (in PRISM, a notice with Copy; outside, a notification with Copy). Copy pastes it. Share → Receive lists it.
- [ ] From the phone, put a text on the Clipboard: the browser's Receive tab shows 1, and the text is there with Copy.
- [ ] Start a broadcast: a joined phone shows "… is live · Watch" (notice or notification); the browser shows a dot on Broadcast and a Watch banner.
- [ ] Receive a file with PRISM in the background: "Saved to Received" with Open opens it.
- [ ] Send a file and stop it: **Retry** sends it again.
- [ ] In Gallery (or any app), Share → **Send with PRISM Hub** → pick a device → Send: it arrives. Share a text: it lands on the hub's clipboard. With no hub: it says to connect first.
- [ ] Open the hub in a browser in light and in dark mode with a theme picked for Day and Night: the page takes each theme's colours and fonts. Play a broadcast: the loading mark is PRISM's; tap +10 s three times quickly: the icon turns and reads 30, no floating text.
- [ ] Everything in beta90's and earlier **Test this** below.

## 2.0.0-beta90 · 2026-12-07

The owner: "add those optional ideas" (suggested after beta89), before one last full test and the first stable release.

**Added**
- **Up next** (N-208): when a video in a folder or series ends and another follows, the player stops at its end and shows "Up next" with the next one's name, a ring counting down 5 seconds, **Play now** and **Cancel** (it stays at the end). The countdown runs in the background too (floating box, pop-up window, screen off). Songs and other files without a picture play straight on, as before; repeat-one and the sleep timer's "end of item" still work.
- **Seek previews** (N-209): while you drag the seek bar, a small picture of the video at that moment shows above the time; swiping sideways to seek shows it too. For videos on the phone (read from the nearest keyframe, every 2 seconds of video); cloud videos stream, so they show the time alone, and the Safe's files are never read for it.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta90 (300)`.
- [ ] Play a folder of videos (Files → a folder, or a series in the Library), skip near the end of one: Up next counts down and the next plays; Cancel stays at the end; Play now goes at once. Minimize it first: it still moves on.
- [ ] Play two songs: they go straight on, with no card.
- [ ] Drag the seek bar of a video on the phone: a picture shows above the time and follows your finger; swipe sideways on the video: the picture shows in the readout.
- [ ] Everything in beta89's and earlier **Test this** below.

## 2.0.0-beta89 · 2026-12-07

The bucket list's motion items (the owner chose them all, and "the ball should take the theme's own colour"), then the owner's recordings and list: minimizing a full-screen video flashed and opening from the floating box was "good but not the best"; the pop-up window's buttons were invisible; PRISM forgot where a video was stopped and which audio track was playing; "the spinning bar of the video player is old fashioned"; "look for these type of lacking all over the app". The owner chose, from options: resume with a Start over chip, the audio track kept per video and its language for others, the PRISM mark as the spinner, Previous · Play/Pause · Next in the pop-up window, drag the box up to open, and Continue watching, settings that stay, speed per video and reopening where you left. Subtitles stay as they are (the owner: some files place their own).

**Changed**
- **Minimizing is seamless** (N-200): the video shrinks onto the floating box over the real page (no blank page in the theme's colour, no flash). In full screen it first turns upright with the phone, then shrinks, so the page is never shown on its side. Swiping down in full screen pulls the picture down under your finger; let go far enough and it minimizes. The picture's last frame goes with it, so the box never starts black.
- **Opening from the box** grows the video out of the box over the page, and a wide video turns sideways only once it fills the screen. **Drag the box up**: it grows with your finger; let go past about a third and the player opens from there, otherwise it drops back. A tap still opens it; sideways still moves it to the other corner.
- **The loading spinner** (player and picture viewer) is the PRISM mark: its four pieces light up one after another in your theme's accent on a soft glass disc (N-203).
- **The Meniscus ball** takes each tab's own colour from your theme (the first tab keeps the accent) and blends between them as it rolls; its drop, glow and shadow follow (N-196 in beta89's motion part, see DECISIONS).
- **Pop-ups grow from the button you tapped**: dialogs and menus come out of where your finger was, and go back to rising when PRISM asks by itself.
- **Loading** shows grey shapes like the rows, tiles and cards that are coming (Files, Apps, Large files, Search, the Library, the Cloud's folder lists), with a soft light sweeping left to right, instead of a thin bar.
- **Progress bars** move calmly early on and quicker near the end, drawn from the real progress: never ahead of it.

**Added**
- **Resume where you stopped** (N-201): a video a minute or longer (or audio 20 minutes or longer) opens where you left it, with "Resumed at 16:51 · Start over" for a few seconds. A file you'd almost finished (into the credits) starts from the beginning. It works whether you open it from Files, the Library or the cloud.
- **Audio track memory** (N-201): the track you picked (Hindi on a Hindi/English movie) is kept for that video, and its language is used first for other videos.
- **Speed per video, and settings that stay** (N-202): a video keeps its own speed; others use the last speed you picked; repeat and shuffle stay after PRISM closes.
- **Continue watching** (N-204): a row at the top of the Library's Videos and Files → Videos, and a thin bar on every video card (Library, Files, Cloud) showing how far you got.
- **Pop-up window buttons** (N-205): PRISM's own Previous, Play/Pause and Next, in white (Android's own were invisible on HyperOS). Previous and Next show when there's something before or after.
- **Reopen where you left** (N-206): PRISM opens on the side and tab you were last on, unless that was more than six hours ago.
- **Media → Settings → Player memory**: how many videos are part-watched, and **Forget what you watched**. Privacy policy **2026-12-07.4** says what's remembered (PRISM shows it once).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta89 (299)`; the privacy policy (2026-12-07.4) shows once.
- [ ] A wide video in full screen: swipe down in the middle (or Back): it pulls down, turns upright, shrinks onto the box over the page, with no flash and no black box.
- [ ] Upright: swipe down slowly and let go early: it settles back; far enough: it lands in the box.
- [ ] Tap the box: the video grows over the page and turns sideways once it fills the screen. Drag the box up: it grows with your finger; let go early and it drops back.
- [ ] Go home while a video plays: the pop-up window shows Previous, Pause and Next in white, and they work.
- [ ] Stop a movie half-way, close PRISM (swipe it away), open the movie again from Files or the Library: it resumes, says "Resumed at …", Start over goes to 0:00. Pick another audio track first: it opens in that track again.
- [ ] Set a lecture to 1.5×, open another video, then the lecture again: the lecture is 1.5×. Repeat/shuffle stay after closing PRISM.
- [ ] The Library's Videos and Files → Videos show Continue watching; video cards show how far you got. Media → Settings → Forget what you watched clears them.
- [ ] Leave PRISM on Cloud → Backup, open it again within a few hours: it opens there.
- [ ] Buffering shows the PRISM mark lighting piece by piece; Light theme: in blue (its black accent wouldn't show on video).
- [ ] The Meniscus bar: each tab's ball in its own colour; dialogs and menus grow from where you tapped; loading lists show grey rows; progress bars don't jump ahead.
- [ ] Everything in beta88's and earlier **Test this** below.

## 2.0.0-beta88 · 2026-12-07

The owner, from the bucket list and two new gaps: "there is no option to move a folder/file from cloud → private safe in the cloud explorer. Also, there's no folder back uploading option in the safe" (chose Move, "but let the user know what's happening", both ways, and a folder upload with its sub-folders), the one-tap background permission (the owner agreed to the permission and the privacy policy change), and later "the subtitles aren't working in the video player. Fix it too." The bucket list's motion items come in beta89.

**Added**
- **Move to the Safe / Move to the cloud** (N-196): in the Cloud Explorer, hold files or folders → **More → Move to the Safe** (and in the Safe, **Move to the cloud**). Pick the folder there, then PRISM says what will happen before anything does: Telegram can't change how a file is encrypted where it is, so each file is downloaded to the phone, uploaded again with the other key, and the original is deleted only once the new copy is stored; how many files and how big; that it carries on if you leave. Each file is a row on **Backup** ("Moving to the Safe"); a file that can't move stays where it was, and the toast says how many did. Folders go with what's inside (empty ones too). If the Safe is locked or not set up, PRISM opens it first and asks where once it's open. Moving out of the Safe into a folder that doesn't encrypt warns first.
- **Whole folders into the Safe** (N-197): the Safe's **Add here** opens PRISM's own Files browser (as the cloud's Upload does): tap files, or hold a folder to add all of it with its folders inside, then **Copy** or **Move** (Move deletes each original once it's stored, then the folders it leaves empty). **From another app** (Android's picker) stays there too.
- **Allow in one tap** (N-198): the background guide (Keep PRISM connected) asks Android's own question, "Let PRISM always run in the background?", with **Allow**, instead of a trip through the battery settings list. Adds the permission REQUEST_IGNORE_BATTERY_OPTIMIZATIONS; privacy policy **2026-12-07.3** (PRISM shows it once).

**Fixed**
- **Subtitles** (N-199): Media3 turns a subtitle track on only when the file marks it "default", and most files don't (most MKVs, and anything ffmpeg makes), so nothing showed. Now subtitles in your phone's language (or the language you picked last time) are on from the first line, and otherwise the first track turns on once the video's tracks are known. **Off** in Audio and subtitles stays off for the next videos, even after PRISM closes; picking a track remembers its language. A subtitle file you load is shown even after a track was picked.
- **Picture subtitles** (PGS from Blu-ray rips, VobSub from DVDs, DVB) now show: PRISM drew only text subtitles, and these are pictures. They're placed where the file says, and rise above the seek bar with the controls like text ones.
- **The Safe locking during an upload** (found while building the moves): the Safe's key was wiped while an upload into it was still running, so the rest was encrypted with a blank key (unreadable later, and with Move the originals were deleted). Now the owner's choice: the Safe's screen locks at once, but uploads and moves already running **finish first**, with the key they started with, and then it's wiped from memory. Stop all still stops them at once.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta88 (298)`; the privacy policy (2026-12-07.3) shows once.
- [ ] Cloud Explorer: hold a folder and a file → More → **Move to the Safe** → pick a folder → read the explanation → **Move**. Watch **Backup** ("Moving to the Safe"), then open the Safe: same folders and files, open them; they're gone from the cloud.
- [ ] With the Safe locked: More → Move to the Safe opens the Safe's lock; unlock: asked where; the move runs.
- [ ] In the Safe: hold something → More → **Move to the cloud** → a folder → Move. Try an unencrypted cloud folder: it warns first.
- [ ] Start a big move to the Safe, then switch to Backup (the Safe locks): the move finishes; the files open in the Safe after unlocking.
- [ ] The Safe → **Add here** → hold a folder (with sub-folders) → **Add** → **Move**: it arrives with its folders; the originals leave the phone. Copy keeps them.
- [ ] Cloud → Settings or the connection card → **Set up** / Background → **Allow** → Android's question → Allow: the line turns green ("Off for PRISM").
- [ ] Play an MKV with subtitles that didn't show before: they show. Audio and subtitles → Off; open another video: no subtitles. Pick a track again: on for the next videos too.
- [ ] A movie with picture subtitles (PGS/VobSub): they show at the bottom of the picture, and rise above the seek bar when you tap.
- [ ] Everything in beta87's and earlier **Test this** below.

## 2.0.0-beta87 · 2026-12-07

The owner, with a recording (Day at the top turned PRISM to the day theme, but the Kiln icon stayed): "the icon isn't changing if I change the theme (switch to light mode). Can you make it like it'll automatically switch, or, while switch to light mode pops up a confirmation. And in the system default mode, it'll ask to change the app icon automatically or not." The owner chose: ask on a Day/Night tap, ask once when Auto is chosen, and change the icon while PRISM is open.

**Added**
- **Day or Night at the top asks about the icon** (N-195): if the icon doesn't match the theme now showing, "Use the Linen icon too?" (Keep current / Change icon). **Do this every time** makes the icon follow Day and Night by itself from then on.
- **Choosing Auto asks once**: "Change the app icon with day and night?" **Yes, follow**: your day theme's icon by day and your night theme's by night. **Not now**: the icon stays.
- **You → App icon → Change with day and night**: the same, on or off. Picking an icon by hand (or Restore default icon) turns it off, so your choice stays.
- While following, the icon changes as soon as the theme on screen changes, or when you next open PRISM after the phone switched (Android doesn't tell a closed app).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta87 (297)`.
- [ ] Tap Day (or Night) at the top: asked about the icon; Keep current leaves it, Change icon changes it.
- [ ] Tap Auto: asked once; Yes, follow: the icon matches the theme on screen; switch the phone's dark mode and open PRISM: the icon follows.
- [ ] You → App icon: Change with day and night on and off; pick an icon by hand: it stays.
- [ ] Everything in beta86's and earlier **Test this** below.

## 2.0.0-beta86 · 2026-12-07

The owner: Signal's icon (a blue tile) looked like Voltage's, "but the signal colour preset includes an orange coloured environment. So, need to redesign both intro and icon." The owner chose, from four drawn options, a midnight tile with an orange mark, and an "orange beacon" intro.

**Changed**
- **Signal's app icon** (N-194): Signal's midnight as the tile and the PRISM mark in its sunset orange, like the app itself. If Signal's icon is already your app icon, the launcher shows the new one after the update.
- **Signal's intro**: the same beacon in the new colours: orange rings pulse out, a midnight tile with a faint orange rim locks in, the orange pieces click in one by one, the name rises. The blue tile and its corner dot are gone.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta86 (296)`.
- [ ] You → Themes → Signal (as the night theme), at night or with Night at the top: the new intro when PRISM opens; the offered icon is midnight with an orange mark.
- [ ] Everything in beta85's and earlier **Test this** below.

## 2.0.0-beta85 · 2026-12-07

The owner: "add theme matching app icon for prism … the icons are already there in the intros … confirm before changing the icon. If user wants to skip, keep the current icon/default one. Also after changing the icon, keep a button in the setting to restore default icon." The owner then chose: offered when a theme is picked plus a picker in You, following the theme you pick (never by itself at night), changed without closing PRISM, and the intros without a tile use their background as the tile (Signal without its corner dot).

**Added**
- **An app icon for every theme** (N-193), in the colours its intro ends on: Light (the default: dark tile, white mark), Dark, Sorbet, Crema, Linen, Matcha, Kiln, Polar (with its coral dot), Afterhours, Signal and Voltage.
- **Offered when you pick a theme** (You → Themes): "Use the Kiln icon too?" shows the current and the new icon. **Keep current** leaves the icon as it is; **Change icon** changes it while PRISM stays open. Some launchers take the old icon off the home screen: add PRISM again from the app drawer.
- **You → App icon**: every theme's icon to choose from, the one in use ringed, and **Restore default icon**.
- Updating to beta85 keeps your home-screen icon working (the default icon keeps its old launcher name).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta85 (295)`. Your home-screen icon still opens PRISM after the update.
- [ ] You → Themes: pick a theme: the question appears; **Keep current**: the icon doesn't change.
- [ ] Pick another theme, **Change icon**: the launcher shows the new icon within a few seconds; PRISM stays open. Note whether your launcher kept it on the home screen.
- [ ] You → App icon: pick another icon; **Restore default icon** brings the dark one back.
- [ ] Notifications (a download, the hub, the cloud) still open PRISM.
- [ ] Everything in beta84's and earlier **Test this** below.

## 2.0.0-beta84 · 2026-12-07

The owner, with a screenshot of Share › Receive and two recordings: "there is no speed and time left meter in the send/receive section while sending/receiving the file. It exists in the web only. Add them in the app too. And … make a tab bar's selection bar zoom in effect like the reference video. Don't copy anything else (the glass effect, and others, its motion animation) … just implement a zoom effect while swiping."

**Added**
- **Speed and time left in the app** (N-191): under the progress bar of each file being sent (Share › Send) or received (Share › Receive), "9.8 MB/s · about 2 min left", from the last few seconds of progress.
- **The Glass tab bar's pill zooms while you swipe along it** (N-192): it grows past the bar's top and bottom (and a little wider), lifting with a soft shadow, and the tab in it grows with it; let go and it shrinks back into the bar on the tab you chose. A tap doesn't zoom. Everything else about the bar is unchanged.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta84 (294)`.
- [ ] Send a big file to this phone from a browser (or the other way): Share › Receive (or Send) shows the speed and time left under the bar.
- [ ] Glass tab bar (You → Style → Tab bar: Glass): press a tab and slide along the bar: the pill grows past the bar and follows the tabs; let go: it shrinks back on the chosen tab. A tap: no zoom.
- [ ] Everything in beta83's and earlier **Test this** below.

## 2.0.0-beta83 · 2026-12-07

The owner: sending a file from a browser to the PRISM app "first checks the integrity, and then sends the file … it takes twice the transfer speed. Is there a way to get the job done faster? And the sender can't see the transfer progress, but the receiver can."

**Faster**
- **No wait before sending** (N-190). The browser offers the file at once; its SHA-256 integrity check runs in the background while the recipient accepts and the bytes go up, instead of reading the whole file first. The check is as strict as before: the hub compares it with what arrived.
- **No wait at the end either**: the phone checks the pieces as they arrive, so it no longer reads the whole file again after the last one.
- **Fewer round trips**: the browser sends 8 MB pieces instead of 1 MB.
- **The integrity check itself is about four times faster** in the browser (a rewritten SHA-256; plain `http://` pages can't use the browser's built-in one).

**Fixed**
- **The sender sees the progress**: under the file, a bar and "120 MiB of 2.4 GiB · 9.8 MiB/s · 4 min left", updated with every piece; then "Checking the file…" if the check is still finishing. The bar was there before, but thin, refreshed every 2 seconds, under a line that still said it was waiting for the recipient.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta83 (293)`.
- [ ] From a browser (another device, or this phone's browser at the hub's address), send a big file to the PRISM app: it starts as soon as you accept it in PRISM, with no "Checking file integrity" first.
- [ ] In the browser: the bar, the amount sent, the speed and the time left move as it goes. Note the speed compared with beta82 (you saw about 10 MB/s).
- [ ] When it ends: "Transfer complete" in the browser, and the file in PRISM's Received.
- [ ] Everything in beta82's and earlier **Test this** below.

## 2.0.0-beta82 · 2026-12-07

The owner, with screenshots: `http://192.168.69.103:7743` opened the hub, but typing `192.168.69.103:7743` made Brave try `https://` and show "Your connection is not private". The owner's idea: browsers always use http, apps use https, and the app silently sends a text before connecting so the hub knows it's PRISM. The owner then chose a fixed hello and to keep encrypted browsers as a switch.

**Fixed**
- **Typing the hub's address without `http://` opens it with no warning** (N-189). PRISM apps now begin their secure connection with a short, fixed hello; a browser's https attempt has none, so the hub turns it away and Brave and Chrome load `http://` by themselves.

**Added**
- **Hub → Browser setup → Let browsers use https://** (off): turn it on only for computers that trust this phone's certificate (the steps below it); then browsers can use `https://` as before.
- Privacy policy 2026-12-07.2: how apps and browsers connect.

**Note:** update PRISM on **both** phones: an older PRISM can't join a beta82 hub (it doesn't send the hello), and a beta82 phone can't join an older hub.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta82 (292)`.
- [ ] Start the hub; on another device type the address **without** `http://` (Brave, Chrome): the hub opens, no warning. With `http://`: the same.
- [ ] A second phone with beta82: **Join** with the address and code, send a file both ways, watch a broadcast.
- [ ] Hub → Browser setup → **Let browsers use https://** on: `https://…` in a browser shows the certificate warning again (or opens, if the certificate is installed). Turn it off again.
- [ ] Everything in beta81's and earlier **Test this** below.

## 2.0.0-beta81 · 2026-12-07

The owner asked whether PRISM works with any VPN, like 1.1.1.1. Downloads, the Cloud and the hub on Wi-Fi work through any VPN; Remote access needs one that puts your devices in a private network. The owner: "show a note for non-private VPNs".

**Added**
- **Hub → Remote access** notices VPNs for the internet (N-188). **1.1.1.1 (WARP)** is recognised for sure: a note says it only protects your traffic on its way to the internet, so other devices can't reach the phone through it, and its address isn't offered. Any other VPN that sends all of the phone's traffic through it (Proton, Nord and the like) gets a note saying it looks like one of those, and that a WireGuard server of your own can still work. Tailscale, ZeroTier and WireGuard show as before.
- The "no VPN connected" line now says which VPNs work ("Tailscale, ZeroTier or WireGuard isn't connected on this phone") and has the warning mark.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta81 (291)`.
- [ ] Turn on 1.1.1.1 (WARP), then Hub → Remote access → Listen on VPN networks: the 1.1.1.1 note, no address for it.
- [ ] Another VPN app if you have one (Proton, Nord…): its note.
- [ ] Tailscale: shows as connected, no note.
- [ ] Everything in beta80's and earlier **Test this** below.

## 2.0.0-beta80 · 2026-12-07

The owner, with seven screenshots of beta79: "position the previous button of video player right after time. And the dark grey in dark theme is fine"; "the toast message is in white colour and doesn't follow the theme colour presets"; "I set 6 digit pin for the safe, but it asks for password … add a 'Use pin instead' option"; "if I forget the passphrase of my cloud and don't have a recovery key, then it's done for me. So, add 'Forget it' option like the safe … but also add a strict warning"; "the error message is normal colour … make a custom coloured text for every theme (pick a colour that will catch the eyes, in that theme environment), also check this type of similar things"; "putting a border on every icon feels messy … the policy button shows a policy note, so using a marker style button works there". The owner then chose: buttons by action with few borders, marker links, toasts in the theme's card colours, and a start-over that lets you keep the old channel.

**Fixed**
- **Error lines catch the eye in every theme** (N-183): they come after a red "!" mark, a little bolder, in a strong colour picked per theme: red on the light themes, a vivid red away from the accent on Dark, Polar, Afterhours and Signal, and a vivid yellow on Kiln and Voltage, where no red reads. Warnings come after a caution triangle (Kiln's warnings are yellow too: the mark tells them apart). An error line shakes a little when it appears. Risky buttons and error toasts take the same colour.
- **Toasts follow the theme** (N-184): they look like the theme's cards (clay in Kiln, navy in Polar, white in Light) with a hairline edge; the tick is drawn in the theme's accent; errors get the red cross and an edge in the error colour. They used to be cream or white in several themes.

**Changed**
- **Buttons are told apart by what they do, with few borders** (N-185): the **main action** is filled (greyed until it can be used); **other actions** are a soft tint; **risky ones** are the error colour on a faint tint; **leaving** (Cancel, Close PRISM, Not now, Keep) is plain text with its icon; **reading something or another way in** (Read the full policy, Recovery key, Forgot it?, Use my recovery key, Sign in with a QR code instead, Browser setup, Get Tailscale) is a **marker link**: the words over a highlighter stroke in the theme's colour that fills them when pressed; **switches** (Phone keyboard, PRISM keyboard, Use PIN instead, Select all, None) are small chips. 59 buttons changed kind.
- **Previous** in the player sits right after the time (N-187).

**Added**
- **Use PIN instead** on the Safe (N-186): a phone that hasn't opened the Safe yet shows the keyboard; the chip switches to the number pad (and **Use password instead** back). Which one the Safe uses still isn't stored in your cloud.
- **Forgot it?** for the cloud's passphrase (N-186): first it reminds you that the recovery key opens the cloud too; **Start over…** then warns that PRISM loses every file in the cloud and its Safe on every phone, lets you **keep the old channel in Telegram** (renamed "PRISM Cloud (old)", so files from normal folders can still be saved from it) or delete it, asks you to type **DELETE** and confirm with your phone's screen lock, and makes a new, empty cloud.
- Privacy policy 2026-12-07.1: the start-over.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta80 (290)`. The privacy policy (2026-12-07.1) shows once: "Read the full policy" is a marker link, "Close PRISM" plain text.
- [ ] A toast in Kiln, Polar and Light (copy something, or Cloud → Duplicates): the theme's card colour, the accent tick.
- [ ] A wrong phone number at Telegram sign-in, a wrong passphrase: the error line in the theme's colour with the red mark. Try Kiln and Voltage.
- [ ] Buttons around the app: the Safe screen, the privacy dialog, Hub, Settings. Do they read clearly now without borders?
- [ ] On a phone that hasn't opened the Safe: **Use PIN instead**, your 6-digit PIN opens it.
- [ ] Cloud unlock → **Forgot it?** → **Start over…**: read the warning, try the switch, type DELETE. Only go on with an account whose cloud you can lose.
- [ ] Player: Previous right after the time.
- [ ] Everything in beta79's and earlier **Test this** below.

## 2.0.0-beta79 · 2026-12-06

The owner, with screenshots and two recordings: the Meniscus drop "lags and jitters sometimes, it's not seamless … if you can fix it, I suggest not to restore the old one"; "restore dark mode's old intro"; "in some dark themes, the cloud card is shown in white … the safe card doesn't follow themes"; "only photos will be shown in albums … don't use look alike feature for duplicate photo detection … use app's old duplicates feature … add duplicate file detection in cloud side"; "it sorts my admit card photo in food and drinks … there is no new sorting option for new photos"; "when I click look again in duplicates section, it flickers"; "some buttons are borderless … for fill up buttons, make them grey out if the fields aren't filled … differentiate them by their action"; "in video player, when the controls show, the subtitle goes up (almost up to middle) … a little up from the seek bar"; "there is next button, but there is no previous button". The owner then chose: four clear kinds of button, the theme's own tones for the Cloud and storage cards, a theme gradient for the Safe card, a Documents album, Sort again, new photos sorted at once (also while PRISM is closed), your own albums filled by folder, and duplicates of all files in the cloud.

**Fixed**
- **Meniscus drop is smooth** (N-177): the tail behind the ball grows and shrinks with the stretch instead of popping in and out, the stretch follows a soft curve over the trip, the landing is shorter and calmer (no ring), and the bar no longer redraws all its icons every frame while the ball moves.
- **The Dark theme opens with the classic intro again**, like Light (N-179).
- **Subtitles in the player** now rise only to just above the seek bar while the controls show, and go back down when they hide (they used to jump a fixed distance, almost to the middle in landscape). They also rise when the player opens with its controls showing, which they didn't (N-180).
- **Duplicates' Look again doesn't flicker** (N-181): the last result stays on screen while PRISM looks again, the progress only appears if the look takes a moment, the list changes in place, and a toast says **No duplicates found** or how many files have copies.
- **Admit cards, IDs, receipts and pages** go to a new **Documents & cards** album instead of Food & drinks (N-182).

**Changed**
- **Buttons come in four kinds** (N-178), told apart by what they do: the **main action** is filled with the theme's colour and **greyed out until its fields are filled** (Hub → Connect waits for the link and the 8-character code); **other actions** are tinted with an edge; **risky ones** (Stop, Sign out, End, Unpair, Remove, Forget) are red text and edge on a faint red; **helpers** (Cancel, Back to 7743, Copy, Retry…) are outlined with an icon that says what they do. No button is borderless any more.
- **The Cloud card and the Files storage card take the theme's own tones** (no near-white card in Polar, Afterhours or Kiln), and **the Safe card is a gradient of the theme's colour** (N-179).
- **Albums are photos only** (videos are no longer sorted or shown in albums) (N-182).
- **Files → Clean** is **Large files** and **Duplicates** again: Look-alikes are gone (they found similar photos, not exact copies) (N-181).

**Added**
- **Cloud → Duplicates** (in Places) (N-181): files in your cloud with exactly the same content (same checksum and size), whatever their names. The oldest copy of each is kept; tap to change the picks, then **Delete**. The Safe isn't included.
- **Previous** in the player, before Next (N-180).
- **Sort again** (Edit albums, and Files or Cloud → Settings → Photo albums): sorts every photo afresh with the current rules; photos you moved stay where you put them. This update sorts everything again once, by itself (N-182).
- **New photos are sorted as they arrive**, even while PRISM is closed: Android wakes PRISM shortly after new photos appear (not on low battery), and they go into their albums. On the Cloud side, newly uploaded photos are sorted while the Cloud is open (N-182).
- **Your own albums fill themselves from folders** (N-182): in Edit albums, the **folder** button on your album opens a folder page; photos in the folders you tick (and their sub-folders) go into that album. A new album opens the folder page straight away.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta79 (289)`. The privacy policy (2026-12-06.7) shows once.
- [ ] **Meniscus** tab bar: tap near and far tabs, drag the ball. Smooth, no jitter or lag on your phone?
- [ ] You → Themes → **Dark**, close and reopen PRISM: the classic intro, like Light.
- [ ] In **Polar**, **Afterhours** and **Kiln**: the Cloud home card and the Files storage card in the theme's tones; the Safe card's colour in each theme.
- [ ] Hub → **Connect** is greyed until a link and the code are typed. Stop, Back to 7743, Cancel and the main buttons look different from each other.
- [ ] Player, full-screen video with subtitles: tap to show the controls: the subtitles sit just above the seek bar, and go back down when the controls hide. **Previous** goes to the one before (or the start of this one when you're a few seconds in).
- [ ] Files → Clean → **Duplicates** → Find duplicates, then **Look again**: no flicker, a toast.
- [ ] Cloud → Places → **Duplicates**.
- [ ] Albums: your admit card in **Documents & cards**; **Sort again**; take a photo with PRISM closed, open Files a minute later: it's in an album; **New album** → tick a folder → its photos fill the album.
- [ ] Everything in beta78's and earlier **Test this** below.

## 2.0.0-beta78 · 2026-12-06

The owner, with three screen recordings: "in broadcast menu, when I swipe, it didn't change the whole tab, it changes between the Go Live/Watch section. Fix it. And also, see how the border gets cut? And the segmented control … bar positions are in two different places … Fix them across the app. … swipe to switch isn't implemented in the glass tab bar and segmented control bars … add a water drop effect, and the icon you're switching to will pop up … Add these types of interactive and seamless animation where the animation feels lifeless." The owner then chose: a page swipe changes the tab, the Meniscus "drop and ripple", the switch right under the title, all four kinds of polish, and the folder backup picker as a full page.

**Fixed**
- **Views (Broadcast: Go live/Watch, Share: Send/Receive, Clean)** (N-172). The title and the switch now stay still and whole while the view below slides; they used to be cut at the page's edge mid-slide, and two switches showed for a moment. The switch now sits right under the title on every view, so it never jumps to a different height; each view's own line comes under it and slides with its view.
- **A sideways swipe on the page changes the tab** on these tabs too (Broadcast → Clipboard), even from the second view. To change the view, tap the switch or drag its highlight.

**Added**
- **Drag to switch** (N-173): on the **Glass tab bar**, drag along it: the tab under your finger lights up (with a tick as each one passes), and letting go chooses it. On the **switches** (Go live/Watch, Send/Receive, Large files/Duplicates/Look-alikes, Video/Audio…), drag the highlight across: it follows your finger, squishes while held, and the labels light up as it passes.
- **The Glass tab bar's pill travels**: one pill slides between tabs, its leading edge first, so it stretches like a drop on the way and gathers up when it lands, and the chosen icon pops.
- **Meniscus water drop** (N-174): the ball pulls out of its dip as a drop with a tail behind it, then lands in the new dip with a splash: the dip sinks and wobbles, a ripple runs out along the bar, a ring spreads, the ball squashes and settles, and the new tab's icon pops in and lights up (it used to just fade). Dragging it stretches it too, and it rounds up when your finger stops.
- **Polish** (N-175): toggles stretch as they travel, overshoot a touch and fade their colour; **numbers roll** digit by digit (photo sorting "120 of 3,400", album and kind counts, storage used, download percentages); **pictures fade in** (thumbnails, album covers, video cards, app icons) instead of popping; **cards lift** under your finger (the kinds, albums, the Safe); **rows close the gap** when one goes (search, large files, duplicates, apps, cloud search, Library, Queue); **toasts draw their tick** (circle, then tick) when something worked and **shake** when it didn't.
- **Choosing a backup folder is a full page** (Cloud → Settings → Folder backup → Add another folder), like the Files browser: tap a folder to go in, Back to go up, **Back up …** to choose it; folders already backed up show a tick.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta78 (288)`.
- [ ] Hub → **Broadcast**: tap Watch, Go live, Watch: the title and the switch stay still and whole and in one place; only what's below slides. Same on Share (with the hub on) and Files → Clean.
- [ ] Swipe left and right on Broadcast (on either view): the tab changes, never the view. Drag the Go live/Watch highlight across: the view changes when you let go.
- [ ] **Glass** tab bar: tap a far tab (the pill stretches over and settles); drag along the bar and let go over a tab.
- [ ] **Meniscus** tab bar (You → Style → Tab bar): tap tabs near and far, drag the ball: the drop, the splash, the ripple, the icon popping. Does it feel right, and smooth on your phone?
- [ ] A toggle in any settings page; the sorting count and album counts; a download's percentage; thumbnails appearing; pressing a kind or album tile; deleting a duplicate or a queue item.
- [ ] A toast after saving (the tick draws) and after an error (it shakes).
- [ ] Cloud → Settings → Folder backup → **Add another folder**: the full page, going in and out of folders, Back, choosing one.
- [ ] Everything in beta77's and earlier **Test this** below.

## 2.0.0-beta77 · 2026-12-06

The owner: "I just found a repo which sorts photos by many kinds, maybe we can add its feature to our cloud and files side … Always check for malware, hidden scripts before implementation." The repo (kairothq/claude-photo-sorter) was read file by file first: no malware or hidden code, but it sends previews to Claude or another online service to label them. The owner chose to recognise photos **on the phone**, albums on the **Files and Cloud** sides, plus **look-alike duplicates** and **editable albums**.

**Added**
- **Photo albums** (N-170, N-171). Tap **Sort photos** in the new **Albums** section of the Files home (your phone) or the Cloud home (your cloud). PRISM looks at each photo and video on the phone itself and sorts it into **Selfies & portraits, People, Pets & animals, Food & drinks, Nature & travel, City & places, Home & things** and **Screenshots** (screen recordings too). A real count shows how far it is ("120 of 3,400"), **Stop** stops at once and keeps what's done, and **Sort now** carries on later. After the first time, new photos are sorted whenever the home opens.
- **Album pages**: an album opens as the photo grid, with the same selecting, sharing, moving and deleting as everywhere in Files and the Cloud.
- **Move to album**: hold photos, **More → Move to album**, pick an album or make a **New album…**.
- **Edit albums** (the pencil next to Albums): rename any album, hide the ones you don't want, make your own and remove them. Both sides share the list.
- **Look-alikes**: **Files → Clean → Look-alikes**, and **Look-alikes** under the Cloud's albums. Bursts, edits and re-saved copies of the same photo, even when they aren't identical files; the biggest of each is kept, the rest picked to delete (tap to change, hold to look closer). Two screenshots only count when their pixels match too, not just the layout.
- **Forget albums** in Files → Settings and Cloud → Settings turns albums off and deletes what was sorted; your photos stay. Signing out of the cloud forgets the cloud's albums.
- The image model is Google's **EfficientNet-Lite0** run by **LiteRT** (TensorFlow Lite), both Apache-2.0 and pinned by checksum; faces come from Android's own face finder. Nothing is sent anywhere to recognise a photo. The arm64 APK grows by about 10 MB.
- **Privacy policy 2026-12-06.6** (shown once): a Photo albums section.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta77 (287)`; the privacy policy shows once, with Photo albums.
- [ ] **Files home → Albums → Sort photos**: the count goes up, albums appear as it goes, and the photos are in sensible albums (tell me which ones went wrong: that tunes the rules). Try Stop, then Sort now.
- [ ] Open an album: the grid, then hold a photo → More → **Move to album** → another album, and → **New album…**.
- [ ] The pencil next to Albums: rename one, hide one, make your own, remove it.
- [ ] **Files → Clean → Look-alikes**: photos taken in a burst or saved twice are grouped; delete the extras.
- [ ] **Cloud home → Albums → Sort photos** (needs the cloud's previews; videos and photos uploaded by PRISM have them), then its **Look-alikes**.
- [ ] How long sorting takes on your phone (about how many photos per minute), and whether the phone gets warm.
- [ ] **Forget albums** in Files → Settings and Cloud → Settings.
- [ ] Everything in beta76's and earlier **Test this** below.

## 2.0.0-beta76 · 2026-12-06

The owner, with a beta log and two screenshots: "need to fix this broken tabs, it happens when I switch to the corner tabs … And, add the swipe move feature all over the app. Serious problem: I can't change the tabs, the app crashes … Before send it to me, you should test everything."

**Fixed**
- **PRISM closed when changing tabs** with the Meniscus tab bar (N-168). Right after switching sides, the ball's fading icon looked for a tab of the side you'd just left and crashed. The ball's icon now carries its own picture, and dragging the ball always uses the current side's tabs. A test replays the crash from your log frame by frame (it failed before the fix and passes now).
- **The Meniscus bar over the first and last tab** (N-168): the dip under the ball was held away from the bar's rounded ends, so it sat beside the ball and left a lump of bar next to it. Now the dip is always right under the ball, and the first and last tab sit far enough from the ends that the bar curves smoothly into the dip.

**Added**
- **Swipe between pages** (N-169), on every side: swipe left for the next tab, right for the previous one. The page follows your finger, then glides in; a short drag springs back; at the first and last tab the page gives a little and stays. In a tab with views (Share's Send and Receive, Broadcast's Go live and Watch, Clean's Large files and Duplicates) a swipe changes the view first, then moves on to the next tab. Scrolling up and down, sliders, the tab bar's ball and anything else that moves sideways keep working as before.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta76 (286)`.
- [ ] With the **Meniscus** bar: switch sides (hold the logo) and tap tabs straight away, many times, on every side: no crash.
- [ ] Meniscus over the first and last tab of each side (and in a few themes): the ball sits in the dip, the bar's ends are round, nothing pokes out.
- [ ] Swipe left and right on every side: the next or previous tab; at the ends it gives a little and stays. Scroll a long page up and down: the tab doesn't change.
- [ ] Hub › Broadcast: swipe left to Watch, again to Clipboard; swipe back the same way. Hub › Share: Send ↔ Receive.
- [ ] Open the Library, a folder in Files, and the Cloud: swiping still changes tabs; horizontal lists and sliders still scroll and slide.
- [ ] Everything in beta75's and earlier **Test this** below.

## 2.0.0-beta75 · 2026-12-06

The owner, after comparing the ways to reach the hub from away: "remove the others, but keep the codes safe in the repo, so that I can add them if I think they're needed, make a new folder named removed_features, put them inside."

**Removed**
- **Remote access is Tailscale only** (N-167). Hub › Remote access keeps **Tailscale** (also ZeroTier and WireGuard: "Listen on VPN networks"). **Your own tunnel**, **Quick tunnel with bore** and **Your own server (SSH)** are gone from the app. Their code, tests, build lines and notes on how to bring each back are in `removed_features/remote-tunnels/` in the repository; nothing there is built into the app.
- On a phone that had them, their saved settings (a public address, a bore server and secret, the SSH server, user, port and fingerprint) and beta74's SSH key in the Keystore are deleted the first time Remote access loads.
- JSch is no longer in the app (smaller APK).
- **Privacy policy 2026-12-06.5** (shown once): remote access is VPN networks only; PRISM itself connects nowhere for it.
- The user guide's Tailscale steps now match beta71's plain `http://` address (no certificate step over Tailscale).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta75 (285)`; the privacy policy shows once.
- [ ] Hub › Remote access shows only Tailscale; turning on "Listen on VPN networks" with Tailscale connected shows the `http://100.…:7743` address, which opens from a browser in your tailnet.
- [ ] If you'd set up the SSH tunnel in beta74: it's gone, and nothing is left to remove on the phone.
- [ ] Everything in beta74's and earlier **Test this** below (except the tunnels).

## 2.0.0-beta74 · 2026-12-06

The owner's plan, step 4 ("built-in SSH tunnel, only if seamless"); the owner approved the design: "Yes, build it with JSch and update the privacy policy."

**Added**
- **Your own server (SSH)** in Hub › Remote access (N-166). PRISM logs in to a server you run and opens a public port there for the hub, so `https://your-server:8443` reaches it from anywhere; nothing to install on the server.
  - **Copy setup line** makes this phone's key (it stays in Android's Keystore and can't be copied off the phone) and copies one line for `~/.ssh/authorized_keys`: it lets the key open that one port and nothing else (no shell, no files).
  - **Copy sshd line** copies `GatewayPorts clientspecified` for `/etc/ssh/sshd_config`, so others can reach the port.
  - **Connect**: the first time, PRISM shows the server's fingerprint and the command that prints it on the server; **Trust and connect** once they match. A changed fingerprint stops it with a warning; **Forget the server's fingerprint** after reinstalling the server.
  - It reconnects by itself after a dropped connection; it stops (without hammering the server) when the server refuses the key or the port, and says what to check.
  - **Forget this phone's key** deletes the key.
- Visitors arrive at the hub over HTTPS and still need the pairing code. The beta log notes only "connecting", "open" or "failed (why)", never the server, user or fingerprint.
- **Privacy policy 2026-12-06.4** (shown once): what the SSH tunnel connects to and keeps.
- JSch 2.28.9 (BSD-3-Clause, `licenses/JSch-BSD.txt`), pinned by SHA-256 like TDLib and NewPipe.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta74 (284)`; the privacy policy shows once.
- [ ] Hub › Remote access › **Your own server (SSH)**: enter your server, user and 8443. **Copy setup line**, add it to `~/.ssh/authorized_keys` on the server; add `GatewayPorts clientspecified` to `/etc/ssh/sshd_config` and restart SSH; open 8443 in the firewall.
- [ ] Start the hub, tap **Connect**: "Is this your server?" with a fingerprint; run the command it shows on the server and compare; **Trust and connect**: the `https://server:8443` button appears.
- [ ] From another network, open that address in a browser (it needs the certificate, Hub › Browser setup) and pair with the code; or join from a second PRISM phone.
- [ ] Turn Wi-Fi off and on: it reconnects. **Disconnect**: the address stops answering.
- [ ] Without the setup line on the server: "Your server refused this phone's key." Without GatewayPorts or with the port in use: "Your server didn't open port 8443."
- [ ] Everything in beta73's and earlier **Test this** below.

## 2.0.0-beta73 · 2026-12-06

The owner: "can you redesign the page animation while switching tab? It's linear right now."

**Changed**
- **Tabs glide** (N-165). Switching tabs no longer slides two pages across the whole screen at one speed. The page you leave drifts a little to the side and fades away first; the new one comes a short way from its tab's side, growing from slightly smaller to full size as it fades in. It follows your Motion choice in You → Style (Classic, Playful, Calm, Crisp, Electric) and Android's "Remove animations". Going into a folder or a deeper page still slides side by side, and views inside a tab (Active, Done, Failed…) still slide under a still title.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta73 (283)`.
- [ ] Switch tabs on each side, both ways (left and right): the new page comes from its tab's side, the old one fades out first, no double image, nothing jumps at the end.
- [ ] Try it with a few Motion styles (Calm, Electric) and with Android's "Remove animations" on (tabs change at once).
- [ ] Open a folder and go back: still the side-by-side slide.
- [ ] Everything in beta72's and earlier **Test this** below.

## 2.0.0-beta72 · 2026-12-06

The owner's plan, step 3: "merge the Cloud's Phone part (the Cloud shows only the cloud)", "hide Safe names", "compact the cloud log" (safely, never losing the index).

**Changed**
- **Upload opens PRISM's Files browser** (N-162). The Cloud home's **Upload** and a folder's **Upload here** now open the same browser as the Files side, as a picker: tap files to pick them (a folder still opens with a tap), hold a folder to send all of it, then **Upload**. They go to the folder you came from, and you're back there. The bar shows only Upload, nothing that moves or deletes. **From another app** at the top still opens Android's picker (for a memory card, Drive or another app's files), and it's all there is while PRISM doesn't have "All files access". Files' own **To cloud** still sends to "From phone". The Safe's **Add files** is unchanged.
- **Safe file names stay inside PRISM** (N-164). While a file from the Safe plays, the notification, the lock screen, Bluetooth, watches and other apps that see what's playing show **From the Safe** · PRISM with PRISM's logo, not the file's name, its song title, artist or cover. PRISM's own player still shows the real name and cover.
- **The cloud's log is tidied** (N-163). Every change to your folders is a small note in the PRISM Cloud channel. Once a day, when nothing is uploading and at least 100 old notes could go, PRISM writes one encrypted summary of the whole folder list, downloads it again to check it gives back exactly the same list, and only then deletes the old notes. File data is never touched, and neither are the notes that ride with files. Another phone then opens the cloud from the summary instead of thousands of notes. Two phones tidying at different times can't lose each other's changes. **Cloud › Settings › Folder list** says when it last tidied and has **Tidy now**.
- **Update every phone that uses this cloud to beta72** before tidying: an older PRISM that's behind wouldn't understand the summary.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta72 (282)`.
- [ ] Cloud home → **Upload**: the Files browser opens titled Upload, "To the top of your cloud". Open Download, tap two files (they tick), tap **Upload**: back on the Cloud home, the uploads in Backup. Hold a folder and Upload: it arrives whole.
- [ ] In a cloud folder → **Upload here**: "To <folder>"; the files land in that folder. Back without picking returns to the folder.
- [ ] **From another app** opens Android's picker; picked files upload to the same folder.
- [ ] Play a song and a video from the **Safe**, then look at the notification and the lock screen: "From the Safe", "PRISM", PRISM's logo. PRISM's player shows the real name (and the song's cover).
- [ ] Cloud › Settings › **Folder list** → **Tidy now**: "Tidied: N old notes replaced by one summary" (or "Nothing to tidy yet"). Your folders and files are all still there; pull to refresh. On a second phone (also beta72): the same folders, and changes made after the tidy show up.
- [ ] Everything in beta71's and earlier **Test this** below.

## 2.0.0-beta71 · 2026-12-06

The owner's plan, step 2: "HTTP for browser transfers with a warning, app stays HTTPS", and for tunnels: HTTPS over public tunnels. The owner agreed to the privacy policy change.

**Changed**
- **Browsers open the hub without a certificate warning** (N-161). On Wi-Fi, the hotspot and VPNs (Tailscale, ZeroTier, WireGuard), the hub's addresses are now `http://…:7743`: open one in any browser, type the pairing code, done. Nothing to install. The hub page says **Not encrypted** at the top, that others on the same network could see what's sent, and suggests the PRISM app for private files (on a Tailscale address, which Tailscale encrypts, the note doesn't show). A browser's session only works from the device that paired, so a copied cookie is useless elsewhere.
- **Still encrypted:** PRISM phones always talk to each other over HTTPS with the hub's own certificate, whatever address they use. Browsers coming through a public tunnel (bore, your own public address, an SSH tunnel) are sent to `https://` and need the certificate as before. HTTPS also still works on Wi-Fi for browsers that trust the certificate.
- **The pairing QR code** now starts with `http://`, so a browser that scans it opens the hub with the code filled in. PRISM phones read both kinds and still connect over HTTPS.
- **Hub › Browser setup:** 1 · Open the address, 2 · Enter a pairing code; trusting the certificate moved below as **Encrypted in a browser** (needed for tunnels, optional on Wi-Fi), with the `https://` addresses to use after.
- **Copy** buttons in the web hub work on `http://` too, and a live screen in a browser on `http://` says it needs an encrypted page or the PRISM app (browsers only decode live screens on encrypted pages).
- **Privacy policy 2026-12-06.3** (shown once): browsers on local networks connect without encryption.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta71 (281)`; the updated privacy policy shows once.
- [ ] Start the hub: the addresses read `http://192.168.…:7743`. On a laptop or another phone's browser, open it: no warning page, the orange **Not encrypted** note at the top. Pair with the code; send a file each way; share text and press **Copy**.
- [ ] Scan the pairing QR code with a phone's camera app: the browser opens the hub with the code already filled in.
- [ ] Phone B joins the hub by scanning the QR code in PRISM (Hub › Scan QR code): it still connects (encrypted) and can send and receive.
- [ ] Broadcast files: the browser's Broadcast tab → Open player plays. A live screen in a browser on `http://` shows the "needs an encrypted page" message; in PRISM it plays.
- [ ] With Tailscale on (Remote access): the Tailscale address reads `http://100.…:7743`; it opens from a browser in your tailnet without the orange note.
- [ ] Open a bore tunnel: its address stays `https://`; typing `http://` with it goes to `https://`.
- [ ] A browser that visited an older beta might still jump to `https://` by itself (it remembered beta70's redirect). Clear that browser's cache (or use a private window) and try again.
- [ ] Everything in beta70's and earlier **Test this** below.

## 2.0.0-beta70 · 2026-12-06

The owner: "I like the current motion, animation and tab bar, the overall design too. So keep them all. Make options for motion animation, icons, tab bars like themes"; then: "Did you do the theme part? ... I didn't find any animation, icon, tab bar, and motion character animation option." Step 5 of the plan, brought forward.

**Added**
- **You → Style** (N-157), under Themes: three choices made the way themes are, with small chips, each working with any theme. PRISM's own motion, icons and tab bar stay the defaults, so nothing changes until you pick something else.
- **Motion** (N-158): **Classic** (PRISM's own, unchanged), **Playful** (bouncy, deeper presses, springs that overshoot), **Calm** (slow and soft, nothing bounces), **Crisp** (fast and precise, settles at once) and **Electric** (snappy with a jolt). One choice changes every press, row and card arriving, tap ring, icon pop, page slide and tab change across the app. A small track under the chips shows each one's character as you pick it.
- **Icons** (N-159): **PRISM** (its own) or Phosphor's icons in **Light**, **Regular**, **Bold**, **Fill** or **Duotone**: 91 of PRISM's icons in each, everywhere in the app. The ±10 s skip buttons keep PRISM's own (they show their digits). Each chip shows three icons in its style.
- **Tab bar** (N-160): **Glass** (the floating pill, unchanged) or **Meniscus**: a dark bar whose top dips around a raised ball in the theme's accent. The ball rolls to the tab you tap on the motion style's spring, shows each tab's icon as it passes (with a light tick), the tab's name under it and a soft glow beneath the bar. You can also drag the ball along the bar and let go over a tab. In a theme with a dark title colour (Sorbet, Crema…) the bar takes that colour.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta70 (280)`.
- [ ] You → Style: Motion, Icons and Tab bar show Classic, PRISM and Glass chosen; the app looks and moves as in beta69.
- [ ] Pick each motion: the dot on the track shows its feel; then press buttons, switch tabs and pages, open a list. Playful bounces, Calm glides, Crisp snaps, Electric jolts.
- [ ] Pick each icon style: the tab bar, top bar, menus and file rows change at once; the player's ±10 s buttons keep their digits.
- [ ] Pick **Meniscus**: tap tabs (the ball rolls, a tick per tab it passes), drag the ball and let go; the name under the ball; try a light theme, a dark one, Sorbet and Crema. Nothing on the pages hides under the bar.
- [ ] Close and reopen PRISM: the three choices are kept. Android's "Remove animations" still stops the motion.
- [ ] Everything in beta69's and earlier **Test this** below.

## 2.0.0-beta69 · 2026-12-06

The owner's verdict on what's left, step 1: "fix the app watch party so it follows the host, and remove every control from the watch party player (web and app) as it's playing live, just a live logo at the top right corner, still keep the seek bar so the user can see the time... remove the broadcast link sharing completely, users now need to connect first and then they can watch. Both for app and web." And: update the privacy policy.

**Changed**
- **Connect first, then watch** (N-154). Broadcasts have no links and no viewer codes any more: only devices connected to the hub can watch. On a PRISM phone: Hub › Broadcast › **Watch** shows the hub's broadcast (after joining in Hub › Connect) with one **Watch** button; nothing to scan or type. In a browser: pair on the hub page, then its Broadcast tab opens the player, which joins by itself. An unpaired browser is asked to pair first. Viewers show on the host's phone under their device's name; a viewer the host removes can't come back into that broadcast, and a device disconnected from the hub stops watching at once. The host's screen no longer has "Who can watch", the link, QR, Copy, Share or Viewer code. Old broadcast links lead to Broadcast › Watch with a note.
- **The watch party plays live** (N-155), in the app and the browser: it follows the host's file, play, pause and jumps (small drifts caught up by playing 5 % faster or slower). No controls: **LIVE** at the top right, the time and a time bar that only shows where the party is, plus sound (a tap in browsers, which mute until then), full screen and leave. In the app, a party that starts while you play a file on your own brings you back to follow the host. "Paused by the host" when the host pauses. The live screen's LIVE mark moved to the top right too.
- **Privacy policy 2026-12-06.2** (N-156, shown once): joining a hub and sharing in a room (files pass through the hub's phone and are deleted once collected), broadcasts for paired devices only.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta69 (279)`; the updated privacy policy shows once.
- [ ] Phone B joins phone A's hub (Hub › Connect). A starts a broadcast: on B, Broadcast › Watch shows it; Watch plays.
- [ ] A starts a watch party: B's player follows play, pause and jumps; only LIVE, the time, full screen and ✕ show. B playing a file on its own when the party starts is brought back to it.
- [ ] A browser paired on the hub page: Broadcast tab → Open player joins without a code; in a party, no play/skip/speed buttons, LIVE top right, "Tap for sound" if muted.
- [ ] An unpaired browser opening the player page: "Pair this browser first" with Open the hub page.
- [ ] Remove a viewer on A: it's out and can't rejoin that broadcast; disconnect a device in Hub › Devices: it stops watching.
- [ ] Everything in beta68's and earlier **Test this** below.

## 2.0.0-beta68 · 2026-12-06

The owner: "the qr code scanner isn't live, it first takes the photo and decode. Implement the live qr scanning via camera." They agreed to drop the "no camera permission" promise for it.

**Changed**
- **Live QR scanner** (N-153). Scanning a code (Hub → pair or send to a phone, Watch a broadcast) opens the camera full screen and reads it as you point: the camera is dimmed around a rounded frame with corner marks and a soft sweeping line; the moment a code is in view the marks turn green, the phone ticks, and the scanner closes with the code. A torch switch at the top, **Use a screenshot** at the bottom, ✕ to close. The camera stops as soon as the scanner closes.
- PRISM asks for the **camera permission** the first time you open the scanner. Refuse it and the scanner works as before: your camera app takes one photo, read and deleted straight away. If the camera can't open, **Take a photo instead** does the same.
- **Privacy policy 2026-12-06.1** (shown once): PRISM now uses the camera for the live scanner only, reads the picture on the phone, saves and sends nothing; the permission can be taken back in Android's settings.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta68 (278)`; the updated privacy policy shows once.
- [ ] Hub → Share → pair or send to a phone → scan: allow the camera; point at the other phone's QR code: it's read at once (green frame, a tick), no photo step.
- [ ] Watch → Scan a broadcast QR code the same way. Try a code on a phone in dark mode (light on dark).
- [ ] Torch on and off in a dark room; **Use a screenshot**; ✕ closes and the camera light/indicator goes off.
- [ ] Take the camera permission back in Android's settings, scan again: your camera app opens for one photo, as before.
- [ ] Everything in beta67's and earlier **Test this** below.

## 2.0.0-beta67 · 2026-12-06

The owner, testing before the first stable release, with five Remote access screenshots: the green "Tailscale is connected" line "doesn't catch the eye" in some light themes; change its colour so it shows in every theme, dark ones too, and "check if similar things exist somewhere else in the app. Fix it everywhere."

**Changed**
- **Status colours chosen per theme** (N-151). Every "good", "careful" and "something's wrong" line, icon, dot and the red Delete-style buttons now use a green, amber and red picked for each theme: readable on its cards (4.5:1 or better), clearly green, amber or red, and apart from the theme's own text, titles and buttons. Before, light themes shared one dark green that looked like ordinary text (in Matcha it matched the forest text exactly), Sorbet's errors were its own cherry red, and the night themes' green was their acid accent. Sorbet's errors now lean raspberry so they don't look like its cherry titles; Signal's warnings are yellow so they don't look like its orange buttons. Running, live, sent and saved marks use the same green.
- **Error toasts read in every theme** (N-152): the message keeps the toast's own text colour (a pink error line vanished on the light toasts of Kiln, Polar, Afterhours and Voltage); the red cross and the shake still say it failed.
- Kiln: a red that reads on its clay cards is nearly white, so its error lines look close to its text and rely on their words.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta67 (277)`.
- [ ] Hub → Remote access with Tailscale connected and the hub off: the green line stands out in every theme (try Sorbet, Crema, Linen, Matcha and a night theme).
- [ ] A warning (Hub with Wi-Fi off) and an error (Watch → a wrong link) in a few themes; the Delete button's red in a file's menu.
- [ ] Something that fails with a toast (e.g. a download of a bad link) in Kiln or Polar: the message is readable, with the red cross.
- [ ] Everything in beta66's and earlier **Test this** below.

## 2.0.0-beta66 · 2026-12-05

The owner on beta65's gallery: "taking so much space and looks messy... add mini options to select. No need for big full preview and the explanation"; "make different intros for each theme that match the vibe... redesign the intro for every theme"; "the current intro animation logo doesn't look fully clear and sharp. Animation is fluid but what about quality?" The planned icon, tab bar and motion rounds move to beta67–69.

**Changed**
- **Compact theme picker** (N-147): each theme is a small chip (its colour, "Aa" in its own typeface, its accent as a pill) on one grid for day and night; the chosen theme's name stands beside the row. No big previews, no description under each theme. About a third of the space it took.
- **An opening for every theme** (N-148), in its colours and typeface, matching its character:
  - **Light**: the pieces swirl in and lock, the tile opens behind them, the name rises letter by letter. **Dark**: the pieces drift in out of the dark towards a soft light, the tile opens, the name closes up.
  - **Sorbet**: a cherry tile pops like jelly, lemon pieces bounce in, sprinkles burst, the name drops and bounces.
  - **Crema**: a cobalt drop falls into an empty cup that fills with espresso, the mark rising with it; the name slides up over a cobalt underline.
  - **Linen**: the pieces are drawn in fine charcoal lines, then inked; one blue line runs under the name, which closes up gently.
  - **Matcha**: a forest circle settles into the tile, cream pieces unfurl like leaves, pink fizz streams up around it.
  - **Kiln**: the bone tile and clay pieces stamp down hard (the screen jolts), an acid spark strikes across, the name is wiped in behind a green edge.
  - **Polar**: ice outlines snap in, a scan line freezes them solid, a coral pulse at the centre, the name types in with a coral cursor.
  - **Afterhours**: the pieces flicker on like lilac neon, a lava light sweeps past, the name buzzes on letter by letter.
  - **Signal**: rings pulse out, a blue tile locks in, white pieces lock on the beat, an orange badge pops.
  - **Voltage**: a lime bolt strikes, the screen flashes, snow pieces jolt into place with sparks, the name slams down.
- **A sharp logo** (N-149): the mark is rebuilt from clean geometry (truly straight sides, truly round corners) instead of outlines traced from the scanned artwork, which had lumpy corners and slightly bent edges. Same shape (within a quarter of a unit in a 100-unit box); used in the openings, the app, the launcher icon and the web hub. The openings draw every frame as vector shapes from one clock, nothing scaled from a picture.
- **No colour flash before a themed opening** (N-150): the launch screen Android shows before PRISM's first frame takes the theme's colour (Android 13+; with Auto it follows the phone's dark mode).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta66 (276)`.
- [ ] You → Themes: small chips in two rows, the chosen one ringed and named; tap one (the app changes, the name changes).
- [ ] Pick each theme and reopen PRISM from the launcher (swipe it away from recents first): its own opening plays, in its colours; the logo is crisp; no paper or black flash before a coloured opening.
- [ ] Auto with different day and night themes: switch the phone's dark mode, reopen: the right theme's opening and colour.
- [ ] The launcher icon still looks right (the phone may cache the old one for a while).
- [ ] Everything in beta65's and earlier **Test this** below.

## 2.0.0-beta65 · 2026-12-05

The owner sent nine palette videos, a motion video and a tab bar video: "build a complete new themed ui/ux... use the exact colour plates... put them into light/dark mode theme preset by their colour... Do not change the default themes, keep them also." Their answers: all nine palettes, bold like the videos (main colour = page, second = titles and cards, accent = buttons), fonts and Phosphor icons per theme, a Meniscus tab bar, four motion characters, flat or glass surfaces per theme, a slowly moving backdrop, a gallery with a day theme and a night theme, and new names. This is round one of four: colours, type, surfaces, backdrop and the gallery.

**Added**
- **Nine new themes beside Light and Dark** (N-141, N-142). By day: **Sorbet** (bubblegum pink, cherry red, lemon yellow), **Crema** (butter yellow, espresso brown, cobalt blue), **Linen** (warm cream, charcoal, electric blue), **Matcha** (butter cream, forest green, hot pink). By night: **Kiln** (clay red, bone white, acid green), **Polar** (midnight navy, ice blue, hot coral), **Afterhours** (ink black, soft lilac, lava orange), **Signal** (midnight black, electric blue, sunset orange), **Voltage** (cobalt blue, snow white, acid lime). The exact colours from the videos; each sorted into day or night by how light its main colour is (Kiln's clay red is dark, so it's a night theme).
- **Type per theme** (N-143): Kiln Anton, Sorbet Bricolage Grotesque, Crema Archivo Black, Linen Instrument Serif, Matcha Fraunces, Polar Space Grotesk, Afterhours Unbounded, Signal Plus Jakarta Sans, Voltage Big Shoulders, each with a matching text face. Titles in capitals where the video's type was. All Google Fonts under the SIL Open Font License (`licenses/ThemeFonts-OFL.txt`).
- **Surfaces per theme** (N-144): flat solid cards for Kiln, Sorbet, Crema and Voltage; tinted glass with a lit edge for Linen, Matcha, Polar, Afterhours and Signal. Menus, windows and notices stay solid so they read over anything.
- **A slowly moving backdrop** (N-145): soft glows of the theme's colours drift on long loops with a faint sheen sliding across, like the silk in the palette video. It holds still with Android's animations off or in battery saver. Light and Dark keep their still backdrop.
- **Theme gallery** (N-146): You → **Themes** shows a card per theme (a tiny page in it, its name and mood, its colours in their 60 / 30 / 10 share). Pick one **By day** and one **By night**; the top bar's switch (Day, Night, Auto) shows the day theme, the night theme, or follows the phone.

**Not changed**
- **Light and Dark** look exactly as before and stay the default pair.
- Icons, the Meniscus tab bar and the motion characters come in beta66–68 (N-141).
- The privacy policy text for beta59's joining and sharing still waits for the owner's OK (N-128).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta65 (275)`.
- [ ] You → Themes: two rows, By day (Light, Sorbet, Crema, Linen, Matcha) and By night (Dark, Kiln, Polar, Afterhours, Signal, Voltage). Light and Dark are ticked.
- [ ] Top bar switch on Day, pick Sorbet: the whole app turns pink with cherry titles and yellow buttons. Pick Linen: cream with a serif title and glass cards.
- [ ] Switch on Night, pick Kiln, then Voltage, then Afterhours: each night theme shows at once. Back to Dark: exactly the old dark look.
- [ ] Switch on Auto: the phone's dark mode picks the night theme, light mode the day theme.
- [ ] Leave a themed page open: the backdrop glows drift slowly. Battery saver on (then reopen PRISM): it holds still.
- [ ] Menus, windows and the notice at the top read clearly on every theme. Player, broadcast and Safe lock follow the theme too; video still plays on black.
- [ ] Everything in beta64's **Test this** below, on Light and on one new theme.

## 2.0.0-beta64 · 2026-12-05

The owner on beta63's circle: "not bad, but it feels a little bit laggy and choppy... it make me thinking, what just happened... replace the animation with something that I can really see it animate and doesn't feel laggy or choppy. Make it seamless, refined and fluid."

**Changed**
- **Pages slide side by side** (N-140), replacing beta63's circle. The new page slides in from the side it lies on while the old one slides out the other way, both solid, over a still backdrop: the tab to the right comes from the right, going deeper comes from the right, Back sends the page out to the right. In Share and Broadcast the title and the Send/Receive or Go live/Watch switch stay still (its highlight slides along) and only the view below moves.
- **Smoother** (N-140). The circle redrew the whole page and its backdrop through a clip on every frame; the slide only moves each page's layer, on a spring that settles in about half a second without a bounce. The side's prism turn is unchanged.

**Not changed yet**
- The privacy policy text for beta59's joining and sharing still waits for the owner's OK (N-128).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta64 (274)`.
- [ ] Download → Queue → Library: each page slides in from the right; back to Download: from the left. Smooth, no stutter, no bounce.
- [ ] Hub › Share: Send ↔ Receive: the title and switch stay still, the view below slides. Same in Broadcast.
- [ ] Files › a folder: slides in from the right; Back: slides out to the right. Same in Cloud and Hub › Remote access.
- [ ] Everything in beta63's **Test this** below, except the circle.

## 2.0.0-beta63 · 2026-12-05

The owner: "Everything fixed so far". Changing pages (Download → Queue, Hub → Share) only moved the tab bar's icon; the page itself jumped from one frame to the next. Asked for motion graphics on every page change, identical across the app.

**Changed**
- **One page motion everywhere** (N-139). The new page opens as a circle from where you tapped (the tab, the Send/Receive or Go live/Watch switch, the folder or row) and spreads over the old one, with a thin ring at its edge; going back closes it into the spot it came from. Nothing fades out and in, and what both pages share (the top bar, a title, a switch) stays still, as asked in beta60. Used for the tab bar, views (Share, Broadcast, Files › Clean), the Files and Cloud explorers (into a folder and back), Hub › Browser setup and Remote access, and Share › Receive › +. Turning sides keeps its prism turn. With Android's animations off, pages change at once.

**Not changed yet**
- The privacy policy text for beta59's joining and sharing still waits for the owner's OK (N-128).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta63 (273)`.
- [ ] Tap Download → Queue → Library: each page opens as a circle from the tab you tapped, in about half a second; the top bar doesn't move.
- [ ] Hub › Share: Send ↔ Receive opens from the switch; the title and switch stay still. Same in Broadcast (Go live / Watch).
- [ ] Files › a kind or folder: it opens from the row; Back (button or gesture) closes it again. Same in the Cloud explorer.
- [ ] Hub › Remote access opens from its row; Back closes it.
- [ ] Hold the logo and turn sides: still the prism turn.
- [ ] Everything in beta62's **Test this** below.

## 2.0.0-beta62 · 2026-12-05

The owner (screenshot of Hub › Pairing code): there is no copy button; add it.

**Changed**
- **Copy code on the pairing code window** (N-138). Under the code, as on the broadcast's viewer code window. It copies the code shown at that moment (a fresh one appears once it's used or runs out).

**Not changed yet**
- The privacy policy text for beta59's joining and sharing still waits for the owner's OK (N-128).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta62 (272)`.
- [ ] Hub › Pairing code › **Copy code**, then paste it in the other device's code field: it pairs.
- [ ] Everything in beta61's **Test this** below.

## 2.0.0-beta61 · 2026-12-05

The owner (two screenshots): Remote access said "No VPN address yet" while Tailscale was connected, until the hub was turned on; other VPNs the same. Asked for a green line like "Tailscale VPN is connected. Turn on the Hub to connect WAN.", and for the other options to be tested.

**Fixed**
- **Remote access sees a connected VPN with the hub off** (N-137). It used to look for the VPN only among the hub's own addresses, which don't exist while the hub is off. It now reads the phone's VPNs itself, every two seconds while the page is open, and says (in green) "Tailscale is connected on this phone (100.x.x.x). Start the hub so devices in your Tailscale network can reach it.", with a **Start hub** button. ZeroTier and WireGuard are named when their interface says so; other VPNs read "A VPN". With the switch off, a hint says to turn it on.
- **Your own tunnel and bore with the hub off** (N-137). Both say when the hub is off and the tunnel has nothing to reach yet; Save says the hub takes the address once it's on. bore now forwards to the port set in Hub › Settings even while the hub is off (it always used 7743).

**Checked**
- Your own tunnel: the address is added to the certificate, only its host name gets through the hub over HTTPS, others are refused (new test). bore: its end-to-end test (TLS through the tunnel, the server's secret, refused wrong secrets) still passes.

**Not changed yet**
- The privacy policy text for beta59's joining and sharing still waits for the owner's OK (N-128).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta61 (271)`.
- [ ] Hub off, Tailscale connected, Hub › Remote access › Listen on VPN networks on: a green line names Tailscale and its 100.x address, with Start hub. Tap it: the line becomes the address button (https://100.x.x.x:7743).
- [ ] Disconnect Tailscale while the page is open: within two seconds it says no VPN is connected.
- [ ] Switch off with Tailscale connected: a grey hint says to turn it on.
- [ ] Your own tunnel with the hub off: after Save, a note says the hub is off.
- [ ] Everything in beta60's **Test this** below.

## 2.0.0-beta60 · 2026-12-05

The owner's three recordings: after Next in the player, the 1x and Next buttons shifted left for a moment; switching views (Go live / Watch) faded the whole page out and in, which felt flashy; the way Files / Screen switches inside the broadcast panel (only the highlight moves, the fields change in place) is how every switch should feel. Answers: the tab bar too; keep the side turn; keep the slide into deeper pages.

**Fixed**
- **The player's buttons stay put after Next** (N-135). While the next video loads, its shape isn't known yet and used to count as wide, so the full-screen button appeared for a moment and pushed Next and 1x left. Now only a known shape decides; until then the last video's answer stays. When the shape really changes (an upright video after a wide one), the button slides in or out instead of jumping.

**Changed**
- **Switching views doesn't reload the page** (N-136). Share's Send / Receive, Broadcast's Go live / Watch and Files › Clean's Large files / Duplicates: the title and the switch stay where they are, the switch's highlight slides across, and the view below is simply there.
- **Switching tabs doesn't either** (N-136). Tapping another tab in the tab bar shows its page at once: no slide from the side, no fade, no rows easing in; only the tab bar's highlight moves. Turning sides keeps its prism turn, and going deeper (a folder, Remote access, Share › Receive › +) keeps its slide.

**Not changed yet**
- The privacy policy text for beta59's joining and sharing still waits for the owner's OK (N-128).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta60 (270)`.
- [ ] Play an upright video from the Library with more after it, tap Next (bottom right): Next and 1x stay exactly where they are. After a wide video, the full-screen button slides in smoothly; after an upright one it slides out.
- [ ] Hub › Broadcast: tap Watch, then Go live: the title and switch don't move or fade, only the highlight slides, and the view below changes at once (like Files / Screen in the studio).
- [ ] Hub › Share: Send ↔ Receive behaves the same way. Files › Clean: Large files ↔ Duplicates too.
- [ ] Tap through the tab bar on any side: each page is there at once, nothing slides or fades in.
- [ ] Hold the logo and turn to another side: the prism turn is still there. Open a folder in Files: it still slides in.
- [ ] Everything in beta59's **Test this** below.

## 2.0.0-beta59 · 2026-12-05

The owner redesigned the Hub side: pairing happens once, in the Hub tab; only one phone runs the hub and the others join it; Share has Send (a simple file explorer, who to send to, live progress, declines) and Receive (received files, with + to send back, like shareit); Broadcast gets its own tab (Go live / Watch); the devices and remote access move into the Hub tab; a small mark on top while the hub is on; and pop-ups that come up on their own become notices at the top.

**Changed**
- **One room, anyone to anyone** (N-128, N-129). One phone runs the hub; other PRISM phones join it once with its pairing code (Hub › Join a hub: Scan QR code, Screenshot, or address and code), and browsers pair as before. Then every device sends to any other, or to several at once; a file between two devices that aren't the hub phone passes through the hub phone, which drops its copy once the recipient has it. Files the hub phone sends are read where they are, never copied. A joined phone asks the hub for news every second or two while it's connected.
- **Hub tab** (N-130). The hub's state and connecting are one panel: Start, Stop, the addresses, then **Pairing code** (a QR code for PRISM phones, the code for browsers; a fresh code appears when one is used or runs out) and **Browser setup** (trusting the certificate, as Connect was). With the hub off, **Join a hub** is right there; once joined, the panel says so, with Disconnect. Below: the **devices** (end a session) and **Remote access**. The Devices tab is gone.
- **Share tab** (N-131). Until this phone is in a room, Share asks to connect first (Go to Hub). **Send**: who to send to (Everyone or chosen devices), a simple explorer (Images, Videos, Documents, Installed apps, APK files and Folders; tap to pick, hold a folder to send all of it), a Send bar in the tab bar's place, and a **Sending** list with each file's progress per device: waiting for a yes, sending, being received, delivered, or declined. **Receive**: the files sent to you (accept, decline, progress, saved), and a **+** that opens the same explorer to send files back while receiving.
- **Broadcast tab** (N-132) with **Go live** (the studio, as the Broadcast tile opened) and **Watch** (scan a QR code, a screenshot, or paste a link).
- **Hub mark on top** (N-133). While this phone's hub runs ("Hub") or it joined one ("Joined"), a small pill with a live dot sits in the top bar on every side; a tap opens the Hub tab.
- **Notices instead of pop-ups** (N-134). Files sent to you are asked about in a small card that slides down from the top, wherever you are, instead of a window in the middle of the screen; swipe it away or tap × to answer later (it's still in Share › Receive). Windows you open yourself stay windows. The receiving question looks the same on the hub phone and on phones that joined it.

**Not changed yet**
- The privacy policy still describes beta55's sending and receiving; its update waits for the owner's OK (N-128).
- The web hub looks the same; browsers already send to anyone in the room.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta59 (269)`.
- [ ] Hub side tabs read Hub · Share · Broadcast · Clipboard · Settings.
- [ ] Phone A: Hub › Start. A small **Hub** pill appears in the top bar; turn to another side: it's still there; tap it: back to the Hub tab.
- [ ] Phone A: **Pairing code**. Phone B (hub off): Hub › Join a hub › **Scan QR code** (or Screenshot, or type the address and code). B's Hub tab says Connected to a hub, its top bar says **Joined**, and both phones list each other under Devices.
- [ ] B: Share › Send › Images, pick two photos, Send. A gets a notice at the top (not a window in the middle); Accept: B's Sending list shows the progress, then Delivered; A's Receive list shows them saved in Received.
- [ ] A: Share › Send › Installed apps, pick an app, send to B. B gets the notice at the top while on any side; Accept: the .apk (or .apks) lands in B's Received.
- [ ] Decline one on the other phone: the sender's row says it declined it.
- [ ] With a third device (phone or browser) paired: send from B to it (through A), and to **Everyone**: each recipient has its own line of progress.
- [ ] Share › Receive › **+**: the explorer opens; send a file back; back arrow returns to the received list.
- [ ] Folders: hold a folder in Share › Send › Folders and send it: its files arrive in Received.
- [ ] Broadcast tab: **Go live** is the studio; **Watch** opens a friend's broadcast from its QR code or link.
- [ ] A phone that isn't in a room: Share says **Connect first** with Go to Hub.

## 2.0.0-beta58 · 2026-12-05

The owner: the Cancel button was still on the pairing code window for a new device; remove it from every code window.

**Changed**
- **Code windows have only Done** (N-127). Hub › Connect's pairing code and a private file's viewer code lost Cancel code, like the broadcast's viewer code in beta55. Codes still end on their own (and a used one is replaced).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta58 (268)`.
- [ ] Hub › Connect › New pairing code: the window shows the code, Copy code and Done only.
- [ ] Everything in beta57's **Test this** below.

## 2.0.0-beta57 · 2026-12-05

The owner's beta log and two recordings: a video uploaded to the cloud wouldn't play until PRISM was restarted, and in full screen an upright video that came next was stretched to the wide screen.

**Fixed**
- **Newly uploaded videos play straight away** (N-125). Telegram's library keeps the file an upload was sent from as its copy, and reads only copies inside its own folder; PRISM prepared uploads in a folder of its own, so every read of a new upload was refused ("File is not inside the cache") until the library checked again at the next start. Uploads are now prepared inside the library's folder, so a new upload streams like any other.
- **An upright video after a wide one in full screen** (N-126). Moving to the next video, the player could miss the new picture size (it can arrive just before the move), so the upright video kept the wide one's shape: stretched, and the screen stayed sideways. Now the size counts once the new video plays its own picture, so the screen turns back upright with its turn animation, and for the moment the shape isn't known the picture waits unseen instead of showing stretched, then fades in.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta57 (267)`.
- [ ] Upload a video to the cloud and play it right after: it plays without restarting PRISM.
- [ ] Play a wide video full screen, then go to the next one that's upright: the screen turns upright and the picture keeps its shape (no stretching). Back to a wide one: full screen again.
- [ ] Everything in beta56's **Test this** below.

## 2.0.0-beta56 · 2026-12-05

The owner's beta log: PRISM closed when a folder was added to Folder backup, and the Files side wouldn't send a folder to the cloud.

**Changed**
- **Send whole folders to the cloud from Files** (N-123). Select folders (and files) and tap To cloud: each folder goes up as a folder under Cloud › From phone, with its sub-folders and everything in them (hidden files left out). Sending the same folder again adds only what's new.

**Fixed**
- **Adding a folder to Folder backup closed PRISM** (N-124). With "Only while charging" on, the "back up now" job asked Android to run it ahead of other work, which Android refuses for jobs that wait for the charger. It now runs as ordinary work in that case (it waits for the charger anyway).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta56 (266)`.
- [ ] Cloud › Settings › Folder backup: add a folder (with "Only while charging" on, and off): no crash; it backs up (on the charger when that's on).
- [ ] Files: select a folder, To cloud: Cloud › From phone has the folder with its sub-folders and files. Send it again: nothing is uploaded twice.
- [ ] Everything in beta55's **Test this** below.

## 2.0.0-beta55 · 2026-12-05

The owner's next Hub round (screenshots): the web Send page's transfer row spilled out of its card around the transfer code; files sent to the phone were taken on their own (or waited unseen on Receive); Receive's pairing code renewed forever; the broadcast's Cancel code left its sheet open; and rows of buttons wrapped untidily.

**Changed**
- **Files sent to PRISM ask first, wherever you are** (N-119). When a paired browser or phone sends you files, a pop-up shows who, which files and how big: **Accept** (they're saved in Received as they arrive), **Decline**, or **Later**. Several files from one sender come as one question. When PRISM isn't on screen, a notification says who wants to send you how many files (never their names) and opens PRISM. Hub › Receive no longer takes files on its own; a file still waiting shows Accept and Decline there too.
- **No transfer code** (N-119, the owner's call). Devices pair with a code once; after that a transfer is just asked and answered. The web Send page shows "Waiting for them to accept", the web Receive page has a plain **Accept**, and a phone sending to PRISM says "Waiting for the other phone to accept it." An unanswered request ends after 5 minutes (it was 2).
- **Receive: Stop the code** (N-120). The pairing code that renews itself every two minutes can be stopped (and shown again); devices already paired can still send.
- **Broadcast: the viewer code sheet has only Done** (N-120). Cancel code is gone; codes end on their own after 30 seconds.
- **Buttons share their row** (N-121). Rows of buttons now split the width equally instead of wrapping at different widths: the broadcast's QR · Copy · Share, Add videos · Add folder, Viewer code · Stop, the watch party's −10 · Play · +10 · End, Hub › Connect, Clipboard, Not on Wi-Fi, the You sheet (Reconnect · Background, Tour · Privacy, the error report and beta log), the cloud's recovery key and error, the background guide, Files › Duplicates and the cookie buttons.

- **Privacy policy updated** (version 2026-12-05.3, shown once): it now says files are only received after you tap Accept, and that the notification names the sender, never the files.

**Fixed**
- **The web Send page's transfer row stays inside its card** (N-122): with no code boxes left in it, and long names wrap.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta55 (265)`.
- [ ] From the web hub (or another phone), send a file to PRISM while you're on another tab of the app: the pop-up asks; Accept saves it in Received. Try Decline and Later too.
- [ ] Send with PRISM in the background: a notification appears; tapping it opens PRISM with the question.
- [ ] Web Send: no code; the row says "Waiting for them to accept" and fits the card. Web Receive: Accept takes a file the phone sends.
- [ ] Hub › Receive: Stop the code, then Show a code again.
- [ ] Broadcast › Viewer code: only Done.
- [ ] Broadcast, Hub and You sheet: rows of buttons are even, one row each.
- [ ] Everything in beta54's **Test this** below.

## 2.0.0-beta54 · 2026-12-05

The owner's screenshot of the web hub on a phone: the tab names sat unevenly across the top.

**Changed**
- **Web hub tabs centred on phones** (N-118). Send, Receive, Clipboard and Broadcast share the bar equally, each name in the middle of its part; the highlight's corners follow the bar's. On small phones the tabs tighten so all four fit (checked at 411, 390, 375, 360 and 320 px), and on the smallest the count on Receive becomes a dot. Wide screens keep the side menu.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta54 (264)`.
- [ ] Open the web hub in a phone browser: the four tabs are evenly spread with their names centred; tapping one slides the highlight there.
- [ ] Everything in beta53's **Test this** below.

## 2.0.0-beta53 · 2026-12-05

The owner's first Hub list (screenshots and three recordings): the web player's play button hidden under another button, no audio or subtitle choice in the browser, all files offered for a broadcast and none addable once it's on, a Try again loop after a broadcast ends, received files on the Send page, a tap ring cut off, and a Hub that felt static. Plus beta52's two follow-ups: a drawn check and the battery icon's weight.

**Changed**
- **Audio language and subtitles in the browser** (N-116). The web player's CC button now lists the subtitles inside the video and its audio tracks ("Hindi · 5.1 · E-AC-3", "English · Stereo · AAC"). Picking subtitles: the host phone turns them into the browser's format (a few seconds the first time). Picking another audio track: the host phone makes a copy of the video with that audio, showing "Preparing English audio · 42%" with a ring at the top of the picture (Cancel keeps the current audio), then playback carries on from the same moment. Sound a browser can't play (AC-3, E-AC-3, DTS) is converted to AAC, so a video that played silently can get its sound back. Picture subtitles (PGS, DVD) are listed but only PRISM's app can show them. PRISM's own player (Watch a broadcast) already picks audio and subtitles itself.
- **Videos only, and more while it's on** (N-115). Broadcast → Choose videos shows only videos in the picker (your phone showed every file). On air, **Add videos** and **Add folder** add more; viewers see them within a few seconds.
- **The web hub has a Receive page** (N-117). Files sent to your browser are there, with a count on Receive while one waits for its code, and a note when a new one arrives. The Send page keeps just the form and what's being sent right now.
- **Motion in the Hub** (N-117). In the app: Send/Receive and Paired/Remote slide between each other, the Hub's state dot changes colour and rings once when it starts or stops, the status words roll over and Start/Stop trade places, the addresses unfold, the broadcast studio moves between "New broadcast" and on air, viewers slide in, and a received file gets a drawn check when it's saved. In the browser: the menu's highlight slides to the page you pick, pages rise in, and new rows slide in one after another.
- **Checks are drawn** (N-113): circle, then tick, about half a second, on the cloud's opening rows and the background guide's steps (they used to pop).

**Fixed**
- **The web player's play button on phones** (N-114). On a narrow screen the right-hand buttons spilled over the play button. Now back 10 s, play and forward 10 s sit in the middle of the picture, like PRISM's own player, and the bar keeps the time, CC, speed, settings, picture-in-picture and full screen.
- **No Try again loop after a broadcast ends** (N-117). A finished broadcast shows **Exit** only (back to where you opened the link, or "You can close this tab"). Try again stays where it can help: the host phone didn't answer, or you left or were removed from a broadcast that's still on (Join again).
- **A tap's ring cut off** (N-112). The ring around a button that was last in a sheet (Copy address under the QR code) was cut by the sheet's scroll edge. Sheets now leave room for it; the selection bar's buttons got a smaller ring that stays inside the bar. Checked across the app: other scrolling pages already leave room.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta53 (263)`.
- [ ] Hub → QR code → Copy address: the ring around the button is whole.
- [ ] Broadcast → Choose videos: only videos in the picker. Start it, then Add videos and Add folder: a viewer's browser shows them within a few seconds.
- [ ] In a phone browser, play a broadcast video: play is in the middle with back and forward; nothing overlaps at the bottom.
- [ ] CC button on a video with several audio tracks (your Dark episode): pick another language; the ring and percentage show at the top; it carries on from the same moment with the new audio. Pick subtitles inside the video: they appear after a few seconds.
- [ ] Stop the broadcast while a browser watches: the page says it ended, with Exit only; Exit goes back or says the tab can be closed.
- [ ] Web hub: Receive shows files sent to the browser (count on Receive, Accept with the code there); Send shows only the form and what's being sent.
- [ ] App Hub: switch Send/Receive and Paired/Remote, start and stop the hub, start and stop a broadcast: everything moves instead of jumping.
- [ ] Everything in beta52's **Test this** below.

## 2.0.0-beta52 · 2026-12-05

The owner tested beta51's full-screen swipe zones: they work, but the zone lighting up on every swipe isn't needed.

**Changed**
- **Full-screen swipe zones show once** (N-111). The zones and their labels show the first time a video goes full screen, and a swipe lights its zone only then. After that nothing lights up: the zones work as before (left brightness, right volume, middle swipe down minimizes), with just the brightness or volume bar at the top.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta52 (262)`.
- [ ] Full screen: swipe on the left, the right and down the middle. No grey area lights up; brightness, volume and minimize work.
- [ ] Everything in beta51's **Test this** below.

## 2.0.0-beta51 · 2026-12-05

The owner's list for the Cloud side, with a beta log from HyperOS 4: swiping down a full-screen video changed brightness or volume instead of minimizing, opening a document showed nothing until the notification, and "PRISM can't reach Telegram right now" came and went while PRISM sat in recent apps.

**Changed**
- **Full-screen video has three swipe zones** (N-109). Left third: brightness. Right third: volume. Middle third: swipe down to minimize, as on the upright screen (the same thirds as the double tap). The first three times a video goes full screen the zones show for a moment; after that the zone you swipe in lights up softly.
- **Opening a cloud document shows its progress** (N-110). The row reacts at once: a ring runs round the file's icon and fills with the download, a short bar with a moving shine sits under the name, with the percentage ("Downloading to open · 42%", or "Waiting for the transfer before it…" when another transfer goes first). A tick pops in when it's here, then the file opens. A second tap while it's coming does nothing. Apps (.apk) to install from the cloud show it too.
- **Reconnect button** (N-107). When the cloud can't reach Telegram, the Cloud home shows a card with **Reconnect** and **Keep connected**, and the You sheet has the same buttons. Reconnect asks Telegram's library to connect right now (and opens the cloud again if opening it had failed).
- **Keep PRISM connected: a guide for your phone's maker** (N-108). PRISM reads which company made the phone (Xiaomi/Redmi/POCO, OPPO, realme, OnePlus, vivo/iQOO, Huawei, Honor, Samsung, Tecno/Infinix/itel, ASUS) and lists what that phone needs, each step opening the right settings screen where there is one. Xiaomi: **Autostart** on, **Battery saver → No restrictions**, and **lock PRISM in recent apps** (that one is by hand: the guide says how). Plus Android's own battery optimization, with its state. On those phones the Cloud home suggests the guide once (**Set up** or **Later**); it's also in Cloud → Settings → This phone. No new permission: PRISM only opens the phone's own settings.

**Fixed**
- **The cloud reconnects on its own sooner** (N-107). The log showed the phone cutting PRISM's connections while it was in the background ("Software caused connection abort"), after which Telegram's library waited longer and longer between tries. Now, when Android says the phone has blocked PRISM's network, the account shows **Phone paused** instead of "No connection", and the moment it lets PRISM back online PRISM reconnects at once. A connection stuck for 20 s is also asked to reconnect right away, and so is one that isn't connected when you come back to PRISM.
- **"No connection" while files were still loading** (N-107). The red mark only looked at Telegram's main connection, which can say "connecting" while downloads go on. File data moving now counts as connected, so the mark goes away as soon as anything comes through.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta51 (261)`.
- [ ] Play a video full screen (sideways). The zones show for a moment. Swipe up or down on the left: brightness. On the right: volume. Swipe down in the middle: the video shrinks to the floating box. Swipe up in the middle: nothing.
- [ ] Cloud → Documents (or a folder): tap a document that isn't on the phone yet. The row shows the ring, the bar and the percentage at once, a tick, then it opens. Tap one you opened before: it opens straight away.
- [ ] Cloud home: the **Keep PRISM Cloud connected** card shows once. **Set up**: the steps for Xiaomi; each **Open** goes to the right screen (Autostart list, PRISM's battery page). Turn them on, lock PRISM in recents, come back: Android battery optimization says Off when you set it so. **Later** hides the card. The guide is also in Cloud → Settings.
- [ ] Leave PRISM in recent apps for a while like before. If the mark shows, it should say **Phone paused** or **No connection**; tap **Reconnect** (Cloud home or You sheet): it connects within a few seconds. Opening PRISM again should also reconnect by itself. Send the beta log if it still stays stuck; it now notes when the phone blocks and unblocks PRISM's network.
- [ ] While a cloud video or song is loading, the account photo shows no red mark.
- [ ] Everything in beta50's **Test this** below.

## 2.0.0-beta50 · 2026-12-05

The owner's list after beta49: the video cards everywhere, the cloud's kinds, and songs that wouldn't stream right after their upload.

**Changed**
- **Videos two to a row in Files and Cloud too** (N-105), like the Library's: picture, resolution, length, name, size and date. Files → Videos and Cloud → Videos. Hold a card to start selecting (a ring shows on each card, a tick on the picked ones); tap to pick more. Photos keep their grid.
- **Cloud Kinds** (N-105): **Photos** and **Videos** are separate, and the **Backups** tile is gone (backed-up folders are still under Places).

**Fixed**
- **A song can be played right after its upload** (N-106). Telegram's library kept PRISM's temporary copy of the upload as if it were the downloaded file, and that copy is deleted once sent, so playing it straight away said "Couldn't reach your cloud" until Telegram's library noticed. PRISM now checks that copy first and fetches the song from Telegram when it isn't there, and a part that can't be read is fetched again once instead of stopping playback.
- **Songs sent as a plain "file"** (N-106). Some apps hand a song to PRISM without saying it's audio; it went under Documents instead of Audio. Files with no useful type are now sorted by their name (.m4a, .mp3, .opus, .mkv, .jpg…), including ones already in the cloud, and new uploads of them get their song cover or video preview.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta50 (260)`.
- [ ] Upload a song to the cloud and play it as soon as the upload finishes: it plays.
- [ ] Cloud: Kinds shows Photos, Videos, Audio, Documents (no Backups). Videos: two to a row with resolution and length; tap plays; hold, then tap others, selects (Share, Delete, More work). Photos: the grid as before.
- [ ] Files → Videos: two to a row; tap plays; hold selects. Files → Images: the grid as before.
- [ ] Cloud → Audio: songs you uploaded before are there. If one is still missing, look in Documents and tell me its type (the ending of its name).
- [ ] Everything in beta49's **Test this** below.

## 2.0.0-beta49 · 2026-12-05

The owner confirmed beta48's fix (no bar flash when the video box closes), and sent a beta log: PRISM closed every time the Library opened.

**Fixed**
- **The Library opens again** (N-104). beta47's series grouping reads video names with a few text patterns. One of them, the one that drops bracketed parts like `{…}`, was written in a way Android's pattern engine refuses, although the computer the tests run on accepts it. So the grouping failed to load on the phone and took PRISM down with it, every time the Library opened. The pattern is corrected, and a new test checks every pattern in the app for what Android refuses.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta49 (259)`.
- [ ] Media → Library opens. Videos: two columns, episodes of a series grouped. Open a group, play one, Next goes to the next episode. Turn **Group series** off and on. Songs: the list as before.
- [ ] Everything in beta48's and beta47's **Test this** below (beta47's Library items couldn't be tested before).

## 2.0.0-beta48 · 2026-12-05

The owner tested beta47: fine, with one bug seen in a screen recording.

**Fixed**
- **No flash of the old mini bar when the video box closes** (N-103). Dragging the floating video box down (or tapping its ×) showed the old "Playing" bar for a split second. Closing stops the player first, which clears the video's tracks, and the app still draws the mini player while it slides away, so for those frames it took the video for a song. A stopped or emptied player now keeps what the mini player last showed: a closing video stays the box until it's gone.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta48 (258)`.
- [ ] Play a video, minimize it, drag the box down: it goes away with no bar flashing at the bottom. The same with the box's ×.
- [ ] Play a song, minimize it, close the mini bar: it goes away as before.
- [ ] Everything in beta47's **Test this** below.

## 2.0.0-beta47 · 2026-12-05

The owner's list after beta46 (with a VLC and a YouTube recording as examples, not to copy).

**Changed**
- **Locked player** (N-99): one tap shows the name, times, progress line and slider; the next tap hides them (a swipe only shows them; they go after 5 s untouched). The slider answers like VLC's: a tap on it nudges the lock part way and springs back to show the swipe, a trail fills behind the lock as it's dragged, the label fades under it, and a soft glint runs across the label at rest.
- **Floating video mini player** (N-100), like YouTube's but not cut in half: a minimized video floats in a rounded box of its own shape (wide or upright, never stretched) in the bottom corner. Pause and close are on it, with a thin progress line. Tap it or swipe it up: the player grows out of it. Drag it sideways: it moves to the other corner. Drag it down: it closes. Songs keep the mini bar as before.
- **Shrink into the box** (N-100): swiping down on a video, the minimize button and Back shrink the picture onto the box's place while the controls fade and the black turns into the app's background; the app then takes over with the box in the same spot. Opening from the box grows the picture back out of it. From full screen too.
- **Library videos in two columns** (N-101), like VLC: picture, resolution (720p, 1080p, 4K), length, name and size.
- **Series and movies grouped** (N-101): videos with similar names make one card ("Dark · 2 videos", "John Wick · 2 videos"), read from S01E02, 1x02, Episode 2, Part 2, Chapter 2 or a number after the title, ignoring release tags (1080p, HEVC, WEB-DL, Hindi, ESub…), years and brackets. Opening a group lists its videos in watching order; playing one goes on to the next. The **Group series** chip turns it off.
- **More refined player motion** (N-102): the video controls glide in from their edges and the middle buttons grow in; a new song's cover crossfades and its name slides in from the side it came from.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta47 (257)`.
- [ ] Lock a video: tap (overlay shows), tap (it hides). Tap the lock knob (it nudges and springs back); drag it halfway (trail, springs back), all the way (unlocks).
- [ ] Play a video, swipe down: it shrinks into a box in the bottom right; the app is there with the box in the same place. Tap the box: the player grows out of it. Do the same from full screen and with the minimize button and Back.
- [ ] Drag the box left past the middle (moves to the left corner), drag it down (closes). Pause and close on it work. An upright video's box is upright.
- [ ] Play a song and minimize: the mini bar as before.
- [ ] Library → Videos: two columns with resolution and length; episodes of a series and parts of a film are grouped; open a group, play one, Next goes to the next episode. Turn **Group series** off and on.
- [ ] Everything in beta46's and earlier **Test this** below.

## 2.0.0-beta46 · 2026-12-05

The owner confirmed beta45: the long MKV jumps now. Two player requests.

**Changed**
- **Swipe to unlock** (N-98), VLC's idea in PRISM's style. While the screen is locked, a tap shows the video's name, the time played and left, a progress line (for looking only: it can't be dragged while locked), and a slider at the bottom: drag the lock all the way to the right to unlock. Letting go before the end sends it back. It all fades away when nothing is touched.
- **Rotate lock** (N-98), next to the screen lock in the player's top bar. When it's on, the player keeps its mode however the phone is turned: a video opened with the phone upright stays upright (even a wide one), turning the phone sideways doesn't switch to full screen, and turning it upright doesn't leave full screen. In full screen, turning the phone from one side to the other still turns the picture. The full-screen button still works. PRISM remembers the setting. When it's off, everything works as before.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta46 (256)`.
- [ ] Lock the screen, tap: name, times and the line show; dragging the line does nothing; swipe the lock halfway and let go (stays locked), then all the way (unlocks). Same in full screen. Back also only shows the slider.
- [ ] Turn the rotate lock on, hold the phone upright and open a wide video: it stays upright. Turn the phone sideways: still upright. Press full screen, then turn the phone upright: still full screen. Flip the phone to the other side: the picture turns.
- [ ] Turn the rotate lock off: wide videos open in full screen again and turning the phone switches modes, as before.
- [ ] Everything in beta45's and earlier **Test this** below.

## 2.0.0-beta45 · 2026-12-05

The owner's beta log on beta44: the 156-minute MKV was a video the player couldn't jump in, as suspected, but **Fix** failed on the phone (twice).

**Fixed**
- **Jumping in MKV videos without a usable index** (N-97). The player's MKV reader only finds the index through a table at the start of the file; when the index is missing, or that table points to another table instead, it turns jumping off even though it knows the length. Now PRISM's player searches such a file by time instead, like VLC: it guesses a place, finds the next piece of video there, reads its time, and narrows down in a few steps. The 10-second buttons, the seek bar and swiping work right away, with nothing to fix and the file unchanged. Videos with a usable index are played exactly as before. Cloud MKVs get it too (each jump reads a little more from the cloud).
- **Fix, when it's still needed** (videos without even a known length, or other kinds): it now tries two more careful ways if the first fails (only video, audio and subtitles; timestamps rebuilt), and the beta log says why each one failed (FFmpeg's own words, with the file's paths and name taken out).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta45 (255)`.
- [ ] Open the 156-minute MKV: no note this time; the 10-second buttons, the seek bar and swiping jump within a second or two. Try the start, the middle and near the end.
- [ ] Other long and short videos: as before.
- [ ] If anything still can't jump, send the beta log: it says which kind of video and, if Fix was tried, why it failed.
- [ ] Everything in beta44's and earlier **Test this** below.

## 2.0.0-beta44 · 2026-12-05

The owner's report: in long videos (over an hour), the 10-second buttons and the seek bar didn't work.

**Fixed**
- **Videos the player couldn't jump in** (N-96). Length itself isn't the problem: hour-plus MP4, MKV and TS files made the usual way jump fine (checked at 55, 65 and 75 minutes). What can't be jumped in, at any length, is a video saved in pieces without an index (a live stream's replay, for example, which is why they're often long). The player plays it from the start but ignores every jump, so the buttons, the seek bar and swiping did nothing.
  - **Downloads** are now saved with an index when they arrive without one ("Adding an index for seeking"). Nothing is re-encoded, so it's quick and the quality is the same.
  - **Videos you already have:** the player says "This video was saved without an index, so it can't jump" and offers **Fix**. It writes the same video with an index next to the original, swaps it in, and carries on from where you were. The original isn't touched until the fixed one is complete and checked. Where PRISM can't change the file, it saves a fixed copy in Downloads / PRISM / Video.
  - In such a video, the 10-second buttons and swiping bring up that note instead of pretending to work.
  - The beta log notes each video that can't be jumped in (its kind and length, never its name), in case the cause is something else.
  - Cloud videos can't be fixed in place; the player says why.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta44 (254)`.
- [ ] Open one of the long videos where skipping didn't work. If the note appears, tap **Fix**, wait for 100%, then try the 10-second buttons, the seek bar and swiping. It should carry on from the same spot.
- [ ] If no note appears and skipping still doesn't work, send the beta log (You → Beta log) right after trying.
- [ ] Download a long live stream replay: the status shows "Adding an index for seeking" if it needs one, and the saved video jumps fine.
- [ ] Short videos and cloud videos: unchanged.
- [ ] Everything in beta43's and earlier **Test this** below.

## 2.0.0-beta43 · 2026-12-05

The owner's list: the player like VLC and MX Player, folder backup without the extra folder, and song covers in the cloud.

**Changed**
- **Subtitles are plain white text** (N-93): no black box. A soft shadow keeps them readable on bright scenes. They sit lower than before and move up only while the controls cover them.
- **Swipe sideways to move through a video** (N-93), like VLC and MX Player. The whole width of the screen is 90 seconds (or the whole video if it's shorter). "+0:32" and where you'll land show while you drag, and the video jumps there when you lift your finger. This replaces swiping to the next or previous video; the Next button stays.
- **Lock** (N-93): the lock in the player's top bar ignores every touch (taps, double taps, swipes, the back gesture) so nothing happens by accident. A tap shows the lock for a few seconds; tap it to unlock.
- **Folder backup without the extra folder** (N-94): backed-up folders go straight to the top of your cloud under their own names, subfolders included. Folders backed up before are moved out of "Folder backups" once. Where a folder of that name already exists at the top, the contents join it. Nothing is replaced and nothing is uploaded again.
- **Song covers in the cloud** (N-95): songs show their cover in the Cloud Explorer, the mini player and the player's Up next list, instead of a music note. New uploads carry it. For songs uploaded before, PRISM reads the cover from the song once (only the part of the file it's in), shows it, and keeps it with the song as an encrypted preview, so it's quick next time and on your other phones. Songs without a cover keep the music note.
- **Privacy policy 2026-12-05.2**: the folder backup point says where folders go now.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta43 (253)`; the privacy policy shows 2026-12-05.2.
- [ ] Play a video with subtitles: white text, no box, a little lower. Show the controls in full screen: the subtitles move up out of their way, and back down when they hide.
- [ ] Swipe left and right on a video: the time shows while you drag and the video jumps when you let go. Upright and full screen.
- [ ] Press the lock: tap, double-tap, swipe and back do nothing; a tap shows the lock; tap it to unlock.
- [ ] Open the Cloud: the "Folder backups" folder is gone and your backed-up folders are at the top, with all their files. (If one stays, it holds only files whose names clashed.) Add a file to a backed-up folder: it goes to the folder at the top.
- [ ] Open a cloud folder with songs: covers appear (the first time after a moment). Play one and minimize: the mini player shows the cover. Upload a new song: its cover shows right away.
- [ ] Everything in beta42's and earlier **Test this** below.

## 2.0.0-beta42 · 2026-12-05

The owner's report: Facebook videos saved without ".mp4"/".mkv" (the file itself fine), and the transfer shutdown problem found while building beta41.

**Fixed**
- **Downloads with long titles saved without an extension** (N-91). Facebook uses the whole post as a video's title. PRISM shortened names to 170 characters, but did it after adding ".mp4", so a long title pushed the extension off the end. Now only the title part is shortened and the extension is always kept. Names are also kept under Android's limit of 255 bytes, which 170 characters of Bengali or emoji went over, and they're cut between whole characters (no half emoji).
- **A rare crash when phone-to-phone Send or Receive stops** (N-92). If a connection ended at the very moment the transfer server shut down, copying the list of open connections could fail. The same kind of copy is fixed in two more places (the receiver and the hub's shutdown).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta42 (252)`.
- [ ] Download the same Facebook video again: the file ends in `.mp4` (or `.mkv` if you picked it), and its name starts with the post's text.
- [ ] Download a YouTube video: its name is as before.
- [ ] Send or Receive between two phones, and stop it while a file is still going: no crash.
- [ ] Everything in beta41's and earlier **Test this** below.

## 2.0.0-beta41 · 2026-12-05

The owner didn't like the label under the button (beta40) and asked for it to take the button's place instead.

**Changed**
- **"10 seconds" takes the skip button's place** (N-90). In portrait, pressing +10 or −10 fades that button out and shows the arrows and "10 seconds" exactly where it was; the button comes back when the label fades. Tapping the same spot again keeps skipping and adds up: 20, 30, 40 seconds and so on. Both sides work the same. Double-tapping the left or right of the video shows the label in the same place. Full screen is unchanged (the label at the side, buttons stay).
- Quick taps no longer let an earlier tap's fade hide the label early.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta41 (251)`.
- [ ] Play a video upright, press +10: the button turns into "10 seconds" and comes back after about a second. Tap the same spot quickly a few times: 20, 30, 40 seconds, and the video jumps that far.
- [ ] The same with −10.
- [ ] Double-tap the right and left side of the video: same label in the button's place.
- [ ] Full screen: unchanged.
- [ ] Everything in beta40's and earlier **Test this** below.

## 2.0.0-beta40 · 2026-12-05

The owner's recording: in portrait, the "10 seconds" label covered the skip button. Cloud video streaming was reported broken, then confirmed working on beta39 by the owner, so it's unchanged.

**Fixed**
- **"10 seconds" on top of the skip button** (N-89). In portrait, the side of the screen is where the skip buttons are, so the label (shown at the side) covered them. It now appears just under the button you pressed. Full screen keeps it at the side, where there's room.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta40 (250)`.
- [ ] Play a video upright, press +10 and −10: "10 seconds" shows under that button, not over it. Press again quickly: "20 seconds", same place.
- [ ] Double-tap the right and left side: same label, same place.
- [ ] Full screen: unchanged (at the side).
- [ ] Everything in beta39's and earlier **Test this** below.

## 2.0.0-beta39 · 2026-12-05

The owner's recording on beta38: the music screen no longer flashes, but a video's first play was black, and after opening the mini player full screen and minimizing again, the mini player was black. The owner tested the rest of beta37 and beta38: everything else looks right.

**Fixed**
- **Black video in the full player on first play, and black mini player after minimizing again** (N-88). The full player and the mini player share one connection to the player, and a player draws on one picture at a time. Each picture took the video when it appeared and never handed it back. Since beta38 the full player opens on its video screen at once, so the mini player (still active underneath for a moment) appeared after it and took the picture: the full player stayed black while the video played in the mini player. And when the full player closed, nobody asked for the picture back, so the mini player stayed black. Now the picture always goes to the player you can see: the full player while it's open (picture-in-picture too), the mini player only while its screen is in front, and it's handed back when one closes.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta39 (249)`.
- [ ] Tap a video in the Library: it plays with picture in the full player from the start.
- [ ] Minimize it: the mini player shows the picture. Tap the mini player: full screen with picture. Minimize again: the mini player shows the picture. Repeat a few times.
- [ ] Close the mini player, then tap another video: picture from the start.
- [ ] Picture-in-picture (the PiP button, or Home while a video plays) still shows the video.
- [ ] Everything in beta38's and earlier **Test this** below.

## 2.0.0-beta38 · 2026-12-05

The owner's real recording of a video opening the music screen first (the earlier file was VLC). Everything in beta37 is still to be tested.

**Fixed**
- **A video showed the music screen for a moment** (N-87). The recording was made on beta36: close the mini player, tap a video, and the music screen ("MP4 · Audio", a note icon, "Player") shows before the video. beta37 already fixes that case. The deeper cause, found in Media3's own code: when the player is handed new files, it keeps reporting the last file's tracks and picture size until it has read the new one. So with a song playing in the mini player, tapping a video still showed the music screen first (and a song tapped while a video played showed a black video screen first). PRISM now counts tracks and picture size only once they're reported for the file that's actually playing; until then the file's name decides (or Android's type for it, when the name has no extension).
- The player shows the new file's name at once, not "Player" or the last file's name.
- A video no longer turns the screen to the last video's shape (wide or upright) before its own size is known.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta38 (248)`.
- [ ] Close the mini player, then tap a video in the Library: it opens straight on the video screen, with its name at the top.
- [ ] Play a song, then tap a video (with the song still in the mini player): straight to the video screen.
- [ ] Play a video, then tap a song: straight to the music screen.
- [ ] Play an upright video, then a wide one (and the other way round): each turns to its own shape.
- [ ] Everything in beta37's and earlier **Test this** below.

## 2.0.0-beta37 · 2026-12-05

The owner's report on beta36 (square shadow corners, the seek bar, a video opening the music screen first) and a faster YouTube reader (owner's call: the first two of three options; prefetching on paste was dropped for privacy).

**Fixed**
- **Square shadow corners** (N-85). The "square with sharp corners" was the edge of a shadow cut off by a fading layer: while something faded in or out (a song's cover being swiped, menus, dialogs, the toast, the pages and the tab bar switching), Android drew it into a rectangle the size of the card first, and the soft shadow around it was cut at that rectangle. These now fade each drawing on its own, so the shadow keeps its rounded shape the whole time. Every shadow in the app was checked; the ones not listed here never fade.
- **The seek bar couldn't be dragged freely** (N-85). It had two touch handlers: the tap one ended the drag as soon as the finger moved, and a slightly slanted swipe went to the player's swipe-down instead. One handler now follows the finger from the moment it touches the bar, in any direction, and seeks when it's lifted. A tap still seeks.
- **A video opened the music screen for a moment first** (N-85). The player showed its music layout until the video's tracks were known. Now a file named like a video gets the video layout from the start. (The fourth recording showed VLC playing the file, so PRISM's part was this flash.)

**Changed**
- **YouTube links are read inside PRISM** (N-86). YouTube videos, Shorts and youtu.be links are read by NewPipe Extractor (the reader of the NewPipe app) running in PRISM itself: about 1.5 s for the first link and under 1 s after, instead of starting Python and yt-dlp. The download then starts from what it found. If YouTube changes something NewPipe doesn't know yet, PRISM reads the link with yt-dlp as before, by itself. Other sites, playlists and channels use yt-dlp as before.
- **Several pieces at once** (N-86). Sites that send a video as many small pieces (X, Instagram, Facebook, Vimeo and many others) now download four pieces at the same time instead of one after another. YouTube files come in 10 MB parts so YouTube doesn't slow them down.
- **Privacy policy 2026-12-05.1**: the Download point names the YouTube reader. What PRISM contacts and when is unchanged: only the site you analyze, only when you ask, no cookies or account for this.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta37 (247)`; the privacy policy shows version 2026-12-05.1.
- [ ] Analyze a YouTube video, then another: both should be quick (about 1–2 s), with qualities, audio languages and subtitles as before.
- [ ] Download a YouTube video (one quality, one with subtitles, an audio-only one): each should finish and play. If one fails, send the beta log.
- [ ] Download from X or Instagram: should be quicker than before on a good connection.
- [ ] Analyze a YouTube playlist and another site: they still work (through yt-dlp).
- [ ] Swipe a song's cover left and right, open menus and dialogs, switch tabs and pages: no square corners around the shadows.
- [ ] In the music player, drag the seek bar slowly, fast and slanted: the dot follows your finger and the song jumps there when you let go. A tap on the bar jumps too.
- [ ] Tap a video in Files or the Library: it opens straight in the video layout, without the music screen showing first.
- [ ] Everything in beta36's and earlier **Test this** below.

## 2.0.0-beta36 · 2026-12-04

Analyze and download start sooner (owner's request). Everything in beta35 and earlier is still to be tested.

**Changed**
- **yt-dlp keeps its cache** (N-84). The library PRISM uses to run yt-dlp turns its cache off unless told where to keep it, so every Analyze downloaded YouTube's player code again (a few megabytes) and worked out its signature puzzle from scratch. It's kept in PRISM's cache folder now: the first link after YouTube updates its player is as before, the next ones skip that work.
- **Downloads start from the analysis.** Tapping Download right after Analyze no longer reads the page a second time: yt-dlp starts from the details it just found (for up to 20 minutes). If those links have expired, or anything goes wrong before the download begins, it reads the page as before.
- **The engine is ready before you tap.** Opening the Download screen gets yt-dlp ready in the background (no network), so Analyze doesn't wait for it to start.
- **One analysis per link.** Tapping Analyze while the same link is already being read (or a shared link is being read for the queue) waits for that one instead of starting another.

**Why apps like Snaptube are faster:** they use their own code written for each site (not yt-dlp, which runs Python on the phone and supports over a thousand sites), keep it running, and often let their own servers do part of the work. PRISM sends nothing to any server of its own, so the speed-ups above are the ones possible on the phone.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta36 (246)`.
- [ ] Analyze a YouTube link, then another one: the second (and later ones) should be noticeably quicker than in beta35.
- [ ] Analyze, then Download right away: the download should start without the long "Connecting to source" wait.
- [ ] Analyze, wait more than 20 minutes, then Download: it still works (reads the page again).
- [ ] Everything in beta35's and earlier **Test this** below.

## 2.0.0-beta35 · 2026-12-04

Cloud videos play, songs start sooner, and the Analyze light stays inside its card (owner's report on beta34).

**Fixed**
- **Cloud videos opened the music player with "Couldn't reach your cloud"** (N-82). With two big videos in a folder, readying the next one pushed the kept copies over 1.5 GB, and PRISM dropped the copy of the video that was playing, cancelling its download. A song or video being played (and the next one) is never dropped now. If a stream still fails, the beta log says why.
- **Tapping Analyze lit up a square past the card's rounded corners** (N-83). The light is now clipped to the card's shape everywhere it's used (Download, Hub, Broadcast, sharing, buttons, switches, codes), and it glides: slower, easing in and out, softer edges, rising and fading instead of flashing.

**Changed**
- **Songs start sooner** (N-82):
  - The first piece of a song is asked for alone; the read-ahead starts only once it's here, so nothing competes with it.
  - The file's header and first megabyte come in one request instead of two.
  - PRISM reacts the moment Telegram reports progress instead of checking every few milliseconds.
  - The next song is readied only once the current one plays, so it no longer slows the start.
  - Opening a list with songs or videos opens the connection to Telegram's file servers ahead of time (a few kilobytes, at most every five minutes), so the first song tapped doesn't wait for it.
  - Still limited by the file format: a song can't start before its first megabyte has arrived (each megabyte is checked before it's played). A big WAV also needs its own bandwidth.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta35 (245)`.
- [ ] Cloud → a folder with videos → tap one: it plays as a video (not the music screen). Next to the other video; back.
- [ ] Tap a random song in a long list: compare how quickly it starts with beta34. Next is still instant.
- [ ] Media → Download → paste a link → Analyze: the light crosses the card inside its rounded corners, smoothly.
- [ ] If a cloud song or video fails, send the beta log (You → Beta log → Share log).
- [ ] Everything in beta34's, beta33's, beta32's and beta28's **Test this** below.

## 2.0.0-beta34 · 2026-12-04

The Cloud Explorer is the Files side's explorer, exploring the cloud (owner's request: "100% identical"). Everything in beta28, beta32 and beta33 is still to be tested.

**Changed**
- **One explorer for both sides** (N-81). The Cloud Explorer is now built from the very same pieces as the Files side's explorer (moved into one shared file, so the two can't drift apart):
  - The big title with what's here ("6 items · 421 MB") and a back button, and the folder's path under it.
  - The same **Name / Size / Date / Type** chips (tap again to reverse), **Select**, and the **New folder** button; folders stay on top whatever the order. A folder's size is how many things are in it, as on the Files side.
  - The same rows: preview or icon, name, "37 items · Dec 4, 2026" or "29 MB · Dec 4, 2026".
  - **Hold to select**, the top bar with how many and how big (folders with everything in them), Select all, and the action bar in the tab bar's place.
  - The same **More** menu, **Details**, rename, delete confirmation, and the same **folder picker** for Move (go up, open folders, make a new one).
  - The same slide when going into a folder and back, and pull to refresh.
- **The Cloud home** is laid out like the Files home: the cloud's card (Upload, Folder, Sync), the Safe, then **Kinds** (Photos & videos, Audio, Documents, Backups, each with how many and how big) and **Places** (Cloud Explorer and the backup folders).
- **Kinds** open the same explorer page; **Photos & videos** is the same photo grid as on the Files side, with the order chips.
- **The Safe** is the same explorer behind its lock: its title, Add files and its settings sit with the chips.
- **Search** results use the same rows, with where each file is as the second line and the number of matches.

**Only in the cloud**
- **Upload here** (the cloud-arrow button next to New folder).
- The action bar: **Save** (to the phone), **Move**, **Share** (downloads first, then the share sheet), **Delete**, **More** (Open in another app, Rename, Details, Invert selection). In the Safe: Save copy, Move, Delete, More.
- A small orange lock on files and folders that aren't encrypted, and a note at the top of such a folder. Details say whether a file is encrypted and when it was uploaded.
- The Files side's Copy, Star, ZIP and Move to the Safe aren't in the cloud (nothing to copy without uploading again).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta34 (244)`.
- [ ] Cloud home → Places → Cloud Explorer: it looks and feels like Files → Internal storage. Open a folder (slides in), go back (slides out), Back button and the ‹ button.
- [ ] Tap Name / Size / Date / Type, and again to reverse.
- [ ] Hold a file: select a few, check the count and size, Select all, More → Details, Rename, Invert selection; Move into another folder with the picker (make a new folder there too); Delete.
- [ ] Save and Share a couple of files.
- [ ] Upload here (cloud-arrow button) and New folder.
- [ ] Kinds → Photos & videos (grid), Audio (songs stream, queue), Documents, Backups.
- [ ] The Safe: same explorer; Add files and the settings gear next to the chips; Back leaves the Safe.
- [ ] Search: rows with where each file is; holding one opens its folder.
- [ ] Everything in beta33's, beta32's and beta28's **Test this** below.

## 2.0.0-beta33 · 2026-12-04

Cloud videos stream too (owner's request). Everything in beta28 and beta32 is still to be tested.

**Changed**
- **Cloud videos stream like songs** (N-80): no whole download before playing. A video starts after its first megabyte or so, seeking jumps straight there, and PRISM keeps 16 MB coming ahead (songs: 4 MB) for higher bitrates.
- **The list is the queue** for videos too: tapping one queues the other videos in that folder (or in Photos & videos), so Next and Previous work; the next video's start is fetched ahead.
- What stays in Telegram's local copy for replaying: the last six songs or videos, and at most 1.5 GB of them.
- A video found by search streams too. **Open in another app** still downloads it whole first.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta33 (243)`.
- [ ] Cloud → a folder with videos (or Photos & videos) → tap a video: it starts within a few seconds, without a download in the Backup tab.
- [ ] Drag the seek bar to the middle and near the end: it plays from there after a moment.
- [ ] Next / Previous between videos; a wide video turns sideways as before.
- [ ] A long, high-quality video: does it keep up without pausing on your connection?
- [ ] Everything in beta32's and beta28's **Test this** below.

## 2.0.0-beta32 · 2026-12-04

Songs play straight from the cloud, like a music app (owner's request). Everything in beta28 is still to be tested.

**Changed**
- **Cloud songs stream** (N-79). Tapping a song no longer downloads the whole file first. PRISM fetches only the part being played, 1 MB at a time, decrypts it in memory and keeps a few MB coming ahead, so a song starts after about one megabyte, even a big WAV. Seeking jumps straight to that spot.
- **The folder is the queue.** Tapping a song plays it with the other songs in the same list (the folder, or Audio on the Cloud home) as the queue: **Next** and **Previous** work, and so do the notification, the lock screen and headphone buttons.
- **The next song is ready before you need it.** While one song plays, the start of the next one is fetched, so Next starts at once; the player also reads ahead into the next song once the current one is loaded.
- **Covers** come from the song's own tags, as they're read.
- The last six songs stay in Telegram's local copy for replaying; older ones are dropped. Songs from the Safe stream the same way and are never written to storage decrypted (before, they were saved decrypted until the Safe locked).
- **Open in another app** (in the player's ⋮) still works for a streamed song: it's downloaded whole first.
- A song that can't be fetched says "Couldn't reach your cloud for this song" instead of "damaged".

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta32 (242)`.
- [ ] Cloud → a folder with several songs → tap one: it starts within a second or two, without a download in the Backup tab.
- [ ] Press **Next** a few times, quickly too: each song starts promptly. Previous works.
- [ ] A big WAV: starts after a moment; drag the seek bar to the middle and near the end: it plays from there.
- [ ] Lock the phone: the notification's next/previous work; the cover shows if the song has one.
- [ ] Airplane mode during a song: it plays what's already fetched, then says it couldn't reach the cloud; turn the network back on and press play.
- [ ] A song in the Safe plays the same way.
- [ ] Everything in beta28's **Test this** below.

## 2.0.0-beta31 · 2026-12-04

The Safe keeps its PIN (owner's report). Everything in beta28 is still to be tested.

**Fixed**
- **The Safe switched back to asking for a password, and the PIN had to be set again in Safe settings** (N-78). This phone kept one "PIN or password" note for the Safe, and it was lost in two ways. (1) After signing in again (or a session ended from Telegram, or cleared data), PRISM reads the whole cloud log again. An old "Safe deleted" entry (from deleting an earlier Safe) then wiped this phone's Safe settings, including that note, although you'd set up the Safe again since; the Safe itself was found again, but the note wasn't. (2) With no note, PRISM always guessed "password". Now:
  - PRISM remembers PIN or password **for each Safe key separately**, and keeps it through sign-out, sessions ended elsewhere and re-reading the log.
  - **Opening the Safe teaches it**: a 6-digit code that works is a PIN (passwords are 8 characters or more). So if PRISM ever doesn't know, it shows the keyboard (which takes a PIN too), and once you open it, the number pad is back. No trip to Safe settings.
  - Your current setting carries over from the old note.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta31 (241)`.
- [ ] With a PIN Safe: update to this build and lock the Safe: it asks for the **PIN** on the number pad.
- [ ] If it shows the keyboard (it didn't know), type your PIN there once: next time it's the number pad again.
- [ ] Sign out of Telegram in PRISM and back in (or end the session from Telegram), unlock the cloud, open the Safe: still the PIN pad.
- [ ] Everything in beta28's **Test this** below.

## 2.0.0-beta30 · 2026-12-04

The password hint, plainer (owner's note). Everything in beta28 is still to be tested.

**Changed**
- **Two-step verification:** the hint line has no key icon and no green panel any more; just **Hint:** and the hint in green.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta30 (240)`.
- [ ] Sign in to an account with a Telegram password that has a hint: "Hint:" and the hint in green on their own line, no icon or panel.
- [ ] Everything in beta28's **Test this** below.

## 2.0.0-beta29 · 2026-12-04

The Telegram password step shows your hint where you'll see it (owner's note). Everything in beta28 is still to be tested.

**Changed**
- **Two-step verification:** the hint is no longer tacked onto the end of the sentence. It has its own line under it, in green with a key: **Hint: …**

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta29 (239)`.
- [ ] Sign in to an account with a Telegram password that has a hint: the hint shows on its own green line under "This account has a Telegram password…". Without a hint, the line doesn't show.
- [ ] Everything in beta28's **Test this** below.

## 2.0.0-beta28 · 2026-12-04

PRISM notices a Telegram session that was ended elsewhere, shows problems on the account photo, and phone sign-in works after the QR code (owner's notes after beta27). Not checked on a phone yet.

**Fixed**
- **After "Sign in with QR code", the phone number didn't work any more, even after closing PRISM** (N-75). Telegram keeps a pending QR sign-in (in its files on the phone) and refuses a phone number while it waits; its new QR links also pulled the screen back to the QR step. Now "Use my phone number instead" drops the pending QR sign-in and starts a fresh one; a number typed meanwhile is sent as soon as Telegram is ready. Phones already stuck are fixed by the same button, no clearing data.
- **A session ended from the Telegram app went unnoticed, and PRISM offered "Try again"** (N-76). Opening the cloud held up the sign-in messages, so Telegram's "signed out" arrived late and a "couldn't reach your cloud" error showed instead. Opening the cloud now runs on its own, and an ended session gets its own step: **Signed out of Telegram** with a **Log in** button and a 15-second ring; when it runs out, the sign-in opens by itself. As with Sign out, the cloud's and the Safe's keys are forgotten on this phone (you'll type your passphrase again).

**Added**
- **A red mark on the account photo** when something's wrong, with the reason in a word or two where the username goes: **Signed out**, **Offline**, **No connection** (Telegram not reached for 20 s), **Cloud error** (N-77). The round account button on the other sides shows the mark too, and You explains it (with **Log in again** after a sign-out).
- **A quiet check while the opening plays** (N-77): PRISM starts the cloud in the background when it's connected (so an ended session shows straight away, not only on the Cloud side), and looks at the phone: online or not and the kind of network, free storage, battery and data saver. It goes into the beta log; low storage is flagged. PRISM also tells Telegram's library when the network comes and goes, so it reconnects at once.

**Privacy**
- Policy **2026-12-04.5**: PRISM reconnects to Telegram when it opens (once connected), what happens to keys and the account name after a session is ended elsewhere, and the phone's state in the beta log. PRISM asks you to agree again.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta28 (238)`. Agree to the updated privacy policy.
- [ ] Cloud → sign in → **Sign in with QR code** → **Use my phone number instead** → type your number → Next: the code step comes (not the QR step). Also try it after closing PRISM on the QR step.
- [ ] While signed in, end PRISM's session in Telegram → Settings → Devices. Open PRISM: the account photo gets a red mark and says **Signed out**; the Cloud side shows **Signed out of Telegram** with **Log in** and a ring counting 15 s; wait it out: the phone-number step opens by itself. Do it again and tap **Log in** before it runs out.
- [ ] Turn on airplane mode with PRISM open and signed in: **Offline** with a red mark; turn it off: the mark goes away and the cloud reconnects.
- [ ] On the Media side the round account button shows the mark; tap it: You says what's wrong.
- [ ] You → Beta log → Copy: a `system` line with the network, storage and savers (no names or numbers).

## 2.0.0-beta27 · 2026-12-04

The player's black picture fixed, actions that show where they went, and the Cloud Explorer (owner's notes after beta26). Not checked on a phone yet.

**Fixed**
- **The video player sometimes showed only black (with sound) until the file was opened again** (N-72). The full player and the mini player each had their own connection to PRISM's player; when the mini player's picture went away, its connection switched the video output off for both. They now share one connection, so a screen only ever removes its own picture.

**Added**
- **Every action shows that it worked** (N-73):
  - Buttons ripple a ring outwards and pop their icon when tapped (all round buttons, the player's buttons, the picture viewer's, the selection bars', bordered buttons).
  - **An icon flies from your finger to where the result went** and that place bounces with a crisp tick: uploads and saves on the Cloud side fly to the **Backup** tab; To cloud and Move to the Safe on the Files side fly into the **logo**.
  - Messages at the bottom pop a **tick** when something worked, or shake a **cross** when it didn't.
  - Rows and tiles **slide away** when deleted or moved, and slide into place.
- **Cloud Explorer** (N-74): the Cloud home's loose folders are replaced by **Places**, like the Files side: **Cloud Explorer** (all your folders and files) and the folders PRISM keeps things in (Folder backups, App backups, From phone). The explorer is a proper file explorer: the folder's name as the title with what's in it, the path (Cloud Explorer › Folder backups › Camera, each part tappable), Date / Name / Size order, Upload here and New folder, back goes up a level.

**Changed**
- **"Hold to switch"** (shorter, fits).
- **Transfers show only in the Backup tab**, not in the folder you uploaded to.
- **The Phone / Cloud switch is gone from the Cloud side**: the Files side handles the phone (its To cloud sends files up).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta27 (237)`.
- [ ] Play a video, shrink it to the mini player, then open another video (or the same one): the picture shows, not black.
- [ ] Cloud → Upload: a small cloud icon flies to the Backup tab, which bounces; the folder itself shows no transfers.
- [ ] Hold cloud files → Save: the download icon flies to Backup. Files side → hold files → To cloud: it flies into the logo.
- [ ] Tap round buttons and the player's buttons: a ring ripples out. A message pops a tick (or shakes a cross on an error).
- [ ] Delete a few files: their rows slide away.
- [ ] Cloud home → Places → Cloud Explorer: folders and files with the path above; open Folder backups → Camera; tap a part of the path; change the order; back goes up.

## 2.0.0-beta26 · 2026-12-04

PRISM's own picture viewer, the grid picking the right photo, and a few settings tidied (owner's notes after beta25). Not checked on a phone yet.

**Fixed**
- **The photo grid picked the photo below the one you touched** (N-71). The grid counted tile positions from below the page's top padding while the finger was counted from its top edge, about one row apart. A test now taps real tiles and checks the right ones get picked.

**Added**
- **PRISM's own picture viewer, like Google Photos** (N-70). Pictures in the Files side (Images, folders, search) and in the cloud (Photos & videos, folders, the Safe) open inside PRISM, black and full screen:
  - The picture **grows out of its tile** (same crop, corners easing out) and **goes back into it** when you close. It waits a moment for a big photo to load, so it never pops in late.
  - **Swipe sideways** for the next or previous picture; **pinch** or **double-tap** to zoom (double-tap zooms on that spot), drag to look around while zoomed; **swipe down** to close.
  - **Tap** to show or hide the bars: back, the date and name at the top; **Share**, **Open in…** (another app of your choice), and **Delete** (phone) or **Save** (cloud) at the bottom. In the Safe: Delete only, nothing leaves PRISM.
- **Videos and songs from the Files side play in PRISM's player** (no "choose an app" any more), with the others in that list queued. The player's **⋮** has **Open in another app** (not for Safe files).

**Changed**
- **Spectrum light switch removed**; the faint coloured glow on the dark theme stays on.
- **Smoothness removed from You**: its frame-time numbers now go into the beta log's shared file.
- **Pull to refresh is a little lighter** (about a fifth less pull). The bottom stays as it was.
- **No "@" before your username** anywhere.
- **You → "Account and cloud settings"** shows only on the Media, Hub and Files sides (the Cloud side has its own Settings tab).

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta26 (236)`.
- [ ] Files → Images (or Cloud → Photos & videos): hold a photo: the one under your finger gets the tick. Drag: the right range.
- [ ] Tap a photo: it grows out of its tile; swipe sideways, pinch, double-tap; swipe down: it shrinks back into its tile.
- [ ] In the viewer: Share, Open in… (pick another app), Delete (phone) / Save (cloud).
- [ ] Tap a video in Files: PRISM's player opens; ⋮ → Open in another app.
- [ ] You: no Spectrum light, no Smoothness; on the Cloud side no "Account and cloud settings".
- [ ] Pull to refresh needs a little less pull.

## 2.0.0-beta25 · 2026-12-04

The owner's list after beta24: folders on the Cloud home, no ⋯ anywhere, small menus, a Google Photos-style grid with tick selection, opening animations, dates first, folder backup instead of camera roll, borders on buttons, and a day/night switch in the top bar. Not checked on a phone yet.

**Changed**
- **Cloud home shows your folders** (N-66): under Browse by kind, the list is now **Folders** only; loose files are under the kinds. Inside a folder you see everything as before.
- **No ⋯ on rows anywhere.** Hold a file or folder to select it (Files side and Cloud side); the bar at the bottom has the actions, and **More** opens a **small menu just above it** instead of a sheet that covered the screen.
  - Cloud bar: **Save** (Save copy in the Safe), **Move** (several at once), **Delete**, **More** (Open in another app, Rename, Invert selection).
  - Files bar: To cloud, Move, Copy, Delete, More (Share, Star, Compress to ZIP, Rename, Details, Move to the Safe, Invert).
- **Photos and videos as a grid, like Google Photos' comfortable view** (N-67): the Files side's **Images** and **Videos** and the Cloud's **Photos & videos**. Rounded tiles in day groups (Today, Yesterday, "Thu, Dec 4"), videos marked with ▶ (and their length in the cloud).
  - **Hold to select works like Google Photos**: every tile shows a circle; picked tiles shrink a little in a soft frame with a tick. Keep holding and **drag across tiles** to pick a whole range; near the top or bottom it scrolls by itself. The circle by a day picks that whole day.
- **Opening a picture or file** in the phone's own viewer now **grows out of its tile** (or thumbnail), and when you come back, the tile settles back in with a little bounce.
- **Newest first everywhere** by default: phone folders and kinds (your choice of sort still sticks once you change it), and the cloud's folders (folders first, each newest first).
- **Folder backup replaces the camera-roll backup** (N-68), like Google Photos' device folders: Cloud → Settings → **Folder backup**. Suggested folders this phone has (Camera, Screenshots, Download, Pictures, WhatsApp Images…) each with a switch, plus **Add another folder**. Each is kept in your cloud as it is, subfolders included, under Folder backups, encrypted; new files go up by themselves. A camera-roll backup that was on became a backup of the Camera folder; what's already in "Camera roll" stays.
- **Buttons with borders** on the light theme too (Lock now, Delete the Safe…), and **Switch to a password** has a border in both themes.
- **Day / night switch in the top bar** (N-69): a round button at the top right with the current choice (sun, moon, or half-circle for "follow the phone"). Tap it and it opens into all three; it folds back on its own. Removed from You → Appearance.
- Privacy policy 2026-12-04.4: the camera-roll section is now folder backup. You're asked to agree once.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta25 (235)`; agree to the updated privacy policy.
- [ ] Cloud home: under Browse by kind, only folders. Open one: its files are there.
- [ ] No ⋯ on any file row. Hold a cloud file: the bar shows Save, Move, Delete, More; More opens a small menu above it.
- [ ] Files → Images (or Videos) and Cloud → Photos & videos: a grid by day. Hold a photo and drag across others: they get ticks; tap the circle by a day.
- [ ] Tap a photo: it grows out of its tile into the phone's viewer; come back: the tile settles back.
- [ ] Files lists are newest first.
- [ ] Cloud → Settings → Folder backup: switch on Camera (allow all files access if asked); new photos go up by themselves into Folder backups / Camera.
- [ ] Safe settings in light mode: Switch to a password, Lock now and Delete the Safe have borders.
- [ ] The top-right switch: tap → sun, moon, half-circle; pick one; it folds back.

## 2.0.0-beta24 · 2026-12-04

Hold-only sides, a precise sides menu, and a longer, quicker refresh beat (owner's beta23 notes). Not checked on a phone yet.

**Changed**
- **Tapping the logo no longer turns sides** (N-65, owner's decision). It wiggles twice with a double tick, as if asking to be held, and its label reads **Hold to switch sides** for a moment. Holding works as before: the live sides menu opens, slide onto a side and let go.
- **The sides menu picks only what's under the finger** (N-65). A side is chosen only when the finger is on its piece (give or take a few millimetres; a little more for the piece already lifted, so it doesn't flicker at its edge). The gaps between pieces and the space around them pick nothing, so a stray touch no longer jumps to a side.
- **Pull to refresh** turns at least three times now, each beat quicker (0.8 s instead of 1.15 s), then finishes the beat under way.
- **First-launch guide**: the tour's first slide and the one-time hint now say to hold the logo and slide to a side. The hint shows once more for everyone, since the gesture changed.

**Fixed**
- Tapping the logo always went to **Hub**: the logo's touch handling kept the side it saw first (Media), so "next" was always Hub. Tap no longer turns sides at all.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta24 (234)`; the hold hint appears once.
- [ ] Tap the logo: a wiggle, two light ticks, and "Hold to switch sides"; the side doesn't change.
- [ ] Hold the logo, slide into the gap between two pieces and let go: nothing is picked (the menu stays open). Slide onto a piece: it lifts; let go: PRISM turns to it.
- [ ] Pull to refresh: three quick beats, then it settles.

## 2.0.0-beta23 · 2026-12-04

The sides menu becomes a live, touchable logo (the owner's screen recording of beta22: a straight, even zoom, the logo left behind in the top bar, nothing to interact with). Not checked on a phone yet.

**Changed**
- **Holding the logo** (N-64): the top bar's logo hands itself over (it hides, so there's only ever one). The glyph swings out on a curve with a twirl and unfolds piece by piece; each piece twists into place and overshoots a little before it settles; icons pop in and names slide out.
- **Slide to choose**: keep the finger down after holding and slide onto a side. The piece under the finger lifts out and grows, the others dim and make way, each new piece ticks, and letting go picks it. On the open logo, touch and slide the same way, or just tap a piece or its name.
- **Alive while open**: the pieces drift gently, and the whole logo leans towards the finger.
- **Zoom back in real time**: drag anywhere off the logo and it shrinks back towards the top bar under the finger. Let go early and it springs open again; drag far enough and it folds home with a tick as it lands. A tap outside or Back folds it home too.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta23 (233)`.
- [ ] Hold the logo: it swings out with a twirl and unfolds; the logo isn't left behind in the top bar.
- [ ] Without lifting, slide onto Hub: it lifts with a tick; let go: PRISM turns to Hub.
- [ ] Open it again and drag down from an empty spot: the logo shrinks back towards the top bar as you drag; let go early (it springs open), then drag further (it closes).
- [ ] Tap a piece, or tap outside, or press Back.

## 2.0.0-beta22 · 2026-12-04

The owner's beta21 notes: a classier fingerprint, a logo without its tile, livelier motion with vibration in time, and hold to select files. Not checked on a phone yet.

**Changed**
- **Fingerprint** drawn like the in-display fingerprint on Pixel phones: thin concentric ridges. On the Safe's pad it sits left of 0 with no button around it, like a lock screen. The same icon is used everywhere (app lock, Safe settings).
- **The logo has no tile any more** (N-61): just the glyph, black on light pages and white on dark ones. The side you're on is its **grey** piece; the other three are full black or white.
- **Holding the logo** now grows the glyph straight out of the top bar (nothing to fade, so it's seamless), and each side's **icon sits inside its piece**, with its name beside it.
- **Livelier motion with vibration in time** (N-62), light and never a rattle (two buzzes are always at least 32 ms apart):
  - Turning sides: a tick on tap and a crisp one as the grey piece lands. The sides menu ticks as its pieces lock open, as the mark passes each piece, and as the logo settles back.
  - Pull to refresh: a tick when it's ready to let go, and one when the refresh is done and the pieces have gathered.
  - A wrong PIN shakes with a refusal buzz; the Safe opening answers with a confirm.
  - Swipes (shrink the player, next/previous song or video, the mini player) buzz at the point where letting go would act, and again if you go back over it. The new song's cover ticks as it lands.
  - The tab bar's chosen icon dips and springs back; the mini player rises out of the tab bar.
  - **You → Vibration** turns all of PRISM's vibration off. Android's own touch-feedback setting still applies too.

**Added**
- **Hold to select** in the Files side (N-63): hold a file or folder (or tap **Select**), then tap others. A picked row sinks a touch and its check pops in.
  - **Top bar:** ✕, "3 selected" with the total size (folders included), **Select all** / **Select none**.
  - **Bottom bar**, in place of the tabs: **To cloud** (Upload in Cloud → Phone), **Move**, **Copy**, **Delete**, **More**.
  - **More:** Share, Star / Remove star, Compress to ZIP, Rename (one item), Details, Move to the Safe (the Safe must be open; originals leave the phone once they're in), Invert selection.
  - **Move and Copy** open a folder picker: open folders, go up, make a new folder, then **Move here** / **Copy here**. A name that's taken gets " (2)". A folder can't go inside itself. Moving on the same storage is instant.
  - Back or ✕ stops selecting.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta22 (232)`.
- [ ] The locked Safe (PIN): the new fingerprint sits left of 0; tapping it asks for your fingerprint.
- [ ] The top bar's logo: no tile; black in light mode, white in dark; the current side's piece is grey. Tap it: a tick, then a crisp tick as the grey piece lands.
- [ ] Hold the logo: it grows out of the top bar without a jump; icons are inside the pieces; picking a side ticks as the mark moves.
- [ ] Pull to refresh: a tick when ready, another when done. Type a wrong PIN: shake and buzz.
- [ ] Swipe a song's cover: a buzz where letting go changes the song. Swipe the player down: a buzz where letting go shrinks it.
- [ ] You → Vibration off: no vibration anywhere in PRISM (the keypad included).
- [ ] Files → Browse a folder → hold a file: selection starts; top bar and bottom bar change; tap more files and a folder; the size adds up.
- [ ] Move and Copy to another folder (try making a new folder in the picker); Delete; More → Compress to ZIP, Rename, Details, Invert, Share, Star.
- [ ] More → Move to the Safe with the Safe open: files go to the Safe and leave the phone. With it locked: a message says to open it first.

## 2.0.0-beta21 · 2026-12-04

The owner's beta20 notes: the Safe's pages fit without scrolling, its settings moved into the Safe, the logo became the side switcher's motion, the app lock got a timer, sign-in got a country list, and the players got a mini player. Not checked on a phone yet.

**Safe**
- **No scrolling to reach the pad or keyboard** (N-57). The setup page's three explanations moved behind an **(i)** next to the title; the PIN pad's keys size themselves to the screen; Show/Hide sits inside the password box; the extra button under PRISM's keyboard is gone (its own key finishes). The locked page is one heading, the pad or keyboard, and two small buttons: **Recovery key** and **Forgot it?** (which explains, then offers Delete the Safe).
- **Safe settings are behind a gear** in the open Safe, next to Add files and New folder. They're no longer in the Cloud side's Settings.
- **"Safe" isn't written twice** any more: the "Safe" chip under the title is gone at the Safe's top (it still shows inside folders, as the way back).
- **Fingerprint only** (N-58): the Safe opens with a fingerprint (or a strong face unlock) or its own PIN or password, never the phone's screen lock. The fingerprint button sits on the pad, left of 0, like a lock screen, and is asked for once when the page opens. Phones without a fingerprint ask for the PIN or password.
- **Unlock with fingerprint is one switch** that matches what happens: on, the phone keeps the Safe's key and opens it with a fingerprint; off, the PIN or password every time. **Ask for both** stays.

**Sides and the logo** (N-59)
- **The logo's four pieces are the four sides**: Media (top), Hub (right), Cloud (bottom), Files (left). The side you're on is the lit piece. Tapping the logo sends the light round to the next piece, clockwise, while the pieces burst out a little and settle back with a twist.
- **Holding the logo zooms it** out of the top bar into the middle of the screen; its pieces part, each named with its icon. Tap a piece (or its name): the light travels to it, then the logo zooms back into the top bar as the pages turn. Tap outside to close.
- **Pull to refresh**: while it refreshes, the mark turns once per beat, its pieces flying apart as it speeds up and gathering as it slows upright again, one shortly after another. It finishes the beat before stopping.
- **Top bar names no longer overlap** when a page stops half scrolled: the page's name takes over only once its title has scrolled well away, and gives back only once it's well in view, with a short fade between (less sensitive than before). The top bar's background is solid behind the logo, so the page never shows through it.

**App lock**
- **Lock after**: when you leave PRISM, or after 1, 2, 5 or 10 minutes away (You → App lock). Starting PRISM afresh always asks.
- **The opening animation plays after you unlock**, instead of running unseen behind the lock.

**Telegram sign-in**
- **Country list with flags**: tap the flag and code next to the number to search every country by name or code. Your SIM's country is picked to start with. A full number pasted with its + code picks its country by itself; a leading 0 is dropped.
- **"Send it another way"** is gone from the code step.

**Players and Library** (N-60)
- **Video plays in its own shape**: wide videos open sideways and full screen, upright ones fill the screen upright. Going full screen (or back), the picture turns and grows into its new place instead of jumping.
- **The video's options moved into ⋮** (audio & subtitles, pop out, speed, sleep, order, Close player); nothing sits under the video any more.
- **The song screen has no list below it.** Swipe the cover left for the next song, right for the previous one. Videos change the same way with a sideways swipe.
- **Mini player**: swipe the player down (or press Back, or tap ⌄) and it shrinks into a mini player above the tab bar, still playing, with the video itself or the song's cover, play/pause and ✕ (stop). Tap it or swipe it up to open the player again; swipe it sideways for the next or previous item. Files from the Safe never go to the mini player: shrinking closes them.
- Sideways in full screen, swiping up or down still sets brightness (left) and volume (right). Upright, swiping down shrinks the player instead.
- **Library shows only videos and audio** (Videos | Audio). Other files are in the Files side.

**Changed**
- Privacy policy 2026-12-04.3: the sign-in screen reads your SIM's country to preselect it (it stays on the phone); the Safe opens with a fingerprint only; the app lock's delay. You're asked to agree once.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta21 (231)`; agree to the updated privacy policy.
- [ ] Set up a Safe with a PIN and with a password: the pad or keyboard is fully visible without scrolling; **(i)** explains the Safe.
- [ ] Locked Safe: your fingerprint is asked for straight away; the fingerprint key left of 0 asks again; the phone's screen lock is never offered. **Forgot it?** explains and offers Delete.
- [ ] Open Safe: the gear next to New folder opens Safe settings; Cloud → Settings has no Safe section; "Safe" appears once at the top.
- [ ] Tap the logo several times: the lit piece moves round with each side. Hold it: the logo zooms open; pick a side; it zooms back.
- [ ] Pull to refresh on Cloud or Library: the pieces part and gather as the mark turns.
- [ ] Scroll a page slowly and stop half way: the top bar shows one name, never both.
- [ ] App lock → Lock after **1 min**: leave PRISM for 30 s and come back (no lock), then for over a minute (lock). Start PRISM afresh: it locks, and the opening plays after you unlock.
- [ ] Telegram sign-in (sign out first, or on another phone): your country is preselected; the flag opens the list; search works; the code step has no "Send it another way".
- [ ] Play a wide video: it opens sideways. Tap full screen off and on: the picture turns into place. An upright video fills the screen upright.
- [ ] Swipe a video or a song down: the mini player appears above the tab bar and keeps playing; tap it to open the player; ✕ stops.
- [ ] On the song screen, swipe the cover left and right for the next and previous song.
- [ ] Library shows only Videos and Audio.

## 2.0.0-beta20 · 2026-12-04

The Safe gets its own number pad and keyboard, so no keyboard app sees its PIN, password or recovery key. Not checked on a phone yet.

**Added**
- **Round number pad** for the Safe's 6-digit PIN, built into PRISM (like a phone's lock screen): 1–9 with letters, 0 and delete (hold to keep deleting). It replaces the phone's number keyboard for the PIN (N-56).
- **PRISM's own keyboard** for the Safe's password and recovery key, laid out like Gboard: letters with shift (tap once for a capital, twice for caps lock), ?123 for digits and symbols, =\< for more, space, delete and Unlock / Next / Set up. It works in light and dark. Show / Hide reveals what you typed.
- **The phone's keyboard is still there:** tap **Phone keyboard**. If your keyboard comes from another company (not the phone maker and not Gboard; SwiftKey or a downloaded keyboard, for example), PRISM warns that keyboard apps can see everything you type and offers **Use PRISM's secure keyboard**. Your choice is remembered.
- You can still switch the Safe between a PIN and a password in Safe settings.

**Changed**
- Privacy policy 2026-12-04.2: mentions PRISM's own keypad and keyboard and the keyboard check (it stays on the phone). You're asked to agree once.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta20 (230)`; agree to the updated privacy policy.
- [ ] Set up or open the Safe with a PIN: the round pad appears instead of the phone's keyboard; hold delete to clear.
- [ ] Switch the Safe to a password (Safe settings), lock it, open it: PRISM's keyboard appears; shift, caps lock (double tap) and ?123 work; Show reveals the text.
- [ ] Tap **Phone keyboard** with a non-Google keyboard set (SwiftKey, for example): the warning appears; **Use PRISM's secure keyboard** switches back.
- [ ] The recovery key screen uses PRISM's keyboard too (capitals and digits).

## 2.0.0-beta19 · 2026-12-04

Delete the Safe, even when its PIN or password and recovery key are lost. Not checked on a phone yet.

**Added**
- **Delete the Safe** (N-55): on the locked Safe ("Lost the PIN or password and the recovery key?") and in Safe settings. A warning says plainly that every file in the Safe is deleted from your Telegram for good; you type **DELETE**, then confirm with your fingerprint, face or screen lock (if the phone has one). Afterwards you can set up a new Safe.
  - It works while the Safe is locked: PRISM finds the Safe's messages without its key. The Safe's keys, entries and files are deleted; anything your main cloud's list mentions is never touched. Files without a label are only deleted if no main-cloud entry points to them and they're over ten minutes old, so an upload under way on another phone is left alone.
  - Your other phones forget the old Safe the next time they read the cloud.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta19 (229)`.
- [ ] Locked Safe → **Delete the Safe**: the button stays off until you type DELETE; your screen lock is asked; the Safe is gone and **Set up the Safe** appears.
- [ ] Set up a new Safe with a new PIN: it works; your main cloud files are all still there and download.
- [ ] On a second phone (if you have one): after the next start, the old Safe is gone there too.

## 2.0.0-beta18 · 2026-12-04

The same file is never uploaded twice, whatever its name or folder. Not checked on a phone yet.

**Added**
- **Duplicate check by content** (N-54). Before uploading, PRISM looks for a file of exactly the same size anywhere in your cloud (or, for the Safe, in the Safe). Only then does it read the file once to compare its SHA-256 fingerprint with the one stored for that file. If they match, the upload is skipped and Transfers says where the copy is: "Same file already in Cloud / Photos (IMG_0001.jpg), skipped". Files with a size nothing else has aren't read twice, so backups stay fast.
- Works for uploads you pick, folder backup and camera backup. A backup remembers what it skipped, so it doesn't check it again.
- With **Move to cloud**, a skipped file stays on the phone (counted as kept), to be safe.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta18 (228)`.
- [ ] Upload a file you already uploaded, under another name or into another folder: Transfers says "Same file already in …, skipped".
- [ ] Back up a folder where some files are already in the cloud: those are skipped; new ones upload.
- [ ] A different file of the same size still uploads.

## 2.0.0-beta17 · 2026-12-04

Files uploaded since beta14 download again. Nothing was lost. Not checked on a phone yet.

**Fixed**
- **"Part of this file is no longer in your PRISM Cloud channel"** for files uploaded since beta14 (and "Telegram says: Not found" for AdAway). The data was never missing: beta16's message was wrong. Since beta14 a file's entry rides in the caption of its own message. While that message was still sending, Telegram's library already showed it under a temporary number, PRISM read the entry right then, and kept that temporary number as the file's location. When the message got its real number a moment later, PRISM ignored it, because it already had the file. Older files had their entries in separate messages sent afterwards, so they were fine (N-53).
  - PRISM now reads only messages that have been sent.
  - A file list saved with a temporary number is read again from Telegram the first time the cloud (or the Safe) opens, so your existing files repair themselves.
  - A download whose numbers look temporary reads the list again first, then downloads from the right place.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta17 (227)`.
- [ ] Open Cloud: the files you uploaded on beta14–16 (02-Door-Logo.jpg, the DumpC2J zip, AdAway) download and open.
- [ ] Upload a new file, then download it right away: it works.
- [ ] Previews of new uploads appear (they come in packs of ten, or after the upload batch ends).
- [ ] If something fails: **You → Beta log → Share log**.

## 2.0.0-beta16 · 2026-12-04

Downloads from your cloud keep going when you leave the screen, and a file whose data is gone says so plainly. Not checked on a phone yet.

**Fixed**
- **Downloads failed with "rememberCoroutineScope left the composition"** when you left the screen that started them (for example to watch progress on Backup). Downloads and **Save** now run in the background like uploads; only **Stop all** stops them. Tapping a file that's already downloading waits for the same download (N-52).
- **"Telegram says: Not found"** when downloading a file whose data is no longer in your PRISM Cloud channel. PRISM now double-checks with Telegram before calling it missing, then says: "Part of this file is no longer in your PRISM Cloud channel … You can delete it from the list." (The beta log showed this for AdAway: its entry is there, its data isn't.)
- **How such files came about:** an upload stopped at the wrong moment could leave its entry behind after its data was removed. PRISM now always takes the entry back too, so another phone never lists a file it can't download.
- Previews load three at a time, so a folder full of them no longer makes Telegram slow PRISM down.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta16 (226)`.
- [ ] Tap a large file in Cloud to download it, then switch to the **Backup** tab: the download continues there and finishes.
- [ ] **Save** a file, then leave the screen: it still lands in Downloads / PRISM / Cloud.
- [ ] Tap **AdAway**: it explains that its data is missing; delete it from the list.
- [ ] Open a folder with many photos: the previews appear without a "Telegram asked PRISM to wait" countdown.
- [ ] If something fails: **You → Beta log → Share log**.

## 2.0.0-beta15 · 2026-12-04

Fixes "couldn't read your cloud's key" at its root, and adds a beta log for troubleshooting. Not checked on a phone yet.

**Added**
- **Beta log** (You → Beta log, test builds only). PRISM keeps a detailed log on the phone: which steps it goes through, Telegram's connection, transfers, every failed Telegram request with Telegram's answer, and every error. **Share log** sends it as one file, together with Android's log of PRISM and Telegram's library warnings; **Copy** copies its newest part; **Clear** deletes it; the switch turns it off. It never holds codes, passwords, passphrases, PINs, keys, phone numbers or message text (N-51).

**Fixed**
- **"Couldn't read your cloud's key"** at start, which "Try again" then fixed. Right after it starts, Telegram's library is still connecting and, keeping no messages on the phone, knows nothing about your channel yet, so PRISM's first questions got errors or empty answers. Now PRISM (N-50):
  - waits until Telegram is connected and caught up ("Connecting to Telegram", up to 20 s; offline it goes on and opens with the key it saved);
  - loads your channel from what Telegram keeps on the phone, so it's found before the chat list has loaded;
  - keeps the channel open, so Telegram keeps it current (this is also what brings uploads from your other phones in live);
  - no longer decides a channel is empty because its messages haven't loaded yet (that could offer "set up a passphrase" for an existing cloud);
  - never creates a second PRISM Cloud channel because the first couldn't be reached; it says so and offers Try again.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta15 (225)`; you're asked to agree to the updated privacy policy (it describes the beta log).
- [ ] Close PRISM from recent apps and open it 10 times, sometimes right after turning Wi-Fi on: Cloud opens every time (a few seconds of "Connecting to Telegram" is fine).
- [ ] Upload a file on another phone: it appears on this one within a few seconds, without pulling to refresh.
- [ ] **You → Beta log**: the size grows as you use PRISM; **Share log** opens the share sheet with one text file; **Clear** empties it.
- [ ] If anything goes wrong: **You → Beta log → Share log** and send me the file.

## 2.0.0-beta14 · 2026-12-04

Backups send about a third as many messages to Telegram, so they finish faster and hit Telegram's "wait" far less. Not checked on a phone yet.

**Changed**
- **One message per file** (N-49). PRISM's encrypted note about each upload (name, folder, key) now rides in the caption of the file's own message instead of being a message of its own. Very long names that don't fit in a caption still get their own message.
- **Previews go out ten at a time.** A photo's or video's encrypted preview waits for the next nine and they go out together as one pack. In a backup they're sent with every tenth file, when the run ends, or after 45 quiet seconds. Until then a new file shows its icon instead of its preview.
- **The gap between messages adjusts itself.** It starts at 1.5 s (was a fixed 2.5 s). If Telegram asks PRISM to wait, the gap doubles (up to 10 s) for the rest of the session, and shrinks again after a long calm run. Big files were never slowed by it.
- In numbers: a photo used to cost 3 messages, so at least 7.5 s each; now about 1.1 messages, so about 1.7 s. For 500 photos that's about 14 minutes of gaps instead of at least 62, plus the upload time itself.
- Files uploaded by beta14 can only be read by beta14 or later. **Update every phone that uses the same cloud.** Files you already have open as before.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta14 (224)`.
- [ ] Back up or upload a few hundred photos: they finish noticeably faster than before, and a "Telegram asked PRISM to wait" countdown appears rarely or never.
- [ ] Previews: right after a batch finishes, every photo has its preview (a new photo may show its icon for a few seconds first).
- [ ] Open the cloud on a second phone with beta14: the same files, previews and contents.
- [ ] Delete one photo from a batch: the others keep their previews.
- [ ] Upload a large video (over 1 GB): it uploads and plays as before.

## 2.0.0-beta13 · 2026-12-03

Fixes "Cloud is unavailable · PRISM couldn't read your cloud's key" on every other start.

**Fixed**
- **"Couldn't read your cloud's key from Telegram"** after some restarts, then fine after the next one. On each start PRISM looks up its key message in your PRISM Cloud channel. Telegram's library starts with no messages stored on the phone (on purpose, for privacy), and right after starting it sometimes answered with nothing or only part of the channel. Both lookups then quietly gave up. Now:
  - when this phone already holds the key for this same channel, PRISM opens your cloud with it even if Telegram doesn't hand over the key message, and reads it again in the background;
  - PRISM remembers which message holds the key and asks for exactly that one next time;
  - a short "too many requests" pause from Telegram is waited out instead of failing;
  - reading the whole channel no longer stops before the start when Telegram is still loading;
  - if it still fails, the real reason goes to **You → Last error report**.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta13 (223)`.
- [ ] Open Cloud, close PRISM from recent apps, open it again: do this 5–6 times. Cloud opens every time, without "Cloud is unavailable".
- [ ] Optional: with airplane mode on, open PRISM and Cloud: it should open with your file list after about 12 seconds. Tell me if it stays on "Finding your PRISM Cloud" or "Reading your cloud's key". Turn airplane mode off.
- [ ] If "Cloud is unavailable" still appears: **You → Last error report → Copy** and send it to me.

## 2.0.0-beta12 · 2026-12-03

Fixes the Safe crash your error report caught.

**Fixed**
- **The Safe closed PRISM** when it opened (after setup, after unlocking with the right passphrase or PIN, and in Safe settings), and so did the app lock and fingerprint unlock. PRISM never asked Android for permission to use the fingerprint and screen-lock check (`USE_BIOMETRIC`), so Android refused every check. PRISM now declares it (Android grants it at install, with no question), and if Android ever refuses a check again, PRISM says so and lets you use your PIN or passphrase instead of closing.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta12 (222)`; you're asked to agree to the updated privacy policy (it now lists the biometrics permission).
- [ ] Set up the Safe (PIN or password): it opens and stays open; **Safe settings** opens.
- [ ] Lock the Safe and open it with the PIN or password, then with your fingerprint: no crash.
- [ ] Safe settings → turn on fingerprint unlock: Android asks for your fingerprint.
- [ ] **You → App lock** on: leave PRISM and come back: the cover asks for your fingerprint or screen lock.
- [ ] If anything closes PRISM: **You → Last error report → Copy** and send it to me.

## 2.0.0-beta11 · 2026-12-03

The fixes from your bugs list: phone-to-phone sharing with Send and Receive, a PIN for the Safe, an app lock, Safe and cloud stability, Telegram limits, and many smaller things. Not checked on a phone yet.

**Added**
- **Share → Send | Receive** (N-47). On the receiving phone, open **Receive**: it shows a QR code and a pairing code that renews itself. On the sending phone, **Send → Scan QR code** (or type the address and code), then **Choose files**. Files from paired devices are taken without a code while Receive is open and saved in **Received**, with progress on both phones. Sending doesn't need the hub on the sending phone. A browser can scan the same QR code and finds the pairing code filled in.
- **Not on Wi-Fi?** Receive shows buttons for **Wi-Fi**, **Hotspot** (opens the hotspot settings) and **Remote access**.
- **QR codes** can be scanned: Send to a phone, and **Watch a broadcast**. PRISM asks your camera app for one photo and reads the code itself, so it needs no camera permission. **Scan a screenshot** works too.
- **Clipboard** has its own tab in the Hub.
- **Safe: 6-digit PIN or password** (N-48). Choose one when you set the Safe up, and switch either way in Safe settings; the PIN uses the phone's number keyboard. Same files, same recovery key.
- **App lock** (You → App lock): PRISM shows only a cover until your fingerprint, face or screen lock confirms, at start and after it was in the background. Recent apps shows the cover too.
- **Cloud → Files: browse by kind.** After the Safe: **Photos & videos**, **Audio**, **Documents** (from every folder, newest first) and **Backups**. **Folder backup** is at the bottom of Files.
- **Backed-up marks:** phone files that are already in your cloud (same name and size) show a small cloud mark, on the Files side and in Cloud's Phone view.
- **Pull to refresh** with the PRISM mark spinning, where it helps: the Files browser and overview, Cloud files, the Hub's addresses and the Library. Pulling up at the end of a page shows three dots rising instead.
- **Last error report** (You): if PRISM closes unexpectedly, the error is saved on the phone so you can copy it into a bug report. Never sent anywhere.
- **Upload notification** with the percentage, how many are done, and **Stop**.

**Changed**
- **Side switching on the logo:** tap the PRISM logo for the next side, hold it for all sides. Only the logo reacts, and it's no longer cut round on the left. A one-time hint points at it. The side menu uses a plain fade and short rise, so the first card animates too.
- **"Sign in"** shows on the Cloud side only; elsewhere the profile button is a small round button.
- **Backup tab** shows only live progress; camera-roll settings moved to **Cloud → Settings**.
- **Players:** a double tap shows a small badge with arrows and the seconds (like YouTube) instead of the half circle, in the app and on the web. The web play button is smaller and centred between the skip buttons.
- **Telegram limits:** uploads are spaced out, and when Telegram says "retry after N", PRISM waits it out with a countdown in Transfers instead of failing. Files already in the folder (same name and size) are skipped. **Stop all** in Transfers.
- **Hub → Settings:** the fast phone-to-phone transfer (beta) is gone, replaced by Send and Receive.

**Removed**
- **Hub → Nearby** (Wi-Fi Direct). PRISM no longer asks for Nearby devices or location.

**Fixed**
- **The Safe closed PRISM** on confirm during setup and when unlocking with the right passphrase. Cloud work can't close PRISM any more: errors are shown and saved in the error report, and key setup has more memory.
- **After a restart the cloud asked to set up a passphrase again.** PRISM now never offers a new passphrase for an existing cloud whose key it couldn't read; it tries again, then asks you to.
- **Turning camera backup off kept uploading.** It now stops the running pass.
- **"Too short" and "don't match" showed before typing.** Hints stay neutral until something is typed (passphrases, port).
- **Home flashed before the tour** on first launch.
- **Full screen went back to portrait** with auto-rotate off. It now stays landscape until you leave full screen.
- **The watch-party seek bar** in Broadcast jumped back while dragging; it now seeks once when you let go.
- **Paste and clear icons** in fields had a circle around them.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta11 (221)`; you're asked to agree to the updated privacy policy.
- [ ] First launch (clear data): the opening goes straight into the tour, no flash of home; then a hint points at the logo.
- [ ] Tap the logo: next side. Hold it: the side menu fades in with every card. The logo isn't cut on the left.
- [ ] Hub, Media and Files sides show a small round profile button; Cloud shows **Sign in** when signed out.
- [ ] Cloud: type a passphrase: no "too short" before typing; "don't match" only once the second one is as long.
- [ ] **Safe:** set it up with a **PIN** (number keyboard, six boxes): no crash on confirm. Lock and open it with the PIN. Switch to a password in Safe settings, open it with the password. Restart PRISM: no new-passphrase screen.
- [ ] **You → App lock** on: leave PRISM and come back: only the cover shows until you unlock. Recent apps shows the cover.
- [ ] Upload many files: no "retry after" failure; a countdown shows instead. Upload the same file again: skipped. Turn camera backup off mid-upload: it stops. The notification shows percent and Stop.
- [ ] Cloud → Files: the kind tiles after the Safe open photos, audio and documents. Files side: files you backed up show a cloud mark.
- [ ] Pull down on Files or Cloud files: the PRISM mark spins, then the list refreshes. Pull up at the end of a page: three dots.
- [ ] Video: double tap left and right: a small badge with the seconds. Full screen with auto-rotate **off**: stays landscape. Web player: compact centred play button.
- [ ] Broadcast with a watch party: drag the seek bar: it follows your finger and seeks when you let go.
- [ ] **Phone A: Hub → Share → Receive** (hub on). **Phone B: Hub → Share → Send → Scan QR code**, point at A's code: B connects. **Choose files** (one large video): progress on B, then "Sent"; on A it shows "saved as …" and the file is in **Received**.
- [ ] Same, but close Receive on A first and send from B: B waits; open Receive on A: it starts at once.
- [ ] Type A's address and code on B instead of scanning: B shows A's fingerprint to compare (Hub → Connect on A); **They match** connects.
- [ ] Turn Wi-Fi off on A and open Receive: the Not on Wi-Fi card; **Hotspot** opens the hotspot settings. Turn the hotspot on and join it from B: sending works.
- [ ] Scan A's Receive QR code with an iPhone or laptop camera: the browser opens the hub with the pairing code filled in.
- [ ] **Watch a broadcast → Scan QR code** on a broadcast link's QR code: it opens the broadcast.
- [ ] **Hub → Clipboard** is its own tab; Nearby is gone.
- [ ] If anything closes PRISM: **You → Last error report → Copy** and send it to me.

## 2.0.0-beta10 · 2026-12-03

Watch a friend's broadcast in PRISM, install apps PRISM backed up, pick audio and subtitle tracks, and a leaner web hub. Not checked on a phone yet.

**Added**
- **Watch a broadcast in the app** (Hub → Watch a broadcast, or open a broadcast link that was shared or copied). Your friend's files play in PRISM's player; a **live screen** plays right in PRISM. No browser needed. Links copied from PRISM carry the phone's security fingerprint, so PRISM checks it's really your friend's phone; for other links PRISM shows the fingerprint to compare once (N-44).
- **App installer** for **.apk, .apks and .xapk** (with game data). Tap an app file in Files or in your Cloud and it installs, so apps restored from a backup need no other installer. The first time, Android asks you to allow PRISM to install apps; Android confirms every install (N-43).
- **Audio and subtitles** in PRISM's player: choose the audio language and subtitle track like in VLC or MX Player, turn subtitles off, or **load a subtitle file** (SRT, VTT, ASS) from the phone. Subtitles are now shown over the video.
- **Web player:** a subtitles menu (off, the phone's subtitles, or a .srt/.vtt from your device) and audio languages where the browser can switch them (Safari).
- **Copy buttons** for codes, addresses, links and passwords.

**Changed**
- **Codes are shown one character per box**, in the app and on the web, with a **Copy code** button. Pasting a code with spaces or dashes now works too.
- **Viewer codes last 30 seconds** (were 15). Pairing and transfer codes keep their 2 minutes.
- **No press-and-hold copy anywhere in PRISM**; use the copy buttons. Text fields still paste.
- **Web hub:** Download, Queue, the Library and the converter are gone (download in the app instead). It now has **Send**, **Clipboard**, **Broadcast** and **Devices**. No text selection or long-press menus, and every button reacts to a press.
- **Share → Send** sends a file to one paired device; the temporary "Library" (a copy for every device, with private viewer codes) is removed, as it did the same thing as Send and Broadcast.
- **Hub tab:** the tiles that repeated the tab bar are gone; it shows the hub, Connect, Broadcast and the new Watch a broadcast.

**Fixed**
- **"Expired" right after choosing a file to send**, although the code worked: the sheet looked up the code under the wrong name. It now shows the real status and a live countdown.
- **Web player:** tapping the seek bar showed a blue box.

**Test this**
- [ ] **You → PRISM** reads `2.0.0-beta10 (220)`; you're asked to agree to the updated privacy policy.
- [ ] **Hub → Share → Send**: choose a file for a paired browser: the code shows in boxes with a live countdown (not "Expired"); **Copy code** and paste it in the browser: accepted.
- [ ] Pair a browser: the code shows in boxes; copy and paste it into the browser's boxes: accepted. Viewer codes in a broadcast count down from 30 s.
- [ ] Press and hold any text in PRISM: nothing is selected.
- [ ] Browser on the hub: only Send, Clipboard, Broadcast, Devices; tap the web player's seek bar: no blue box; open the subtitles button and **Load from this device…** with an .srt.
- [ ] Phone A: start a Broadcast (files), **Copy link**, send it to phone B. Phone B (PRISM): open the link or Hub → **Watch a broadcast** → paste: no fingerprint question, enter name and code, tap a file: it plays in PRISM's player (subtitles if the file has them). Then share the **screen** on A: B shows it live with sound.
- [ ] Play a video with two audio tracks and embedded subtitles (e.g. an MKV): the **Audio and subtitles** button switches them; **Load a subtitle file** adds an .srt.
- [ ] **Files → Apps**: back up an app (.apk) and a Play Store app (.apks) to the phone; tap them in Files: Android asks to allow PRISM once, then confirms the install. Do the same from **Cloud → App backups**. Try an .xapk game with OBB data.

## 2.0.0-beta09 · 2026-12-03

PRISM now has four sides, each its own small app: **Media**, **Hub**, **Cloud** and the new **Files**. Telegram sign-in is fixed and faster, the passphrase is asked once per phone, and pages feel like an app instead of a website. Not checked on a phone yet.

**Added**
- **Four sides** (N-39). Tap the PRISM button at the top left to see them; pick one and the pages turn round to it like the faces of a prism. Each side has its own tabs and its own **Settings**:
  - **Media:** Download, Queue, Library, Settings (download folder, formats, site cookies).
  - **Hub:** Hub (status, pairing, broadcast), **Share** (Files | Clipboard), **Nearby**, **Devices** (Paired | Remote access), **Settings** with a **custom port**.
  - **Cloud:** **Files** with a one-tap **Phone | Cloud** switch (pick files on the phone and upload them into the cloud folder you're in), **Search**, **Backup** (camera roll plus **any folders you pick**), **Settings** (account, keys, Safe, sign out).
  - **Files** (new): **Browse** your phone by kind (images, videos, audio, documents, archives, APKs, downloads) with storage used and free, **Starred** files, folders with sorting by name, size, date or type, select to share, star, delete or upload; **Search** by name; **Clean**: large files and **duplicates** (compared by content, the oldest copy kept); **Apps**: back up installed apps' install files (.apk, or .apks for apps in parts) to Downloads / PRISM / Apps or to PRISM Cloud; **Settings** (hidden files, default order, large-file size).
- **Profile** at the top right: your Telegram photo and @username (or **Sign in**). It opens **You**: your account, the app's look (System / Light / Dark, Spectrum light), the tour, the privacy policy and smoothness.
- **Welcome tour**: five moving slides about PRISM's sides, shown once after the opening (again from You → Tour).
- Every page has a heading, and when it scrolls away the page's name appears in the top bar.

**Changed**
- **Pages move like an app.** Tabs slide in from the side of the tab you tapped; sides turn in 3D; sign-in steps slide forwards and back, and their cards resize smoothly.
- **Edges:** instead of the whole page stretching, pulling down at the top opens a little gap where the PRISM mark assembles (with a light tick); at the bottom the page simply stops with a soft tick. Flings never bounce.
- **The passphrase is asked once per phone.** The cloud already remembered its key; now the **Safe** does too. After the first unlock, it opens with your fingerprint, face or screen lock. A new phone, a reinstall or cleared data asks once. "Ask for both" still asks for the passphrase every time. **Cloud → Settings → Forget the key on this phone** brings the passphrase back.
- **Library** has its own icon (a stack of media); it looked the same as Queue.

**Fixed**
- **"That code isn't right" right after a correct code** (until PRISM was restarted): a late error from Telegram could pull the screen back to the code step after the code had already been accepted, and signing out then quickly in again could share files with the old session. Late errors are now ignored, a code can't be sent twice, and a new sign-in waits for the old session to close.
- **Long "Finding your PRISM Cloud"** after signing in: PRISM checked the description of every channel you follow, one request each. It now checks the channel this phone used before, then channels named PRISM Cloud, then only channels you created.
- The sign-in buttons show **Sending… / Checking…** while Telegram answers.

**Test this**
- [ ] Install `…-optimized.apk` over beta08; **You → PRISM** reads `2.0.0-beta09 (219)`. A fresh install shows the opening, then the tour, then the privacy policy (updated: you're asked to agree again).
- [ ] Tap the PRISM button (top left), pick each side: the pages turn round; each side shows its own tabs; Back returns to the side's first tab, then to Media.
- [ ] Scroll a long page: the title hands over to the top bar. Pull down at the top of a page: the PRISM mark assembles, with a tick. Pull up at the bottom: no stretch.
- [ ] **Cloud** sign-in from scratch: steps slide; a wrong code says so; the right code goes straight on (no "code isn't right"); "Finding your PRISM Cloud" takes seconds. Then the profile button shows your photo and @username.
- [ ] Close PRISM completely and open the Cloud side: no passphrase. Open the Safe: fingerprint/face/screen lock only (after the first passphrase on this phone).
- [ ] **Cloud → Files → Phone**: allow All files access if asked, open a folder, Select, tap files, **Upload to …**: they land in the cloud folder you were in. **Search** finds them by name. **Backup → Folders → Add folder**, **Back up now**: files appear under Folder backups.
- [ ] **Cloud → Settings**: account card, Forget the key (PRISM asks for the passphrase at the next start), Sign out.
- [ ] **Files → Browse**: storage bar fills; kinds show counts; Starred, Internal storage, Download, Camera open; sort chips; rename, star, delete, share.
- [ ] **Files → Clean**: Large files lists files over 100 MB (change in Files → Settings); **Duplicates** finds copies (try copying a photo first) and deletes the picked ones.
- [ ] **Files → Apps**: pick two apps, **Save to phone** (Downloads / PRISM / Apps) and **To cloud** (App backups). An .apks from a Play Store app installs with a split-APK installer (e.g. SAI).
- [ ] **Hub → Settings → Port**: change to 8443, Save: the hub restarts and the Hub tab shows the new address.

## 2.0.0-beta08 · 2026-12-03

A new look for the whole app, built from the owner's reference designs, with motion that answers every touch. Not checked on a phone yet.

**Changed**
- **New logo** (217), from the owner's 2D design: four rounded triangles turning around a centre.
  - **App icon**: the white mark on a dark rounded tile. Your launcher decides the outer shape (rounded square, squircle or circle). With themed icons on (Android 13+), it takes your wallpaper colours like other apps.
  - **Inside PRISM** (top bar, Settings → About, Quick download): a dark tile in the light theme, a light tile with a dark mark in the dark theme. The **PRISM** lettering is now flat ink in both themes instead of chrome.
  - **New opening**: the video of the glass prism is gone (the APK is about 0.8 MB smaller). The four pieces now swirl in and lock together, the tile opens behind them and **PRISM** rises underneath. It's drawn by the app, so it follows the theme, and it's shorter (about 2 s). It still can't be skipped by tapping; Reduced motion and TalkBack skip it.
  - The launch screen before it is paper (or dark in dark mode) instead of black, so there's no black flash.
  - The **hub's browser page** and the **broadcast player** use the new mark too (light tile on dark pages, dark tile on light pages), and so do their browser-tab icons.
- **New visual language** (replaces the dark Liquid Glass look):
  - Warm paper background, solid white rounded cards and grouped lists.
  - Black pill buttons and chips, with white pills as the second choice; icons sit in soft round wells.
  - Large bold titles and quiet grey labels. Colour only for small accents and two hero cards.
- **Light and dark themes**: **Settings → Appearance → Theme**: System (default), Light or Dark. The status bar icons follow. **Everything follows the theme, the player included**: the song view, video details and Up next turn light or dark, while the video itself and the controls over it stay on black so they're always readable.
- **Tab bar**: a floating white pill; the tab you're on grows into a black pill with its name.
- **Cloud home**:
  - a black **Telegram Cloud** card with your file count (it counts up), folders and size, and quick **Upload**, **Folder** and **Sync**
  - a violet **Safe** card that opens the Safe; inside the Safe, the back arrow returns to the cloud
- **Hub** tiles show their icons in round wells; empty screens show a large, gently floating icon with a short explanation.
- **Toasts** are a dark pill at the bottom.
- **Motion**: when a page opens, its cards rise in one after another; numbers count up; the tab pill springs between tabs; buttons, tiles and rows sink and spring back under a finger; progress bars glide. With Reduced motion, things simply appear.
- **The hub's browser page and the broadcast player** (what a paired computer or a viewer sees) follow the viewer's device: light in light mode, dark in dark mode. The video picture and its overlay controls stay dark in both.
- Settings: **Glass intensity** and **Live blur** are gone (there's no glass any more); the top bar's **RGB** pill moved to **Settings → Spectrum light**.

**Fixed** (218)
- In the dark theme, pressing a round button (Settings, the player's buttons) showed a faint square around it. The press shade now keeps to the button's own shape, and to the rounded corners of cards, tiles and rows.
- The **Spectrum light** setting no longer mentions the intro film, which is gone.
- The new APK contains no old logo artwork at all (checked by unpacking it). If the home screen, recents or a file manager still shows the old glass prism, the phone is showing its own saved copy of the icon: restart the phone; on Xiaomi HyperOS/MIUI, if it stays, switch the icon style or theme in the Themes app and back.

**Test this**
- [ ] Install `…-optimized.apk` over beta07; **Settings** reads `2.0.0-beta08-optimized (218)`.
- [ ] Dark theme: press and hold the round Settings button, the player's buttons, a Hub tile and the Safe card: the light shade stays inside the circle or the rounded shape, with no square around it.
- [ ] **Logo**: the home screen shows the new icon (white mark on a dark tile, shaped by your launcher); with themed icons on, it follows the wallpaper colours. Open PRISM from the launcher in **Light** and in **Dark**: the pieces swirl in, the tile opens, **PRISM** rises, then the app appears with no black flash. The top bar and **Settings → About** show the dark tile in light mode and the light tile in dark mode.
- [ ] Look at every tab in light and dark (**Settings → Appearance → Theme**), and with **System** while switching the phone's dark mode. Text should always be readable and the status bar icons visible.
- [ ] Switch tabs: the black pill springs to the new tab with its name, and the page's cards rise in quickly. Scroll a long Library: rows don't animate while scrolling.
- [ ] **Cloud** (signed in): the black card counts up to your file count; **Upload**, **Folder** and **Sync** work; the violet **Safe** card opens the Safe; back returns.
- [ ] Play a song and a video from Library in **Light** and in **Dark**: the song view (cover-colour wash, black or white play button), video details and Up next follow the theme; controls over the video stay white; no flash when it opens.
- [ ] On a laptop in light mode, open the hub's address and a broadcast link: paper background, white cards, black buttons; a song plays on a light page with a black play button. Switch the laptop to dark mode: both pages turn dark.
- [ ] Turn on Reduced motion (Android → Accessibility → Remove animations): pages appear without motion.

## 2.0.0-beta07 · 2026-12-03

PRISM Cloud with the Safe and camera-roll backup, remote access, and a privacy policy. The Vault makes way. Not checked on a phone yet: see [docs/TEST_REPORT.md](docs/TEST_REPORT.md).

**Added**
- **Cloud tab: your own Telegram as cloud storage.** There's no PRISM server and no bot: you sign in with your own Telegram account, and PRISM keeps your files in a private channel called **PRISM Cloud** in that account (created for you, muted and archived). PRISM isn't made by or affiliated with Telegram.
  - **Encrypted on the phone.** Each folder is encrypted by default. Files are encrypted before they leave the phone (AES-256-GCM, a fresh key per file), and their names and the folder list itself are kept in an encrypted log. Telegram, anyone who gets into your account, and the PRISM authors see only scrambled data with random file names.
  - **Your choice per folder.** You can make a folder unencrypted, after a plain warning: its files are stored as they are and open in Telegram's own apps. The folder's name stays private either way. This can't be changed later.
  - **Passphrase and recovery key.** You choose a passphrase when you set up the cloud, and PRISM shows a recovery key once. Either one opens your cloud on any phone; without both, encrypted files are gone for good. That's what keeps them private.
  - **A file manager.** Folders, upload several files at once, previews for photos and videos, open on the phone, save to Downloads / PRISM / Cloud, rename, move, delete. Big files are split into parts automatically (Telegram allows 2 GB per file, 4 GB with Premium).
  - **Background transfers** with a notification, one at a time. A failed upload leaves nothing half-done behind, and every download is checked against the original's SHA-256.
  - **Several phones.** Sign in to the same Telegram account on another phone and unlock: you see the same cloud, and changes show up on both.
  - **Sign-in** with your number and code, your Telegram password if you use two-step verification, or a QR code from another device. A sheet explains what PRISM can and can't see before you connect. **Sign out** forgets the session and keys on this phone; your files stay in Telegram.
  - If this build has no Telegram app ID, PRISM walks you through making your own at my.telegram.org once. It stays encrypted on the phone.

- **Safe: a second lock for private documents, audio and videos** (Cloud → **Safe**).
  - Its **own passphrase** and its own recovery key, separate from the cloud's: knowing the cloud passphrase doesn't open the Safe, and the main cloud can't even see the Safe's file or folder names.
  - **Fingerprint unlock** on this phone (or a strong face unlock), turned on in the Safe's settings. The passphrase always works too, and **Ask for both** requires the passphrase and the fingerprint every time. Adding a new fingerprint to the phone switches fingerprint unlock off until you turn it on again.
  - **Backed up to the cloud, always encrypted**: Safe files live in the same PRISM Cloud channel, so another phone signed in to your account can open the Safe with its passphrase.
  - **Private on the phone**: no screenshots, screen recordings or app-switcher previews while it's open; photos open inside PRISM and are decrypted into memory only; videos and songs play in PRISM's player (also screenshot-proof). Other files open in another app only after a warning. Opened files are wiped when the Safe locks.
  - **Locks itself** when you leave the Cloud tab, or two minutes after PRISM goes to the background. **Lock now** is in its settings.
  - **Add files** asks whether to **Move** (each original is deleted from the phone once it's safely stored) or **Copy**.

- **Camera-roll backup** (Cloud → Camera-roll backup → **Turn on**).
  - New photos and videos go to **Camera roll / YYYY-MM** in your cloud by themselves, encrypted unless you choose otherwise when you turn it on.
  - PRISM checks when new photos appear and every six hours. It never uploads the same photo twice, not even from another phone, because each one is remembered by its name, size and capture time inside the encrypted log.
  - Choose **Camera only**, **Camera and screenshots** or **All photos and videos**; **Photos** and **Videos**; **Wi-Fi only** (on by default); **Only while charging**. It waits while the battery is low.
  - **Back up now**, and **Free up space**: removes from the phone the photos and videos already in your cloud, after Android asks you to confirm.
  - On Android 14+, if you allow only some photos, PRISM backs up those and says how to allow all.

- **Remote access** (Hub → **Remote access**), all off until you turn it on:
  - **Tailscale (recommended)**: the hub also listens on the phone's VPN address (Tailscale, ZeroTier or WireGuard), so your own devices can reach it from anywhere, and nobody else.
  - **Your own tunnel (advanced)**: enter the public address of a tunnel you run (playit.gg, Cloudflare TCP, frp, bore, `ssh -R`). PRISM puts that name in its certificate and accepts it, so HTTPS stays end to end.
  - **Quick tunnel with bore (advanced)**: PRISM opens a tunnel itself through bore.pub or your own bore server (with its secret) and shows the public address.
  - Pairing still needs the code from the phone, and PRISM now pauses pairing for everyone after 30 wrong codes in 10 minutes.

- **Privacy policy** ([PRIVACY.md](PRIVACY.md)), in plain words: what PRISM connects to and when, what stays on the phone, how Cloud and the Safe are encrypted, and why each permission is needed. PRISM shows a short summary once before you start (with the full text a tap away) and again whenever the policy changes. It's also in **Settings → Privacy**.

**Permissions**
- `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO` (Android 13+), `READ_MEDIA_VISUAL_USER_SELECTED` (Android 14+) and `READ_EXTERNAL_STORAGE` (Android 11–12 only): asked for only when you turn on camera-roll backup.

**Removed**
- **Vault (MP4Vault V2)**: the tab, the Queue's "Create vault" button, the hub's browser Vault card and the saved vault history. MP4Vault lives on in its own repository. The tabs are now **Download · Queue · Library · Cloud · Hub**.

**Security notes**
- The Telegram session, the cloud's key and the cached folder list are encrypted on the phone with a key held by Android's Keystore. PRISM keeps no copy of your chats, Telegram's own log is off, and Android app backups stay disabled.
- TDLib comes as a prebuilt library, pinned to an exact checksum in the build.

**Test this**
- [ ] On first start after installing, a **Before you start** sheet lists what PRISM does with your data; **Read the full policy** shows all of it; **Agree and continue** opens PRISM and it doesn't ask again. **Settings → Privacy → Privacy policy** shows it any time.
- [ ] Install `…-optimized.apk` over beta06 and check **Settings** reads `2.0.0-beta07-optimized (213)`. The tabs read Download, Queue, Library, **Cloud**, Hub, and nothing mentions Vault.
- [ ] **Cloud → Connect Telegram**, read the sheet, **I understand**. If asked for an app ID, follow the three steps (my.telegram.org → API development tools) and paste api_id and api_hash.
- [ ] Sign in with your number and code (and your Telegram password if you have one). Also try **Sign in with a QR code** once. In Telegram's own app, **Settings → Devices** shows the PRISM session; the archived **PRISM Cloud** channel exists and is muted.
- [ ] Create the cloud: a passphrase, then save the recovery key. **Upload** a few photos, a video and a large file (over 600 MB) into the top level: the transfers list and the notification show progress; the photos get previews and a lock badge. In Telegram, the channel shows only scrambled `.prsm` files and `prism:op1:` messages; no real names.
- [ ] **New folder** → turn encryption off, read the warning, create it, upload a song: in Telegram it appears with its real name and plays there.
- [ ] Open a photo, play the video and the song from the cloud; **Save to phone** puts a copy in Downloads / PRISM / Cloud. Rename, move into a folder and delete: the channel's messages for a deleted file disappear.
- [ ] Leave PRISM during a big upload: it keeps going (notification). Turn off Wi-Fi in the middle: it fails cleanly, and the channel has no leftover parts.
- [ ] **Sign out**, sign in again and unlock with the passphrase; then sign out and unlock with the **recovery key** instead. A wrong passphrase is refused.
- [ ] If you have a second phone: sign in there to the same account and unlock: the same folders and files appear, and a new folder made on one shows up on the other.
- [ ] **Cloud → Safe**: set up a Safe passphrase (different from the cloud's) and save its recovery key. **Add files** → **Move** a photo and a PDF from Downloads: the originals disappear from the phone. **Copy** a video. Try a screenshot while the Safe is open: Android blocks it, and the app switcher shows a blank card.
- [ ] Open the photo (it opens inside PRISM), play the video (no screenshots in the player either), and open the PDF (a warning first).
- [ ] Safe settings → **Unlock with fingerprint**, confirm. Leave the Cloud tab and come back: the Safe asks for your fingerprint. Turn on **Ask for both**: now it wants the passphrase, then the fingerprint. Put PRISM in the background for over two minutes: the Safe is locked when you return.
- [ ] **Camera-roll backup → Turn on**, allow photos and videos, keep encryption and Wi-Fi only on, **Start**. A notification shows progress; **Camera roll / 2026-12** fills up in the cloud. Take a new photo: within a few minutes (on Wi-Fi) it appears in the cloud. **Back up now** again uploads nothing new. Turn on **Only while charging** and unplug: nothing uploads until you plug in.
- [ ] **Free up space**: Android asks to delete the backed-up photos; after confirming, they're gone from the gallery but still open from the cloud in PRISM.
- [ ] **Hub → Remote access → Listen on VPN networks** with Tailscale connected on the phone: the Tailscale address appears. On a laptop with Tailscale (same account), on mobile data or another Wi-Fi, open it, trust the certificate, pair with the code and play a broadcast.
- [ ] **Quick tunnel with bore → Open tunnel**: an address like `https://bore.pub:41234` appears. Open it from a device on mobile data: the hub's page loads over HTTPS (after trusting the certificate) and pairing works. **Close tunnel**: the address stops working.
- [ ] If you run playit.gg (or another TCP tunnel) to the phone's port 7743, enter its address under **Your own tunnel** and open it from outside.
- [ ] Type wrong pairing codes over and over: after 6 in a minute you're told to wait, and after 30 in 10 minutes pairing pauses for everyone.
- [ ] In Telegram's PRISM Cloud channel, nothing shows the Safe's names. On a second phone, the Safe opens with its passphrase (not with the cloud's).

## 2.0.0-beta06 · 2026-12-03

Screen sharing, two new players, and touch that answers. None of it has been checked on a phone yet: see [docs/TEST_REPORT.md](docs/TEST_REPORT.md).

**Added**
- **Share your screen live (Hub → Broadcast → Screen).** Viewers watch your phone's screen in a browser, live, while you use any app.
  - **Who can watch**: **With a code** (each viewer types the 15-second, single-use viewer code from your phone, the same as file broadcasts) or **Everyone on Wi-Fi** (anyone on this network with the link; the screen says so plainly and shows how many are watching). **Remove** cuts one viewer off at once; **Stop sharing** ends it for everyone.
  - **Quality**: 720p · smooth (5 Mbps), 1080p · sharp (9 Mbps) or 720p · 60 fps (7 Mbps). The picture turns with the phone.
  - **Share sound** (off by default): viewers also hear what apps play, captured from playback, **never the microphone**. Android asks for permission the first time. Apps that block capture (most streaming apps) stay silent, and some show black.
  - Android asks you to confirm before sharing starts. A notification with **Stop sharing** stays while it runs.
  - Viewers' browsers decode the stream themselves (WebCodecs). It needs a recent Chrome, Edge, Safari 16.4+ or Firefox 130+ (sound needs a browser with WebCodecs audio, which older Safari lacks); older browsers get a clear message instead of a black box. A viewer on slow Wi-Fi skips ahead instead of falling further behind, and other viewers aren't slowed.
- **A new player in the app.** Songs get a large cover with its colours lighting the screen, a scrubbing seek bar that shows the time under your finger, a polished play button, shuffle and repeat with a lit dot, and an **Up next** list with covers and a "now playing" meter. Videos get overlay controls that hide after 3 seconds:
  - **double-tap** the left or right side to skip 10 s (taps add up), the middle to play or pause
  - **swipe up or down** on the left for brightness, on the right for volume
  - **full screen** turns the phone to landscape; turning it back by hand leaves full screen
  - on Android 12+ a playing video floats in picture-in-picture as soon as you swipe home
  - speed, sleep timer, repeat and shuffle are in one **Playback** sheet (⋯)
- **A new broadcast player in the browser** (the page viewers open).
  - A cleaner top bar with the PRISM emblem, and the code entered in 8 boxes.
  - Controls float over the picture and hide while it plays. Click to play or pause, double-click for full screen; on phones, tap to show the controls and double-tap the sides to skip 10 s.
  - A seek bar that shows the time under the pointer, glass menus for speed and settings (repeat, shuffle, sleep timer, shortcuts), an **Up next** list, the cover's colour lighting the page, resume bars on files you've started, and a shortcut sheet (press **?**).
  - New keys: **0–9** jump to 0–90 %, **↑/↓** volume, **< >** speed.

**Changed**
- **Touch feels physical everywhere.** Buttons, chips, icons, tiles and rows sink slightly under a finger and spring back with a small overshoot. Switches, segmented controls, menus and sliders give a light haptic tick. The tab bar's lens stretches as it travels. Menus grow out of the field that opened them and sheets rise with a soft spring; with Reduced motion they simply appear.
- New icon set for media and broadcast controls (play, pause, skip, ±10 s, volume, full screen, picture-in-picture, speed, repeat, shuffle, sleep, cast, sound, stop).
- The Hub tile and the hub notification say **Sharing your screen · N watching** while a screen broadcast runs.

**Permissions**
- `RECORD_AUDIO`: asked only when you turn on **Share sound**, and used only to capture other apps' playback (AudioPlaybackCapture). PRISM never opens the microphone.
- `FOREGROUND_SERVICE_MEDIA_PROJECTION` and `FOREGROUND_SERVICE_MICROPHONE`: required by Android 14+ for the screen-sharing notification.

**Test this**
- [ ] Install `…-optimized.apk` over beta05 and check **Settings** reads `2.0.0-beta06-optimized (208)`.
- [ ] **Hub → Broadcast → Screen**, **With a code**, quality 720p · smooth, **Share my screen**. Confirm Android's prompt. On a laptop on the same Wi-Fi, open the link, enter a name and the viewer code: your phone's screen appears within about 2 seconds. Open a few apps and scroll: note the delay and smoothness (the stats in the corner show size, fps and Mbps).
- [ ] Rotate the phone while sharing: the viewer's picture turns too.
- [ ] Turn on **Share sound**, allow the permission, start again and play a song in another app: the laptop plays it after **Tap for sound**, in step with the picture. Speak: your voice must **not** be heard.
- [ ] **Everyone on Wi-Fi**: a second device joins with only its name. **Remove** it on the phone: its picture stops at once. **Stop sharing** from the notification: viewers see "Screen sharing ended".
- [ ] Try the 1080p and 60 fps qualities and a phone browser (Chrome on Android, Safari on iPhone). Please send the phone model and which quality looked best.
- [ ] Play a song from **Library**: cover, colours, seek by dragging (the time bubble follows), shuffle/repeat dots, Up next. Lock the phone: lock-screen controls still work.
- [ ] Play a video: tap to show and hide the controls, double-tap left/right (twice quickly = 20 s), swipe for brightness and volume, **full screen** and back by rotating, swipe home to float it (Android 12+).
- [ ] Broadcast files and open the link on a laptop and a phone: the new player, menus, shortcuts (**?**), and a watch party still keep in sync.
- [ ] Press and hold buttons, tiles and tabs anywhere in the app: they sink and spring back; switches and tabs tick.

## 2.0.0-beta05 · 2026-12-03

A reliability pass from the owner's brief. None of it has been checked on a phone yet: see [docs/TEST_REPORT.md](docs/TEST_REPORT.md).

**Added**
- **Fast phone-to-phone transfer (beta, off by default).** Turn it on in **Settings → Nearby** on both phones.
  - Files go **both ways** between two phones over Wi-Fi Direct, without a browser and without installing a certificate. The phone that joined receives what the other shares or sends into **Received**, and sends files back with **Choose a file to send**.
  - Pairing uses the hub's usual 8-character code. The two phones prove they both know it without sending it (J-PAKE). A wrong code counts against the same one-minute limit as typing it in a browser.
  - Files travel over TLS 1.3. Only the sending phone's own certificate authority is trusted, and its IP address must match the certificate. Nothing goes over plain TCP except the pairing exchange, and that exchange is built for an open network.
  - The same rules as the browser apply: a file sent to you waits until you enter the transfer code; private files need their code; you can disconnect the phone from **Devices**. A file the joined phone sends shows a code; the hosting phone accepts it in **Hub → Files → Transfers** (now with a progress bar), and sending starts by itself.
  - Both directions show MB/s and time left, with **Cancel** and **Resume**. Every byte is checked against SHA-256, computed while the file streams, before it counts as received.
- **Nearby → Send** asks for a 5 GHz Wi-Fi Direct group first and falls back to the phone's own choice. The group panel shows the band.
- **Guide: Away from home, your own tunnel.** How to reach a phone at home from elsewhere with your own Tailscale, ZeroTier or WireGuard, by routing to the phone's home address. It also explains why a VPN app on the phone itself isn't used, and never to open a router port. PRISM adds no relay, signalling or cloud service.

**Changed**
- **Tabs:** Download · Queue · Library · **Vault** · Hub.
  - The Tools tab and its pages are gone: Trim, Extract, Compress, Audio tools, Tags & cover, Subtitles and the phone's Convert page.
  - Vault is its own tab now. In the Queue, the lock icon on a finished video opens Vault's **New vault** with that video already chosen.
  - Paired browsers can still ask the phone to convert a file through the hub.
- **Switching tabs** is lighter.
  - The new tab fades in over 140 ms and the old one is dropped at once. Before, the whole screen faded and scaled while both screens were alive. With Reduced motion there is no fade.
  - Each tab keeps its scroll position and what you were doing when you switch away and back: the analyzed link and choices on Download, the filter on Queue, a running vault job.
- **Queue and Library** build only the rows on screen.
  - Library scans the folder in the background and keeps showing the old list while it refreshes.
  - Thumbnails are cached in memory (capped by size), so switching tabs doesn't decode them again.
- **Queue filters:** exactly **Active · Done · Failed**, with Active first. Cancelled downloads are listed under Failed so you can still retry or dismiss them.
- **Queue cards** are shorter: a smaller cover, one status line, and Cancel/Dismiss on the title row. Buttons stay 48 dp.
- **Settings → Smoothness** shows frame times per tab (from JankStats), so you can compare before and after on a phone.
- **Download notification** works like a download manager now. It is still one notification that the next job reuses, with no duplicates.
  - It shows the title, a clear state (Connecting, Downloading, Merging video and audio, Converting, Adding cover art, Saving file) and how many items are waiting.
  - While downloading it shows the percent, the speed (for example 3.1 MB/s) and the time left. The bar covers video and audio parts as one. Speed and time left disappear once processing starts.
  - **Cancel** stops the job shown. Tapping the notification opens the Queue, scrolls to that job and highlights it.
  - Updates arrive about once a second. A new job or state shows at once.
  - When the queue is finished the live notification goes away and leaves one quiet summary (“Saved”, “Download failed”, or “2 saved · 1 failed”).
  - Scheduled downloads use the same notification.
  - If notifications are off, downloads still run, and the Queue shows a note with **Turn on**.
- **Hub → Connect** starts with **1 · Trust this phone**.
  - It explains in plain words why browsers warn: the hub uses PRISM's own certificate authority, not a public website certificate.
  - It keeps **Share certificate** and **Export .cer**.
  - The SHA-256 fingerprint is shown in four short lines, with **Copy**.
  - It has step-by-step install guides for Android, Windows, Mac, iPhone/iPad and Linux. Each guide includes a fingerprint check and is honest that Android and iOS need a manual step in Settings.
  - HTTPS stays strict: no plain-HTTP mode, no skipped certificate checks, no cloud service.

**Fixed**
- **Scrolling and switching tabs felt like a low frame rate** (reported on beta05). Causes found and fixed:
  - **The APK was a debug build.** Android doesn't optimise debuggable apps ahead of time, and Compose runs with extra debug work, so debug builds are much slower than release ones. There is now an **optimized** APK: release code, not debuggable, with Compose's startup and scroll profiles. It uses the same package and public test key, so it installs over the debug APK and keeps your data. Use it from now on. The debug APK stays for debugging.
  - Every download progress update (about every 0.65 s) redrew the app frame and the open screen, whichever tab it was. Now only the Queue tab's badge and the Queue screen update.
  - Library thumbnails: a fast scroll could start dozens of video-frame decodes at once, competing with scrolling for the CPU. Now at most two run at a time, rows scrolled past are skipped, and files without a picture aren't retried on every pass.
  - The light field behind every screen was four full-screen gradients drawn on every frame, and again inside the live blur. It is now painted once, small, and stretched. It looks the same (screenshots differ by at most 2 colour levels).
  - The tab-switch fade no longer renders the whole screen into an extra buffer, and the bars' lens shader reads three samples instead of four.
- **Settings → Appearance → Live blur** (Android 12+, on by default): turns off the real blur behind the top and tab bars if scrolling still isn't smooth. The bars then use plain glass.
- **Settings → Smoothness** now counts the whole frame, including drawing on the GPU (Android 12+). Before, it counted only the main thread, which hid drawing costs such as the blur.
- Settings shows the build number next to the version.
- **Uploads from a browser to the hub were slow.** Every 1 MiB piece waited about 40 ms for the browser's delayed acknowledgement, because the hub sent each reply in small parts with Nagle's algorithm on. The hub now sends replies at once (`TCP_NODELAY`). On this build machine's loopback, chunked uploads went from about 20 MB/s to about 290 MB/s. The browser protocol is unchanged.
- **Song covers were missing now and then.** What was going on:
  - When yt-dlp failed to add the cover, the whole song download could fail.
  - Nothing checked that the saved file really had a cover.
  - The Library relied on Android's thumbnail. That doesn't work for folders picked through Android's file picker, and it can be out of date.

  What PRISM does now:
  - A cover or tag step that fails after the song has downloaded no longer fails the download. If converting the thumbnail fails before the download starts, PRISM retries once without it.
  - After every song download PRISM checks the file for a cover. If there isn't one, it embeds the thumbnail yt-dlp fetched (or the one found when the link was analyzed), then checks again. This works for MP3, M4A and FLAC (attached picture) and Opus (`METADATA_BLOCK_PICTURE`).
  - Every song also gets a small companion cover inside PRISM, tied to the saved file and kept across restarts. The Queue and Library use it. WAV can't hold a cover, so its cover appears only in PRISM.
  - Library covers try the companion, then the picture inside the file, then Android's thumbnail. Videos fall back to a frame.
  - If there is no cover anywhere, the song still saves and the status says "No cover art".

**Test this**
- [ ] Install `…-optimized.apk` over the current PRISM, then open Settings and check the version reads `2.0.0-beta05-optimized (207)`. Open each tab once, then scroll a long Library and switch tabs quickly. Open **Settings → Smoothness → Refresh** and note the numbers. Turn **Live blur** off, restart PRISM, repeat, and compare. Please send both sets of numbers and your phone model.
- [ ] The tabs read Download, Queue, Library, Vault, Hub. Queue → a finished video → lock icon → Vault opens **New vault** with that video selected.
- [ ] With a long Library, switch Download ↔ Library ↔ Queue quickly 20 times. There should be no pause or blank frame, and scroll positions should stay. Then open Settings → Smoothness → Refresh and note the numbers.
- [ ] Cancel a download and find it under **Failed**. **Retry** should move it back to **Active**.
- [ ] Queue 3 videos, then pull down the notification shade:
  - the title, percent, speed and time left update about once a second
  - "Merging video and audio" appears with a moving bar
  - the next item replaces the first in the same notification
  - **Cancel** stops the item shown
  - tapping the notification opens the Queue on that item
  - at the end only the summary is left
- [ ] Android 13+: deny notifications, queue a download, and check that it still finishes and the Queue shows "Notifications are off". Android 11: the notification appears without any prompt.
- [ ] Download one YouTube song in each format (MP3, M4A, Opus, FLAC, WAV):
  - the cover shows in the Queue and Library, and also in another music app (except WAV)
  - repeat with **Settings → Save to** set to a folder picked through Android's file picker
  - restart PRISM and check the covers are still there
- [ ] Follow **Hub → Connect → Trust this phone** on each device you have (Android Chrome, Windows, Mac, iPhone, Linux). Check that the fingerprint matches, then confirm the hub address opens with no warning and pairing still works.
- [ ] Upload a 1 GB file from a laptop browser to the hub (Files → upload, or a transfer to the phone) and note the MB/s. Compare with beta04 if you still have it installed.
- [ ] Fast transfer, with two phones and **Settings → Nearby → Fast phone-to-phone transfer** on both:
  - Phone A: Hub → Nearby → **Send**. Note the band shown (5 GHz or 2.4 GHz).
  - Phone B: **Receive** → Join. Phone A: **New pairing code**. Phone B: enter it under **Fast transfer** → Pair. A wrong code should be refused.
  - Phone A: Files → send a 1–2 GB video to phone B. Phone B: **Accept** with the transfer code → **Save**. Note the MB/s, and check the file plays from Received.
  - The other way: phone B: **Choose a file to send** (1–2 GB). Phone A: Hub → Files → **Enter code** with the code B shows. B sends by itself; A then taps **Save to Received**. Note the MB/s.
  - Do the same files through **Open sender's hub** in the browser (download, and upload from B) and compare the times.
  - Mid-transfer: turn Wi-Fi off on B for 10 s, turn it back on, rejoin and pair again, then tap **Resume**. It should continue, not restart. **Cancel** should remove the partial file.
  - Phone A: Devices → disconnect phone B during a transfer. It should stop at once.
- [ ] Optional: follow **GUIDE → Away from home** with your own tunnel and a home subnet router, and report whether the hub opens and pairs.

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
