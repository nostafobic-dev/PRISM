# Qefto 2.2.1

**Fixes from using 2.2.0, and more room on every page.**

## New

- **A broadcast's password while it's on.** See it, copy it, change it, or add one to a broadcast that's already live. Who is watching stays; everyone else needs it from then on.
- **The same from a browser.** A broadcast you started on the hub's page has its password in a row, and a page for its videos: search, order, add and remove them while it's on.
- **Photos and videos from the cloud open at once,** on their preview, and turn sharp or start playing by themselves.
- **More of each page on the screen.** The switch between a page's views is slim and stands beside the title. A broadcast's Stop is beside its title, and the order of its videos is at the bottom, by your thumb.

## Fixed

- **The Safe:** a file you save from it arrives, also when the Safe locks before it's done. The Safe still locks at once.
- **Photos stay in Qefto:** one found with Cloud → Search, or received over the hub, opens in Qefto's own viewer, not in another app. Received videos and songs play in Qefto too.
- **App files** open in the installer you use. Qefto asks once if there's more than one, and you can change it in **You → Settings → Files**.
- **Player:** swipe to unlock from anywhere on the bar. The lock stays under your finger, and the controls come right in.
- **Transfers:** stop just the file that's going now, for backups, sending and receiving. The progress at the top and in notifications counts the whole send.
- **Hub:** its notification no longer says that sharing is on when no device can reach it, and goes when you close Qefto then.
- **Hub:** addresses have a copy button, and one QR code is left: the pairing code's, which opens the page with the code filled in. Remote access is above the devices.
- **Bangla:** the Wi-Fi button on the Hub page keeps its icon.

All of it is in the [changelog](https://github.com/nostafobic-dev/QEFTO/blob/main/CHANGELOG.md).

## Updating

Install it over the Qefto you have. Your files, settings and accounts stay. Phones with 2.2.0 and 2.2.1 work together on one hub.

Coming from PRISM? Qefto installs next to it, as a new app. [Step by step](https://github.com/nostafobic-dev/QEFTO/blob/main/INSTALL.md#coming-from-prism)

## Install

Download **`QEFTO-2.2.1-arm64-v8a.apk`**; it fits almost every phone. Not sure, or it won't install? Take the universal one. You need Android 11 or newer. [Install guide](https://github.com/nostafobic-dev/QEFTO/blob/main/INSTALL.md)

## Check your download

<details>
<summary>SHA-256 of each APK, and the signing certificate</summary>

**2.2.1** (versionCode 384)

| File | SHA-256 |
|---|---|
| `QEFTO-2.2.1-arm64-v8a.apk` | `d1fa6547d5290369fdca286eaa498afbe0a204be88eb06b826a08310fa6f2d89` |
| `QEFTO-2.2.1-armeabi-v7a.apk` | `1567202c85b5acf9fb4d7e398edf0209b995256e594b52453b63d6782fe67fd9` |
| `QEFTO-2.2.1-x86.apk` | `48862caa42f27a4c4ca89473a9de6044d0240f7082e35bff933ddef238863990` |
| `QEFTO-2.2.1-x86_64.apk` | `4a97c7b58e165dbe4c8300a41fad5da4910c1bf27f6c62da47a4881087eee4b1` |
| `QEFTO-2.2.1-universal.apk` | `f4bb1a11c359f1dee2c4e806e914b6242a4e5603a63445ecae496112a706b393` |

Every APK is signed with the same key as PRISM 2.0.0. Its certificate's SHA-256:

```
66:8D:15:A3:C0:6B:BA:7D:97:61:4A:BC:3B:8C:C7:61:65:20:10:8A:6E:80:A7:41:8D:B5:DA:B4:15:4D:F4:2F
```

Check a file with `sha256sum <file>` and the signature with `apksigner verify --print-certs <file>`, or with an app such as AppVerifier.

</details>
