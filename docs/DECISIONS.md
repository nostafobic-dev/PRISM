# Decisions

Choices that shape PRISM. **Open** ones need the owner's answer; until then the listed default applies.

## Adopted from the V1.2.0 audit

| ID | Question | Decision |
|---|---|---|
| D-1 | Hotspot | No hotspot button, no silent fallback. One help line points to Android's own hotspot for iPhone/PC |
| D-2 | Code lifetimes | 15 s for private-file and viewer codes. Pairing and offers keep 120 s. Single use. Auto-rotate while the sheet is open, with 3 s grace for the previous code |
| D-3 | Broadcast transport | HTTPS only, no plain-HTTP mode |
| D-4 | "Cancel" wording | Library row: **Stop sharing** (with confirm). Code sheet: **Cancel code**. The row label is one constant |
| D-5 | Intro bypass | Tap-to-skip removed. Reduced motion, TalkBack and utility launches still bypass |
| D-6 | Navigation | Saved in-app back stack with animated transitions (lighter than Navigation Compose; same result). Broadcast gets its own Activity |
| D-7 | Auto-remux | Deferred (stretch) |
| D-8 | Stop Hub | Cancels hub-started downloads and conversions. The phone's own queue is unaffected |
| D-9 | Keeping library files | Per-item **Save a copy** to Received |

## New for the rebuild

| ID | Decision | Why | Status |
|---|---|---|---|
| N-1 | Application ID `dev.nostafobic.prism` (debug adds `.debug`). | Installs next to V1.2.0 (`dev.nostafobic.grab`) so both can be compared. Before the first release we decide whether to switch back to `dev.nostafobic.grab` and sign with the original key so it upgrades V1.2.0 in place | Superseded by N-21 |
| N-2 | No Material 3. PRISM's own design system on Compose Foundation. | Audit F-13/F-14: Material widgets kept leaking the Pixel look. Owning every control is simpler than restyling Material | Adopted |
| N-3 | Single `:app` module, packages by layer (`design`, `ui`, later `engine`, `hub`). | Start small. Split into modules when build time or boundaries need it (likely at M5) | Adopted |
| N-4 | Version `2.0.0-beta01`, versionCode 201 (alpha01 was 200). | Higher than V1.2.0 (123); clearly a new generation | Adopted |
| N-5 | minSdk 30 (Android 11), targetSdk 36 (Android 16); APK per ABI (arm64-v8a, armeabi-v7a, x86_64, x86) plus a universal APK. | Owner asked for Android 11+ on any device. Newer effects are gated by version: blur 31+, AGSL 33+, window blur 31+ | Adopted (was minSdk 36) |
| N-6 | PRISM is licensed under **GPL-3.0** (`LICENSE`). | youtubedl-android is GPL-3.0; the owner chose GPL-3.0 for the whole app | Adopted |
| N-7 | Kotlin DSL + version catalog; JDK 21 toolchain. | Type-safe build, one place for versions | Adopted |
| N-8 | Shared public debug key in `app/debug.keystore`. | CI builds update each other in place. Debug-only; release keys never in git | Adopted |
| N-9 | V1.2.0 source kept read-only in `reference/v1.2.0/`. | Future sessions can port proven logic without the original zip. Deleted after M8 | Adopted |
| N-10 | Robolectric screenshot tests on the JVM. | No emulator needed to check layouts; CI publishes the PNGs | Adopted |
| N-11 | Conversions requested from a browser are kept only as a private copy for that browser, not also saved on the phone. | Avoids storing each file twice (F-04 §4.15) | Adopted |
| N-12 | Real backdrop blur only on floating chrome (top bar, tab bar, toasts); cards use the cheaper Static glass; dialogs use the system's blur-behind. | Meets the GPU budget (≤ 3 blurred layers) and avoids recursive sampling | Adopted |
| N-13 | Codes avoid look-alike characters (no I, O, 0, 1). | 15-second codes must be quick to read aloud and type | Adopted |
| N-14 | Tabs: Download, Queue, Library, Tools, Hub; Settings in the top bar; Convert and Vault live in Tools. | Five tabs stay readable; tools are grouped where people look for editing | Superseded by N-19 |
| N-15 | Media3 (ExoPlayer + MediaSession) for the in-app player. | Background audio, lock-screen controls, wide format support; PRISM draws its own controls | Adopted |
| N-16 | WorkManager for scheduled downloads; the worker runs jobs itself in the foreground. | Android 12+ forbids starting foreground services from the background | Adopted |
| N-17 | Watch party is host-led (the phone is the remote); viewers can opt out. | One source of truth, no viewer can disrupt others | Adopted |
| N-18 | `reference/v1.2.0/` and `docs/reference/v1.2.0-master-audit.md` are kept locally only and are git-ignored; they are never pushed to the public repo. | The repo is public; the old source and audit stay private (owner decision, Dec 2026) | Adopted |
| N-19 | Tabs: Download, Queue, Library, **Vault**, Hub. The Tools section and its utility pages are removed; Vault becomes a top-level tab. The converter code stays because the Hub's browser Convert uses it. | Owner's implementation brief: fewer, dependable features; Vault is core and must stay easy to reach | Adopted |
| N-20 | Tab switches use a 150 ms cross-fade (no scale) and a `SaveableStateHolder` per section; long lists use `PrismLazyPage`. Frame timing comes from JankStats (`androidx.metrics:metrics-performance`, Apache-2.0) per section, shown in Diagnostics. | Brief §5: navigation must feel immediate and keep state; measure before claiming improvements | Adopted |
| N-21 | Application ID `dev.nostafobic_dev.prism` (debug adds `.debug`). The Kotlin package and namespace stay `dev.nostafobic.prism`. | Owner asked for `dev.nostafobic-dev.prism`; Android IDs can't contain hyphens, so the owner chose the underscore form. Installs next to V1.2.0 and beta04; an in-place upgrade of V1.2.0 is no longer possible, so a release uses PRISM's own key | Adopted |
