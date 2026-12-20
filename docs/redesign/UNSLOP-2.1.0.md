# QEFTO 2.1.0: design review with unslop (2026-12-18)

The owner asked, after 2.0.1-rc2: rate the whole UI, say what could be designed better and why, and fix the night
themes ("looks cheap … old fashioned"; the day themes are liked), using [unslop](../../.claude/skills/unslop/SKILL.md).
**Nothing is changed until the owner decides** (N-325). The owner's core ideas stay: the four sides and the way you
change side (hold the logo, slide to a side), and the rest of the decisions in DECISIONS unless a line below says it
would change one and the owner agrees.

Method: unslop's audit (`references/signs.md`) over the screenshot tests' pictures of every side in Light, every theme's
Hub and Download page, the Cloud home in six themes, the player, the tour, the theme gallery and the hub's web page
(Playwright, phone and desktop); the colours from `design/Looks.kt` and `design/Tokens.kt`, measured (WCAG contrast,
OKLCH). It builds on [REVIEW.md](REVIEW.md) (2026-12-14), whose open questions D1–D8, D10, D11 are mapped at the end.

## Direction (unslop step 4: agree on this before any change)

- **Product.** One app for your own media on your phone: download it, keep it in your own Telegram, share it with nearby
  phones and browsers, and play it.
- **Character.** Private, handy, a little playful.
- **World.** A prism on a light table: one beam split into four sides; glass, paper and film for what you keep.
- **Moments.** The side picker (the four shards), and your own content: thumbnails, covers, the player's picture, the
  one big number on a home page (497 files).
- **Signature.** The four-shard mark: the side button, the side picker, the opening, empty states. Nowhere else.

## Ratings (today, out of 10)

| Area | Score | Why | What would make it better |
|---|---|---|---|
| The idea: four sides, the side picker | **8.5** | Distinct and memorable; the shards are a real signature. | Keep. Only the top bar repeats the side's name ("QEFTO / Media") right above the page title ("Download"). |
| Day themes | **7.5** | Calm tinted pages, white cards, one deep accent: they follow the rule premium apps use. | Crema's whole page is butter yellow; four themes set titles in CAPS with 700–900 weights; Pitlane's title is violet. |
| Light and Dark | **7.5** | Neutral, Geist, black/white primary buttons. | The paper texture shows as grey mottling on Light; Dark has no character of its own (fine for a default). |
| **Night themes** | **4.5** | You're right that they look cheap. See the next section. | The proposal below. |
| Layout and spacing | **7** | One radius set, cards and pills used the same way everywhere, on the spacing scale. | Half-empty first screens (Download, Files without access); two filled buttons in one card (Hub: Start and Scan QR code); Cloud Explorer draws each row as its own card. |
| Type | **6** | Each theme has its own pair of fonts (14 pairs), so the app changes personality with the theme. | Titles in sentence case and the ink colour; heavy weights only on the one big title; optional: one text face (Geist) under every theme's display face. |
| Colour in components | **5.5** | The Safe card is a purple-to-indigo gradient in Light and a different coloured wash per theme; night titles are painted in the accent; status colours are neon. | Accent only for "you can act here" and the selection; the Safe card a plain card with an accent icon; one toned set of status colours. |
| Icons | **6.5** | Clean line icons, but six families switch with the theme (Light, Regular, Bold, Fill, Duotone, QEFTO). | One family, one weight; filled only for the selected tab. |
| Motion | not rated from pictures | The moving glows (silk) and the sliding sheen loop for no reason; they are what makes the night pages look smoky. | Remove the glows and the sheen; keep the motion that explains (the side turn, windows growing from their marks, presses). |
| Player | **7.5** | A real YouTube-like page, gesture hints, clear controls. | The chip row (Subtitles, 1x, Loop, Sleep) is busy; fine otherwise. |
| Words on screen | **7.5** | Plain and helpful; one exclamation mark left (the "All set!" tip). | Every page repeats a two-line explanation under its title; after the first visit it is noise. |
| Hub web page | **8** | Calm, one primary button, works at all three sizes. | On desktop the content sits in the top third with an empty band below; the headline's full stop and the orbit ring around the logo are decoration. |
| **Overall** | **6.5** | Good bones and a real idea; the look is diluted by too many per-theme choices and by the night themes' colour. | The night fix plus N2–N4 below would move it to about 8. |

