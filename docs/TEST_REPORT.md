# Test report · 2.0.0-beta08

Built and tested on 2026-12-03 in a Linux container: 4 CPUs, JDK 21, Android SDK 36, and Robolectric runtimes for Android 11 (API 30) and Android 16 (API 36). **There was no phone or emulator.** Nothing in this report was run on a real device. Everything a phone must confirm is under **Not tested**.

## Automated

**155 tests: 154 passed, 0 failed, 1 skipped on purpose** (the transfer benchmark, which runs only when `PRISM_BENCHMARK=1`). **Lint: no issues** (`NewApi`/`InlinedApi` at minSdk 30 included). The debug and optimized APKs build.

| Suite | What it proves | Brief / audit |
|---|---|---|
| `DestinationTest` (4) | Tabs are exactly Download, Queue, Library, Vault, Hub; routes are unique; a removed route (old Tools pages) falls back to the start page; the saved picker request survives encoding | §4, F-02 §2.7 |
| `QueueCardsTest` (4) | Filters split jobs into Active, Done and Failed (cancelled goes under Failed); screenshots of each filter | §6 |
| `DownloadNoticeTest` (8) | yt-dlp progress → one forward-only percentage across video+audio parts; speed and time left; plain names for each processing step; the notification's text, progress, Cancel action and Queue intent for the right job; the final summary | §7 |
| `ArtworkTest` (5) | Cover commands per format, the Opus picture block, the companion-cover store and its size cap, the cover surviving a restart. **Runs the real desktop FFmpeg 6.1.1**: a cover is embedded into MP3, M4A, FLAC and Opus, `ffprobe` finds it, the song's title survives, and a companion is extracted | §8 |
| `HubTrustTest` (3) | The fingerprint equals `sha256sum` of the exported `.cer`; every platform's steps name the file, a fingerprint check and a trust step; screenshot of Connect | §9 |
| `NativeLinkTest` (13) | Fast transfer over real sockets, both ways. Pairing by J-PAKE with a loosely typed code. Wrong codes get 403, count against the limit and lock out after 6. No code means no pairing. **An impostor sender that doesn't know the code is rejected by the receiver.** Another CA, or a certificate for another address, is refused before any request. A forged or revoked token gets 401. Offers need the transfer code. Resume from a kept part. A wrong kept part is caught by SHA-256 and deleted. Shared vs private vs other devices' files. Revoke cuts a running transfer. A session that ends mid-file leaves a clean part that resumes after pairing again. **Sending to the host:** nothing uploads until the host accepts with the code (a wrong code is refused). An upload cut after 1.5 MiB resumes at the host's 1 MiB and arrives byte-identical. A resume with different bytes fails the SHA-256 check and the offer fails. Cancelling withdraws the offer and deletes the host's partial copy. MB/s and time left | §10 |
| `LinkReceiverTest` (3) | The joined phone's logic **with Conscrypt (Android's TLS) on both ends**: wrong code, pairing, list, save through the real `publish()` into Received, Cancel deleting the part; **sending a file**: the code appears, the host accepts it, the upload starts by itself and arrives byte-identical; Unpair; screenshots of the panel before pairing and with transfers both ways | §10 |
| `HubAddressTest` (3) | What the hub binds to and puts in its certificate. Wi-Fi, Ethernet, hotspot, tethering and Wi-Fi Direct: yes. `tun` (Android VPN apps), `tailscale`, `wg`, `zt`, `ppp`, `ipsec`, mobile data and point-to-point links: no. Only private and link-local IPv4: never Tailscale's 100.64/10, public addresses or IPv6 | §12 |
| `NearbyLinksTest` (8) | Teardown before every switch, 3 s timeout, double tap is idempotent, Stop clears state, group info and band, plain-language errors, join/disconnect, Direct turned off | F-01, §10 |
| `PrivateCodeTest` (6) | Lifetimes per code type, offer lifetime decoupled, Show vs New code, 3 s rotation grace, server status and failure reasons. **Real HTTPS**: pair → 403 → wrong code rejected → right code unlocks → reuse and other device rejected → expired rejected | F-02 |
| `LocalHubTest` (5) | Pairing, rate limit, sessions, transfers with resume and SHA-256 check, codes scoped to one file and one viewer, HTTPS pairing + Range seek + cross-origin block | F-02, F-07 |
| `PlainHttpTest` (1) | Plain `http://` on the hub port gets a 301 to `https://`; HTTPS still served on the same port | F-07 |
| `BroadcastTest` (5) | **Real HTTPS**: player page, OTP, single use, viewer role can't use other routes, Range 206, ETag 304, SRT→VTT, Remove/Stop end access, viewer limit, 4 h expiry, moved source → 410 | F-11 |
| `CloudTest` (12) | **PRISM Cloud (N-31).** Files round-trip at every segment boundary (0 B to 3 MiB + 77); a wrong key, one flipped bit, a dropped last segment, swapped segments and non-PRISM data are all refused; any segment decrypts on its own. The keychain opens with the passphrase or a loosely typed recovery key (lower case, spaces, O/0 and I/1 mixed up), a typo in the recovery key is caught by its checksum, a new passphrase keeps the master and recovery keys, and planted Argon2 settings that would exhaust memory are refused. Log entries hide folder names and can't be read with another key or in the other space. The index refuses moving a folder into itself and deletes subtrees. **Against an in-memory channel:** an encrypted 2.6 MB file spans three parts and the channel contains **no folder name, file name, content or preview**; it downloads intact with its preview; unencrypted folders upload with real names; a second phone with the same key sees the same tree after renames, a stranger with another key sees nothing, and deleting a folder deletes its files' messages; a network failure after two parts deletes them again and leaves no entry and no temp files; a swapped download fails the SHA-256 check. **Camera-roll backup:** folder scopes (camera, screenshots, everything), month folder names, and a backed-up photo's key reaching another phone's index without appearing in the channel | Owner request |
| `ScreenFeedTest` (7) | **Screen sharing (N-29).** The codec string comes from the SPS; a viewer starts with the format and waits for a key frame, and SPS/PPS ride in front of every key frame; **a viewer that stops reading drops ~4 MB of backlog and resumes at the next key frame without blocking the encoder or other viewers**; closing ends every stream with a reason; idle streams get pings. **Real HTTPS**: Everyone-on-Wi-Fi join without a code → live stream (`application/octet-stream`, `no-store`) → key frame arrives → **Remove cuts the stream at once** → Stop closes the feed; With-a-code mode refuses a wrong code and accepts the viewer OTP; watch party is refused for a screen broadcast | Owner request |
| `BoardPartyTest` (3) | Clipboard cleaning, limits and permissions; watch-party position, pause and state | Hub |
| `HubLifecycleTest` (2) | Stop cancels the hub's own jobs without blocking; late jobs are cancelled at once | F-05 |
| `OutboundPolicyTest` (8) | Only public addresses, including after redirects and inside IPv6; mixed DNS answers rejected | F-03 |
| `ConvertCommandTest` (12) | The hub's browser **convert** action: track rules, quality, cover art, local-only input, container detection, free space, progress, last error lines | F-04 |
| `PlaylistScheduleTest` (4) | Channel → Videos tab, playlist parsing, start times, readiness by time and Wi-Fi | Downloads |
| `Android11ScreensTest` (7) | Download, Queue, Library, Vault, Hub, Nearby gate and Settings draw on an **Android 11** runtime | minSdk 30 |
| `ScreenshotTest` (7) | The same screens on Android 16, with no Material | F-13, F-14 |
| `RemoteAccessTest` (5) | **Remote access (N-35).** Public addresses parse strictly; VPN listening is opt-in and only private or 100.64/10 addresses on VPN interfaces (mobile data and public addresses never); the certificate carries tunnel host names as dNSName next to IP addresses. **End to end:** a stand-in bore server (challenge, Hello, Connection ids, Accept, raw bytes), PRISM's bore client with the right secret, and a real HTTPS hub: a TLS request through the tunnel is refused for an unlisted Host and answered once the tunnel's host is accepted; a wrong secret is refused. 30 wrong codes from 30 addresses pause pairing for a new address too | Owner request |
| `PrivacyTest` (2) | The policy in the app is byte-for-byte PRIVACY.md, its version matches the one the app asks about, and its short version renders without Markdown (N-36) | Owner request |
| `SafeScreensTest` (5) | The Safe's setup, lock (with an error) and recovery-key screens render (N-33); the Cloud home's hero and Safe cards in light and dark (N-37) | Owner request |
| `PlayerScreenshotTest` (6) | The player screen with fake media: a song with a cover (colour-lit) in light and dark, a song without one, a video in portrait with Up next in light and dark, and landscape full screen (N-30, N-37) | Owner request |
| `PrismIntroTest` (3) | The app opens once whether the intro film completes or fails | F-15 |
| `BetaTest` (3) | MP4Vault V2 interop with the Python reference vault | Vault |
| `GlassMathTest` (3) | Glass math | — |
| `NativeLinkBenchmark` (1, opt-in) | See below | §10 |

