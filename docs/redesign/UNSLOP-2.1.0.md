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
