# Remote tunnels (removed in beta75)

The owner, 2026-12-06, after comparing the remote access options: "remove the others, but keep the codes safe in the
repo, so that I can add them if I think they're needed". Hub › Remote access now has **Tailscale** (VPN networks) only.
Decision N-167. Everything here is as it was in beta74 (commit `951e280`).

## What was removed

| Feature | Since | What it did |
|---|---|---|
| **Your own tunnel** | beta07 (N-35) | The user entered the public address of a tunnel they ran (playit.gg, Cloudflare TCP, frp, `ssh -R`); PRISM put the name in its certificate and accepted it as a host name. |
| **Quick tunnel with bore** | beta07 (N-35) | PRISM spoke the bore protocol to bore.pub or the user's own bore server and forwarded each visitor to the hub (`BoreTunnel`). |
| **Your own server (SSH)** | beta74 (N-166) | PRISM logged in to the user's server with JSch and a key in the Android Keystore and opened a public port there (`SshTunnel`). Design: `docs/SSH_TUNNEL.md`. |

## What's here

- `app/RemoteAccess.kt`: the whole beta74 file: settings for all three, `parse`, `certificateNames`, `hostAliases`,
  `urls`, `startTunnel`/`stopTunnel` (bore), `startSsh`/`stopSsh`/`trustSsh`/`forgetSshServer`, `SshKeys`, `BoreTunnel`.
- `app/SshTunnel.kt`: `SshWire`, `PinnedHostKey`, `SshState`, `SshTunnel`.
- `app/RemotePage.kt`: the beta74 Remote access page from `HubScreen.kt`, with the three panels, `SshPanel` and
  `sshKeyFile`.
- `tests/`: `RemoteAccessTest.kt` (parsing, the bore tunnel end to end with a fake bore server), `Beta60RemoteTest.kt`
  (your own tunnel's address), `Beta74Test.kt` (the SSH tunnel end to end against Apache MINA SSHD, and the SSH panel's
  screenshot), all as in beta74.
- `build/gradle-and-r8.md`: the Gradle and R8 lines the SSH tunnel needs (JSch pinned by SHA-256, MINA SSHD for tests);
  `build/JSch-BSD.txt`: JSch's licence (back to `licenses/` if JSch returns).
- `docs/SSH_TUNNEL.md`: the SSH tunnel's design and safety notes.

## What stayed in the app (so a tunnel can come back without touching the hub)

- `HubHttp(…, aliases = { … })`: extra Host values the hub accepts; plain HTTP to a name in it, or on the loopback
  listener, is sent to `https://` (N-161). Tested by `Beta71Test.tunnelsKeepHttps` and `Beta60VpnTest`.
- `HubTls.open(context, hosts)`: host names in the set go into the certificate as DNS names (`RemoteAccessTest`).
- The 127.0.0.1 listener (HTTPS only), where bore and SSH forwarded visitors.
- `GLOBAL_FAILURES` in `HubAccess`: the pairing pause after 30 wrong codes in 10 minutes from everyone together.

## How to bring one back

1. Copy the parts you need from `app/RemoteAccess.kt` into `app/src/main/java/dev/nostafobic/prism/RemoteAccess.kt`:
   the settings fields and their `load`/`save` lines, `parse`, `certificateNames`, `hostAliases`, `urls`, and the
   feature's start/stop functions (and `BoreTunnel` for bore, `SshKeys` for SSH). Remove those keys from
   `forgetRemovedTunnels`, which deletes them on phones since beta75.
2. In `HubRuntime.refresh()`: `val names = RemoteAccess.certificateNames()`, certificates for `hosts + names`, the
   listener with `{ RemoteAccess.hostAliases() }`, `urls = localUrls(hosts) + RemoteAccess.urls()`, and refresh when
   `names` change (see beta74's `HubRuntime.kt`). In `close()`: `RemoteAccess.stopTunnel()` / `stopSsh()`.
3. Put the panel back into `RemotePage` in `HubScreen.kt` from `app/RemotePage.kt` (and `SshPanel` for SSH).
4. SSH only: move `app/SshTunnel.kt` back to `app/src/main/java/dev/nostafobic/prism/`, add the lines in
   `build/gradle-and-r8.md`, and move `build/JSch-BSD.txt` to `licenses/`.
5. Move the matching tests from `tests/` back to `app/src/test/java/dev/nostafobic/prism/` (drop the first comment line).
6. Ask the owner, then update the privacy policy (PRIVACY.md, `app/src/main/assets/privacy.md`, `PrivacyScreen.VERSION`).
   The beta74 wording was:

   > - **Remote access** (off unless you turn it on): with **VPN networks** on, devices in your own Tailscale, ZeroTier or WireGuard network can reach the hub; that service is your own choice and its policy applies. With **Your own tunnel**, the tunnel you run forwards connections. With **Quick tunnel with bore**, PRISM connects to the bore server you choose (bore.pub by default, a free server run by a volunteer). With **Your own server (SSH)**, PRISM logs in to the server you enter, as the user you enter, with a key made on this phone: the key stays in Android's Keystore and can't be copied off the phone, and the setup line you add on the server only lets it open the one public port. PRISM keeps the server's address, the user name, the port and the server's fingerprint you confirmed in its private storage, and never puts them in the beta log. Tunnels only carry encrypted (HTTPS) traffic, also from browsers; they can see that someone connected and how much data moved, not the content. Tailscale, ZeroTier and WireGuard encrypt everything between your own devices, so browsers there use plain http:// inside that encrypted network.

7. Docs as for any release: CHANGELOG with Test this, ROADMAP, DECISIONS (reverse N-167), STATUS, README, GUIDE.

## The user guide's text as it was (GUIDE.md, beta74)

**Your own tunnel (advanced)**
If you run a tunnel yourself (playit.gg, Cloudflare in TCP mode, frp or bore on your own server, or `ssh -R`), forward **raw TCP** (not HTTP) to the phone's port 7743 and enter the public address it gives you under **Your own tunnel**, for example `x.playit.gg:12345`. PRISM adds that name to its certificate and accepts it as an address, so HTTPS stays encrypted from the browser to the phone; the tunnel only ever sees encrypted bytes. HTTP-mode tunnels (that decrypt traffic) aren't supported on purpose.

**Quick tunnel with bore (advanced)**
PRISM can open a tunnel itself through a [bore](https://github.com/ekzhang/bore) server: **Open tunnel** shows an address like `https://bore.pub:41234`. `bore.pub` is a free public server run by a volunteer, good for trying it out; for everyday use, run `bore server --secret …` on a machine you control and enter its address and secret.

**Good to know**
- While a public address or tunnel is on, anyone on the internet who finds it can reach the hub's pairing page. They still need the 8-character code from the phone, and PRISM pauses pairing for everyone after 30 wrong codes in 10 minutes. Through a tunnel all visitors share one limit of 6 wrong codes a minute.
- **Never open or forward a router port to the hub** (and don't let UPnP do it).
- The other device must trust the hub's certificate, exactly as at home.
- Speed depends on the phone's upload speed and the tunnel. Fast transfer is for two phones side by side and isn't used remotely.
- **Without anything on the phone:** a device at home can route your tunnel into the home network (a Tailscale *subnet router*, a ZeroTier managed route, or a WireGuard server on the router). Then open the phone's ordinary home address; give the phone a fixed address (DHCP reservation) so it doesn't change.

