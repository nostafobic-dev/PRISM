# Qefto in Bangla (2.1.1): drafts, the test version and the plan

The owner, 2026-12-23: *"Before fdroid fixes, I wan't to add multiple language support for qefto, starting with Bangla, and we'll add other's later on. For, 2.1.1, we'll add the EN/BN language switch option in "You" section … the github repo, app, and privacy policy. Make a demo of every page and show me, I'll decide what word to select. And use modern bangla free fonts that matches qefto's licence … humanized … Make a EN/BN translate comparison … by making an artifact … Don't try to make everything at one. I'm here to help, I'll help you decide. (I meant everything, even the images too …)"*

**Parts 2 (M487), 3 (M489), 4 (M491), 5 (M494) and 6 (M496) are in the app: all of it is in Bangla.** The owner chooses the words and the font on the comparison page (an artifact on claude.ai, private to them; its link is in the session's chat, not here). A Claude session reads the choices from that page's database (collections `picks`, `fixes`, `notes`), or the owner pastes "Copy my choices" into the chat.

| File | What it is |
|---|---|
| **`choices.md`** | **What the owner chose and rewrote (2026-12-24): all 40 choices, 51 lines, a note. Comes before every draft here** |
| `words.js` | The 39 key words with their options; the first of each is Claude's pick |
| `bn.tsv` | The app's text so far, in the owner's words since 2026-12-24: English, a tab, Bangla. `{n}` is a number, `{}` any part, `{=}` a part that keeps its English digits, `{2}` the second part. The app's own file, `res/raw/lang_bn.tsv`, is written from it by `tools/lang.py`: never edit that one |
| `README.bn.md`, `INSTALL.bn.md`, `GUIDE.bn.md`, `PRIVACY.bn.md` | In the repository's first folder since part 7 (the drafts that were here grew into them) |
| `test-version.patch` | The throwaway test version (never merge it): `Bn.kt` looks each text up where it's drawn, and `LangKit.kt`, `Lang*Test.kt` and `Shots*Test.kt` draw every page in either language. The pictures' words in it (`pages-bn.mjs`, `store-bn.mjs`) are the owner's since M486, for the ten pictures on the comparison page |
| `tools/tl.py`, `tools/lang.py` | **For parts 3 to 6:** find and wrap the texts in the code, then write the app's Bangla file (below) |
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
2. **Done (M487, N-387).** **The language system and the switch** in You under Settings (English · বাংলা, the whole app at once), the font, digits, `tr` and its test, the frame (sides, tabs, top bar), You and the first start. The owner's picks are in (`choices.md`).
3. **Done (M489, N-388).** **Media and the player**, download notifications, Media's settings.
4. **Done (M491).** **Cloud and the Safe**, their notifications, `OpeningProgress`, the upload sheet in `OpenWith`, and what Cloud and Files share: the lists and selection (`Explorer`), `MediaGrid`, the picture viewer, the albums, the pick-apps page.
5. **Done (M494).** **Files**: `FilesScreen.kt` (its browser, Search, Clean, Apps, settings) and `files/`.
6. **Done (M496, N-393).** **Hub**, Share, Broadcast, Watch, and the pages a browser opens. Also the names Android shows for Qefto's own windows (`android:label` in the manifest: "Qefto quick download", "Upload to Qefto Cloud"…): `strings.xml` and `values-bn`.
7. **Done (N-394).** **Documents and pictures:** `README.bn.md`, `INSTALL.bn.md`, `GUIDE.bn.md`, `PRIVACY.bn.md` (in the app too; `PrivacyPolicy.VERSION` stays, the owner: "don't ask them to agree again"), `fastlane/metadata/android/bn-BD`, a Bangla edition of every picture.
8. **2.1.1:** the full suite, one APK for the owner to read through, then the release. The F-Droid work (N-386) follows.

Each part: the pages in both languages on the comparison page first, then the owner's word, then the code.

**Answered (2026-12-24, `choices.md`):** every question so far. The owner has seen every page of parts 3 to 6 on the comparison page and said to finish them all before the APK, so there's no need to show each part first; tell them what's new in it afterwards.

## How to add or change a text

1. Read the comparison page's database for anything newer than `choices.md` (its link is in Claude Code's memory for this repo).
2. `python3 docs/redesign/bangla/tools/tl.py list <files>` prints the part's texts without Bangla (names as in `AppChrome 'design/*'`; `count` instead of `list` for the size). Write them into `bn.tsv` in the owner's words. What isn't for people to read goes into `tools/ignore.txt`.
3. `tl.py apply <files>` wraps every text that has Bangla. Read the diff. **STATIC** lines are in lists and enums: `msg("…")` there, `tr(…)` where it's shown (a getter, as in `Destination.kt`). **REMEMBER** lines need `QeftoLang.current` among the keys.
4. By hand: sentences put together from pieces become one whole sentence per case; `num(…)` around `Formatter.formatShortFileSize`, times and percentages; texts used as data (`== "Hub"`, a log line, a saved value, a file name) stay in English; words measured before they're drawn use `style.forText(text)` (`Explorer.kt`, `ClockDial.kt`, `AlbumsUi.kt`, `CloudHomePage.kt`). A new toast's glyph comes from its English words, so it needs nothing.
5. `python3 docs/redesign/bangla/tools/lang.py` writes `res/raw/lang_bn.tsv` and names what's missing. `LangTest` checks the same.
6. Pictures in a class of their own on `BanglaPages` (`BanglaMediaScreensTest.kt`): Bangla by day and night, and a narrow phone with larger text (320 dp, 1.3). `shoot` fails on a word left in English, cut or broken in two. Then the full suite, CHANGELOG under 2.1.1, push. No APK.

**One English text, one Bangla line:** `bn.tsv` is one list for the whole app, so before adding a short shared text ("{} of {}", "Off") look for it; `lang.py` stops where two lines differ. Another meaning gets `trAs`.

**Saved, thrown and logged texts (N-388):** `msg("… {}", part)` where they're written, `told(…)` where they're shown, `told(userError(e))` for an error. `tl.py` leaves `error(…)`, `IOException(…)`, `check(…) { … }` and log lines to you: a `tr` there would put Bangla into the log. After `apply`, look for a folder's or section's name it wrapped (`section = tr("Cloud")`, `"Documents"`): those are data. A typed number or code goes through `latinDigits`. Media's own (`MediaEngine`, `Storage`, `OutboundPolicy`) are done, so another side only needs `told` where it shows them. Times and dates: `timeText`, `momentText`, `dateTimeText`, `agoText`, `languageName` (`design/Dates.kt`), not Android's.

Words too long for a narrow phone: `fitted(words, style, room)` (`design/Controls.kt`) sets them a little smaller together; two buttons side by side stand in a `ButtonRow` or a `FlowRow`. A test that looks a button up in the source by its English words reads it with `File.inEnglish()` (`LangTest.kt`).

**The pages a browser opens (part 6, N-393):** texts in `index.html` and `watch.html` need only their line in `bn.tsv`; in the scripts, `t("… {}", part)` (`say` in `watch.js`), `told(…)` around what the hub answers, `num(…)` around written numbers. `lang.py` then writes `assets/hub/words.txt` too. Check with `WebWordsTest`, then `node tools/hub/bangla-check.mjs`. The names Android shows itself are in `res/values/strings.xml` and `values-bn`.
