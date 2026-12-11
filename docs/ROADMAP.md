# PRISM rebuild roadmap

> **Next phases** (UI/UX, motion, optimization, open source, desktop, WAN) are in [FUTURE.md](FUTURE.md).

## 2.0.0-rc1: release candidate (the owner's item 13)

| # | Item | Status |
|---|---|---|
| 1 | R8 shrinking and resource shrinking on (names kept), keep rules for code reached by name | ✅ build + APK checked (TDLib's 3,174 TdApi classes, yt-dlp, Jackson, Rhino, LiteRT, NewPipe's protos and every manifest component present; arm64 77 MB, was 90) + test (`Rc1Test` guards the settings and rules); needs the phone (N-241) |
| 2 | Startup profile for PRISM's interface (merged with the libraries' profiles) | ✅ build (4,160 profile entries for PRISM's code in the APK's profile) + test (`Rc1Test`); needs the phone a day after installing (N-241) |

## 2.0.0-beta98: the owner's list before stable, batch 5 (design)

| # | Item | Status |
|---|---|---|
| 1 | Tab taps follow the Motion style (Glass pill edges and zoom, icon pops, Meniscus, segmented switches) | ✅ code + test (`Beta98Test`: the edges per style, Classic unchanged) (N-238) |
| 2 | The Day/Night icon question: one morphing tile, no emoji | ✅ code + test (`Beta98Test`: no ☀ or ☾, screenshot) (N-239) |
| 3 | Toasts as glass cards from the top, stacked; compact asks for incoming files, texts and live | ✅ code + test (`Beta98Test`, `Beta59Test`: at the top, newest first, swipe away; the ask's Decline/Accept) (N-240) |

## 2.0.0-beta97: the owner's list before stable, batch 4 (new features)

| # | Item | Status |
|---|---|---|
| 1 | Open with PRISM (videos, songs, pictures); Upload to PRISM Cloud in the share sheet | ✅ code + test (`Beta97Test`: the filters resolve, PDFs don't, raw paths and PRISM's own files refused) (N-235) |
| 2 | A folder's files already in the cloud: asked, moved in | ✅ code + test (`Beta97Test`: found with where it is, moved, only the new file sent) (N-236) |
| 3 | Starred folders on Files and Cloud | ✅ code + test (`Beta97Test`: stars kept) (N-236) |
| 4 | Pick a download time within 72 h on a clock | ✅ code + test (`Beta97Test`: limits, day names, taps on the dial, screenshot) (N-237) |

## 2.0.0-beta96: the owner's list before stable, batch 3 (cloud transfers)

| # | Item | Status |
|---|---|---|
| 1 | Uploads carry on after PRISM was closed (journal per upload, part-level resume, broken parts deleted) | ✅ code + test (`Beta96EngineTest`: cut after 3 parts → goes on from the 4th, reads back whole; abandoned parts deleted; a changed file starts over) (N-231) |
| 2 | Telegram's speed limit shown; notification speed/time left; Back up now ignores the charger; stale notice cleared | ✅ code + test (`Beta56Test`: Back up now not held by the charger) (N-231) |
| 3 | Backup: every transfer, grouped, Retry all | ✅ code + test (`Beta96Test`: all rows listed, screenshot) (N-232) |
| 4 | Upload → Installed apps; ask before downloading a file PRISM can't show | ✅ code; needs the phone (N-233) |
| 5 | Free up space, Bring back, delete this phone's backups | ✅ code + test (`Beta96Test`: exact copies only, hidden and Android/ left out, kept for Bring back; this phone's backups only, a folder as one) (N-234) |

## 2.0.0-beta95: the owner's list before stable, batch 2 (player)

| # | Item | Status |
|---|---|---|
| 1 | Minimize from full screen: still over the turn, box unseen until it lands | ✅ code + test (`Beta89Test` still green); needs the phone (rotation, surfaces) (N-228) |
| 2 | Brightness/volume swipes upright (thirds, middle minimizes) | ✅ code + test (`Beta95Test`) (N-228) |
| 3 | Rotate lock keeps full screen's side; Continue watching for cloud videos | ✅ code + test (`Beta95Test`) (N-229) |
| 4 | Subtitles: yt-dlp fallback for empty or failing subtitle addresses; a loaded file's track chosen | ✅ code + test (`Beta95Test`: empty VTT counts as none); YouTube itself needs the phone (N-230) |

## 2.0.0-beta94: the owner's list before stable, batch 1 (fixes)

| # | Item | Status |
|---|---|---|
| 1 | Select all inside a group picks only that group; group cards selectable (Files, Cloud, Library) | ✅ code; needs the phone (the screens' selection needs real files) (N-220) |
| 2 | Library: hold to select, Share and Delete | ✅ code (N-220) |
| 3 | Web pages show the phone's theme of now and restyle live (`X-Prism-Theme`, `theme.js`) | ✅ code + test (`Beta94HubTest`, `Beta91Test`); `theme.js` checked in Chromium (N-221) |
| 4 | Pull to refresh doesn't block taps; two turns | ✅ code + test (`Beta94Test`: a row tapped mid-refresh; fails on beta93's code) (N-222) |
| 5 | Files previews from the picture itself, 480 px short side | ✅ code + test (`Beta94Test`) (N-223) |
| 6 | Cloud Duplicates → `removed_features/cloud-duplicates/`; Meniscus all accent | ✅ code + test (`Beta89Test`) (N-224) |
| 7 | Clipboard in Share; Glass tab bar keeps icons whole | ✅ code + test (`Beta94Test`, `DestinationTest`) (N-225) |
| 8 | Sleep timer marked, play/pause after seeking, player overlays in the theme's colour | ✅ code + test (`Beta94Test`: sleep choice) (N-226) |
| 9 | Cloud Save skips a file already on the phone; Backup complete notice; notifications asked at first launch | ✅ code + test (`Beta94Test`: the notice) (N-227) |

## 2.0.0-beta93: clean-up before the stable release

| # | Item | Status |
|---|---|---|
| 1 | Wi-Fi Direct + Fast transfer → `removed_features/wifi-direct/` (code, tests, hub hooks, setting, J-PAKE helpers, `CHANGE_WIFI_STATE`, the `wifi.direct` feature line) | ✅ code; suite green without their tests (N-218) |
| 2 | Dead code (R8 `-printusage`, resource scan), two unused libraries and unread APK data removed | ✅ code + full suite (N-218) |
| 3 | Leftovers: the converter note in Media → Settings, `CameraBackup.permissions`, `PrismColors.Violet`, README and ARCHITECTURE listings | ✅ code + full suite |
| 4 | `docs/SKELETON.md`: files per side and tab, cross-side links, symptom → files, tests per side | ✅ docs (N-219) |

## 2.0.0-beta92: bigger Continue watching cards

| # | Item | Status |
|---|---|---|
| 1 | Continue watching: no band, bigger cards with a play button, thicker bar and time left (`ContinueCard`) | ✅ code + test (`Beta91Test`: no background at the edges, 280 dp cards, "23 min left", next card past the edge, screenshot) (N-217) |

## 2.0.0-beta91: the owner's last test before stable

| # | Item | Status |
|---|---|---|
| 1 | Seek previews removed; Continue watching as an edge-to-edge tinted band | ✅ code + test (`Beta91Test`: band reaches both edges, cards past the margin, screenshot) (N-210) |
| 2 | Group series in Files and Cloud videos; Player memory in Files → Settings; Apps' system switch removed | ✅ code; grouping uses the Library's tested `VideoGroups` (N-211) |
| 3 | Sharper previews: phone 420 px, cloud 720 px, sharp previews kept on view | ✅ code + test (`Beta91Test`: sizes, 4000×3000 → 720×540) (N-212) |
| 4 | Back up now says what happened | ✅ code; needs a phone with camera backup on |
| 5 | Transfer ring, texts and broadcasts announced, Saved to Received · Open, Retry | ✅ code + test (`Beta91Test`: totals, ring and tap, notices in PRISM and as notifications, Copy, hub phone hears texts, saved notice, retry) (N-213) |
| 6 | Send with PRISM Hub (share sheet) | ✅ code + test (`Beta91ShareSheetTest`: another app's file sent, PRISM's own and raw paths refused) (N-216) |
| 7 | Web pages in the phone's day/night themes, PRISM spinner, ±10 s that turn and count | ✅ code + test (`Beta91Test`, `Beta91HubTest`: CSS per mode, fonts served, nothing else); checked in Chromium in light and dark (N-214, N-215) |

## 2.0.0-beta90: Up next and seek previews

| # | Item | Status |
|---|---|---|
| 1 | Up next between videos: pause at the end, 5 s countdown in the service, Play now / Cancel (`UpNext`) | ✅ code + test (`Beta90Test`: real playlist counts down, cancels, moves on; songs go straight on; the card) (N-208) |
| 2 | Seek previews above the seek bar and in the swipe readout (`SeekPreviews`) | ✅ code + test (`Beta90Test`: picture above the time, 2 s steps; phone files only); real frames need a phone (N-209) |

## 2.0.0-beta89: motion, a seamless player, and what the player remembers

| # | Item | Status |
|---|---|---|
| 1 | Meniscus ball in each tab's theme colour (`meniscusColours`), blended as it rolls | ✅ code + test (`Beta89Test`, `Beta78Test` updated, screenshot) |
| 2 | Dialogs and menus grow from the tap (`TapOrigin`) | ✅ code + test (`Beta89Test`, screenshots) |
| 3 | Loading skeletons (`Skeleton.kt`) in Files, Apps, Large files, Search, Library, Cloud folders; progress bars ease near the end, never ahead (`progressSpring`) | ✅ code + test (`Beta89Test`: same height as the row, left-to-right sweep, progress timing) |
| 4 | Seamless minimize/open: see-through player while shrinking/growing, upright before shrinking, full-screen pull, carried frame (`VideoHandoff`), drag the box up to open | ✅ code + test (`Beta89Test`: order upright → see-through → minimize, page shows, grow then settled); drag-up and the carried frame need a phone (N-200) |
| 5 | Resume with Start over chip, audio track per video + language, speed per video, repeat/shuffle kept (`PlaybackMemory`) | ✅ code + test (`Beta89Test`: a real MKV with two audio tracks resumes at 40 s in Hindi at 1.5×) (N-201, N-202) |
| 6 | PRISM-mark spinner | ✅ code + test (screenshot) (N-203) |
| 7 | Continue watching + watched bars; Forget what you watched; policy 2026-12-07.4 | ✅ code + test (screenshot) (N-204) |
| 8 | Pop-up window buttons (Previous, Play/Pause, Next, white) | ✅ code + test (icons white); the window itself needs a phone (N-205) |
| 9 | Reopen on the last tab within six hours (`LastPlace`) | ✅ code + test (N-206) |

