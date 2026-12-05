# PRISM design language

Black, silver and light. PRISM looks like a glass prism on a dark desk: surfaces are translucent and lit at the edges, and color appears only as **refracted light**, never as flat fills.

## Themes (beta65, N-141 … N-146)

Light and Dark below stay the default pair. Nine more presets (`design/Looks.kt`, `PrismLooks`) each carry the owner's exact three colours (main = page, second = titles and hero, accent = buttons and active states), a type set, a surface kind (flat for Kiln, Sorbet, Crema, Voltage; tinted glass for Linen, Matcha, Polar, Afterhours, Signal) and a slowly moving backdrop (`design/Silk.kt`). Day themes: Sorbet, Crema, Linen, Matcha; night: Kiln, Polar, Afterhours, Signal, Voltage. Screens read colours only through `PrismColors` / `Prism.palette` (with `title` for large titles) and type through `Prism.type`, so every screen follows the theme with no per-screen code. Pop-ups pass `glass(…, solid = true)`. Icons, the Meniscus tab bar and motion characters follow in beta66–68.

## beta08 visual language (current, N-37)

The Liquid Glass sections below describe the look before beta08 and are kept for history.

- **Palette by role** (`design/Tokens.kt`): light = paper `#F2F1EE`, cards `#FFFFFF`, wells `#ECEBE7`, lines `#E6E5E0`, ink `#0E0E10`, secondary `#55544F`, muted `#7A7974`, faint `#A6A5A0`; accent pill = ink with white text. Dark = `#0B0B0D`, cards `#17171A`, wells `#242428`, ink `#F4F4F7`, accent = white with dark text. Accents: blue, violet, green, orange, rose, used only for dots, small icons and hero cards.
- **Surfaces**: solid cards (28 dp), pills for buttons, fields, chips and segmented controls; icons in 44–48 dp round wells; grouped rows with inset dividers; hairlines only in dark.
- **Type**: Geist; large bold titles; grey section labels; 16 sp body.
- **Hero cards**: a black card (both themes) for the main figure and quick actions; one violet gradient card for the Safe.
- **Sides** (N-39): four sides (Media, Hub, Cloud, Files), each with its own tab bar ending in Settings. Top bar: the side button (mark, small PRISM wordmark over the side name, chevron; the page name replaces it as the large title scrolls away) and the profile pill (Telegram photo or initials, @username, or "Sign in"). Sides turn in 3D (both faces rotate about Y with depth and fade); tabs slide 56 dp from their side; nested pages slide by depth. Grouped views use `SubTabs` (segmented switch under the page title).
- **Codes and copying** (N-42): one-time codes are shown one character per box (`CodeBoxes`, a gap after the fourth) with a **Copy code** button; nothing in PRISM is selectable by press-and-hold; copyable values get a `CopyButton`. The web pages match (`.code-boxes`, `.otp`), with no text selection or tap highlight outside inputs and a press response on every button.
- **Edges**: no stretch. A damped pull at the top reveals the PRISM mark assembling piece by piece (tick at full); the bottom just stops (soft tick).
- **Logo** (N-38): the owner's mark, four rounded triangles turning around a centre (`design/PrismMark.kt`: `PrismMarkTile`, `PrismGlyph`). Tile `#171A1E` with a white mark on light pages; an ink tile with a `#171A1E` mark on dark pages. Tile corners are 23 % of its side, the mark is 58 % of it. The **PRISM** wordmark is flat ink. Launcher icon: the same tile and mark, shaped by the launcher.
- **Chrome**: no top bar surface (logo + wordmark, round settings button; the page colour fades in behind); floating white tab bar whose active tab grows into a black pill with its label.
- **Motion**: `entrance()` stagger on page open, `CountUp`, `floating()` empty-state icon, tab pill spring, liquid press, gliding progress. Reduced motion turns them off.
- **Player**: follows the theme like every screen (cover-colour wash on paper or a deeper glow on dark; the play disc is the theme's accent pill). The video surface and its overlay controls are always white on black. Media controls in `design/Media.kt` take a colour (ink on the page, white over video).

## Core theme (kept from V1.2.0)

| Token | Value | Use |
|---|---|---|
| Black | `#000000` | Canvas |
| Panel / PanelRaised | `#101012` / `#1C1C20` | Deep glass tint |
| White | `#F4F4F7` | Primary text |
| Silver | `#DEDEE4` | Icons, emphasis, primary CTA |
| Muted / Faint | `#ABABB6` / `#75757F` | Secondary text, idle states |
| Spectrum | Rose `#FF80AB`, Violet `#C294FB`, Cyan `#82E0FF`, Mint `#A7E9AC` | Light field, PrismFx, focus, never fills |
| Success / Caution / Fault | `#A0E3BE` / `#F2D29B` / `#FFABB5` | Status dots and messages |

Type: **Geist** for everything, **PRISM Vector** for the wordmark only. Large titles are 34 sp bold with tight tracking.

## Liquid Glass

Glass has three layers, drawn in order:

1. **Backdrop:** what is behind, blurred (~20 dp), saturated and slightly refracted at the edges. Used by floating chrome (top bar, tab bar, toasts).
2. **Tint:** a dark four-stop gradient whose opacity follows **intensity** (0 = clear, 1 = tinted). It is never fully opaque and never fully clear (`GlassMath`).
3. **Light:** a specular sheen from the top-left and a 1 dp rim that is bright on the lit edges and dim on the far ones. The rim strengthens as glass gets clearer so edges stay legible.

Rules:

- **≤ 3 blurred layers** visible at once. Siblings share one backdrop capture.
- Glass sits on the **prism light field** (soft spectrum glows on black) so there is always something to refract.
- **Quality tiers:** Backdrop (real blur; Android 12+, with the AGSL refraction lens on 13+) → Static (tint + light, no blur). Static is used on Android 11 and on low-RAM devices.
- Intensity is a user setting with presets Clear / Default / Tinted.

## Layout

- **Content-sized controls.** A short label gets a small chip or button. Only primary CTAs span the width.
- **Bento grids** for hubs of features (Hub home), **FlowRow** for groups of chips, **segmented glass** for either/or choices (Video/Audio, Send/Receive).
- **No full-width boxes stacked one after another.** Group related items and give each group its own shape.
- Floating **pill tab bar** at the bottom, with a large title at the top of each section.
- Spacing comes only from the 4 dp scale (`PrismSpace`). Radii: chip 14, control 18, tile 26, card 28, sheet 34.
- Every interactive element is ≥ 48 dp to touch, even when it looks smaller.

## Motion (PrismFx, M1)

| Moment | Effect | Max |
|---|---|---|
| Toggle on | refraction bloom from the thumb | 300 ms |
| Feature start | light sweep across the surface | 450 ms |
| Success | prismatic sweep + check morph, `CONFIRM` haptic | 450 ms |
| Failure | small shake + red-shifted shimmer, `REJECT` haptic | 400 ms |
| Progress | slow shimmer along the track | loop, paused offscreen |
| Navigation | container transform / fade-through | 300 ms |

- Springs for anything the finger moves (the tab lens uses damping 0.72).
- **Reduced motion** (animator scale 0) turns every effect into a short cross-fade.
- Animated values are read in the layout or draw phase, not in composition.
- Infinite animations pause when the screen is not resumed or is offscreen.

## Touch (beta06)

- Every tappable surface uses `prismClickable` or `liquidPress`: it sinks to 0.955 (large tiles and rows 0.982, icon buttons 0.9) with a critically damped spring and returns with a small overshoot (`PrismMotion`). The scale is applied in a placement layer, so pressing never recomposes. The press wash (8 % white) is drawn in the surface's shape: pass `shape =` to `prismClickable` when the clip comes after it in the chain (round buttons, rounded cards and tiles), or the wash shows as a square on the dark theme (`PressWashTest`).
- Haptics come from `PrismHaptics`: a segment tick for selection (switches, segmented controls, menus, tabs), confirm for a switch turning on, a tick at a slider's ends.
- The tab lens stretches with its travel; a GlassSelect menu grows from its field; GlassDialog rises with a spring. Reduced motion snaps menus and sheets into place.

## Player (beta06)

- `design/Media.kt`: `GlassSeekBar` (tap or drag, thickens and shows a time bubble while scrubbing, seeks on release), `TransportButton` (silver play disc, or glass over video), `MediaButton` (borderless, with a lit dot for repeat and shuffle), `PrismSpinner`, `NowPlayingBars`, `LevelPill`.
- Songs: the cover is the hero (up to 400 dp, 30 dp corners, deep shadow, settles to 0.9 when paused) and its average colour lights the background; on Android 12+ the cover itself is blurred behind.
- Video: overlay chrome on gradients, hidden after 3.2 s of play; double-tap washes on the sides; brightness and volume pills.
- Playback position is read only in the seek bar's draw and in two small time labels.
- The browser player (`assets/hub/watch.*`) follows the same language: glass top bar, overlay chrome, glass menus, the cover's colour as ambient light.

## Accessibility

- Every custom control sets its semantics role, state and label.
- Text contrast is checked at Clear and at Tinted.
- No information conveyed by color alone: status dots come with a word.
