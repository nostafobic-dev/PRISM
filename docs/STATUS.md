# PRISM status: what's done, what's left, what's untested

Written 2026-12-11, at `2.0.0-rc1` (versionCode 309). rc1: the release candidate: R8 shrinking (names kept) and a startup profile for smoother first starts and tab switches; to be tested on the phone before the stable release. beta98: batch 5 (design): tab taps follow the Motion style everywhere, the Day/Night icon question as one morphing tile, notices from the top as theme glass cards, compact asks. beta97: batch 4 (new features): Open with PRISM, Upload to PRISM Cloud in the share sheet, folder files already in the cloud moved in, starred folders, a download time on a clock. beta96: batch 3 (cloud transfers): uploads carry on after PRISM was closed (or their parts are cleared), every transfer listed in groups with Retry all, Telegram's speed limit shown, speed in the notification, Back up now ignores the charger, Installed apps in Upload, ask before downloading, Free up space / Bring back / delete this phone's backups. beta95: batch 2 (player): smoother minimize from full screen, brightness/volume swipes upright, a rotate lock that keeps the side, cloud Continue watching, YouTube subtitles through yt-dlp when their address is empty, loaded subtitle files shown. beta94: batch 1 of the owner's list before stable (group select-all, Library delete, web pages follow the app's theme live, taps work during pull to refresh, sharper Files previews, Cloud Duplicates out, Meniscus in one colour, Clipboard in Share, player fixes, Save skips files already on the phone, Backup complete notice, notifications asked at first launch); batches 2–5 and the release candidate follow. beta93: the clean-up before the stable release (Wi-Fi Direct to `removed_features/`, dead code and unused libraries out, N-218) finished on the owner's second account, and `docs/SKELETON.md`, a code map per side (N-219); next is the owner's bug list, then R8, release signing and the release workflows. Before that, beta92: Continue watching with bigger cards instead of beta91's tinted band. beta91: the owner's last-test list (Continue watching band, series grouping and sharper previews everywhere, a top transfer ring, texts and broadcasts announced, Retry, Send with PRISM Hub, web pages in the phone's themes; seek previews removed); next is the owner's test, then the repository set-up and the first stable release. Before that, beta90: Up next between videos. Before that, beta89: seamless minimize/open (see-through player while it moves, upright first, carried frame, drag the box up), resume with Start over, audio track and speed per video, repeat/shuffle kept, Continue watching and watched bars, white pop-up buttons, the PRISM-mark spinner, reopen on the last tab; and the motion items (Meniscus colours per tab, pop-ups from the tap, skeletons, easing progress); privacy policy 2026-12-07.4. Before that, beta88: Move to the Safe / Move to the cloud in the Cloud Explorer (explained first), whole folders into the Safe, Allow in one tap in the background guide (privacy policy 2026-12-07.3), subtitles without the file's default mark and picture subtitles shown, and Safe transfers finish when it locks (they used to carry on with a wiped key). Before that, beta87: Day/Night at the top asks about the app icon; choosing Auto asks once whether the icon should follow day and night. Before that, beta86: Signal's icon and intro in its midnight and orange. Before that, beta85: an app icon for every theme (from its intro), offered when a theme is picked, chosen in You › App icon, with Restore default icon. Before that, beta84: the app's Share rows show speed and time left; the Glass tab bar's pill zooms while you swipe along it. Before that, beta83: browser → phone sending starts at once (the integrity check runs beside the upload, the phone checks pieces as they arrive, 8 MiB pieces, a 4× faster SHA-256 in the page) and the sender sees live progress. Before that, beta82: the hub opens with no warning when its address is typed without http:// (PRISM apps say a hello before TLS; browsers' https is turned away unless Browser setup allows it); privacy policy 2026-12-07.2. Before that, beta81: Remote access notes VPNs for the internet (1.1.1.1 for sure, others by their routes). Before that, beta80 (the owner's beta79 screenshots): error lines and toasts in each theme's colours, buttons told apart by action with few borders (marker links, chips), Use PIN instead on the Safe, Forgot it? to start the cloud over, Previous right after the time; privacy policy 2026-12-07.1. Before that, beta79 (the owner's list after beta78): a smooth Meniscus drop, Dark's classic intro, cards in each theme's tones, four kinds of button, subtitles just above the seek bar and a Previous button, exact Duplicates on both sides (look-alikes removed), albums of photos only with Documents & cards, Sort again, folders for your own albums and new photos sorted in the background; privacy policy 2026-12-06.7. Before that, beta78 (the owner's recordings): views keep a still, whole title and switch; a page swipe changes the tab; drag to switch on the Glass bar and the switches; the Meniscus water drop; rolling numbers, fading pictures, lifting cards, drawn ticks; Folder backup's full-page folder choice. Before that, beta77: photo albums on the Files and Cloud sides, recognised on the phone (no AI service), with Move to album, Edit albums and Look-alikes. beta76 (the owner's beta log and screenshots): the crash when changing tabs with the Meniscus bar fixed, the Meniscus end tabs fixed, swiping between tabs and views everywhere, and a long random-walk test through the app. beta75: remote access is Tailscale (VPN networks) only, at the owner's word; your own tunnel, bore and the SSH tunnel are kept in `removed_features/remote-tunnels/`, privacy policy 2026-12-06.5. beta74 (step 4 of the owner's plan): the built-in SSH tunnel to the owner's own server (key in the Keystore, one restricted setup line, the server's fingerprint confirmed once), privacy policy 2026-12-06.4. beta73: tabs glide (a short move with depth and a crossfade) instead of sliding by side by side (owner: "it's linear"). beta72 (step 3 of the owner's plan): the Cloud's Upload opens PRISM's Files browser as a picker (Android's picker stays as From another app), Safe files play as "From the Safe" outside PRISM, and the cloud's log is tidied daily into one checked, encrypted summary (Cloud › Settings › Folder list). beta71 (step 2 of the owner's plan): browsers on Wi-Fi, the hotspot and VPNs open the hub over plain `http://` with no certificate warning and a "Not encrypted" note that suggests the app; tunnels stay `https://`; PRISM phones always use HTTPS with the pinned certificate; privacy policy 2026-12-06.3. beta70 (step 5 of the owner's plan, brought forward): You → Style, choices like themes for **Motion** (Classic, Playful, Calm, Crisp, Electric), **Icons** (PRISM or Phosphor Light, Regular, Bold, Fill, Duotone) and **Tab bar** (Glass or Meniscus); the defaults are beta69's. beta69 (step 1 of the owner's plan for what's left): broadcasts only for devices connected to the hub (no links or codes), the watch party plays live in the app and browsers (LIVE, the time, sound, full screen, leave), privacy policy 2026-12-06.2 (rooms). beta68: the QR scanner reads live from the camera (camera permission asked on first use, photo fallback; privacy policy 2026-12-06.1, the owner agreed). beta67: success, warning and error colours picked per theme so they read and stand out everywhere (the owner's Remote access screenshots), and error toasts readable on light toasts; the owner is testing before the first stable release. beta66: the theme picker as small chips, an opening for every theme in its colours and typeface, a logo rebuilt as clean geometry (sharp at any size), and the launch screen in the theme's colour; icons, the tab bar and motion move to beta67–69. beta65: round one of the owner's themes: nine new theme presets beside Light and Dark (exact colours from the owner's videos, fonts and surfaces per theme, a slowly moving backdrop), picked in You → Themes as a day theme and a night theme; icons, the Meniscus tab bar and motion follow in beta66–68. beta64: pages slide side by side, smoothly, instead of beta63's circle (the owner found it choppy and confusing); titles and switches in views stay still. beta63: one page motion everywhere (the new page opens as a circle from the tap; back closes it), on the owner's request after "everything fixed so far". beta62: Copy code on the pairing code window. beta61: Remote access sees a connected Tailscale (or other VPN) with the hub off and says so in green with Start hub; the tunnels say when the hub is off. beta60: the player's Next and 1x no longer shift after Next, and switching views and tabs no longer reloads the page (only the highlight moves), on the owner's recordings; the side turn and the slide into deeper pages stay. beta59: the owner's Hub redesign, round one: phones join one hub once and share with anyone in the room (Send with an explorer and live progress, Receive with +), Hub tab with state, connecting, devices and remote access, a Broadcast tab (Go live / Watch), a hub mark in the top bar, and notices at the top instead of pop-ups; the privacy policy update waits for the owner's OK. beta58: every code window has only Done. beta57: newly uploaded videos play without a restart, and an upright video after a wide one keeps its shape and turns the screen upright. beta56 fixes adding a folder to Folder backup (crash with Only while charging) and sends whole folders to the cloud from Files. beta55: files sent to PRISM ask in a pop-up first (no transfer codes, the owner's call), Receive's code can stop, the viewer code sheet is Done only, and button rows are even across the app. beta54 centres the web hub's tabs on phones (owner's screenshot). The owner moved on to the Hub: beta53 adds audio and subtitle choice in the web player, video-only broadcasts with files added on air, a Receive page in the web hub, an Exit for ended broadcasts, the phone layout of the web player and motion across the Hub. The owner tested beta51's swipe zones and asked that the zone light up only the first time (beta52). With a HyperOS 4 beta log the owner asked for full-screen swipe zones, progress while a cloud document opens, a Reconnect button, a phone-maker background guide and a status that notices the connection is back (beta51); the owner said that finishes the Cloud side. After beta49 the owner asked for the Library's video cards in Files and Cloud, and reported songs not streaming right after their upload (fixed in beta50). The owner confirmed beta48 (no bar flash when the video box closes); its beta log showed the Library crashing since beta47, fixed in beta49. The owner tested beta47: fine apart from the old mini bar flashing when the video box closed (fixed in beta48). The owner confirmed beta45's MKV jumping works. The owner tested beta37 and beta38: all good except the black video fixed in beta39. Branch `main` on `nostafobic-dev/PRISM` (all work moved there on 2026-12-03). Everything is pushed.

## Done (by version)

| Version | What |
|---|---|
| beta05 | Owner's reliability brief: lighter tabs, download notification, covers, certificate guidance, opt-in fast transfer, optimized APK |
| beta06 | Screen sharing in Broadcast, rebuilt web and app players, liquid press and haptics |
| beta07 | PRISM Cloud on the user's own Telegram (TDLib), Vault removed, the Safe, camera-roll backup, remote access (Tailscale, own tunnel, bore), privacy policy |
| beta08 | New look (warm paper, white cards, black pills, light/dark), motion, the owner's new 2D logo and app icon, press shade fix |
| beta09 | Four sides (Media, Hub, Cloud, Files), profile button, welcome tour, Files side (categories, starred, search, large files, duplicates, app backup), folder backup, Telegram sign-in fixes, passphrase once per phone, PRISM pull instead of stretch |
| beta10 | Watch a friend's broadcast in the app (files + live screen), installer for .apk/.apks/.xapk, audio and subtitle tracks, leaner web hub, transfer-code fix, 30 s codes, code boxes + copy buttons, no hold-to-copy |
| rc1 | Release candidate: R8 shrinking and resource shrinking, startup profile (owner's item 13) |
| beta98 | Owner's list, batch 5: Motion style on every tab tap, morphing icon tile, notices from the top, compact asks |
| beta97 | Owner's list, batch 4: Open with PRISM, Upload to PRISM Cloud, folder twins moved in, starred folders, clock scheduler |
| beta96 | Owner's list, batch 3: upload resume, grouped transfers, speed limit shown, apps in Upload, ask before download, free up space |
| beta95 | Owner's list, batch 2: minimize polish, upright swipes, rotate lock side, cloud Continue watching, subtitles |
| beta94 | Owner's list, batch 1: group select-all, Library delete, live web theme, refresh taps, sharper previews, Clipboard in Share, player fixes |
| beta93 | Clean-up before stable: Wi-Fi Direct to removed_features/, dead code and unused libraries out; code map docs/SKELETON.md |
| beta92 | Continue watching: bigger cards (play button, time left), no band |
| beta91 | Continue watching band (replaced in beta92), Group series in Files/Cloud, sharper previews, transfer ring, texts/broadcasts announced, Saved · Open, Retry, share sheet, themed web pages; seek previews removed |
| beta90 | Up next between videos (5 s countdown), seek previews (removed in beta91) |
| beta89 | Seamless minimize/open, resume + audio/speed memory, Continue watching, pop-up buttons, PRISM spinner, reopen on last tab; Meniscus colours, pop-ups from the tap, skeletons, easing progress |
| beta88 | Move to/from the Safe, folders into the Safe, one-tap Allow for the background, subtitles fixed (default mark, pictures), Safe transfers finish on lock |
| beta87 | The app icon with Day / Night: asked on a tap, Auto asks to follow, You › App icon switch |
| beta86 | Signal's icon (midnight, orange mark) and orange beacon intro |
| beta85 | Theme app icons: offered on theme pick, You › App icon, Restore default |
| beta84 | Speed and time left in Share, the Glass tab bar's zoom while swiping |
| beta83 | Browser sending without the integrity wait, 8 MiB pieces, faster SHA-256, sender's live progress |
| beta82 | No warning without http://: apps say hello, browsers get http://, Browser setup switch for https |
| beta81 | Remote access: a note for 1.1.1.1 and other VPNs for the internet |
| beta80 | Error colours and toasts per theme, buttons by action (marker links, chips), Use PIN instead, cloud start over, Previous after the time |
| beta79 | Smooth Meniscus drop, Dark intro, theme-tone cards, four button kinds, subtitle lift and Previous, exact Duplicates, albums: Documents, Sort again, folders, background |
| beta78 | Still view header, swipe = tab, drag the bars and switches, Meniscus drop, motion polish, full-page backup folder |
| beta77 | Photo albums on Files and Cloud (on-phone image model), Move to album, Edit albums, Look-alikes; privacy policy 2026-12-06.6 |
| beta76 | Tab-change crash and Meniscus end tabs fixed; swipe between tabs and views |
| beta75 | Remote access is Tailscale only; the tunnels moved to removed_features/; privacy policy 2026-12-06.5 |
| beta74 | Built-in SSH tunnel to your own server; privacy policy 2026-12-06.4 |
| beta73 | Tabs glide instead of sliding side by side |
| beta72 | Cloud Upload opens the Files browser; Safe names hidden from the media notification; the cloud log tidied into checkpoints |
| beta71 | Browsers on local networks over plain HTTP with a warning; tunnels and apps stay HTTPS; privacy policy 2026-12-06.3 |
| beta70 | You → Style: Motion, Icons and Tab bar options (Phosphor icons, Meniscus bar, five motion characters) |
| beta69 | Connect first, then watch; live watch party (app and web); privacy policy for hub rooms |
| beta68 | Live QR scanner (camera permission, privacy policy 2026-12-06.1) |
| beta67 | Status colours per theme (green/amber/red that read in every theme); readable error toasts |
| beta66 | Compact theme picker; an opening per theme; sharp logo geometry; launch screen in the theme's colour |
| beta65 | Themes, round one: nine new presets (colours, fonts, surfaces, moving backdrop), gallery with a day and a night theme |
| beta64 | Pages slide side by side, smoothly; titles and switches in views stay still |
| beta63 | One page motion everywhere: open from the tap, close going back |
| beta62 | Copy code on the pairing code window |
| beta61 | Remote access sees VPNs with the hub off; tunnel notes |
| beta60 | Steady player buttons after Next; views and tabs switch without reloading |
| beta59 | Hub redesign: one room, anyone to anyone; Hub, Share, Broadcast tabs; hub mark; notices at the top |
| beta58 | Code windows (pairing, viewer) have only Done |
| beta57 | New uploads stream at once; upright video after a wide one keeps its shape |
| beta56 | Folder backup no longer crashes when a folder is added; Files sends whole folders to the cloud |
| beta55 | Pop-up before receiving files (no transfer codes); Receive's code can stop; viewer code sheet Done only; even button rows; web Send row fits |
| beta54 | Web hub tabs evenly spread with centred names on phones |
| beta53 | Web player: audio language and subtitles prepared by the host phone, play button in the middle on phones; broadcasts take videos only and more can be added on air; web hub Receive page; Exit instead of a Try again loop; Hub motion; whole tap rings in sheets; drawn checks |
| beta52 | Full-screen swipe zones show the first time only; no zone lights up on later swipes |
| beta51 | Full-screen swipe zones (left brightness, right volume, middle minimizes); a cloud document's progress on its row while it opens; Reconnect button; phone-maker background guide (no new permission); Phone paused status and faster reconnects |
| beta50 | Video cards two to a row in Files and Cloud; cloud Photos and Videos apart, no Backups tile; songs stream right after upload; files with no useful type sorted by name |
| beta49 | The Library opens again (a grouping pattern Android refused) |
| beta48 | Closing the floating video box no longer flashes the old mini bar |
| beta47 | Lock toggles with a tap and its slider answers; floating video box (YouTube-like) with shrink/grow; Library video grid with series grouped; refined player motion |
| beta46 | Swipe to unlock with a progress line while locked; rotate lock |
| beta45 | MKVs with a length but no usable index jump (searched by time); Fix tries three ways and logs why |
| beta44 | Videos without an index: downloads get one, the player explains and fixes old ones |
| beta43 | Plain white subtitles, swipe to seek, lock; folder backup at the top of the cloud; song covers in the cloud explorer, mini player and Up next |
| beta42 | Long titles (Facebook) keep ".mp4"/".mkv"; names under 255 bytes; transfer shutdown can't crash on a connection ending at the same time |
| beta41 | Portrait: "10 seconds" takes the skip button's place while it shows (owner's choice); taps add up |
| beta40 | Portrait: "10 seconds" under the skip button, not over it |
| beta39 | The video's picture always on the visible player (full or mini), handed back when one closes |
| beta38 | A video opens on the video screen straight away, whatever played before (the player's stale tracks ignored) |
| beta37 | Shadow corners kept round while fading; seek bar follows the finger; videos open in the video layout; YouTube read in-process (NewPipe Extractor, yt-dlp fallback); four pieces at once |
| beta36 | Faster Analyze and download: yt-dlp cache kept, downloads reuse the analysis, engine warmed, one analysis per link |
| beta35 | Cloud videos play (playing stream never dropped); songs start sooner; the Analyze light stays inside its card |
| beta34 | The Cloud Explorer is the Files explorer (shared `Explorer.kt`): same home layout, chips, rows, selection, menus, picker; cloud-only Upload here, Save, Share |
| beta33 | Cloud videos stream too (16 MB ahead), queued with the list's videos |
| beta32 | Cloud songs stream (1 MB at a time, decrypted in memory), the folder is the queue, the next song is fetched ahead |
| beta31 | The Safe keeps its PIN: lock type per keychain, learned from the code that opens it |
| beta30 | Password hint plainer: no key icon or green panel, hint still green |
| beta29 | Telegram password hint on its own green line |
| beta28 | Phone sign-in works after the QR code; a session ended from Telegram is noticed (Signed out step with Log in and a 15 s ring); red mark with a short reason on the account photo; quiet cloud and phone check during the opening |
| beta27 | Player black picture fixed (one shared connection); feedback for every action (rings, flying icons, toast marks, list animations); Cloud Explorer + Places; no Phone tab on Cloud; transfers only in Backup |
| beta26 | Built-in picture viewer (grow from tile, swipe, zoom, swipe down); grid hit-test fix; Files media in PRISM's player; spectrum switch and Smoothness removed; lighter pull; no @ |
| beta25 | Cloud home = folders; no ⋯ (hold to select everywhere, small menus); Google Photos-style grid with drag-select; open-from-tile animation; newest first; folder backup replaces camera roll; button borders; top-bar theme switch |
| beta24 | Hold-only sides (tap reminds to hold, always-Hub bug gone), precise piece hit test, three quicker refresh beats, guide updated |
| beta23 | The sides menu as a live logo: curved unfold, slide-to-pick with the held finger, drift and lean, drag to zoom back in real time |
| beta22 | Pixel-style fingerprint; tile-less logo with a grey current side and icons inside the menu pieces; vibration in time with motion (You → Vibration); hold to select files with move, copy, ZIP, to the Safe |
| beta21 | Safe fits without scrolling, settings behind a gear, fingerprint only; logo shows the side (tap, hold zoom, refresh beat); app lock timer; country list; mini player, video in its own shape, Library video/audio only |
| beta20 | The Safe's own number pad and Gboard-style keyboard; warning for other companies' keyboards |
| beta19 | Delete the Safe, even while locked, without touching the main cloud |
| beta18 | Uploads skip files whose content is already in the cloud (size, then SHA-256) |
| beta17 | Downloads of files uploaded since beta14 fixed (temporary message ids saved as locations); saved lists repair themselves |
| beta16 | Cloud downloads keep going when the screen is left; missing parts explained; no more half-taken-back uploads; previews three at a time |
| beta15 | Cloud start fixed at the root (wait for Telegram's connection, load and open the channel, no false empty, no second channel); beta log for test builds |
| beta14 | About a third as many Telegram messages per upload: entry in the file's caption, previews in packs of ten, self-adjusting gap (N-49) |
| beta13 | "Couldn't read your cloud's key" on every other start (owner's screenshot) |
| beta12 | The Safe and app-lock crash from the owner's error report: `USE_BIOMETRIC` was never declared |
| beta11 | The owner's 14-item bugs list: Send/Receive phone to phone with QR codes (Nearby dropped), Clipboard tab, no-Wi-Fi card with a hotspot shortcut, Safe PIN or password, app lock, Safe/cloud crash fixes and a local error report, Telegram flood waits, stop and duplicate skipping, logo side switching, pull to refresh, Cloud kinds and backed-up marks, backup tab live only, player fixes |

Details: `CHANGELOG.md` (user-facing, with a **Test this** list per version) and `docs/DECISIONS.md` (why, N-29 to N-56).

## Left: the owner's plan (2026-12-06), one beta each

1. ✅ beta69: live watch party, connect first then watch, privacy policy.
2. ✅ beta71: **HTTP for browsers:** browsers on Wi-Fi, hotspot and Tailscale use plain HTTP, with a warning that suggests the app; public tunnels keep HTTPS for browsers; app-to-app stays HTTPS (pinned). Privacy policy update (the owner agreed).
3. ✅ beta72: **Cloud merge:** the Cloud side shows only the cloud (uploads from Files' "Upload to Cloud" and an Upload button); Safe file names hidden in the media notification; the cloud log compacted over time.
4. ✅ beta74: **Built-in SSH tunnel**, only if it can be seamless. Removed again in beta75 with the other tunnels (owner); kept in `removed_features/remote-tunnels/`.
5. ✅ beta70: You → Style (Motion, Icons, Tab bar).
6. **At release:** TDLib built from Telegram's official source (GitHub Actions) in place of the JitPack prebuild; release signing with the owner's own key (never in the repo).

## Bucket list (owner liked these, 2026-12-06)

Not scheduled; after the plan's steps unless the owner picks one sooner.

1. **Meniscus ball in each tab's colour:** the ball blends to the tab's accent as it rolls.
2. **More from the owner's motion video:** menus and pop-ups grow from the button that opened them; rolling digits for numbers that change; loading skeletons shaped like the content; a progress bar that speeds up near the end (drawn from real progress, never finishing early).
3. ~~One-tap "let PRISM run in the background"~~: done in beta88 (N-198).

Items 1 and 2: done in beta89 (the ball takes each theme's own colours per tab).

4. ~~**Split the biggest files**~~: done 2026-12-12 (N-265; `CloudScreen.kt` into 12 files, `cloud/Cloud.kt` into 11, mapped in `docs/SKELETON.md` › 4; phone test with the next release candidate). The owner's note (2026-12-11, for later, in a session of its own): `CloudScreen.kt` (about 2,700 lines) and `cloud/Cloud.kt` (about 2,450) into files of a few hundred lines, one part each (for example the Backup list, the Upload picker, Cloud settings, sign-in; the transfer engine, the Safe, sharing), each with a header saying what it covers, mapped in `docs/SKELETON.md`. No behaviour change; tested on the phone with the next release candidate.

5. **People (face recognition), like Google Photos** (owner, 2026-12-15: "keep people recognition feature in the bucket list along with those 15 questions, it's a big implementation, and it needs time"): a People section in Albums, name a person, see their photos at once. The proposal (on-device BlazeFace + SFace, Apache-2.0, ~+11 MB), the **15 questions still to answer** and the parts are in `docs/NEXT_SESSION.md` › Face recognition plan; decision record N-309 (4). Not before 2.0.0 stable.

6. **PRISM's assistant character, for 2.1.0** (owner, 2026-12-17, with the 2.0.1 list, item 12: "a small interactive character which will manage all the tasks, show every report and suggest tips. It'll replace previous all indicators and progress bars … interactive and friendly … needs so much testing, specially … it won't take much resources (cpu/ram) and works perfectly in every device. Keep it in the bucket list. We'll implement the assistant character in 2.1.0"). 2.0.1 builds the parts it would take over (one progress icon and window, the Hub mark's activity, tips), so the character can later wear them. Plan: `docs/NEXT_SESSION.md` › 2.0.1 plan.

7. **Remove the bubble effect from buttons and notifications** (owner, 2026-12-19, with the answers to the rc3 bug list: "need to remove the bubble effect from buttons and notifications, actually, need to remove it entirely. Expect a prompt from me in the next sessions before building the final apk, keep it on the bucket list."): wait for the owner's prompt; it comes before the final 2.1.0 APK (N-332). **Buttons done** (2026-12-20, session `01U8AQVctq`, N-340: the owner's prompt, Material geometry × frosted glass); **Effects done** (2026-12-20, session `01U8AQVkjH`, N-341: You → Style → Effects, Auto, High, Balanced, Basic) and built into 2.1.0-rc5 (356). **Again after rc7** (2026-12-20, session `011tLBP4V54pvofYEwbih3g2`, N-349: the owner still felt a bubble; the light round the ends, the main action's shine and shadow and the switch's liquid knob went) in 2.1.0-rc8 (359). **The squish of cards and rows went too** (2026-12-20, N-350, in 2.1.0-rc9), **and the notifications' bounce** (2026-12-21, N-351: the drop-in, the new-message pop, the task pop-up's grow; not built yet).

## Left: limits in what's built

1. **Phone-to-phone sending runs in the app, not a service.** A long transfer continues while PRISM is in the background, but Android may stop it if the phone is short of memory; keep PRISM open for big files.
2. **The Wi-Fi Direct code** (`NearbyLinks`, `NativeLink`, `LinkReceiver`, `LinkPanel`) moved to `removed_features/wifi-direct/` before the stable release (owner, 2026-12-08, N-218), with notes to restore it.
3. Optional, not planned: streaming large encrypted cloud videos without a full download.

## After the stable release

The open-source release (phase 5), then desktop (deferred), then new features step by step. See `docs/FUTURE.md`.

## Confirmed on the owner's phone

- **beta15:** the cloud opens on every start ("couldn't read your cloud's key" is gone), 2026-12-04.

## Not yet tested on a real phone

Everything below was built and tested on the JVM/Robolectric and, for the web pages, in headless Chromium. None of it has run on a phone yet:

- **beta85:** icon changes on the owner's launcher (HyperOS): how fast the icon updates, whether the home-screen icon stays; the update keeping the old home-screen icon; notifications opening PRISM.
- **beta84:** how the tab bar's zoom feels on a phone (60/120 Hz), the speed line during a real transfer.
- **beta83:** the speed of a big browser → phone transfer on a real phone (owner saw about 10 MB/s in beta82), the page's SHA-256 speed in a phone browser.
- **beta82:** Brave, Chrome, Firefox and Samsung Internet with the address typed without http:// (each falls back on its own); two phones on beta82 joining, sending and watching; Browser setup's switch on a computer with the certificate installed.
- **beta81:** the VPN notes with real VPN apps (1.1.1.1, a privacy VPN, Tailscale, ZeroTier, WireGuard) on a phone; that Android reports their routes as expected.
- **beta80:** the cloud's start over against a real Telegram account (deleting and renaming the channel, the new cloud on this and another phone); the Safe's PIN switch on a second phone; the marker links and chips in every theme on a real screen.
- **beta79:** the Meniscus drop's smoothness at 60/120 Hz; the real model on documents and cards; the background job sorting new photos while PRISM is closed (Android decides when it runs); subtitles with the controls on a real video; Cloud → Duplicates on a real cloud.
- **beta78:** the motion on a real phone: the views' still header, swipes, dragging the bars and switches, the Meniscus drop at 60/120 Hz, rolling numbers during a long sort, the full-page folder choice.
- **beta77:** photo albums with the real image model (only a phone can run it): which photos land in the wrong album, how fast it sorts, warmth; Look-alikes on real bursts; the cloud's albums from real previews.
- **beta76:** the crash fix on the owner's phone (switch sides, tap tabs at once), the Meniscus end tabs in a few themes, swiping on real touch (feel, the rubber band, no clash with sliders, horizontal lists or Android's back gesture at the screen edges).
- **beta75:** Remote access with Tailscale only on the phone, and the leftovers of beta74's tunnels gone.
- **beta74 (removed in beta75):** the SSH tunnel against a real server (Keystore signing on the phone, the fingerprint dialog, the public port, reconnecting after a network change, the refused-key and refused-port messages).
- **beta73:** the tab glide on the phone (smoothness at 60/120 Hz, each motion style, no double image).
- **beta72:** the Upload picker on a real phone (picking, holding a folder, From another app, landing in the right folder), the notification, lock screen and Bluetooth while a Safe song and video play, and a tidy on the owner's real channel (Tidy now, then a second phone opening the cloud and seeing later changes).
- **beta71 (plain HTTP for browsers):** a real browser on another device over `http://` (no warning page, the note, pairing, sending both ways, Copy), a phone camera scanning the pairing QR, a second PRISM phone joining by QR (still HTTPS), Tailscale's `http://100.…` address, a bore tunnel staying `https://`, and browsers that cached beta70's permanent redirect.
- **beta70 (You → Style):** each motion style's feel on the phone (presses, pages, tabs, lists arriving), the Phosphor icons across the app, the Meniscus bar (tap, drag, ticks, the gap round the ball, pages clear of it) in light, dark and coloured themes, the choices kept after a restart.
- **beta69:** watching on a second phone joined to the hub (Broadcast › Watch), the watch party following the host on phones and in browsers (sync, pause, jumps, being brought back from your own playback), "Tap for sound" in browsers, removed and disconnected viewers.
- **beta68 (live QR scanner):** the camera preview itself (Robolectric has no camera; the tests read codes from generated camera frames and check the screen's states). To try: allow the camera on first open; scan another phone's pairing code (Hub → Share) and a broadcast code (Watch) and see it lock on at once with a green frame and a tick; a code on a phone in dark mode (light on dark); the torch in a dark room; **Use a screenshot**; ✕ turns the camera off; with the camera permission taken back, the camera-app photo still works. The owner had no phone to hand on 2026-12-06 and asked to assume it works until then.
- **beta67:** the new success, warning and error colours on the phone in every theme (Remote access's green line, a warning, an error, the Delete button), and error toasts on Kiln, Polar, Afterhours and Voltage.
- **beta66:** each theme's opening on the phone (smoothness, a crisp logo), no paper or black flash before a coloured opening (Android 13+, from the second launch after a theme change), Auto following the phone's dark mode at launch, the compact theme picker, the regenerated launcher icon.
- **beta47:** the hand-over when the player shrinks into the floating video box (two screens meet there), the video inside the box, minimizing from full screen.
- **beta11:** everything in its Test this list, above all: Send/Receive between two phones (QR scan, typed address with fingerprint, hotspot), the Safe with a PIN and after a restart, the app lock, Telegram flood waits during a big upload, stopping camera backup, full screen with auto-rotate off.
- **beta10:** two-phone watching (files and live screen with sound); installs from Files and Cloud (.apk, .apks, .xapk with OBB); audio/subtitle switching and loading an .srt; the transfer code countdown; copy-and-paste codes; the web hub's four tabs and subtitles menu.
- **beta09:** the four sides and side turn; the top-of-page pull; Telegram sign-in from scratch; no passphrase after restart; the Safe opening with fingerprint/face/screen lock; Phone → Cloud upload; cloud Search; folder backup; Files → Browse, Clean (large files, duplicates), Apps backup; the hub's custom port.
- **Earlier:** large Telegram uploads/downloads; camera backup starting on its own; Tailscale and bore.pub; screen sharing with sound; the broadcast player in Safari/Firefox; fast phone-to-phone transfer; the player in light and dark; the new app icon on the launcher.

The steps are in each version's **Test this** list in `CHANGELOG.md`.

## What lives where

- **GitHub** (`nostafobic-dev/PRISM`, branch `main`): all source, assets (fonts, yt-dlp, web pages, icons), the logo source and its scripts (`tools/logo/`), tests, docs, the build scripts, and the deliberate public debug key `app/debug.keystore`.
- **Not on GitHub, on purpose:** `reference/` (the old V1.2.0 source; only in the owner's zips), release keys (none exist yet), `local.properties` (machine paths; optional Telegram app ID). Built APKs are not committed; rebuild them from the source.