## Why the night themes look cheap

Measured from `Looks.kt` and the screenshots (`img/night-2.1.0-today.jpg` is the app today):

1. **The whole page is painted.** Indigo's page is OKLCH chroma 0.056 (a saturated navy), Velvet 0.035 (plum), Tide 0.026
   (teal). The day themes you like do the opposite: a page of chroma 0.007–0.035 that reads as off-white, white cards on
   it, the colour only in the accent. A painted dark page reads like a 2010s app skin.
2. **Glows on top.** Every named night theme draws the moving silk: an 18 % glow of the title colour on the left, a 55 %
   lighter glow lower right and a sliding white sheen. On black that reads as smoke or a stain, not as light.
3. **Neon accents with dark text.** Cyan `#3BE8E0`, mint `#7CF5C4`, yellow `#FFD23F` at full chroma, used as big button
   fills (Start and Scan QR code together) and, in Obsidian, Velvet and Tide, as the page title's colour.
4. **Neon status colours.** Green `#5EDB8C`/`#8CF08A`, red `#FF6359`, orange `#FF8040` sit next to each other like
   Christmas lights.
5. **Coloured cards.** The Safe card is washed in the accent (gold, green, red) or in a cream fill (Indigo, Cognac
   heroes), so one screen holds three or four strong colours.
6. **The texture.** The linen grain shows as grey mottling on dark pages.

## The proposal (picture: `img/night-2.1.0.jpg`; values: `night-2.1.0.json`; generator: `tools/night_palettes.py`)

The day themes' rule, mirrored for night: a near-black page with a whisper of the theme's own hue (chroma 0.004–0.036,
each theme at its own depth: Obsidian deepest, Slate lightest), cards and wells one and two steps lighter, a hairline
border at 8 % of the text colour, three text roles, and one accent that keeps the theme's hue but leaves neon behind
(chroma at most 0.17, named like a material: brass, champagne, sea glass). The accent fills the one primary button, the
selection and a key icon; titles are in the text colour. One toned set of status colours for every night theme.
Names, moods, fonts and everything else stay.

| Theme (accent) | page | card | well | line | text | secondary | muted | faint | accent | on accent | hero | success | caution | error |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Dark (off-white) | `#0C0C0E` | `#161618` | `#1F1F21` | `#2A2A2C` | `#F0F0F3` | `#BDBDC0` | `#98989B` | `#78787B` | `#F0F0F3` | `#0C0C0E` | `#1A1A1D` | `#4CC38A` | `#E8A13A` | `#EC5D5E` |
| Obsidian (brass) | `#0D0906` | `#17130F` | `#201C18` | `#2B2722` | `#F5EFE9` | `#C2BDB7` | `#9C9792` | `#7D7873` | `#E5B562` | `#0D0906` | `#1C1713` | `#4CC38A` | `#E8A13A` | `#EC5D5E` |
| Velvet (champagne) | `#150B11` | `#20141C` | `#291D25` | `#342830` | `#F5EEF2` | `#C3BBC0` | `#9F959B` | `#7F767B` | `#E7BEA3` | `#150B11` | `#251820` | `#4CC38A` | `#E8A13A` | `#EC5D5E` |
| Tide (sea glass) | `#031113` | `#0A1B1D` | `#142527` | `#1F3032` | `#E9F2F3` | `#B5C0C1` | `#8F9B9C` | `#707B7D` | `#7AD0C5` | `#031113` | `#0E2022` | `#4CC38A` | `#E8A13A` | `#EC5D5E` |
| Aurora (mint) | `#090D18` | `#121723` | `#1B202D` | `#262B38` | `#EDF0F7` | `#BABEC6` | `#9498A1` | `#757981` | `#89E0BA` | `#090D18` | `#161B28` | `#4CC38A` | `#E8A13A` | `#EC5D5E` |
| Indigo (saffron) | `#0A1020` | `#131A2C` | `#1C2336` | `#272E41` | `#EDF0F7` | `#BCBFC7` | `#979BA4` | `#787C84` | `#EBB25F` | `#0A1020` | `#171E32` | `#4CC38A` | `#E8A13A` | `#EC5D5E` |
| Cognac (cherry) | `#150C07` | `#201610` | `#2A1F19` | `#352A24` | `#F6EEEA` | `#C4BCB7` | `#A09691` | `#807772` | `#DD5559` | `#150C07` | `#261A14` | `#4CC38A` | `#E8A13A` | `#EB7A4E` |
| Slate (signal yellow) | `#12181D` | `#1C2228` | `#252C32` | `#31383E` | `#EBF1F7` | `#BEC5CB` | `#9EA6AD` | `#7E868D` | `#EFD369` | `#12181D` | `#20272E` | `#4CC38A` | `#E8A13A` | `#EC5D5E` |

