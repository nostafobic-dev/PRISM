# Handoff for the next session

Written 2026-12-03 at the end of a long session (beta05 → beta07, then the start of the beta08 UI/UX redesign). Read this, then `RECALL.md`, `docs/FUTURE.md` and `CLAUDE.md`.

## Where things are

- **Repo:** `nostafobic-dev/PRISM` (public). Work happens on branch **`ccr-2e701641-hxseha`**. `main` was never touched; the owner merges when they want.
- **Last finished release:** `2.0.0-beta10`, versionCode 220 (watch in the app, installer, player tracks, leaner hub), all pushed, APK sent. 185 JVM/Robolectric tests (1 skipped on purpose), lint clean.
- **Owner's workflow:** after every change, push the source and send the optimized arm64 APK (`app/build/outputs/apk/optimized/app-arm64-v8a-optimized.apk`, renamed `PRISM-<version>-<code>-arm64-v8a-optimized.apk`). Bump `versionCode` each time so it installs over the last one.
- `reference/` (old V1.2.0 source) is **not** in the public repo (`.gitignore`); it is only in the owner's zips.

## Build in the cloud container

```sh
export ANDROID_HOME=/root/android-sdk
# Maven Central often answers 429 here: route it through Google's mirror with the init script in tools/cloud/.
./gradlew --init-script tools/cloud/mirror.gradle :app:testDebugUnitTest :app:lintDebug :app:assembleOptimized --console=plain
```

- Screenshots from Robolectric land in `app/build/screenshots/*.png` (look at them after UI changes).
- TDLib comes from JitPack (`com.github.tdlibx:td:1.8.56`), limited by `exclusiveContent` in `settings.gradle.kts` and pinned by SHA-256 in `app/build.gradle.kts` (`verifyTdlib`).
- GitHub (other than this repo) and crates.io builds are not reachable or allowed from the container.

## Done (see CHANGELOG for user-facing detail, DECISIONS for why)

| Version | What |
|---|---|
| beta05 | Owner's reliability brief (Vault tab, lighter tabs, download notification, covers, cert guidance, TCP_NODELAY, opt-in Fast transfer, optimized APK) |
| beta06 | Screen sharing in Broadcast (N-29), rebuilt web player and app player, liquid press + haptics (N-30) |
| beta07 | **PRISM Cloud** on the user's own Telegram via TDLib (N-31), Vault removed (N-32), **Safe** with its own key + fingerprint (N-33), **camera-roll backup** (N-34), **remote access**: VPN/Tailscale listening, own tunnel address, built-in bore client, global pairing cap (N-35), **privacy policy** + first-launch agreement (N-36) |

Code map for the new parts:
- `app/src/main/java/dev/nostafobic/prism/cloud/` — `CloudCrypto` (Argon2id, AES-256-GCM STREAM, recovery key, `Keychain`), `CloudIndex` (operation log, tree), `CloudEngine` (upload/download over `CloudBackend`), `Telegram`/`TelegramCloud` (TDLib), `Cloud` (setup phases, keys, Safe, transfers), `CloudService`, `DeviceSecrets` (Keystore), `SafeLock` (biometric), `CameraBackup` (+ worker).
- `CloudScreen.kt` (setup, file manager, Safe, camera panel), `RemoteAccess.kt` (settings + `BoreTunnel`), `PrivacyScreen.kt`, `PlayerUi.kt` + `design/Media.kt`, `ScreenCaster`/`ScreenFeed`/`ScreenCastService`.
- Tests: `CloudTest`, `RemoteAccessTest`, `SafeScreensTest`, `PrivacyTest`, `PlayerScreenshotTest`, `ScreenFeedTest`.

## Not yet checked on a phone (owner's testing)

Everything in the beta06 and beta07 **Test this** lists in `CHANGELOG.md`. In particular: real Telegram sign-in/uploads, fingerprint unlock, camera backup triggers, Tailscale, the bore client against the real bore.pub (only tested against a stand-in written from the protocol), screen sharing encoders, WebCodecs in Safari/Firefox.

## Done in this session after beta07: beta08 UI/UX redesign (N-37)

Shipped as `2.0.0-beta08` (214): palette by role with light/dark themes, the kit restyled, floating tab bar, Cloud hero + Safe cards, motion helpers (`entrance`, `CountUp`, `floating`). The web hub page follows the light look via a `prefers-color-scheme: light` layer at the end of `hub.css`; the broadcast player (`watch.*`) has the same light layer (video stays on black). Build 217 adopted the owner's new 2D logo (N-38): `design/PrismMark.kt`, launcher vectors and web `brand.png` all come from `tools/logo/` (run `trace.py`, `gen.py`, `emit.py` on `tools/logo/prism-logo.png`); the opening is drawn in `PrismIntro.kt`. The owner's Xiaomi (HyperOS) kept showing the old icon after updating: the APK holds no old artwork, it's the phone's per-app icon cache (restart, or toggle the icon style/theme in the Themes app). **Still to do:** the owner's review on a phone, motion tuning, and any screens the owner still finds weak (ask for screenshots). The original spec is kept below.

