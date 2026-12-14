# PRISM redesign: review of the audit, and what else to change

| | |
|---|---|
| **Reviewed** | [AUDIT.md](AUDIT.md) (the owner's uploaded *UI/UX Audit and Premium Redesign Plan*, written at `2.0.0-rc24`, commit `fd4dcc6`) |
| **Date** | 2026-12-14 |
| **Build looked at** | `2.0.0-rc24` (versionCode 332) plus M183 (a test fix, no app change) |
| **Inputs** | The owner's two briefs (*Prism Checkup*, *Additional Checkup*), the repo's `ui-ux-pro-max` and `personal-app-standards` skills, 46 screenshot tests rendered this session, public references (Coinbase CDS, Opal, RedotPay), contrast computed for every theme |
| **Rule** | Where this file and AUDIT.md differ, **this file wins**. Five small errors in AUDIT.md were corrected in place (search it for *Corrected*). |

**How to read it.** §1 is for the owner: what "premium" means here and whether the theme colours are right, in plain
words, with pictures. §2 to §4 check and extend the audit. §5 lists the decisions only the owner can make. §6 is the
session-by-session plan with prompts to paste. §7 is a check the owner can do on the phone without design training.
Labels as in AUDIT.md: **[Code]** seen in the source, **[Render]** seen in a rendered screen, **[Measured]** computed,
**[Judgment]** a design recommendation, **[Decision]** the owner's call.

---

## 1. The short version (for the owner)

### 1.1 Verdict on the existing audit

The audit in [AUDIT.md](AUDIT.md) is **sound and should be the plan**. I re-measured its key numbers and they hold
(§2). Its central diagnosis is right: PRISM has good parts but too many identities. It needs a few strong decisions
repeated everywhere, not more effects. What it lacked, and what this file adds:

1. **Pictures.** You asked for before/after. See `img/themes-day.jpg`, `img/themes-night.jpg`,
   `img/screens.jpg` and `img/texture.jpg` (below).
2. **A way to keep your themes.** The audit recommends retiring half of them. §4.1 shows a method that keeps
   **all 16 themes as colour choices** and makes every one of them pass contrast, so the retire-or-keep choice is
   about taste, not about broken colours.
3. **Where it reverses your earlier decisions.** Several recommendations undo things you asked for (per-theme fonts,
   the texture, the Meniscus bar, long-press sides). §4.11 lists them, so you decide knowingly.
4. **Screens it had not rendered** (Apps, the audio and video player, the tour, Safe unlock, Telegram sign-in):
   rendered now, with new findings (§3).
5. **Guard rails** so two Claude sessions working in parallel can't drift the design again (§4.4), a release
   sequence (§4.10) and **ready-to-paste prompts** for each redesign session (§6).

### 1.2 What makes an app look premium (the rules behind every recommendation)

Premium apps (Coinbase, Revolut, Opal, Linear, Apple's own apps) are not premium because of effects. They follow a
handful of rules very strictly:

| Rule | What it means | Where PRISM breaks it today |
|---|---|---|
| **1. Neutrals carry the screen** | About 90 % of what you see is page, card and text in calm neutrals (off-white, near-black, greys tinted toward the brand). | Several day themes paint the whole page in a strong colour (butter yellow, lemon, rose marble, mid-grey). **[Render]** |
| **2. One accent, used for "you can act here"** | The accent marks the primary button, the selected item, the link, live progress. Nothing else is coloured. | Accents are also used for hero cards, titles and decoration; in two themes the accent nearly vanishes on the page (Murano 1.25:1, Matcha 2.71:1). **[Measured]** |
| **3. One typeface family, used on a strict scale** | Hierarchy comes from 5–7 sizes and 2–3 weights. Coinbase, Revolut and Linear never change font when you change theme. | 13 display faces and 13 text faces across themes, titles from 32 to 48 sp, capitals in six themes. **[Code]** |
| **4. Every state is visible** | Off switches, empty tracks, focused fields and disabled buttons are clearly readable (3:1 against what's behind). | Off switches and empty tracks are about 1.2:1 in every theme: nearly invisible. **[Measured]** |
| **5. One obvious next step per screen** | One filled button; others are quieter. | Hub's card has three filled buttons; Download has two. **[Render]** |
| **6. Lists are lists** | Rows grouped in one container with thin dividers, not one card per row. | Explorer and Queue draw a card per item. **[Render]** |
| **7. Decoration is rare and means something** | One flourish (a success check, a hero glow), not a texture, moving glows, frost and blur all at once. | Texture + silk + frost + scroll blur + blooms together. **[Code][Render]** |
| **8. Speed is felt** | 60 fps, no stutter, the app opens fast. | You already notice stutters (rc25 plan, item 3); the opening is 1.88 s on every launch. **[Code]** |

You don't need design training to check these: §7 gives ten checks you can do on your phone.

### 1.3 How premium apps pick theme colours, and are PRISM's right?

**How they pick them.** They start from **neutrals**, then add **one accent**, then **status colours** (green, amber,
red) that only ever mean success, warning and error. Dark mode is not the light mode inverted: dark pages are near
black, and higher surfaces (cards, sheets) get slightly *lighter*. Every pair is measured: body text 4.5:1 or more,
buttons, icons and control outlines 3:1 or more.

Real examples:
- **Coinbase** (its design system, CDS, is public): screens read colours by meaning (`bgPrimary`, `fgMuted`), never
  by hue, and those meanings switch automatically between light and dark. Blue is the only brand colour, kept for
  actions. ([CDS colors](https://cds.coinbase.com/getting-started/colors))
- **Opal**: near black `#040404` with one mint `#ADFFA6` accent and one lavender `#B0A8FE`. The rest is greys.
  ([Mobbin: Opal brand colours](https://mobbin.com/colors/brand/opal-os))
- **RedotPay**: a calm home built from widgets (quick actions, balances, the card) on a neutral base; the card is the
  hero, quick actions are a row. ([RedotPay: customisable homepage](https://www.redotpay.com/news/customizable-homepage-for-crypto-payments))

**About your "60/30/10" rule.** Your own standard (`personal-app-standards` §3) says the main colour covers about 60 %
of the screen. That rule comes from posters and landing pages, where one big colour field *is* the design. In an app
full of lists, file names and forms, the 60 % should be a **calm tint of the main colour**, not the main colour
itself. The main colour moves to the places that carry brand: the hero card, the app icon, the opening, the
launch screen. That keeps your palettes' character and fixes readability. The same standard already suggests the
method: "generate surface, outline and on-colour tokens from a few inputs … in OKLCH" (§3). §4.1 does exactly that.

**Are PRISM's theme colours right?** Measured for every theme (full table in AUDIT.md §5.2):

| | Themes | Verdict |
|---|---|---|
| Right | Light, Dark, Obsidian, Velvet, Tide, Aurora, Indigo, Slate | Text reads well. Only the off switches, empty tracks and (in Light) the grey helper text are too faint. Easy fixes. |
| Close | Crema, Linen, Gallery, Cognac | Readable, but Gallery's helper text fails on its page and Cognac's red accent is borderline (3.9:1). The bigger problem is the full-colour page (Crema) and the theme's own fonts. |
| Wrong | Matcha, Zest, Murano, Pitlane | The accent or the helper text fails: Murano's jade accent almost disappears on its rose page (1.25:1), Matcha's pink 2.71:1, Zest's and Pitlane's grey text 3.7 and 3.5:1. |

**Before and after, every theme** (left = today with its own fonts; right = the same three colours generated by
§4.1, Geist type; the numbers under each are contrast, today → after):

![Day themes, today and generated](img/themes-day.jpg)

![Night themes, today and generated](img/themes-night.jpg)

What to notice: in each "after", the off switch is visible, the grey text is readable, the accent still says which
theme you are in, and every screen looks like the same product.

### 1.4 Before and after, three screens

Left of each pair: the real rc24 screen (rendered by the app's own screenshot tests). Right: a mock-up built with the
audit's proposed tokens (Light v2, §5.5), Geist, the Phosphor Regular icons that are already in the app, and the
audit's navigation Option A (the four sides in the bottom bar, §7.3). The mock-ups show *direction*, not final
pixels.

![Download, Hub and Settings: today and proposed](img/screens.jpg)

| Screen | What changed and why |
|---|---|
| **Download** | The five-way Video/Audio/Shorts/Reels/Playlist switch is gone: analysis detects it (AUDIT DL-1). One full-width primary ("Analyze link") instead of a small grey pill next to a note. A clipboard suggestion pre-fills the obvious next step. The empty half of the screen becomes **Recent** with live progress, so the page is useful before you paste anything. |
| **Hub** | One filled button ("Turn on Hub") instead of three; Scan QR and Enter code are quieter, equal width. The address/code form moves into "Enter code" (a sheet). Status is a grey dot + words, not a coloured line. Remote access and browser setup become rows in an **Access** group. |
| **Settings** | One settings home (opened from your avatar) instead of four Settings tabs + the You sheet + the top-bar theme switch. Rows show their current value on the right (Coinbase, iOS and Revolut all do this), so you can see your settings without opening them. Destructive actions (Sign out, Forget key) move to the bottom of their own section. |

---

## 2. Checking the audit

### 2.1 Numbers re-measured or re-counted this session

| Claim in AUDIT.md | Re-check | Result |
|---|---|---|
| Light muted text 4.36:1 on cards, 3.86:1 on page; off-track ~1.2:1 in all themes; Murano accent 1.25, Matcha 2.71 (§5.2) | Contrast recomputed from `Tokens.kt` and `Looks.kt` with a separate script | **Confirmed**, every value to 2 decimals |
| 151 `toast.show(` calls, 36 with `error = true` (P-11) | grep | **Confirmed** |
| `GlassSegmented` 44 dp (P-12) | `design/Controls.kt:534` `height(44.dp)` | **Confirmed** |
| `GlassField` has no focus state (P-10) | grep in `Controls.kt` | **Confirmed**, but the Safe's `SecretEntry` already draws one (§3) |
| 960 style combinations (16 themes × 5 motions × 6 icon styles × 2 tab bars) | arithmetic | **Confirmed** |
| `ic_link` has ~20 uses with 7 meanings (§6.5) | grep `R.drawable.ic_link` | 21 uses: **confirmed** |
| Texture reads as grey blotches on Light **[Render]** | Rendered Download, Queue, Library, Settings, Hub, Share, Files, Apps | **Confirmed**; the cause is measurable: the tile carries large, soft blobs on top of its weave (§4.2) |
| Three filled buttons on the Hub card; two on Download | Rendered | **Confirmed** |
| `PrismRadius.sheet` (32) is unused | grep | **Wrong**: used by the three share-sheet cards (`HubSendActivity.kt:89`, `ShareActivity.kt:82`, `OpenWith.kt:128`), so PRISM has *two* sheet radii (28 in the app, 32 from the share menu). Corrected in place. |

### 2.2 Corrections made in AUDIT.md (marked *Corrected*)

1. **Sheet radius** (§2.3, §6.3, §12): see the last row above. Fix: all sheets use `r.xl` 28, including the three
   share-sheet cards.
2. **Default accent** (§5.5 vs §5.6): §5.5's tables said "Cobalt default", §5.6 said "Mono (default)". **Mono is
   the default** (ink actions, as Light and Dark have today; it keeps PRISM's black-silver identity). With Mono,
   three things need a non-colour cue because the accent equals the text colour: **links** are underlined (1 dp,
   2 dp below the baseline), the **focus ring** is ink at 2 dp with a 2 dp gap, and **selected rows** use
   `accentSubtle` = ink at 6 % (Light) / white at 8 % (Dark) plus a check.
3. **Sub-tab height** (§7.3 wireframe said 44 dp, §6.7.4 says 48 dp): **48 dp**, the touch minimum.
4. **Field focus** (§6.7.2): the focus border already exists in `design/SecretEntry.kt`; build `PrismField`'s focus
   state from it rather than from scratch, so both fields look the same.
5. **Status line**: AUDIT.md now points here.

### 2.3 Internal tensions in the audit (not errors, but decide them)

| Tension | Recommendation |
|---|---|
| §3.2 "ink is the action" vs §5.6 accent "optionally fills the primary button" | Light, Dark: ink primary (fixed). Named themes: the accent fills the primary button (that is most of what a theme is for). Write it once in `DESIGN.md`. |
| §6.2 screen margin 20 dp, but the top bar and tab bar keep 16 dp | Use 20 dp for page content **and** the top bar's items; the floating tab bar stays 16 dp from the edges (it floats, so it may be wider than content). |
| §6.1 caption "Medium" weight, but Geist Medium isn't bundled | Add `geist_medium.ttf` (Geist is SIL OFL; add it to the existing font licence note) in Phase 1, or use Regular for captions. Don't fake it with SemiBold. |
| §5.8 texture off by default vs your decisions N-284/N-289/N-290 (texture on every theme, Linen your favourite) | See §4.2: a middle path keeps the texture but removes what makes it look dirty. **[Decision D5]** |

---

## 3. Screens the audit had not rendered (gaps filled)

AUDIT.md §19 lists screens it could not render. These were rendered this session (`app/build/screenshots/`, 46 tests,
all passing). New findings, numbered `R-*` to sit beside the change register (§14 of AUDIT.md):

| ID | Screen | Finding | Fix | Pri |
|---|---|---|---|---|
| R-1 | **Settings (Media)** **[Render]** | Text under the floating tab bar shows through it: "Import cookies" sits between the tab icons and is readable, so the bar looks dirty and two layers of text compete. | Floating bars over scrolling text need at least 92 % opacity (Light `bgElevated` at 0.92, Dark at 0.88), or a real blur of 20 dp+ where live blur exists. Add 24 dp of bottom padding past the bar so the last row can scroll clear. | P1 |
| R-2 | **Files › Apps** **[Render]** | The selection circle on each app row is a faint grey disc, about 1.2:1 on the card: you can't tell it's tappable. | Unchecked = 22 dp ring, 1.5 dp `borderControl`; checked = accent fill + white check (same as the plan's list-row selection, §6.7.9). | P1 |
| R-3 | **Audio player** **[Render]** | "1.25×" is a transparent chip and "Sleep" a white chip right next to it: two styles for the same kind of control. The overflow (⋯) and collapse buttons are white discs on the cover's colour wash, a third style. | One **player chip** style: 36 dp visual / 48 dp touch, white at 16 % over the wash, label 13 sp SemiBold. Icon buttons on the player: no disc, icon only, 24 dp, 48 dp touch. | P2 |
| R-4 | **Video player** **[Render]** | The first-run gesture guide (dashed lines, "Brightness · swipe up or down") is good teaching. The top-right row has four icons (lock, rotate, picture-in-picture, ⋯) with no labels. | Keep the guide. Move rotate-lock into ⋯ (rarely used); keep lock and PiP visible. | P3 |
| R-5 | **Welcome tour** **[Render]** | Page 1 teaches "Hold the PRISM logo, then slide": the tour exists partly to explain a hidden gesture. "› Skip" puts the chevron before the word. | With Option A (sides in the bottom bar) this page goes; the tour becomes 3 pages: what PRISM does, privacy, permissions. "Skip" as a plain text button, no icon. | P2 |
| R-6 | **Safe unlock** **[Render]** | "Recovery key" and "Forgot it?" are drawn as highlighter-pen marks: they read as highlighted text, not as buttons. The red error line is good (icon + text). The in-app keyboard is a strong trust signal: keep it. | Tertiary text buttons (AUDIT §6.7.1): ink label, underline on press, 48 dp tall, side by side. Remove the marker style everywhere (`Controls.kt` marker link, AUDIT §3.3). | P1 |
| R-7 | **Telegram sign-in** **[Render]** | The disabled "Next" is a grey slab that looks like another input field. | Disabled = the primary button at 38 % opacity (AUDIT §6.7.1), so it is clearly the same button, not yet active. | P1 |
| R-8 | **Cloud home, Dark** **[Render]** | In Light the Safe card is a violet gradient; in Dark it becomes grey, so the Safe loses its identity, and the hero card above it is a grey gradient too: two grey gradient cards in a row. | Hero card: flat `bgCard` with the big number (Opal-style, one soft glow behind the number at most). Safe card: the same flat card with a violet 40 dp lock tile (`violet` from the fixed categorical set, AUDIT §5.4), in both modes. | P2 |
| R-9 | **Cloud home** **[Render]** | Kind tiles say "74 · 440 MB": 74 what? | "74 photos · 440 MB", "22 videos · 1.4 GB" (count + noun + size). Same rule in Files and Library. | P2 |
| R-10 | **Cloud sign-in (signed out)** **[Render]** | The top bar's profile pill grows to "Sign in", while the page also has "Connect Telegram": two sign-in buttons on one screen. | The avatar stays an avatar (initials placeholder); the page's button is the only call to action. | P2 |
| R-11 | **Queue empty** **[Render]** | Empty state is fine (icon, title, one line), but there is no button: the user must find the Download tab. | Add "Paste a link" (Secondary M) that opens Download with the field focused. | P2 |
| R-12 | **Library** **[Render]** | While loading, skeleton cards show, but the search field sits above them with a scan icon that looks like a QR action. | Search icon = magnifying glass. Skeleton tiles keep the final grid's sizes (they do). | P3 |

---

## 4. What else to improve (beyond the audit)

Each item: the problem, why it matters, how to do it (files and steps), and when it's done.

### 4.1 Generate theme colours from three seeds, so every theme passes (P0, Phase 2) **[Measured]**

**Problem.** Each theme's 24 colours were hand-picked from three poster colours. Many pairs fail (AUDIT §5.2), and
fixing them one by one is slow and keeps breaking (beta67, beta80 and rc19 each patched contrast by hand).

**How.** Keep each theme's three colours exactly as you chose them (main, second, accent). Derive everything else
with rules, in OKLCH (a colour space where "lightness" matches what the eye sees):

| Role | Day theme (light main) | Night theme (dark main) |
|---|---|---|
| `bgPage` | main's hue, lightness 0.965, chroma ≤ 0.028 (a calm tint) | main's hue, lightness 0.14–0.22, chroma ≤ 0.045 |
| `bgCard` | lightness 0.995, chroma ≤ 0.008 (nearly white) | page + 0.05 lightness |
| `bgCardMuted` (wells, tracks) | lightness 0.935 | page + 0.10 |
| `borderSubtle` (dividers) | lightness 0.895 | page + 0.09 |
| `textPrimary` | the theme's second colour if it reaches 13:1 on the page; otherwise darkened until it does | second colour if 12:1 on cards; otherwise lightened |
| `textSecondary` | second's hue, half its chroma, 7:1 on the page | 7:1 on cards |
| `textTertiary` (helper text) | 4.6:1 on the well (so it also passes on page and card) | same |
| `borderControl` (off switch, field outline) | main's hue, 3:1 on the well | same |
| `accent` | the theme's accent; if under 3:1 on page, card or well, move its lightness only (hue and chroma kept) until it passes | same |
| `onAccent` | white or ink, whichever reads better (always ≥ 4.5:1 here) | same |
| `accentText` (links) | the accent, darkened until 4.5:1 | the accent, lightened until 4.5:1 |
| `hero` | **the main colour itself**, at full strength: the one hero card per screen, the opening and the launch screen | main, slightly lighter |

The script that does this is in [`tools/theme_roles.py`](tools/theme_roles.py) (prototype, run from the repo root);
the pictures in §1.3 come from [`tools/theme_sheet.py`](tools/theme_sheet.py); the exact values and contrast for all 16
themes are in [`theme-roles.json`](theme-roles.json). Result: **every theme passes** (helper text ≥ 4.87:1 on its
page, accent ≥ 3:1 on page, card and well, switch outlines ≥ 3.39:1, labels on the accent ≥ 4.55:1).

Generated roles (Light and Dark use AUDIT §5.5's v2 values):

| Theme | bgPage | bgCard | bgCardMuted | borderSubtle | textPrimary | textSecondary | textTertiary | borderControl | accent | onAccent | accentText |
|---|---|---|---|---|---|---|---|---|---|---|---|
| Light | `#F2F1EE` | `#FFFFFF` | `#EAE9E4` | `#E2E1DB` | `#0E0E10` | `#4F4E4A` | `#6A6964` | `#8A8983` | `#0E0E10` | `#FFFFFF` | `#0E0E10` |
| Dark | `#0B0B0D` | `#161619` | `#26262B` | `#2C2C32` | `#F4F4F7` | `#C6C6CD` | `#9C9CA5` | `#6E6E77` | `#F4F4F7` | `#0E0E10` | `#F4F4F7` |
| Crema | `#F8F4DF` | `#FFFEF8` | `#EEEAD5` | `#E0DDCD` | `#37251D` | `#5A504B` | `#6F6662` | `#8A8672` | `#2340FF` | `#FFFFFF` | `#2340FF` |
| Linen | `#F5F3F0` | `#FEFDFC` | `#EBE9E6` | `#DEDCD9` | `#292929` | `#525252` | `#676767` | `#878683` | `#2346FF` | `#FFFFFF` | `#2346FF` |
| Matcha | `#F6F3ED` | `#FEFDFC` | `#ECE9E3` | `#DEDCD7` | `#122F24` | `#47554E` | `#5E6A64` | `#888680` | `#F3309B` | `#0E0E10` | `#CE2182` |
| Zest | `#F8F4DF` | `#FFFEF8` | `#EEEAD5` | `#E0DDCD` | `#2B282D` | `#535254` | `#69676A` | `#8A8671` | `#954BF6` | `#FFFFFF` | `#8E42EE` |
| Murano | `#FFF0EB` | `#FFFDFC` | `#F6E6E0` | `#E7D9D4` | `#481B17` | `#654C49` | `#79635F` | `#92837E` | `#0B9769` | `#0E0E10` | `#1F7E59` |
| Pitlane | `#F3F3F7` | `#FDFDFE` | `#E9E9ED` | `#DCDCDF` | `#29292D` | `#525255` | `#676769` | `#858588` | `#7C23EB` | `#FFFFFF` | `#7C23EB` |
| Gallery | `#F7F3ED` | `#FEFDFC` | `#EDE9E3` | `#DFDCD7` | `#003119` | `#425749` | `#5C6C61` | `#898580` | `#BE1838` | `#FFFFFF` | `#BE1838` |
| Obsidian | `#0B0B0D` | `#161618` | `#212124` | `#1F1F21` | `#EDE8DF` | `#A3A19D` | `#8B8986` | `#6B6B6C` | `#E8B84A` | `#0E0E10` | `#E8B84A` |
| Velvet | `#1C0F1E` | `#281A2A` | `#342736` | `#312532` | `#F6E7EC` | `#AEA7A9` | `#979294` | `#7A717B` | `#F2C9A0` | `#0E0E10` | `#F2C9A0` |
| Tide | `#06191C` | `#122528` | `#203134` | `#1F2E31` | `#E2F2EE` | `#A7AEAC` | `#929897` | `#6E797B` | `#3BE8E0` | `#0E0E10` | `#3BE8E0` |
| Aurora | `#0A0D1A` | `#151826` | `#212431` | `#1F222D` | `#ECEFFA` | `#A2A3A9` | `#8C8D91` | `#6B6E76` | `#7CF5C4` | `#0E0E10` | `#7CF5C4` |
| Indigo | `#10152B` | `#1B2138` | `#272E43` | `#262B3E` | `#F1ECE0` | `#AEACA6` | `#989792` | `#717788` | `#F4B23C` | `#0E0E10` | `#F4B23C` |
| Cognac | `#1A110C` | `#261C17` | `#322924` | `#2E2622` | `#F3E6D3` | `#AEA79F` | `#97928B` | `#78726F` | `#D8304A` | `#FFFFFF` | `#EF485C` |
| Slate | `#14181D` | `#1F2429` | `#2C3035` | `#2A2D32` | `#ECEEF0` | `#ADAEAF` | `#98999A` | `#76787C` | `#FFD23F` | `#0E0E10` | `#FFD23F` |

**Implementation.**
1. Phase 1 adds the semantic roles (AUDIT §5.4, `PrismColorRoles`).
2. Phase 2: write the generated values into `design/Looks.kt` as constants (don't generate at run time: fixed values
   are easier to test and review). Keep `tools/theme_roles.py`'s rules in a comment above the themes so a new theme
   can be added the same way. Move the script to `tools/themes/` then, and list it in `docs/SKELETON.md`.
3. Status colours (`success`, `warning`, `error`) stay per theme as today (beta67 / beta80 already tuned them), but
   checked by the same contrast test.
4. New test `ThemeRolesTest`: for every look, text roles ≥ 4.5:1 on `bgPage`, `bgCard` and `bgCardMuted`;
   `borderControl` and `accent` ≥ 3:1 on all three; `onAccent` ≥ 4.5:1 on `accent`; `accentText` ≥ 4.5:1 on page and card.

**Done when** the test passes for every look, and the theme sheet (regenerate with the two scripts) shows each theme
recognisable by its accent alone.

**What this means for D2.** With every theme passing, *which* themes to keep is purely taste. The audit's 4 + 4 set
is a good default. Note that with generated pages several day themes end up close (Crema and Zest share the same
page; Linen and Light differ mostly by accent). That is the honest reason to keep fewer.

### 4.2 The texture: keep it, but remove what makes it look dirty (P1, Phase 2) **[Measured][Decision D5]**

**Problem.** The audit says "texture off" (§5.8). You chose the texture three times (N-284, N-289, N-290: "make every
theme's texture like Linen"). Both can be satisfied, because the dirty look has a measurable cause: besides its fine weave,
the Linen tile carries large, soft blotches (blurred by 24 px, the tile still varies by 14 grey levels, against 46 for
the whole tile), and those blotches are what the eye reads as stains. The fine weave is what reads as "paper".

![Linen tile today and with the blotches filtered out](img/texture.jpg)

**How (if D5 = "keep, refined").**
1. In `tools/textures/textures.py`, after making the tile: subtract a Gaussian blur of radius ≈ 24 px of the tile and
   add back its mean (a high-pass filter). The weave stays, the blotches go. The tile still wraps (blur with
   wrap-around edges).
2. Draw it on the **page only**: not under cards, sheets, the top bar's strip or the tab bar. Cards become clean,
   solid surfaces on a fine paper. This also removes the need for `FrostedField` (frosted texture under see-through
   cards), which is where rc21–rc23's tab-change bugs and test flakes came from.
3. Halve the strength on dark themes (grain on near-black reads as noise).
4. Off in battery saver and with "Remove animations" / reduce transparency, as glass already is.
5. `Rc18Test.wordsReadOnEveryTexture` keeps checking contrast on the textured page.

**Done when** a Light screenshot cropped to an empty area shows even grain without visible light or dark patches,
and the cards are flat.

### 4.3 Floating bars over text (P1, Phase 3) **[Render]**

See R-1. Rule for `design/GlassTabBar.kt`, the mini player and the top bar's strip: **content that scrolls under a
floating bar must not be readable through it.** Minimum film opacity 0.92 (Light) / 0.88 (Dark) when live blur is
off; with live blur, 20 dp radius and 0.80. The *Static* glass tier must use the opaque film. Test: a screenshot of
Media › Settings scrolled to the bottom; OCR or a pixel check on the bar finds no text edges.

### 4.4 Guard rails so the design doesn't drift again (P0, Phase 1) **[Judgment]**

Two Claude sessions work on this repo at once, and each batch adds a few raw sizes and colours; that is how 429 raw
`dp` values accumulated. A rule in a document is not enough; add a **ratchet test** that fails when the count of
off-system values grows:

```kotlin
// app/src/test/java/dev/nostafobic/prism/DesignRulesTest.kt (sketch)
class DesignRulesTest {
    private val src = File("src/main/java/dev/nostafobic/prism")
    private val screens = src.walkTopDown().filter { it.extension == "kt" && "/design/" !in it.path }.toList()
    private fun count(regex: Regex) = screens.sumOf { f -> regex.findAll(f.readText()).count() }

    // Lower these numbers as each phase lands; never raise them.
    private val baseline = mapOf(
        "raw dp" to 429,                  // \b\d+(\.\d+)?\.dp\b outside design/
        "raw colour" to 24,               // Color(0x…) outside design/
        "raw radius" to 40,               // RoundedCornerShape(\d+.dp)
        "raw font size" to 25,            // fontSize = \d+.sp
        "ic_link" to 21,                  // one glyph, one meaning (AUDIT §6.5)
        "toast error" to 36,              // errors belong inline (AUDIT §10.3)
    )
    @Test fun offSystemValuesNeverGrow() { /* count each, assert count <= baseline[key] */ }
}
```

Measure the real baseline in Phase 1 with the same regexes (the numbers above are this session's greps, rounded).
Each later phase lowers the baseline in the same commit as its fixes. A session that adds a raw value gets a failing
test and must use or add a token.

**Done when** the test is in the suite, and each phase's commit lowers at least one number.

### 4.5 A component catalogue picture (P1, Phase 1 and 3)

Before changing components, add one screenshot test that draws **every kit component in every state**, Light and Dark,
at font scale 1.0 and 1.3: buttons (all kinds, default/pressed/disabled/loading), field (empty/filled/focused/error),
toggle (off/on/disabled), segmented, chips, select, slider, progress, list row (one-line, two-line, selected), settings
row, sheet header, toast and notice. Save it as `app/build/screenshots/kit-light.png` / `kit-dark.png`.
It is the before picture for Phase 3 and the after picture each time a component changes. This is the fastest way for
you to *see* the system without opening every screen.

### 4.6 Numbers, units and words (P2, with each screen)

Extends AUDIT §10.4:
- **Count + noun + size**: "74 photos · 440 MB", never "74 · 440 MB" (R-9).
- **Tabular figures** on every number that changes (percent, speed, time left, sizes, counters): `fontFeatureSettings = "tnum"` in the text styles that show numbers, so they don't jitter.
- **One multiplication sign**: speeds as "1.25×" everywhere (the player already uses ×).
- **Units**: "MB/s" (not "MBps"), a thin space or normal space before units ("3.1 MB/s"), "2 min left".
- **Sentence case** for every label and title (AUDIT §6.1 rule 3 already removes forced capitals).
- **Verbs on buttons**, naming the object when it's destructive: "Delete 3 files", "Sign out of Telegram".

### 4.7 Speed is part of premium (P1, alongside Phases 2 and 8) **[Code][Judgment]**

You already notice stutters (rc25 plan, item 3). Removing silk, frost and the per-card frosted field (Phase 2) removes
work from every frame, which is likely to help, but **measure before and after**:
1. On the phone: Developer options → *Profile HWUI rendering* → *On screen as bars*; switch tabs and sides 10 times
   in Aurora and in Light; take a screenshot of the bars. Bars above the green line are dropped frames.
2. Or from a computer: `adb shell dumpsys gfxinfo dev.nostafobic.prism reset`, switch tabs 20 times, then
   `adb shell dumpsys gfxinfo dev.nostafobic.prism` and read "Janky frames".
3. Budget: under 5 % janky frames on tab and side changes on your phone.
4. The beta log could record frame timings with AndroidX `JankStats` (a small, official library) during tab
   changes, so you can send numbers instead of describing a stutter. **[Decision: adds a dependency]**

### 4.8 The opening (P2) **[Code][Decision]**

The opening plays for 1.88 s on every launch from the launcher (`PrismIntro.kt` `FINISH = 1880L`, decision D-5),
and rc25 item 2 reports a stutter at its end. Premium apps keep the launch moment under about a second after the first
launch. Options: (a) keep as is; (b) full opening on the first launch of the day, a 0.6 s fade of the mark otherwise;
(c) a tap anywhere skips it. Recommendation: **(b) + (c)**. It's your call because D-5 was your decision.

### 4.9 Two sessions at once during the redesign

Phases 1 to 5 all change `design/` and the shell, which every screen uses. Rule for the redesign period: **one
redesign session at a time**; a parallel session may only do work outside `design/`, `ui/shell/`, `AppChrome.kt`
and the files the current phase lists. Put the phase's file list in the Live log's "in progress" entry, as today.

### 4.10 When to redesign: before or after 2.0.0 stable? (P0) **[Decision D9]**

PRISM is at `2.0.0-rc24`. The redesign touches every screen and will take 15 or more sessions. Recommendation:
1. Do the **rc25 bug items** that don't depend on the redesign (the opening's stutter, buttons shrinking during a
   tab swipe, tab-change stutter measured) and ship **2.0.0 stable** on today's look.
2. Then run the redesign as **2.1.0** (alphas on `main`, one APK per phase, as with the betas).
3. rc25 item 1 (theme colour on video: buffering spinner and progress fall back to white) becomes part of Phase 1:
   add an `accentOnMedia` role (the accent lightened until 3:1 on black) and use it in `design/Media.kt`
   `brightAccent()` callers and `PrismSpinner` in the player.

Why: a stable release with known behaviour is worth having before a long visual change, and it gives a clean baseline
for the before/after screenshots.

### 4.11 Earlier decisions the audit would reverse

So you decide knowingly (from `docs/DECISIONS.md`):

| Decision | What you chose then | What the audit proposes | Kept or reversed |
|---|---|---|---|
| N-39 (beta09) | Four sides, each a small app with its own tabs and Settings tab | Sides in the bottom bar; one Settings home (Option A) | Reversed if D3 = A |
| N-141 / N-142 (beta65) | A theme is more than colours; exact bold palettes as page colours | Colour-only themes; main colour as a tint, poster colour for the hero | Reversed in part (your three colours are kept) |
| N-143 (beta65), N-287 (rc19) | Fonts per theme (you picked each pair) | Geist for everything | Reversed if D1 = A |
| N-144 (beta65) | Surfaces per theme (Classic, Flat, Glass) | One surface style; glass only on floating parts | Reversed |
| N-145 (beta65) | Slowly moving silk backdrop | Removed | Reversed if D5 says so |
| N-160 (beta70) | Meniscus tab bar as a choice | One bar | Reversed if D8 = one bar |
| Style choices (beta66–68) | Motion, icon style and tab bar per theme and in Style | One of each | Reversed if D6, D7 = one |
| N-284, N-289, N-290 (rc17–rc22) | Texture on every theme, like Linen; frosted cards | Texture refined and page-only (§4.2), or off | Kept in refined form if D5 = keep |
| N-262, N-270, N-271 (rc7–rc10) | ColorOS-style notice card in every theme | **Kept** for incoming events (AUDIT §6.7.12) | Kept |
| D-5 | The opening on every launcher start | Shorter after the first launch of the day (§4.8) | Your call |

Record each answer as a new N-number in `docs/DECISIONS.md`, saying which old one it replaces.

---

## 5. Decisions only you can make

The audit's D1–D8 (AUDIT §18) plus three from this review. My recommendation in bold; the plain-language reason
beside it.

| ID | Question | Recommendation | In plain words |
|---|---|---|---|
| D1 | What is a theme? | **Colours only** (generated from your three colours, §4.1) | Every theme looks like PRISM; only its colours change. |
| D2 | Which themes stay? | **4 day + 4 night**: Light, Linen, Gallery, Matcha / Dark, Obsidian, Tide, Slate (AUDIT §5.3), or all 16 regenerated if you prefer choice | Fewer, better themes are easier to keep polished. All 16 now pass, so it's taste. |
| D3 | How do you reach the four sides? | **Bottom bar** (Option A) | No hidden long-press; every part of the app is one tap away. |
| D4 | Where does Day / Night / Auto go? | **Settings › Appearance**, plus long-press on your avatar | It's changed rarely; it doesn't need a top-bar button. |
| D5 | The texture | **Keep, refined** (§4.2): fine grain, page only, no frosted cards | Keeps the paper feel you like without the stains. |
| D6 | Icon style choice | **One family** (Phosphor Regular, Fill for the active tab) | Mixed outline and solid icons look unplanned. |
| D7 | Motion style choice | **One motion set** | Motion should explain, and the same thing should move the same way. |
| D8 | Tab bar choice | **One bar** (the floating glass pill) | One navigation look. |
| D9 | When to redesign | **After 2.0.0 stable**, as 2.1.0 (§4.10) | Ship what works, then change the look calmly. |
| D10 | The opening | **Full once a day, short otherwise, tap to skip** (§4.8) | Faster start without losing the brand moment. |
| D11 | Primary button in named themes | **Accent fill** in named themes, ink in Light and Dark (§2.3) | The accent is what makes a theme feel like itself. |

---

## 6. How to run the redesign (session by session)

AUDIT §15 gives the phases. This is the same order cut into sessions that fit CLAUDE.md's "one batch per session"
rule, each with a prompt you can paste to start it. Every session: pull, read `docs/redesign/README.md`, add a Live
log entry, use the `ui-ux-pro-max` and `personal-app-standards` skills, focused tests while working, full suite + lint
+ APK at the end, CHANGELOG with **Test this**, push `main`, stop.

| # | Session | Scope | Done when |
|---|---|---|---|
| 0 | Decisions | You answer D1–D11 (in chat). The session records them in `DECISIONS.md` and in `docs/redesign/README.md`. No code. | Every D has an answer and an N-number. |
| 1 | Tokens | AUDIT Phase 1 + §4.4 ratchet test + §4.5 kit picture + `accentOnMedia` (§4.10) | New roles, type scale, spacing/radius/icon/elevation/motion tokens exist; old names delegate; tests green; screens look the same except Light's helper text. |
| 2 | Themes | AUDIT Phase 2 with §4.1 (generated roles) and §4.2 (texture) per D1, D2, D5 | Kept themes differ only in colour; `ThemeRolesTest` green; retired keys open as Light/Dark with a one-time note. |
| 3 | Buttons, fields, toggles, chips | AUDIT Phase 3, first half (BTN-*, CMP-*) | Kit picture shows every state; no control under 48 dp. |
| 4 | Lists, settings rows, sheets, toasts | AUDIT Phase 3, second half (LST-*, DLG-1, FB-1, FB-3) + R-1 | Rows grouped in cards; sheet actions stacked; snackbars for own actions. |
| 5 | Icons | AUDIT Phase 4 | Contact sheet in one weight; `ic_link` count = link fields only. |
| 6 | Settings home | AUDIT Phase 5a | All settings under one home; old Settings tabs gone; deep links still land. |
| 7 | Bottom-bar navigation | AUDIT Phase 5b (if D3 = A) + R-5 tour | Sides in the bar; back behaviour as AUDIT §7.6; tour rewritten. |
| 8 | Download | AUDIT 6a | Paste → Analyze → Download in three taps. |
| 9 | Queue + Library | AUDIT 6b + R-11, R-12 | Grouped by state; distinct icons per action. |
| 10 | Hub, Share, Broadcast | AUDIT 6c | One primary per card. |
| 11 | Cloud | AUDIT 6d + R-8, R-9, R-10 | Flat hero, one sign-in button. |
| 12 | Files | AUDIT 6e + R-2 | Visible selection on every list. |
| 13 | Player | AUDIT 6f + R-3, R-4 | One chip style on the player. |
| 14 | Appearance, lock, privacy, opening | AUDIT 6g + R-6, R-7, §4.8 | Marker links gone; opening per D10. |
| 15 | Dialogs and feedback | AUDIT Phase 7 | Error toasts → inline; ratchet "toast error" near 0. |
| 16 | Motion and decoration | AUDIT Phase 8 + §4.7 measurement | No idle loops; janky frames < 5 %. |
| 17 | Accessibility pass | AUDIT Phase 9 | AUDIT §17 checklist ticked. |
| 18 | Hub web pages | AUDIT Phase 10 | CSS variables from the same tokens; Playwright at the three sizes in CLAUDE.md. |

**Prompt to start any session** (replace N and the name):

```text
Redesign session N: <name>. Pull main, read docs/redesign/README.md, then the rows for session N in
docs/redesign/REVIEW.md §6 and the AUDIT.md sections it names. Follow CLAUDE.md (one batch, focused tests, full suite
+ lint + APK at the end, CHANGELOG with Test this, Live log, SKELETON if files move). Use the ui-ux-pro-max and
personal-app-standards skills and the decisions recorded in docs/redesign/README.md. Do only this session's scope.
Before you finish, send me before/after screenshots of what changed, cropped to the changed part, and lower the
DesignRulesTest baseline where this session removed off-system values.
```

---

## 7. Ten checks you can do on your phone (no design training needed)

Do these on today's build and again after each redesign session. Write the answers in the session's chat.

1. **Squint test.** Hold the phone at arm's length and squint. Can you still tell what the one main action is? If two
   or three things stand out equally, there are too many primaries.
2. **Grayscale test.** Developer options → *Simulate colour space* → *Monochromacy*. Is every switch, selected tab and
   error still clear? If something only works by colour, it fails.
3. **Sunlight test.** Use the app outside at full brightness. Grey helper text and off switches are the first to vanish.
4. **Large text test.** Settings → Display → font size at the largest. Does anything cut off, overlap or truncate a
   button label?
5. **One-colour count.** On a normal screen, count how many different coloured things there are (not greys). More
   than two (accent + one status) is noise.
6. **Thumb test.** Hold the phone in one hand. Can your thumb reach the main action of the screen without
   shifting grip?
7. **Find-a-setting test.** Ask someone to change the download quality or turn on the app lock. Time it. Over 10
   seconds means the setting is in the wrong place.
8. **Two-screen test.** Put two screenshots from different sides next to each other. Do titles, cards, buttons and
   spacing look like they were made by the same person?
9. **Stutter test.** Switch tabs quickly 10 times. Any hitch you notice is a dropped frame (§4.7 says how to count).
10. **TalkBack test.** Turn on TalkBack and try to download a video. Every button should say what it does.

---

## 8. Small glossary

| Word | Meaning here |
|---|---|
| Token | A named design value (a colour, a size, a speed) that screens use instead of raw numbers, e.g. `textSecondary`, `PrismSpace.l`. Change the token, every screen follows. |
| Role / semantic colour | A colour named by its job (page, card, helper text, action) instead of its hue (blue, violet). |
| Contrast ratio | How different two colours are in brightness, from 1:1 (same) to 21:1 (black on white). Text needs 4.5:1, icons and outlines 3:1. |
| Hierarchy | The order in which the eye reads a screen: title, then the main value, then the main action, then the rest. |
| Primary / secondary / tertiary button | Filled (the one main action) / tinted (other actions) / text only (cancel, not now). |
| Elevation | How "high" a surface sits (page < card < sheet). Shown by shadow in light mode and by a lighter surface in dark mode. |
| Touch target | The area that reacts to a tap; at least 48 × 48 dp on Android even when the drawing is smaller. |
| OKLCH | A colour space whose lightness matches human vision, so "make it 10 % lighter" looks 10 % lighter in every hue. |
| High-pass filter | Keeps fine detail and removes large soft areas (used on the texture, §4.2). |
| Jank | A dropped frame: the screen misses its 16 ms deadline and motion hitches. |

---

## 9. Sources

- [Coinbase Design System: colors](https://cds.coinbase.com/getting-started/colors) and [Coinbase: open-sourcing CDS](https://coinbase.com/blog/Coinbase-has-open-sourced-its-design-system)
- [Mobbin: Opal brand colours](https://mobbin.com/colors/brand/opal-os)
- [RedotPay: customisable homepage](https://www.redotpay.com/news/customizable-homepage-for-crypto-payments)
- Mobbin's flow library and Dribbble need an account or show mostly concept shots; they were not browsed. Use them
  for the patterns in AUDIT §16.3 (study the pattern, don't copy the look).
- WCAG 2.2 contrast (1.4.3 text, 1.4.11 non-text) for every ratio quoted.
