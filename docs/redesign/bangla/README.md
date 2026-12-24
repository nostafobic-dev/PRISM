# Qefto in Bangla (2.1.1): drafts, the test version and the plan

The owner, 2026-12-23: *"Before fdroid fixes, I wan't to add multiple language support for qefto, starting with Bangla, and we'll add other's later on. For, 2.1.1, we'll add the EN/BN language switch option in "You" section … the github repo, app, and privacy policy. Make a demo of every page and show me, I'll decide what word to select. And use modern bangla free fonts that matches qefto's licence … humanized … Make a EN/BN translate comparison … by making an artifact … Don't try to make everything at one. I'm here to help, I'll help you decide. (I meant everything, even the images too …)"*

**Nothing here is final, and no app code has changed.** The owner chooses the words and the font on the comparison page (an artifact on claude.ai, private to them; its link is in the session's chat, not here). A Claude session reads the choices from that page's database (collections `picks`, `fixes`, `notes`), or the owner pastes "Copy my choices" into the chat.

| File | What it is |
|---|---|
| **`choices.md`** | **What the owner chose and rewrote (2026-12-24): all 40 choices, 51 lines, a note. Comes before every draft here** |
| `words.js` | The 39 key words with their options; the first of each is Claude's pick |
| `bn.tsv` | The app's text so far, in the owner's words since 2026-12-24: English, a tab, Bangla. `{n}` is a number, `{}` any part, `{=}` a part that keeps its English digits, `{2}` the second part |
| `README.bn.md`, `PRIVACY-start.bn.md` | Drafts of the GitHub page and the beginning of the privacy policy. Links to other `.bn.md` files don't work yet |
| `test-version.patch` | The throwaway test version (never merge it): `Bn.kt` looks each text up where it's drawn, and `LangKit.kt`, `Lang*Test.kt` and `Shots*Test.kt` draw every page in either language. The pictures' words in it (`pages-bn.mjs`, `store-bn.mjs`) are the owner's since M486, for the ten pictures on the comparison page |
| `tools/` | `mk_tests.py` (writes the `Lang*Test.kt` classes), `hub_bn.json` (the hub's page in a browser), `cut_fonts.py` and `metrics.py` (the Bangla font, cut to Bangla letters, its lines as high as Host Grotesk's), `run.sh` (draws pages), `pics.sh` (the ten GitHub and store pictures), `missing.py` (texts in a Kotlin file that have no Bangla yet), `cut_anek.py` (the font from npm), `part2.tsv` (part 2's texts that no picture shows), `build2.py`, `template2.html`, `plan2.html` and `check.mjs` (the comparison page since part 2; `build2.py` still reads its list of pages from `build.py`) |

To draw the pages again: a worktree at commit `a28d44d`, `git apply test-version.patch`, delete the other test classes there except `PhotoTestKit.kt` (they are only slow to build), then `run.sh bn '*Lang*'` (4 to 5 min for all 43 pages) and, for the pictures, `run.sh bn '*ShotsATest*' '*ShotsBTest*' '*ShotsCTest*' '*HubThemesTest*'` and `pics.sh` (1 min each; copy `readme-store-hub-code.txt` to `bn-store-hub-code.txt` in between). The scripts hold the scratchpad paths of the session that made them: change those first.

## What the test version showed

- **Size of the job:** up to about 2,800 different texts (17,000 words; a rough count that still has some log lines in it) written straight into 211 Kotlin files, `strings.xml` holds only the app's name; about 12,000 words of documents; the hub's web pages; 14 GitHub and 9 store pictures, all drawn by `tools/readme/`, so each can have a Bangla edition.
- **The font needs no change to the themes** (tried only in the tests, as Android 16 draws it; not on a phone, and Android 11 is still to check): `Typeface.CustomFallbackBuilder` keeps each theme's own Latin face and takes only Bangla letters from the Bangla one. Its line metrics must be set to Host Grotesk's, or numbers and units in one row stand at different heights.
- **Letter spacing must be 0 in Bangla:** the letters hang from one line, and tracking breaks it.
- **One English word can need two in Bangla:** "Done" is a button (ঠিক আছে) and a finished download (শেষ). The table needs a context for those.
- **Sentences put together from pieces** ("in $folders folder" + "s") don't translate: each needs to be one whole sentence with places for the numbers.
- **Digits:** codes, PIN codes to type elsewhere, ports, addresses, wallet and account IDs stay 0–9 always. Units stay in English letters (৩.২ GB; the owner), so check what Android's own `Formatter` and `DateUtils` write once the app's language is Bangla. A looked-up text must never be a file's, folder's or person's name, so the lookup can't stay where text is drawn; it goes where each text is written.

## How to build it (proposed)

`tr("Queue download")` where a text is written, English staying in the code as the key, and one file per language with the translations. Against Android's `strings.xml`: some 2,800 names to invent and a `Context` in places that have none (engines, notifications, models), the code harder to read, and every line of 211 files at risk. A unit test does what lint would: every `tr` text has a translation, the same places for numbers, and no unused lines. The phone's own per-app language page (Android 13 and later) works with either. Android's `res/values-bn` is still used for the few texts Android reads itself (shortcuts, tiles, the share sheet's name).

## Parts (one per new session; one APK at the end, versionCode 377 or later)

1. **This one:** the test version, words, fonts, the first drafts, the comparison page.
2. **The language system and the switch** in You under Settings (English · বাংলা, the whole app at once), the font, digits, `tr` and its test, the frame (sides, tabs, top bar), You and the first start. The owner's picks are in (`choices.md`).
3. **Media and the player**, download notifications.
4. **Cloud and the Safe**, their notifications.
5. **Files**, albums, Clean, Apps.
6. **Hub**, Share, Broadcast, Watch, and the pages a browser opens.
7. **Documents and pictures:** `README.bn.md`, `INSTALL.bn.md`, `GUIDE.bn.md`, `PRIVACY.bn.md` (in the app too: a new `PrivacyScreen.VERSION` only if the owner agrees), `fastlane/metadata/android/bn-BD`, a Bangla edition of every picture.
8. **2.1.1:** the full suite, one APK for the owner to read through, then the release. The F-Droid work (N-386) follows.

Each part: the pages in both languages on the comparison page first, then the owner's word, then the code.

**Answered (2026-12-24, `choices.md`):** every question so far. Part 2's pages are on the comparison page (M486); **its code waits for the owner's "go".**

## Part 2, step by step

1. **Show first, build after. Done (M486), waiting for the owner's "go":** read the page's database first, they may have changed lines there. What was asked: draw the pages again with today's `bn.tsv` and update the comparison page (its link is in Claude Code's memory for this repo, not here). The owner's choices are kept under each English text, so keep the page's database and the texts' keys. Point out the words Claude carried further (end of `choices.md`), the switch in You, and the first start.
2. **The first language (the owner, 2026-12-24: "yes, open in Bangla if the phone is in Bangla"):** a fresh install opens in Bangla if the phone is in Bangla, otherwise in English, with the choice on the first page of the welcome tour too. People who update keep English until they switch.
3. **The language system:** `tr`, one file per language, a context for words like "Done", whole sentences with places for numbers, Bangla digits, and the test that finds a missing or unused line. File, folder and people's names never go through it.
4. **The font:** Anek Bangla at 400, 500, 600 and 800 (`tools/cut_fonts.py`, then `metrics.py`; about 160 KB each), as the fallback behind every theme's own face, with no letter spacing for Bangla. Its copyright line goes into `licenses/ThemeFonts-OFL.txt` and the README's credits.
5. **The switch** in You under Settings (English · বাংলা), then the texts of the frame, You, the welcome tour and the first privacy page.
6. **Checks:** every page in both languages, larger text, a narrow phone, TalkBack reading Bangla, English exactly as before. Full suite, `SKELETON.md`, CHANGELOG with **Test this**, no APK (CLAUDE.md › Long lists).

**Found while drawing part 2's pages (M486), to build into its code:**

- **The welcome tour's first page:** the choice (`GlassSegmented`, English · বাংলা, 240 dp) stands under the text. On a narrow phone with larger text (320 × 568 dp, 1.3) the picture must take what's left after the words, or the choice is squeezed to a line: the layout in `test-version.patch` › `WelcomeTour.kt` does that, checked in both languages and in Orchid.
- **You on that narrow phone:** "আপনার ক্লাউডে" breaks letter by letter beside "১৭ GB · ৪৯৭টি ফাইল". Put the size under the label when both don't fit. Not fixed in the test version.
- **Two small choices by Claude, shown to the owner:** version numbers keep 0–9 (they match the release on GitHub), and theme names are written in Bangla letters.
- **Texts no picture shows** (112: the first start, the frame's short messages, You's account, themes, app icon, style, lock, log and about) are in `bn.tsv` under "# part 2" and on the comparison page. The tips' words aren't drafted yet; the Background guide belongs to part 4.
- **To ask:** people who update keep English, so someone on a Bangla phone may never notice the switch. Claude suggests one tip, once, that points to it.
