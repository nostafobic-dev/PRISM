# Built-in SSH tunnel (step 4): design for the owner's OK

Status: **built in beta74** (owner, 2026-12-06: "Yes, build it with JSch and update the privacy policy"). Code:
`SshTunnel.kt` (`SshWire`, `SshTunnel`, `PinnedHostKey`), `RemoteAccess.kt` (`startSsh`, `trustSsh`, `SshKeys`),
`HubScreen.kt` (`SshPanel`); tests `Beta74Test` (a real SSH server, Apache MINA SSHD, in the tests). Decision N-166.

## What it does

PRISM connects from the phone to **your own server** over SSH and asks it to listen on a public port. Anyone who opens
`https://your-server:8443` reaches the hub on the phone, the same way the bore tunnel works today, but through a
server you already have, with nothing to install on it (every Linux server already runs SSH).

## What you do, once

1. Hub › Remote access › **Your own server (SSH)**: type the server's address, its SSH port (22), your user name and the
   public port to open (for example 8443).
2. PRISM makes a key for this phone. **Copy setup line** gives one line to paste into `~/.ssh/authorized_keys` on the
   server, already locked down:

   ```
   restrict,port-forwarding,permitlisten="0.0.0.0:8443" ecdsa-sha2-nistp256 AAAA… PRISM
   ```

   `restrict` means this key can't open a shell, read files or do anything else; `permitlisten` allows that one port
   only (OpenSSH 7.8 or newer). For other people to reach the port, the server's `/etc/ssh/sshd_config` needs
   `GatewayPorts clientspecified` (one line; PRISM shows it with a Copy button).
3. **Connect**. The first time, PRISM shows the server's fingerprint (`SHA256:…`) to compare with what the server prints
   for `ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub`. Once you confirm it, PRISM remembers it. If it ever changes,
   PRISM stops and warns you instead of connecting.
4. Then it's like bore: Open or Close the tunnel, a status line, reconnecting by itself if the network drops.

## Safety

- **The key stays in Android's Keystore** (ECDSA P-256). It can't be copied off the phone, not even by PRISM. No
  password is ever stored. "Forget this key" deletes it.
- **The server's fingerprint is pinned:** no silent "accept new key".
- **Visitors still need the pairing code.** Tunnelled connections arrive at the hub's loopback listener, which is HTTPS
  only (beta71), with the same code and rate limits as today. The server only carries encrypted bytes.
- **Never in the beta log:** the server's address, the user name, the key or the fingerprint; only states
  ("connecting", "open", "failed: host key changed").
- **Privacy policy:** one more line under Remote access ("With your own server (SSH), PRISM connects to the server you
  enter, with a key made on this phone…"). Needs the owner's OK.

## The new dependency

**JSch** (the maintained fork, `com.github.mwiede:jsch` 2.28.9), BSD-3-Clause (compatible with GPL-3.0), about 700 KB
before shrinking, no other libraries (`licenses/JSch-BSD.txt`). Pinned by SHA-256 like TDLib and NewPipe. Signing goes through the Keystore (JSch lets PRISM sign
without the key leaving it). Considered: sshj (Apache-2.0, more libraries), Apache MINA SSHD (much bigger), writing
SSH ourselves (no).

## Is it seamless?

Inside PRISM: yes. A key is made for you, you paste one line and check one fingerprint. On the server you need one line
in `authorized_keys`, possibly one line in `sshd_config`, and the port open in its firewall. That's as simple as an SSH
tunnel gets. If that's too much, bore and Tailscale stay as they are.

## Questions for the owner

1. Build it?
2. Add JSch (BSD-3-Clause) as a dependency?
3. Update the privacy policy with the line above?
