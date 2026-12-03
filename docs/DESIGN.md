# PRISM design language

Black, silver and light. PRISM looks like a glass prism on a dark desk: surfaces are translucent and lit at the edges, and color appears only as **refracted light**, never as flat fills.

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

- Every tappable surface uses `prismClickable` or `liquidPress`: it sinks to 0.955 (large tiles and rows 0.982, icon buttons 0.9) with a critically damped spring and returns with a small overshoot (`PrismMotion`). The scale is applied in a placement layer, so pressing never recomposes.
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
