# PRISM status: what's done, what's left, what's untested

Written 2026-12-03, at `2.0.0-beta10` (versionCode 220). Branch `ccr-2e701641-hxseha` on `nostafobic-dev/PRISM`. Everything is pushed; `main` is untouched.

## Done (by version)

| Version | What |
|---|---|
| beta05 | Owner's reliability brief: lighter tabs, download notification, covers, certificate guidance, opt-in fast transfer, optimized APK |
| beta06 | Screen sharing in Broadcast, rebuilt web and app players, liquid press and haptics |
| beta07 | PRISM Cloud on the user's own Telegram (TDLib), Vault removed, the Safe, camera-roll backup, remote access (Tailscale, own tunnel, bore), privacy policy |
| beta08 | New look (warm paper, white cards, black pills, light/dark), motion, the owner's new 2D logo and app icon, press shade fix |
| beta09 | Four sides (Media, Hub, Cloud, Files), profile button, welcome tour, Files side (categories, starred, search, large files, duplicates, app backup), folder backup, Telegram sign-in fixes, passphrase once per phone, PRISM pull instead of stretch |
| beta10 | Watch a friend's broadcast in the app (files + live screen), installer for .apk/.apks/.xapk, audio and subtitle tracks, leaner web hub, transfer-code fix, 30 s codes, code boxes + copy buttons, no hold-to-copy |

Details: `CHANGELOG.md` (user-facing, with a **Test this** list per version) and `docs/DECISIONS.md` (why, N-29 to N-44).

## Left: limits in what's built

1. **Watch party in the app.** The web player follows the host's play/pause; the in-app viewer (`watch/WatchActivity`) plays a friend's files on its own and ignores the broadcast's `party` state.
2. **No QR scanning in the app.** A broadcast is opened from its link (shared, copied or pasted). Scanning needs camera code.
3. **Web audio language switching** works only where the browser exposes `audioTracks` (Safari). The app switches audio tracks everywhere; the web player offers subtitles everywhere.
4. **A broadcast link shared through another app** may lose its `#ca=` fingerprint; PRISM then shows the fingerprint once to compare with the friend's Hub → Connect.
5. **Remaining overlaps, kept on purpose:** Nearby (phone-to-phone over Wi-Fi Direct) and Send (to a paired browser) both send files over different connections; the Cloud side's Phone view reuses the Files side's browser (the owner asked for a two-sided manager). Ask the owner before merging.

## Left: bigger items (roadmap)

1. **Build TDLib from Telegram's official source** (GitHub Actions) and replace the JitPack prebuild `com.github.tdlibx:td:1.8.56`. Required before any public release.
2. **Release signing** with the owner's own key (never in the repo), then the **open-source release** (phase 5), then **desktop** (deferred). See `docs/FUTURE.md`.
3. Optional: SSH reverse tunnel; streaming large encrypted cloud videos without a full download; hiding Safe file names in the media notification; compacting the cloud log.

## Not yet tested on a real phone

Everything below was built and tested on the JVM/Robolectric (185 tests) and, for the web pages, in headless Chromium. None of it has run on a phone yet:

- **beta10:** two-phone watching (files and live screen with sound); installs from Files and Cloud (.apk, .apks, .xapk with OBB); audio/subtitle switching and loading an .srt; the transfer code countdown; copy-and-paste codes; the web hub's four tabs and subtitles menu.
- **beta09:** the four sides and side turn; the top-of-page pull; Telegram sign-in from scratch; no passphrase after restart; the Safe opening with fingerprint/face/screen lock; Phone → Cloud upload; cloud Search; folder backup; Files → Browse, Clean (large files, duplicates), Apps backup; the hub's custom port.
- **Earlier:** large Telegram uploads/downloads; camera backup starting on its own; Tailscale and bore.pub; screen sharing with sound; the broadcast player in Safari/Firefox; fast phone-to-phone transfer; the player in light and dark; the new app icon on the launcher.

The steps are in each version's **Test this** list in `CHANGELOG.md`.

## What lives where

- **GitHub** (`nostafobic-dev/PRISM`, branch `ccr-2e701641-hxseha`): all source, assets (fonts, yt-dlp, web pages, icons), the logo source and its scripts (`tools/logo/`), tests, docs, the build scripts, and the deliberate public debug key `app/debug.keystore`.
- **Not on GitHub, on purpose:** `reference/` (the old V1.2.0 source; only in the owner's zips), release keys (none exist yet), `local.properties` (machine paths; optional Telegram app ID). Built APKs are not committed; rebuild them from the source.
