# Qefto 2.2.0

**Qefto speaks Bangla now,** every phone and browser on your hub can go live, and the hub is safer.

## What's new

- **বাংলা.** The whole app, its notifications and the pages a browser opens on your hub. Switch in **You → Language**, or in the welcome tour.
- **Anyone on the hub can broadcast.** Every phone that joined can go live, with a password if you like, and a browser can share videos or its screen. A broadcast's videos have a page of their own, with search.
- **Transfers.** One card for each send, with all its files. Tap it to see what went, what's next and what didn't go. Take only some of what you're offered, and send several files at once from a browser.
- **See who joins your hub.** You're told at once, with **Remove** beside it.
- **Encrypted browsers only.** A switch in **Hub → Browser setup** for networks you don't trust. Qefto phones are always encrypted.
- **The Safe opens with your phone's PIN, pattern or password** if you turn it on.

## Better and fixed

- Long films open again from Continue watching, and swiping through a video follows your finger.
- Picture-in-picture: no second bar for the same video, and tapping another video plays it.
- Sending photos and videos: a grid by day, with sorting and search.
- The hub's list shows who is really there, and one device can't take all its connections.
- Settings and Transfers change view with a sideways swipe.

And many smaller fixes. Everything is in the [changelog](https://github.com/nostafobic-dev/QEFTO/blob/main/CHANGELOG.md).

**Update every phone on your hub.** Some of this needs 2.2.0 on both sides, broadcasting from a joined phone above all.

Coming from PRISM? Qefto installs next to it, as a new app. [Step by step](https://github.com/nostafobic-dev/QEFTO/blob/main/INSTALL.md#coming-from-prism)

## Install

Download **`QEFTO-2.2.0-arm64-v8a.apk`**; it fits almost every phone. Not sure, or it won't install? Take the universal one. You need Android 11 or newer. [Install guide](https://github.com/nostafobic-dev/QEFTO/blob/main/INSTALL.md)

## Check your download

<details>
<summary>SHA-256 of each APK, and the signing certificate</summary>

**2.2.0** (versionCode 380)

| File | SHA-256 |
|---|---|
| `QEFTO-2.2.0-arm64-v8a.apk` | `615ce2670f5fc4997c334a0b0f92de6e3b7a684037782c034c2630a9a1e393bf` |
| `QEFTO-2.2.0-armeabi-v7a.apk` | `8f5294ce42ac7fae10a19e062eca107888645a8f0c70018e1b49501fcd258e2e` |
| `QEFTO-2.2.0-x86.apk` | `5b39d33a2f026412031fa2e4c885910fe63e8ce5cd5ab602c2302be0f357741f` |
| `QEFTO-2.2.0-x86_64.apk` | `8f80e65df4c660977239eccb2e29448e5a5e2534c055f88f3dfc24e2aa5e7580` |
| `QEFTO-2.2.0-universal.apk` | `24cbafee9afc1366b26e34bdc6b3ca77b3fc81380c66722eb629f7d1f5d2d1e7` |

Every APK is signed with the same key as PRISM 2.0.0. Its certificate's SHA-256:

```
66:8D:15:A3:C0:6B:BA:7D:97:61:4A:BC:3B:8C:C7:61:65:20:10:8A:6E:80:A7:41:8D:B5:DA:B4:15:4D:F4:2F
```

Check a file with `sha256sum <file>` and the signature with `apksigner verify --print-certs <file>`, or with an app such as AppVerifier.

</details>
