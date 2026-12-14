# PRISM — UI/UX Audit and Premium Redesign Plan

| | |
|---|---|
| **Audited build** | `2.0.0-rc24` (versionCode 332), commit `fd4dcc6` |
| **Date** | 2026-12-14 |
| **Scope** | Every screen, sheet, menu, notice and shared component of the Android app; the browser hub pages (lighter pass) |
| **Status** | Audit and plan only. No source, theme, build or component was changed to produce it. |
| **Reviewed** | 2026-12-14 in [REVIEW.md](REVIEW.md): numbers re-checked, five corrections made in place (marked *Corrected*), gaps filled and additions. Where the two differ, REVIEW.md wins. Start at [README.md](README.md). |
| **Who it is for** | The owner (to understand *why*), and an AI coding assistant (to implement one phase at a time) |

---

## How to read this document

Every finding carries a label, so you always know how sure it is:

| Label | Meaning |
|---|---|
| **[Code]** | Confirmed in the source (file and line given). |
| **[Render]** | Confirmed in a real rendered screenshot of the app (Robolectric, see §2.6) or the hub page (Chromium). |
| **[Measured]** | A number computed from the code: WCAG contrast ratios, counts of values. |
| **[Judgment]** | A design recommendation based on design principles and the reference apps, not on a defect. |
| **[Assumption]** | Inferred because it could not be seen (e.g. live blur on a real phone). |
| **[Decision]** | Needs the owner's product decision before anyone implements it. |

Paths are relative to `app/src/main/java/dev/nostafobic/prism/` unless they start with `app/`, `docs/` or `tools/`. Priorities: **P0** foundation, **P1** high impact, **P2** refinement, **P3** optional polish. Issue IDs (e.g. `TOK-03`) point into the **Change register** (§14).

## Table of contents