Screenshots (`app/build/screenshots/`) were looked at after each UI change, including (beta08) every tab in the new light look, the dark Cloud home, the dark player and Android 11: Queue filters, Vault tab, Hub Connect, Nearby Fast transfer before and after pairing, and (beta06) the four player screens.

## Checked on this machine (not on a phone)

- **Certificate trust in a real browser.** PRISM's own code made a CA and leaf. Headless Chromium on an untrusted profile failed with `net::ERR_CERT_AUTHORITY_INVALID`, as expected. After importing the exported `.cer` into that profile's NSS store (`certutil -A -t "C,,"`, the Linux steps on the Connect page), the same address answered 200 over HTTPS. Strict verification works, and the Linux steps do what they say.
- **Covers with real FFmpeg.** See `ArtworkTest`. Android's FFmpeg build wasn't run.
- **Transfer benchmark.** Brief §10 says benchmark first. It runs with `PRISM_BENCHMARK=1 PRISM_BENCHMARK_MIB=256 ./gradlew :app:testDebugUnitTest --tests '*NativeLinkBenchmark*'`. It moves the same 256 MiB file over loopback through the same TLS stack (JDK SunJSSE) four ways:
  - the browser's download (`GET /api/file`)
  - the browser's upload exactly as `transfer.js` does it: offer, approval, 1 MiB `PATCH` requests on one kept-alive connection, then `finish`, where the hub re-hashes the file
  - the native link's download (one TLS stream, hashed as it arrives)
  - the native link's upload (one TLS stream into the hub's 1 MiB pieces, hashed as it is written)

  Latest run (the browser-upload fix and both native directions included):

  | 256 MiB, loopback | Round 1 (cold JIT) | Round 2 | Round 3 |
  |---|---|---|---|
  | Browser download | 299 MB/s | 628 MB/s | 579 MB/s |
  | Browser upload, 1 MiB chunks | 245 MB/s | 290 MB/s | 325 MB/s |
  | Native download (with SHA-256 and fsync) | 295 MB/s | 215 MB/s | 279 MB/s |
  | **Native upload** (with SHA-256) | **440 MB/s** | **471 MB/s** | **573 MB/s** |

  SHA-256 alone runs at about 1,000 MB/s on this CPU.

  **The fix it found.** Before `TCP_NODELAY` (64 MiB runs), the browser upload reached only **19–21 MB/s**, about 48 ms per 1 MiB chunk. That was Nagle's algorithm on the hub's split response waiting for the client's delayed ACK, and it happened with the client's own Nagle off too, as in a browser. After the fix the same run gave 171–293 MB/s. Real browsers delay ACKs as well (Windows by up to 200 ms), so phone↔browser uploads on Wi-Fi were capped by this.

  **What these numbers can't show.** Loopback has no radio and almost no latency. They show each path's own overhead, and all of these are far above what Wi-Fi Direct carries (tens of MB/s). The native upload beats the browser's because it has no per-chunk request and no second read of the whole file. The native download does the most work per byte here (hashing, writing and fsync on one thread), so it is slower than the browser's download on loopback. On a phone the link is the limit. Its benefits there are no per-chunk round trips, no certificate to install, resume and an end-to-end checksum. Whether it is actually faster than the browser path must be measured on two phones. Until then it ships **off by default**, as the brief says. The container has no `tc`, so Wi-Fi latency couldn't be emulated.
