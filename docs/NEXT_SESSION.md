# Handoff for the next session

Written 2026-12-05 at the end of a long session (beta37 → beta47), when the chat grew too long. **Read this first**, then `CLAUDE.md` (rules), `docs/STATUS.md` (done / left / untested), `RECALL.md` (the whole history, one row per beta), `docs/FUTURE.md` and the doc for the area you touch.

## Live log (read and update this every session)

The owner runs **two Claude accounts at the same time** on this repo (2026-12-06). This log is how they stay in step, and how a new session picks up if one is closed mid-step.

- **Before starting:** `git pull` on `main`, read this log. Don't start a step another session marked *in progress* unless the owner says so.
- **Add an entry** (newest first) when you start a step, after every commit you push, when you hit a blocker or the owner decides something, and before you stop. Commit the log with the code, or alone (`M<n>: live log`) if nothing else changed.
- **Before every push:** `git pull --rebase` (the other session may have pushed). On a conflict in this file, keep both sides' entries.
- Entry format: `UTC time · session id · beta/step · what happened · what's next`. Say which files are half-done so the next session can finish them.

### Now

- **beta73 (tabs glide):** done and pushed by session `011tLBP4`; waiting for the owner's phone test.
- **beta77 (photo albums on Files and Cloud, look-alike duplicates, editable albums):** in progress, session `011tLBP4`. versionCode **287**, decisions from **N-170**.
- **beta76 (crash on changing tabs, Meniscus end tabs, swipe between pages):** done and pushed; waiting for the owner's phone test.
- **beta75 (remote access is Tailscale only):** done and pushed by session `011tLBP4`. The owner removed your own tunnel, bore and the SSH tunnel after comparing them; their code is in `removed_features/remote-tunnels/` (restore notes in its README). The owner's plan has only step 6 (at release: TDLib from source, release signing) left; then the bucket list. Next: beta76, versionCode **286**, decisions from **N-168**.
- **beta72 (step 3):** done and pushed; waiting for the owner's phone test.
- **beta71 (step 2, HTTP for browsers):** done and pushed; waiting for the owner's phone test.
- **Bucket list** (owner liked them, 2026-12-06; after the plan's steps, unless the owner picks one sooner): see `docs/STATUS.md` › "Bucket list".

### Entries

- 2026-12-06 10:49 · `011tLBP4` · beta77 / photo albums · Owner's answers: recognise **on the phone** (no AI key), albums on **Files and Cloud**, plus **look-alike duplicates** and **editable albums**. In progress. Plan: LiteRT 1.4.2 (classic TFLite API, Apache-2.0, 16 KB aligned, all ABIs) + EfficientNet-Lite0 int8 (5.4 MB) with `tools/photos/kinds.py` mapping the 1,000 labels to groups; Android's FaceDetector for People/Selfies; names/folders for Screenshots/Screen recordings; pHash look-alikes in Clean. App grows ~10 MB (arm64). Evaluated locally with LiteRT for Python on Wikimedia samples (not committed).
- 2026-12-06 10:34 · `011tLBP4` · photo sorting · Owner suggested github.com/kairothq/claude-photo-sorter for the Cloud and Files sides ("always check for malware, hidden scripts"). Reviewed every file (commit 0d08676, MIT): no malware, no hidden or remote code (no eval, encoded blobs or downloads-and-run; the only invisible characters are the ZWJs inside the 👨‍👩‍👧 emoji in categories.json); dashboard talks only to its own 127.0.0.1 server; originals only read. Its labelling sends previews to Claude (`claude -p`) or TypeSafe's Jev API. Asked the owner how PRISM should recognise photos (on the phone vs an AI key), where, and about look-alike duplicates, before building.
- 2026-12-06 10:11 · `011tLBP4` · beta76 · **Done, committed `M76` and pushed.** Crash: MeniscusTabBar's ball Crossfade now carries `key to icon`; the drag reads the current tabs (`rememberUpdatedState`); `Beta76Test.theBallsIconSurvivesAChangeOfSide` throws the owner's exception on beta75's code and passes now. End tabs: `meniscusEdge`, end tabs kept clear of the ends. Swipes: `PageSwipe` in `design/PageMotion.kt`, wired in `PrismShell.SideFace` (tabs, rubber band) and `Page.SubTabs` (views, hand on to tabs). Random walk: 3 seeds × 160 steps in the suite; 8 seeds (1,280 steps) run once, no crash. 422 tests (2 skipped, 0 failed), lint and assembleOptimized pass. N-168, N-169.

- 2026-12-06 09:42 · `011tLBP4` · beta76 · Started. Owner's beta log (beta75 on a Xiaomi, Android 17): `NoSuchElementException` in `MeniscusTabBar` (the ball's Crossfade looked up an old side's tab key after the side changed), crashing on tab changes; screenshots: the Meniscus dip misplaced over the first and last tab; and "add the swipe move feature all over the app"; "test everything" before sending. Fixing in `design/MeniscusTabBar.kt`, swipes in `design/PageMotion.kt` (`PageSwipe`), wired in `PrismShell.SideFace` and `SubTabs`.
- 2026-12-06 09:36 · `011tLBP4` · plugin · Owner: "Remove it entirely." Uninstalled ponytail and its marketplace, deleted `ponytail/` and `.claude/settings.json` (it held only the plugin's entries), and the plugin's local files (plugin cache, `~/.config/ponytail`, its flags in `~/.claude`). Nothing of it is left in the repo or this container.
- 2026-12-06 09:35 · `011tLBP4` · plugin · Owner: "Can you turn off the plugin?" Disabled ponytail for the project (`claude plugin disable ponytail@ponytail --scope project`): new sessions don't load it; its folder is still there.
- 2026-12-06 09:24 · `011tLBP4` · beta75 · **Done, committed `M75` and pushed.** Owner: "remove the others, but keep the codes safe in the repo … make a new folder named removed_features". Tunnels (own address, bore, SSH) moved to `removed_features/remote-tunnels/` (app code, tests, build lines, JSch licence, design, README with restore steps and the old privacy/guide text). `RemoteAccess` is the VPN switch + `forgetRemovedTunnels`; `HubRuntime` without tunnel hooks (HubHttp aliases, HubTls names and the loopback listener stay, generic); JSch/MINA out of the build; privacy policy 2026-12-06.5; GUIDE fixed; N-167. 415 tests (2 skipped, 0 failed), lint and assembleOptimized pass.
- 2026-12-06 08:56 · `011tLBP4` · beta74 / step 4 · **Done, committed `M74` and pushed.** `SshTunnel.kt` (SshWire, PinnedHostKey, SshTunnel on JSch 2.28.9 with a Keystore-backed Identity), `RemoteAccess` SSH settings/state/`startSsh`/`trustSsh`/`SshKeys`, `HubScreen.SshPanel`, JSch pinned (`verifyJsch`), R8 keep rules, `licenses/JSch-BSD.txt`, privacy policy 2026-12-06.4, N-166. `Beta74Test` runs the tunnel end to end against Apache MINA SSHD (test-only). 421 tests (2 skipped, 0 failed), lint and assembleOptimized pass. Untested on a phone: Keystore signing with JSch and a real server.
- 2026-12-06 08:32 · `011tLBP4` · plugin · Owner asked to install the **ponytail** plugin (github.com/dietrichgebert/ponytail, MIT, commit ebd8654) "in a new folder of the main branch and run from it; I'll delete it later". Read first: hooks add the "lazy senior dev" rules at session start and per prompt, list the repo with `git ls-files`, write a local stats CSV under `~/.config/ponytail/`; the only network code is an optional webhook, empty. Copied to `ponytail/` (without its 11 MB of README images) and enabled for the project in `.claude/settings.json` (`extraKnownMarketplaces` + `enabledPlugins`), so new sessions on this repo load it. To remove: delete `ponytail/` and those two entries. Next: step 4 (owner approved: JSch + privacy policy).
- 2026-12-06 08:28 · `011tLBP4` · beta73 · **Done, committed `M73` and pushed.** Tabs glide (`PageMotion.Glide` in `design/PageMotion.kt`, used by `SideFace` in `ui/shell/PrismShell.kt`); deeper pages and views keep the slide. N-165, `Beta73Test` (frames `beta73-tab-glide`). 416 tests (2 skipped, 0 failed), lint and assembleOptimized pass. Step 4: design written to `docs/SSH_TUNNEL.md` and sent to the owner; nothing built.
- 2026-12-06 08:15 · `011tLBP4` · beta73 · Started. Owner: "now step 4, and can you redesign the page animation while switching tab? It's linear right now. If you've already done it in the current build, leave it." Next: read the shell's tab switch (`ui/shell/PrismShell.kt`, `design/PageMotion.kt`, `design/Style.kt`), then the SSH tunnel design for the owner.
- 2026-12-06 08:06 · `011tLBP4` · beta72 / step 3 · **Done, committed `M72` and pushed.** Upload picker (`CloudUploadPicker` in CloudScreen.kt, `PhoneBrowser(upload = (files, folders))` picker mode in FilesScreen.kt, `Cloud.uploadFolderInto`), `SafeMedia` in PlaybackService.kt (Safe items show "From the Safe" · PRISM to Android; real names in memory; `CloudStreams.safeName`), log tidy (`CloudOp.Checkpoint`, `CloudEngine.compact`/`sync`/`readCheckpoint`, `safeMessages` keeps the tree's messages, `Cloud.tidyLog` daily ≥ 100 entries, Settings › Folder list › Tidy now). N-162 … N-164. No privacy policy change. 415 tests (2 skipped, 0 failed), lint and assembleOptimized pass. Next: owner tests beta72; step 4 needs a design the owner approves first.
- 2026-12-06 07:36 · `011tLBP4` · beta72 / step 3 · Started (owner: "start step 3"). Owner also said to keep the optional ideas as a bucket list: added to `docs/STATUS.md`. Next: read `CloudScreen.kt`, `Explorer.kt`, Files' "Upload to Cloud", the playback notification and `CloudIndex`'s log.
- 2026-12-06 07:30 · `011tLBP4` · beta71 / step 2 · **Done, committed `M71` and pushed.** Plain HTTP for browsers on Wi-Fi/hotspot/VPN (`HubHttp.plainHttp`, cookies `prism`/`prism-b`, sessions tied to connection kind and address), tunnels and loopback 307 → https, `http://` addresses and QR (app stays HTTPS pinned), Browser setup reordered, web "Not encrypted" note + Copy fallback + live-screen message, privacy policy 2026-12-06.3, N-161. 405 tests (2 skipped, 0 failed), lint and assembleOptimized pass. This container had no Android SDK: installed with the command-line tools to `/root/android-sdk` (platform 36, build-tools 36.0.0, platform-tools). Next: owner tests beta71; then step 3.
- 2026-12-06 07:02 · `011tLBP4` · beta71 / step 2 · Started. Switched to `main` (owner's OK). Owner asked for this log so two accounts don't get confused. Next: read HubHttp/HubTls/HubAccess/RemoteAccess and the web pages, then build plain HTTP for browsers on Wi-Fi/hotspot/Tailscale with a warning; HTTPS stays for public tunnels and app-to-app.

## Where we stopped

- **Last release:** `2.0.0-beta76`, versionCode **286**, commit `M76` on `main`: the owner's crash when changing tabs with the Meniscus bar fixed (N-168), the Meniscus dip under the ball over the end tabs (N-168), swiping between tabs and views everywhere (`PageSwipe`, N-169), every-tab and random-walk tests (`Beta76Test`). Next versionCode **287**.
- **beta75:** `2.0.0-beta75`, versionCode **285**, commit `M75` on `main`: remote access is Tailscale (VPN networks) only, at the owner's word; your own tunnel, bore and the SSH tunnel are in `removed_features/remote-tunnels/` with restore notes; leftovers deleted on phones (`RemoteAccess.forgetRemovedTunnels`); privacy policy 2026-12-06.5; N-167. Next versionCode **286**.
- **beta74:** `2.0.0-beta74`, versionCode **284**, commit `M74` on `main` (its SSH tunnel removed again in beta75): step 4 of the owner's plan, the built-in SSH tunnel (Hub › Remote access › Your own server (SSH)): JSch 2.28.9 with the key in the Android Keystore, a restricted authorized_keys line (`restrict,port-forwarding,permitlisten`), the server's fingerprint confirmed once and pinned, remote forward to the hub's HTTPS loopback listener; privacy policy 2026-12-06.4; N-166; design `docs/SSH_TUNNEL.md`. Next versionCode **285**.
- **beta73:** `2.0.0-beta73`, versionCode **283**, commit `M73` on `main`: tabs glide instead of sliding side by side (owner: "it's linear right now"): `PageMotion.Glide`, N-165. Step 4's design is in `docs/SSH_TUNNEL.md`, waiting for the owner. Next versionCode **284**.
- **beta72:** `2.0.0-beta72`, versionCode **282**, commit `M72` on `main`: step 3 of the owner's plan. The Cloud's Upload and Upload here open PRISM's Files browser as a picker (tap picks, hold picks a folder, only Upload; From another app keeps Android's picker); Safe files reach Android's notification, lock screen and Bluetooth as "From the Safe" · PRISM (`SafeMedia`); the cloud's log is tidied into checked, encrypted checkpoints (`CloudEngine.compact`, daily when idle, Settings › Folder list › Tidy now). N-162 … N-164, `Beta72Test`, 7 new tests in `CloudTest`. Every phone on the cloud should run beta72 before a tidy (older versions don't read checkpoints). Next versionCode **283**.
- **beta71:** `2.0.0-beta71`, versionCode **281**, commit `M71` on `main`: step 2 of the owner's plan below. Browsers on Wi-Fi, the hotspot and VPNs open the hub over plain `http://` (no certificate warning; the page says "Not encrypted" and suggests the app, except on Tailscale's 100.64/10); tunnels (loopback listener, tunnel host names) get a 307 to `https://`; PRISM phones always use HTTPS with the pinned CA (`PhoneLink` reads `http://` QR codes too). Code: `HubHttp` (`plainHttp`, `Wire`, `upgrade`, `session`, cookie helpers), `HubAccess.session(key, address, plain)`, `HubRuntime.localUrls`, `HubScreen` (Browser setup order), `HubTrust.PLAIN`/`secureAddresses`, web `ui.js` (`copyText`, `plainLink`), `index.html`/`hub.css` (`#plain-note`), `watch.js` (live-screen message). N-161, privacy policy 2026-12-06.3, `Beta71Test`. Next versionCode **282**.
- **beta70:** `2.0.0-beta70`, versionCode **280**, commit `M70` on `main`: step 5 of the owner's plan below, brought forward because the owner asked for it ("Did you do the theme part?"): You → Style with **Motion** (Classic/Playful/Calm/Crisp/Electric), **Icons** (PRISM or Phosphor Light/Regular/Bold/Fill/Duotone) and **Tab bar** (Glass or Meniscus), N-157 … N-160. Code: `design/Style.kt` (`PrismStyle`, `LocalMotionStyle`/`LocalIconStyle`/`LocalBarStyle`), `design/MeniscusTabBar.kt`, `design/PhosphorIcons.kt` + `res/drawable/ph_*` (generated: `npm pack @phosphor-icons/core@2.1.1`, extract, `python3 tools/icons/phosphor.py package/assets .`; a new PRISM icon needs a line in `tools/icons/phosphor-map.txt` or it keeps its own), `StylePicker.kt`. Next versionCode **281**.
- **beta69:** `2.0.0-beta69`, versionCode **279**, commit `M69` on `main`: step 1 of the owner's plan below (connect-first broadcasts, live watch party in app and web, privacy policy 2026-12-06.2; N-154–N-156).
- **The owner's plan for what's left (2026-12-06, answers in RECALL's beta69 row), one beta each, in this order:**
  1. ✅ beta69: live watch party + connect-to-watch + privacy policy.
  2. ✅ beta71: HTTP for browser transfers: browsers on Wi-Fi/hotspot and Tailscale use plain HTTP with a warning that suggests the app; **public tunnels (bore, own tunnel, the SSH tunnel) keep HTTPS** for browsers; app-to-app stays HTTPS (pinned) everywhere. Privacy policy update (the owner agreed to the change).
  3. ✅ beta72: Cloud merge (the Cloud side shows only the cloud; uploads from Files' "Upload to Cloud" and an Upload button that opens the Files browser), Safe file names hidden in the media notification, the cloud log compacted over time (safely, never losing the index).
  4. ✅ beta74: Built-in SSH tunnel, only if it can be seamless (key made in the app, its public key to copy, host key confirmed, secrets in the Keystore, never logged).
  5. ✅ beta70: options like themes for **Motion**, **Icons** and **Tab bar**; today's motion, icons and tab bar stay the default (the owner likes them).
  6. At release: TDLib built from Telegram's official source (GitHub Actions), release signing with the owner's key.
  Keep the Wi-Fi Direct code (`NearbyLinks`, `NativeLink`, `LinkReceiver`, `LinkPanel`): the owner may use it after the stable release.
- **beta68:** `2.0.0-beta68`, versionCode **278**, commit `M68` on `main`: the live QR scanner (`QrScan.kt`: `LiveQrScanner`, `LiveQrScreen`, `QrFrameReader`; CameraX 1.7.0; CAMERA permission; privacy policy 2026-12-06.1, the owner agreed; N-153). Branch `ccr-2e701641-hxseha` held it while the policy waited; it's merged and unused again. Untested on a phone: the camera itself (Robolectric has none).
- **beta67:** `2.0.0-beta67`, versionCode **277**, commit `M67` on `main`: status colours per theme (N-151: success/caution/fault in every palette, `PrismColors.Mint` = success, `Beta67Test` checks contrast; Kiln's errors are near-white by necessity) and readable error toasts (N-152). The owner is testing for the **first stable release**; the open decisions for it (privacy policy text for hub rooms, release signing with the owner's key, TDLib from source, the hub's certificate warning, the background-run prompt) were listed to the owner on 2026-12-06 and wait for their answers.
- **beta66:** `2.0.0-beta66`, versionCode **276**, commit `M66` on `main` (owner on beta65's gallery and openings, N-147 … N-150): the theme picker as small chips (`ThemeChip` in ThemeGallery.kt); an opening per theme (`IntroScenes.kt`: `IntroStyle`, `IntroKit`, `drawIntro`, one clock; `PrismIntro(look, …)`); the logo refitted as clean geometry (`tools/logo/geometry.py` → PrismMark.kt, launcher vectors, brand.png; `PrismMark.kt.in` mirrors the whole current PrismMark.kt, keep it in step); the launch screen in the theme's colour (`SplashLooks.kt`, `res/values*/splash_looks.xml`; a new theme needs a style there and in SplashLooks, `Beta66Test` checks them). Waiting for the owner's phone test of the openings (look, sharpness, no flash before a coloured opening).
- **beta65:** `2.0.0-beta65`, versionCode **275**, commit `M65` on `main`: the owner's themes, round one of four (N-141 … N-146): `design/Looks.kt` (`PrismLook`, `PrismLooks`, `ThemeType`, `SurfaceKind`, `MotionKind`, `IconKind`, `BarKind`), nine palettes with the owner's exact colours, 14 OFL fonts (`res/font/theme_*`), flat/glass surfaces in `Modifier.glass` (`solid = true` for pop-ups), the moving backdrop (`design/Silk.kt`), `ThemeGallery.kt` in You, `Preferences.dayLook`/`nightLook`, `rememberLook` at every `PrismTheme` call.
- **Themes, the planned rounds (Phosphor icons, Meniscus bar, motion characters): done in beta70** as choices in You → Style for any theme rather than per theme (N-157). Still open from that plan, if the owner wants them: the Meniscus ball blending to each tab's colour, and the motion video's extra rules (menus grow from their button, rolling digits, shaped skeletons, the cheating progress bar).
- **beta64:** `2.0.0-beta64`, versionCode **274**, commit `M64` on `main`: pages slide side by side on a no-bounce spring, titles and switches pinned in views (`design/PageMotion.kt`, `HeaderPin`; N-140), replacing beta63's circle.
- **beta63:** `2.0.0-beta63`, versionCode **273**, commit `M63` on `main`: one page motion everywhere (`design/PageMotion.kt`: `PageSwitch`, `PageFrame`; N-139). The owner said everything before it was fixed.
- **beta62:** `2.0.0-beta62`, versionCode **272**, commit `M62` on `main`: Copy code on the pairing code window (N-138).
- **beta61:** `2.0.0-beta61`, versionCode **271**, commit `M61` on `main`: Remote access reads the phone's VPNs itself (`vpnLinks`, `vpnName`, `vpnNote`), so a connected Tailscale shows with the hub off (green, Start hub); tunnel notes for a hub that's off; bore uses the saved port (N-137).
- **beta60:** `2.0.0-beta60`, versionCode **270**, commit `M60` on `main`: the player's full-screen button follows known shapes only (N-135); views (`SubTabs`) and tabs (`TabPage`) switch without reloading the page, only the highlight moves (N-136); the side turn and deeper-page slides stay (owner's answers).
- **beta59:** `2.0.0-beta59`, versionCode **269**, commit `M59` on `main`: the owner's Hub redesign, round one (N-128 … N-134): phones join one hub once and share with anyone in the room (`Sharing.kt`: `HostRoom`, `JoinedRoom`; `ShareScreen.kt`), Hub tab with state, connecting, devices and remote access, Broadcast tab (Go live / Watch), `HubIndicator` in the top bar, `TopBanner` notices for files sent to you. The owner said "we'll move to the next tab if everything goes right".
- **Done in beta69 (was waiting for the owner):** the privacy policy's text for joining a hub and sharing in a room (PRIVACY.md lines on "Sending to another phone" and "Receiving files" describe beta55). Editing it was held back for the owner's OK (CLAUDE.md); once given, bump `PrivacyScreen.VERSION` and copy PRIVACY.md to `app/src/main/assets/privacy.md`.
- **beta58:** `2.0.0-beta58`, versionCode **268**, commit `M58` on `main`: every code window has only Done (N-127).
- **beta57:** `2.0.0-beta57`, versionCode **267**, commit `M57` on `main`: new uploads stream without a restart (N-125) and an upright video after a wide one keeps its shape (N-126).
- **beta56:** `2.0.0-beta56`, versionCode **266**, commit `M56` on `main`: Folder backup's crash when adding a folder (expedited + charging, N-124) and whole folders to the cloud from Files (N-123).
- **How to build here (owner asked about "2 tasks running", beta56):** run the checks in the foreground in two steps, each under the 10-minute tool limit: `:app:testDebugUnitTest` (all tests), then `:app:lintDebug :app:assembleOptimized`. No background build and no watcher (they showed as two running tasks and cost extra turns). Focused `--tests` runs while working; the full suite once before each commit.
- **The owner's design standards:** `.claude/skills/personal-app-standards/SKILL.md` (v1.2); use it for UI work.
- **beta55:** `2.0.0-beta55`, versionCode **265**, commit `M55` on `main`: files sent to PRISM ask in a pop-up wherever you are, with a notification in the background; no transfer codes (the owner's call, N-119); Receive's code can stop and the viewer code sheet is Done only (N-120); equal-width `ButtonRow`s across the app (N-121); web Send rows fit (N-122).
- **beta54:** `2.0.0-beta54`, versionCode **264**, commit `M54` on `main`: the web hub's tabs evenly spread with centred names on phones (N-118).
- **beta53:** `2.0.0-beta53`, versionCode **263**, commit `M53` on `main`: the Hub's first round (owner's list): audio and subtitle choice in the web player (`BroadcastTracks`, N-116), video-only broadcasts with files added on air (N-115), the web player's phone layout (N-114), the web hub's Receive page and the end screen's Exit (N-117), Hub motion (N-117), whole tap rings (N-112), drawn checks (N-113).
- **The browser's certificate warning (owner asked, beta53):** not changed. Options to offer: keep the Trust step (Hub → Connect, the warning goes away once PRISM's certificate is installed); a one-tap certificate download page; plain HTTP (no warning page but unencrypted, a security change); a real certificate needs a domain and renewing, against "no PRISM server". Needs the owner's decision.
- **beta52:** `2.0.0-beta52`, versionCode **262**, commit `M52` on `main`: the full-screen swipe zones show the first time only, no zone lights up on later swipes (N-111).
- **beta51:** `2.0.0-beta51`, versionCode **261**, commit `M51` on `main`: full-screen swipe zones (left brightness, right volume, middle swipe down minimizes; N-109), a cloud document's progress on its row while it opens (N-110), connection health on phones that cut PRISM's sockets (Phone paused, reconnect at once when unblocked, when stuck 20 s or back on screen; file traffic counts as connected) and a Reconnect button (N-107), a phone-maker background guide with settings intents only (N-108). The owner said this finishes the Cloud side.
- **Offer the owner (needs their OK, privacy policy):** `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` for a one-tap "let PRISM run in the background" dialog. Not added in beta51 (N-108).
- **beta50:** `2.0.0-beta50`, versionCode **260**, commit `M50` on `main`: video cards two to a row in Files → Videos and Cloud → Videos (`VideoTile`, `videoRows`; N-105), cloud Kinds Photos/Videos/Audio/Documents (no Backups), songs stream right after upload (N-106), generic-type files sorted by extension. beta49 (`M49`) fixed the Library crash (ICU regex, N-104); beta48 the mini bar flash (N-103).
- **Next:** versionCode **287**, versionName `2.0.0-beta77` (or the stable `2.0.0` when the owner says so), commit `M70: …`, decisions from **N-170**.
- **Waiting for:** the owner's phone test of beta53 (Hub) and beta52/beta51 (and whether the drops in recents stop on HyperOS 4 with the guide's switches on). From beta50: Ask whether old songs show under Cloud → Audio now (if not, under Documents, and with what file ending); the "gone" report wasn't confirmed.
- **beta47 delivered** (the owner's list, with VLC and YouTube recordings as examples; "don't copy, get the base idea"):
  1. Locked player: one tap shows the overlay (name, times, progress line, slider), the next tap hides it; a swipe only shows it; 5 s auto-hide. `SwipeToUnlock` (design/Media.kt) nudges on a tap, fills a trail, fades the label, glints at rest (N-99).
  2. Minimized **video** floats in a rounded box of the video's own shape (`FloatingVideo`, `MiniBox` in MiniPlayer.kt): pause, close, progress line; drag sideways → other corner, drag down → close, tap or swipe up → open. **Songs keep the old mini bar** (the owner: "keep the audio player layout as it is") (N-100).
  3. Shrink/grow: Back, the chevron or a swipe down shrinks the picture onto the box's spot (`PlayerUi` `shrink` 0..1), then the app shows the box there; opening from the box grows the player out of it (`PlayerActivity.expand(context, from)`, `FROM_MINI` extra, `res/anim/player_fade_in.xml`). The shell skips the box's entrance within 1.5 s of a handover (`MiniBox.handedOver()`) (N-100).
  4. Library videos two to a row like VLC (`videoGrid`, `VideoCard`, `resolutionLabel` in LibraryScreen.kt); similar names grouped (`VideoGroups.kt`, chip **Group series**, prefs `prism.library`/`group`) (N-101).
  5. Player motion: staged control entrances, cover crossfade, sliding song names; `PrismRadius.media` = 16 dp (N-102).
- **Untested on a real phone (tell the owner if asked, fix first if they report it):**
  - The real hand-over between the two activities (player shrinks → finishes → box appears in MainActivity). Tests cover each half only. A flash or jump there is the most likely report.
  - Video inside the floating box (TextureView renders nothing under Robolectric).
  - From full screen the shrink targets the landscape corner, then the phone rotates back to portrait.
- **Next after the owner's tests:** small UI touches, interactions and ease of use. The owner said the Cloud side is done; the **Hub side** is next.

## The owner's standing instructions

- *"Always after doing a change, push the source code to my github repo (PRISM) and send me the apk file to test."*
- Work on **`main`** only (owner, 2026-12-03). The old branch `ccr-2e701641-hxseha` is unused.
- Every release, in the same commit as the code:
  - `app/build.gradle.kts`: bump `versionCode` and `versionName`.
  - `CHANGELOG.md`: new section at the top with **Changed** and **Test this** (first line: "**You → PRISM** reads `<version> (<code>)`").
  - `docs/ROADMAP.md`: a table for the beta (✅ code + tests, N-xx).
  - `docs/DECISIONS.md`: a row per choice (next number **N-170**).
  - `docs/STATUS.md`: the "Written …" line and a row in Done.
  - `README.md`: the status line and the three APK names.
  - `RECALL.md`: a row (owner's words, what was built) and the **Version** line.
  - This file: last release and next versionCode.
- Privacy policy changes: ask the owner first, bump `PrivacyScreen.VERSION`, copy `PRIVACY.md` to `app/src/main/assets/privacy.md` (a test checks both).
- Send the arm64 optimized APK renamed `PRISM-<version>-<code>-arm64-v8a-optimized.apk`, plus the relevant screenshots from `app/build/screenshots/`.
- The final message explains each change plainly, says what was and wasn't tested, and asks the owner to test.

## How the owner works

- Tests on a **Xiaomi phone, Android 17 (HyperOS)**. It caches app icons; an old icon after an update is the phone, not the APK.
- Reports with short messages, screenshots and screen recordings. Examples from other apps (VLC, MX Player, YouTube) mean "the base idea", never a copy.
- Choices they made that must stay:
  - ±10 s skip: the badge replaces the button in place and counts up (+20, +30…) on repeated taps; no label under the button (beta41).
  - Subtitles: plain white text, no black background, a little low (beta43).
  - Folder backup uploads folders at the top of the cloud, no extra "Folder backup" folder (beta43).
  - Built-in Telegram API ID: declined ("a bit risky"); PRISM asks for the user's own. If it ever returns: env vars `PRISM_TELEGRAM_API_ID`/`PRISM_TELEGRAM_API_HASH`, never in the repo or chat.
  - Clipboard paste prefetch: dropped for privacy.
- **When something breaks, ask for the beta log** (You → Beta log → Share log, test builds only). It never contains codes, passwords, passphrases, PINs, keys, phone numbers, message text or cloud/file names (N-51); `MediaIndex.redact` strips paths and names from FFmpeg output. Keep it that way.

## Build in the cloud container

```sh
export ANDROID_HOME=/root/android-sdk   # a fresh container may not have it: install the command-line tools there, then
# sdkmanager --sdk_root=/root/android-sdk "platforms;android-36" "build-tools;36.0.0" "platform-tools"
# Maven Central answers 429 here: the init script routes it through Google's mirror. Full run ≈ 7 min.
timeout 590 ./gradlew --init-script tools/cloud/mirror.gradle :app:testDebugUnitTest :app:lintDebug :app:assembleOptimized --console=plain > build.log 2>&1
# Focused tests while working:
./gradlew --init-script tools/cloud/mirror.gradle :app:testDebugUnitTest --tests '*Beta47Test*' --console=plain
```

- APK: `app/build/outputs/apk/optimized/app-arm64-v8a-optimized.apk`. Check it with `/root/android-sdk/build-tools/36.0.0/aapt2 dump badging <apk> | head -1`.
- Test count: sum `tests/failures/errors` over `app/build/test-results/testDebugUnitTest/*.xml` (beta76: 422 tests, 2 skipped, 0 failed).
- **Regexes:** Android runs ICU regex, stricter than the JVM tests (a bare `}` crashes on the phone only). Escape braces; `Beta49Test` scans every literal. To check a pattern for real: the build machine has `libicui18n.so.74` (declare `uregex_open_74` in a small C file and link it).
- Screenshots: Robolectric draws the decorView into `app/build/screenshots/*.png`; look at them after UI changes. Dialog windows (GlassDialog) and video surfaces aren't captured.
- Web pages: serve `app/src/main/assets/hub/` with `python3 -m http.server` and check with Playwright (preinstalled Chromium) in both colour schemes.
- TDLib from JitPack (`com.github.tdlibx:td:1.8.56`), limited by `exclusiveContent` in `settings.gradle.kts`, pinned by SHA-256 (`verifyTdlib`).
- NewPipe Extractor fix for a YouTube change: bump `newpipe` in `gradle/libs.versions.toml`, update the two SHA-256 pins in `app/build.gradle.kts`, run `PRISM_LIVE_YOUTUBE=1 ./gradlew :app:testDebugUnitTest --tests '*FastYouTubeLiveCheck*'`.

## Player: how it fits together (most recent work)

- `PlayerActivity` (its own activity) hosts `PlayerUi`; `MainActivity` hosts the shell and the mini player. Both talk to `PlaybackService` through the shared `PlayerLink` MediaController.
- Video picture: `VideoSurface.kt` (`VideoSurface`, `SurfaceArbiter`, FULL/MINI). **Never use Media3's `PlayerSurface`** with the shared controller (it attaches once; black picture, N-88). The floating box uses `texture = true` (TextureView follows rounded clipping; SurfaceView doesn't).
- `ScreenKind` decides music vs video screen; Media3 keeps stale tracks/size while `setMediaItems` masks (N-87).
- Long MKVs without a usable index: `MatroskaSeeking.kt` (`PrismExtractors`, `SeekingMatroskaExtractor`, binary search by cluster time) (N-97). `MediaIndex.kt` adds an index with FFmpeg (N-96). The MediaController ignores seeks when the item isn't seekable.
- Lock: `PlayerUi` locked overlay with a custom `awaitEachGesture` handler (Compose's `detectTapGestures` counts a swipe that ends in bounds as a tap). Rotate lock: `PlayerRotation`, prefs `prism.player`/`rotationLocked` (N-98).
- `MiniBox` geometry (size from screen width and aspect, corner rect above the tab bar) is shared by `FloatingVideo` and the shrink in `PlayerUi`, so both land on the same pixels.
- Tests: `Beta38…Beta47Test`, `PlayerScreenshotTest`, `VideoGroupsTest`. For mid-animation checks set `compose.mainClock.autoAdvance = false` before the click.

## The app (code map)

- **App-wide:** `CrashLog.kt`, `AppLock.kt`, `PrismLog` (beta log), `SystemCheck.kt`.
- **Frame:** four sides in `ui/shell/Destination.kt`, `ui/shell/PrismShell.kt` (side turn, tab slides, mini slot), `ui/shell/Page.kt`, `AppChrome.kt`, `SidesMenu.kt`, `WelcomeTour.kt`, `design/PrismOverscroll.kt`.
- **Media side:** `DownloadScreen`, `QueueScreen`, `LibraryScreen` (+ `VideoGroups`), `SettingsScreen.kt`, `PlayerActivity`/`PlayerUi`/`MiniPlayer`/`VideoSurface`, `FastYouTube.kt`, `ImageViewer.kt`, `MediaGrid.kt`.
- **Hub side:** `HubScreen.kt`, `PhoneSend.kt`, `QrScan.kt`, `HubRuntime`, `HubHttp`, `HubAccess`, `BroadcastActivity`, `ScreenCaster`/`ScreenFeed`, web pages in `assets/hub/`; watching another phone in `watch/`.
- **Cloud side:** `cloud/` (`Cloud`, `CloudCrypto`, `CloudIndex`, `CloudEngine`, `Telegram`, `SafeLock`, `CameraBackup`, `CloudReader`/`CloudStreams.kt`), `CloudScreen.kt`, `Explorer.kt` (shared with Files).
- **Files side:** `FilesScreen.kt`, `files/PhoneFiles.kt`, `files/ApkInstaller.kt`.
- **Design kit:** `design/` (tokens `PrismSpace`/`PrismRadius`/`PrismColors`/`Prism.type`, controls, `Media.kt`, `Feedback.kt`, `Alerts.kt`, `PrismMark`). No `androidx.compose.material*`, ever.
- **Logo:** `tools/logo/` regenerates `design/PrismMark.kt`, launcher vectors and web `brand.png`.

## Before a public release

TDLib built from official source, release signing with the owner's key (never in the repo), then open source and desktop per `docs/FUTURE.md`. `reference/` (V1.2.0 source) stays out of the repo; it's only in the owner's zips.
