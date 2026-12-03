# Test report

## 2.0.0-beta05 (in progress)

Same container (JDK 21, Android SDK 36, Robolectric). Still **no phone or emulator**: nothing below is device-tested.

| Step | Automated | Device-tested | Not tested |
|---|---|---|---|
| Baseline (unchanged beta04 import) | 104/104 tests, lint 0, 5 debug APKs (arm64 74.7 MB, armeabi-v7a 68.1 MB, x86 73.4 MB, x86_64 77.8 MB, universal 220.3 MB) | — | everything in *Needs a phone* below |
| Tools → Vault tab | 83/83 tests, lint 0, APKs build. Removed with the feature: `MediaToolsTest` (13), the in-app converter's batch-state test (1), 10 Tools screenshot cases. Added: `DestinationTest.tabsAreDownloadQueueLibraryVaultHub`, `VaultTabTest` (2: Queue's carrier opens *New vault* with that video; no carrier opens Vault home). Vault and Queue screenshots checked on API 36 and API 30 | — | Vault create/restore/verify/scan on a phone; Queue → Create vault on a phone; Hub browser Convert on a phone |
| Queue filters and compact cards | 89/89 tests, lint 0, APKs build. Added `QueueFilterTest` (3: exactly Active/Done/Failed, old "ALL" falls back to Active, every state in exactly one filter, cancelled under Failed, scheduled under Active) and 3 screenshots with sample jobs (`queue-active`, `queue-done`, `queue-failed`). From the screenshots: an active card is about 108 dp tall and a finished one about 150 dp (estimated about 200 dp for an active card before). Queue is a lazy list with stable keys | — | Scrolling a long queue on a low-end phone; cancel from the ✕ on a phone |
| Smooth tab switching | 91/91 tests, lint 0, APKs build. Added `TabStateTest` (state kept after switching away and back; **fails without the fix**, checked) and `FrameStatsTest`. Code changes: cross-fade 150 ms without scale, per-tab saved state, Library list cache + lazy rows + bounded thumbnail cache with 2 parallel decodes. **No frame-time numbers yet**: JankStats needs a real phone; use Settings → Diagnostics before/after | — | Download ↔ Library hitch on a phone (before: reported by the owner); frame timing on Android 11 and a modern phone |

---

# 2.0.0-beta04

Built and tested in a Linux container with JDK 21 and Android SDK 36 (Robolectric runtimes for Android 11 and 16). There was no phone or emulator, so items under **Needs a phone** were not run.

## Automated: passing (104 tests) + lint

- **Lint `NewApi`/`InlinedApi`:** 0 problems at minSdk 30. The build fails on any unguarded newer API.


