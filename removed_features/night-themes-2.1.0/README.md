# rc19's seven night themes (removed in 2.1.0)

**What they were:** Obsidian, Velvet, Tide, Aurora, Indigo, Cognac and Slate, the night themes that came in rc19
(N-287) and were rebuilt in 2.1.0 part 1 by the owner's 60/30/10 rule (N-327: a near-black page, cards a lighter dark
in the theme's colour, one bold accent). Each had its title face, opening, app icon and splash colours.

**Why they went (owner, 2026-12-19, the rc3 bug list's item 13 and Q8, N-332; and in part 7: "as the day themes has 6
themes now, you don't need to add 7 night theme, only add these"; N-339):** night keeps Dark and takes the owner's five
sets, Orchid, Cobalt, Espresso, Radar and Jade (light cards on a dark page), so day and night have six each. The two
sets proposed beside the owner's (vi Merlot, vii Moss) were dropped.

**What stays in the app on purpose:** their launcher aliases (`.IconObsidian` … `.IconSlate` in `AndroidManifest.xml`),
off and showing Dark's icon. Removing an alias that a phone had turned on would drop QEFTO from its launcher;
`AppIcons.moveOffRetired` moves such a phone to Dark's icon at the next start. `QeftoLooks.retired` opens all seven as
Dark. Their title faces Syne, Unbounded, Epilogue, Overpass and Lexend stay: the new sets use them. Their makers in
`tools/textures/textures.py` stay (that file keeps every theme's texture for the record; night has had none since
2.1.0 part 2). Their palettes' maker is `docs/redesign/tools/night_palettes.py`.

**Files here:**

- `Looks-removed.kt.txt`: the font families only they used (Quicksand, Plus Jakarta Sans), their `ThemeType` entries and
  `QeftoLook` blocks (from `design/Looks.kt`).
- `IntroScenes-removed.kt.txt`: their seven openings and the clock Aurora's sway used (`easedToStill`), with their
  `IntroStyle` sizes (from `IntroScenes.kt`).
- `WebThemes-removed.kt.txt`: their font lists and `faces` lines (from `WebThemes.kt`).
- `icons-removed.py.txt`: their lines in `tools/logo/icons.py`'s `themes`.
- `app/res/drawable/ic_qefto_launcher_<theme>.xml`, `app/res/mipmap-anydpi/ic_qefto_<theme>.xml`: their app icons.
- `app/res/font/`: Quicksand 700 (Tide's titles) and Plus Jakarta Sans 800 (Velvet's), SIL OFL (notices in
  `licenses/ThemeFonts-OFL.txt`).
- `test/Rc19Test.kt`: rc19's test of the seven (their palettes, faces, openings, gallery), as it was.

**To put one back** (Velvet as the example):

1. Move its files back: `git mv removed_features/night-themes-2.1.0/app/res/<folder>/<file> app/src/main/res/<folder>/`
   for its icon (and, for Velvet or Tide, its font).
2. Paste its font family (if any), `ThemeType` entry and `QeftoLook` block back into `design/Looks.kt`; add it to
   `QeftoLooks.all` and take it out of `QeftoLooks.retired`. Paste its font list and `faces` line back into
   `WebThemes.kt`.
3. Add its line back to `themes` in `tools/logo/icons.py` and run `python3 tools/logo/icons.py .`; give its alias in the
   manifest its own icon again (`@mipmap/ic_qefto_velvet`); add it to `AppIcons.tiles` and `marks`.
4. Run `python3 tools/logo/splash.py .` (it reads `QeftoLooks` from `Looks.kt` and writes the splash styles).
5. Paste its opening back into `IntroScenes.kt`: its `IntroStyle` entry and its line in `drawIntro`'s `when`.
6. Update the theme counts and lists in `Beta65Test`, `Design2Test`, `Rc3List7Test` and the tests that name a night
   theme as an example.