Contrast, every theme (today → proposed): text on card 12.8–16.3 → 14.1–16.2; muted text on a well 5.3–6.0 → 5.5–5.8;
faint 3.5–4.6 → 4.1–4.3; accent on card 3.4 (Cognac) – 16.3 → 4.7–15.9; text on the accent 4.7–17.6 → 5.1–17.2; error on
card 5.4–6.4 → 4.8–6.3. Cognac's cherry becomes a lighter cherry with dark text (white on it would be 3.9:1), and its
error leans orange so the two reds don't meet. The decoration colours (`blue`, `violet`, `green`, `orange`, `rose`) follow
the accent, text and status colours as today.

## Decisions for the owner

| # | Question | Recommendation | Touches an earlier decision? |
|---|---|---|---|
| N1 | Night colours | **The proposal above**, theme by theme (any theme can keep more of its colour) | N-287 (the night themes' colours) |
| N2 | The moving glows and the sheen | **Remove them** in every theme; the page stays still | Yes: beta65, the owner asked for "slowly moving" silk |
| N3 | The paper texture | **Off on night pages**, finer and fainter on day pages | Yes: N-290, "make every theme's texture like linen" |
| N4 | Titles | **Text colour, sentence case** (no CAPS in Crema, Zest, Pitlane, Gallery, Obsidian, Slate; no accent-coloured titles) | N-276, N-287 (the fonts' caps came with the references) |
| N5 | One primary per card | **The accent fills one button per card** (Hub: Start; Scan QR code becomes the quiet one) | No |
| N6 | The Safe card | **A plain card with the accent on its icon**, no gradient | No |
| N7 | Page explanations | **Shown until the page has been used once**, then just the title | No |
| N8 | Icons | **One family** for every theme (filled for the selected tab) | Yes: N-287 gave each theme its own icon weight |
| N9 | Fonts | **Keep each theme's display face for page titles; one text face (Geist) for everything else** | Yes: the owner's font picks (N-287, N-303, N-322) |

Order if all are yes, one part per session (CLAUDE.md › Long lists): (1) N1 + N6 + status colours; (2) N2 + N3; (3) N4 +
N5 + N7; (4) N8 + N9; then 2.1.0-rc3. N1 alone can ship in rc3 if the owner wants only that.

## REVIEW.md's open questions, after this review

D1 (a theme is colours only) and D2 (fewer themes): not needed now; the proposal keeps all 16 themes and their fonts.
**D3 (sides in a bottom bar): dropped; the side changing is the owner's core idea.** D4 (Day/Night/Auto in Settings):
still open, low priority. D5 (texture) = N3. D6 (icons) = N8. D7 (one motion set) and D8 (one tab bar): still open, not
part of the night fix. D10 (shorter opening): still open. D11 (accent fill for primary buttons in named themes) = N5.

## The owner's answers (2026-12-19, N-326)

The owner didn't like the proposal's colours: "use 60% dark, 30 light dark, and 10% bold colour rule … I am not an
expert, so review with unslop and make decision." Asked to choose between readings, the owner picked:

- **The night rule, 60 / 30 / 10.** **60 % dark:** the page, near-black with at most a hint of the theme's hue.
  **30 % "light dark":** cards, wells, bars, sheets and the hero, a lighter dark **in the theme's own colour** (deep teal
  in Tide, deep plum in Velvet, deep navy in Indigo, dark leather in Cognac …). **10 % bold colour:** the accent, **as
  bold as the day themes' accents** (cobalt, hot pink: full, saturated), made light enough to read on dark, never a glow.
  This is `personal-app-standards` §3's 60/30/10 rule; it wins over unslop's "surfaces stay neutral" (the owner's
  request comes first), and unslop's other colour rules still hold (one accent, three text roles, hairlines, no
  gradients or glows, toned status colours).
