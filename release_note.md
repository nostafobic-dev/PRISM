# PRISM 2.0.1 release notes

> **Draft, as of 2.0.1-rc1 (2026-12-18).** 2.0.1 isn't released yet. Each test build adds to this page, and the final version goes on the GitHub release. Compared with **2.0.0** (versionCode 351).

PRISM 2.0.1 fixes bugs found in 2.0.0 and adds a few small features. It installs over 2.0.0 and keeps your accounts, files and settings.

## New

- **Clear copies after I leave** (Cloud → Settings → This phone, off by default). Downloaded copies of cloud files (videos you played, files you opened) are cleared 10 minutes after you leave PRISM. Files you saved to your phone are never touched. If Android stops PRISM first, the copies are cleared the next time it starts, and PRISM tells you. With it off, PRISM keeps up to 512 MB of copies, as before.
- **Forgot your Telegram password?** The two-step verification step can now reset it with a code from Telegram, sent to your recovery email.
- **About** (You → About): who makes PRISM, its source code, how to support it and how to get in touch.
- **Pull to refresh on Cloud → Settings.**

## Fixed

- **Sign-in:** after a wrong two-step password you can go **Back** to the phone number and use another account.
- **Folder backup with two Telegram accounts:** folders backed up to the account that isn't on screen now go up by themselves in the background, as they do with one account. They no longer wait until you open PRISM.
- **Permissions update by themselves:** after you allow All files access in Android's settings, Folder backup and Free up space see it as soon as you return.
- **Pull to refresh shows it worked:** the page fades and comes back with what's new, and the Cloud card's count runs again, even when nothing changed.
- **Themes:** in System mode, changing the theme that isn't showing no longer asks to change the app icon. In Day mode, changing the night theme no longer switches PRISM to night.
- **Video player:** the lock's swipe-to-unlock follows night themes' colour too, not only day themes'.
- **Offline cloud videos** minimize into the video box, not the audio bar.
- **Smoother moves:** opening Download from the "Copied link" notice no longer leaves the old side on screen for a second, and the Hub mark slides smoothly when the receive ring finishes.
- **Blur:** a sheet's blurred background stays blurred after Android's folder picker (or another app) opens over PRISM.
- **Cloud card:** the Folder button is gone (make folders in the cloud's explorer). Upload and Sync have more room.

## Coming in the next 2.0.1 test builds

- One progress icon at the top for everything that takes time (deletes, copies, moves, downloads, backups), with a window that lists each task with Cancel, and the Hub mark showing the hub's own activity.
- A YouTube-style video player: upright first, other videos below, full screen by a swipe.
- Typing a hub's address becomes as safe as scanning its QR code (the code proves the host), plus a `qefto.local` address and a new default port.
- Friendly tips for features you haven't found yet, which you can turn off.
- A new name: **QEFTO**.

## Install

Download `PRISM-2.0.1-…-arm64-v8a.apk` (or the universal APK if you're not sure) and install it over 2.0.0. It's signed with the same key, so nothing is lost. Android 11 or newer.
