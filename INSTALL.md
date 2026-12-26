# Installing Qefto

**English** · [বাংলা](INSTALL.bn.md)

Qefto isn't on the Play Store. You install it from an APK file (Android's app file) that you download from this repository. It takes about two minutes.

**You need:** an Android phone or tablet with **Android 11 or newer**. Qefto is built for Android 16, and everything works from Android 11 up.

---

## 1. Download the right APK

Open the **[latest release](https://github.com/nostafobic-dev/QEFTO/releases/latest)** on your phone and, under **Assets**, tap the file for your phone:

| File | Which phones | Size |
|---|---|---|
| **`QEFTO-2.2.0-arm64-v8a.apk`** | Almost every phone made in the last 7 years. **Not sure? Pick this one.** | ~70 MB |
| `QEFTO-2.2.0-armeabi-v7a.apk` | Older or low-cost phones with a 32-bit processor | ~65 MB |
| `QEFTO-2.2.0-universal.apk` | Works on every device, but is much bigger (it holds all four) | ~230 MB |
| `QEFTO-2.2.0-x86_64.apk`, `QEFTO-2.2.0-x86.apk` | Emulators, Chromebooks and a few tablets | ~70 MB |

If you pick the wrong one, Android says *"App not installed"* or *"problem parsing the package"*. Nothing breaks: just download the **universal** APK instead.

## 2. Install it

1. When the download finishes, tap the notification, or open the file from your **Downloads**.
2. Android may say that your browser or file manager **isn't allowed to install unknown apps**. Tap **Settings**, turn on **Allow from this source**, and go back.
3. Tap **Install**.
4. If **Google Play Protect** asks about an unknown app, tap **More details → Install anyway**. It asks because Qefto doesn't come from the Play Store, not because something was found.
5. Tap **Open**.

> Phone makers word these screens a little differently (Xiaomi/HyperOS, Samsung, Oppo/ColorOS…), but the steps are the same.

## 3. First start

1. A short tour shows Qefto's four sides: **Media**, **Hub**, **Cloud** and **Files**. Pick English or বাংলা beside the logo.

   <img src="docs/screenshots/install.webp" width="680" alt="The first three pages of the welcome tour: Welcome to Qefto, Media and Hub">

2. Read the **privacy policy** and tap **Agree**. In short: Qefto has no servers, no analytics and no ads, and nothing leaves your phone unless you use a feature that needs it. The full text is in [PRIVACY.md](PRIVACY.md).
3. Allow **notifications** when Android asks, so you can see downloads and transfers.

Qefto asks for other permissions (camera for QR codes, all files access for the Files side…) only when you first use the feature that needs them. [PRIVACY.md › Permissions and why](PRIVACY.md#permissions-and-why) explains each one.

Now see the **[user guide](GUIDE.md)** for how to use each part.

---

## Updating

When a new version comes out, download its APK the same way and install it **over** the old one. Your settings, sign-ins and files stay.

### Updates with Obtainium

[Obtainium](https://github.com/ImranR98/Obtainium) is a free, open-source app that watches GitHub releases and tells you when there's a new one. You need it only if you'd like to be told.

1. Install Obtainium from its [releases page](https://github.com/ImranR98/Obtainium/releases).
2. On your phone, open **[Add Qefto to Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/nostafobic-dev/QEFTO)**. If the link doesn't open Obtainium, tap **Add App** in it and paste `https://github.com/nostafobic-dev/QEFTO`.
3. Tap **Add**. If it asks which file you want, pick the one ending in **`arm64-v8a.apk`**; it fits almost every phone.

Already have Qefto from this page? Obtainium updates it in place, because every release is signed with the same key.

## Coming from PRISM

Qefto was called **PRISM** up to 2.0.0 (package `dev.nostafobic.prism`). The name and the package changed, so Android treats Qefto as a different app:

- Qefto installs **next to** PRISM; it doesn't replace it or take its data. It's signed with the same key.
- In Qefto, set things up again: your download folder, theme and Telegram sign-in. Then unlock your cloud with your **passphrase** (or **recovery key**): Qefto opens the "PRISM Cloud" channel PRISM made and renames it "Qefto Cloud". Your cloud files are safe in your Telegram; they don't depend on the app.
- Pair hub devices again. Both phones need Qefto: a phone still on PRISM is told to install it.
- What PRISM downloaded stays in **Download/PRISM**; Qefto saves to **Download/Qefto** (called Download/QEFTO up to 2.1.0-rc6; Qefto renames it).
- Once everything works in Qefto, **uninstall PRISM**.

Before PRISM's 2.0.0, test builds were called `dev.nostafobic.prism.debug` and signed with a public test key: the same steps apply.

## Uninstalling

<details>
<summary><b>How to remove Qefto, and what stays</b></summary>

Long-press Qefto's icon → **App info** → **Uninstall**. This removes everything Qefto kept on the phone. Files in your download folder stay, and files in your Qefto Cloud stay in your Telegram account until you delete them there.

</details>

---

## Check that the APK is genuine (optional)

<details>
<summary><b>Compare the checksum and the signature</b></summary>

Only download Qefto from this repository's **[Releases page](https://github.com/nostafobic-dev/QEFTO/releases)**. If you want to be sure a file wasn't changed:

- **Checksum.** Each release lists a **SHA-256** for every APK. On a computer, run `sha256sum QEFTO-2.2.0-arm64-v8a.apk` (Linux), `shasum -a 256 QEFTO-2.2.0-arm64-v8a.apk` (macOS) or `certutil -hashfile QEFTO-2.2.0-arm64-v8a.apk SHA256` (Windows), and compare the result with the release notes.
- **Signing certificate.** The release notes also show the SHA-256 fingerprint of Qefto's signing certificate. With the Android SDK installed, `apksigner verify --print-certs QEFTO-2.2.0-arm64-v8a.apk` prints it. Every genuine update has the same fingerprint, and Android refuses to install an "update" signed with a different key.

</details>

## Problems installing?

| What you see | What to do |
|---|---|
| *App not installed* / *problem parsing the package* | You picked the wrong APK for your phone. Use `…-universal.apk`. Also check that your phone has Android 11 or newer (Settings → About phone). |
| *App not installed as package conflicts with an existing package* | An older Qefto with a different signature is installed under the same name. Uninstall it first (your cloud files stay in Telegram). |
| *Blocked by Play Protect* | Tap **More details → Install anyway**. |
| The install button is greyed out | Another app is drawing over the screen (a screen filter, bubble or overlay). Turn it off for a moment. |
| The download stops or the file is too small | Download it again on Wi-Fi. The arm64 APK is about 70 MB. |

Still stuck? [Open an issue](https://github.com/nostafobic-dev/QEFTO/issues/new/choose) and tell us your phone model and Android version.
