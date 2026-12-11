# PRISM: what comes next

The owner's plan after 2.0.0-beta04, in order. Each phase starts only after the owner tests the one before it. **Read this first in any new session.**

The owner's implementation brief (December 2026) set the current priorities: **reliable, fast and seamless before more visual ambition**. beta05 is the result. Its device checks come next.

| # | Phase | Status |
|---|---|---|
| 0 | Owner tests on real phones and reports bugs | 🔨 beta07 (PRISM Cloud with the Safe and camera backup, remote access, privacy policy; on top of beta06's screen sharing and players) is ready for the owner's phones; the checklist is in [TEST_REPORT.md](TEST_REPORT.md). Nothing has been device-tested yet |
| 1 | Fix everything found in testing | 🔨 beta05 fixed the brief's items (see [ROADMAP.md](ROADMAP.md)); whatever the phone tests find comes next |
| 2 | UI/UX | ✅ beta08: new visual language from the owner's references (light/dark, solid cards, black pills, floating tab bar), N-37. Next: the web hub/broadcast pages in the same look, and the owner's feedback |
| 3 | Motion graphics, refined to a polished, professional level | 🔨 beta06 (press, haptics, springs) + beta08 (page entrance stagger, count-up, tab pill, floating empty states). Tune on the owner's phone |
| 4 | Optimization and low-end devices | ⏳ (frame-time measurement already added: Settings → Smoothness) |
| 5 | Open-source release on GitHub | ⏳ |
| 6 | Desktop: Windows, Linux, macOS | 💤 **deferred**, when the owner has time |
| 7 | WAN: beyond the local network | ✅ beta07: opt-in **Remote access**: Tailscale/VPN listening, your own TCP tunnel address, and a built-in bore tunnel (N-35); guide in [GUIDE.md](../GUIDE.md#away-from-home-remote-access). No PRISM relay or server · beta75: tunnels removed at the owner's word, Tailscale/VPN only; the tunnels are in `removed_features/remote-tunnels/` (N-167) |

---

## Known issues reported by the owner

Status after beta05. Each item still needs checking on the owner's phones.

1. **Chrome says "Your connection is not private"** at `https://<phone-ip>:7743`. The hub's certificate comes from PRISM's own private authority, which browsers don't trust until it's installed on each device. Options to evaluate:
   - Make trusting it effortless: a one-tap "Install certificate" page, Android/iOS/Windows/macOS steps with screenshots, and a QR code that downloads the `.cer`.
   - Get a publicly trusted certificate for a per-device hostname (e.g. `<id>.prism-local.example` resolving to the LAN IP, with a DNS-01 certificate issued through a small PRISM service). This is how some local apps get a padlock with no setup. It needs a domain and a server, which ties into WAN (phase 7).
   - Offer an optional plain-HTTP mode on the local network, with a clear warning. Decision D-3 currently says HTTPS only; changing it needs the owner's decision.

   **beta05:** guidance on Connect (why it happens, Share/Export `.cer`, the fingerprint, steps per platform). HTTPS stays strict. No plain-HTTP mode and no public certificate service (N-22).
2. **File transfer speed is slower than SHAREit.** Likely causes to measure first:
   - browser uploads go in 1 MB chunks, each a separate HTTPS request with SHA-256 checked afterwards
   - downloads are served through NanoHTTPD in small buffers
   - TLS adds encryption cost on low-end phones
   - Wi-Fi Direct may connect on 2.4 GHz
   Ideas:
   - bigger chunks (4–16 MB) and several in parallel
   - larger socket and stream buffers
   - stream SHA-256 while receiving
   - use the ChaCha20 cipher on phones without AES hardware
   - for phone↔phone, a native transfer over raw TCP on Wi-Fi Direct with 5 GHz preferred, like SHAREit, instead of going through the browser protocol
   - show live MB/s
   - benchmark before and after, recorded in TEST_REPORT.md

   **beta05:**
   - The benchmark found browser uploads waiting about 40 ms per 1 MiB chunk (Nagle). That's fixed with `TCP_NODELAY` (N-24).
   - Downloads already stream.
   - Phone↔phone now has an opt-in **Fast transfer**: encrypted (J-PAKE pairing + TLS 1.3, not raw TCP), 5 GHz preferred, live MB/s, resume and a streamed SHA-256 (N-23).
   - Bigger or parallel browser chunks were *not* done: the brief keeps the browser protocol as it is.
   - Phone numbers are still needed before Fast transfer is turned on by default.
3. **WAN:** decided by the brief: bring-your-own tunnel only for now (see phase 7).

## 2. UI/UX: restrained Liquid Glass

> **Changed by the owner's brief (beta05).** Don't chase 100% iOS glass on every surface. It conflicts with staying smooth on 2–3 GB Android 11 phones, and the owner accepted the restrained approach:
> - Keep real blur and refraction for the floating chrome and a few hero surfaces where it adds visible value.
> - Keep cards, rows, Queue cards, fields and most controls on the Static tier.
> - Keep Android 11 and low-RAM phones on Static (this is what the code already does).
> - Respect the few-blurred-layers budget, and never trade away readability.
>
> **Do not start** the full-screen backdrop rewrite, refraction on every tile, or a broad motion pass. The ideas below stay as a wish list for small, measured steps after device testing, using the Smoothness numbers to show each step doesn't add jank.

The owner's verdict on beta04: *"Current UI isn't 100 % liquid glass like iOS 27."*

Where it falls short today (be honest about this when starting):
- Only floating chrome (top bar, tab bar, toasts) samples real content behind it. Cards, tiles, fields and sheets use the **Static tier** (a tinted gradient with no live blur), so they look like dark frosted panels rather than glass.
- Dialogs use the system's blur-behind on Android 12+. They don't refract, and on Android 11 they only dim.
- No surface reacts to light, scrolling or touch the way iOS glass does: there's no specular highlight that moves, no lensing at the edges while scrolling, and no "liquid" squish when pressed.
- The tab bar lens slides, but it doesn't morph or stretch like the iOS 27 tab bar.

Plan:
1. **One backdrop for the whole screen.** Record the page content (not just the area behind the chrome) into a layer, and let *every* glass surface sample it, cards included. Recursion is avoided by drawing glass on a separate overlay pass, not inside the recorded tree. Measure the GPU cost and keep the "≤ 3 blurred layers" budget by sharing one blurred copy and cropping it per surface.
2. **Real lensing.** Extend the AGSL shader with edge refraction that depends on each surface's own shape and thickness, a specular rim that follows a virtual light (the device tilt sensor, optional), and chromatic dispersion as the PRISM signature.
3. **Liquid interaction.** Pressed glass squishes and recovers with a spring. The tab-bar lens stretches between tabs. Sheets grow out of the control that opened them.
4. **Every control in glass**, matched to Apple's current HIG for iOS 27: segmented controls, sliders, toggles, menus, sheets, alerts, search fields, context menus. Check against Apple's published Liquid Glass guidance at the time, not memory.
5. **Light/dark and Clear/Tinted** variants. A legibility pass so text stays readable on any background.
6. Apply the same to the **web hub and the broadcast player** (CSS backdrop-filter + SVG/feDisplacementMap lens where supported).

## 3. Motion graphics

The owner wants the motion graphics refined to a polished, professional level.
- A motion spec: shared spring values, durations and easing; every transition named.
- Shared-element transitions: a tile expands into its page, a list item into the player, the code chip into the code sheet.
- PrismFx v2: light that refracts across the glass on success, failure and start; a toggle bloom that bends the backdrop; a progress shimmer that reads the content behind it.
- Intro-to-app handoff: the PRISM emblem from the film lands in the top bar.
- Haptics paired with every major motion.
- Respect Reduced motion everywhere (cross-fades only).

## 4. Optimization and low-end devices

Goal: smooth on cheap 2–3 GB RAM phones on Android 11, and smaller downloads.
- **APK size:** today 64–75 MB per CPU type, mostly FFmpeg (~31–36 MB) and Python/yt-dlp (~13–14 MB).
  - Build a slimmer FFmpeg with only the codecs PRISM uses.
  - Consider downloading the engine on first run (optional "Lite" build).
  - Turn on R8 shrinking and resource shrinking for release builds. (Done in 2.0.0-rc1, N-241.)
  - Publish an App Bundle so stores deliver one CPU type.
- **Runtime:**
  - Baseline Profiles for startup and scrolling. (A hand-written profile for the interface in 2.0.0-rc1, N-241; one recorded on a phone with Macrobenchmark can replace it.)
  - JankStats-driven glass quality (drop to Static when frames are missed).
  - Lazy lists (LazyColumn) for the Library, Queue and playlists.
  - Thumbnail caching, and fewer recompositions.
- **Low-RAM mode:** automatic on `isLowRamDevice` or under 3 GB, with Static glass, fewer effects, one download at a time and smaller thumbnails. It can also be switched on manually in Settings.
- **Battery:** check wake/Wi-Fi locks and polling intervals; the hub should back off when idle.
- **Measure before and after:** startup time, frame times, memory and APK size, recorded in docs/TEST_REPORT.md.

## 5. Open-source release

- Release signing. Owner's decision: their own new key, or the V1.2.0 key so the release updates the old app in place.
- Remove `reference/v1.2.0/` from the public repo, and check old commits for anything private.
- Add CONTRIBUTING.md, SECURITY.md (private vulnerability reports), CODE_OF_CONDUCT.md, and issue/PR templates.
- License audit: every bundled component in `licenses/` and compatible with GPL-3.0 (yt-dlp, FFmpeg components, Media3, WorkManager, NanoHTTPD, Bouncy Castle, ZXing, Coil, scrypt, Geist).
- Tag-triggered GitHub Actions: build signed release APKs and attach them to the release page. The key is stored as a GitHub secret.
- Repository description, topics, screenshots, and a short demo video.

## 6. Desktop: Windows, Linux, macOS

> **Deferred until the owner has time (brief §12).** The web hub already serves desktop browsers. Don't start Kotlin/Compose Multiplatform, desktop packaging or desktop engine work in the current cycle. These notes stay for later.

Approach to evaluate first: **Kotlin Multiplatform + Compose Multiplatform**, so the engine and most UI code are shared.

What carries over almost as-is (plain Kotlin/JVM):
- The hub server (NanoHTTPD, TLS, access codes, broadcast, clipboard).
- OutboundPolicy, MediaTools and ConvertCommand, Playlists, and PRISM Cloud's encryption and folder log.
- The web hub and broadcast player, which are just files.

What needs a desktop version:
- Running yt-dlp and FFmpeg: ship the official binaries per operating system instead of the Android libraries.
- File picking and storage paths.
- The private certificate store: OS keychain instead of Android Keystore.
- Notifications and background work.
- The media player: VLCJ or JavaFX media, or an embedded web player.

Liquid Glass on desktop: Compose on Skia supports runtime shaders, so the same AGSL-style lens can be ported to SkSL. Native window blur is available too: Windows Mica/Acrylic, macOS vibrancy.

Work needed first: move the engine into a `:core` Gradle module with no Android imports, and put the Android-only parts behind interfaces.

## 7. WAN: beyond the local network

Goal: pairing, file sharing, the clipboard, broadcast and watch party work between devices **on different networks**, safely.

> **This cycle: option 1 only (brief §12).** The guide is in [GUIDE.md](../GUIDE.md#away-from-home-remote-access) (extended in beta07, N-35). Before writing it, the hub's bind addresses and certificate names were checked (`HubAddressTest`):
> - The hub never listens on VPN or tunnel interfaces (Android's `tun`, which Tailscale, ZeroTier and WireGuard all use on the phone).
> - It never puts Tailscale's 100.64/10 addresses in the certificate.
> - So the guide reaches the phone's *home LAN address* through a subnet router at home.
>
> Letting the hub listen on a tunnel address would be a security change for the owner to decide, so it was not done. Also not built: a PRISM signalling service, STUN/ICE, TURN, a relay, accounts, public discovery or a cloud control plane. The guide never tells anyone to open a router port.

Options, from simplest to most capable:
1. **Bring-your-own tunnel.** Document how to use Tailscale, ZeroTier or WireGuard; PRISM just works over the virtual network. This needs no code and makes a good first step. *Done as a guide; works today only by routing to the phone's LAN address (see above).*
2. **Direct connection with NAT traversal.** Peers find each other through a small signalling server, then connect directly through the home router using STUN/ICE (likely WebRTC data channels for phone↔phone and phone↔browser). TURN relays the traffic when a direct path fails.
3. **PRISM relay service.** A self-hostable relay (open source, Docker image) forwards traffic between paired devices that can't connect directly. The traffic is end-to-end encrypted, so the relay sees no content.

What WAN changes and must be redesigned:
- **Identity and trust:** device keys instead of "anyone on my Wi-Fi". Pairing by QR or code exchanges public keys, and only paired keys can connect.
- **Encryption:** end-to-end (Noise protocol or TLS with pinned device certificates), not just the hub's private CA.
- **Exposure:** never open a port to the internet by default; no UPnP without asking.
- **Access codes:** the 15-second codes stay, but rate limits, lockouts and audit logs matter far more on the internet.
- **Bandwidth:** adaptive streaming (HLS/DASH, made with the bundled FFmpeg) for broadcast and watch party over slow links; resumable, chunked transfers.
- **Abuse and legal:** no public listings or discovery of strangers' content; sharing stays invite-only.
- **Threat model first:** write docs/WAN_SECURITY.md before any code. Review it with the owner.

Prepare now (cheap, helps later):
- Keep transport separate from features. The hub routes shouldn't assume the local network, so a WAN transport can plug in.
- Keep all security decisions in HubAccess, BroadcastHub and OutboundPolicy, which already centralise them.
- Avoid new features that depend on "same Wi-Fi" assumptions.
