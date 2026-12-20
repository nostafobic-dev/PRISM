# Removed features

Code taken out of the app but kept here so it can come back. Nothing in this folder is compiled or shipped: Gradle only
builds `app/src/`. Each feature has its own folder with the files as they were, their tests, their build lines and a
README that says how to put it back.

| Folder | What | Removed in | Why |
|---|---|---|---|
| [`remote-tunnels/`](remote-tunnels/) | Remote access through your own tunnel address, the bore tunnel and the SSH tunnel (JSch) | beta75 (2026-12-06) | Owner: Tailscale is the practical way; "remove the others, but keep the codes safe in the repo" |
| [`wifi-direct/`](wifi-direct/) | Wi-Fi Direct (Nearby) and the native Fast transfer link (J-PAKE + TLS 1.3) | stable prep (2026-12-08) | Unused since beta11; the owner: move it out before the stable release, keep it restorable |
| [`cloud-duplicates/`](cloud-duplicates/) | Cloud → Places → Duplicates (exact copies by checksum) | beta94 (2026-12-11) | Owner: PRISM already skips a file whose content is in the cloud, so the page isn't needed |
| [`themes-rc11/`](themes-rc11/) | The Sorbet, Polar, Afterhours and Signal themes: looks, fonts, intros, app icons | rc12 (2026-12-12) | Owner: "remove these theme's: Afterhours, polar, signal, sorbet"; seven themes from the owner's palettes came instead |
| [`fonts-rc30/`](fonts-rc30/) | Linen's Instrument Sans and Velvet's Cormorant Garamond italic and Mulish | rc30 (2026-12-14) | Owner: Linen's and Velvet's fonts "looks cheap, use bold, modern fonts" (N-303) |
| [`fonts-2.1.0/`](fonts-2.1.0/) | The themes' text faces (Archivo, Manrope, DM Sans, Rubik 400–700, Outfit 400/600, Barlow, Jost, Hanken Grotesk, Figtree, Nunito Sans, Inter, Work Sans, Karla, Public Sans) and Geist | 2.1.0 (2026-12-19) | Owner: one text face in every theme, Host Grotesk (N-326, N-329) |
| [`themes-2.1.0/`](themes-2.1.0/) | The Crema and Gallery day themes: looks, fonts, intros, app icons | 2.1.0 (2026-12-19) | Owner: "remove the day themes Crema and Gallery entirely, icons too" (N-332, N-338) |
| [`night-themes-2.1.0/`](night-themes-2.1.0/) | rc19's seven night themes (Obsidian, Velvet, Tide, Aurora, Indigo, Cognac, Slate): looks, two fonts, intros, app icons, Rc19Test | 2.1.0 (2026-12-20) | Owner: keep Dark and add their five night sets, "you don't need to add 7 night theme, only add these" (N-332, N-339) |