## 2.0.0-beta88: the Safe's moves and folders, one-tap background, subtitles

| # | Item | Status |
|---|---|---|
| 1 | Cloud Explorer → More → Move to the Safe / Move to the cloud: folder picker in the other space, explanation first, download + upload with the other key, original deleted after; rows on Backup | ✅ code + test (`Beta88Test`: moves both ways, a failure keeps the original, the flow's dialogs, screenshots) (N-196) |
| 2 | The Safe's Add here: PRISM's Files browser with whole folders, Copy or Move | ✅ code + test (`Beta88Test`: a folder with sub-folders moved in, originals gone, hidden files kept) (N-197) |
| 3 | Safe transfers finish when the Safe locks, then the key is wiped (was: carried on with a wiped key) | ✅ code + test (`Beta88Test`: lock mid-move, all stored with the real key, key zeroed after) (N-196) |
| 4 | Allow in the background guide: Android's REQUEST_IGNORE_BATTERY_OPTIMIZATIONS question; privacy policy 2026-12-07.3 | ✅ code + test (`Beta88Test`, screenshot) (N-198) |
| 5 | Subtitles on without the file's "default" mark (phone's language or last pick, else the first track), Off remembered; picture subtitles drawn | ✅ code + test (`Beta88Test`: real MKVs through PRISM's player setup, picture cue placement, screenshot) (N-199) |

## 2.0.0-beta87: the app icon and Day / Night

| # | Item | Status |
|---|---|---|
| 1 | Day/Night tap asks for the shown theme's icon (with Do this every time); Auto asks once to follow; You › App icon › Change with day and night | ✅ code + test (`Beta87Test`, screenshots) (N-195) |

## 2.0.0-beta86: Signal's icon and intro in its orange

| # | Item | Status |
|---|---|---|
| 1 | Signal's icon: midnight tile, orange mark (`tools/logo/icons.py`); its intro an orange beacon | ✅ code + test (`Beta86Test`: icon and intro pixels, screenshots) (N-194) |

## 2.0.0-beta85: theme-matching app icons

| # | Item | Status |
|---|---|---|
| 1 | Ten theme icons generated from the intros (`tools/logo/icons.py`); Light is the default | ✅ code + test (`Beta85Test`, the real adaptive icons drawn) (N-193) |
| 2 | Launcher aliases per icon; the real activity renamed `PrismActivity`, `.MainActivity` kept as the default alias | ✅ code + test (`Beta85Test`, aliases resolve to `PrismActivity`) (N-193) |
| 3 | Offered on theme pick (Keep current / Change icon), You › App icon picker, Restore default icon | ✅ code + test (`Beta85Test`, the whole flow, screenshots) (N-193) |

## 2.0.0-beta84: speed in the app, the tab bar's zoom

| # | Item | Status |
|---|---|---|
| 1 | Share › Send and Receive: speed and time left under each bar (`TransferMeter`, `TransferRateNote`) | ✅ code + test (`Beta84Test`) (N-191) |
| 2 | Glass tab bar: the pill zooms past the bar while dragging, shrinks back on release; bar glass in its own layer | ✅ code + test (`Beta84Test`, pixels above the bar) (N-192) |

## 2.0.0-beta83: faster browser → phone sending, the sender's progress

| # | Item | Status |
|---|---|---|
| 1 | Offer at once; SHA-256 in the background beside the upload; hub hashes pieces as they arrive (no re-read); 8 MiB pieces | ✅ code + test (`Beta83Test`; `tools/hub/send-check.mjs` in Chromium) (N-190) |
| 2 | Faster JS SHA-256 (int32 locals, whole blocks in one loop): 33 → 141 MB/s in V8 | ✅ checked against Node's SHA-256 on awkward sizes (N-190) |
| 3 | Sender's live progress: bar, sent, speed, time left, "Checking the file" | ✅ code + test (`send-check.mjs`, screenshot) (N-190) |

## 2.0.0-beta82: no certificate warning when the address is typed without http://

| # | Item | Status |
|---|---|---|
| 1 | PRISM apps say a fixed hello before TLS; browsers' TLS turned away (TLS alert) so they fall back to http://; loopback says where to go | ✅ code + test (`Beta82Test`, real TLS and raw sockets; all TestHub tests now connect with the hello) (N-189) |
| 2 | Browser setup › Let browsers use https:// (off by default) | ✅ code + test (`Beta82Test`) (N-189) |

## 2.0.0-beta81: a note for non-private VPNs

| # | Item | Status |
|---|---|---|
| 1 | Remote access tells 1.1.1.1 (Cloudflare address) and VPNs that carry all traffic (default route) from private networks; notes, no address for 1.1.1.1 | ✅ code + test (`Beta81Test`) (N-188) |

## 2.0.0-beta80: the owner's beta79 screenshots

| # | Item | Status |
|---|---|---|
| 1 | Error colours per theme that catch the eye; error and warning lines with a mark (`ErrorNote`, `WarningNote`) | ✅ code + test (`Beta80Test`, every theme; `Beta67Test` contrast) (N-183) |
| 2 | Toasts in the theme's card colours, accent tick | ✅ code + test (`Beta80Test`, pixels in four themes) (N-184) |
| 3 | Buttons by action: soft tint, red tint, plain text, marker links, chips; 59 buttons reassigned | ✅ code + test (`Beta80Test`, screenshots) (N-185) |
| 4 | Safe: Use PIN instead; Cloud: Forgot it? → start over (keep renamed or delete, DELETE, screen lock) | ✅ code + test (`Beta80Test`, the flow up to the last confirm) (N-186) |
| 5 | Player: Previous right after the time | ✅ code + test (`Beta80Test`, positions) (N-187) |

## 2.0.0-beta79: the owner's list after beta78

| # | Item | Status |
|---|---|---|
| 1 | Meniscus drop without jitter (continuous tail, bell stretch, short landing, bar recomposes per tab) | ✅ code + test (`Beta78Test`, steps per frame) (N-177) |
| 2 | Four button kinds; main buttons greyed until filled; every button has an edge | ✅ code + test (`Beta79Test`, screenshots) (N-178) |
| 3 | Cloud and storage cards in the theme's tones, Safe card theme gradient, Dark's classic intro | ✅ code + test (`Beta79Test`, five themes) (N-179) |
| 4 | Player: subtitles just above the seek bar with the controls; Previous | ✅ code + test (`Beta79Test`, landscape) (N-180) |
| 5 | Look-alikes removed; Clean's Duplicates keeps results on Look again with a toast; Cloud → Duplicates by checksum | ✅ code + test (`Beta79Test`) (N-181) |
| 6 | Albums: photos only, Documents & cards, Sort again, re-sort once on new rules, own albums by folder, new photos in the background | ✅ code + test (`PhotoAlbumsTest`, `Beta79Test`) (N-182) |

## 2.0.0-beta78: motion fixes and polish (the owner's three recordings)

| # | Item | Status |
|---|---|---|
| 1 | Views: title and switch one still band (drawn in place, the rest moved; nothing clipped), switch under the title | ✅ code + test (`Beta78Test`, band pixels and switch place per frame) (N-172) |
| 2 | Page swipe changes the tab on tabs with views | ✅ code + test (`Beta78Test`, `Beta76Test`) (N-172) |
| 3 | Drag the Glass tab bar and the switches; the Glass pill travels with a leading edge | ✅ code + test (frames) (N-173) |
| 4 | Meniscus drop, splash, ripple and icon pop | ✅ code + test (frames) (N-174) |
| 5 | Toggles, rolling numbers, fading pictures, lifting cards, closing rows, drawn tick and shake in toasts | ✅ code + test (N-175) |
| 6 | Folder backup's folder choice as a full page | ✅ code + test (N-176) |

## 2.0.0-beta77: photo albums on the Files and Cloud sides (owner's idea, after kairothq/claude-photo-sorter)

| # | Item | Status |
|---|---|---|
| 1 | LiteRT 1.4.2 + EfficientNet-Lite0 int8 in the app, pinned (`verifyLitert`), labels to six groups (`tools/photos/kinds.py`), licence notice | ✅ code + test (model checksum, label table) (N-170) |
| 2 | Album rules (names, faces, weighted groups), look-alike prints (DCT hash, colour, screenshots' pixels), the album book, the cloud's sealed on the phone | ✅ code + test (`PhotoAlbumsTest`) (N-170) |
| 3 | Sorting runner: cancellable, real progress, saved as it goes, only new or changed files, refresh on the homes | ✅ code + test |
| 4 | Albums section on the Files and Cloud homes, album pages, Move to album, Edit albums, Look-alikes (Clean and Cloud), Forget albums | ✅ code + test + pictures (`Beta77Test`) (N-171) |
| 5 | The real model on a phone: accuracy on the owner's photos, speed, warmth | ⏳ owner's phone test |

## 2.0.0-beta76: the tab-change crash, Meniscus end tabs, swipe between pages (owner's log and screenshots)

| # | Item | Status |
|---|---|---|
| 1 | Meniscus ball icon crossfades its own drawable; the drag reads the current tabs (owner's `NoSuchElementException` on tab changes) | ✅ code + test replaying the crash (fails on beta75's code) (N-168) |
| 2 | Meniscus dip always under the ball; end tabs kept clear of the rounded ends (`meniscusEdge`) | ✅ code + test + pictures (`beta76-meniscus-tabs`) (N-168) |
| 3 | `PageSwipe` in `PageSwitch`: finger-following swipes, commit by distance or flick, rubber band at the ends; tabs (`SideFace`) and views (`SubTabs`, handing on to the tab) | ✅ code + test (N-169) |
| 4 | Every tab on every side with Meniscus; a 160-step seeded random walk (taps, swipes, scrolls, side switches, bar and motion changes) | ✅ test |

## 2.0.0-beta75: remote access is Tailscale only (owner: "remove the others")

| # | Item | Status |
|---|---|---|
| 1 | Your own tunnel, bore and the SSH tunnel moved to `removed_features/remote-tunnels/` (code, tests, build lines, licence, design, restore notes); `RemoteAccess` keeps the VPN switch | ✅ code + test (`Beta75Test`) (N-167) |
| 2 | Leftover tunnel settings and beta74's Keystore key deleted on first load (`forgetRemovedTunnels`) | ✅ code + test |
| 3 | JSch, MINA SSHD and their R8 rules out of the build; privacy policy 2026-12-06.5; GUIDE's remote access section | ✅ |

## 2.0.0-beta74: built-in SSH tunnel (owner's plan, step 4)

| # | Item | Status |
|---|---|---|
| 1 | `SshTunnel.kt`: `SshWire` (key blob, authorized_keys line, fingerprint, DER → SSH signature), `PinnedHostKey`, `SshTunnel` (JSch session, remote forward, reconnect, stop on host key / auth / port refusal) | ✅ code + test (`Beta74Test`, end to end with Apache MINA SSHD) (N-166) |
| 2 | `SshKeys`: ECDSA P-256 in the Android Keystore; `RemoteAccess` SSH settings, state, pin, certificate names and host aliases | ✅ code · *Test this* on a phone (Keystore signing) (N-166) |
| 3 | Hub › Remote access › Your own server (SSH): fields, Copy setup line, Copy sshd line, Connect/Disconnect, fingerprint dialog, forget server / key | ✅ code + screenshot (`beta74-remote-ssh`) |
| 4 | JSch 2.28.9 pinned (`verifyJsch`), R8 rules, `licenses/JSch-BSD.txt`; privacy policy 2026-12-06.4 | ✅ |

## 2.0.0-beta73: tabs glide (owner: "it's linear right now")

| # | Item | Status |
|---|---|---|
| 1 | `PageMotion.Glide` in `design/PageMotion.kt` (short move from the tab's side, scale 0.965 → 1, the old page drifts 10 % and fades out by 30 % of its move, the new one fades in from 20 % to 72 %), used by the shell's tab switch | ✅ code + test + frames (`beta73-tab-glide`) (N-165) |

## 2.0.0-beta72: the Cloud shows only the cloud, Safe names hidden, the log tidied (owner's plan, step 3)

| # | Item | Status |
|---|---|---|
| 1 | Cloud's Upload and Upload here open `PhoneBrowser` as a picker (`CloudUploadPicker`, place `upload:<folder>`): tap picks a file, folders open, hold picks a folder, one Upload action; From another app (Android's picker); `Cloud.uploadFolderInto` | ✅ code + test + screenshots (`beta72-upload-picker`, `beta72-upload-picked`) (N-162) |
| 2 | `CloudOp.Checkpoint`; `CloudEngine.sync` takes the checkpoint covering the most; `CloudEngine.compact` (verify, then delete covered plain entries and older checkpoints); `safeMessages` keeps what the tree points to | ✅ code + test (`CloudTest`: 7 tests) (N-163) |
| 3 | Daily tidy (`Cloud.tidyLog`, ≥ 100 entries, idle), Cloud › Settings › Folder list with Tidy now | ✅ code · *Test this* on a phone (N-163) |
| 4 | `SafeMedia`: Safe items reach Android as "From the Safe" · PRISM with PRISM's mark; real names in memory for PRISM's screens; Safe stream addresses end in `file.<ext>` | ✅ code + test (`Beta72Test`) (N-164) |

## 2.0.0-beta71: plain HTTP for browsers on local networks (owner's plan, step 2)

| # | Item | Status |
|---|---|---|
| 1 | `HubHttp` serves plain HTTP on Wi-Fi, hotspot and VPN listeners (`plainHttp`); loopback (tunnels) and tunnel host names get a 307 to `https://`; plain cookies `prism`/`prism-b`; origin check per scheme | ✅ code + test (`Beta71Test`, `PlainHttpTest`) (N-161) |
| 2 | `HubAccess`: a session works only on the kind of connection it paired on, and a plain one only from its address | ✅ code + test (N-161) |
| 3 | `http://` local addresses and QR code; `PhoneLink` reads both and the app stays on HTTPS with the pinned certificate | ✅ code + test (N-161) |
| 4 | Hub › Browser setup reordered (address, code, then "Encrypted in a browser"); Remote access and Settings texts | ✅ code + screenshot (`hub-connect`) |
| 5 | Web hub: "Not encrypted" note (not on Tailscale addresses), Copy fallback, live-screen message on `http://` | ✅ code + test + headless Chromium (light and dark) |
| 6 | Privacy policy 2026-12-06.3 | ✅ (`PrivacyTest`) |

## 2.0.0-beta70: Style options for motion, icons and tab bar (owner's verdict, step 5)

| # | Item | Status |
|---|---|---|
| 1 | `design/Style.kt`: `MotionStyle` (Classic, Playful, Calm, Crisp, Electric), `IconStyle`, `BarStyle`, `PrismStyle`; GrabStore keeps them; `PrismTheme` provides them | ✅ code + test (`Beta70Test`) (N-157, N-158) |
| 2 | Motion helpers read the chosen style: press, release, entrance, pulse, pop, page, tab | ✅ code + test (Classic equals beta69's values) (N-158) |
| 3 | Phosphor icons (`tools/icons/phosphor.py`, 91 icons × 5 weights, `PhosphorIcons`, `licenses/Phosphor-MIT.txt`) resolved in `PrismIcon` | ✅ code + test + contact sheet (`beta70-icons`) (N-159) |
| 4 | Meniscus tab bar (`design/MeniscusTabBar.kt`): ball rolls on the motion spring, drag, tick, label, glow; `TabBarClearance` | ✅ code + test + screenshots · *Test this* on a phone (N-160) |
| 5 | You → Style picker (`StylePicker.kt`) | ✅ code + test + screenshots (`beta70-style-picker*`) (N-157) |

## 2.0.0-beta69: connect-to-watch, live watch party, privacy policy (owner's verdict, step 1)

| # | Item | Status |
|---|---|---|
| 1 | Broadcasts for paired devices only (`BroadcastHub.join(id, peer)`, blocked removed viewers, revoked devices cut), no links/codes; app Watch page from the joined hub (`RoomBroadcast`, `Sharing.broadcast`), web player joins with the pairing | ✅ code + tests (`BroadcastTest`, `WatchTest`, `ScreenFeedTest`) (N-154) |
| 2 | Live watch party: app (`PartyScreen`/`PartyChrome`, ExoPlayer following the host) and web (`.stage.party`), no controls but LIVE, time bar, sound, full screen, leave | ✅ code + test (`Beta69Test`) + Chromium check · *Test this* on two phones (N-155) |
| 3 | Privacy policy 2026-12-06.2: hub rooms, broadcasts for paired devices | ✅ (owner agreed) (N-156) |

## 2.0.0-beta68: live QR scanner (owner)

| # | Item | Status |
|---|---|---|
| 1 | Live scanner (`LiveQrScanner`, `LiveQrScreen`, `QrFrameReader`; CameraX preview + analysis, ZXing per frame), torch, screenshot, photo fallback | ✅ code + tests (`Beta68Test`: generated frames, manifest, screen states) · *Test this* on a phone (N-153) |
| 2 | CAMERA permission (camera not required), privacy policy 2026-12-06.1 (owner agreed) | ✅ code + `PrivacyTest` (N-153) |

## 2.0.0-beta67: status colours that read in every theme (owner)

| # | Item | Status |
|---|---|---|
| 1 | success / caution / fault per palette (Tokens.kt, Looks.kt); `PrismColors.Mint` = success | ✅ code + test (`Beta67Test`: contrast, apart from title/accent, 11 screenshots) (N-151) |
| 2 | Error toast text in the toast's own colour, cross on `critical` | ✅ code (N-152) |

## 2.0.0-beta66: compact theme picker, an opening per theme, sharp logo (owner)

| # | Item | Status |
|---|---|---|
| 1 | Theme picker as small chips (`ThemeChip`), one grid, chosen name beside each row | ✅ code + test + screenshots (`Beta66Test`, `beta66-theme-picker*`) (N-147) |
| 2 | An opening per theme (`IntroScenes.kt`: `IntroStyle`, `IntroKit`, one clock), intro takes the shown look | ✅ code + test + 33 frames (`beta66-intro-*`) · *Test this* on a phone (N-148) |
| 3 | Logo rebuilt as clean geometry (`tools/logo/geometry.py`), PrismMark.kt, launcher vectors, brand.png regenerated | ✅ code + test (`BrandScreenshotTest`) (N-149) |
| 4 | Launch screen in the theme's colour (`SplashLooks`, `splash_looks.xml` day/night) and window background | ✅ code + test (`Beta66Test`) · *Test this* on a phone (N-150) |
| 5 | Phosphor icons, Meniscus tab bar, motion characters (planned rounds) | ⏭ done in beta70 as choices in You → Style |

## 2.0.0-beta65: themes, round one of four (owner)

| # | Item | Status |
|---|---|---|
| 1 | Theme engine: `PrismLook` (palette, type, surface, motion, icons, tab bar), `PrismLooks` registry, day and night pair (`rememberLook`) | ✅ code (N-141) |
| 2 | Nine palettes from the owner's videos (exact colours, sorted by luminance), contrast rules tested | ✅ code (N-142) |
| 3 | Fonts per theme (14 OFL families, `res/font/theme_*`) | ✅ code (N-143) |
| 4 | Surfaces: flat or tinted glass per theme; menus, windows and notices solid | ✅ code (N-144) |
| 5 | Slowly moving backdrop (`design/Silk.kt`) | ✅ code (N-145) |
| 6 | Theme gallery in You, By day / By night | ✅ code (N-146) |
| 7 | Phosphor icons per theme (beta66) | ✅ beta70, as a choice for any theme (N-159) |
| 8 | Meniscus tab bar for the new themes (beta67) | ✅ beta70, as a choice for any theme (N-160) |
| 9 | Motion characters per theme and the motion rules everywhere (beta68) | ✅ beta70, motion characters as a choice for any theme (N-158) |

## 2.0.0-beta64: pages slide side by side, smoothly (owner)

| # | Item | Status |
|---|---|---|
| 1 | `PageSwitch` / `PageFrame`: side-by-side slide of page layers on a no-bounce spring (no clip, no redraw); direction by tab order or depth | ✅ code (N-140) |
| 2 | `HeaderPin`: in views (`SubTabs`) the title and switch stay still while the view slides | ✅ code (N-140) |

## 2.0.0-beta63: one page motion everywhere (owner)

| # | Item | Status |
|---|---|---|
| 1 | `PageSwitch` / `PageFrame` (design kit): the page opens as a circle from the tap, closes going back; backdrop inside the circle | ✅ code (N-139) |
| 2 | Used for tabs (`SideFace`), views (`SubTabs`), explorers, Hub inner pages, Share › Receive › + | ✅ code (N-139) |

## 2.0.0-beta62: Copy code on the pairing code window (owner)

| # | Item | Status |
|---|---|---|
| 1 | `PairSheet`: Copy code under the code boxes | ✅ code (N-138) |

## 2.0.0-beta61: Remote access sees VPNs with the hub off (owner)

| # | Item | Status |
|---|---|---|
| 1 | `vpnLinks` / `vpnName` read and name the phone's VPNs without the hub; `vpnNote` says what to do (green when connected) | ✅ code (N-137) |
| 2 | Tunnels: hub-off notes; bore uses the saved hub port while the hub is off | ✅ code (N-137) |
| 3 | Tests: VPN names and notes, your own tunnel's host names over the real HTTPS hub | ✅ |

## 2.0.0-beta60: steady player buttons; switching without reloading (owner's recordings)

| # | Item | Status |
|---|---|---|
| 1 | Player: full-screen button decided by known shapes only (`fullScreenable`), slides in/out | ✅ code (N-135) |
| 2 | `SubTabs`: title and switch stay, highlight slides (travel hoisted), view swaps at once | ✅ code (N-136) |
| 3 | Tab bar: a tab's page appears at once (no slide, fade or row entrance); side turn and deeper slides kept | ✅ code (N-136) |

## 2.0.0-beta59: the Hub redesign, round one (owner)

| # | Item | Status |
|---|---|---|
| 1 | One room: a phone joins another's hub once (pairing code, QR or typed); anyone sends to anyone, one or several, through the hub phone (`Sharing`, `HostRoom`, `JoinedRoom`) | ✅ code (N-128, N-129) |
| 2 | Hub tab: state + connecting in one panel (Pairing code, Browser setup, Join a hub), devices, remote access; Devices tab removed | ✅ code (N-130) |
| 3 | Share tab: connect first; Send (recipients, explorer with kinds and folders, live progress, declines); Receive (received list, + to send back) | ✅ code (N-131) |
| 4 | Broadcast tab: Go live / Watch | ✅ code (N-132) |
| 5 | Hub mark in the top bar on every side | ✅ code (N-133) |
| 6 | Notices at the top for files sent to you (`TopBanner`), on the hub phone and joined phones | ✅ code (N-134) |
| 7 | Privacy policy text for joining and sharing | ⏳ waits for the owner's OK |

## 2.0.0-beta58: code windows have only Done (owner)

| # | Item | Status |
|---|---|---|
| 1 | `TicketSheet` (pairing and private viewer codes): Cancel code removed; unused cancel functions removed | ✅ code (N-127) |

## 2.0.0-beta57: new uploads play at once; upright after wide keeps its shape (owner's log and recordings)

| # | Item | Status |
|---|---|---|
| 1 | Upload work files inside TDLib's documents folder, so ReadFilePart and DeleteFile accept them | ✅ code · *Test this* on a phone (N-125) |
| 2 | `ScreenKind`: a size counts once the file's own picture track plays; picture hidden while its shape is a guess | ✅ code + test (`Beta57Test`) · *Test this* on a phone (N-126) |

## 2.0.0-beta56: folder backup crash, folders to the cloud from Files (owner's beta log)

| # | Item | Status |
|---|---|---|
| 1 | Files › To cloud takes folders: `Cloud.uploadFolder` keeps sub-folders under From phone | ✅ code + test (N-123) |
| 2 | "Back up now" isn't expedited when it needs the charger (`CameraBackup.nowRequest`) | ✅ code + test (`Beta56Test`) (N-124) |

## 2.0.0-beta55: ask before receiving, no transfer codes, even button rows (owner's list)

| # | Item | Status |
|---|---|---|
| 1 | Offers without codes; the recipient accepts (`HubLibrary.accept(id, who)`, `waitingFor`); 5-minute offers | ✅ code + tests (updated hub, link and transfer tests) (N-119) |
| 2 | Pop-up in the app wherever you are (`IncomingFiles`, grouped by sender), notification in the background, no auto-accept on Receive | ✅ code + test + screenshot (`beta55-incoming`) · *Test this* on a phone (N-119) |
| 3 | Receive: Stop the code / Show a code again; viewer code sheet: Done only | ✅ code (N-120) |
| 4 | `ButtonRow`: equal-width button rows across the app | ✅ code + screenshot (`beta55-button-rows`) (N-121) |
| 5 | Web Send row fits its card; web Accept without a code | ✅ code + browser check (N-122) |

## 2.0.0-beta54: web hub tabs centred on phones (owner's screenshot)

| # | Item | Status |
|---|---|---|
| 1 | Phone rail: equal tabs with centred names, concentric highlight, tighter on small phones, badge as a dot on the smallest | ✅ code + browser check (Chromium, 320–411 px, dark and light) (N-118) |

## 2.0.0-beta53: the Hub's first round (owner's list): tracks in the browser, videos only, Receive page, motion

| # | Item | Status |
|---|---|---|
| 1 | Audio track and subtitle choice in the web player: `BroadcastTracks` (ffprobe, FFmpeg remux or AAC, WebVTT), routes `tracks`, `audio`, `file?audio=`, `sub?track=`; progress card | ✅ code + tests (`Beta53Test`) + browser check (mock host) · *Test this* on a phone (N-116) |
| 2 | Broadcast: videos only (`PickVideos`, `isVideo`), Add videos / Add folder while on air (`Broadcast.add`) | ✅ code + tests · *Test this* on a phone (N-115) |
| 3 | Web player on phones: transport in the middle of the picture, no overlap | ✅ code + browser check (Chromium, 411 px) (N-114) |
| 4 | Web hub Receive page; Send shows only what's being sent; ended screen: Exit, Try again only where it helps | ✅ code + browser check (N-117) |
| 5 | Hub motion: app (sub-tab slides, state dot, status, studio, viewers, saved check) and web (rail highlight, pages, rows) | ✅ code + screenshots · *Test this* on a phone (N-117) |
| 6 | Tap ring room in sheets (`bleedVertical`, `PulseRoom`); smaller ring in the selection bar | ✅ code (N-112) |
| 7 | Drawn check (`DrawnCheck`), `StateDot`; battery icon weight checked beside the others | ✅ code + screenshots (`beta53-check-*`) (N-113) |

## 2.0.0-beta52: swipe zones show once (owner)

| # | Item | Status |
|---|---|---|
| 1 | `SwipeZones`: introduced the first time only (`ZONE_INTRO_TIMES` 1); a swipe's zone lights only during the introduction | ✅ code + test (`Beta52Test`) · *Test this* on a phone (N-111) |

## 2.0.0-beta51: the Cloud side's connection, document progress, full-screen swipe zones (owner's list, HyperOS 4 log)

| # | Item | Status |
|---|---|---|
| 1 | Full-screen swipe zones: left brightness, right volume, middle swipe down minimizes (`videoZone`, `VideoMinimizer`); `SwipeZones` shown the first 3 times and lit while swiping | ✅ code + tests + screenshot (`beta51-swipe-zones`) · *Test this* on a phone (N-109) |
| 2 | A cloud file's progress while it opens: ring on the icon, compact bar with a shine, percentage, tick (`Opening`, `OpeningRing`, `OpeningBar`, `CloudTransfer.node`) | ✅ code + tests + screenshot (`beta51-opening-rows`) · *Test this* on a phone (N-110) |
| 3 | Connection health: Android's blocked network → **Phone paused** and an immediate reconnect when unblocked; file data moving counts as connected (`Telegram.traffic`, `linkQuiet`); stuck 20 s or back on screen → reconnect now | ✅ code + tests (`Beta51Test`) · *Test this* on a phone (N-107) |
| 4 | Reconnect button on the Cloud home card and in the You sheet (`Cloud.reconnect`) | ✅ code + screenshot (`beta51-connection-cards`) (N-107) |
| 5 | Phone-maker background guide (`PhoneMaker`, `BackgroundSteps`, `BackgroundGuide`): Xiaomi, OPPO/realme/OnePlus, vivo, Huawei/Honor, Samsung, Transsion, ASUS; Android battery optimization state; no new permission | ✅ code + tests + screenshots (`beta51-guide-*`) · *Test this* on a phone (N-108) |

## 2.0.0-beta50: video cards in Files and Cloud, cloud kinds, songs right after upload (owner's list)

| # | Item | Status |
|---|---|---|
| 1 | Shared `VideoTile` + `videoRows` (VideoCards.kt), with a selection ring; Library's `VideoCard` drawn by it; Files → Videos and Cloud → Videos two to a row | ✅ code + tests + screenshots (`beta50-video-cards*`, `beta47-library-grid`) · *Test this* on a phone (N-105) |
| 2 | Cloud Kinds: Photos and Videos apart, Backups removed | ✅ code + screenshot (`cloud-home`) (N-105) |
| 3 | Streaming right after an upload: a TDLib copy that's gone is forgotten (`missingCopy`), an unreadable part is fetched again once | ✅ code + test (`Beta50Test`) · *Test this* on a phone (N-106) |
| 4 | Files sent as `application/octet-stream` (or with no type) sorted by extension (`CloudNode.byName`); uploads use the name's type then | ✅ code + test (N-106) |

## 2.0.0-beta49: the Library opens again (owner's beta log)

| # | Item | Status |
|---|---|---|
| 1 | `VideoGroups.brackets` had a bare `}` that Android's ICU regex refuses (the JVM accepts it): `VideoGroups` failed to load and the Library crashed. Escaped; `Beta49Test` checks every regex literal in the app for what ICU refuses | ✅ code + tests (checked against ICU on the build machine) · *Test this* on a phone (N-104) |

## 2.0.0-beta48: no song-bar flash when the video box closes (owner's recording)

| # | Item | Status |
|---|---|---|
| 1 | Closing the floating video box no longer flashes the old mini bar: a stopped or emptied player keeps the last kind (`MiniState.next`) | ✅ code + test (`Beta48Test`) · *Test this* on a phone (N-103) |

## 2.0.0-beta47: VLC-style lock, YouTube-style floating mini player, video grid and groups (owner's list)

| # | Item | Status |
|---|---|---|
| 1 | Locked overlay toggles with a tap (swipes only show it); slider nudge, trail, glint | ✅ code + tests (`Beta47Test`, `Beta43Test` updated) (N-99) |
| 2 | Floating video mini box (`FloatingVideo`, `MiniBox`): video's shape, pause/close/progress, drag to corners, drag down closes, tap/swipe up expands; TextureView for rounded corners | ✅ code + test + screenshot (`beta47-mini-box`) · *Test this* on a phone (N-100) |
| 3 | Shrink onto / grow out of the box (`PlayerUi.shrink`, `PlayerActivity.expand(from)`); handover without the box's entrance | ✅ code + tests + screenshots (`beta47-grow-*`, `beta47-shrink-middle`) · *Test this* on a phone (N-100) |
| 4 | Library video grid and automatic groups (`VideoGroups`, `videoGrid`, `VideoCard`, `resolutionLabel`) | ✅ code + tests (`VideoGroupsTest`, `beta47-library-grid`) (N-101) |
| 5 | Player motion: staged controls, cover crossfade, sliding song names | ✅ code (N-102) |

## 2.0.0-beta46: swipe to unlock and a rotate lock (owner's request)

| # | Item | Status |
|---|---|---|
| 1 | Locked overlay: title, times, read-only `MediaProgress`, `SwipeToUnlock` (design kit; accessibility "Unlock" action) | ✅ code + tests + screenshots (`Beta46Test`, `player-video-locked-{upright,full}`; `Beta43Test` updated to swipe) (N-98) |
| 2 | Rotate lock: no automatic fit or follow; full screen stays sensor landscape; remembered in `prism.player` | ✅ code + test (`PlayerRotation`, button) · *Test this* on a phone (Robolectric can't turn the phone) (N-98) |

## 2.0.0-beta45: MKVs without a usable index jump (owner's beta log)

| # | Item | Status |
|---|---|---|
| 1 | `PrismExtractors` + `SeekingMatroskaExtractor`: Media3's MKV reader wrapped; with a length but no usable cues, Media3's `BinarySearchSeeker` over cluster timestamps; resync to the next cluster after a jump | ✅ code + tests (`Beta45Test`: Media3 alone can't jump in `nocues.mkv`, PRISM lands within a keyframe of 10/300/721/1100/1195 s; indexed MKVs unchanged; no-length MKVs unchanged; false cluster marks rejected) · *Test this* on a phone (N-97) |
| 2 | Fix: three ways in turn, FFmpeg's reason in the beta log without paths or names | ✅ code + test (`remuxAttempts`, `redact`) (N-97) |

## 2.0.0-beta44: videos without an index (owner's report on long videos)

| # | Item | Status |
|---|---|---|
| 1 | `MediaIndex.seekable` (Media3's own extractors), downloads remuxed with an index when they have none, player note + **Fix** (`SeekFix`: FFmpeg `-c copy`, written beside the original, atomic rename), skip/swipe show the note, beta log line | ✅ code + tests (`Beta44Test`: samples with and without an index, the fix with FFmpeg, the note and Fix) · *Test this* on a phone (N-96) |

## 2.0.0-beta43: player like VLC/MX, folder backup at the top, song covers (owner's list)

| # | Item | Status |
|---|---|---|
| 1 | Subtitles without a box (white, soft shadow), lower, lifted over the controls; sideways swipe seeks (90 s per width, jump on release); lock (all touch and back ignored, tap shows unlock) | ✅ code + tests + screenshots (`Beta43Test`; `player-video-{cues,cues-full,locked}`) · *Test this* on a phone (N-93) |
| 2 | Folder backup to the top of the cloud; `flattenOldFolderBackups` moves old ones, merging same-named folders, never replacing files | ✅ code + test (`CloudTest.oldFolderBackupsMoveToTheTopWithoutLosingAnything`) (N-94) |
| 3 | Song covers: previews for new uploads; older songs' covers read once through the streaming reader (`CloudMediaSource`, `songCover`) and attached with `addPreview`; explorer rows, mini player, Up next | ✅ code + tests (`CloudTest` cover preview + media source) · *Test this* on a phone (Robolectric can't read real tags) (N-95) |

## 2.0.0-beta42: names keep their extension; transfer shutdown race

| # | Item | Status |
|---|---|---|
| 1 | `sanitizeName` shortens only the part before the extension, by UTF-8 bytes (240) and characters (170), at grapheme boundaries | ✅ code + tests (`Beta42Test`; the long-title case fails on the old code) (N-91) |
| 2 | `snapshot()` (an `ArrayList` copy) instead of `toList()` for live maps in `LinkServer.close`, `LinkReceiver.forget`, `HubRuntime` shutdown | ✅ code + test (`copyingConnectionsThatEndMeanwhileNeverThrows`, deterministic) (N-92) |

## 2.0.0-beta41: the skip label in the button's place (owner's choice)

| # | Item | Status |
|---|---|---|
| 1 | Portrait: the skip badge stands in its button's place while the button fades out (still tappable, taps add up); one show-then-fade job per tap; full screen unchanged | ✅ code + tests + screenshots (`Beta41Test`, was `Beta40Test`; `player-video-skip-{back,forward,thrice}`) (N-90) |

## 2.0.0-beta40: the skip label over the skip button (owner's recording)

| # | Item | Status |
|---|---|---|
| 1 | Portrait: the skip badge goes under its own button (offset from the centre by the button row's layout); full screen unchanged | ✅ code + tests + screenshots (`Beta40Test`, fails on the old layout; `player-video-skip-*`) (N-89) |

## 2.0.0-beta39: black video after beta38 (owner's recording)

| # | Item | Status |
|---|---|---|
| 1 | `VideoSurface` + `SurfaceArbiter` replace Media3's `PlayerSurface`: the picture goes to the highest-ranked visible surface (full player while started, mini player while resumed) and is handed back when one goes | ✅ code + tests (`Beta39Test`, the composable test fails on Media3's `PlayerSurface` with the recorded first symptom) · *Test this* on a phone (N-88) |

## 2.0.0-beta38: a video opening on the music screen (owner's recording)

| # | Item | Status |
|---|---|---|
| 1 | `ScreenKind`: tracks and picture size count only once reported for the current item (MediaController keeps the last item's while masking); name or Android's type decides until then; title from the current item; orientation only by its own size | ✅ code + test (`Beta38Test`, fails on beta37's logic in the two stale cases) · *Test this* on a phone (N-87) |

## 2.0.0-beta37: the owner's beta36 report and a faster YouTube reader

| # | Item | Status |
|---|---|---|
| 1 | Shadow-safe fades (`ModulateAlpha`, `Modifier.shadowSafeFade`, `SizeTransform(clip = false)`) for the swiped cover, menus, dialogs, toast and shell bars | ✅ code · *Test this* on a phone (Robolectric draws no shadows) (N-85) |
| 2 | Seek bar: one touch handler that follows the finger in any direction and seeks on release | ✅ code + test (`Beta37Test`, fails on the old version) (N-85) |
| 3 | Video layout from the start for files named like videos | ✅ code · *Test this* on a phone (N-85) |
| 4 | YouTube read in-process by NewPipe Extractor v0.27.1 (checksum-pinned), yt-dlp downloads from its info JSON, falls back to yt-dlp | ✅ code + tests (`FastYouTubeTest`; live check gated by `PRISM_LIVE_YOUTUBE`) · *Test this* on a phone (N-86) |
| 5 | `--concurrent-fragments 4`; IPv4/IPv6 matched to YouTube's links | ✅ code · *Test this* on a phone (N-86) |

## 2.0.0-beta36: faster Analyze and download (owner's request)

| # | Item | Status |
|---|---|---|
| 1 | yt-dlp cache kept (`--cache-dir`), downloads start from the analysis (`--load-info-json`, falls back), engine warmed on the Download screen, one analysis per link | ✅ code + test (`AnalyzeSpeedTest`) · *Test this* on a phone (N-84) |

## 2.0.0-beta35: videos play, songs start sooner, the Analyze light (owner's report)

| # | Item | Status |
|---|---|---|
| 1 | A playing (or next) stream is never dropped from TDLib's copy; stream errors in the beta log | ✅ code · *Test this* on a phone (N-82) |
| 2 | Faster first start: the needed range alone first, header with the first segment, wake on progress, next song readied after the current plays, connection warmed by lists with media | ✅ code + tests (`CloudTest` streaming) · *Test this* on a phone (N-82) |
| 3 | Effect light clipped to its card's shape and smoother | ✅ code + test (`analyzeLightStaysInsideTheCard`, fails on the old version) (N-83) |

## 2.0.0-beta34: the Cloud Explorer is the Files explorer (owner's request)

| # | Item | Status |
|---|---|---|
| 1 | Shared explorer kit (`Explorer.kt`): kind tiles, places, order chips, rows, selection bar, menus, dialogs, slide; the Files side uses it unchanged | ✅ code + tests (`FileSelectionTest` unchanged and passing) |
| 2 | Cloud home with Kinds and Places like the Files home; Cloud Explorer, kinds, photo grid and the Safe as the same explorer; cloud-only Upload here, Save, Share, encryption marks | ✅ code + test + screenshots (`cloud-explorer*`, `files-explorer-compare`, `cloud-home*`, `cloudSortsLikeTheFilesSide`) · *Test this* on a phone (N-81) |

## 2.0.0-beta33: cloud videos stream (owner's request)

| # | Item | Status |
|---|---|---|
| 1 | Videos stream like songs (16 MB ahead), queued with the list's other videos; kept copies capped at six files and 1.5 GB | ✅ code (same reader as beta32, tested there) · *Test this* on a phone (N-80) |

## 2.0.0-beta32: cloud songs stream like a music app (owner's request)

| # | Item | Status |
|---|---|---|
| 1 | Songs stream from the cloud (ranged TDLib downloads, per-segment decryption in memory, read-ahead) | ✅ code + test (`streamingReadsAnyRangeAcrossSegmentsAndParts`, `streamingPlainFilesAndTinyOnes`) · *Test this* on a phone (N-79) |
| 2 | The list a song was tapped in is the queue; the next song's start is fetched ahead; covers from tags | ✅ code + test (`cloudSongAddresses`) · *Test this* on a phone (N-79) |

## 2.0.0-beta31: the Safe keeps its PIN (owner's report)

| # | Item | Status |
|---|---|---|
| 1 | PIN or password remembered per Safe keychain, kept through sign-out and a re-read log; learned from the code that opens it; old setting carried over | ✅ code + test (`SafeLockTypesTest`) · *Test this* on a phone (N-78) |

## 2.0.0-beta30: plainer password hint (owner's note after beta29)

| # | Item | Status |
|---|---|---|
| 1 | Password hint without the key icon and green panel; the hint stays green | ✅ code + screenshot (`sign-in-password*`) · *Test this* on a phone |

## 2.0.0-beta29: password hint (owner's note after beta28)

| # | Item | Status |
|---|---|---|
| 1 | Telegram password hint on its own green line with a key | ✅ code + screenshot (`sign-in-password*`) · *Test this* on a phone |

## 2.0.0-beta28: ended sessions, account health, QR → phone (owner's notes after beta27)

| # | Item | Status |
|---|---|---|
| 1 | Phone sign-in after the QR code: the pending QR sign-in is dropped and started again; a typed number waits for it | ✅ code · *Test this* on a phone (N-75) |
| 2 | A session ended from Telegram is noticed at once: **Signed out of Telegram** with **Log in** and a 15 s ring that then opens the sign-in; keys forgotten as on Sign out | ✅ code + test (`signedOutStepLogsInAfterFifteenSeconds`, `signed-out-step*`) · *Test this* on a phone (N-76) |
| 3 | Red mark on the account photo with a short reason (Signed out, Offline, No connection, Cloud error); You explains it | ✅ code + test (`account-problems*`, `cloudProblem` rules) · *Test this* on a phone (N-77) |
| 4 | Quiet launch check: cloud started during the opening, phone check (network, storage, savers) into the beta log, network changes passed to TDLib | ✅ code + test (`systemCheckLineHoldsOnlyStatesAndSizes`) · *Test this* on a phone (N-77) |

## 2.0.0-beta27: feedback everywhere, Cloud Explorer (owner's notes after beta26)

| # | Item | Status |
|---|---|---|
| 1 | Player black picture: one shared player connection (`PlayerLink`) | ✅ code · *Test this* on a phone (N-72) |
| 2 | Tap rings and icon pops, flying icons to the Backup tab or the logo, toast tick/cross, rows and tiles animate away | ✅ code + test (`flightLands`, `feedback-flight`) · *Test this* on a phone (N-73) |
| 3 | Cloud Explorer with Places on the Cloud home; no Phone tab; transfers only in Backup; "Hold to switch" | ✅ code + screenshot (`cloud-home`) · *Test this* on a phone (N-74) |

## 2.0.0-beta26: picture viewer, grid fix (owner's notes after beta25)

| # | Item | Status |
|---|---|---|
| 1 | Grid picks the tile under the finger (top padding) | ✅ code + test (`tapPicksTheTileUnderTheFinger`) (N-71) |
| 2 | Built-in picture viewer like Google Photos: grow from and back into the tile, swipe, zoom, swipe down, Share / Open in… / Delete or Save | ✅ code + test + screenshots (`viewer-*`) · *Test this* on a phone (N-70) |
| 3 | Files videos and songs in PRISM's player; Open in another app in its ⋮ | ✅ code · *Test this* on a phone |
| 4 | Spectrum switch removed (glow stays); Smoothness into the beta log; lighter pull; no @; account shortcut off the Cloud side | ✅ code (N-71) |

## 2.0.0-beta25: the owner's list after beta24

| # | Item | Status |
|---|---|---|
| 1 | Cloud home: folders only | ✅ code · *Test this* on a phone (N-66) |
| 2 | No ⋯ on rows; hold to select in Cloud too; small floating More menu (`GlassMenu`) | ✅ code · *Test this* on a phone (N-66) |
| 3 | Google Photos-style grid for Images, Videos, Cloud Photos & videos; tick selection with drag-to-select and day select | ✅ code + screenshot (`files-grid`) · *Test this* on a phone (N-67) |
| 4 | Opening grows out of the tile; tile settles back on return | ✅ code · *Test this* on a phone |
| 5 | Newest first by default (phone and cloud) | ✅ code |
| 6 | Folder backup replaces camera roll (suggested folders, switches, auto) | ✅ code · *Test this* on a phone (N-68) |
| 7 | Borders on bordered buttons in light mode; Switch to a password bordered | ✅ code |
| 8 | Day / night / follow-the-phone switch in the top bar | ✅ code + screenshot (`sides-*`) · *Test this* on a phone (N-69) |

## 2.0.0-beta24: hold-only sides (owner's beta23 notes)

| # | Item | Status |
|---|---|---|
| 1 | Tap on the logo: wiggle, double tick, "Hold to switch sides"; no side change (fixes the always-Hub bug) | ✅ code + test (`tappingTheLogoAsksToHold`) · *Test this* on a phone (N-65) |
| 2 | Sides menu picks only on the piece itself (region hit test, small margin, sticky when lifted) | ✅ code + test (`sidesMenuMotion`) · *Test this* on a phone (N-65) |
| 3 | Refresh: at least three beats, 0.8 s each | ✅ code · *Test this* on a phone |
| 4 | Tour and one-time hint say hold and slide; hint shows again once | ✅ code |

## 2.0.0-beta23: a live sides menu (owner's screen recording)

| # | Item | Status |
|---|---|---|
| 1 | Hold → the glyph swings out on a curve and unfolds piece by piece; slide the held finger to a side (lift, tick), let go to pick; drift and lean while open; drag to zoom back in real time; the top bar's logo hides meanwhile | ✅ code + test (`sidesMenuMotion`, frames `sides-open-*`, `sides-hover`) · *Test this* on a phone (N-64) |

## 2.0.0-beta22: the owner's beta21 notes

| # | Item | Status |
|---|---|---|
| 1 | Pixel-style fingerprint (thin ridges), plain key on the pad | ✅ code + screenshot (`safe-pin-pad`) · *Test this* on a phone |
| 2 | Logo without tile: ink glyph, grey current side; menu grows from the glyph; icons inside pieces | ✅ code + screenshots (`sides-*`) · *Test this* on a phone (N-61) |
| 3 | Livelier motion and vibration in time (sides, menu, refresh, PIN, Safe, swipes, tabs, mini player); You → Vibration | ✅ code · *Test this* on a phone (N-62) |
| 4 | Hold to select files: top and bottom bars, Move/Copy with a folder picker, Delete, More (share, star, ZIP, rename, details, to the Safe, invert) | ✅ code + tests (`FileSelectionTest`) + screenshot (`files-selection`) · *Test this* on a phone (N-63) |

## 2.0.0-beta21: the owner's beta20 notes

| # | Item | Status |
|---|---|---|
| 1 | Safe setup and unlock fit without scrolling: explanations behind (i), pad keys sized to the screen, compact locked page | ✅ code + screenshots (`safe-setup`, `safe-locked`) · *Test this* on a phone (N-57) |
| 2 | Safe settings behind a gear in the open Safe; removed from Cloud → Settings; no second "Safe" | ✅ code · *Test this* on a phone |
| 3 | Safe opens with a fingerprint only (or its PIN/password); one fingerprint switch | ✅ code · *Test this* on a phone (N-58) |
| 4 | Logo pieces are the sides: lit piece, tap animation, hold zooms into a four-piece side picker; new refresh beat; title hand-over without overlap | ✅ code + test (`Beta21Test`) + screenshots (`sides-*`) · *Test this* on a phone (N-59) |
| 5 | App lock: lock after leaving / 1 / 2 / 5 / 10 min; opening plays after unlock | ✅ code + test · *Test this* on a phone |
| 6 | Telegram sign-in: country list with flags, SIM country first, pasted numbers split; no "Send it another way" | ✅ code + test + screenshot (`sign-in-phone`) · *Test this* on a phone |
| 7 | Players: video in its own shape with a turn-and-grow animation, options in ⋮, no song list, swipe for next/previous, mini player; Library video and audio only | ✅ code + screenshots (`player-*`) · *Test this* on a phone (N-60) |

## 2.0.0-beta20: the Safe's own keys (owner's request)

| # | Item | Status |
|---|---|---|
| 1 | Round number pad for the PIN; Gboard-style keyboard for the password and recovery key; phone keyboard on request, warned when from another company | ✅ code + tests + screenshots (`SecureKeysTest`) · *Test this* on a phone (N-56) |

## 2.0.0-beta19: delete the Safe (owner's request)

| # | Item | Status |
|---|---|---|
| 1 | Delete the Safe while locked: Safe-labelled messages plus files no main entry ever mentioned (10 min settle); typed DELETE and screen lock; other phones told via the main log | ✅ code + tests (`deletingTheSafeRemovesOnlyTheSafe`, `otherPhonesHearThatTheSafeWasDeleted`) · *Test this* on a phone (N-55) |

## 2.0.0-beta18: duplicates by content (owner's request)

| # | Item | Status |
|---|---|---|
| 1 | Skip an upload whose content is already anywhere in the space: same size first, then SHA-256; manual uploads, folder and camera backup; backups remember skipped items | ✅ code + test (`theSameFileIsFoundByItsContent`) · *Test this* on a phone (N-54) |

## 2.0.0-beta17: temporary message ids (owner's second beta log)

| # | Item | Status |
|---|---|---|
| 1 | Sync and the live watcher skip messages still sending; saved Cloud and Safe lists with temporary ids are read again; downloads repair first | ✅ code + tests (`aListSavedWithATemporaryIdIsReadAgainFromTheChannel`) · *Test this* on a phone (N-53) |

## 2.0.0-beta16: cloud downloads (owner's report with the beta log)

| # | Item | Status |
|---|---|---|
| 1 | Downloads and saves run in the cloud's scope (shared per file; Stop all cancels); UI cancellations stay quiet | ✅ code · *Test this* on a phone (N-52) |
| 2 | A 404 for a part is checked against the channel's history, then `CloudPartMissingException` with a clear message | ✅ code (N-52) |
| 3 | Upload rollback always takes back an entry that may have gone out; previews three at a time | ✅ code + test (`anUploadThatFailsAfterItsEntryWentOutIsTakenBack`) |

## 2.0.0-beta15: cloud start at the root, beta log (owner's report)

| # | Item | Status |
|---|---|---|
| 1 | Wait for Telegram's connection; load the saved channel from TDLib's local data and open it; no false "empty"; no second channel when the first is unreachable | ✅ code + tests (`channelChoice`, `keyStep`) · **confirmed on the owner's phone** (N-50) |
| 2 | Beta log on test builds: steps, connection, failed requests, errors; share with Android's log and TDLib warnings | ✅ code + tests (`BetaLogTest`, N-51) |

## 2.0.0-beta14: fewer Telegram messages per upload (owner: waiting time; Telefy Cloud comparison)

| # | Item | Status |
|---|---|---|
| 1 | Upload entry in the last part's caption (0 = carrying message), long entries fall back to a text | ✅ code + tests (`CloudTest`) (N-49) |
| 2 | Previews in packs of ten (`SetThumbs`), flushed at ten, batch or run end, 45 s idle; shared packs deleted with their last file | ✅ code + tests |
| 3 | Self-adjusting gap: 1.5 s, doubling to 10 s after a wait, shrinking after 40 calm sends | ✅ code + test · *Test this* with a big backup |
| — | Telegram-made previews for unencrypted folders, one channel per folder | ✗ not built: little gain (N-49) |

## 2.0.0-beta13: cloud key read at start (owner's report)

| # | Item | Status |
|---|---|---|
| 1 | "Couldn't read your cloud's key" on every other start: open with this phone's saved key for the same channel, fetch the key message by its remembered id, wait out short limits, history scan no longer stops early, failures recorded | ✅ code + test (`keyStep`) · *Test this* on a phone (N-45) |

## 2.0.0-beta12: Safe crash fix (owner's error report)

| # | Item | Status |
|---|---|---|
| 1 | Declare `USE_BIOMETRIC` (every fingerprint and screen-lock check was refused, closing PRISM in the Safe and the app lock); biometric calls fall back instead of crashing | ✅ code + manifest test (`ManifestPermissionsTest`) · *Test this* on a phone |

## 2.0.0-beta11: the owner's bugs list (14 items)

| # | Item | Status |
|---|---|---|
| 1 | Hints neutral until typed; home flash before the tour; Sign in on Cloud only; borderless paste icons (bugs 1, 4, 5, 9) | ✅ code + screenshots |
| 2 | Logo: tap = next side, hold = menu, not cut; plain menu animation; first-run hint (bugs 2, 3) | ✅ code + screenshot tests (N-46) |
| 3 | Players: YouTube-style skip badge, full screen stays landscape, party seek bar, compact web play (bug 6) | ✅ code · *Test this* on a phone |
| 4 | Hub: Nearby removed; Share = Send + Receive phone to phone; Clipboard tab; no-Wi-Fi card with hotspot; QR scanning; ShareIt-style dropped (bug 7) | ✅ code + end-to-end test over real HTTPS (`PhoneSendTest`) · *Test this* with two phones (N-47) |
| 5 | Pull to refresh with the PRISM mark; dots at the bottom (bug 8) | ✅ code + screenshot (N-46) |
| 6 | Cloud: Telegram flood waits, stop, duplicates, Safe and passphrase crashes (bugs 10, 12) | ✅ code + tests · *Test this* on a phone (N-45) |
| 7 | Safe PIN or password, app lock with a cover (bug 11) | ✅ code + tests (N-48) |
| 8 | Cloud Files kinds, backed-up marks, backup tab live only, upload notification (bugs 13, 14) | ✅ code + screenshots |

## 2.0.0-beta10: watch in the app, installer, tracks, leaner hub (owner's request)

| # | Item | Status |
|---|---|---|
| 1 | Watch a friend's broadcast in the app: files in PRISM's player, live screen decoded natively, pinned TLS | ✅ code + test over real HTTPS (`WatchTest`) · *Test this* with two phones (N-44) |
| 2 | Installer for .apk, .apks, .xapk from Files and Cloud | ✅ code + test (bundle parts) · *Test this* on a phone (N-43) |
| 3 | Player: audio and subtitle tracks, subtitle files, subtitles drawn; web subtitles menu | ✅ code · *Test this* with an MKV |
| 4 | Web hub trimmed (no download/queue/library/converter), library removed in the app, duplicate tiles removed | ✅ code + headless Chromium check (N-42) |
| 5 | Transfer code status fixed, 30 s viewer codes, code boxes + copy buttons, no hold-to-copy, web seek bar | ✅ code + tests (`PrivateCodeTest`, paste check in Chromium) |

## 2.0.0-beta09: four sides, Files, sign-in fixes (owner's request)

| # | Item | Status |
|---|---|---|
| 1 | Sides frame: side button + picker with 3D turn, per-side tabs and Settings, profile button with Telegram photo/@username, You sheet, collapsing titles, directional tab transitions | ✅ code + screenshots (`sides-*`, all tabs) · *Test this* (N-39) |
| 2 | PRISM pull at the top of pages instead of the stretch overscroll; soft stop at the bottom | ✅ code + screenshot (`sides-pull`) · *Test this* on a phone |
| 3 | Telegram sign-in: no stale "wrong code", no double submit, clean restart after sign-out; fast channel lookup; animated steps | ✅ code · *Test this* with a real account (N-40) |
| 4 | Keys asked once per phone: cloud (already) and Safe (biometric/screen lock after the first unlock) | ✅ code · *Test this* on a phone (N-40) |
| 5 | Hub regrouped (Share, Nearby, Devices, Settings) with a custom port | ✅ code + screenshots |
| 6 | Cloud: Phone/Cloud switch, Search, Backup with custom folders, Settings with sign-out | ✅ code + screenshots · *Test this* |
| 7 | Files side: browse by kind and folder, starred, sort, search, large files, duplicates by content, app backup (.apk/.apks) | ✅ code + tests (sorting, kinds, duplicates by content, folder keys) · *Test this* (N-41) |
| 8 | One-time welcome tour with moving slides | ✅ code + screenshots (`tour-*`) |

## 2.0.0-beta08: new visual language (owner's request)

| # | Item | Status |
|---|---|---|
| 1 | Palette by role, light/dark themes for every screen including the player (video stays on black) | ✅ code + screenshots (light, dark, Android 11) · *Test this* (N-37) |
| 2 | Kit restyle: solid cards, pills, wells, toasts, dialogs, toggles, fields | ✅ |
| 3 | Floating tab bar with growing black pill; transparent top bar | ✅ |
| 4 | Motion: page entrance stagger, count-up, floating empty states | ✅ |
| 5 | Cloud home: black hero card + violet Safe card | ✅ |
| 6 | Web hub page and broadcast player in the new look (light when the viewer's device is light, dark otherwise; video stays on black) | ✅ checked in headless Chromium, both schemes |
| 7 | Owner's new 2D logo: launcher icon (adaptive + themed), in-app tile for light/dark, drawn opening instead of the film, web mark and favicon | ✅ code + screenshots (`brand-*`) · *Test this* on a launcher (N-38) |

## 2.0.0-beta07: PRISM Cloud, Safe, camera backup, remote access (owner's request)

Next, by the owner's plan: a full UI/UX pass (the last step of this project's current phase), after the owner's phone checks of beta07.

| # | Item | Status |
|---|---|---|
| 1 | Vault removed; **Cloud** tab: Telegram sign-in (TDLib), private PRISM Cloud channel, passphrase + recovery key, per-folder encryption, file manager, background transfers | ✅ code + tests (encryption, log, engine against an in-memory channel) · *Test this* with a real Telegram account (N-31, N-32) |
| 2 | **Safe**: fingerprint and passphrase, backed up to the cloud encrypted | ✅ code + tests (separate key and log in a shared channel) + screenshots · *Test this* on a phone with a fingerprint (N-33) |
| 3 | **Camera-roll backup**: automatic, Wi-Fi/charging options, skip duplicates, free up space | ✅ code + tests (scope, month folders, duplicates across phones) · *Test this* on a phone (N-34) |
| 4 | **Remote access**: Tailscale for everyone, your own tunnel for advanced users, harder pairing limits | ✅ code + tests (VPN addresses, certificate names, bore tunnel carrying HTTPS end to end with only accepted hosts, global pairing cap) · *Test this* with Tailscale and bore.pub (N-35) |
| 5 | **Privacy policy** and consent screen | ✅ PRIVACY.md + first-launch agreement + Settings → Privacy; test keeps the shipped copy identical (N-36) |

## 2.0.0-beta06: screen sharing, players, touch (owner's request)

| # | Item | Status |
|---|---|---|
| 1 | Broadcast → **Screen**: live screen to browsers, With a code or Everyone on Wi-Fi, optional sound (playback capture only) | ✅ code + tests (fan-out, wire format, slow viewer, HTTPS end to end); browser decoding checked in headless Chromium against a mock stream · *Test this* on a phone with laptops and phones as viewers (N-29) |
| 2 | Web player rebuilt (overlay chrome, seek track, glass menus, up next, ambient colour, shortcuts) | ✅ code; checked in headless Chromium at desktop and phone sizes (gate, library, video, song, menus, watch party, live) · *Test this* in Safari and Firefox |
| 3 | App player rebuilt (cover-lit song view, video gestures, full screen, PiP auto-enter, Playback sheet) | ✅ code + screenshots (`player-*.png`) · *Test this* on a phone (N-30) |
| 4 | Touch: liquid press, haptics, lens stretch, spring menus and sheets; new media icons | ✅ code + screenshots · *Test this* |

## 2.0.0-beta05: reliability pass (owner's brief)

Dependable first, decorative polish later. Every item still needs the owner's phone checks in [TEST_REPORT.md](TEST_REPORT.md) before it counts as finished.

| # | Item | Status |
|---|---|---|
| 1 | Real-device beta04 baseline | ⏳ no phone in the build container; checklist in TEST_REPORT.md |
| 2 | Tools tab removed; Vault is a top-level tab; Queue → Create vault opens it | ✅ code + tests · *Test this* |
| 3 | Lighter tab switching, per-tab state, lazy Queue/Library, thumbnail cache, JankStats | ✅ code + tests. The owner reported lag on the beta05 **debug** APK, so there is now an optimized (non-debuggable) APK, a smoothness pass (N-27) and a Live blur switch · *Test this*: Smoothness numbers on the optimized APK, Live blur on and off |
| 4 | Queue: Active / Done / Failed and compact cards | ✅ code + screenshots · *Test this* |
| 5 | Download notification: title, state, progress, speed/ETA, Cancel, opens the job | ✅ code + tests · *Test this* (Android 11 and 13+, permission denied) |
| 6 | Audio artwork: fallback embed, companion cover, Library uses it | ✅ code + tests (real FFmpeg on the JVM) · *Test this* on real sources |
| 7 | Hub: first-use certificate guidance, strict HTTPS kept | ✅ code + tests; Chromium trust checked here · *Test this* on each platform |
| 8 | Native encrypted phone↔phone transfer over Wi-Fi Direct | ✅ code + tests, **both directions** (J-PAKE pairing, pinned TLS 1.3, resume, SHA-256 while streaming), loopback benchmark · opt-in beta, off by default · *Test this* on two phones |
| 9 | Restrained glass; desktop deferred; WAN = bring-your-own tunnel guide | ✅ docs: glass already keeps real blur on floating chrome only and Static on Android 11 and low-RAM (no backdrop rewrite); desktop deferred in FUTURE.md; tunnel guide in GUIDE.md after checking bind addresses and certificate SANs (`HubAddressTest`) · *Test this* on a real tailnet |

PRISM 2 is rebuilt from scratch rather than patched. The [V1.2.0 master audit](reference/v1.2.0-master-audit.md) still sets the requirements: every finding (F-01 … F-15) is assigned to the milestone that designs it out. Decision defaults D-1 … D-9 from the audit are adopted in [DECISIONS.md](DECISIONS.md).

Legend: ✅ done · 🔨 in progress · ⏳ planned · *Test this* = needs a real phone.

| Milestone | Theme | Fixes | Status |
|---|---|---|---|
| M0 | Foundation | — | ✅ |
| M1 | Design system & motion | F-13, F-14, F-15 | ✅ 2.0.0-beta01 |
| M2 | Download & Queue | F-03 | ✅ 2.0.0-beta01 |
| M3 | Converter | F-04 | ✅ 2.0.0-beta01 |
| M4 | Vault | — | ✅ 2.0.0-beta01 (ported) · removed in beta07 (N-32) |
| M5 | Hub core | F-05, F-07, F-08, F-09, F-10 | ✅ 2.0.0-beta01 |
| M6 | Nearby & files | F-01, F-02, F-06 | ✅ 2.0.0-beta01 |
| M7 | Broadcast | F-11, F-12 | ✅ 2.0.0-beta01 |
| M8 | Polish & release | Part 5 checklist | 🔨 beta06 adds screen sharing and the new players; device checks in docs/TEST_REPORT.md, then release signing |

> **2.0.0-beta01:** M1–M7 are implemented and covered by automated tests. What still needs a real phone is listed in [TEST_REPORT.md](TEST_REPORT.md). The milestone notes below describe each milestone as it was planned.

---

## M0: Foundation ✅

- Repo, docs, CI (debug APK + screenshots as artifacts), shared debug key.
- Kotlin + Compose with **no Material**. PRISM owns every control.
- Design tokens (palette, spacing, radii, Geist + PRISM Vector), static glass tier, floating glass tab bar, ambient prism light field.
- Shell with five sections. Hub home previews the bento layout.
- Unit tests and Robolectric screenshot tests.

## M1: Design system & motion

**Goal:** real Liquid Glass everywhere, before any feature screen is built.

1. **Backdrop glass:** capture the scene into one shared graphics layer; each glass shape draws a blurred, saturated, edge-refracted copy (RenderEffect + AGSL `RuntimeShader`), plus specular rim and faint chromatic dispersion.
2. **Glass intensity** (clear ↔ tinted) as a setting.
3. **Quality governor:** High / Medium / Static from device RAM and frame time.
4. **Component kit:** GlassButton (content-sized), GlassToggle, GlassField, GlassChoice (segmented/chips), GlassProgress, GlassSheet, GlassMenu, GlassToast, collapsing large title, plus a debug gallery screen.
5. **PrismFx:** toggle-on refraction bloom, feature-start light sweep, success prism sweep + check morph, failure shake + shimmer, progress shimmer. Each ≤ 450 ms, with haptics; reduced motion falls back to cross-fades.
6. **Intro film:** reuse `prism_intro.mp4` with **no tap-to-skip** (F-15). *(Replaced in beta08 (217) by a drawn opening of the new logo, still with no tap-to-skip: N-38.)* Accessibility and utility launches still bypass it (D-5).
7. **Navigation:** Navigation Compose with container transitions (D-6).

*Done when:* gallery screenshots cover every component at three intensities, and no screen recomposes on a timer while idle.
*Test this:* glass looks right over moving content, motion is smooth on a mid-range phone, and the intro cannot be skipped by tapping.

## M2: Download & Queue

- Engine: youtubedl-android + yt-dlp + FFmpeg, with an update path for yt-dlp.
- Download screen: analyze link, video/audio presets, quality, language, subtitles, destination (Downloads/PRISM/Video|Audio, SAF folder, custom path).
- Queue: foreground service, live progress, cancel/retry/dismiss/undo, subtitle 429 retry.
- Quick share sheet as a transparent activity hosting a GlassSheet.
- **OutboundPolicy from day one (F-03):** every outbound request, including caption downloads and each redirect hop, is checked against private, loopback, link-local, CGNAT, multicast and IPv6 ranges.

## M3: Converter (F-04)

Probe-first conversion with typed errors (audio-only → video target, silent video → audio target), a wider container list, quality settings, `-progress` percent/ETA, cancel that kills FFmpeg within about 1 s, per-file results, free-space check, no 3× storage. Works with the hub off.

## M4: Vault (removed in 2.0.0-beta07, N-32)

MP4Vault V2 create, restore, verify and scan, compatible with existing vaults. The codec is ported from `reference/v1.2.0` with tests against known vectors.

## M5: Hub core

- HTTPS server with a private CA in Android Keystore, pairing codes, 4 h sessions, devices list.
- **Layered navigation (F-10):** Hub home → Connect (+ Trust), Nearby, Share files, Broadcast, Convert, Devices. A "Start the hub" gate replaces blank pages.
- State in a ViewModel, with no 700 ms whole-screen recomposition (F-08).
- Stopping the hub cancels hub-started jobs and their processes (F-05, D-8).
- Server fixes (F-07): clean 503 at the connection cap, keep-alive and caching for media, listeners that survive address changes.
- Hardening (F-09).

## M6: Nearby & files

- **Send / Receive state machine (F-01):** one mode at a time with a Stop button. The other tile is disabled with a reason. No hotspot button or silent hotspot fallback (D-1).
- **Private codes (F-02):** per-scope lifetimes (15 s for private files and viewers, 120 s for pairing and offers), single use, "Show code" / "New code", **closing the sheet never cancels**, separate **Cancel code**, server-truth status, relative TTL for browsers, private flag survives activity recreation, and an end-to-end HTTPS test.
- **Library (F-06):** honest "temporary copy" wording, **Stop sharing** with confirm (D-4), **Save a copy** (D-9).

## M7: Broadcast (F-11, F-12)

- Broadcast sessions of media **files** (not camera or mic), with a link `/b/<id>`, OTP gate and a separate **viewer role** that can only use `/api/b/*`.
- Stream straight from the source Uri with Range, thumbnails, duration and `.srt` → `.vtt`.
- **Web player:** play/pause, seek with buffered ranges, ±10 s, speed, volume, fullscreen, sleep timer, PiP, background audio (Media Session), resume, shortcuts, loop/shuffle/next.
- **File-manager view:** grid/list, folders and breadcrumb, sort, search, badges, play all.
- **Native BroadcastActivity** that keeps streaming in the background until you tap Stop.
- No WebRTC, StudioActivity, camera or microphone permissions in the rebuild at all.

## M8: Polish & release

JankStats-driven glass quality, pausing offscreen animation, Baseline Profile, TalkBack labels, 48 dp targets, a contrast check at Tinted, the full Part 5 regression checklist, a release signing plan, and `docs/TEST_REPORT.md`.

## Stretch

- Local filtering proxy for yt-dlp to close the DNS-rebinding window (audit C24).
- On-demand remux for formats browsers cannot play (D-7).