- **N1** yes, by that rule; the session decides the values with unslop. **N2** remove the glows and the sheen. **N3** the
  texture off at night (finer and fainter by day, as proposed). **N4**, **N5**, **N6**, **N8** yes. **N7** yes ("I don't
  understand this one, but … do it"; it means: the grey two-line explanation under a page's big title, e.g. "Paste a
  link, choose the quality and QEFTO saves it on this phone.", shows until the page has been opened once, then only the
  title is left). **N9** yes, but the one shared font must be "modern, rich and premium … be picky … it must be unique",
  and the owner sees **three candidates first**, on QEFTO's own screens, and picks.
- **Four parts, one per session, then 2.1.0-rc3** (CLAUDE.md › Long lists).

## The plan: four parts, then 2.1.0-rc3

Every part: pull, Live log, unslop first (CLAUDE.md › Skills), focused tests while working, screenshots cropped and
looked at, the full suite at the end, lines in CHANGELOG's `2.1.0-rc3 · not built yet` entry (with **Test this**), push
`main`, handoff, stop. Each part shows the owner before/after pictures of what it changed.

1. **Night colours, the Safe card, status colours (N1, N6).** Re-derive the seven named night palettes in
   `design/Looks.kt` by the 60/30/10 rule with `docs/redesign/tools/night_palettes.py` (change its `SPEC`: the 30 % tier
   carries the theme's hue at about OKLCH L 0.24–0.30, chroma 0.03–0.06; the accent at day-theme strength, chroma
   0.15–0.25 where sRGB allows; the page L 0.14–0.17, chroma ≤ 0.02) and render `tools/night_sheet.py` for the owner.
   Contrast as `Rc19Test` and `Beta67Test` ask (text 4.5:1 on cards and wells, the accent's words 4.5:1, titles 3:1);
   night `title` becomes the text colour (N4's colour half; the CAPS go in part 3). One toned set of status colours on
   night (`success`, `caution`, `fault`; Cognac's error leans orange, away from its cherry). Dark keeps its neutral look
   (it pairs with Light), status colours only. The Safe card (`SafeCard` in `CloudHomePage.kt`, `safeColours` in
   `design/Tones.kt`): a plain card with a hairline and the accent on its icon, in every theme. **Also in this part:** the
   three font candidates for N9 (see part 4) rendered on mock QEFTO screens and sent to the owner, so the pick is ready
   by part 4.
2. **No glows, no night texture (N2, N3).** `design/Silk.kt` (`paintSilk`: the two glows and the sheen go, in every
   theme; the page is still) and `QeftoLook.silk`; the texture (`design/Textures.kt`, `Backdrop.kt`): none on night
   looks, finer and fainter on day looks; keep the frost on cards and the scroll edge working (rc21/rc22 screenshot
   tests).
3. **Titles, one filled button, page explanations (N4, N5, N7).** `ThemeType`: no CAPS in any theme; page titles in the
   text colour in every theme (Pitlane's violet title goes). One filled (accent) button per card, every side: Hub's
   "Hub is off" card keeps Start filled, Scan QR code becomes the quiet one; look for every other card with two filled
   buttons. `LargeTitle(title, summary)` (`ui/shell/Page.kt`, 19 pages pass a summary): the summary shows until that
   page has been left once, then never again (remember per page, like `TabDots`/`Tips`); the tour and empty states keep
   their words.
4. **One icon family, one shared font, then 2.1.0-rc3 (N8, N9).** Icons: one family at one weight for every theme
   (`IconKind`, `design/PhosphorIcons.kt`), filled only for the selected tab. Font: **Host Grotesk** (the owner's pick, N-329) from part 1's three
   candidates becomes the text face of every theme and of Light and Dark; each named theme keeps its display face for
   page titles; the wordmark stays Inlay. Candidates must be SIL OFL (bundled as TTF in `res/font`, listed in
   `licenses/ThemeFonts-OFL.txt`), not already in QEFTO, with real 400/500/600 weights, tabular figures and good
   Latin coverage; start the shortlist from Mona Sans, Host Grotesk, Funnel Sans, Schibsted Grotesk, Wix Madefor Text,
   Onest and Rethink Sans, check each one's licence and look before showing three. Then bump to **2.1.0-rc3**
   (versionCode 354), lint, build, sign with the owner's key, send.

## Part 1, done (2026-12-19, N-327)

Pictures: `img/night-2.1.0-part1.jpg` (a mock: today and the 60/30/10 target, glows and texture left out) and
`img/before-after-part1.jpg` (the app's Cloud home before and after, from `Design1Test`: the glows, the texture and the
home card's accent glow are still on until part 2, so the page doesn't read as near-black yet); values with every check:
`night-2.1.0-part1.json`; generator: `tools/night_palettes.py` (its `SPEC`, `STATUS` and `LEAN`), sheet: `tools/night_sheet.py`.

| Theme (accent) | page 60 % | card 30 % | well | text | accent 10 % | success | caution | error |
|---|---|---|---|---|---|---|---|---|
| Dark (unchanged) | `#0B0B0D` | `#17171A` | `#242428` | `#F4F4F7` | `#F4F4F7` | `#65D68A` | `#FAAF58` | `#F9736F` |
| Obsidian (molten gold) | `#0C0A07` | `#31281E` | `#3D3429` | `#F7F1E9` | `#FBBE21` | `#65D68A` | `#FE955C` | `#F9736F` |
| Velvet (champagne) | `#130A11` | `#41203A` | `#4D2C46` | `#F7EFF5` | `#FFBA7D` | `#65D68A` | `#E4D65F` | `#F9736F` |
| Tide (glowing cyan) | `#031011` | `#02353A` | `#0B4147` | `#E9F4F6` | `#05E3E5` | `#65D68A` | `#FAAF58` | `#F9736F` |
| Aurora (mint glow) | `#0A0A13` | `#2A274B` | `#353358` | `#F1F1FA` | `#4FF3A4` | `#97DB55` | `#FAAF58` | `#F9736F` |
| Indigo (saffron) | `#090D16` | `#18274B` | `#233258` | `#EEF2FA` | `#FFA844` | `#65D68A` | `#E4D65F` | `#F9736F` |
| Cognac (cherry) | `#130B07` | `#392113` | `#452C1D` | `#F9F0EB` | `#F44657` | `#65D68A` | `#E4D65F` | `#FE955C` |
| Slate (signal yellow) | `#0B1014` | `#20303B` | `#2B3C47` | `#EBF3F9` | `#F8E532` | `#65D68A` | `#FE955C` | `#F9736F` |

- **60 %**, the page: OKLCH L 0.145–0.17, chroma ≤ 0.02 in the theme's hue. **30 %**, cards, wells, lines, the hero
  (the Meniscus bar and the hub's toasts) and sheets: L 0.275–0.30, chroma 0.03–0.07 in the same hue (Obsidian 0.022, below) (smoked bronze,
  plum, deep teal, violet night, navy, leather, blue slate). **10 %**, the accent: chroma 0.14–0.21 at L 0.65–0.91 (Velvet 0.11, below),
  its words the page's black (5.4:1 on Cognac's cherry, 10–15:1 elsewhere). Titles are the text colour.
- **Choices the rule left open (unslop):** the glass themes (Obsidian, Velvet, Tide, Aurora) draw cards at 62 % over the
  page, so their tier sits at the top of the range and lands near L 0.24 on screen; Obsidian keeps the faintest hue
  (chroma 0.022, smoked glass), or its gold on brown would read as Cognac; Velvet's champagne is as bold as sRGB allows
  at a lightness that reads (chroma 0.11), a richer champagne rather than a change of colour; Indigo's saffron leans
  orange (hue 66) to stay apart from Obsidian's gold (84) and Slate's yellow (103).
- **Status colours:** one toned family of six, lighter than unslop's #4cc38a/#e5484d so they read 4.5:1 on the lighter
  cards, chroma ≤ 0.18 (rc19's were up to 0.25): green `#65D68A`, lime `#97DB55`, amber `#FAAF58`, orange `#FE955C`,
  yellow `#E4D65F`, red `#F9736F`. Each theme takes three: green, amber and red where its accent leaves them free; a
  status whose hue the accent takes uses its neighbour (caution orange beside Obsidian's gold and Slate's yellow, yellow
  beside Velvet's champagne and Indigo's saffron; Cognac's error orange beside its cherry, its caution yellow; Aurora's
  success lime beside its mint).
- **Dark** keeps its neutral look (it pairs with Light): only its status colours are the new set.
- **The Safe card** (N6), every theme: the theme's own raised card, the lock in `safeKey` (the accent, or violet where
  Light's and Dark's accent is black or white), the words in the text colours.
- **Also following the colours:** the seven night themes' app icons (`tools/logo/icons.py`: each opening ends on its icon,
  beta85) and launch screens (`tools/logo/splash.py`).
- **Not in part 1:** the glows and the sheen still move and the texture still shows (part 2); the home card's soft
  accent glow behind its number (`toneCard`) is the same kind of glow and goes with them in part 2; CAPS titles stay
  until part 3.

### N9: the three font candidates (picture `img/fonts-2.1.0.jpg`, generator `tools/font_candidates.py`)

From the plan's shortlist, all SIL OFL (Google Fonts), none in QEFTO: **Mona Sans** (GitHub with Degarism, 2024; width and
weight axes; single-storey a; the most distinctive), **Host Grotesk** (Element Type, 2024; spacious Swiss grotesk, figures
tabular by default; the calmest), **Schibsted Grotesk** (Bakken & Bæck, 2022; compact editorial grotesk; the most words per
line). Each has real 400/500/600, tabular figures (`tnum` or tabular by default) and Latin Extended. Left out: Wix Madefor
Text (no tabular figures), Funnel Sans (the thinnest Latin coverage, 370 glyphs), Onest (its y reads as Cyrillic у),
Rethink Sans (too close to DM Sans and Manrope, already in QEFTO). The owner picks before part 4.

**The owner's pick (2026-12-19, N-329): Host Grotesk.** Part 4 makes it the text face everywhere (each named theme keeps
its display face for titles; the wordmark stays Inlay).

## Part 2, done (2026-12-19, N-328)

Pictures: `img/before-after-part2.jpg` (the Cloud home in Dark and the seven named night themes: part 1's result above,
part 2's below, from `Design2Test`) and `img/texture-day-part2.jpg` (the day weave at phone size, before and after).

- **N2, no glows and no sheen, in every theme.** The silk (`Silk.kt`: `paintSilk`, `QeftoLook.silk` and the 20 fps
  timer) is gone: every page is its own colour and holds still, the opening too. Dark's two faint spectrum glows
  (`qeftoField`) went with it, as did the home card's accent glow (`toneCard`) and the three glows behind a theme's hub
  page (`themed.css`). Kept as light from real content: the player's light from a cover (none without one: it was a fixed
  violet) and the watch page's ambient; kept as allowed tone shifts and feedback: the cards' top sheen and a held
  button's glow.
- **The player's no-cover art:** the theme's card with the note in its muted colour, where a pink, violet, blue and
  green gradient was (unslop: no hue gradients on surfaces).
- **N3, no texture at night.** Dark and the seven named night themes have none (`Textures.all` holds the day themes
  only); the hub's pages follow (`WebThemes`, `theme-check.mjs`).
- **Finer and fainter by day.** One tile still (N-290): 168 threads a tile (was 112; a thread every 2.1 dp, was 3.2) and
  half the slow mottling, at the same 360 dp so the repeat isn't seen; half rc22's strengths in every day theme. WebP
  quality 75 keeps it at 370 KB (Rc18Test's 400 KB).
- **unslop:** pass 2 (colour) and pass 9 (motion): "remove colored glows, radial color washes and blobs behind content"
  and "remove motion that loops for no reason". The texture stays by day only because the owner chose it (N3); unslop
  alone would drop it ("do not swap one trend for another like … grain").
- **Not in part 2:** the hub's plain Light and Dark pages (`hub.css`, their own older look with soft grey glows and
  metal gradients) are left as they are; CAPS titles, one filled button and page explanations are part 3.

## Part 3, done (2026-12-19, N-330)

Picture: `img/before-after-part3.jpg` (the Hub page with the hub off, in the six themes that set titles in capitals and in
Matcha and Murano, whose titles had their own colour: before above, after below, from `Beta65Test`; in the after row only
Crema, the first visit, still shows the Hub's explanation). `Design3Test` writes `design3-*.png`.

- **N4, titles.** No capitals in any theme (`ThemeType.caps` is gone; the hub's `--caps` too): Crema, Zest, Pitlane,
  Gallery, Obsidian and Slate write "Download", not "DOWNLOAD". Page titles are drawn in the text colour (`ink`) in
  every theme, in the app and on the hub's pages: Pitlane's violet, Matcha's forest and Murano's oxblood went (the night
  themes' were their text colour since part 1). `palette.title` keeps the second colour for the opening, which ends on
  the app icon (its tile is that colour). The display faces, their weights
  and tracking stay; the fonts are part 4. unslop pass 5: "Sentence case everywhere"; pass 2: the accent for what you can
  act on.
- **N5, one filled button per card.** A sweep of every `ButtonKind.Primary` in the app found three places with two
  filled at once: the Hub card with the hub off (Start, Scan QR code, then Connect), the "Keep QEFTO connected" window
  (Done and Allow) and You (Done and the account card's Connect Telegram, Log in again or Reconnect). Now Start is the Hub
  card's fill, Scan QR code a `Secondary` like Screenshot beside it, and once the join form has an address and a code,
  Connect is filled and Start steps back; Done is filled only when its window has nothing else to do. The plan said Scan
  QR code becomes "the quiet one": in QEFTO's own button kinds (beta80, the owner's "by action") `Quiet` is for leaving
  (Cancel, Not now), so it's a `Secondary`, the soft tint. unslop pass 6: "One primary action and at most one secondary".
- **N7, page explanations.** `LargeTitle(intro = PageIntro(key, text))` on 30 pages, every side; `summary` stays for live
  lines (counts, a folder's path, the account, "To Docs."), which always show. An explanation shows for the whole first
  visit and is marked read when the page is left (`ui/shell/PageIntros.kt`: the page scaffolds give each page a
  `PageVisit`, so a list dropping the title's row off screen isn't leaving, and a rotation isn't either). Queue and Backup
  explain only while empty. Going into a folder counts as leaving a folder picker's top page.
- **Seen, left as they are:** the broadcast page's small uppercase "eyebrow" with gradient letters and the menu titles in
  `watch.css` (the hub's own Watch page in a browser, not a page title), and the weights 700–900 of several display faces
  (unslop: 400–600), which go with the fonts in part 4 if at all. No way to bring the explanations back except clearing
  QEFTO's data (not asked).

## Part 4, done (2026-12-19, N-331)

Picture: `img/before-after-part4.jpg` (the Download page in Light, Crema, Pitlane, Dark, Tide and Cognac: before above,
after below, from `Design4Test.downloadPages`, before rendered on `cc5cb60`). `Design4Test` writes `design4-*.png`.

- **N8, one icon family.** The review was wrong about the cause: the icons never switched with the theme. A theme's
  `IconKind` was set but never read (N-157); You → Style's Icons pick (QEFTO's own, the default, or a Phosphor weight)
  draws every theme. Asked, the owner chose to keep that pick. So the unused `IconKind` and `QeftoLook.icons` are gone,
  and the selected tab's icon is drawn filled in both tab bars when a Phosphor weight is picked (`PhosphorIcons.filled`,
  `QeftoIcon(filled = true)`; the generator `tools/icons/phosphor.py` writes it too). QEFTO's own icons have no filled
  version, so with them the selected tab stays as it was, marked by its pill or ball. unslop pass 3: one set, one
  stroke; the fill is a state, like the pill (`pro-rules.md`: "one icon style per hierarchy level").
- **N9, Host Grotesk.** The text face of every theme and of Light and Dark (where it also sets the titles, 600 at
  -1.0 sp in place of Geist's 700 at -1.4 sp), and of the hub's pages. Cut from Google Fonts' variable font
  (SIL OFL) to Latin and Latin Extended, TTF at 400, 500 and 600; its figures are tabular by default and every weight has
  the same widths, so nothing reflows when a word's weight changes, and it sets about as wide as Geist (a smaller
  x-height, so it reads calmer at the same size). Weights, as in the picture the owner chose from: 400 to read, 500 for
  captions (were 600), 600 for headlines, labels and buttons. unslop pass 5: one family for the interface plus one
  display partner; 400–600. Each named theme keeps its display face, weight and tracking; the wordmark stays.
  The hub: a theme's pages load `theme_host_grotesk_*.ttf`; the plain Light/Dark pages and the Watch page load the
  variable `host-grotesk.woff2` (300–800, since their CSS asks for in-between weights such as 570 and 650).
  `tools/hub/theme-check.mjs` checks it loads at phone, zoomed and desktop sizes. The fourteen text faces and Geist are in
  `removed_features/fonts-2.1.0/` (README: how to restore).
- **Seen, left as they are:** the display faces' 700–900 weights (the owner picked each face; changing them is a new
  question, not N9), the unread `MotionKind` and `BarKind` beside `IconKind` (not part of N8), and, found while checking
  the hub: on the plain Light hub page in a browser the floating "Not encrypted" note has brown words on a dark brown band
  (hard to read, at every size; the same before this part: `hub.css`, the floating note's rules after line 436 override
  Light's `.plain-note` colours). Told to the owner; not changed here.


## Buttons, done (2026-12-20, N-340)

The owner's prompt (Material geometry × frosted glass; STATUS › Bucket list 7). The audit and direction were shown first
and answered (go ahead; icon buttons as rounded squares; fields unchanged). Picture: `img/buttons-before-after.jpg`
(every kind in Light, Dark, Cobalt and Linen, on a card, the page and a picture; from `ButtonGlassTest`).

**Audit (buttons only).** Capsules everywhere (`QeftoRadius.control`/`chip` 999 dp; notice answers, countdown, profile
pill); beta27's ring rippling 10 dp outside a released button (`tapPulse`); the squish that overshoots (`liquidPress`,
"like iOS 27's liquid glass"; deeper and bouncier in Playful and Electric); the icon's swell on release (`tapPop`); the
segmented highlight stretching 18 % and squashing like a blob; the notices' held glow and running edge line
(`pressGlow`); icon-only buttons as 48 dp circles, the FAB on a 14 dp shadow, the transport button's halo; opaque blobs
over pictures; a flat white 8 % press wash in every theme and no focus ring.

**Direction.** Product: QEFTO downloads, converts, keeps and shares one person's media from their phone. Character:
exact, tactile, quietly warm. World: a camera body, whose focusing screen is ground glass (frosted) set in machined
controls. Moments: the one Primary per card keeps the theme's bold colour; every other button is quiet glass.
Signature: one hairline of light along a glass button's top edge that dims while the button is held, as a key seating
down.

**Passes.** Spacing: sizes, paddings and 48 dp targets kept (the prompt: preserve dimensions). Colour: the glass is the
theme's own surface over what's behind (72 % by day, 70 % by night), tinted 7 %/10 % toward its words, hairline 8 % (the
6–10 % range); the main action solid. Icons: unchanged. Copy: unchanged. Type: unchanged. Layout: unchanged. Details:
12 dp for buttons with words, 10 for chips and links, 14 for icon buttons, 16 for the FAB; the segmented highlight 8 dp
inside its 12 dp track (nested radius); a button in a round-ended container keeps round ends. Visuals: none added; the
transport button's halo removed. Motion: one curve (unslop's), press in 90 ms and out 200 ms, a ripple from the finger,
no scale, no bounce, no glow; reduced motion keeps the tint without the ripple.

## Buttons without the bubble, done (2026-12-20, N-349)

The owner after rc7: "the buttons are still feeling like air bubble", with their buttons prompt again and "ignore [the
shapes, positioning and other things] and just redesign the buttons UI as Material x frosted glass". Picture:
`img/buttons-rc8-before-after.jpg` (Light, Dark, Linen and Cobalt; rc7 left, rc8 right; from `ButtonGlassTest`).

**Audit (rc7's renders).** Motion was already calm on the kit's buttons (N-340: tint and ripple, no scale). What read as a
bubble was light: a white stroke along the top half of every outline (85 % by day), which on rc6's pills and circles
curved round the ends into a bubble's highlight over a darker lower rim, so a flat button looked convex; a 22 % white
line inside the main action's top (glossy plastic) over a 6 dp shadow (lifted, inflated); the FAB's 10 dp shadow; the
switch's knob stretching like a drop and overshooting, with a rainbow bloom; a 20 % white ring round the video play
button.

**Direction.** Unchanged from N-340 (a camera body: ground glass in machined controls), with the signature cut down:
the light along the top is a night-only hairline on the flat of the edge, so nothing round ever shines.

**Passes.** Spacing, type, icons, copy, layout: unchanged (the owner's limit). Colour: unchanged shares. Details: one
hairline all round, the same top and bottom; the error edge 14 %. Visuals: the main action flat colour; shadows by day a
hairline (3 dp / 1 dp, 10 %) and the FAB's restrained (8 dp / 2 dp, 12 %). Motion: the switch slides in 200 ms on the
one curve, no stretch, no overshoot, no bloom.