- **Smoothness pass (after the owner reported lag on the beta05 debug APK).** There's no phone or emulator here (no KVM), so frame rates could not be measured. What was checked:
  - The **optimized** APK (`aapt2`, `apksigner`, zip listing) is not debuggable. It has the same package (`dev.nostafobic.prism.debug`) and signer as the debug APK, so it installs over it. It contains `assets/dexopt/baseline.prof` and ProfileInstaller. Its 7 native libraries (yt-dlp, FFmpeg, Python) are byte-identical to the debug APK's.
  - The light field painted at 1/8 size and stretched matches the full-size version: the largest pixel difference on Library, Download, Queue and Android 11 Library screenshots is 2 levels out of 255.
  - The Settings screenshot shows the new Live blur row.
  - All suites still pass.
- **beta06 web player and live screen in a browser.** A mock hub (Node) served the real `watch.html`, `watch.css`, `watch.js` and `live.js` with the hub's CSP, and headless Chromium drove them at 1366×860 and as a 390×844 touch phone:
  - gate with the 8 code boxes, auto-join on the 8th character, library grid and list, folders, search, sort and select, a video and a song, speed and settings menus, the shortcut sheet, resume, idle hiding of the controls
  - touch: one tap shows/hides the controls, a double tap on the right third skipped 2.4 s → 12.7 s
  - watch party: the viewer switched to the host's file and was at 6.7 s for a host position of about 6.5 s; the banner went away when the party ended
  - **live screen**: a real H.264 High-profile stream (libx264, 1280×720, 30 fps, no B-frames) in PRISM's frame format was decoded by WebCodecs and drawn at 29–31 fps, about 4.7 Mbps, with no page errors, on desktop and phone sizes
  - fixed from those screenshots: the song poster was clipped, the LIVE badge overlapped the title, phone controls overflowed, and taps on the title strip were ignored
  - Not covered here: sound (headless has no audio device), Safari and Firefox, and a real phone encoder.
