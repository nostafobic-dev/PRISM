# Crema and Gallery (removed in 2.1.0)

**What they were:** two day themes. Crema (butter yellow, espresso brown and cobalt; flat blocks, playful motion, the
Meniscus bar, Archivo Black titles) came in beta65; Gallery (raw linen, bottle green and crimson; flat blocks, calm
motion, the glass bar, Space Grotesk titles) in rc12. Each had its opening, app icon, splash colours and texture
strengths.

**Why they went (owner, 2026-12-19, answering the rc3 bug list's Q8, N-332):** "also remove the day themes Crema and
Gallery entirely, icons too". Done in the rc3 list's part 6 (N-338). Day keeps Light, Linen, Matcha, Zest, Murano and
Pitlane.

**What stays in the app on purpose:** their launcher aliases (`.IconCrema`, `.IconGallery` in `AndroidManifest.xml`),
off and showing Light's icon. Removing an alias that a phone had turned on would drop QEFTO from its launcher;
`AppIcons.moveOffRetired` moves such a phone to Light's icon at the next start. `QeftoLooks.retired` opens both as
Light. Their makers in `tools/textures/textures.py` stay (that file keeps every theme's texture for the record; only
Linen's is written).

**Files here:**

- `Looks-removed.kt.txt`: their font families, `ThemeType` entries and `QeftoLook` blocks (from `design/Looks.kt`).
- `IntroScenes-removed.kt.txt`: their two openings (from `IntroScenes.kt`); their `IntroStyle` sizes were
  `Crema(36.sp, 0.sp)` and `Gallery(48.sp, 1.sp)`.
- `WebThemes-removed.kt.txt`: their font lists and `faces` lines (from `WebThemes.kt`).
- `Textures-removed.kt.txt`: their lines in `Textures.all` (from `design/Textures.kt`).
- `Glass-removed.kt.txt`: `BUTTON_FILL_FLOOR` as it was (Gallery's muted grey needed 87 % of its card under a button
  tile, `Rc28Test`).
- `icons-removed.py.txt`: their lines in `tools/logo/icons.py`'s `themes`.
- `app/res/drawable/ic_qefto_launcher_<theme>.xml`, `app/res/mipmap-anydpi/ic_qefto_<theme>.xml`: their app icons.
- `app/res/font/`: Archivo Black 400 (Crema's titles) and Space Grotesk 700 (Gallery's titles), SIL OFL (notices in
  `licenses/ThemeFonts-OFL.txt`).

**To put one back** (Crema as the example):

1. Move its files back: `git mv removed_features/themes-2.1.0/app/res/<folder>/<file> app/src/main/res/<folder>/` for
   its icon and font.
2. Paste its font family, `ThemeType` and `QeftoLook` back into `design/Looks.kt`; add it to `QeftoLooks.all` and take
   it out of `QeftoLooks.retired`. Paste its font list and `faces` line back into `WebThemes.kt`, its texture line into
   `Textures.all` (and, for Gallery, its `BUTTON_FILL_FLOOR` entry into `design/Glass.kt`).
3. Add its line back to `themes` in `tools/logo/icons.py` and run `python3 tools/logo/icons.py .`; give its alias in the
   manifest its own icon again (`@mipmap/ic_qefto_crema`); add it to `AppIcons.tiles` and `marks`.
4. Run `python3 tools/logo/splash.py .` (it reads `QeftoLooks` from `Looks.kt` and writes the splash styles).
5. Paste its opening back into `IntroScenes.kt`: its `IntroStyle` entry and its line in `drawIntro`'s `when`.
6. Update the theme counts and lists in `Beta65Test`, `Beta85Test`, `Beta87Test`, `Rc3Test`, `Rc16Test`, `Rc19Test`
   and `Rc28Test`.
