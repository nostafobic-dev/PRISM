# Wi-Fi Direct and Fast transfer (removed before the stable release)

Phone-to-phone sending with no router (Wi-Fi Direct, "Nearby") and the opt-in **Fast transfer**: an encrypted native
link (J-PAKE pairing on the hub's code, then TLS 1.3) with live MB/s, resume and a streamed SHA-256 (decisions N-23,
N-27). The Nearby tab left the app in beta11 (owner); the code stayed in the app, unused, "for after the stable
release" (owner, 2026-12-06). Before the stable release (2026-12-08) the owner chose to move it here, like the remote
tunnels, so the app ships without it and it can come back.

Removed from the app at commit `bbb1bf2` (the last commit that still has it in `app/`).

## What's here

| Path | Was | What |
|---|---|---|
| `app/NativeLink.kt` | `app/src/main/java/dev/nostafobic/prism/` | `LinkWire` (the wire format), `LinkPake` (J-PAKE), `LinkServer` (the listener the hub ran per address), `LinkClient`, `LinkMeter` (MB/s) |
| `app/NearbyLinks.kt` | same | Wi-Fi Direct groups and peers (`P2pDriver`, `AndroidP2pDriver`), 5 GHz preference |
| `app/LinkReceiver.kt` | same | The receiving side: pairing, offers, resume, saving into Received |
| `app/LinkPanel.kt` | same | The Fast transfer panel (Compose) |
| `tests/*.kt` | `app/src/test/java/dev/nostafobic/prism/` | `NativeLinkTest`, `NativeLinkBenchmark`, `LinkReceiverTest`, `NearbyLinksTest` |
| `app-hooks/HubRuntime.kt.orig` | | `HubRuntime.kt` as it was, with the link listeners (`links`, `syncLinks()`, `linkPort`, `receiver`) |

## Putting it back

1. Copy `app/*.kt` back to `app/src/main/java/dev/nostafobic/prism/` and `tests/*.kt` to `app/src/test/java/dev/nostafobic/prism/`.
2. In `HubRuntime.kt` (see `app-hooks/HubRuntime.kt.orig`): the `linkPort` constructor parameter (`LinkWire.PORT`), the
   `links`, `linkTls`, `linkError` and `receiver` fields, `syncLinks()` (called at the end of `refresh()` and when the
   setting changes), `linkAddresses`, and closing the links and `receiver` in `close()`.
3. `HubService`: `internal var nearby: NearbyLinks? = null` in the companion, closed in `onDestroy()`.
4. `HubViewModel`: the `nearby`, `link` and `receiver` flows (see git history at `bbb1bf2`).
5. `Preferences` (`Models.kt`): `val nativeTransfer: Boolean = false`, read and written as `"nativeTransfer"` (the stable
   build removes the old key).
6. `HubAccess`: the two J-PAKE helpers below.
7. `AndroidManifest.xml`: `android.permission.CHANGE_WIFI_STATE` (and `NEARBY_WIFI_DEVICES` on Android 13+ for Wi-Fi
   Direct discovery), and `<uses-feature android:name="android.hardware.wifi.direct" android:required="false" />`
   (removed in beta93). That's a permission change: update the privacy policy and ask the owner.
8. Show the panel again (`FastTransferPanel`) where the owner wants it, and update GUIDE.md and the privacy policy.

The J-PAKE helpers that were in `HubAccess`:

```kotlin
 * The live pairing code, for the native link's password-authenticated key exchange (J-PAKE), which proves
 * both phones know the code without sending it. Nothing is consumed here: a successful exchange then calls
 * [pair] with the same code, and a failed one calls [failedPairing]. Rate limits are the same as typing a code.
 */
@Synchronized fun pairingSecret(client: String): String {
    val time = now()
    tries(client, time)
    val live = listOfNotNull(tickets["pair"], graced["pair"]).filter { it.until > time }
    insist(live.isNotEmpty(), 403, "The code is incorrect or has expired.")
    return live.first().code
}

/** A native pairing attempt whose key exchange failed: counts like a wrong code. */
@Synchronized fun failedPairing(client: String) {
    val time = now()
    runCatching { tries(client, time) }.getOrNull()?.add(time)
    everyone.addLast(time)
    failures["pair"] = CodeFailure.Wrong
}
```