### Spec

The owner said the app "still looks cheap" and sent reference screenshots of a file/cloud app (kept in the session only). The look to build:

- **Palette (light, default):** warm paper background `#F2F1EE`; solid white cards `#FFFFFF`; ink `#0E0E10`; secondary text `#6F6E6A`; faint `#A3A29D`; icon wells `#ECEBE7`; hairlines `#E6E5E0`. Accents used sparingly: blue `#4F7CF7`, violet `#6D5BF6`, green dot `#3FAE5A`, orange `#E07A3F`.
- **Dark variant:** background `#0B0B0D`, cards `#17171A`, wells `#222226`, ink `#F4F4F7`, black pill becomes white pill with black text.
- **Shapes:** cards 28 dp; pills fully round; icon wells 44–48 dp circles; list rows 64–72 dp with an inset divider after the icon.
- **Type:** Geist. Large bold titles (32–36 sp), section labels in secondary grey outside cards, body 16 sp.
- **Buttons:** primary = black pill + white text/icon; secondary = white pill + ink; icon buttons = white circles; chips white, selected black.
- **Hero cards:** black card with white text (counts, storage bar, quick actions in dark tiles); one colour-gradient card (violet) for the Safe.
- **Tab bar:** floating white pill; the active tab expands into a black pill with icon + label (spring), others icon-only grey.
- **Motion:** tab pill morph; page fade-through; list items rise in with a short stagger only when a page first appears; numbers count up; progress bars animate; press = scale + shade (existing `prismClickable`); empty-state icon floats gently. Everything respects Reduced motion.
- **Player** follows the theme like every screen (video and its overlay controls stay on black); Settings has **Theme: System / Light / Dark**.

Implementation approach (so it reaches every screen at once): make colours semantic through a `CompositionLocal` palette (light/dark) behind `PrismColors`, restyle the kit in `design/` (surfaces instead of glass, buttons, toggles, chips, fields, dialogs, toasts, empty states, tab bar, top bar, page background), add the motion helpers, then reshape key screens (Cloud home with the black hero card and the violet Safe card; Hub tiles; Settings). Afterwards: the web hub and broadcast player CSS to match.

Check `git log` on the branch to see how far this got before the session ended; the commit messages start with `M8:` / `beta08:`.

## Done after beta08: beta09, four sides (N-39 to N-41)

Code map: `ui/shell/Destination.kt` (`Side`, every tab), `ui/shell/PrismShell.kt` (3D side turn, directional tabs, `TitleCollapse`), `ui/shell/Page.kt` (`SubTabs`, `LocalPageHeader`), `AppChrome.kt` (`PrismApp`, side button/picker, profile button, You sheet), `design/PrismOverscroll.kt`, `WelcomeTour.kt`, `FilesScreen.kt` + `files/PhoneFiles.kt`, Hub tabs in `HubScreen.kt` (`HubSettingsPage`), Cloud tabs at the end of `CloudScreen.kt`, folder backup in `cloud/CameraBackup.kt`. Tests: `SidesScreenshotTest`, `FilesTest`, `DestinationTest`, `ScreenshotTest` (one per tab). **Next:** the owner's phone test of beta09 (see its Test this list).

## Done after beta09: beta10 (N-42 to N-44)

`watch/` (WatchClient + WatchTrust pinning, LiveDecoder, WatchActivity), `files/ApkInstaller.kt` (+ `InstallReceiver`), player tracks in `PlayerUi.kt`/`PlayerActivity.kt` (TracksSheet, Cues, subtitle picker), `design/CodeBoxes.kt` (CodeBoxes, CopyButton), web: `hub.js`/`index.html` trimmed, `ui.js` wireCode handles pastes and boxes, `watch.js` tracks menu. **Next:** the owner's phone test of beta10 (its Test this list), especially two-phone watching and installs.

## Open items after the redesign

1. Owner's phone tests of beta06–beta08 and fixes.
2. Build TDLib from Telegram's official source in GitHub Actions and replace the JitPack prebuild (before any public release).
3. Optional: SSH reverse tunnel, streaming playback of large encrypted cloud videos without full download, hiding Safe media names in the media notification, compacting the cloud log.
4. Release signing with the owner's key (never in the repo), open-source release (phase 5), then desktop (deferred) per `docs/FUTURE.md`.