- **Web hub (from beta04, unchanged here).** Watch-party sync was checked in Chromium, with the viewer within 0.2 s of the host. The broadcast player ran in Chromium against a mock of the hub. `node --check` passes on all JS files.

## Device-tested

Nothing was run on a device from the build container. Results the owner reported from their own phone:

- **Scrolling and tab switching (build 206, optimized APK): "Finally fixed."** The lag reported on the beta05 debug APK is gone. The phone model, Android version, Live blur setting and Smoothness numbers are not reported yet.

## Not tested (owner checklist)

Brief §3 asks for a beta04 baseline on real phones before changes. That baseline could not be run here and is still owed. Use at least an Android 11 phone, your current phone and a second phone. Record the model, Android version, RAM, network and band, the PRISM build, the file size and the exact steps.

- [ ] **Baseline flows** (beta04, then beta05):
  - cold launch, intro, Download, link analysis, video and audio download
  - Queue progress, cancel, retry, finish, open the saved file
  - the notification in the foreground, in the background and with the screen off
  - scheduled and Wi-Fi-only downloads with PRISM closed
  - Library scan, thumbnails, playback and background controls
  - Hub start/stop, browser connection, first-time certificate trust, file transfer, clipboard, broadcast and watch party
  - Nearby Send/Receive and phone-to-phone transfer, including disconnect, reconnect and cancel
  - Vault create, restore, verify and scan
- [ ] **Smoothness on the optimized APK** (the owner reported lag on the debug APK). Scroll a long Library and switch tabs quickly, then read Settings → Smoothness. Do it with Live blur on and with it off. Note the phone model, the screen refresh rate, and the p50, p95 and janky % per tab.
- [ ] **beta05 items:** every **Test this** entry in [CHANGELOG.md](../CHANGELOG.md) (tabs and Vault, smooth switching with Settings → Smoothness numbers, Queue filters and cards, notification, covers, trust steps per platform, browser upload speed, Fast transfer).
- [ ] **Fast transfer numbers** for the brief's before/after, with the same two phones, the same 1–2 GB file and the same band:
  - browser path: Open sender's hub → download, and upload from the joined phone
  - Fast transfer, both directions

  Record MB/s, the band, and any failure.
