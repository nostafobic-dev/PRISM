# Test report · 2.0.0-beta05 (in progress)

Built and tested on 2026-12-03 in a Linux container: 4 CPUs, JDK 21, Android SDK 36, and Robolectric runtimes for Android 11 (API 30) and Android 16 (API 36). **There was no phone or emulator.** Nothing in this report was run on a real device. Everything a phone must confirm is under **Not tested**.

## Automated

**121 tests: 120 passed, 0 failed, 1 skipped on purpose** (the transfer benchmark, which runs only when `PRISM_BENCHMARK=1`). **Lint: no issues** (`NewApi`/`InlinedApi` at minSdk 30 included). The debug and optimized APKs build.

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
| `BoardPartyTest` (3) | Clipboard cleaning, limits and permissions; watch-party position, pause and state | Hub |
| `HubLifecycleTest` (2) | Stop cancels the hub's own jobs without blocking; late jobs are cancelled at once | F-05 |
| `OutboundPolicyTest` (8) | Only public addresses, including after redirects and inside IPv6; mixed DNS answers rejected | F-03 |
| `ConvertCommandTest` (12) | The hub's browser **convert** action: track rules, quality, cover art, local-only input, container detection, free space, progress, last error lines | F-04 |
| `PlaylistScheduleTest` (4) | Channel → Videos tab, playlist parsing, start times, readiness by time and Wi-Fi | Downloads |
| `Android11ScreensTest` (7) | Download, Queue, Library, Vault, Hub, Nearby gate and Settings draw on an **Android 11** runtime | minSdk 30 |
| `ScreenshotTest` (7) | The same screens on Android 16, with no Material | F-13, F-14 |
| `PrismIntroTest` (3) | The app opens once whether the intro film completes or fails | F-15 |
| `BetaTest` (3) | MP4Vault V2 interop with the Python reference vault | Vault |
| `GlassMathTest` (3) | Glass math | — |
| `NativeLinkBenchmark` (1, opt-in) | See below | §10 |

Screenshots (`app/build/screenshots/`) were looked at after each UI change: Queue filters, Vault tab, Hub Connect, and Nearby Fast transfer before and after pairing.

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
- [ ] Player: background audio, lock-screen controls, picture-in-picture, sleep timer.
- [ ] Share sheet from YouTube: the sheet appears and the link is queued.
- [ ] Bring-your-own tunnel ([GUIDE.md](../GUIDE.md#away-from-home-your-own-tunnel)) on a real tailnet through a home subnet router. It is checked only in code and unit tests.

## Known issues and limits

- **Fast transfer forgets its pairing when the hub stops.** This is deliberate: pairing lives in memory only. To resume after a hub restart, pair again and then tap Resume. Kept parts are deleted after 3 days.
- **Saving a received file copies it once more** (from PRISM's private part file into Received). That's extra time on very large files after the transfer bar reaches 100% ("Saving…").
- **A VPN app on the phone doesn't expose the hub.** Tailscale, ZeroTier or WireGuard running on the phone itself gets no hub, by design (`HubAddressTest`). Pairing codes appear only on the phone's screen, so remote pairing needs someone with the phone. See the tunnel guide.
- **Test-only:** Robolectric's MediaStore puts `video/*` under Movies and refuses `Download/`, which real Android 11+ allows for the Downloads collection. `LinkReceiverTest` uses a generic file type for that reason. The SunJSSE TLS server can't run inside Robolectric's sandbox, so that test uses Conscrypt on both ends.
- yt-dlp follows its own redirects, and a DNS-rebinding window of a few milliseconds remains for subtitle downloads. A local filtering proxy (roadmap stretch) would close both.
- Browsers can't play some MKV/HEVC/FLAC files; the player says so. On-demand remux is deferred (D-7).
- Broadcast viewers must trust the hub's certificate, the same as paired browsers (D-3, N-22).