1. [Executive summary](#1-executive-summary)
2. [Product and existing design assessment](#2-product-and-existing-design-assessment)
3. [Overall design direction](#3-overall-design-direction)
4. [Major design problems](#4-major-design-problems)
5. [Theme and colour system audit](#5-theme-and-colour-system-audit)
6. [Proposed design system](#6-proposed-design-system)
7. [Navigation and information architecture](#7-navigation-and-information-architecture)
8. [Screen-by-screen audit and redesign](#8-screen-by-screen-audit-and-redesign)
9. [Dialogs, popups and component audit](#9-dialogs-popups-and-component-audit)
10. [Interaction and UX improvements](#10-interaction-and-ux-improvements)
11. [Accessibility and Android usability](#11-accessibility-and-android-usability)
12. [Design consistency cross-check (matrix)](#12-design-consistency-cross-check)
13. [Priority matrix](#13-priority-matrix)
14. [Detailed change register](#14-detailed-change-register)
15. [Phased implementation roadmap](#15-phased-implementation-roadmap)
16. [Design specifications and visual references](#16-design-specifications-and-visual-references)
17. [Testing and quality checklist](#17-testing-and-quality-checklist)
18. [Final recommendations and decisions needed](#18-final-recommendations-and-decisions-needed)
19. [Audit coverage checklist and limitations](#19-audit-coverage-checklist-and-limitations)

---

## 1. Executive summary

**The short answer to "why doesn't PRISM feel premium?"** PRISM is not missing effort. It is missing *restraint and a single identity*. The engineering underneath is strong (a full custom design kit, real accessibility work, careful motion, reduced-motion support, 679 tests). What holds it back is that almost every visual decision has been made more than once:

1. **There is no single PRISM look.** 16 themes each bring their own fonts (26 extra font families), surface style, icon style, motion style and tab bar, and You › Style lets the user override motion, icons and tab bar again. That is **960 possible combinations** of the app. Premium apps (Coinbase, Revolut, Opal, Linear) have one identity in a light and a dark version; colour is the only thing a theme changes. **[Code]** `design/Looks.kt`, `design/Style.kt`
2. **The themes were built from poster palettes.** Each theme applies a "60 % main colour" literally as the page colour. That works on a landing page; behind lists, forms and file names it becomes tiring (butter-yellow, lemon, rose-marble and mid-grey pages) and it breaks contrast: 6 of 8 day themes have helper text below 4.5:1 and two themes have an accent that disappears into the page (Murano 1.25:1, Matcha 2.71:1). **[Measured]** §5.2
3. **Decoration is doing the job identity should do.** A paper texture on every theme, moving "silk" glows, frosted fields, a scroll-edge blur, refraction blooms, marker-pen links, floating empty-state icons. In the real renders the texture makes the Light theme look blotchy and grey. **[Render]** The owner's own standard says glow, blur and texture "MUST NOT be the app's identity". **[Code]** `.claude/skills/personal-app-standards/SKILL.md` §2
4. **The four main features are hidden.** Media, Hub, Cloud and Files are switched by *holding* the logo; a tap only shows "Hold to switch". Meanwhile each side spends one of its 4–5 tab slots on its own **Settings**, and app-wide settings live in a fifth place (You) plus a theme switch in the top bar: **six places to look for a setting**. **[Code]** `AppChrome.kt`, `ui/shell/Destination.kt`
5. **The design kit is incomplete, so screens improvise.** Screen files use **429 raw `dp` values** against 379 spacing tokens, **12 different corner radii**, **16 different icon sizes**, and the type scale has only 7 styles with nothing between 16 sp and 22 sp. Button labels are 13 sp, field labels 11 sp. **[Measured]**
6. **Buttons don't express importance.** Primary buttons are small, content-sized and often sit beside a grey note; one card can hold three black primaries (Hub › Join); settings are written as stacks of full-width buttons; *Cancel* and *Sign out* carry the same ✕ icon; *Keep* carries a ✓. **[Code]** **[Render]**
7. **Icons come from two families.** The default set mixes thin outline icons with solid Material-style glyphs (37 of 108 are solid), even inside the same tab bar; the link icon stands for ten different things (share, analyze, remote, open, browser setup…). **[Render]** contact sheet, §6.5
8. **Small state and contrast failures add up.** The "off" track of every switch, slider and segmented control is ~1.2:1 against its card in all 16 themes; text fields have no focus state; five controls are below the 48 dp touch minimum; errors disappear in a 3.8-second toast (36 error toasts). **[Measured]** **[Code]**

**What to keep:** Geist as the typeface, the warm-paper Light and near-black Dark palettes, the floating pill tab bar, the bottom-sheet system, the section-card idea, the press feedback and haptics, the reduced-motion work, the honest, plain wording, and the original concept in `docs/DESIGN.md`: *"black, silver and light… colour appears only as refracted light"*. That concept is better than what was built on top of it.

**Recommended direction — "Quiet Prism"** (§3): one structure, one type family (Geist), one icon family (Phosphor, already bundled), one motion set, one tab bar; a monochrome interface where ink is the primary action; colour reserved for status and for a single, user-choosable accent; the spectrum used as a *signature* (logo, live progress, success) rather than as wallpaper. Themes become colour-only.

**Recommended first phase:** **Phase 1 — Foundations** (§15): semantic colour roles, a complete type scale, spacing/radius/icon/elevation/motion tokens, contrast fixes to Light and Dark, and a screenshot baseline. Nothing visible should be redesigned before that exists, or every screen will be redesigned twice.

**Decisions only you can make** (§18): how many themes stay (D1, D2), whether the four sides move into the bottom bar (D3), whether texture and moving backdrops become an opt-in (D5), and whether Style › Motion/Icons/Tab bar choices are retired (D6–D8).

---

## 2. Product and existing design assessment

### 2.1 What PRISM is and who it serves

PRISM is a multifunction **media utility** for Android with four "sides" (`ui/shell/Destination.kt`):

| Side | Tabs | Job | Likely frequency **[Assumption]** |
|---|---|---|---|
| **Media** | Download · Queue · Library · Settings | Download video/audio/playlists via yt-dlp, track the queue, play what was saved | Highest: the app opens here by default |
| **Hub** | Hub · Share (Send / Receive / Clipboard) · Broadcast (Go live / Watch) · Settings | Local network hub: pair phones and browsers, send files, share clipboard, stream videos or the screen | Medium, in bursts |
| **Cloud** | Files · Search · Backup · Settings | Encrypted cloud on the user's own Telegram, Safe, albums, folder backup | Medium; backup runs in background |
| **Files** | Browse · Search · Clean · Apps · Settings | Phone file manager, albums, large files and duplicates, APK backup | Medium-low |

Shared parts: a full video/audio player (`PlayerUi.kt`, 1451 lines), mini player, picture viewer, notices/toasts, the You sheet (account, themes, app icon, style, app lock, about), the opening animation and welcome tour. Separate activities handle share-sheet entry points (quick download, send to hub, upload to cloud, open with).

The user is a **power user who wants many tools in one app** but, like every user, performs one task at a time. The design's job is therefore *"many capabilities, one calm surface"* — the owner's own principle 9: *manage complexity; do not delete it*.

### 2.2 How the UI is built

| Aspect | Finding |
|---|---|
| Stack | Kotlin, Jetpack Compose, **no Material** (forbidden by `CLAUDE.md`); everything drawn by the in-house kit in `design/` (37 files, 8,381 lines). **[Code]** |
| Tokens | `design/Tokens.kt`: `PrismPalette` (24 colour roles), `PrismSpace` (8 steps), `PrismRadius` (6), `MinTouch`. `design/Type.kt`: 7 text styles + wordmark. **[Code]** |
| Themes | `design/Looks.kt`: 16 `PrismLook`s (8 day, 8 night), each = palette + `ThemeType` (fonts) + `SurfaceKind` + `MotionKind` + `IconKind` + `BarKind`. **[Code]** |
| User style overrides | `design/Style.kt`: Motion (5), Icons (6), Tab bar (2). **[Code]** |
| Effects | Glass and frost (`Glass.kt`, `Backdrop.kt`, `Sheet.kt`), texture tile on every theme (`Textures.kt`), moving silk backdrop (`Silk.kt`), scroll-edge blur (`ScrollEdge.kt`), PrismFx blooms/sweeps (`PrismFx.kt`). **[Code]** |
| Shared components | Buttons by `ButtonKind` (6 kinds), toggle, field, segmented, chip, select, slider, progress, sheet/dialog, menu, section cards, toast/notice cards, explorer rows, video cards. **[Code]** |
| Screen sizes | Pages use 16 dp side margins and fill the width; the top bar is capped at 640 dp but page content is not. Landscape turns sheets into a right-hand panel. **[Code]** `ui/shell/PrismShell.kt:124`, `ui/shell/Page.kt`, `design/Sheet.kt` |

### 2.3 Is there a genuine design system?

**Partly.** There is a real component layer that every screen uses (good), and colours are read by role (good). But a design system is the *rules*, not just the parts, and the rules are missing or overridden:

| Layer | Exists? | Gap |
|---|---|---|
| Colour roles | Yes | Roles named by hue (`blue`, `violet`, `rose`) and legacy names (`White` = text, `Black` = page, `Cyan` = "highlight"); hue roles are aliased to the accent or ink in 14 themes, so they carry no meaning. No disabled, focus, scrim, control-border or inverse roles. |
| Type scale | 7 styles | No style for buttons (they use 13 sp `label`), no 17–20 sp level, caption at 11 sp used for real information; themes swap the display face and size (32–48 sp, capitals in 6 themes). |
| Spacing | 8 steps | Missing 24, 32, 48; `xxl` is an odd 28. Screens add `+ 2.dp` to steps (10 dp, 6 dp, 14 dp). |
| Radius | 6 tokens | Code uses 12 other raw radii; two sheet radii: in-app sheets use `SHEET_RADIUS` (28), the three share-sheet cards (`HubSendActivity`, `ShareActivity`, `OpenWith`) use `PrismRadius.sheet` (32) (*Corrected*, REVIEW §2); `docs/DESIGN.md` lists different values (14/18/26/28/34). |
| Icon sizes | None | 16 sizes from 10 to 42 dp. |
| Elevation | None | Ad-hoc shadows of 1, 2, 6, 14 dp. |
| Motion | Per-component constants + 5 user-chosen "characters" | No shared duration/easing table. |
| Documentation | `docs/DESIGN.md` | Half of it describes the pre-beta08 "Liquid Glass" look; radii and accent rules no longer match the code. |

### 2.4 What already works (keep it)

- **Geist** is an excellent choice: neutral, technical, premium, with good figures. Keep it as the only UI face.
- **Light (`#F2F1EE` paper, white cards, ink) and Dark (`#0B0B0D`, charcoal, white)** are well judged; they only need contrast fixes for secondary text and controls.
- **Monochrome primary action** (black pill on light, white pill on dark) is the most premium thing in the app. It is how Apple, Vercel and Linear signal importance without colour.
- **The floating pill tab bar** with a labelled active tab reads well in the renders. **[Render]**
- **Bottom sheets for every pop-up** with drag, handle and landscape side panel — the right pattern for a phone.
- **Section cards** (rc16) on settings pages: a good start to grouping.
- **Plain, honest copy** ("Files are locked before they leave", "PRISM isn't made by or affiliated with Telegram"). Keep the voice; shorten it (§5 of the type audit).
- **Interaction craft**: press scale, haptics with a global off switch, reduced motion, tabular progress that never runs ahead of reality, undo on remove.

### 2.5 What makes PRISM feel unfinished

Each item is detailed in §4 and §8:

1. Too many identities (themes × styles), so nothing is *the* PRISM look.
2. Decoration (texture, silk, frost, blooms) competes with content. **[Render]**
3. Hidden primary navigation and scattered settings.
4. Weak type hierarchy in the middle sizes; small labels on important things.
5. Button importance not matching task importance; inconsistent widths and placements.
6. Mixed icon families and overloaded icons.
7. Lists drawn as stacks of separate cards (heavy, slow to scan). **[Render]**
8. Invisible control states (off switches, tracks, focus).
9. Errors that vanish.

### 2.6 How this audit was done (and its limits)

| Method | What it covered |
|---|---|
| Source reading | Every screen file, the whole `design/` kit, shell, activities; `docs/SKELETON.md` used as the map. |
| Rendered screenshots | The project's own Robolectric screenshot tests were run (`./gradlew -I tools/cloud/mirror.gradle :app:testDebugUnitTest`), which draw the **real Compose screens** into PNGs (`app/build/screenshots/`): every tab in Light at 411×891 dp, API 30 variants, player states, explorers, sheets, notices, themes (rc18/rc19/rc21/rc22 pictures), the You sheet, tour and sides menu. |
| Browser hub | Served `app/src/main/assets/hub/` locally and captured it with Chromium (Playwright) at 390×844 and 1280×800, dark and light. |
| Measurements | A script computed WCAG contrast for every role pair in all 16 palettes and for every proposed colour in this plan (§5.2, §5.5). Counts of raw values come from `grep` over the source. |
| Icon set | The 108 default vector icons were converted to SVG and rendered as a contact sheet. |
| Skills | `ui-ux-pro-max` (design-system, style, colour, typography and UX searches; `references/pro-rules.md` pre-delivery checklist) and the owner's `personal-app-standards`. |

**Limitations (be aware):**

- **No real phone or emulator.** Robolectric renders glass in its *Static* tier: real-time blur, the frosted notice card's live blur, PixelCopy-based ambient mode and the cross-window sheet blur were **not** seen as a phone shows them. Findings about them are **[Code]** or **[Assumption]**.
- **No live motion.** Animations were judged from code (durations, springs) and a few mid-animation frames the tests capture, not from video.
- **No TalkBack session, no physical font-scale test.** Accessibility findings come from semantics in code and from layout reasoning; §11 lists what must still be tested on a device.
- **Not every theme on every screen.** The tests render each theme on a sample page, the gallery and pop-ups; screens in a given theme are inferred from those and from the token values.
- **Cloud/Telegram flows past sign-in** use test fixtures; real-account states (large libraries, slow networks) were reasoned from code.
- Mobbin requires an account and was not browsed. Reference-app observations (Opal, RedotPay, Coinbase, Revolut, Linear, Files by Google) are from established, publicly documented patterns; **no layout is copied**.

---

## 3. Overall design direction

### 3.1 Diagnosis in one sentence

> PRISM has the components of a premium app but the *decision-making* of a mood board: every screen, theme and option adds a new idea instead of repeating a few strong ones.

The owner's standard already states the cure: *"Cohesion from a few decisions repeated everywhere … one accent, one icon family, one radius scale, one type pair and one motion set"* (`personal-app-standards` §1.10).

### 3.2 The direction: "Quiet Prism"

A calm, precise, monochrome instrument in which light (colour) appears only where something *happens*.

| Principle | What it means in PRISM | How it shows |
|---|---|---|
| **1. One structure** | Every theme shares the same type, icons, radii, spacing, motion and tab bar. Themes change colour tokens only. | A screenshot in any theme is recognisably PRISM. |
| **2. Ink is the action** | The primary button is the ink pill (black on light, white on dark). Accent colour is for *selection, focus, links and live progress*. | Fewer colours on screen; the one coloured thing is the thing that matters now. |
| **3. Content over chrome** | Surfaces are flat tonal steps (page → card → well). Glass is kept for things that *float*: tab bar, sheets, mini player, notices. No texture or moving backdrop by default. | Lists, thumbnails and file names carry the screen. |
| **4. Hierarchy by type, not boxes** | A complete type scale; fewer cards; grouped lists with inset dividers instead of a card per row. | Faster scanning; less "stack of rounded boxes". |
| **5. The spectrum is a signature** | The prism's spectral gradient appears in three places only: the logo, active progress (a 2 dp spectral sheen on the progress fill), and success (the drawn check). | Distinctive without decoration. |
| **6. Motion explains** | One motion set. Press, slide, sheet, tab and success; no idle loops, no blooms. | Feels fast and solid. |
| **7. Every setting has one home** | One Settings area; each side's settings are a section in it. | Nothing to hunt for. |

**Why this fits PRISM specifically:** it returns to the brand's own origin story (`docs/DESIGN.md`: "a glass prism on a dark desk… colour appears only as refracted light"), suits Geist (designed for precise, monochrome interfaces), and matches the product type: a utility whose content (media, files, devices) should be the colour on screen. **[Judgment]**

### 3.3 Keep / refine / remove / redesign

| Keep | Refine | Remove (or make opt-in) | Redesign |
|---|---|---|---|
| Geist; Light and Dark base colours; ink primary; pill tab bar; bottom sheets; section cards; press + haptics; reduced motion; copy voice; logo | Type scale; spacing/radius tokens; button sizes; toggle/segmented/field states; empty states; toasts; dialogs' action layout; explorer rows; player chrome | Per-theme fonts, icon styles, motion characters, tab bar kinds (D1, D6–D8); Meniscus bar; texture and silk backdrop by default (D5); marker-pen link button; looping empty-state float; PrismFx bloom on toggles; theme switch in the top bar | Navigation between sides (D3); settings architecture; Download screen; Hub home; Queue/Library relationship; file lists; theme gallery |

### 3.4 What to learn from the reference apps (not copy)

| App | Pattern worth learning | Where it applies in PRISM |
|---|---|---|
| **Coinbase** | One brand colour reserved for the primary action; a strict type ramp (big number → label → supporting); full-width bottom CTAs in flows; settings as uniform rows. | Download flow CTA; Cloud sign-in; Settings rows. |
| **Opal** | Near-black canvas with one soft glow behind the *single* hero element; huge confident numbers; very few elements per screen. | Cloud home hero (one glow, one number); Hub "running" state. |
| **RedotPay** | Card-first home with the key object (the card) as hero, quick actions as a row of 3–4 round icon buttons with labels underneath. | Cloud home quick actions; Hub home actions. |
| **Revolut** | Grouped lists in one rounded container with inset dividers; status chips; bottom sheets with a full-width primary. | Explorer lists, Queue, Settings. |
| **Linear / Vercel (Geist)** | Monochrome UI, colour only for status; 1 px hairlines; tabular numbers. | Whole system. |
| **Files by Google / iOS Files** | Dense, scannable file rows (56–64 dp), sort as a single control, selection mode with a contextual top bar. | Files and Cloud explorers. |
| **YouTube / iOS player** | Few controls over video, generous center transport, secondary actions in one sheet. | Player chrome. |

---

## 4. Major design problems

Ranked by impact. Each lists evidence, consequence and the fix (detailed later).

### P-1. Identity fragmentation (themes × styles) — P0
- **Evidence [Code]:** `Looks.kt` gives 14 themes their own display + text faces (26 families: Archivo Black, Instrument Serif, Fraunces, Rubik Black, Bodoni Moda, Barlow Condensed, Cinzel, Cormorant italic, Quicksand, Syne, Zilla Slab, Young Serif, Overpass…), large titles from 32 to 48 sp, capitals in 6 themes, 3 surface kinds, 5 motion kinds, 6 icon kinds, 2 tab bars. `Style.kt` lets the user override motion, icons and tab bar again.
- **Consequence:** no recognisable product; every layout must survive 48 sp condensed capitals as well as 34 sp Geist; testing surface is enormous; bugs appear "only in theme X".
- **Fix:** §5.9 theme strategy, D1/D6–D8, Phase 2.

### P-2. Poster palettes used as app pages — P0
- **Evidence [Measured]:** Murano accent on page 1.25:1; Matcha 2.71:1; helper text below 4.5:1 on the page in Light (3.86), Matcha, Zest, Pitlane, Gallery. Butter-yellow (`#FDE152`), lemon (`#FCDA25`), rose-marble (`#DCA997`) and dove-grey (`#C6C6D2`) as full-page colours.
- **Consequence:** fatigue in a dense utility, poor legibility of the secondary text that carries most explanations, accents that don't read as buttons.
- **Fix:** §5.3 verdicts, §5.5 palettes.

### P-3. Decoration as identity — P0
- **Evidence [Render]:** the Linen texture tile shows as grey blotches behind every Light screen (Download, Queue, Hub, Cloud, Settings renders). **[Code]** `Textures.kt` (every theme), `Silk.kt` (moving glows), `ScrollEdge.kt` (four blurred copies), `PrismFx.kt` (bloom on toggles, sweep on start), `Controls.kt:283` marker-pen links, `Controls.kt:182` looping `floating()` icon on every empty state (38 uses).
- **Consequence:** the page looks dirty rather than crafted; GPU cost; motion that says nothing.
- **Fix:** §5.8 effects budget, D5, Phase 8.

### P-4. Hidden side navigation and scattered settings — P0
- **Evidence [Code]:** `AppChrome.kt` `SideButton`: a tap shows "Hold to switch"; only a long-press opens the sides menu. Four `Settings` destinations (`Destination.kt`), the You sheet, and `ThemeSwitch` in the top bar. Player memory lives in *Files › Settings* (`FilesScreen.kt:1406`).
- **Consequence:** three of four features are discoverable only through a gesture taught once by a hint; settings are hard to find; 4 of 17 tab slots are spent on settings.
- **Fix:** §7, D3/D4, Phase 5.

### P-5. Incomplete tokens → improvised screens — P0
- **Evidence [Measured]:** 429 raw `dp` literals in screen files (top: `PlayerUi.kt` 53, `AppChrome.kt` 29, `StylePicker.kt` 26, `Explorer.kt` 24); raw radii 8, 10, 12, 13, 14, 16, 18, 20, 22, 24, 28, 30; icon sizes 10, 12, 13, 14, 16, 17, 18, 19, 20, 22, 24, 26, 34, 36, 38, 42; `PrismSpace.xs + 2.dp`-style offsets throughout the kit (`Controls.kt:268, 270, 432, 616`).
- **Fix:** §6, Phase 1.

### P-6. Weak typographic hierarchy — P1
- **Evidence [Code]:** `Type.kt`: largeTitle 34, title 22, headline 16, body 15, callout 13, label 13, caption 11. Buttons use `label` (13 sp) (`Controls.kt:279`); field and select labels use `caption` 11 sp (`Controls.kt:438, 660`); queue status lines use caption (`QueueScreen.kt:198`).
- **Consequence:** primary actions look minor; labels are hard to read; nothing sits between section heading (16) and sheet title (22).
- **Fix:** §6.1.

### P-7. Button hierarchy and placement — P1
- **Evidence [Render][Code]:** Hub card: *Start* (black), *Scan QR code* (black) and *Connect* (full-width) in one card. Download: two filled primaries (*Analyze*, *Queue download*) and a full-width *Queue N items* on the same screen with content-sized single-item CTA. Settings expressed as stacked full-width buttons (`CloudSettingsPage.kt:191–209`). *Cancel* and *Sign out* both with `ic_close` (`CloudSettingsPage.kt:219–220`); *Keep* and *Keep going* with `ic_check` (`HubScreen.kt:343`, `BroadcastActivity.kt:323`).
- **Fix:** §6.7.1, §9.2.

### P-8. Mixed icon families and overloaded icons — P1
- **Evidence [Render]:** contact sheet: outline (apps, archive, backup, home, search, image) next to solid (cloud, download, folder, settings, lock, shield, trash, music, video). Media tab bar: solid download + outline queue + outline library + solid gear. **[Code]** `ic_link` is used for Analyze, Share (Queue, Library), Remote, Remote access, Browser setup, Open, Open in…, Open in another app, From another app, Connect first.
- **Fix:** §6.5, D6, Phase 4.

### P-9. Lists as stacks of cards — P1
- **Evidence [Render]:** Cloud/Files explorer: each row is its own 24 dp-radius card with a 16 dp gap; six items fill the screen. Queue: each job a full 28 dp card. **[Code]** `Explorer.kt:117` `ExplorerRow`, `QueueScreen.kt:185`.
- **Fix:** §6.7.9 grouped list, §8.

### P-10. Invisible states — P1
- **Evidence [Measured]:** `well` on `surface` is 1.12–1.23:1 in all 16 themes; that colour is the off-track of `GlassToggle`, the track of `GlassSlider`/`GlassProgress` and the background of `GlassSegmented`. `GlassField` has no focus treatment (border stays `Line`). `GlassSelect` uses `glass()` on a card, which in Light renders white-on-white: the dropdowns in Media › Settings look like plain text. **[Render]**
- **Fix:** §6.7, §11.

### P-11. Feedback that vanishes — P1
- **Evidence [Code]:** 151 `toast.show(` calls, 36 with `error = true`; all toasts leave after 3.8 s (6 s with an action) (`design/Toast.kt:188`).
- **Fix:** §10.3 feedback rules.

### P-12. Touch targets under 48 dp — P1
- **Evidence [Code]:** `GlassSegmented` 44 dp (`Controls.kt:534`), `GlassChoiceChip` 36 dp (`Controls.kt:620`), top-bar theme switch 44 dp and its keys 40 dp (`AppChrome.kt:472, 499`), You button 44 dp (`AppChrome.kt:509`), Hub pill 36 dp (`AppChrome.kt:565`), player speed button 44 dp (`PlayerUi.kt:1296`).
- **Fix:** §11.

---

## 5. Theme and colour system audit

### 5.1 How theming works today

`PrismTheme(look = …)` (`design/Theme.kt`) provides one `PrismLook` (`design/Looks.kt`). A look is not a colour scheme; it is a **whole design language**:

```
PrismLook
 ├─ palette: PrismPalette (24 roles: background, surface, well, line, ink, secondary, muted, faint,
 │           accent, onAccent, hero, heroRaised, onHero, success, fault, caution, blue, violet,
 │           green, orange, rose, critical, title)
 ├─ type: ThemeType (display face, text face, weight, CAPS?, large size 32–48 sp, tracking)
 ├─ surface: Classic | Flat | Glass
 ├─ motion: Classic | Playful | Calm | Crisp | Electric
 ├─ icons: Prism | Light | Regular | Bold | Fill | Duotone
 ├─ bar: Glass | Meniscus
 └─ silk: moving glows of accent/title/surface (themed looks only)
+ Textures.kt: the Linen tile at per-theme strength over the page, cards, strips and pop-ups
+ Style.kt: the user can override motion, icons and bar independently of the theme
```

The user picks a **day theme** and a **night theme** (8 each) and switches Day / Night / Auto in the top bar. Changing theme can also prompt to change the **app icon** (`AppIcons.kt`).

**Problems with the architecture itself [Code] [Judgment]:**

| # | Problem | Consequence |
|---|---|---|
| A1 | Theme = colours + fonts + shapes + motion + icons + bar. | No stable brand; 960 combinations to design and test. |
| A2 | Roles mix *meaning* and *hue*: `blue`, `violet`, `green`, `orange`, `rose` are hues; in 14 themes they are set to the accent or ink (e.g. Obsidian `blue = violet? no: blue = accent, violet = ink, rose = accent`). | A screen that uses `violet` for "Safe" or `blue` for "info" shows ink or gold depending on the theme: the meaning is lost. |
| A3 | Legacy aliases: `PrismColors.White` = ink, `Black` = page, `Silver` = secondary text, `Cyan` = `blue` (used for "selected" ticks and the text cursor). | Code reads wrong ("White" text that is black); easy to misuse; `Cyan` is sometimes the accent, sometimes ink. |
| A4 | Missing roles: disabled content, focus ring, control border/off-track, scrim, inverse surface, on-success/on-error, link. | Screens invent them (`Color.White.copy(alpha = 0.92f)`, `p.ink.copy(alpha = 0.065f)` …). |
| A5 | `hero`, `heroRaised`, `onHero` mean "the dark hero card" in Light but are gold (Obsidian), cream (Indigo, Cognac) or plum (Velvet) elsewhere. | An inverted cream card on a dark theme (Indigo, Cognac) breaks the surface hierarchy. |
| A6 | Contrast is tested per pair in `Beta67Test`/`Rc19Test`, but `muted` on the **page** and control tracks against cards are not. | Failures in §5.2 pass the test suite. |

### 5.2 Contrast of every theme (measured)

WCAG 2.x ratios computed from `Tokens.kt` and `Looks.kt`. Needs: body text 4.5:1, large text and UI parts 3:1. `!` = fails its need.

| Theme | ink/card | secondary/card | **muted/card** | **muted/page** | title/page | label on accent | **accent/page** | **off-track (well)/card** | divider (line)/card |
|---|---|---|---|---|---|---|---|---|---|
| Light | 19.3 | 7.6 | **4.36 !** | **3.86 !** | 17.1 | 19.3 | 17.1 | **1.19 !** | 1.26 |
| Dark | 16.3 | 10.9 | 6.40 | 7.04 | 17.9 | 17.6 | 17.9 | **1.16 !** | 1.25 |
| Crema | 14.2 | 8.7 | 5.68 | 5.10 | 12.8 | 6.5 | 4.95 | **1.17 !** | 1.29 |
| Linen | 15.1 | 8.8 | 5.61 | 5.16 | 13.9 | 6.2 | 5.41 | **1.16 !** | 1.29 |
| Matcha | 11.4 | 7.0 | 4.73 | **4.23 !** | 10.2 | 5.8 | **2.71 !** | **1.15 !** | 1.26 |
| Zest | 13.6 | 7.1 | 4.74 | **3.71 !** | 10.7 | 4.6 | 3.29 | **1.15 !** | 1.35 |
| Murano | 10.3 | 8.7 | 7.27 | 4.64 | 6.5 | 6.6 | **1.25 !** | **1.23 !** | 1.48 |
| Pitlane | 14.5 | 7.1 | 4.63 | **3.53 !** | 3.8 | 6.4 | 3.76 | **1.15 !** | 1.44 |
| Gallery | 11.5 | 7.1 | 4.74 | **3.95 !** | 9.5 | 6.2 | 4.16 | **1.13 !** | 1.39 |
| Obsidian | 14.2 | 9.5 | 6.50 | 7.37 | 10.7 | 9.9 | 10.7 | **1.12 !** | 1.29 |
| Velvet | 13.6 | 9.1 | 6.30 | 7.18 | 12.0 | 11.3 | 12.0 | **1.13 !** | 1.32 |
| Tide | 13.1 | 8.9 | 6.20 | 7.41 | 11.9 | 11.2 | 11.9 | **1.15 !** | 1.35 |
| Aurora | 15.0 | 9.9 | 6.78 | 7.63 | 16.9 | 12.6 | 14.5 | **1.13 !** | 1.30 |
| Indigo | 12.9 | 8.8 | 6.13 | 7.29 | 15.3 | 9.8 | 9.7 | **1.13 !** | 1.33 |
| Cognac | 13.2 | 8.9 | 6.22 | 7.10 | 15.1 | 4.7 | 3.93 | **1.13 !** | 1.31 |
| Slate | 12.8 | 8.7 | 6.13 | 7.36 | 15.3 | 12.9 | 12.3 | **1.15 !** | 1.35 |

**Reading the table:**
- `muted` is the colour of every `Note(…)` (the grey explanation under titles and inside cards) and of page summaries. In the **default Light theme** it fails on both the page and the card. Everything the app explains is in that colour. **[Measured]**
- The `well` colour is the off-state of switches, the empty part of sliders and progress bars, and the background of segmented controls. At ~1.2:1 those states are close to invisible, especially in sunlight. WCAG 1.4.11 asks 3:1 for the parts needed to identify a control's state. **[Measured]**
- `faint` (2.5–4.9:1) is used for placeholders, disabled text **and** for *unselected* playlist entries (`DownloadScreen.kt:276`), where it wrongly signals "disabled".
- Night themes are in better shape than day themes; their problem is identity (fonts), not colour.

### 5.3 Theme-by-theme verdict

Visual evidence: `theme-<key>-download.png` and `theme-<key>-hub.png` renders of all 14 themed looks plus Light/Dark. **[Render]**

| Theme | Colours in context | Type in context | Verdict |
|---|---|---|---|
| **Light** | Warm paper + white cards + ink pill: calm and premium. Muted text too light; texture makes the paper blotchy. | Geist, good. | **Keep as default.** Darken `muted`, add control-border role, texture off. |
| **Dark** | Near-black + charcoal: correct. Off-states invisible. | Geist. | **Keep as default.** Add control-border role. |
| Crema | Full butter-yellow page; cards a paler yellow (1.12:1 apart): no surface hierarchy; cobalt accent is strong. | Archivo Black in CAPS. | **Retire** (or keep only as a colour-only edition with a cream page and yellow as accent). Saturated page is tiring in a list-heavy app. |
| Linen | Warm cream + charcoal + one electric blue. Very close to Light. | Instrument Serif thin titles: elegant but light weight at 40 sp reads frail. | **Keep as colour-only edition** (Geist). |
| Matcha | Cream + forest + hot pink. Pink accent fails on page (2.71:1). | Fraunces bold. | **Revise** accent to `#D6177E` (4.10:1 on page) with `onAccent` changed from `#111111` to white (4.90:1), and muted to `#536457` (5.28:1 page, 5.90:1 card). Keep as edition. |
| Zest | Lemon page `#FCDA25`, lavender accent; muted fails on page. | Rubik Black 44 sp CAPS: loud. | **Retire.** |
| Murano | Rose-marble page; jade accent nearly invisible on it (1.25:1); oxblood text. | Bodoni Moda. | **Retire.** The accent cannot be fixed without changing the palette's idea. |
| Pitlane | Mid-grey page lowers contrast for everything; violet titles 3.8:1. | Barlow Condensed 48 sp CAPS. | **Retire** (or revise page to `#E9E9EF`, which makes it Light with a violet accent: better served by the accent picker). |
| Gallery | Raw linen + bottle green + crimson: tasteful. Muted fails on page. | Instrument Serif CAPS. | **Revise** muted to `#3F5B49` (5.01:1 page, 6.02:1 card). Keep as edition. |
| Obsidian | Black + warm white + gold: premium, high contrast. Gold hero card is loud. | Cinzel CAPS: "luxury hotel" feel, tiring in lists. | **Keep as colour-only edition.** Hero → normal surface with gold accent. |
| Velvet | Aubergine + blush + champagne. Fine contrast. | Cormorant semibold *italic* titles: least legible face. | **Retire** or keep as colour-only (D2). |
| Tide | Deep teal + cyan: fresh, good contrast. | Quicksand. | **Keep as colour-only edition.** |
| Aurora | Navy + mint: good; close to Tide in feel. | Syne. | **Merge with Tide** (keep one). |
| Indigo | Indigo + saffron. Hero is a cream card on a dark page (inverted). | Zilla Slab. | **Retire** or revise hero (D2). |
| Cognac | Leather + cherry. Cherry accent 3.44:1 on cards; hero cream (inverted). | Young Serif. | **Retire** or revise (D2). |
| Slate | Slate + chalk + signal yellow: utilitarian, clear. | Overpass CAPS. | **Keep as colour-only edition.** |

**Recommended set** (subject to D2): Day — **Light** (default), **Linen**, **Gallery**, **Matcha**. Night — **Dark** (default), **Obsidian**, **Tide**, **Slate**. Four and four keeps the owner's rule that day and night have equal choices (N-287). Retired keys map to Light/Dark through the existing `PrismLooks.retired` mechanism, so no phone breaks.

### 5.4 Proposed token architecture

Three layers, as in mature systems (Coinbase CDS, Material 3, Radix):

```
Primitive  (raw values; never used by screens)     e.g. paper50 #F2F1EE, ink900 #0E0E10, cobalt600 #3A4BE0
   ↓ mapped per theme
Semantic   (meaning; what screens use)             e.g. bg.page, bg.card, text.secondary, action.primary, border.control
   ↓ mapped per component (inside design/ only)
Component  (optional, for complex parts)           e.g. toggle.track.off = border.control, toggle.track.on = action.primary
```

**Semantic colour roles (replace `PrismPalette`'s fields):**

| Group | Role | Use | Replaces |
|---|---|---|---|
| Background | `bgPage` | Page | `background` |
| | `bgCard` | Cards, grouped lists, fields | `surface` |
| | `bgCardMuted` | Card on card, inline wells, selected row | `well` |
| | `bgElevated` | Sheets, menus, mini player (solid fallback of glass) | sheet film logic |
| | `bgInverse` | The one inverse element per screen (e.g. snackbar) | `hero` |
| | `scrim` | Behind sheets | `SHEET_SHADE*` |
| Text | `textPrimary` | Titles, body | `ink` / `White` |
| | `textSecondary` | Supporting lines, values | `secondary` / `Silver` |
| | `textTertiary` | Captions, metadata, placeholders (≥ 4.5:1) | `muted` / `Muted` |
| | `textDisabled` | Disabled labels only (no meaning) | `faint` / `Faint` |
| | `textOnAction` | Text on the primary action | `onAccent` |
| | `textLink` | Links, text buttons | marker colour |
| Action | `actionPrimary` | Primary button fill, on-toggle, selected segment (ink) | `accent` |
| | `actionSecondary` | Tonal button fill (ink at 6–10 %) | inline alphas |
| | `actionDestructive` | Destructive text/fill | `fault` |
| Accent | `accent` | Selection tick, focus ring, active tab tint, link, live progress | `blue` / `Cyan` |
| | `accentSubtle` | Selected row background, chip selected bg (accent 12 %) | — |
| Border | `borderSubtle` | Dividers, card hairline (dark) | `line` |
| | `borderControl` | Off toggle border, slider track, field border, unchecked checkbox (≥ 3:1) | **new** |
| | `borderFocus` | Focus ring (= accent) | **new** |
| Status | `success`, `warning`, `error`, `info` + `onX` + `xSubtle` | Status only, never decoration | `success`, `caution`, `fault` |
| Brand | `spectrum` (gradient stops) | Logo, progress sheen, success check | PrismFx colours |

Hue roles `blue`, `violet`, `green`, `orange`, `rose` are retired; where a category colour is truly needed (album or file-type icons), use a separate **categorical** set of 6 fixed hues that do not change per theme.

### 5.5 Proposed palettes (exact values, verified)

All pairs below were computed: text ≥ 4.5:1, controls ≥ 3:1. **[Measured]**

**PRISM Light v2**

| Role | HEX | Contrast (on) | Note |
|---|---|---|---|
| bgPage | `#F2F1EE` | — | unchanged |
| bgCard | `#FFFFFF` | 1.13 vs page | unchanged; cards separate by tone + soft shadow |
| bgCardMuted | `#EAE9E4` | — | was `#ECEBE7` |
| bgElevated | `#FFFFFF` | — | sheets: solid white with 92 % opacity glass |
| textPrimary | `#0E0E10` | 19.3 card / 17.1 page | unchanged |
| textSecondary | `#4F4E4A` | 8.3 card | was `#55544F` |
| textTertiary | `#6A6964` | **5.50 card / 4.87 page** | was `#7A7974` (fails) |
| textDisabled | `#A3A29C` | 2.56 | disabled only |
| actionPrimary / textOnAction | `#0E0E10` / `#FFFFFF` | 19.3 | ink pill, unchanged |
| accent (when Cobalt is picked; the default is Mono, §5.6, *Corrected*) | `#3A4BE0` | 6.44 card / 5.70 page | links, focus, selection |
| textLink | `#3242C8` | 7.64 card / 6.76 page | |
| borderSubtle | `#E2E1DB` | 1.31 | dividers |
| borderControl | `#8A8983` | **3.51 card / 3.11 page** | new |
| success / warning / error | `#0B7A2E` / `#8F5800` / `#C8102E` | 5.47 / 5.89 / 5.88 on card | text-safe status |

**PRISM Dark v2**

| Role | HEX | Contrast (on) | Note |
|---|---|---|---|
| bgPage | `#0B0B0D` | — | unchanged |
| bgCard | `#161619` | 1.09 vs page | was `#17171A`; add 1 px `borderSubtle` |
| bgCardMuted | `#26262B` | — | was `#242428` |
| bgElevated | `#1D1D21` | — | sheets, menus |
| textPrimary | `#F4F4F7` | 16.5 card | unchanged |
| textSecondary | `#C6C6CD` | 10.6 | |
| textTertiary | `#9C9CA5` | 6.63 card / 7.22 page | |
| textDisabled | `#5C5C64` | 2.73 | |
| actionPrimary / textOnAction | `#F4F4F7` / `#0E0E10` | 17.6 | white pill, unchanged |
| accent (when Cobalt is picked; the default is Mono, *Corrected*) | `#8C9BFF` | 7.09 card | label on it must be ink `#0E0E10` (7.57) |
| textLink | `#9AA7FF` | 8.04 | |
| borderSubtle | `#2C2C32` | 1.30 | |
| borderControl | `#6E6E77` | **3.58 card / 3.90 page** | new |
| success / warning / error | `#4ED17A` / `#F2B23D` / `#FF6B64` | 9.2 / 9.6 / 6.5 | |

### 5.6 Accent choices (replaces most themes' reason to exist)

An **Accent** picker in Appearance: the accent tints selection, focus, links, the active tab, progress and (optionally, D2) the primary button. All verified:

| Accent | Light HEX | on white / on page | Dark HEX | on card / label on it |
|---|---|---|---|---|
| **Mono** (default) | `#0E0E10` | 19.3 / 17.1 | `#F4F4F7` | 16.5 / ink 17.6 |
| **Cobalt** | `#3A4BE0` | 6.44 / 5.70 | `#8C9BFF` | 7.09 / ink 7.57 |
| **Jade** | `#0F7A55` | 5.34 / 4.72 | `#4FD1A1` | 9.43 / ink 10.1 |
| **Amber** | `#A15C00` | 5.19 / 4.59 | `#F5B544` | 9.95 / ink 10.6 |
| **Rose** | `#C2185B` | 5.87 / 5.20 | `#FF7AA8` | 7.40 / ink 7.90 |
| **Violet** | `#6A3FD8` | 6.33 / 5.61 | `#B49BFF` | 7.80 / ink 8.33 |

Rule: in Dark, text and icons on an accent fill are **ink** (`#0E0E10`), never white.

### 5.7 Semantic (status) colours

- Status colours are **only** for state: success, warning, error, info. Not for decoration (e.g. the amber lock on "Shared with friends" in the explorer **[Render]** should be `textTertiary`, because amber means "warning").
- A status message = **icon + text**. The text is `textPrimary`/`textSecondary`; only the icon (and an optional 4 dp left bar or subtle tint background) carries the colour. Today whole paragraphs are coloured green/amber/red (`beta67-status-*.png`) **[Render]**, which lowers readability and shouts.
- Keep `critical` (`#E5484D`) for the filled red dot/badge only.

### 5.8 Effects budget (texture, glass, glow)

| Effect | Today | Proposal | Why |
|---|---|---|---|
| Paper texture (`Textures.kt`) | Every theme, page + strips + pop-ups | **Off by default**; optional "Paper texture" switch in Appearance (D5) | In renders it reads as grey blotches/noise, not paper; it lowers text contrast and costs memory. |
| Silk backdrop (`Silk.kt`) | Moving glows on all themed looks | **Remove**; at most one static glow behind a hero number (Cloud home) | Decorative motion with no meaning (owner standard §5). |
| Frosted see-through cards (`FrostedField`) | Glass themes | Remove with the Glass surface kind | Cards should be solid tonal steps. |
| Glass chrome | Tab bar, mini player, top-bar pills, sheets, notices | **Keep** for floating elements only, with an opaque fallback when "Reduce transparency" or battery saver is on | Floating things are where translucency explains depth. |
| Scroll-edge blur (`ScrollEdge.kt`) | Four blurred copies under the top bar | Replace with a solid page-colour top strip that fades in a 1 px `borderSubtle` once scrolled | Cheaper; equally clear. |
| PrismFx bloom/sweep | Toggle on, feature start, success | Keep only **success** (drawn check + short spectral sheen) | One meaningful flourish. |

### 5.9 Theme strategy options **[Decision D1/D2]**

| Option | What | Pros | Cons |
|---|---|---|---|
| **A. Colour-only themes (recommended)** | Keep the day/night picker, 4 + 4 curated themes (§5.3), each = semantic colour tokens only. Geist, Phosphor Regular, one motion, one bar for all. Plus an Accent picker for Light/Dark. | Strong identity; themes still personal; test surface ÷ 60. | Owner loses per-theme fonts and moods. |
| B. Light/Dark + Accent only | Delete all named themes; accent picker only. | Simplest, most "Coinbase". | Bigger change from what users have. |
| C. Keep themes, fix contrast only | Retain fonts and kinds; fix §5.2 values. | Least work. | Does not solve P-1; app still lacks an identity. |

---

## 6. Proposed design system

Everything in this section is a **recommendation [Judgment]** with exact values. Existing values are given for comparison.

### 6.1 Typography

**Family:** Geist (Regular 400, Medium 500 — add the file —, SemiBold 600, Bold 700) for all UI. PRISM Vector for the wordmark only. Enable tabular figures (`fontFeatureSettings = "tnum"`) on every number that changes or aligns (percent, sizes, speeds, times, counts, codes).

| Token | Size / line | Weight | Tracking | Use | Current equivalent |
|---|---|---|---|---|---|
| `display` | 34 / 40 | Bold | −0.8 | Hero numbers (Cloud total, storage), rare | largeTitle 34 |
| `titleLarge` | 28 / 34 | Bold | −0.6 | Page titles | largeTitle 34 (−1.4) |
| `titleMedium` | 20 / 26 | SemiBold | −0.3 | Sheet and dialog titles, empty-state titles | title 22 |
| `titleSmall` | 17 / 22 | SemiBold | −0.2 | Card/section titles, list group titles | headline 16 |
| `bodyLarge` | 16 / 24 | Regular | 0 | Primary text in rows, paragraphs in onboarding | — |
| `body` | 15 / 22 | Regular | 0 | Default text, row titles | body 15/21 |
| `bodyStrong` | 15 / 22 | SemiBold | 0 | Row titles that need weight | headline (misused) |
| `supporting` | 13 / 18 | Regular | 0 | Secondary lines, notes, helper text | callout 13 |
| `labelLarge` | 15 / 20 | SemiBold | 0 | **Buttons M/L** | label 13 (too small) |
| `label` | 13 / 16 | SemiBold | 0.1 | Chips, segmented, small buttons, tab labels | label 13 |
| `caption` | 12 / 16 | Medium | 0.2 | Metadata, badges, timestamps (min 12) | caption 11 |
| `overline` | 11 / 14 | SemiBold | 0.8, CAPS | Group labels in lists only ("TODAY", "SAFE") | ad hoc |
| `mono` | 13 / 18 | Geist Mono or tnum | 0 | Addresses, codes, fingerprints | ad hoc |

Rules:
1. One page title per screen; nested pages use the same `titleLarge` with a back button (no 34 sp + 48 dp circle combo).
2. Never colour long text with status colours (§5.7).
3. Sentence case everywhere; no forced capitals (removes `ThemeType.caps`).
4. Max 2 lines for row titles with middle-ellipsis for file names (`PRISM-2.0.0…optimized.apk`), see `beta55-incoming.png` where names break mid-word. **[Render]**
5. Supporting copy under a page title: ≤ 1 line on a 360 dp phone, or remove it (most page summaries restate the title; §8).

### 6.2 Spacing and layout

**Scale (dp):** `0, 2, 4, 8, 12, 16, 20, 24, 32, 40, 48, 64`. Rename `xxl` 28 → 24 and add `xxxl` 32, `huge` 48. Ban `+ 2.dp` offsets: where 10 dp was used, choose 8 or 12.

| Layout token | Value | Current |
|---|---|---|
| Screen side margin (phone < 600 dp) | 20 | 16 |
| Screen side margin (≥ 600 dp / landscape) | 32, content max-width 640 centred | 16, unbounded |
| Space under top bar before title | 8 | varies |
| Title → first content | 16 | 16 |
| Between sections (cards/groups) | 24 | 16 |
| Inside a group, between rows | 0 (rows divided) | 16 (gaps between row cards) |
| Card padding | 16 | 16 |
| Card padding (hero) | 20 | 16–20 |
| Sheet padding | 20 sides, 8 top (handle), 24 bottom + nav inset | 20/varied |
| Button gap in a row | 12 | 8 |
| Icon ↔ label in buttons | 8 | 8 (6 in chips) |
| List row: leading → text | 16 | 12 |
| Bottom content clearance | tab bar + 24 | tab bar + 16 |

### 6.3 Corner radius

| Token | Value | Use | Current |
|---|---|---|---|
| `r.xs` | 6 | Tiny tags, progress ends (pill anyway) | 8/10 raw |
| `r.s` | 10 | Small thumbnails (≤ 48 dp), icon wells | 12/13/14 raw |
| `r.m` | 14 | Text fields (non-search), menu rows' press shape, media ≥ 64 dp | 16/18/20 raw, `media` 16 |
| `r.l` | 20 | Cards, grouped lists, tiles | `tile` 24, `card` 28 |
| `r.xl` | 28 | Sheets and dialogs | `SHEET_RADIUS` 28; `PrismRadius.sheet` 32 on the share-sheet cards (*Corrected*) |
| `r.full` | 999 | Buttons, chips, segmented, toggles, search field, tab bar | `chip`/`control` 999 |

**Concentric rule:** an element inside a card uses `card radius − inset` (20 − 16 = 4 → use `r.xs`), or is square-cornered and clipped by the card. This removes the "rounded inside rounded" mismatch seen in section cards. Update `docs/DESIGN.md` to these values in the same commit.

### 6.4 Elevation

| Level | Use | Light | Dark |
|---|---|---|---|
| 0 Flat | Page, cards in lists | none; tone only | none; 1 px `borderSubtle` |
| 1 Raised | Cards on texture-free page (optional), mini player | y 1, blur 3, `#000` 6 % + y 4, blur 12, 4 % | none; `bgElevated` + hairline |
| 2 Floating | Tab bar, FAB, top-bar pills | y 6, blur 20, 10 % | y 6, blur 20, `#000` 50 % |
| 3 Overlay | Sheets, menus, notices | y 12, blur 32, 14 % + scrim | y 12, blur 32, 60 % + scrim |

Put these in one `PrismElevation` object; replace `shadow(14.dp)`, `shadow(2.dp)`, `shadowElevation = 6f`.

### 6.5 Iconography

**Evidence:** the default PRISM set (108 icons, `res/drawable/ic_*.xml`) contains 71 stroked icons (9 different stroke widths, 1.25–2.1) and 37 solid glyphs; the result mixes outline and filled in the same bar and row. **[Render][Measured]** Phosphor 2.1.1 is already bundled in five weights for 105 of them (`design/PhosphorIcons.kt`); `ic_back10`, `ic_fwd10`, `ic_rotate_lock` have no Phosphor version.

**Proposal (D6):**
- **One family: Phosphor Regular** (1.5 px at 24 dp — the owner's standard's recommended stroke) for every icon. **Phosphor Fill** only for the *active* tab and for "on" states that need weight (star filled, play/pause in the player transport).
- Draw `back10`, `fwd10`, `rotate_lock` in Phosphor Regular style (1.5 px, round caps) in `tools/icons/`.
- Remove the Icons style choice and `IconKind` from themes.

**Icon size tokens:** `icon.xs 14` (inline with caption), `icon.s 16` (chips, inline), `icon.m 20` (buttons, rows, top bar), `icon.l 24` (tab bar, transport secondary), `icon.xl 32` (empty states, player skip), `icon.hero 40` (player play). Delete every other size.

**Icon meaning map (one glyph, one meaning):**

| Meaning | Glyph | Today's misuse to fix |
|---|---|---|
| Share to another app | `share-network` (Phosphor `ShareNetwork`) or Android share glyph | `ic_link` in Queue (`QueueScreen.kt:215`), Library (`LibraryScreen.kt:563`). `ic_link` has 20 uses with 7 meanings (link field, Analyze, Browser setup, Remote access, Share, Open in another app, From another app). |
| Link / URL | `link` | keep for link fields only |
| Open in another app | `arrow-square-out` | `ic_link` (`PlayerUi.kt:1407`, `ImageViewer.kt:267`, `IncomingFiles.kt:148`) |
| Remote / internet | `globe` | `ic_link` (Hub › Remote) |
| Browser | `browser` | `ic_link` (Browser setup) |
| Analyze | `magnifying-glass` (or Phosphor `scan`) | `ic_link` on Analyze (`DownloadScreen.kt:184`) |
| Cancel / close | `x` (and **no icon** on text buttons such as Cancel) | `ic_close` is also the icon of *Sign out*, *Stop using …*, *Remove from album*, *Not now* and *Keep current*, and of almost every *Cancel* button (e.g. `CloudSettingsPage.kt:209, 219, 220`, `CloudFolderPages.kt:78, 122`, `AppIcons.kt:224, 302`) |
| Sign out | `sign-out` | `ic_close` (`CloudSettingsPage.kt:209, 220`) |
| Keep / cancel a destructive action | no icon | `ic_check` on *Keep* (`HubScreen.kt:343`, `BroadcastActivity.kt:323`) |
| Retry | `arrow-clockwise` | `ic_history` (`QueueScreen.kt:219`) and `ic_reset` (`CloudBackupPage.kt:219`, `HubScreen.kt:180`) |
| Add videos | `plus` or `film-strip` | `ic_play` (`BroadcastActivity.kt:283`) |
| Hub (side and tab) | a dedicated hub glyph (e.g. `devices`) | `ic_hub` is drawn as a Wi-Fi glyph and is also the icon of every *Start hub* button, three empty states and *Open PRISM* (`HubScreen.kt:197–200, 269, 466–468, 795`, `BroadcastActivity.kt:241–242`, `HubSendActivity.kt:125`) |
| Theme | `sun` / `moon` / `circle-half` | the half-circle "Auto" reads as "contrast" in the top bar **[Render]** |

### 6.6 Motion

One motion set (the current **Classic**, tuned). Remove Style › Motion and `MotionKind` (D7).

| Token | Value | Use |
|---|---|---|
| `dur.instant` | 100 ms | Colour/opacity of pressed states, checkmarks appearing |
| `dur.fast` | 150 ms | Small fades, icon swaps, toast exit |
| `dur.base` | 220 ms | Tab content cross-fade/slide, chip select, expand/collapse ≤ 200 dp |
| `dur.slow` | 320 ms | Page push/pop, sheet open, large expand |
| `ease.out` | cubic(0.2, 0, 0, 1) | Entrances |
| `ease.in` | cubic(0.4, 0, 1, 1) | Exits (exit faster than enter: 0.8×) |
| `ease.standard` | cubic(0.2, 0, 0, 1) | Moves between two resting places |
| `spring.press` | damping 0.75, stiffness 1400 | Press scale 0.97 (rows/cards 0.985) |
| `spring.indicator` | damping 0.8, stiffness 700 | Tab pill, segmented thumb |
| `spring.sheet` | damping 0.9, stiffness 500 | Sheets, notice card |
| Reduced motion | all travel → 120 ms fade; springs → snap | already supported |

Keep: press scale + haptic tick, tab/segment indicator slide, sheet spring, page slide (56 dp), success check draw, progress glide, rolling percentage. **Remove:** empty-state float loop, top-bar hint pulse, toggle "liquid" stretch + bloom (keep a normal thumb slide), marker fill, theme-key pop-in stagger, sides-menu burst (if D3 is accepted).

### 6.7 Components

All components live in `design/`. Specs give **visual size** and **touch size** separately.

#### 6.7.1 Buttons (`GlassButton` → `PrismButton`)

| Kind | Look (Light / Dark) | Height (visual/touch) | Label | Use |
|---|---|---|---|---|
| **Primary** | `actionPrimary` fill (ink / white), `textOnAction` | L 52/52, M 44/48 | `labelLarge` 15 sp | The one main action of a screen or sheet. Max **one** per view. |
| **Secondary** | `textPrimary` at 7 % (L) / 10 % (D) fill | L 52, M 44/48 | `labelLarge` | Other actions of equal kind |
| **Tertiary** (replaces Quiet **and** Link) | No fill; `textPrimary` label (Quiet) or `textLink` (Link), underline on press | M 44/48 | `labelLarge` | Cancel, Not now, "Read the policy" |
| **Destructive** | Secondary shape, `error` label; **filled** `error` + white label only as the confirm button inside a destructive confirmation sheet | L/M | `labelLarge` | Delete, Sign out, Stop |
| **Chip button** | `bgCardMuted` fill, `textSecondary` label | 32/48 | `label` 13 sp | Mode switches ("Use PIN instead", "Select all") |
| **Icon button** | 40 dp circle, `bgCardMuted` (or none on media), icon 20 | 40/48 | — | Toolbar actions; always has a content description |
| **FAB** | 56 dp, `actionPrimary`, icon 24, elevation 2 | 56/56 | — | One per screen, bottom-right, only for "add" |

States (all kinds): pressed = scale 0.97 + overlay `textPrimary` 8 %; focused = 2 dp `borderFocus` ring offset 2 dp; disabled = 38 % opacity of the whole button (keeps its shape so it is recognisable as *this* button, unlike today's grey `well` fill that looks like a different kind **[Render]**); loading = label replaced by a 18 dp spinner in the label colour, width locked, `enabled = false`, `semantics { stateDescription = "Loading" }`.

Width rules: **Primary L is full-width** in flows, sheets and empty states; Primary M content-sized only inside rows/cards with another action beside it. Two side-by-side buttons share width equally (`ButtonRow`) and are the **same height**; the primary goes on the **right** (Android convention) in rows, and **on top** when stacked.

#### 6.7.2 Text field (`GlassField`)

| Part | Spec | Current |
|---|---|---|
| Label | Above, `label` 13 sp `textSecondary`, 8 dp gap | caption 11 sp `muted` |
| Container | 52 dp, `bgCard` on page / `bgCardMuted` in cards and sheets, `r.m` 14 (search fields `r.full`) | pill for every single-line field |
| Border | 1 dp `borderSubtle` at rest; **2 dp `borderFocus` when focused**; 2 dp `error` on error | no focus state (the Safe's `SecretEntry` already draws a 2 dp focus border: reuse it, REVIEW §3) |
| Text | `body` 15 sp; placeholder `textTertiary` (not `faint`) | placeholder `faint` 2.5:1 |
| Leading icon | 20 dp `textTertiary`, only when it adds meaning (search, link) | link icon *and* link icon on the button |
| Trailing | Clear (×) when filled; Paste when empty; 48 dp touch | ok |
| Helper / error | Below, `supporting` 13 sp; error = error icon 16 + text `textPrimary`, announced as live region | errors elsewhere |

#### 6.7.3 Toggle (`GlassToggle`)

52 × 32 visual, whole row is the touch target (keep). **Off:** track `bgCardMuted` + **1.5 dp `borderControl`** (≥ 3:1), knob `borderControl` 20 dp. **On:** track `actionPrimary`, knob `textOnAction` 26 dp. Animate knob position and size (spring.indicator). Remove bloom and stretch. Disabled: 38 % opacity.

#### 6.7.4 Segmented control (`GlassSegmented`)

48 dp tall (touch = visual), track `bgCardMuted` + 1 dp `borderSubtle`, thumb `bgCard` with elevation 1 (Light) / `bgElevated` (Dark), label `label` 13 sp: selected `textPrimary`, unselected `textSecondary` (not `muted`). **Max 4 segments**; 5+ choices become a chip row or a select. Keep drag-to-switch and haptics.

#### 6.7.5 Chips (`GlassChoiceChip`)

32 dp visual inside a 48 dp touch area (use `minimumInteractiveComponentSize`-style padding), `r.full`, unselected: `bgCard` + 1 dp `borderControl` at 50 %; selected: `accentSubtle` fill + `accent` 1 dp border + leading check 16 dp + label `textPrimary`. Never use "✓"/"+" text as chip content (`DownloadScreen.kt:279`).

#### 6.7.6 Select (`GlassSelect`)

Make it a **settings row** (§6.7.10) in settings, and a field-styled control (field container + chevron-down 20 dp) in forms. Opens a sheet with radio rows (56 dp, `r.m` press shape, trailing check in `accent`). Today it renders as plain text on a card in Light (glass white on white). **[Render]**

#### 6.7.7 Progress

Linear: 4 dp track `bgCardMuted`, fill `accent` (Mono: `textPrimary`) with a 2 dp **spectral sheen** while running (the brand signature), `r.full`. Indeterminate: 30 % segment travelling, 1.2 s, ease-in-out. Circular (buttons, rings): 2 dp stroke, 18/24/40 dp. Always pair with text ("42 % · 3.1 MB/s · 2 min left") in `caption` tnum.

#### 6.7.8 Cards and sections (`GlassPanel`, `SectionCard`)

One card component: `bgCard`, `r.l` 20, padding 16, elevation 0 (Light: tone; Dark: hairline). Card header = `titleSmall` 17 sp + optional `supporting` line + optional trailing (value, chevron, or icon button). **Section header icons are removed** in settings (the icon on every section header adds noise; Coinbase/iOS settings put icons on rows, not headers). Use `overline` group labels *outside* cards for long settings pages ("DOWNLOADS", "STORAGE").

#### 6.7.9 List rows (unify `ExplorerRow`, `PlaceRow`, `MenuRow` ×2, `AppRow`, `TransferLine`, `CloudEntryRow`, playlist rows)

```
┌──────────────────────────────────────────────────────────┐
│ [lead 40]  Title (body 15, 1–2 lines, middle-ellipsis)    [trail] │  56 dp one-line
│            Supporting (supporting 13, textTertiary)               │  64–72 dp two-line
└──────────────────────────────────────────────────────────┘
 lead: icon well 40 dp r.s 10 (bgCardMuted, icon 20) | thumbnail 48×48 r.s | avatar 40
 trail: chevron 20 | value text | toggle | icon button 40/48 | check (selection)
 padding: 16 h, 8 v; dividers inset to the text start (72 dp), borderSubtle
```

Rows are grouped **inside one card** (`r.l`) with dividers — not one card per row. Selection: leading becomes a 24 dp check circle (animated), row background `accentSubtle`.

#### 6.7.10 Settings row (new, `SettingsRow`)

Same anatomy as the list row; trailing = value + chevron (opens a sheet), toggle, or nothing (action rows). Destructive actions (Sign out, Forget key, Delete backups) are **rows with `error` text at the bottom of their group**, not full-width red buttons. Each tap on a destructive row opens a confirmation sheet (§9.2).

#### 6.7.11 Sheets and dialogs (`PrismSheet`, `GlassDialog`)

Keep the floating sheet (16 dp gap, `r.xl` 28) and drag-to-close. Standard anatomy in §9.2. **Actions:** stacked full-width — Primary L on top, Tertiary "Cancel" below — for confirmations; a single full-width primary for informational sheets ("Done"). Not right-aligned content-sized buttons (today: `Sheet.kt:259` `Arrangement.End`).

#### 6.7.12 Toasts and notices (`Toast.kt`, `Banner.kt`)

Keep the ColorOS-style notice card for **incoming events** (files offered, transfer done). For **feedback of the user's own action**, use a compact **snackbar**: `bgInverse`, 48–56 dp, one line + optional action, bottom above the tab bar, 4 s (info), 6 s (with action), and **errors do not auto-dismiss** unless they are also shown inline (§10.3).

#### 6.7.13 Empty, loading and error states

Empty: icon 32 in a 64 dp `bgCardMuted` circle (static), `titleMedium` 20 sp, one `body` line in `textSecondary`, one Primary M (or none). Loading: skeleton rows that match the final layout (`design/Skeleton.kt` already serves `FilesScreen.kt`, `CloudFolderPages.kt` and `LibraryScreen.kt`; extend it to Queue, Hub devices, Cloud search and Apps). Error: same layout as empty with an error icon, a sentence that says what happened and what to do, **Retry** primary.

#### 6.7.14 Tab bar (`GlassTabBar`)

Keep the floating pill (68 dp, 16 dp from edges). Every tab shows **icon + label** (inactive labels in `caption` 12 sp `textTertiary`, active in `textPrimary` on the ink pill) — today inactive tabs are icon-only and the queue/library glyphs are ambiguous. **[Render]** Max 5 tabs. Remove Meniscus (D8).

#### 6.7.15 Top bar

56 dp, transparent at rest; once scrolled, `bgPage` at 92 % + 1 px `borderSubtle`. Left: back (nested) or the collapsed page title. Right: max **two** 40/48 dp items: a contextual action and the account avatar. Remove the Day/Night switch from the bar (moves to Settings › Appearance, and to a long-press on the avatar for speed, D4). Merge the Hub pill and the transfer ring into one **activity pill** (dot + "Hub on" / "2 sending" + ring) that opens a small sheet listing what's running.

### 6.8 Interaction-state matrix (what every component must show)

| Component | Default | Pressed | Focused | Selected/On | Disabled | Loading | Error |
|---|---|---|---|---|---|---|---|
| Button | fill by kind | 0.97 + 8 % overlay | 2 dp focus ring | — | 38 % | spinner, width kept | — |
| Icon button | well or none | 0.94 + overlay | ring | `accentSubtle` (toggle icons) | 38 % | spinner 18 | — |
| Field | border subtle | — | 2 dp focus border | — | 38 % + no cursor | trailing spinner | 2 dp error border + message |
| Toggle | off border | knob grows 2 dp | ring around track | on fill | 38 % | — | — |
| Segmented | thumb on selected | label 0.96 | ring on segment | thumb | 38 % | — | — |
| Chip | outline | 0.97 | ring | accentSubtle + check | 38 % | — | — |
| List row | none | bg 6 % ink | ring inset | accentSubtle + check | 38 % | skeleton | trailing error icon |
| Tab | icon + label | 0.95 | ring | ink pill | — | — | red dot (attention) |
| Sheet | — | handle darkens while dragged | focus trapped inside | — | — | content skeleton | inline error |

### 6.9 Token code sketch (for Phase 1)

```kotlin
// design/Tokens.kt (sketch; keep old names as deprecated aliases for one release)
@Immutable data class PrismColorRoles(
    val bgPage: Color, val bgCard: Color, val bgCardMuted: Color, val bgElevated: Color, val bgInverse: Color, val scrim: Color,
    val textPrimary: Color, val textSecondary: Color, val textTertiary: Color, val textDisabled: Color,
    val textOnAction: Color, val textLink: Color,
    val actionPrimary: Color, val actionSecondary: Color, val actionDestructive: Color,
    val accent: Color, val accentSubtle: Color,
    val borderSubtle: Color, val borderControl: Color, val borderFocus: Color,
    val success: Color, val warning: Color, val error: Color, val info: Color,
    val onStatus: Color, val critical: Color, val dark: Boolean,
)
object PrismSpace { val none = 0.dp; val xxs = 2.dp; val xs = 4.dp; val s = 8.dp; val m = 12.dp; val l = 16.dp
    val xl = 20.dp; val xxl = 24.dp; val xxxl = 32.dp; val huge = 40.dp; val giant = 48.dp; val screen = 20.dp }
object PrismRadius { val xs = 6.dp; val s = 10.dp; val m = 14.dp; val l = 20.dp; val xl = 28.dp; val full = 999.dp }
object PrismIconSize { val xs = 14.dp; val s = 16.dp; val m = 20.dp; val l = 24.dp; val xl = 32.dp; val hero = 40.dp }
object PrismMotionTokens { const val INSTANT = 100; const val FAST = 150; const val BASE = 220; const val SLOW = 320 }
```

---

## 7. Navigation and information architecture

### 7.1 Current structure **[Code]** (`ui/shell/Destination.kt`, `AppChrome.kt`, `ui/shell/PrismShell.kt`)

```mermaid
flowchart TD
    Logo["Top-left logo: tap = 'Hold to switch' hint · long-press = Sides menu"] --> Media & Hub & Cloud & Files
    subgraph Media["Media side"]
      M1[Download] --- M2[Queue] --- M3[Library] --- M4[Settings]
    end
    subgraph Hub["Hub side"]
      H1["Hub (devices, remote, browser setup)"] --- H2["Share (Send · Receive · Clipboard)"] --- H3["Broadcast (Go live · Watch)"] --- H4[Settings]
    end
    subgraph Cloud["Cloud side"]
      C1["Files ← labelled 'Files' inside the Cloud side"] --- C2[Search] --- C3[Backup] --- C4[Settings]
    end
    subgraph Files["Files side"]
      F1[Browse] --- F2[Search] --- F3["Clean (Large · Duplicates)"] --- F4[Apps] --- F5[Settings]
    end
    TopRight["Top-right: Hub pill · Transfer ring · Day/Night/Auto switch · You button"] --> You["You sheet: account, app lock, theme gallery, style, privacy, about"]
```

Back: nested page → side home → Media side → exit.

### 7.2 Problems **[Confirmed unless marked]**

| ID | Problem | Evidence |
|---|---|---|
| N-a | **The four sides are hidden.** Switching needs a long-press on the logo; a tap only shows "Hold to switch". Long-press is not discoverable and has no accessibility action announced in the same way as a tab. | `AppChrome.kt` `SideButton` (≈ l. 330), `SideHint` |
| N-b | **Two "Files".** The Cloud side's first tab is labelled **Files**; the fourth side is also **Files** (first tab "Browse"). | `Destination.kt:38, 43` |
| N-c | **Four separate Settings tabs** (one per side) **plus** the You sheet **plus** Style/Theme gallery. Player memory lives in *Files › Settings* although it is a Media feature. | `Destination.kt:29, 36, 41, 47`; `FilesScreen.kt:≈1406` |
| N-d | **Search is a tab** on Cloud and Files (two of nine tab slots used by a function that belongs on top of the list it searches). | `Destination.kt:39, 44` |
| N-e | **Top bar has up to five items** (side button, hub pill, transfer ring, 3-way theme switch, You) — several below 48 dp. | `AppChrome.kt:472, 499, 509, 565` |
| N-f | Theme Day/Night/Auto is a **primary-level control** in the top bar although it is changed rarely. | `AppChrome.kt` `ThemeSwitch` (≈ l. 463) |
| N-g | The You button's accessible label is "App settings" but the sheet is titled "You". | `AppChrome.kt:≈509` |
| N-h | Files has **five** tabs, the others four; the tab bar is a fixed-width pill, so the five-tab bar is cramped (beta94 already moved Clipboard to fit). | `Destination.kt:43–47` |
| N-i | Back from a side's home jumps to **Media**, a side the user may not have come from. | `PrismShell.kt` back handler |

### 7.3 Option A — Sides become the bottom bar (recommended) **[Decision D3]**

Reference pattern: Files by Google, Revolut, Coinbase (Home · Trade · Pay · …), Google Photos: the app's **main areas are always one tap away**.

```
┌───────────────────────────── top bar ─────────────────────────────┐
│  Media                                    [● 2 sending]  (avatar) │   page title collapses into bar on scroll
├───────────────────────────────────────────────────────────────────┤
│  Download   Queue   Library          ← sub-tabs (segmented, 48 dp) │
│                                                                   │
│  …content…                                                        │
│                                                                   │
│ ╭───────────────────────────────────────────────────────────────╮ │
│ │  [▶ Media]     Hub       Cloud      Files                     │ │   floating pill, icon + label
│ ╰───────────────────────────────────────────────────────────────╯ │
└───────────────────────────────────────────────────────────────────┘
```

| Bottom tab | Sub-tabs (segmented at top) | Notes |
|---|---|---|
| **Media** | Download · Queue · Library | Queue shows a count badge on the sub-tab. Media settings move to Settings. |
| **Hub** | Devices · Share · Broadcast | "Hub" tab renamed **Devices** (it lists devices, remote, browser). Clipboard stays inside Share. |
| **Cloud** | Files · Backup | Search becomes a search field at the top of Cloud Files. "Files" here is fine because the bottom tab says Cloud. |
| **Files** | Browse · Clean · Apps | Search becomes a field at the top of Browse. |
| **Avatar (top right)** | Settings & account | One Settings page with sections Media, Hub, Cloud, Files, Appearance, Privacy & security, About. |

Why: removes a hidden gesture, gives every side equal weight (Opal and Coinbase never hide a main area behind a gesture), frees the tab bar from per-side Settings/Search, and makes Back predictable (Back goes to the previous bottom tab only if the user came from it; otherwise exits).

Costs: Rewrites `PrismShell`, `GlassTabBar` usage, the Sides menu, `Destination.fromRoute`, the tour and several tests (§15). The Sides menu, side hint and "Hold to switch" go away.

### 7.4 Option B — Keep per-side tab bars, make the side switcher visible

Keep today's model, but: tap on the side button opens the Sides menu (no long-press), the button shows the side name + chevron (`Media ▾`), and Settings/Search tabs are removed as in Option A. Lower cost, keeps "each side is its own small app" (N-39), but two levels of navigation remain and the bar changes under the user's thumb when they switch side.

### 7.5 Settings consolidation map (both options)

| Today | Proposed location |
|---|---|
| Media › Settings: folder, quality defaults, cookies/sign-in, diagnostics | **Settings › Media** (Downloads group, Quality group, Accounts group, Diagnostics row) |
| Hub › Settings: name, pairing, remote, security | **Settings › Hub** |
| Cloud › Settings: account, Safe, keys, sign-out | **Settings › Cloud** (destructive rows at the end) |
| Files › Settings: hidden files, player memory, albums | **Settings › Files**; player memory → **Settings › Media › Player** |
| You sheet: account, lock, privacy, about | **Settings** root header (account card) + **Privacy & security** + **About** |
| Theme gallery + Style picker + top-bar theme switch + app icon | **Settings › Appearance** (Mode: Light/Dark/Auto · Day theme · Night theme · Accent (if D1=A/B) · App icon · Paper texture) |

Settings root layout (wireframe):

```
Settings
╭──────────────────────────────────────────╮
│ (A)  Your name                          › │  account card: avatar 48, name, "Telegram · Hub name"
╰──────────────────────────────────────────╯
GENERAL
╭──────────────────────────────────────────╮
│ [◐] Appearance            Auto · Light  › │
│ [🔒] Privacy & security     App lock on  › │
│ [↓] Media                                › │
│ [⇄] Hub                                  › │
│ [☁] Cloud                     Signed in  › │
│ [▢] Files                                › │
╰──────────────────────────────────────────╯
╭──────────────────────────────────────────╮
│ [i] About PRISM                2.0.0     › │
│ [?] Help and tour                        › │
╰──────────────────────────────────────────╯
```

### 7.6 Back behaviour (proposal)

1. Sheet open → close sheet. 2. Selection mode → leave selection. 3. Search active → clear/close search. 4. Nested page → pop. 5. Sub-tab other than the first → first sub-tab. 6. Bottom tab other than Media → **Media** (Option A, Android's "start destination" rule) → exit. Never exit with a running transfer without the existing "still sending" notice.

---

## 8. Screen-by-screen audit and redesign

Format per screen: **Purpose · What works · Problems (with labels) · Proposed layout · Implementation · Acceptance.** Screens that share a fix point to the component in §6. File paths are under `app/src/main/java/dev/nostafobic/prism/`.

### 8.1 Media › Download (`DownloadScreen.kt`) — **highest-traffic screen**

**Purpose:** paste or share a link, analyze it, choose format/quality, queue.

**Works:** clean paste field; analysis → choices → queue is the right sequence; playlist selection exists.

**Problems:**
- DL-1 **[Code][Render]** A 5-way segmented control (Video · Audio · Shorts · Reels · Playlist, `Models.kt:11`) asks the user to *classify the link before pasting it*. Shorts/Reels/Playlist are properties of the URL that analysis already detects.
- DL-2 **[Code]** After analysis the user is asked Video / "Audio only" **again** unless the Audio tab was picked (`DownloadScreen.kt:214`), and the playlist view asks Video / Audio once more (`:284`).
- DL-2b **[Code]** Quality is a row of two side-by-side `GlassSelect`s (Format + Resolution or Bitrate, `QualityRow`, `:308–318`), subtitles are chips, and scheduling ("When", day chips, AM/PM segmented, `:330–367`) is a further block: every option is visible at once.
- DL-3 **[Render]** "Analyze" is a content-sized primary sitting next to a note; the bottom ≈ 55 % of the screen is empty.
- DL-4 **[Code]** "Queue download" is content-sized; the playlist's "Queue N items" is full-width: two widths for the same action.
- DL-5 **[Code]** Playlist rows: "✓"/"+" text chips as checkboxes; unselected rows in `faint` (look disabled); thumbnail radii 14 and 10 on the same screen.
- DL-6 **[Code]** The Analyze button uses `ic_link` (meaning overload).
- DL-7 **[Judgment]** No recent links / clipboard suggestion: Opal-, Coinbase-grade apps pre-fill the obvious next action.

**Proposed layout:**

```
Download                                         (title 28)
╭──────────────────────────────────────────────╮
│ 🔗  Paste a link                     [Paste] │  field 52 dp, r.m 14
╰──────────────────────────────────────────────╯
 Works with YouTube, Instagram, TikTok and 1,000+ sites   (supporting, tertiary)
┌──────────────────────────────────────────────┐
│  ▢ Clipboard: youtu.be/abc…       [Use]      │  appears only when the clipboard holds a URL (chip-card)
└──────────────────────────────────────────────┘
[            Analyze link (Primary L)         ]  full width, disabled until a URL is present
RECENT
╭──────────────────────────────────────────────╮
│ [thumb] Title of last video        Done ✓  › │  last 3 downloads, tap = open in Library
│ [thumb] Another title         ▓▓▓░ 45 %    › │
╰──────────────────────────────────────────────╯

— after analysis (same page, the field collapses to a 1-line summary) —
╭──────────────────────────────────────────────╮
│ [thumb 96×54]  Video title (2 lines)          │
│                Channel · 12:34 · Shorts tag   │  detected type shown as a tag, not asked
╰──────────────────────────────────────────────╯
 Format     [ Video | Audio ]                    segmented 2
 Quality    1080p (Best)                       › settings-row → sheet
 Save to    Movies/PRISM                       › settings-row
 Subtitles  English, Auto                     › settings-row → multi-select sheet
 When       Now                                › settings-row → schedule sheet (day chips + clock)
[          Download · 1.2 GB (Primary L)       ]
```

Playlist: header "24 videos · 3.1 GB" + **Select all** chip; rows with leading 24 dp check circles (selected: accent fill + white check), unselected rows at full contrast; sticky bottom bar "Download 18 of 24" Primary L.

**Implementation:** keep `MediaTab` internally for the downloader; set it from the analysis result (`AnalyzeResult` type/extractor) instead of the segmented control. Remove the first segmented control from the UI; keep Video/Audio as the only format choice after analysis. Replace quality chips with a `SettingsRow` + select sheet. Use `PrismButton(kind = Primary, size = L, fullWidth = true)`.

**Acceptance:** a user can download a video with 3 taps after paste (Paste → Analyze → Download); no question is asked whose answer analysis knows; one primary per state; Analyze is full width and disabled without a URL; TalkBack reads the detected type.

### 8.2 Media › Queue (`QueueScreen.kt`)

**Problems:** Q-1 every job is a full card (heavy, 16 dp gaps) **[Code]**; Q-2 Cancel *and* Dismiss both use `ic_close` **[Code]**; Q-3 Share uses `ic_link`, Retry uses `ic_history` **[Code]**; Q-4 status in `caption` 11 sp **[Code]**; Q-5 no grouping by state **[Judgment]**.

**Proposed:** groups `DOWNLOADING (2)`, `WAITING (3)`, `FAILED (1)`, `DONE TODAY` — each a card of rows. Row: thumbnail 56×32 r.s, title 1 line, line 2 = `45 % · 3.1 MB/s · 2 min left` (tnum, `supporting`), 4 dp progress under the text, trailing icon button: Pause/Resume while running, **Retry** (`arrow-clockwise`) when failed, overflow `⋯` for Cancel/Share/Open/Remove. Failed rows show the error in one line of `error`-icon + text and a **Retry** chip. Top-right action: "Clear done". Empty state: "Nothing in the queue" + "Paste a link" button (goes to Download).

**Acceptance:** every row action has a distinct icon; status text ≥ 12 sp; no two adjacent cards for the same group; swipe-left on a row = Cancel/Remove with Undo snackbar.

### 8.3 Media › Library (`LibraryScreen.kt`)

**Problems:** L-1 Share uses `ic_link` **[Code]**; L-2 "Play all" is a primary on a browsing screen **[Judgment]** — fine for audio lists, noisy for video grids; L-3 sorting/filter controls compete with content (verify per render).

**Proposed:** search field + filter chips (All · Video · Audio) under the title; grid for video (2 columns, 16:9 thumbnails r.m, title 2 lines under), list for audio (row anatomy §6.7.9). "Play all" becomes a **Secondary M** button in the audio list header only. Long-press → selection mode with the shared `SelectionBar`.

### 8.4 Media › Settings (`SettingsScreen.kt`) → Settings › Media

**Problems:** S-1 settings written as buttons ("Change folder", "Diagnostics and cleanup") **[Code]**; S-2 a 2 × 2 grid of `GlassSelect`s (label above, value as glass text: unreadable in Light) **[Render]**; S-3 section headers carry icons **[Code]**.

**Proposed:** groups of `SettingsRow`s — DOWNLOADS (Save to › value, Default format › value, Default quality › value, File names › value), PLAYER (Remember position ⏻, Resume where left ⏻), ACCOUNTS (Sites signed in › count), ADVANCED (Diagnostics and cleanup ›). Each "value ›" opens a radio sheet.

### 8.5 Hub › Hub home (`HubScreen.kt` `HubHome`)

**Problems:** H-1 the start card holds **three primaries** (Start, Scan QR code, Connect) **[Render]**; H-2 `ic_hub` (drawn as a Wi-Fi glyph) is the icon of the Hub side, the Start button, three empty states and "Open PRISM" **[Code]**; H-3 Not-on-Wi-Fi card competes with the start card **[Judgment]**.

**Proposed (off):**

```
Devices
╭──────────────────────────────────────────────╮
│ (◎ illustration 64)                          │
│ Share with devices nearby                    │ titleSmall
│ Phones and computers on the same Wi-Fi can   │ supporting
│ send you files and watch your broadcasts.    │
│ [          Turn on Hub (Primary L)         ] │
│ [ Scan QR ]  [ Enter code ]   (Secondary M, │ equal width row
╰──────────────────────────────────────────────╯
```

On: status header "Hub is on · Pixel's PRISM" with a green dot (icon + text, not green text), **Stop** as a Tertiary destructive text button top-right of the card; DEVICES group (rows with device icon, name, "Connected · 2 min"); ACCESS group (Remote access ›, Use from a browser ›).

### 8.6 Hub › Pair / Join / Browser setup / Remote (`HubScreen.kt` `PairSheet`, `JoinForm`, `BrowserSetupPage`, `RemotePage`)

- Pair sheet: QR 200 dp in a white `r.l` card (also in Dark, for scanning), code in `mono` 28 sp tnum with letter groups ("482 · 913"), countdown as a 2 dp ring, one Tertiary "Cancel". Keep "Keep" without a check icon (`HubScreen.kt:343` → remove icon).
- Join form: one field per code group is *not* needed; one `mono` field with auto-grouping, numeric keyboard, Paste chip; Primary L "Connect" full width.
- Browser setup: numbered steps (1, 2, 3 in 24 dp circles), the address in `mono` with a Copy icon button, QR alternative. Replace `ic_link` with `browser`.
- Remote: explain in one line what it does; the toggle as a `SettingsRow`; the external address read-only with Copy; security note as an info row (icon + text), not coloured text.

### 8.7 Hub › Share — Send · Receive · Clipboard (`ShareScreen.kt`, `HubScreen.kt` `ClipboardPage`)

**Problems:** SH-1 Receive has a "+" FAB whose meaning is unclear on a *receive* page **[Code]**; SH-2 Clipboard: **Copy, Open and a red Remove on every item** (three buttons × n) **[Code]**; SH-3 incoming file names wrap mid-word **[Render]** (`beta55-incoming.png`); SH-4 the incoming-files notice gives **Decline** a red tonal fill and **Accept** a quiet text style: the destructive choice is visually stronger than the expected one **[Render]** (`beta59-notice.png`).

**Proposed:** Send = big drop zone card ("Choose files" Primary L + "or drop from another app"), target device list below. Receive = list of incoming transfers with progress rows; no FAB. Clipboard = rows (text preview 2 lines, source device + time); tap = copy (snackbar "Copied"), overflow = Open / Remove; swipe = Remove + Undo. Notice: **Accept = Primary M (right)**, **Decline = Secondary M (left)** — never red for a non-destructive "no thanks".

### 8.8 Hub › Broadcast — Go live · Watch · studio (`BroadcastActivity.kt`, `HubScreen.kt` `WatchPage`)

**Problems:** B-1 the broadcast card shows **seven equal-weight buttons** **[Render]**; B-2 "Keep going" carries a check icon (`BroadcastActivity.kt:323`) **[Code]**; B-3 "Add videos" uses `ic_play` (`:283`) **[Code]**.

**Proposed (live):** a video preview card 16:9; under it a status line "● Live · 3 watching · 12:04" (red dot = live, text in `textPrimary`); transport row = 3 icon buttons 48 dp (Previous · Play/Pause 56 dp · Next); one row of Secondary M (Add videos · Playlist); **End broadcast** = Tertiary destructive at the bottom. Everything else (quality, captions, who can watch) into an overflow sheet. **Watch:** list of live broadcasts as rows with a LIVE tag and viewer count; empty state "No one nearby is broadcasting".

### 8.9 Hub › Settings → Settings › Hub

Groups: IDENTITY (Device name ›), PAIRING (Paired devices › count, Forget all — destructive row), REMOTE (Remote access ⏻, Address ›), SECURITY (Require approval ⏻, Encryption info ›).

### 8.10 Cloud › sign-in and unlock (`CloudSignIn.kt`, unlock pages)

**Works:** full-width primaries in sign-in steps **[Code]**.

**Problems:** C-1 the unlock card mixes **four button styles**: disabled-looking primary, two marker-highlighted link buttons ("Use my recovery key", "Forgot it?") with key icons, and a red tonal "Sign out of Telegram" pill with an × icon **[Render]** (`beta80-cloud-unlock.png`); C-2 "Unlock" disabled until typing, but it looks like a dim card, not a button **[Render]**; C-3 the "Log in" button with a countdown ring hides the countdown meaning **[Render]**.

**Proposed unlock:**

```
Unlock your cloud                          titleMedium
This Telegram account already has a PRISM Cloud.
Enter its passphrase to open it on this phone.   supporting
 Passphrase
╭──────────────────────────────────────────────╮
│ ••••••••••                              [👁] │ field, focus ring, show/hide
╰──────────────────────────────────────────────╯
 ⓘ That passphrase doesn't open the cloud.        error row (icon error, text primary)
[            Unlock (Primary L)               ]
 Use recovery key        (Tertiary link, centred)
 Forgot passphrase?      (Tertiary link, centred)
 ─────────────
 Sign out of Telegram    (Tertiary, error colour, no icon, bottom)
```

Countdown: show "Resend code in 0:42" as text under the button; the button is enabled once allowed.

### 8.11 Cloud › Home (`CloudHomePage.kt`)

**Problems:** CH-1 the **Safe** card is a deep-indigo/purple block in the Light theme — a colour not in the palette, louder than the hero **[Render]** (`beta79-cloud-home-light.png`); CH-2 hero card has three equal tile buttons (Upload · Folder · Sync) under the number **[Render]**; CH-3 "Kinds" grid shows **"0 · 0 B"** for empty kinds **[Render]**; CH-4 the user name `ISeeBlueZz` sits as a subtitle under "Cloud" with no label **[Render]**.

**Proposed:** hero card (bgCard, no gradient): "216 files · 1.5 GB" in `display` tnum + "in 16 folders"; actions row = **Upload (Primary M)** + New folder (Secondary M) + Sync icon button 48 dp with a status dot. Safe = a normal row card with a lock icon well and "Safe · locked" + chevron (lock state as text). Kinds = 4 compact tiles; empty kinds show "Empty" in `textTertiary` or are hidden behind "Show all". Account name moves to the top-bar avatar.

### 8.12 Cloud › Explorer, Safe, Search, Backup, Settings

- **Explorer** (`cloud-explorer-light.png`): sort chips + "Select" share one row; new-folder and upload are unlabeled icon buttons on a second row; each item is its own card with 16 dp gaps; the lock on "Shared with friends" is amber **[Render]**. In selection mode the check sits as a small circle on the corner of the leading icon **[Render]** (`cloud-explorer-selecting.png`). **Proposed:** toolbar row = search field; sort as one "Date ↓" chip that opens a sort sheet (Name · Size · Date · Type + direction); "Select" moves to the top bar (or long-press); New folder / Upload into a FAB with a 2-item menu, or into the hero as in Home; rows grouped in one card with dividers; lock icon `textTertiary`; selection = leading becomes a 24 dp check circle. Keep the selection bar (Save · Move · Share · Delete · More) — it is good; Delete label in `error`, icon too.
- **Safe:** same explorer; a persistent "Safe is open · Lock" strip at the top (bgCardMuted, lock icon, Lock text button) so the state is never ambiguous.
- **Search:** a field at the top of Cloud Files (Option A) with recent searches and kind chips; results as rows grouped by folder.
- **Backup** (`CloudBackupPage`): folder rows with toggle + "Last backup 2 h ago"; one **Back up now** Primary L; Retry uses `arrow-clockwise` (not `ic_reset`).
- **Cloud Settings** (`CloudSettingsPage.kt`): stacked full-width red buttons → destructive rows at the end of their groups. The "Sign out?" dialog shows **Cancel and Sign out both with an × icon** (`CloudSettingsPage.kt:219–220`) **[Code]** → no icon on Cancel; Sign out = destructive filled (confirm sheet pattern §9.2).

### 8.13 Files › Browse, Search, Clean, Apps, Settings (`FilesScreen.kt`, `Explorer.kt`)

**Problems:** F-1 rows are separate cards (`ExplorerRow` tile radius 24, 48 dp well with 14 dp corners) while `PlaceRow` uses radius 18 and a 40 dp *circle* well: two row styles on one page **[Code]**; F-2 `KindTile` 112 dp tiles show "0 · 0 B" for empty kinds **[Render]** (`beta77-files-sorting.png`); F-3 the paper texture is strongest here and reads as stains **[Render]**; F-4 the Files albums render shows only the active tab ("Browse") with no visible inactive tabs **[Render]** — this may be a test artefact; **verify on a device**; F-5 `MenuRow` duplicates `GlassMenu`'s row **[Code]**; F-6 album placeholders are saturated red/blue/green blocks **[Render]** (test images; check real thumbnails).

**Proposed Browse:** search field; STORAGE card (bar + "41 GB of 128 GB" + Clean up ›); KINDS 2 × 3 compact tiles (icon, name, size; empty → `textTertiary` "Empty"); PLACES rows (Downloads, Camera, Screenshots, PRISM) in one card; ALBUMS horizontal carousel (cards 140 × 140, r.l, title under). **Clean:** segmented Large · Duplicates (2 segments, fine), results as selectable rows with sizes tnum and a sticky "Delete 1.2 GB" destructive Primary L bar that opens a confirmation. **Apps:** rows with app icon, name, size, last used; sort chip. **Settings → Settings › Files.**

### 8.14 Player — video, audio, mini, image viewer (`PlayerUi.kt`, `MiniPlayer`, image viewer)

**Problems:** P-a **53 raw dp values and 14 hard-coded colours** in `PlayerUi.kt` **[Measured]**; P-b speed button 44 dp (`PlayerUi.kt:1296`) **[Code]**; P-c inconsistent wording "Audio and subtitles" vs "Audio & subtitles", "Picture in picture" vs "Pop out" **[Code]**; P-d "NOW PLAYING" caps with 1.6 sp tracking — the only such label **[Code]**; P-e gesture cues (dashed lines + "Brightness swipe up or down / Minimize swipe down / Volume") are clear **[Render]** — keep; P-f "Swipe to unlock" pill is clear **[Render]** — keep.

**Proposed:** player keeps its always-dark surface (media convention) but takes its colours from a fixed `PlayerColors` token object (scrim top/bottom 60 %, text white, secondary white 70 %, track white 24 %, progress = accent or white). Transport: 40 dp skip icons, 64 dp play/pause circle; top row: back, title (titleSmall, 1 line), overflow; bottom: time tnum, seek bar 4 dp (8 dp while dragging, 16 dp thumb), action row icon buttons 48 dp (Speed · Subtitles · Pop out · Rotate · Lock). Wording: "Audio & subtitles" → **"Audio and subtitles"** everywhere; "Pop out" → **"Picture-in-picture"** with "Pop out" as the short label under the icon if labels are shown.

### 8.15 You sheet, Theme gallery, Style picker, App icon (`AppChrome.kt` `YouSheet`, `ThemeGallery.kt`, `StylePicker.kt`, `AppIcons.kt`)

**Problems:** Y-1 three entry points for appearance (top-bar switch, gallery, style) **[Code]**; Y-2 theme picker cards show "Aa" in each theme's font, so the gallery previews fonts more than colours **[Render]** (`beta66-theme-picker.png`); Y-3 the note "Day, Night or Auto: the switch at the top right" points elsewhere for the main choice **[Render]**.

**Proposed Settings › Appearance:**

```
Appearance
 Mode        [ Light | Dark | Auto ]                segmented 3, 48 dp
 DAY THEME
 ┌────┐┌────┐┌────┐┌────┐   swatch cards 76×100: page colour, a card, the accent dot, name under
 │ ■  ││ ■  ││ ■  ││ ■  │   selected = 2 dp accent ring + check badge
 └────┘└────┘└────┘└────┘
 NIGHT THEME  (same)
 ACCENT  ● ● ● ● ● ●        (if D1 = A/B) 40 dp circles, 48 touch, check on selected
 App icon                          Match theme ›
 Paper texture                              ⏻   (D5)
 Reduce motion        Follow system ›
```

Live preview strip at the top (a mini card + button + toggle in the chosen colours). Changing a theme applies instantly with a 220 ms cross-fade; no confirmation.

### 8.16 App lock, Privacy, Tour, Intro, Sides menu, Background guide, QR scanner, share-sheet activities, notices

| Screen | Problem | Proposal |
|---|---|---|
| App lock (`AppLock.kt`, `design/PinField.kt`, `LockCard` in `AppChrome.kt`) | PIN entry and biometrics exist; key size and digit style not measured **[Assumption]** | Keypad 3 × 4, 72 dp circles, `display`-weight digits; "Use fingerprint" Tertiary; error = shake 220 ms + haptic + text. |
| Privacy (`PrivacyScreen.kt`: `PrivacyDialog`, `PrivacyAgreement`) | Text-heavy agreement and dialog **[Code]**; layout not rendered here | Summary card at top ("What PRISM keeps on this phone · What leaves it · What never leaves") then expandable sections. |
| Tour (`WelcomeTour.kt`) | Steps describe today's side/long-press navigation, so they must change with §7 **[Code]** | 3–4 steps max, each anchored to a real element, "Skip" always visible, progress dots; rewrite for the new navigation. |
| Intro (`PrismIntro.kt`, `IntroScenes.kt`; `beta66-intro-*`) | Logo mark animation on a plain page **[Render]** — fine | Keep ≤ 900 ms; skip on reduce-motion. |
| Sides menu (`SidesMenu.kt`) | Opens on long-press of the logo **[Code]** | Remove under Option A; under Option B open on tap, as a sheet with four 64 dp rows (icon, name, tagline). |
| Background guide (`BackgroundGuide.kt`) | Instruction steps **[Code]**; not rendered here | Numbered steps with screenshots of the system screens where possible, one "Open settings" Primary L. |
| QR scanner (`QrScan.kt`) | Camera view; not rendered here (needs a camera) **[Assumption]** | Square cut-out 240 dp, r.l corners, 4 corner brackets; torch icon button; "Enter code instead" Tertiary. |
| Share-sheet activities (`ShareActivity.kt`, `HubSendActivity.kt`, `OpenWith.kt`) | Separate entry screens from Android's share sheet **[Code]**; not rendered here | Use the same sheet anatomy (§9.2) with the target list as rows. |
| Notices (`Toast.kt` notice card) | Decline red / Accept quiet **[Render]** | See §8.7 and §10.3. |

### 8.17 Hub web pages (`app/src/main/assets/hub/`)

**Problems:** W-1 in light mode the "Not encrypted" banner is a dark card with dark text — unreadable **[Render]** (`hub-*.png` Playwright renders); W-2 web pages use their own colours, not the app tokens **[Code]**.

**Proposed:** export the semantic tokens as CSS custom properties (`--bg-page`, `--text-primary`, `--border-control`, …) generated from the same table as `Tokens.kt` (one source of truth, a small script in `tools/`); warning banner = `--warning-subtle` background + warning icon + `--text-primary` text. Keep the rem rules of CLAUDE.md (N-268) and test at 360 × 800, 328 × 600 DPR 3.9 and desktop.

---

## 9. Dialogs, popups and component audit

### 9.1 Dialog and sheet inventory **[Code]**

All dialogs are `PrismSheet` (floating bottom sheet; `GlassDialog` in `design/Controls.kt:≈803` just wraps it). About 50 call sites in 22 files; the largest owners are `CloudSafeScreens.kt` (7), `CloudSettingsPage.kt` (5), `CloudBrowse.kt` (4), `HubScreen.kt` (3).

| Type | Examples (titles as written in code) | Today | Proposed pattern |
|---|---|---|---|
| **Destructive confirmation** | "Sign out?", "Delete this?", "Delete this picture?", "Delete the Safe?", "Delete this phone's backups?", "Forget the key?", "Forget albums?", "Remove …?", "Disconnect …?", "Stop sharing your screen?", "Start over with a new cloud?", "Free up …?" | Title + note + right-aligned row: *Cancel* (Quiet, × icon) · *Action* (Danger) | **Confirm sheet** (§9.2), destructive variant |
| **Neutral confirmation** | "Save copies to the phone?", "Move … to …?", "Open in another app?", "Bring back …?", "Change the app icon with day and night?", "Restore the default icon?" | same row | Confirm sheet, neutral variant |
| **Input** | "New folder", "New 6-digit PIN", "Custom path", "Download at", "Add … to the Safe", "Your country" | field(s) + row | **Form sheet**: title, fields, full-width primary, keyboard-aware |
| **Picker** | "Playback", "Audio and subtitles", `GlassSelect` options | rows with Cyan check | **Choice sheet**: radio rows 56 dp, tap = choose and close (no "Done") |
| **Info / education** | "About the Safe", "It's on this phone", "Before you connect", "Keep PRISM connected", "Privacy policy", "Details", "Diagnostics" | text + Done | **Info sheet**: illustration 64 optional, title, body ≤ 3 short paragraphs, one primary "Got it" |
| **Progress** | "Checking your cloud…" | spinner + text | **Progress sheet**: progress + Cancel; never undismissable without Cancel |
| **Share/QR** | "Pair a device", "Scan to open" | QR + text | QR sheet: QR on white card, code in mono, Copy |
| **Account** | "You" | cards | Replaced by Settings (§7.5) |
| **Menus** | `GlassMenu` (overflow) | 52 dp pill rows, `alignment`/`bottom` params unused | **Action menu sheet** below 600 dp; anchored popup ≥ 600 dp. Rows 52 dp, icon 20 + label, destructive last in `error` |

### 9.2 Standard sheet anatomy

```
        ───── (handle 36×4, textDisabled, 8 dp from top)
 ┌──────────────────────────────────────────────┐  bgElevated, r.xl 28, 16 dp from screen edges
 │ [icon 40 in 56 circle]  (only for destructive/info)│  error-subtle circle for destructive
 │ Delete the Safe?                    titleMedium 20 │  left-aligned (centred if icon is centred)
 │ All 42 files in the Safe will be removed from      │  body 15, textSecondary, ≤ 3 lines
 │ your Telegram. This can't be undone.               │
 │                                                    │
 │ [         Delete Safe  (Destructive filled L)    ] │  full width, 52 dp
 │ [               Cancel  (Tertiary L)             ] │  full width, no icon
 └──────────────────────────────────────────────┘
 24 dp + navigation-bar inset below
```

Rules:
1. **Title is a question for confirmations**, statement for info. Name the object and the count ("Delete 3 videos?").
2. **Body says the consequence**, not the action again.
3. Confirm label repeats the verb + object ("Delete Safe", "Sign out"), never "OK"/"Yes".
4. Destructive confirm: filled `error` + white label; neutral confirm: Primary; Cancel: Tertiary, **no icon**.
5. Stacked full-width (primary on top) on phones; side by side (Cancel left, confirm right, equal widths) only in landscape/tablet.
6. Scrim tap and Back = Cancel, except during an irreversible process (progress sheet).
7. Type-to-confirm ("type DELETE") only for losing the Safe or the whole cloud: these are irreversible and large.
8. Focus moves to the sheet title on open (TalkBack), and back to the triggering element on close.

### 9.3 Component inventory (current) **[Measured][Code]**

| Component | File | Uses / files | Purpose | Inconsistency found | Change | Shared? |
|---|---|---|---|---|---|---|
| `GlassButton` | `design/Controls.kt:216` | 278 / 36 | All buttons | 13 sp label, `s+2` padding, 6 kinds incl. Link (marker highlight) and Chip; icons on nearly every button (incl. Cancel); content-sized vs full-width chosen per screen | `PrismButton` §6.7.1; icons only when they add meaning; width rules | Yes |
| `GlassIconButton` | `Controls.kt:301` | 29 / 17 | Icon actions | 48 dp but tints vary (`Muted`, `Cyan`, ink) | Icon button spec; tint `textSecondary`, active `accent` | Yes |
| `PlainIconButton` | `Controls.kt:340` | 7 / 5 | Field trailing icons | ok | Keep, rename `FieldIconButton` | Yes |
| `GlassFab` | `Controls.kt:322` | 1 / 1 site | Share › Receive "+" | Only FAB; meaning unclear | Remove there; keep component for Cloud "Add" | Yes |
| `GlassField` | `Controls.kt:424` | 28 / 14 | Inputs | No focus state; caption label 11 sp; placeholder `faint` | §6.7.2 | Yes |
| `GlassSegmented` | `Controls.kt:514` | 13 / 10 | Mode switches | 44 dp; up to 5 segments (Download) | 48 dp, ≤ 4 segments | Yes |
| `GlassChoiceChip` | `Controls.kt:613` | 20 / 10 | Filters, multi-select | 36 dp min, no 48 touch | §6.7.5 | Yes |
| `GlassSelect` | `Controls.kt:648` | 18 / 7 | Option pickers | Glass-on-white invisible in Light; caption label | Settings row / field-select §6.7.6 | Yes |
| `GlassToggle` / `ToggleRow` | `Controls.kt:355, 401` | 3 + 18 | Switches | Off track 1.2:1; bloom + stretch | §6.7.3 | Yes |
| `GlassSlider` | `Controls.kt:745` | 1 | Player/brightness | — | Track `borderControl`, thumb 20 dp | Yes |
| `GlassProgress` | `Controls.kt:707` | 26 / 17 | Progress | 6 dp; indeterminate 1.4 s shimmer | §6.7.7 (4 dp, sheen) | Yes |
| `GlassPanel` | `Controls.kt:93` | 18 / 11 | Generic card | Glass/frosted by theme | One `PrismCard` | Yes |
| `SectionCard` / `SectionHeader` / `SectionLabel` | `design/Sections.kt` | 31 / 10, 1, 3 | Settings and grouped content | Header press shape `PrismRadius.control / 4` (≈ 250 dp = pill); icon on every header | `SettingsGroup` + `SettingsRow` §6.7.10 | Yes |
| `EmptyState` | `Controls.kt:175` | 38 / 13 | Empty lists | 88 dp circle with looping float animation | §6.7.13 (64 dp, static) | Yes |
| `Note` | `Controls.kt` | 205 / 37 | Explanatory text | `muted` colour fails contrast in Light; overused under titles | `supporting` style in `textTertiary` v2; cut ~40 % of uses (§10.4) | Yes |
| `GlassMenu` / `MenuItem` | `Controls.kt:845` | 3 / 4, 20 items | Overflow menus | `alignment`, `bottom` unused | Action menu sheet §9.1 | Yes |
| `MenuRow` | `Explorer.kt` | 2 / 3 | Explorer menu | Duplicates `GlassMenu` row | Delete; use `MenuItem` | Merge |
| `ExplorerRow` | `Explorer.kt` | 6 / 6 | File/folder rows | Separate cards, r 24, well 48 r 14 | List row §6.7.9 | Merge |
| `PlaceRow` | `Explorer.kt` | 8 / 3 | Places | r 18, 40 dp circle well | List row | Merge |
| `KindTile` | `Explorer.kt` | 3 / 4 | Kind grid | 112 dp; shows "0 · 0 B" | Compact tile, empty text | Yes |
| `SelectionBar` | `Explorer.kt` | 4 / 4 | Multi-select actions | Good | Keep; tokens only | Yes |
| `Tile` (Hub) | `HubScreen.kt:492` | private | Hub tiles | Private one-off | Settings/list row | Merge |
| `LargeTitle` / `PrismPage` / `SubTabs` | `ui/shell/Page.kt` | 37 / 18 | Page frame | Nested pages: 34 sp + 48 dp back circle | `titleLarge` 28 + back in top bar | Yes |
| `PinField`, `CodeBoxes`, `SecretEntry` | `design/` | 4, 1, — | PIN/code entry | Not rendered here | Mono, tnum, 56 dp boxes | Yes |
| `TopBanner` | `design/Banner.kt:72` | — | Incoming notices | Decline red / Accept quiet | Button order §8.7 | Yes |
| `CriticalBadge`, `CountdownButton` | `design/Alerts.kt:50, 77` | — | Red dot; timed button | Countdown ring meaning unclear | Text countdown | Yes |
| `PrismSheet` | `design/Sheet.kt` | ≈ 50 | All dialogs | Right-aligned content-sized actions | §9.2 | Yes |
| Toasts | `design/Toast.kt` | 151 `toast.show`, 36 errors | Feedback | Errors vanish after 3.8 s | §10.3 | Yes |
| Skeletons | `design/Skeleton.kt` | 3 files | Loading | Unused on Queue, Hub, Cloud search | Extend | Yes |

### 9.4 Duplicates to merge

1. `MenuRow` (Explorer) → `MenuItem`.
2. `ExplorerRow`, `PlaceRow`, Hub `Tile`, Cloud entry rows, playlist rows, transfer lines → one `PrismListItem` with slots (`leading`, `title`, `supporting`, `trailing`, `selected`, `onClick`, `onLongClick`).
3. `GlassPanel` + `SectionCard` + `sectionSurface` → `PrismCard` (+ `SettingsGroup` built on it).
4. ButtonKind `Quiet` + `Link` → `Tertiary` (variant `link = true` for inline text links).

---

## 10. Interaction and UX improvements

### 10.1 Key user journeys

| # | Journey | Today (steps) | Friction | Proposed (steps) |
|---|---|---|---|---|
| J1 | Download a video shared from another app | Share → PRISM opens Download with the link → (maybe pick Video tab) → Analyze → pick Video/Audio again → quality → Queue download | Double choice; content-sized buttons; no confirmation where it went | Share → Download page already analyzing → Download (Primary L) → snackbar "Downloading · View" |
| J2 | Download a playlist | Pick *Playlist* tab → paste → Analyze → check items with ✓/+ → Queue N | Must know it's a playlist; ✓/+ chips | Paste → Analyze (detects playlist) → Select all/some (check circles) → Download N |
| J3 | Send a file to a nearby phone | Long-press logo → Hub side → Hub tab → Start → Share tab → Send → pick → pick device | Hidden side switch; Start buried | Hub tab → (Turn on Hub if off, inline) → Share → Choose files → device |
| J4 | Receive files | Notice appears (Decline red / Accept quiet) | Visual weight reversed | Notice with Accept primary; progress in activity pill |
| J5 | Open the cloud on a new phone | Cloud side → sign in (phone, code, 2FA) → unlock with passphrase | Unlock card has 4 button styles | Same steps, unlock layout §8.10 |
| J6 | Free up storage | Files side (long-press) → Clean → Large/Duplicates → select → delete | Hidden side; confirm buttons right-aligned | Files tab → Storage card "Clean up" → select → sticky "Delete 1.2 GB" → confirm sheet |
| J7 | Change theme | Top bar switch (mode) or You → theme gallery (themes) or Style (motion/icons/bar) | 3 places, 960 combinations | Settings › Appearance, one page, live preview |
| J8 | Find a setting (e.g. player memory) | Guess which side's Settings → Files › Settings | Wrong side | Settings › Media › Player; Settings search (optional, later) |
| J9 | Retry a failed download | Queue → card → Retry (history icon, Primary) | Icon wrong; failure reason small | Queue › FAILED group → row Retry chip; reason visible |
| J10 | Lock and unlock the Safe | Cloud home → Safe card → passphrase/fingerprint | Safe card colour is off-palette | Safe row "Locked" → unlock sheet → strip "Safe is open · Lock" |

### 10.2 Micro-interactions (keep / change, with timing)

| Interaction | Today **[Code]** | Proposed |
|---|---|---|
| Button press | Scale + haptic tick, `tapPulse`/`tapPop` | Scale 0.97, `spring.press`, overlay 8 % in 100 ms; haptic `CONTEXT_CLICK` on primary only |
| Toggle | Liquid stretch + bloom | Knob slide 220 ms `spring.indicator`, track colour 150 ms; haptic `TOGGLE_ON/OFF` (API 34+) or `CLOCK_TICK` |
| Segmented / tab indicator | Sliding pill with spring | Keep; `spring.indicator`; haptic on change |
| Page change | 56 dp slide + fade | Keep: 320 ms in / 256 ms out |
| Sheet | Spring up, drag to close | Keep; `spring.sheet`; scrim 0 → 40 % (Light) / 60 % (Dark) in 220 ms |
| Success | Drawn check + prismatic sweep | Keep (brand moment), ≤ 900 ms, once per action |
| Failure | Red shimmer | Replace with error icon + text; haptic `REJECT`; no shimmer |
| Empty state | Floating icon loop | Static |
| Top bar hint | Pulse | Remove |
| Fly-to-tab (`FlyFx`: an icon flies to the tab or logo where the item went, e.g. uploads to *Backup*) | Present **[Code]** `design/Feedback.kt`, `FilesScreen.kt:491–497`, `CloudSafeScreens.kt:346` | Keep (it explains where the item went) and also use it for "added to the queue"; ≤ 420 ms; skip on reduced motion |
| Pull/overscroll | `PrismOverscroll` stretch | Keep Android 12+ stretch only |
| Progress | Glide + rolling digits | Keep; rolling digits tnum |

### 10.3 Feedback rules

| Situation | Today | Rule |
|---|---|---|
| Action succeeded, result visible | Toast | **No toast** (the change is the feedback) |
| Action succeeded, result elsewhere | Toast | Snackbar with **View** action, 6 s |
| Reversible destructive action | Confirm sheet | **No confirm**; do it and show **Undo** snackbar 6 s (remove from queue, remove clipboard item, remove from album) |
| Irreversible destructive action | Confirm sheet | Confirm sheet §9.2 |
| Validation error | Toast or inline | **Inline** under the field, stays until fixed |
| Operation error (network, disk) | Toast 3.8 s (36 error toasts) | Inline error state on the screen **or** persistent snackbar with Retry until dismissed |
| Background completion | Notification + notice | Keep; tapping opens the result |
| Long operation | Progress in card | Progress + text + cancel; notification if it continues in background |

### 10.4 Wording audit (typography and copy)

Rules: sentence case; verbs on buttons; same word for the same action; numbers as digits; no "please"; ≤ 1 line of supporting text under a title.

| Current | Where | Proposed | Why |
|---|---|---|---|
| "Retry" ×2 / "Try again" ×4 | Queue, Backup, errors | **Try again** everywhere (buttons); "Retry all" → **Try all again** | One word per action |
| "Remove" ×4 / "Delete" ×9 | Clipboard, albums, files | **Delete** = gone from the device/cloud; **Remove** = taken out of a list, file stays | Two meanings, two words, used consistently |
| "Stop" ×7 / "End" ×2 | Hub, broadcast | **Stop** for Hub/sharing; **End broadcast** for broadcast only | Clear scope |
| "Done" ×12 / "Close" | sheets | **Done** after a task; **Close** for info | — |
| "Audio & subtitles" / "Audio and subtitles" | Player | **Audio and subtitles** | Consistency |
| "Picture in picture" / "Pop out" | Player | **Picture-in-picture** (menu), "Pop out" (icon label) | — |
| "NOW PLAYING" (caps, 1.6 tracking) | Player/mini player | **Now playing** (`overline` style if a label is kept) | Sentence case |
| "Queue download" | Download | **Download** (+ size) | The queue is the mechanism, not the goal |
| "Queue N items" | Playlist | **Download N videos** | Same |
| "Analyze" | Download | **Analyze link** (button) · "Analyzing…" | Clear object |
| "Hold to switch" | Side button | (removed with Option A) / "Switch side" | — |
| "App settings" (You button label) | Top bar | **Account and settings** | Matches what opens |
| "Keep" / "Keep going" with ✓ | Hub, Broadcast | **Keep sharing** / **Keep broadcasting**, no icon | Verb + object |
| "Start" | Hub card | **Turn on Hub** | Says what starts |
| "Day, Night or Auto: the switch at the top right." | Theme gallery | (removed; Mode is on the same page) | — |
| "0 · 0 B" | Kind tiles | **Empty** | Meaningful |
| "Sign out of Telegram" (× icon, red pill) | Cloud | **Sign out of Telegram** as destructive row, no icon | — |

### 10.5 Edge cases to design

| Case | Screens | What to show |
|---|---|---|
| No network | Download, Cloud, Hub remote | Inline banner (warning icon + "You're offline. Downloads will start when you're back.") — not a toast |
| Not on Wi-Fi | Hub | Card "Hub needs Wi-Fi or a hotspot" + "Open Wi-Fi settings" Secondary |
| Permission denied (storage, notifications, camera) | Files, Hub, QR | Explanation card + "Allow" Primary; if permanently denied, "Open settings" |
| Disk full | Download, Cloud download | Error row with size needed + "Free up space" → Files › Clean |
| Very long names | Rows, notices | Middle ellipsis for files; 2 lines for titles |
| Huge numbers | Cloud, Files | Abbreviate (1.2 K files, 1.5 GB), tnum |
| RTL / long translations | All | Use `start/end`, test with pseudo-locale (**[Assumption]** English-only today) |
| Large font (200 %) | All | Rows grow; no fixed heights on text containers; tab labels may hide (icons stay) |
| Landscape / tablet / foldable | All | Max content width 640 dp centred; sheets as right panel (exists) |
| First run (empty everything) | All tabs | Each empty state has one action that starts the journey |
| Locked Safe after timeout | Cloud | Strip changes to "Safe locked" + unlock button, open files close |

---

## 11. Accessibility and Android usability

| ID | Finding | Evidence | Fix | WCAG |
|---|---|---|---|---|
| A11Y-1 | `muted` text below 4.5:1 in Light (card 4.36, page 3.86) and on the page in Matcha, Zest, Pitlane, Gallery | §5.2 **[Measured]** | v2 `textTertiary` §5.5; theme fixes §5.3 | 1.4.3 |
| A11Y-2 | Control boundaries ~1.2:1 (toggle off, slider track, segmented track, field border) | §5.2 **[Measured]** | `borderControl` ≥ 3:1 | 1.4.11 |
| A11Y-3 | Touch targets below 48 dp: top-bar switch 44 (`AppChrome.kt:472`), theme keys 40 (`:499`), You button 44 (`:509`), hub pill 36 (`:565`), speed button 44 (`PlayerUi.kt:1296`), segmented 44 (`Controls.kt:534`), choice chip 36 (`Controls.kt:620`) | **[Code]** | 48 dp touch for all; visual can be smaller | 2.5.8 (AA 24 px min; Android 48 dp guideline) |
| A11Y-4 | Fields have no visible focus state | `Controls.kt:424` **[Code]** | 2 dp focus border | 2.4.7 |
| A11Y-5 | Side switching only by long-press | `AppChrome.kt` **[Code]** | Visible tabs (Option A); or add `onLongClickLabel` and a tap path | 2.1.1 |
| A11Y-6 | Status by colour alone (green/amber/red text lines) | `beta67-status-*.png` **[Render]** | Icon + text | 1.4.1 |
| A11Y-7 | Text sizes 11 sp (caption) used for status and labels | `Type.kt` **[Code]** | Minimum 12 sp | 1.4.4 (best practice) |
| A11Y-8 | Errors as 3.8 s toasts | `Toast.kt:188` **[Code]** | Inline + `LiveRegionMode.Polite`; persistent | 2.2.1, 4.1.3 |
| A11Y-9 | Decorative motion loops (empty states, hint pulse, silk) | **[Code]** | Remove; reduced motion already respected | 2.3.3 (AAA), comfort |
| A11Y-10 | You button label "App settings" ≠ sheet "You" | **[Code]** | Same name | 2.5.3 |
| A11Y-11 | Selected chips use `Role.Checkbox` — fine; playlist ✓/+ text is read literally | `DownloadScreen.kt:279` **[Code]** | Real checkbox semantics with `toggleableState` | 4.1.2 |
| A11Y-12 | Inactive tab icons nearly invisible in some night themes (Velvet, Indigo) | `themes-*.png` **[Render]** | Inactive = `textTertiary` ≥ 4.5:1 + label | 1.4.11 |
| A11Y-13 | Hub web light-mode warning unreadable | `hub-*.png` **[Render]** | Token-based colours | 1.4.3 |
| A11Y-14 | Screen-reader order and heading semantics not verified on device | — **[Assumption]** | TalkBack pass per screen (§17) | 1.3.1, 2.4.6 |

---

## 12. Design consistency cross-check

| Property | Current variation **[Measured]** | Proposed standard |
|---|---|---|
| Corner radii | 12 raw values (8, 10, 12, 13, 14, 16, 18, 20, 22, 24, 28, 30) + tokens 24/28/999; `PrismRadius.sheet` 32 (share-sheet cards), `SHEET_RADIUS` 28 (*Corrected*) | 6 tokens: 6 · 10 · 14 · 20 · 28 · full |
| Icon sizes | 16 different | 6 tokens: 14 · 16 · 20 · 24 · 32 · 40 |
| Icon style | Stroke (9 widths 1.25–2.1) + solid in the default set; 6 user styles | Phosphor Regular + Fill for active |
| Spacing | 429 raw dp vs 379 token uses in screens; `s + 2.dp` | Tokens only; lint rule |
| Button heights | 48 (GlassButton), 44 (segmented), 36 (chips), 56 (FAB), 52 (menu rows) | L 52 · M 44/48 touch · S 32/48 touch · FAB 56 |
| Button widths | Content-sized vs full-width for the same action | §6.7.1 rules |
| Button label size | 13 sp | 15 sp (L/M), 13 sp (S) |
| Primary per view | Up to 3 (Hub card) | 1 |
| Destructive style | Red pill, red tonal, red text, × icon | Destructive row / destructive filled in confirm only |
| Cancel style | Quiet + × icon | Tertiary, no icon |
| Dialog actions | Right-aligned, content-sized | Stacked full-width |
| Page title | 32–48 sp by theme, caps in 6 themes | 28 sp, sentence case |
| Text colours | ink, secondary, muted, faint + alphas | 4 text roles |
| List rows | 6 row components, cards per row | 1 list item, grouped |
| Empty states | 88 dp floating circle | 64 dp static |
| Error feedback | Toast / inline / coloured text | Inline or persistent |
| Fonts | Geist + 26 theme families | Geist (+ mono) |
| Motion | 5 kinds | 1 |
| Tab bar | Glass / Meniscus | One floating bar |
| Settings | 4 tabs + You + Style + gallery + top-bar switch | One Settings |

---

## 13. Priority matrix

Priority = user impact × how many screens it touches ÷ effort, with dependencies first.

| Priority | Meaning | Items |
|---|---|---|
| **P0** | Blocks a premium result or fails accessibility basics; do first | Token architecture and v2 palettes (TOK-1…8); contrast fixes (THM-1…6); theme strategy decision (D1/D2); type scale (TYP-1…4); effects budget (FX-1, FX-2); navigation decision (D3) |
| **P1** | Visible on every screen; large perceived-quality gain | Buttons (BTN-*), fields/toggles/segmented/chips (CMP-*), list rows (LST-*), icons (ICN-*), sheets (DLG-*), feedback (FB-*), Download (DL-*), settings consolidation (SET-*), touch targets (A11Y-3) |
| **P2** | Screen-level polish | Queue, Library, Hub, Broadcast, Cloud, Files, Player screens; wording (TXT-*); empty states; skeletons |
| **P3** | Nice to have | Settings search, accent picker extras, Hub web token export, tour rewrite, motion fine-tuning |

```
            high impact
                 │  TOK  THM  NAV        DL   BTN
                 │  TYP  FX              LST  DLG
                 │                       ICN  FB
   low effort ───┼─────────────────────────────── high effort
                 │  TXT  A11Y-3          HUB  CLD
                 │  EMP                  FIL  PLY
            low impact
```

---

## 14. Detailed change register

Each row is a **separate** issue. Labels: C = confirmed in code, R = seen in a render, M = measured, J = judgment, A = assumption, D = needs the owner's decision. Verification says how to prove the change is done.

### 14.1 Tokens and themes

| ID | Screen / component | Element | Current problem | Proposed change | Reasoning | Pri | Depends on | Verification |
|---|---|---|---|---|---|---|---|---|
| TOK-1 | `design/Tokens.kt` | `PrismPalette` | Hue roles (`blue`, `violet`, `green`, `orange`, `rose`) used for meaning (C) | Semantic roles §5.4; hue roles become a fixed categorical set | Meaning must survive theme changes | P0 | — | Grep: no screen reads `.blue/.violet/.green/.orange/.rose` |
| TOK-2 | `Tokens.kt` | Legacy aliases `White/Black/Silver/Cyan/Mint` | Names contradict values (C) | Deprecate with `@Deprecated(ReplaceWith(…))`, migrate, delete | Readable code prevents misuse | P0 | TOK-1 | No uses left; build passes |
| TOK-3 | `Tokens.kt` | Missing `borderControl` | Off states ~1.2:1 (M) | Add role; ≥ 3:1 per theme | WCAG 1.4.11 | P0 | TOK-1 | Contrast test (new `TokenContrastTest`) |
| TOK-4 | `Tokens.kt` | Missing `textDisabled`, `borderFocus`, `scrim`, `bgInverse`, `accentSubtle`, `onStatus` | Screens use ad-hoc alphas (C) | Add roles | One source of truth | P0 | TOK-1 | Grep for `.copy(alpha =` in screens falls by > 70 % |
| TOK-5 | `Tokens.kt` | `PrismSpace` | No 24/32/48; `xxl` = 28 (C) | Scale §6.2 | Rhythm on an 8 dp grid | P0 | — | Raw dp count in screens (now 429) trends to < 60 |
| TOK-6 | `Tokens.kt` | `PrismRadius` | 12 raw radii; `sheet` 32 unused (C/M) | 6 tokens §6.3 | Consistent shape language | P0 | — | Grep `RoundedCornerShape(\d` in screens = 0 |
| TOK-7 | new `PrismIconSize` | Icon sizes | 16 sizes (M) | 6 tokens §6.5 | Visual rhythm | P0 | — | Grep `.size(\d+.dp)` on `Icon` = tokens only |
| TOK-8 | new `PrismElevation` | Shadows | `shadow(14.dp)`, `2.dp`, `6f` ad hoc (C) | 4 levels §6.4 | Consistent depth | P1 | — | Grep `shadow(` only in `design/` |
| THM-1 | Light | `muted` | 4.36 card / 3.86 page (M) | `#6A6964` (5.50/4.87) | WCAG 1.4.3 | P0 | TOK-1 | `TokenContrastTest` |
| THM-2 | Matcha | `muted`, `accent` | 4.23 page; accent 2.71 (M) | muted `#536457`, accent `#D6177E`, `onAccent` white | Contrast | P0 | D2 | Test |
| THM-3 | Gallery | `muted` | 3.95 page (M) | `#3F5B49` | Contrast | P0 | D2 | Test |
| THM-4 | Zest, Pitlane, Murano, Crema | Whole palette | Saturated page colours; failures (M/R) | Retire (D2), map keys to Light | Poster palettes don't suit list-heavy UI | P0 | D2 | `PrismLooks.retired` maps; Rc19Test updated |
| THM-5 | Velvet, Indigo, Cognac, Aurora | Fonts, hero | Italic/serif titles; inverted cream hero (R/C) | Retire or colour-only (D2) | Identity | P0 | D1, D2 | Renders |
| THM-6 | All themes | `ThemeType` | 26 font families, caps in 6 themes (C) | Geist for all (D1) | One identity | P0 | D1 | `Type.kt` has one family + mono |
| THM-7 | Appearance | Accent picker | None (C) | 6 verified accents §5.6 | Personalisation without breaking identity | P2 | D1 | Contrast test per accent |
| THM-8 | Hero roles | `hero/heroRaised/onHero` | Gold/cream/plum per theme (C) | `bgInverse` used only for snackbar; hero cards use `bgCard` | Surface hierarchy | P1 | TOK-1 | Renders Cloud home all themes |
| FX-1 | `Textures.kt` | Paper texture | On by default; blotchy (R) | Off by default; opt-in (D5) | Clarity, contrast | P0 | D5 | Light renders show flat paper |
| FX-2 | `Silk.kt` | Moving glows | Decorative motion (C) | Remove | Standard §5: no idle motion | P0 | — | No `Silk` call in screens |
| FX-3 | `Glass.kt`, `FrostedField` | Frosted cards | See-through content cards (C) | Glass only for floating chrome | Readability | P1 | D1 | Renders |
| FX-4 | `ScrollEdge.kt` | Edge blur | 4 blurred copies (C) | Solid strip + hairline | Cost and clarity | P2 | — | Frame stats |
| FX-5 | `PrismFx.kt` | Bloom on toggles, feature start | Flourishes on routine actions (C) | Keep success sweep only | One meaningful moment | P1 | — | Toggle has no bloom |

### 14.2 Typography and wording

| ID | Screen / component | Element | Current problem | Proposed change | Reasoning | Pri | Depends on | Verification |
|---|---|---|---|---|---|---|---|---|
| TYP-1 | `design/Type.kt` | Scale | 7 styles; gap 16 → 22 (C) | 13 styles §6.1 | Hierarchy | P0 | — | Type sheet screenshot |
| TYP-2 | `Type.kt` | Caption 11 sp | Below comfortable minimum (C) | 12 sp min | Readability | P0 | TYP-1 | No style < 12 sp except overline 11 caps |
| TYP-3 | `GlassButton` | Label 13 sp | Weak buttons (C) | 15 sp L/M | Hierarchy | P1 | TYP-1 | Button render |
| TYP-4 | `Page.kt` `LargeTitle` | 34 sp −1.4 (32–48 by theme) | Heavy and inconsistent (C) | 28/34 −0.6 | Calm | P0 | TYP-1 | All page renders |
| TYP-5 | Numbers | Sizes, %, times | Proportional figures jitter (A) | `tnum` | Stable numbers | P1 | TYP-1 | Progress render while changing |
| TYP-6 | Rows / notices | File names | Wrap mid-word (R) | Middle ellipsis, 2 lines max | Scannability | P1 | LST-1 | `beta55-incoming` re-render |
| TXT-1 | Queue, Share, Backup | Retry / Try again | Two words (C) | "Try again" | Consistency | P2 | — | Grep |
| TXT-2 | Library, Clipboard, Albums | Remove / Delete | Mixed meanings (C) | §10.4 rule | Clarity | P2 | — | Grep + review |
| TXT-3 | Hub, Broadcast | Stop / End | Mixed (C) | §10.4 | Clarity | P2 | — | Grep |
| TXT-4 | Player | "Audio & subtitles" | Two spellings (C) | "Audio and subtitles" | Consistency | P2 | — | Grep |
| TXT-5 | Player | "Picture in picture" / "Pop out" | Two names (C) | "Picture-in-picture" | Consistency | P2 | — | Grep |
| TXT-6 | Player | "NOW PLAYING" | Only caps label (C) | "Now playing" | Sentence case | P3 | — | Grep |
| TXT-7 | Download | "Queue download", "Queue N items" | Names the mechanism (C) | "Download · size", "Download N videos" | Goal language | P2 | DL-* | Render |
| TXT-8 | Top bar | You button label "App settings" | ≠ "You" (C) | "Account and settings" | 2.5.3 | P1 | NAV-* | TalkBack |
| TXT-9 | Kind tiles | "0 · 0 B" | Noise (R) | "Empty" | Meaning | P2 | — | Render |
| TXT-10 | Page summaries (`Note` under titles) | 205 `Note` uses | Explains what the title says (C/J) | Cut ~40 %; ≤ 1 line | Calm pages | P2 | — | Count of `Note(` |

### 14.3 Navigation and settings

| ID | Screen / component | Element | Current problem | Proposed change | Reasoning | Pri | Depends on | Verification |
|---|---|---|---|---|---|---|---|---|
| NAV-1 | `AppChrome.kt` `SideButton` | Side switching | Long-press only (C) | Option A bottom bar or Option B tap menu | Discoverability, 2.1.1 | P0 | D3 | Usability: 5 new users find Cloud without help |
| NAV-2 | `Destination.kt` | Two "Files" | Cloud tab "Files" + Files side (C) | Under Option A fine; under B rename Cloud tab "Browse" | Ambiguity | P1 | D3 | Review |
| NAV-3 | `Destination.kt` | Settings tabs ×4 | Settings scattered (C) | One Settings §7.5 | Findability | P1 | D3 | Every setting reachable from Settings root ≤ 2 taps |
| NAV-4 | `Destination.kt` | Search tabs ×2 | Tab slots used by a function (C) | Search field on lists | Tab economy | P1 | D3 | Render |
| NAV-5 | Top bar | 5 items | Crowded; < 48 dp (C) | Max 2 + activity pill | Calm, 2.5.8 | P1 | NAV-1 | Render; touch sizes |
| NAV-6 | `ThemeSwitch` | Day/Night/Auto in bar | Rare action, prime spot (C) | Settings › Appearance (+ avatar long-press) | Priorities | P1 | D4 | Render |
| NAV-7 | Hub pill + transfer ring | Two status items | Separate (C) | One activity pill | Simplicity | P2 | NAV-5 | Render |
| NAV-8 | `PrismShell.kt` | Back to Media | Surprising (C) | §7.6 | Predictability | P2 | D3 | Instrumented back test |
| NAV-9 | Files side | 5 tabs | Cramped (C) | 3 sub-tabs | Fit | P1 | D3 | Render |
| NAV-10 | Hub tab name | "Hub" inside Hub | Same name side and tab (C) | "Devices" | Clarity | P2 | D3 | Review |
| SET-1 | `FilesScreen.kt:≈1406` | Player memory | In Files › Settings (C) | Settings › Media › Player | Findability | P1 | NAV-3 | Review |
| SET-2 | `SettingsScreen.kt` | Settings as buttons | "Change folder" etc. (C) | `SettingsRow` with value | Pattern | P1 | CMP-8 | Render |
| SET-3 | `SettingsScreen.kt` | 2 × 2 `GlassSelect` grid | Unreadable in Light (R) | Rows + sheets | Readability | P1 | CMP-6 | Render |
| SET-4 | `CloudSettingsPage.kt` | Stacked red buttons | Alarming (C) | Destructive rows at group end | Calm | P1 | CMP-8 | Render |
| SET-5 | `StylePicker.kt` | Motion/Icons/Bar overrides | 960 combinations (C) | Retire (D6–D8) | Identity | P1 | D6–D8 | Style.kt keys mapped to defaults |
| SET-6 | `ThemeGallery.kt` | "Aa" previews in theme fonts | Previews fonts (R) | Colour swatch cards | Choose colour | P2 | D1 | Render |

### 14.4 Components

| ID | Screen / component | Element | Current problem | Proposed change | Reasoning | Pri | Depends on | Verification |
|---|---|---|---|---|---|---|---|---|
| BTN-1 | `GlassButton` | Sizes | One size + padding `s+2` (C) | L 52 / M 44(48) / S 32(48) | Hierarchy | P1 | TOK-5 | Button sheet render |
| BTN-2 | `GlassButton` | Kinds | Quiet + Link + marker highlight (C/R) | Tertiary (+ link variant), no marker | Fewer styles | P1 | — | Grep `ButtonKind.Link` = 0 |
| BTN-3 | `GlassButton` | Icons on Cancel/Keep/Sign out | × and ✓ misuse (C) | No icon on Cancel/Keep; meaningful icons only | Icon meaning | P1 | ICN-3 | Grep `"Cancel".*ic_close` = 0 |
| BTN-4 | `GlassButton` | Disabled look | Grey fill looks like another kind (R) | 38 % opacity of same kind | Recognition | P1 | — | Render disabled state |
| BTN-5 | `GlassButton` | Loading | Label text changes ("Analyzing…") width jumps (C) | Spinner, width locked | Stability | P1 | — | Render |
| BTN-6 | All screens | Primary per view | Up to 3 (R) | 1 | Hierarchy | P1 | BTN-1 | Review checklist |
| BTN-7 | Flows | Width of main action | Content-sized vs full (C) | Full-width L in flows | Thumb reach, consistency | P1 | BTN-1 | Render |
| CMP-1 | `GlassField` | Focus | None (C) | 2 dp focus border | 2.4.7 | P1 | TOK-4 | Render focused |
| CMP-2 | `GlassField` | Label | 11 sp caption muted (C) | 13 sp `label` secondary | Readability | P1 | TYP-1 | Render |
| CMP-3 | `GlassField` | Placeholder | `faint` 2.5:1 (M) | `textTertiary` | Contrast | P1 | THM-1 | Contrast test |
| CMP-4 | `GlassToggle` | Off state | Invisible track (M) | Border 1.5 dp `borderControl` | 1.4.11 | P0 | TOK-3 | Render off |
| CMP-5 | `GlassSegmented` | Height 44, 5 segments (C) | Small; crowded | 48 dp; ≤ 4 | 2.5.8 | P1 | — | Render |
| CMP-6 | `GlassSelect` | Glass on white (R) | Unreadable | Settings row / field-select | Readability | P1 | CMP-8 | Render Light |
| CMP-7 | `GlassChoiceChip` | 36 dp (C) | Small touch | 32 visual / 48 touch | 2.5.8 | P1 | — | Layout bounds test |
| CMP-8 | new `SettingsRow`/`SettingsGroup` | — | Missing (C) | §6.7.10 | Pattern | P1 | TOK-* | Component screenshot |
| CMP-9 | `EmptyState` | 88 dp floating loop (C) | Idle motion | 64 dp static | Calm | P2 | — | Render, no infinite transition |
| CMP-10 | `GlassProgress` | 6 dp, shimmer (C) | Heavy | 4 dp + sheen | Refinement | P2 | — | Render |
| CMP-11 | `GlassMenu` | Unused `alignment`/`bottom` params (C) | Dead API | Remove or use | Cleanliness | P3 | — | Build |
| CMP-12 | `GlassTabBar` | Inactive icon-only (R) | Ambiguous glyphs | Icon + label | Recognition | P1 | ICN-* | Render |
| CMP-13 | `MeniscusTabBar.kt` | Second bar kind (C) | Variant cost | Retire (D8) | Identity | P2 | D8 | Style key mapped |
| CMP-14 | `TopBanner` | Accept/Decline weights (R) | Reversed emphasis | Accept primary right | Expected action first | P1 | BTN-1 | Render notice |
| LST-1 | `Explorer.kt` | `ExplorerRow`, `PlaceRow`, `MenuRow`, Hub `Tile` | 4+ row styles (C) | `PrismListItem` | Consistency | P1 | TOK-* | One row component in screens |
| LST-2 | Lists | One card per row, 16 dp gaps (R) | Heavy | Grouped card with dividers | Density, calm | P1 | LST-1 | Render |
| LST-3 | Selection | Check on icon corner (R) | Small, hidden | Leading 24 dp check circle | Clarity | P1 | LST-1 | Render selecting |
| LST-4 | Playlist rows | ✓/+ text, faint unselected (C) | Looks disabled | Check circles; full contrast | Clarity | P1 | LST-1 | Render |
| DLG-1 | `design/Sheet.kt:259` | Actions right-aligned (C) | Small targets far from thumb | Stacked full-width | Reach | P1 | BTN-1 | Render all sheets |
| DLG-2 | Confirmations | Titles/labels vary (C) | Inconsistent | §9.2 copy rules | Clarity | P2 | — | Review list in §9.1 |
| DLG-3 | Reversible deletes | Confirm sheets (C) | Friction | Undo snackbar | Speed | P2 | FB-2 | Review |
| DLG-4 | Pickers | Need "Done" (A) | Extra tap | Tap = select + close | Speed | P2 | — | Review |
| FB-1 | `Toast.kt:188` | Errors auto-hide 3.8 s (C) | Missed errors | Inline or persistent | 2.2.1 | P1 | — | Count of error toasts → 0 |
| FB-2 | Toasts | 151 calls (M) | Over-notification | §10.3 rules | Calm | P2 | FB-1 | Count falls |
| FB-3 | Status text | Coloured paragraphs (R) | Shouting, 1.4.1 | Icon + text | Readability | P1 | TOK-1 | Render |

### 14.5 Icons

| ID | Screen / component | Element | Current problem | Proposed change | Reasoning | Pri | Depends on | Verification |
|---|---|---|---|---|---|---|---|---|
| ICN-1 | `res/drawable/ic_*` | Mixed outline/solid (R/M) | Two families | Phosphor Regular only (+ Fill active) (D6) | Cohesion | P1 | D6 | Contact sheet render |
| ICN-2 | `ic_back10`, `ic_fwd10`, `ic_rotate_lock` | No Phosphor version (C) | Gap | Draw in Phosphor style | Completeness | P1 | ICN-1 | Contact sheet |
| ICN-3 | `ic_close` | Cancel, Sign out, Stop using, Not now (C) | One glyph, many meanings | Map §6.5 | Meaning | P1 | — | Grep |
| ICN-4 | `ic_link` | 20 uses, 7 meanings (C) | Overload | Map §6.5 | Meaning | P1 | — | Grep `ic_link` ≤ 3 (link fields) |
| ICN-5 | `ic_hub` | Wi-Fi glyph for the Hub (C) | Reads "Wi-Fi" | Devices glyph | Meaning | P2 | — | Review |
| ICN-6 | `ic_check` on Keep (C) | `HubScreen.kt:343`, `BroadcastActivity.kt:323` | Wrong signal | No icon | Meaning | P1 | BTN-3 | Grep |
| ICN-7 | Retry icons | `ic_history`, `ic_reset` (C) | Wrong glyphs | `arrow-clockwise` | Meaning | P2 | — | Grep |
| ICN-8 | "Add videos" `ic_play` (`BroadcastActivity.kt:283`) (C) | Wrong glyph | `plus` | Meaning | P2 | — | Grep |
| ICN-9 | Lock in explorer amber (R) | Warning colour as decoration | `textTertiary` | Status meaning | P2 | TOK-1 | Render |
| ICN-10 | Stroke widths 1.25–2.1 (M) | Inconsistent weight | 1.5 everywhere | Cohesion | P1 | ICN-1 | Script check of XML |

### 14.6 Screens

| ID | Screen / component | Element | Current problem | Proposed change | Reasoning | Pri | Depends on | Verification |
|---|---|---|---|---|---|---|---|---|
| DL-1 | Download | 5-way type segmented (C) | Asks what analysis knows | Remove; detect | Fewer decisions | P1 | — | 3-tap journey J1 |
| DL-2 | Download | Video/Audio asked twice (C) | Repetition | Ask once after analysis | Flow | P1 | DL-1 | Review |
| DL-3 | Download | Analyze content-sized (R) | Weak main action | Full-width L, disabled w/o URL | Hierarchy | P1 | BTN-1 | Render |
| DL-4 | Download | Empty lower half (R) | Wasted, feels unfinished | Clipboard suggestion + Recent | Usefulness | P2 | — | Render |
| DL-5 | Download | Analyze icon `ic_link` (C) | Overload | Magnifying glass or none | Meaning | P2 | ICN-4 | Grep |
| DL-6 | Download | Format/Resolution selects side by side, subtitle chips, schedule block (`:308–367`) (C) | Every option visible at once | One settings-row per option (Quality, Subtitles, When) opening a sheet | Progressive disclosure | P2 | CMP-8 | Render |
| DL-7 | Download (playlist) | Two button widths (C) | Inconsistent | Sticky full-width bar | Consistency | P1 | BTN-7 | Render |
| DL-8 | Download (playlist) | Thumb radii 14/10 (C) | Mismatch | `r.s` 10 | Consistency | P3 | TOK-6 | Render |
| Q-1 | Queue | Card per job (C) | Heavy | Grouped rows by state | Scannability | P1 | LST-1 | Render |
| Q-2 | Queue | Cancel/Dismiss same icon (C) | Ambiguity | Pause/Retry + overflow | Meaning | P1 | ICN-3 | Review |
| Q-3 | Queue | Status 11 sp (C) | Small | `supporting` 13 tnum | Readability | P1 | TYP-1 | Render |
| Q-4 | Queue | Retry is Primary inside a list (C) | Many primaries | Retry chip | Hierarchy | P2 | BTN-6 | Render failed |
| LIB-1 | Library | "Play all" primary (C) | Competes with content | Secondary M in audio header | Hierarchy | P2 | BTN-1 | Render |
| LIB-2 | Library | Share `ic_link` (C) | Overload | Share glyph | Meaning | P2 | ICN-4 | Grep |
| HUB-1 | Hub home | Start + Scan QR + Connect all primary (C/R) | 3 primaries | Turn on Hub primary; others secondary | Hierarchy | P1 | BTN-6 | Render |
| HUB-2 | Hub home | Join row "Scan QR code" + "Screenshot" (C) | Two scan sources as equal buttons | "Scan QR" secondary + "From a screenshot" tertiary | Hierarchy | P2 | BTN-1 | Render |
| HUB-3 | Hub | "Browser setup" as marker link (C) | Link style for a navigation | Row "Use from a browser ›" | Pattern | P2 | CMP-8 | Render |
| HUB-4 | Pair sheet | "Keep" ✓ (C) | Meaning | No icon | Meaning | P1 | ICN-6 | Grep |
| HUB-5 | Clipboard | Copy/Open/Remove × n (C) | Button wall | Tap copy, overflow, swipe | Calm | P2 | LST-1 | Render |
| HUB-6 | Share › Receive | "+" FAB (C) | Unclear | Remove | Clarity | P2 | — | Render |
| HUB-7 | Incoming notice | Decline red / Accept quiet (R) | Reversed | Accept primary | Expected action | P1 | CMP-14 | Render |
| BRD-1 | Broadcast | 7 equal buttons (R) | No hierarchy | Transport + 2 secondaries + overflow | Hierarchy | P1 | BTN-* | Render |
| BRD-2 | Broadcast | "Keep going" ✓ (C) | Meaning | No icon | Meaning | P1 | ICN-6 | Grep |
| BRD-3 | Broadcast | "Add videos" `ic_play` (C) | Meaning | `plus` | Meaning | P2 | ICN-8 | Grep |
| CLD-1 | Cloud home | Off-palette indigo Safe card (R) | Breaks palette | Normal row card | Cohesion | P1 | TOK-1 | Render Light |
| CLD-2 | Cloud home | 3 equal tile buttons (R) | No main action | Upload primary + New folder secondary + Sync icon | Hierarchy | P2 | BTN-1 | Render |
| CLD-3 | Cloud home | "0 · 0 B" kinds (R) | Noise | "Empty"/hide | Meaning | P2 | TXT-9 | Render |
| CLD-4 | Cloud home | Username subtitle (R) | Unlabeled | Into avatar/account | Clarity | P3 | NAV-5 | Render |
| CLD-5 | Cloud unlock | 4 button styles (R) | Chaos | §8.10 layout | Hierarchy | P1 | BTN-2 | Render |
| CLD-6 | Cloud sign-out dialog | Cancel and Sign out both × (C) | Meaning | §9.2 | Meaning | P1 | DLG-1 | Render |
| CLD-7 | Cloud explorer | Sort chips + Select + icon row (R) | Cluttered toolbar | Search + sort chip; Select in top bar; FAB | Calm | P1 | LST-1 | Render |
| CLD-8 | Safe | Open/locked state | Not persistent (A) | Strip "Safe is open · Lock" | Security clarity | P2 | — | Render |
| CLD-9 | Login | Countdown ring on button (R) | Meaning hidden | Text "Resend in 0:42" | Clarity | P2 | — | Render |
| FIL-1 | Files browse | Two row styles (C) | Inconsistent | `PrismListItem` | Consistency | P1 | LST-1 | Render |
| FIL-2 | Files | Texture strongest (R) | Stains | FX-1 | Clarity | P0 | FX-1 | Render |
| FIL-3 | Files | Kind tiles 112 dp, "0 · 0 B" (R) | Bulky, noisy | Compact tiles, "Empty" | Density | P2 | TXT-9 | Render |
| FIL-4 | Files albums render | Only active tab visible (R) | Possibly test artefact | Verify on device; fix if real | Navigation | P1 | — | Device check |
| FIL-5 | Clean | Delete flow | Confirm layout (C) | Sticky destructive bar + confirm sheet | Safety | P2 | DLG-1 | Render |
| PLY-1 | `PlayerUi.kt` | 53 raw dp, 14 colours (M) | Untokenised | `PlayerColors` + tokens | Maintainability | P2 | TOK-* | Grep |
| PLY-2 | Player | Speed button 44 dp (`:1296`) (C) | Small | 48 | 2.5.8 | P1 | — | Bounds test |
| PLY-3 | Player | Transport sizes | Mixed (C/A) | 40 / 64 / 40 | Hierarchy | P2 | TOK-7 | Render |
| APP-1 | Appearance | Three entry points (C) | Scattered | One page §8.15 | Findability | P1 | NAV-3 | Review |
| WEB-1 | Hub web | Light warning unreadable (R) | Contrast | Token CSS vars | 1.4.3 | P1 | TOK-1 | Playwright renders (3 sizes) |
| WEB-2 | Hub web | Own colours (C) | Drift | Generated from tokens | One source | P3 | WEB-1 | Diff script |

### 14.7 Accessibility (in addition to §11)

| ID | Screen / component | Element | Current problem | Proposed change | Reasoning | Pri | Depends on | Verification |
|---|---|---|---|---|---|---|---|---|
| A11Y-3a | `AppChrome.kt:472` | Theme switch 44 dp | < 48 | 48 touch | 2.5.8 | P1 | NAV-6 | Bounds test |
| A11Y-3b | `AppChrome.kt:499` | Theme keys 40 dp | < 48 | 48 touch (or removed) | 2.5.8 | P1 | NAV-6 | Bounds test |
| A11Y-3c | `AppChrome.kt:509` | You button 44 dp | < 48 | 48 | 2.5.8 | P1 | — | Bounds test |
| A11Y-3d | `AppChrome.kt:565` | Hub pill 36 dp | < 48 | 48 touch | 2.5.8 | P1 | NAV-7 | Bounds test |
| A11Y-3e | `Controls.kt:534` | Segmented 44 dp | < 48 | 48 | 2.5.8 | P1 | CMP-5 | Bounds test |
| A11Y-3f | `Controls.kt:620` | Chip 36 dp | < 48 | 48 touch | 2.5.8 | P1 | CMP-7 | Bounds test |
| A11Y-3g | `PlayerUi.kt:1296` | Speed 44 dp | < 48 | 48 | 2.5.8 | P1 | PLY-2 | Bounds test |
| A11Y-15 | All | Large font 200 % | Not verified (A) | Test pass | 1.4.4 | P1 | Phase 6 | `fontScale = 2f` screenshots |

---

## 15. Phased implementation roadmap

Follow the phases in order: each one rests on the one before. Each phase is **one batch** in the project's sense (CLAUDE.md: one session per batch, commit each step that compiles and passes tests, update CHANGELOG with **Test this**, the NEXT_SESSION Live log, `docs/SKELETON.md` when files move, and DECISIONS when a real choice is made). Use the `ui-ux-pro-max` and `personal-app-standards` skills and the Pre-Delivery Checklist for each phase.

**Tests that will need updating** (found by search, not run against the changes): 31 test files reference `PrismLooks` (e.g. `Rc19Test.kt:72–73` asserts 8 day and 8 night looks), 8 reference the tab bar kinds/Meniscus (`Rc8Test`, `Rc11Test`, `Rc12Test`, `Rc19Test`, `Beta70/76/78/89Test`), 4 reference textures (`Rc18/19/21/22Test`), `Rc7Test` references Silk, 27 reference `Destination.*`, 13 reference sides navigation (`DestinationTest`, `Rc11Test`, `Rc21Test`, `Rc22Test`, …), `Beta80Test` references `ButtonKind.Link`, `Rc5Test` references `GlassSelect`. Update a test **only** where the behaviour change is intended and recorded in DECISIONS; never delete a test to get green.

### Phase 0 — Decisions and baseline (½ day)

- **What:** Owner answers D1–D8 (§18). Record each as a new N-number in `docs/DECISIONS.md`. Capture a baseline: run the full suite once and keep `app/build/screenshots/` as `baseline/` in the scratchpad (not in git).
- **Why now:** Phases 2, 4, 5 depend on the answers.
- **Files:** `docs/DECISIONS.md`, `docs/NEXT_SESSION.md`.
- **Done when:** every D has an answer and an N-number.

### Phase 1 — Foundations: tokens (P0)

- **What:** TOK-1…8, TYP-1, TYP-2, THM-1 (Light/Dark v2 values §5.5).
- **Why now:** every later phase reads these tokens; doing screens first means doing them twice.
- **Files:** `design/Tokens.kt`, `design/Type.kt`, `design/Theme.kt`, new `design/Elevation.kt` (or inside Tokens), `docs/DESIGN.md` (rewrite tables), `docs/SKELETON.md` (if a file is added).
- **How:**
  1. Add `PrismColorRoles` beside `PrismPalette`; map every theme's palette into roles in `Looks.kt` (one function `PrismPalette.toRoles()` so the themes keep working).
  2. Expose roles through `Prism.colors` (CompositionLocal); keep `PrismColors.*` as deprecated getters that read the new roles.
  3. Add `PrismSpace` new steps, `PrismRadius` new tokens (keep old names deprecated), `PrismIconSize`, `PrismElevation`, `PrismMotionTokens`.
  4. Add the new type styles in `Type.kt`; keep old names as aliases for one release.
  5. New test `TokenContrastTest`: for each look, assert text roles ≥ 4.5:1 on `bgCard` and `bgPage`, `borderControl` ≥ 3:1 on both, accent ≥ 3:1 on `bgCard`.
- **Prerequisites:** Phase 0. **Dependents:** all.
- **Verification:** focused tests (`--tests '*TokenContrast*'`, `*Rc19*`), then the full suite; screenshots almost unchanged except Light muted text.
- **Risks:** subtle colour shifts in every screenshot test that compares pixels → update expected values only for roles that intentionally changed.
- **Complete when:** no new screen code needs a raw colour/size; contrast test passes for every remaining look.

### Phase 2 — Themes (P0)

- **What:** apply D1/D2: retire themes (THM-4/5) via `PrismLooks.retired`, fix the kept ones (THM-2/3), remove per-theme fonts (THM-6), hero → `bgInverse` usage (THM-8), effects budget (FX-1, FX-2, FX-3, FX-5).
- **Files:** `design/Looks.kt`, `design/Type.kt` (fonts), `res/font/` (remove unused font files to save APK size — check `Beta66Test`/`Rc19Test`), `design/Textures.kt`, `design/Silk.kt`, `design/Glass.kt`, `design/PrismFx.kt`, `ThemeGallery.kt`, `AppIcons.kt` (icons per theme: keep only for kept themes).
- **How:** change `PrismLooks.light/dark` lists; add retired keys → Light/Dark; set `ThemeType` to Geist for all; texture default off with a setting; delete Silk calls.
- **Verification:** theme renders (all kept themes × Download, Hub, Cloud home, a sheet); contrast test; APK size compared with rc24.
- **Risks:** users on a retired theme see Light/Dark after updating → show a one-time notice "Your theme was retired; we picked Light. Change in Settings › Appearance."
- **Complete when:** kept themes differ only in colour; renders show flat paper.

### Phase 3 — Core components (P1)

- **What:** BTN-1…7, CMP-1…14, LST-1…4, DLG-1, FB-1, FB-3.
- **Files:** `design/Controls.kt` (split into `Buttons.kt`, `Fields.kt`, `Selection.kt`, `Indicators.kt` if it grows — `Feedback.kt` already exists — and update SKELETON), `design/Sections.kt`, `design/Sheet.kt`, `design/Toast.kt`, `design/GlassTabBar.kt`, `design/Banner.kt`, `Explorer.kt` (row components move to `design/ListItem.kt`).
- **How:** build new components **next to** the old ones (`PrismButton`, `PrismListItem`, `SettingsRow`, `SettingsGroup`, `PrismCard`), give each a screenshot test in Light and Dark with all states (§6.8), then migrate screens one side at a time in Phase 6. Make old components delegate to new ones where the API allows (e.g. `GlassButton(kind=Primary)` → `PrismButton(Primary, M)`), so most screens improve immediately.
- **Verification:** component screenshot sheet (all states × Light/Dark × font scale 1.0/1.3/2.0); bounds test for 48 dp; TalkBack labels unchanged.
- **Complete when:** every state in §6.8 renders; no component below 48 dp touch.

### Phase 4 — Icons (P1)

- **What:** ICN-1…10, D6.
- **Files:** `res/drawable/ic_*.xml` (regenerate from Phosphor Regular via `tools/icons/`), `design/PhosphorIcons.kt`, `design/Style.kt` (icon style choice), call sites in §6.5.
- **How:** produce the contact sheet (as in this audit) before and after; draw the three missing icons; replace overloaded uses per the meaning map.
- **Verification:** contact sheet shows one weight; grep checks in §14.5.

### Phase 5 — Navigation and settings (P0 decision, P1 work)

- **What:** D3 option, NAV-1…10, SET-1…6, APP-1, NAV-6 (D4).
- **Files:** `ui/shell/Destination.kt`, `ui/shell/PrismShell.kt`, `ui/shell/Page.kt`, `AppChrome.kt`, `SidesMenu.kt`, `TabDots.kt` (check), `SettingsScreen.kt`, `CloudSettingsPage.kt`, `FilesScreen.kt` (settings part), `HubScreen.kt` (`HubSettingsPage`), `ThemeGallery.kt`, `StylePicker.kt`, `WelcomeTour.kt`, `docs/SKELETON.md` (sides and links change!).
- **How (Option A):** make `Side` the bottom-bar items; each side's first-level tabs become `SubTabs`; create one `SettingsScreen` with sections that host the existing per-side settings composables (move, don't rewrite, in the first step); keep `Destination.fromRoute` mapping old routes (deep links, notifications, shortcuts) to new ones.
- **Verification:** `DestinationTest` updated; deep links from notifications open the right place; back behaviour §7.6 on device; tour rewritten.
- **Risks:** biggest phase; split into 5a (settings consolidation, works with today's navigation) and 5b (bottom bar).

### Phase 6 — Screens (P1/P2)

Order by traffic: **6a Download** (DL-*), **6b Queue + Library** (Q-*, LIB-*), **6c Hub + Share + Broadcast** (HUB-*, BRD-*), **6d Cloud** (CLD-*), **6e Files** (FIL-*), **6f Player** (PLY-*), **6g Appearance, You/Settings root, lock, privacy, tour**. Each sub-phase: migrate to new components, apply §8 layout, wording (TXT-*), empty/loading/error states, screenshot Light + Dark + one kept theme, TalkBack pass.

### Phase 7 — Dialogs and feedback (P1/P2)

DLG-2…4, FB-2: go through the §9.1 list one by one; reversible deletes → Undo; errors inline. Verification: count `toast.show` with error text → 0; every sheet in §9.1 rendered.

### Phase 8 — Motion and decoration (P2)

§6.6: remove loops, keep the success sweep and fly-to-tab, one motion set (D7), retire Meniscus (D8). Verification: no `infiniteRepeatable` outside progress/loading; reduced-motion renders.

### Phase 9 — Accessibility QA (P1)

§11 and §17: contrast test in CI, bounds test, font scale 200 %, TalkBack and Switch Access walkthrough of J1–J10, landscape.

### Phase 10 — Hub web pages (P2/P3)

WEB-1/2: generate CSS variables from tokens; fix the light warning; test with Playwright at 360 × 800, 328 × 600 DPR 3.9 and 1440 × 900 (CLAUDE.md N-268 rules: rem lengths, Send and pairing visible without scrolling).

---

## 16. Design specifications and visual references

### 16.1 Before → after specs (most important elements)

**Primary button**

| | Current | Proposed |
|---|---|---|
| Size | 48 dp, content width, padding 10 dp, label 13 sp SemiBold, icon 18 | L: 52 dp, full width, label 15 sp SemiBold, icon 20 only if meaningful |
| Colour | `accent` (ink) / `onAccent` | `actionPrimary` / `textOnAction` (same values in Light/Dark) |
| States | press scale; disabled = grey `well` fill | press 0.97 + 8 % overlay; disabled 38 %; loading spinner; focus ring |
| Implementation | `GlassButton(kind = Primary)` | `PrismButton(text, onClick, kind = Primary, size = L, fullWidth = true, loading = …)` |
| Acceptance | — | 52 dp height; label ≥ 15 sp; one per view; TalkBack "Download, button"; disabled reads "dimmed" |

**Settings row**

| | Current | Proposed |
|---|---|---|
| Layout | Section card with header icon + full-width buttons/selects | Group card; rows 56 dp: leading icon well 32 (optional), title 15 sp, value 15 sp `textTertiary`, chevron 20 |
| Behaviour | Button opens a sheet / select opens a sheet | Row tap opens a sheet; toggle rows toggle on whole-row tap |
| Acceptance | — | Rows divided by inset hairlines; ≥ 48 dp; value text ≥ 4.5:1 |

**Toggle (off)**

| | Current | Proposed |
|---|---|---|
| Track | `well` fill, contrast ~1.2:1 | `bgCardMuted` + 1.5 dp `borderControl` (≥ 3:1) |
| Knob | 28 dp | 20 dp off, 26 dp on |
| Motion | stretch + bloom | 220 ms spring slide |

**List (file) row**

| | Current | Proposed |
|---|---|---|
| Container | Each row its own card, r 24, 16 dp gap | Rows in one card r 20, 0 gap, inset dividers |
| Leading | 48 dp well r 14 (files) / 40 dp circle (places) | 40 dp well r 10 for all |
| Text | Title + "37 items · Nov 29, 2026" | Same, `supporting` tnum, middle ellipsis |
| Selection | Small check on icon corner | Leading turns into a 24 dp check circle + `accentSubtle` row |

**Sheet actions**

| | Current | Proposed |
|---|---|---|
| Layout | Row, right-aligned, content-sized: Cancel (× icon) · Action | Stacked full-width: Action (L) on top, Cancel (Tertiary L) under |
| Destructive | Danger button | Filled `error`, white label, verb + object |

### 16.2 Token tables (summary)

| Group | Tokens |
|---|---|
| Colour | §5.4 roles; values §5.5; accents §5.6 |
| Type | §6.1 (13 styles) |
| Space | 0 · 2 · 4 · 8 · 12 · 16 · 20 · 24 · 32 · 40 · 48 · 64; screen margin 20 |
| Radius | 6 · 10 · 14 · 20 · 28 · full |
| Icon | 14 · 16 · 20 · 24 · 32 · 40 |
| Elevation | 0 · 1 · 2 · 3 (§6.4) |
| Motion | 100 · 150 · 220 · 320 ms; 3 springs (§6.6) |
| Touch | 48 dp minimum; 8 dp between targets |

### 16.3 Visual references (what to look at, and why)

Look these up on Mobbin (mobbin.com, Android and iOS flows) and Dribbble; study the **pattern**, don't copy the look.

| Pattern in PRISM | Reference | What to take |
|---|---|---|
| Monochrome UI with one accent | Coinbase app (home, asset detail), Linear mobile | Ink primary, grey hierarchy, colour only for meaning |
| Calm hero number + action row | Coinbase portfolio, RedotPay card home | One big tnum number, 2–3 actions under it with one primary |
| Settings structure | iOS Settings, Revolut profile, Opal settings | Grouped rows, values on the right, destructive at the end |
| Bottom bar with main areas | Revolut, Google Files, Google Photos | 4 labelled tabs, sub-tabs inside |
| Queue / transfers | Google Files transfers, Telegram downloads | Grouped by state, inline progress, row actions |
| Download flow | Any "paste → detect → confirm" flow (e.g. Wise send money) | Detect what you can, ask the minimum, one big button |
| Empty states | Opal, Linear | Small static illustration, one sentence, one action |
| Theme/accent picker | Telegram appearance settings, Opal themes | Live preview, swatches, instant apply |
| Confirmation sheets | iOS action sheets, Coinbase confirm | Stacked full-width, verb + object labels |

(The reference apps were not opened in this session; the descriptions above are general knowledge of their published designs, labelled **[Judgment]**.)

---

## 17. Testing and quality checklist

Run per phase; tick in the CHANGELOG **Test this** section.

**Visual**
- [ ] Light, Dark and each kept theme: Download, Queue, Library, Hub, Share, Broadcast, Cloud home, Cloud explorer, Files browse, Clean, Player, Settings root, Appearance, one confirm sheet, one form sheet, one notice.
- [ ] No raw colours or dp in changed screen files (grep).
- [ ] Radii, icon sizes and spacing are tokens only.
- [ ] One primary per view; destructive actions never primary-styled outside confirm sheets.
- [ ] One icon family at one stroke weight (contact sheet).

**Accessibility**
- [ ] `TokenContrastTest` passes (text 4.5:1, controls 3:1).
- [ ] Every interactive element ≥ 48 × 48 dp (bounds test).
- [ ] Font scale 1.3 and 2.0: nothing clipped; rows grow.
- [ ] TalkBack: J1–J10 complete; every icon button has a label; selection and toggles announce state; errors announced (live region).
- [ ] Switch Access / keyboard: focus ring visible on fields, buttons, rows.
- [ ] Reduced motion: no travel animations; nothing loops.

**Interaction**
- [ ] Back behaviour §7.6 on device.
- [ ] Every reversible delete has Undo; every irreversible one has a confirm sheet with consequence text.
- [ ] Errors stay until fixed or dismissed.
- [ ] Loading shows skeletons that match the layout.
- [ ] Haptics only on primary actions, toggles, segmented changes, errors.

**Devices**
- [ ] 360 × 640 small phone, 411 × 891 (test default), landscape, a tablet/foldable width (content max 640 dp).
- [ ] ColorOS/large-text phone (owner's device class).
- [ ] Hub web pages: 360 × 800, 328 × 600 DPR 3.9, desktop.

**Regression**
- [ ] Focused tests while working; the full suite before each APK (`./gradlew -I tools/cloud/mirror.gradle :app:testDebugUnitTest`), then `:app:lintDebug :app:assembleOptimized`.
- [ ] Deep links (notifications, shortcuts, share targets) land on the right page after navigation changes.
- [ ] Retired theme keys load Light/Dark without crash.

---

## 18. Final recommendations and decisions needed

**Recommendations, in one list:**
1. Decide the theme strategy (D1, D2) — everything visual depends on it.
2. Build the token layer (Phase 1) before touching screens.
3. Make colour quiet: ink actions, grey hierarchy, one accent, status colours only for state; texture and silk off.
4. One type family, one icon family, one motion set, one tab bar.
5. Make the four sides visible (D3) and put all settings in one place.
6. Rebuild buttons, rows, fields, toggles and sheets once in `design/`; let screens inherit.
7. Redesign Download first among screens: it is the front door.
8. Replace vanishing error toasts with inline or persistent feedback.
9. Keep what is already good: Geist, the Light/Dark base colours, sheets, press feedback, haptics, reduced motion, honest wording, the success sweep and fly-to-tab.

**Decisions only the owner can make** **[Decision]**:

| ID | Question | Options | Recommendation |
|---|---|---|---|
| D1 | What is a theme? | A colour-only themes · B Light/Dark + accent only · C keep as is, fix contrast | **A** |
| D2 | Which themes stay? | Keep set in §5.3 · a different 4 + 4 · all 16 revised | **§5.3 set** (Light, Linen, Gallery, Matcha / Dark, Obsidian, Tide, Slate) |
| D3 | How are the four sides reached? | Option A bottom bar · Option B visible switcher | **A** |
| D4 | Where does Day/Night/Auto live? | Settings › Appearance only · also long-press on avatar · keep in top bar | **Settings + avatar long-press** |
| D5 | Paper texture and silk backdrop | Off by default, opt-in · remove · keep | **Texture opt-in, silk removed** |
| D6 | Icon style choice (Style › Icons) | One family (Phosphor Regular) · keep choice | **One family** |
| D7 | Motion style choice (Style › Motion) | One motion set · keep choice | **One set** |
| D8 | Tab bar choice (Glass / Meniscus) | One bar · keep choice | **One bar (Glass, opaque fallback)** |

**Not decided here (out of scope):** package ID, signing, privacy behaviour, licensing (CLAUDE.md: ask the owner); font licences for retired fonts are not affected because fonts are only removed.

---

## 19. Audit coverage checklist and limitations

| Area | Covered? | How | Gaps |
|---|---|---|---|
| Design tokens, type, themes (16) | Yes | Code read in full; contrast computed for every theme | — |
| Design kit components | Yes | `design/` read; usages counted | `SecretEntry`, `ClockDial`, `CodeBoxes` read only briefly |
| Navigation / shell | Yes | `Destination.kt`, `PrismShell.kt`, `AppChrome.kt` | Back behaviour not tested on device |
| Media screens (Download, Queue, Library, Settings) | Yes | Code + renders | Scheduler sheet not rendered |
| Hub (home, pair, join, share, clipboard, broadcast, watch, settings) | Mostly | Code + some renders | Watch activity and studio only partly rendered |
| Cloud (sign-in, unlock, home, explorer, Safe, search, backup, settings) | Mostly | Code + renders | Search and Backup not rendered in this session |
| Files (browse, search, clean, apps, settings) | Mostly | Code + renders | Apps page not rendered; tab bar render anomaly (FIL-4) unverified |
| Player, mini player, image viewer | Partly | Code + gesture/lock renders | Audio player and image viewer not rendered |
| Dialogs and sheets | Yes (inventory) | All titled sheets listed from code | Not every sheet rendered |
| Intro, tour, privacy, lock, background guide, QR, share-sheet activities | Partly | Code located; intro rendered | Tour, lock, privacy, QR not rendered |
| Hub web pages | Partly | Playwright renders (phone, light/dark) | Desktop and zoomed-phone sizes not fully reviewed |
| Wording | Partly | Button labels counted across code | Not every string reviewed |
| Accessibility | Partly | Contrast measured; touch sizes from code | No TalkBack/Switch Access run; no device |
| Performance | No | — | Out of scope; FX-4 is a judgment |

**Limitations (honest):**
- **No device.** Renders come from Robolectric screenshot tests (`app/build/screenshots/`, 411 × 891 dp, xxhdpi). Glass renders in its static tier (no live blur), animations are frozen, and fonts may differ slightly from a phone. Pixel-level findings are given only where a render was looked at; everything else is from code.
- **Not every screen was rendered**; the gaps are listed above. Findings about unrendered screens are labelled **[Code]** or **[Assumption]**.
- **Reference apps** (Coinbase, Opal, RedotPay, Revolut…) and Mobbin/Dribbble were **not opened** in this session; comparisons rely on general knowledge of their public designs and are labelled **[Judgment]**.
- The proposed colours were **computed**, not tried on a device in sunlight or by people with low vision.
- **Coverage is not 100 %.** It covers every screen file and every design-kit component at code level, and the main screens at render level.
- Nothing in the app was changed: this document is the only file added.