- [ ] Android 11: the app opens, the intro plays, glass is Static, and Nearby asks for Location.
- [ ] **beta06 items:** every **Test this** entry under 2.0.0-beta06 in [CHANGELOG.md](../CHANGELOG.md): screen sharing in both modes, each quality, with and without sound, rotation, Remove and Stop; the new app player and its gestures; the new browser player on a laptop and a phone; press and haptics.
- [ ] **Screen sharing on Android 14+ and Android 11**: the consent prompt, the notification with **Stop sharing**, and that sharing keeps going with the screen on while PRISM is in the background. Note the delay a viewer sees (wave a hand over a stopwatch app) and the phone's temperature after 10 minutes.
- [ ] Player: background audio, lock-screen controls, picture-in-picture (auto on Android 12+), sleep timer.
- [ ] Share sheet from YouTube: the sheet appears and the link is queued.
- [ ] Bring-your-own tunnel ([GUIDE.md](../GUIDE.md#away-from-home-your-own-tunnel)) on a real tailnet through a home subnet router. It is checked only in code and unit tests.

## Known issues and limits

- **Remote access (beta07):** the bore client follows the published protocol and passes against a stand-in server written from it; the real bore.pub (or the `bore` program, which couldn't be built here) and Tailscale on a phone still need checking.
- **Camera-roll backup (beta07):** WorkManager triggers, MediaStore scans, permission prompts and "Free up space" need a phone.
- **Safe (beta07):** fingerprint prompts, `FLAG_SECURE`, removing originals and auto-lock need a phone. Playing a Safe video or song shows its file name in the media notification and on the lock screen, like any media; a later step can hide it.
- **PRISM Cloud (beta07):** the real Telegram sign-in, channel creation, uploads and downloads can't run here (TDLib is an Android library and this container can't reach Telegram); they're covered by the engine tests against an in-memory channel and need a phone. Downloads first fetch all parts into Telegram's cache and then decrypt, so a large file needs about twice its size in free space for a moment. The TDLib library is a community prebuild pinned by checksum; building it from Telegram's source is due before a public release.

- **Screen sharing (beta06):** apps that set `FLAG_SECURE` (banking, many streaming apps) show black to viewers, and apps that opt out of playback capture are silent; Android decides both. Sound needs WebCodecs audio in the viewer's browser; older Safari shows the picture without sound. Each viewer gets its own stream, so 1080p to many viewers on weak Wi-Fi will skip frames (each slow viewer skips to the next key frame on its own).

- **Fast transfer forgets its pairing when the hub stops.** This is deliberate: pairing lives in memory only. To resume after a hub restart, pair again and then tap Resume. Kept parts are deleted after 3 days.
- **Saving a received file copies it once more** (from PRISM's private part file into Received). That's extra time on very large files after the transfer bar reaches 100% ("Saving…").
- **A VPN app on the phone doesn't expose the hub.** Tailscale, ZeroTier or WireGuard running on the phone itself gets no hub, by design (`HubAddressTest`). Pairing codes appear only on the phone's screen, so remote pairing needs someone with the phone. See the tunnel guide.
- **Test-only:** Robolectric's MediaStore puts `video/*` under Movies and refuses `Download/`, which real Android 11+ allows for the Downloads collection. `LinkReceiverTest` uses a generic file type for that reason. The SunJSSE TLS server can't run inside Robolectric's sandbox, so that test uses Conscrypt on both ends.
- yt-dlp follows its own redirects, and a DNS-rebinding window of a few milliseconds remains for subtitle downloads. A local filtering proxy (roadmap stretch) would close both.
- Browsers can't play some MKV/HEVC/FLAC files; the player says so. On-demand remux is deferred (D-7).
- Broadcast viewers must trust the hub's certificate, the same as paired browsers (D-3, N-22).
