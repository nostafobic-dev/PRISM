# Architecture

This document describes the app as it is today and as each milestone shapes it. The target shape below is the direction for splitting modules later.

## Principles

1. **Own the UI.** No Material. Every visible control comes from `design/` (see [DESIGN.md](DESIGN.md)).
2. **State is not UI.** Screens render immutable `UiState` from a ViewModel; nothing that survives a rotation lives in plain `remember` (audit F-02 §2.7, F-08).
3. **Every long job is cancellable.** Anything that starts a process (yt-dlp, FFmpeg) registers a cancel handle that really destroys the process (F-04 §4.5, F-05).
4. **One security policy per boundary.** Outbound requests go through `OutboundPolicy` (F-03); browser roles (paired device vs broadcast viewer) are enforced on the server, not in the page (F-11).
5. **Pure logic is unit-tested on the JVM.** Android-facing code stays thin. Screens are checked with screenshot tests.
6. **Never log secrets.** Codes, cookies, tokens and passphrases never reach logs, crash reports or analytics.

## Where it started (2.0.0-beta01)

> **The current file-by-file map is [SKELETON.md](SKELETON.md).** The tree below is the beta01 starting point and is kept as history: since then the app gained four sides, a player, PRISM Cloud's Safe, photo albums and themes, and lost the Tools/Vault tabs, the hub's browser downloads and converter, Nearby and Fast transfer (`removed_features/wifi-direct/`) and the remote tunnels (`removed_features/remote-tunnels/`).

```
dev.nostafobic.prism
├── MainActivity            intro + PrismApp (tabs, incoming intents)
├── design/                 Liquid Glass kit (no feature code)
│   ├── Tokens, Type, Theme Prism tokens, Geist + PRISM Vector, CompositionLocals
│   ├── Glass.kt            GlassStyle/Quality, Modifier.glass, GlassSurface, chips, light field
│   ├── Backdrop.kt         BackdropHost + Modifier.backdropBlur (blur + AGSL refraction lens)
│   ├── Controls.kt         panel, buttons, toggle, field, segmented, chips, select, progress, slider, dialog
│   ├── GlassTabBar.kt      floating pill tab bar with badges
│   ├── PrismFx.kt          bloom, sweep, success, failure + haptics
│   └── Toast.kt            glass toasts with actions
├── ui/shell/               PrismScaffold (floating chrome), pages, destinations
├── DownloadScreen, QueueScreen, CloudScreen, SettingsScreen, ShareActivity
├── HubScreen.kt            Hub home + Connect, Nearby, Files, Convert, Devices, code sheet
├── HubViewModel.kt         1.5 s snapshot, saved picker request, code UI state
├── BroadcastActivity.kt    native studio, rotating viewer code
├── Hub engine              HubService, HubRuntime (job registry), HubHttp, HubAccess, HubLibrary, HubTls
├── Broadcast engine        BroadcastSession (BroadcastHub, viewer role), BroadcastMedia (Uri streaming)
├── NearbyLinks.kt          LinkMode state machine over P2pDriver (5 GHz group preferred)
├── NativeLink.kt           Fast transfer (beta): LinkWire framing, LinkPake (J-PAKE), LinkServer (per hub address, port 7744), LinkClient
├── LinkReceiver, LinkPanel joined phone's transfers both ways (resume, SHA-256, MB/s) and its Nearby panel
├── OutboundPolicy.kt       public-address rule + manual redirects
├── MediaEngine, ConvertCommand, ConvertService, DownloadService
└── cloud/                  PRISM Cloud (N-31): CloudCrypto (Argon2id, AES-256-GCM STREAM, recovery key), CloudIndex (folder log),
                            CloudEngine (uploads/downloads over CloudBackend), Telegram + TelegramCloud (TDLib), Cloud (setup, keys,
                            transfers), CloudService (foreground transfers), DeviceSecrets (Keystore)
assets/hub/                 web hub (index, hub.js, transfer.js, ui.js) + broadcast player (watch.*)
```

## Key flows

- **Job lifecycle:** `Queued → Running(progress) → Done | Failed(reason) | Cancelled`. Every job has an id and a cancel handle in one registry. Services and the hub start and stop jobs only through it.
- **Codes:** `HubAccess.issue(scope, ttl)` returns `{code, ttlMs}`. Status (Active / Used / Expired / Cancelled) is always read from the server ticket. Closing UI never revokes; only **Cancel code** does.
- **Nearby:** `Idle → Hosting | Finding → Joined`. Every switch tears down first and waits for callbacks (3 s timeout).
- **Fast transfer (N-23):** the joined phone opens port 7744 on the group owner. The first byte is `P`, then J-PAKE over the pairing code → `HubAccess.pair` → AES-GCM-sealed `{token, CA}`, and the receiver pins that CA. Every later connection starts with `T`, then TLS 1.3 against the pinned CA → `{op, token}` → `list | accept | unlock | get(offset) | offer | put | decline`. `get` sends a header, then raw bytes from the offset; the receiver hashes them while writing the part and publishes to Received only if SHA-256 matches. The other way, `offer` creates a normal hub offer to the host (accepted in Files with its code), and `put` answers with the hub's byte count, then reads the rest through `HubLibrary.chunk` in 1 MiB pieces, hashing as it writes; the sender's trailing SHA-256 completes it through `HubLibrary.finish(streamed = …)`. The listeners follow `HubRuntime.refresh()` and the Settings toggle (`syncLinks`).
- **Broadcast:** a host session owns items plus a viewer list. Viewer cookies are scoped to `/b` and `/api/b`, and any other API rejects them.

## Testing

| Kind | Where | Runs |
|---|---|---|
| Unit (pure Kotlin) | `app/src/test` | `./gradlew :app:testDebugUnitTest`, CI |
| Screenshot (Robolectric, native graphics) | `app/src/test/.../ScreenshotTest.kt` | same; PNGs in `app/build/screenshots`, CI artifact |
| End-to-end HTTPS (real server over TLS) *(M5+)* | `app/src/test` | same |
| Device checks | CHANGELOG *Test this* lists | owner's phone |
