# Contributing to Qefto

Thanks for wanting to help! Bug reports, ideas, translations of the guide and code are all welcome.

## Reporting a bug

1. Check the [open issues](https://github.com/nostafobic-dev/QEFTO/issues) first; someone may have reported it already.
2. Open a **[new bug report](https://github.com/nostafobic-dev/QEFTO/issues/new/choose)** and fill in the form.
3. A log helps a lot: in Qefto, open **You → Troubleshooting log → Share log**, and attach the file. If Qefto crashed, also paste **You → Last error report → Copy report**.

The log never contains codes, passwords, passphrases, PINs, keys, phone numbers or message text, but it can contain a file name or a web address. Read it before you attach it if you like: it's a plain text file. See the [privacy policy](PRIVACY.md#crash-reports-and-the-troubleshooting-log).

**Never post** codes, passwords, cloud passphrases, recovery keys or cookies anywhere. Security problems go to a private report instead: see [SECURITY.md](SECURITY.md).

## Suggesting a feature

Open a **[feature request](https://github.com/nostafobic-dev/QEFTO/issues/new/choose)**. Say what you want to do and why, rather than how it should look; that makes it easier to find the best way.

## Changing the code

### Set up

You need **JDK 21**, the **Android SDK** (platform 36, build-tools 36.0.0) and **Python 3**. Android Studio (latest stable) gives you the first two.

```sh
git clone https://github.com/nostafobic-dev/QEFTO.git
cd Qefto
./gradlew :app:assembleDebug          # builds the debug APKs into app/build/outputs/apk/debug/
```

More build details, including release builds, are in [GUIDE.md › Build it yourself](GUIDE.md#build-it-yourself).

### Find your way around

Start from **[docs/SKELETON.md](docs/SKELETON.md)**. It lists which files own each part of the app (Media, Hub, Cloud, Files, the player and the design kit), how they connect, and which tests cover each part.

### House rules

- Package `dev.nostafobic.qefto`, Kotlin and Jetpack Compose.
- **No Material components** (`androidx.compose.material*`). Use the components in `design/` and add to them when something is missing.
- Spacing, corners, colours and text come from `QeftoSpace`, `QeftoRadius`, `QeftoColors` and `Qefto.type`.
- Long-running work must be cancellable, and stop its process when cancelled.
- Anything that changes privacy, security, permissions or what Qefto sends over the network needs the privacy policy ([PRIVACY.md](PRIVACY.md), copied to `app/src/main/assets/privacy.md`) updated in the same change, with `PrivacyPolicy.VERSION` bumped.
- Never commit codes, cookies, tokens, keys, keystores or `local.properties`. (`app/debug.keystore` is a deliberately public test key.)

### Before you open a pull request

```sh
./gradlew :app:testDebugUnitTest      # all tests (about 15 minutes)
./gradlew :app:lintDebug              # fails if code needs a newer Android than 11 without a check
```

- Keep each pull request to one change, and explain what it fixes and how you tested it.
- Add a line to [CHANGELOG.md](CHANGELOG.md) with a short **Test this** list.
- If you add, move or rename a file, update [docs/SKELETON.md](docs/SKELETON.md).

## Licence

Qefto is licensed under the [GNU GPL v3.0](LICENSE). By contributing, you agree that your contribution is licensed under the same terms.

## Be kind

Please follow the [code of conduct](CODE_OF_CONDUCT.md).