| Suite | What it proves | Audit |
|---|---|---|
| `PrivateCodeTest` (6) | Lifetimes per code type, offer lifetime decoupled, Show vs New code, 3 s rotation grace, server status and failure reasons. **Real HTTPS**: pair → 403 → wrong code rejected → right code unlocks → 200 → reuse and other-device rejected → expired rejected | F-02 |
| `PlainHttpTest` (1) | Plain `http://` on the hub port gets a 301 to the same path on `https://`; unsafe paths go to `/`; HTTPS still served on the same port | F-07 |
| `LocalHubTest` (5) | Pairing, rate limit, sessions, transfers with resume and SHA-256 check, codes scoped to one file and one viewer, HTTPS pairing + Range seek + cross-origin block | F-02, F-07 |
| `BroadcastTest` (5) | **Real HTTPS**: player page, wrong vs right OTP, single use, viewer cookie rejected on `/api/action` and `/api/state`, Range 206 (middle, suffix, open-ended), ETag 304, SRT→VTT, Remove and Stop end access, viewer limit, 4 h expiry, revoked/moved source → 410 | F-11 |
| `NearbyLinksTest` (8) | Teardown before every switch, 3 s timeout, double tap is idempotent, Stop clears state, group info, plain-language errors, join/disconnect, Direct turned off | F-01 |
| `OutboundPolicyTest` (8) | Private, loopback, link-local, CGNAT, multicast, reserved ranges (IPv4 and IPv6, including IPv4 addresses hidden inside IPv6); mixed DNS answers rejected; redirect to loopback or a private host rejected; public→public allowed; redirect cap | F-03 |
| `ConvertCommandTest` (13) | Audio-only→video and silent→audio errors, MKV/MP4 track rules, bitrate/CRF/height, cover art, forced input format, 15 container signatures, free-space rule, progress parsing, cover art not counted as video, last 8 error lines, per-file batch state with cancel | F-04 |
| `HubLifecycleTest` (2) | Stop cancels the hub's own jobs without blocking; jobs registered after stop are cancelled at once | F-05 |
| `Android11ScreensTest` (12) | Download, Queue, Hub, Nearby gate, Convert, Vault and Settings compose and draw on an **Android 11 (API 30)** runtime | minSdk 30 |
| `MediaToolsTest` (13) | Trim (copy/exact), cut + concat graph, edge cuts, audio extraction, frame, GIF limits, compression fits the target, audio filter chain order, tags and cover rules, soft/burned subtitles, spec round-trip, subtitle shift and VTT→SRT | Tools |
| `PlaylistScheduleTest` (4) | Channel → Videos tab, list detection, flat playlist parsing (nested tabs, duplicates, missing URLs), start times, readiness by time and Wi-Fi | Downloads |
| `BoardPartyTest` (3) | Clipboard cleaning, size/rate limits, remove permissions; party position advancing, pausing, clamping and state JSON | Hub |
| `ScreenshotTest` (12) | Download, Queue, Hub, hub-off gate, Convert, Vault, Settings render with no Material (Robolectric) | F-08, F-10, F-13, F-14 |
| `PrismIntroTest` (3) | The app opens once whether the film completes or fails | F-15 |
| `BetaTest` (3) | MP4Vault V2 interop with the Python reference vault | — |
| Other (6) | Glass math, routes, saved picker request | F-02 §2.7 |

**Web**: watch-party sync was checked in Chromium (viewer within 0.2 s of the host). The broadcast player was run in Chromium against a mock of the hub: OTP gate, wrong code, file manager folders, video playback, +10 s seek, 1.5× speed and audio playback all worked, with no script errors. `node --check` passes on all JS files.

## Needs a phone

- [ ] Every Tools job on real files (the 13 command-builder tests don't run FFmpeg); burned-in subtitles use libass with the bundled Geist font.
- [ ] Player: background audio, lock-screen controls, picture-in-picture, sleep timer.
- [ ] Scheduled download with the app closed (WorkManager), Wi-Fi only.

- [ ] Install on an Android 11, 12 or 13 phone (the arm64 or universal APK): the app opens, the intro plays, glass is frosted on 11, and Nearby asks for Location on 11–12.

- [ ] The intro plays fully and tapping does not skip it.
- [ ] Glass: the top and tab bars blur and slightly bend the content scrolling under them; intensity slider; dialogs blur the app behind them.
- [ ] Motion: toggle bloom, start sweep, success/failure with haptics. With *Remove animations* on, only fades.
- [ ] Nearby: Send on phone A, Receive on phone B → Join → accept on A → "Open sender's hub". Repeat Send→Stop→Receive 10×. Note any error text.
- [ ] Private code: Show code → Done → the viewer unlocks within 15 s; after 15 s it is rejected; New code; Cancel code; rotate the phone while the picker is open with the private toggle on, and the file stays private.
- [ ] Converter: the input/output matrix from the audit, Cancel mid-file (FFmpeg gone in about 1 s), a mixed batch, low storage. Run `libffmpeg.so -encoders` and check that libx264, libmp3lame, libopus, aac and flac are listed.
- [ ] Broadcast: from a folder with sub-folders, a second phone joins with the code; play video and audio, seek, PiP, background audio, sleep timer, subtitles; lock the host phone and confirm playback continues; Remove a viewer; Stop.
- [ ] Stop Hub during a hub download or conversion: both stop.
- [ ] Share sheet from YouTube: the glass sheet appears over a blurred app and the link is queued.

## Known limits

- yt-dlp follows its own redirects, and a DNS-rebinding window of a few milliseconds remains for subtitle downloads. A local filtering proxy (roadmap stretch) would close both.
- Browsers cannot play some MKV/HEVC/FLAC files; the player says so. On-demand remux is deferred (D-7).
- Broadcast viewers must trust the hub's certificate, the same as paired browsers (D-3).
