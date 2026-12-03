# Architecture

This document describes the app as it is today and as each milestone shapes it. The target shape below is the direction for splitting modules later.

## Principles

1. **Own the UI.** No Material. Every visible control comes from `design/` (see [DESIGN.md](DESIGN.md)).
2. **State is not UI.** Screens render immutable `UiState` from a ViewModel; nothing that survives a rotation lives in plain `remember` (audit F-02 §2.7, F-08).
3. **Every long job is cancellable.** Anything that starts a process (yt-dlp, FFmpeg) registers a cancel handle that really destroys the process (F-04 §4.5, F-05).
4. **One security policy per boundary.** Outbound requests go through `OutboundPolicy` (F-03); browser roles (paired device vs broadcast viewer) are enforced on the server, not in the page (F-11).
5. **Pure logic is unit-tested on the JVM.** Android-facing code stays thin. Screens are checked with screenshot tests.
6. **Never log secrets.** Codes, cookies, tokens and passphrases never reach logs, crash reports or analytics.

## Today (2.0.0-beta01)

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
├── DownloadScreen, QueueScreen, VaultScreen, SettingsScreen, ShareActivity
├── HubScreen.kt            Hub home + Connect, Nearby, Files, Devices, code sheet
├── HubViewModel.kt         1.5 s snapshot, saved picker request, code UI state
├── BroadcastActivity.kt    native studio, rotating viewer code
├── Hub engine              HubService, HubRuntime (job registry), HubHttp, HubAccess, HubLibrary, HubTls
├── Broadcast engine        BroadcastSession (BroadcastHub, viewer role), BroadcastMedia (Uri streaming)
├── NearbyLinks.kt          LinkMode state machine over P2pDriver
├── OutboundPolicy.kt       public-address rule + manual redirects
├── MediaEngine, ConvertCommand (also used by the Hub's browser Convert), DownloadService
└── Vault                   VaultCodec, VaultFiles
assets/hub/                 web hub (index, hub.js, transfer.js, ui.js) + broadcast player (watch.*)
```

## Key flows

- **Job lifecycle:** `Queued → Running(progress) → Done | Failed(reason) | Cancelled`. Every job has an id and a cancel handle in one registry. Services and the hub start and stop jobs only through it.
- **Codes:** `HubAccess.issue(scope, ttl)` returns `{code, ttlMs}`. Status (Active / Used / Expired / Cancelled) is always read from the server ticket. Closing UI never revokes; only **Cancel code** does.
- **Nearby:** `Idle → Hosting | Finding → Joined`. Every switch tears down first and waits for callbacks (3 s timeout).
- **Broadcast:** a host session owns items plus a viewer list. Viewer cookies are scoped to `/b` and `/api/b`, and any other API rejects them.

## Testing

| Kind | Where | Runs |
|---|---|---|
| Unit (pure Kotlin) | `app/src/test` | `./gradlew :app:testDebugUnitTest`, CI |
| Screenshot (Robolectric, native graphics) | `app/src/test/.../ScreenshotTest.kt` | same; PNGs in `app/build/screenshots`, CI artifact |
| End-to-end HTTPS (real server over TLS) *(M5+)* | `app/src/test` | same |
| Device checks | CHANGELOG *Test this* lists | owner's phone |
