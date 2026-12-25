# Qefto 2.2.0

**Qefto speaks Bangla, everyone on your hub can go live, and the Safe and the hub are safer.**

> Qefto এখন বাংলায়: পুরো অ্যাপ, তার নোটিফিকেশন, আর হাবের যে পেজ ব্রাউজারে খোলে। [বাংলায় পড়ুন](https://github.com/nostafobic-dev/QEFTO/blob/main/README.bn.md)

## What's new

- **বাংলা.** The whole app, its notifications, and the pages a browser opens on your hub. Switch any time in **You → Language**.
- **Everyone can go live.** Any phone or browser on your hub can broadcast videos, and phones and computers can share their screen, with a password if you want one. A broadcast's videos have their own page, with search.
- **Transfers.** One card for each send, with all its files. Tap it to see what went, what's next and what didn't go.
- **Take only what you want** from the files someone offers you, and send many files at once from a browser.
- **See who joins your hub,** the moment they do, with **Remove** beside it.

## Safer

- **The Safe's fingerprint unlock is stronger.** Android itself now opens the Safe's key, only right after your fingerprint. It changes over when you update, with nothing to do. If only the fingerprint is on and a new one is added to your phone, the Safe asks for its PIN or password once.
- **Your phone's PIN, pattern or password can open the Safe too,** if you turn it on.
- **Encrypted browsers only:** a new switch in **Hub → Browser setup** for networks you don't trust. Qefto phones are always encrypted.
- One device can no longer take all of the hub's connections.

## Better and fixed

- **Player:** long films open again from Continue watching, MKV films jump straight to their place, and the picture follows your finger as you swipe.
- **Picture-in-picture:** the same video no longer shows twice, and tapping another video plays that one.
- **Sending:** photos and videos are shown as a grid, with sorting and search. A short gap in the Wi-Fi no longer fails a send.
- **Hub:** a phone's shared screen opens in browsers again, and devices that have left no longer show as connected.
- **Settings and Transfers** change view with a sideways swipe.
- Small phones and large text: words and buttons are no longer cut.

And many smaller fixes, all in the [changelog](https://github.com/nostafobic-dev/QEFTO/blob/main/CHANGELOG.md).

## Updating

Install it over the Qefto you have. Your files, settings and accounts stay. **Update every phone on your hub,** since going live from a joined phone needs 2.2.0 on the hub's phone too.

Coming from PRISM? Qefto installs next to it, as a new app. [Step by step](https://github.com/nostafobic-dev/QEFTO/blob/main/INSTALL.md#coming-from-prism)

## Install

Download **`QEFTO-2.2.0-arm64-v8a.apk`**; it fits almost every phone. Not sure, or it won't install? Take the universal one. You need Android 11 or newer. [Install guide](https://github.com/nostafobic-dev/QEFTO/blob/main/INSTALL.md)

## Check your download

<details>
<summary>SHA-256 of each APK, and the signing certificate</summary>

**2.2.0** (versionCode 381)

| File | SHA-256 |
|---|---|
| `QEFTO-2.2.0-arm64-v8a.apk` | `00ea125012ff73c15eca281e76c19694ed8162c52614be6dbdadbd1ad88eab9f` |
| `QEFTO-2.2.0-armeabi-v7a.apk` | `f1bc47e3190046177ac5510daf4cfd3bfec458a7de64f88a16ed0241ba0ac925` |
| `QEFTO-2.2.0-x86.apk` | `0107602da813439ed2b7172b3227df93b32cc752c61cc757af76c262f188b7a9` |
| `QEFTO-2.2.0-x86_64.apk` | `93b86d7a024c569a72066dadc994a9cb3a198408788803315fb053d74b901c3f` |
| `QEFTO-2.2.0-universal.apk` | `8ce3402917f3cb874057e9705202ba90da34302ba1f550a03963c281ad3b8881` |

Every APK is signed with the same key as PRISM 2.0.0. Its certificate's SHA-256:

```
66:8D:15:A3:C0:6B:BA:7D:97:61:4A:BC:3B:8C:C7:61:65:20:10:8A:6E:80:A7:41:8D:B5:DA:B4:15:4D:F4:2F
```

Check a file with `sha256sum <file>` and the signature with `apksigner verify --print-certs <file>`, or with an app such as AppVerifier.

</details>
