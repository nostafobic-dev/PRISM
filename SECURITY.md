# Security policy

PRISM keeps people's files, Telegram sessions and encryption keys, so security problems matter. Thank you for helping keep it safe.

## Supported versions

| Version | Security fixes |
|---|---|
| 2.0.x (stable) | ✅ Yes |
| 2.0.0 release candidates (`-rc…`) and betas | ❌ No. Please update to the latest stable release |
| 1.x (V1.2.0) | ❌ No |

## Reporting a problem

**Please don't open a public issue for a security problem.** Report it privately instead:

1. Open the repository's **[Security tab](https://github.com/nostafobic-dev/PRISM/security)**.
2. Click **Report a vulnerability** and fill in the form.

Only the maintainer can see a private report. Please include:

- the PRISM version (You → PRISM) and your Android version,
- what an attacker could do, and what they need first (for example: on the same Wi-Fi, with physical access, or a malicious app on the phone),
- the steps to reproduce it.

**Never include** real codes, passwords, passphrases, recovery keys, cookies or Telegram sign-in codes, even your own.

## What happens next

- You get an answer within **7 days**.
- Once the problem is confirmed, a fix is prepared and released. You're credited in the changelog if you'd like to be.
- Please give us a reasonable time to release a fix before you talk about the problem publicly.

## Scope

In scope: the PRISM app, its local hub (web pages and server), PRISM Cloud's encryption and the Safe, and the release APKs published on this repository.

Out of scope: Telegram's own servers and apps, yt-dlp and the websites it downloads from, and copies of PRISM that were not downloaded from this repository's Releases page.

## Checking that your APK is genuine

Only install PRISM from this repository's [Releases page](https://github.com/nostafobic-dev/PRISM/releases). Each release lists the SHA-256 checksum of every APK and the fingerprint of PRISM's signing certificate; [INSTALL.md](INSTALL.md#check-that-the-apk-is-genuine-optional) shows how to compare them.
