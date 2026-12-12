# Sorbet, Polar, Afterhours and Signal (removed in rc12)

**What they were:** four of the themes added in beta65 (Sorbet: bubblegum, cherry and lemon; Polar: midnight navy, ice
and coral; Afterhours: ink, lilac and lava; Signal: midnight, electric blue and sunset), each with its fonts, intro,
app icon and splash colours.

**Why they went (owner, 2026-12-12):** "remove these theme's: Afterhours, polar, signal, sorbet … add the theme added as
screenshots". Seven themes from the owner's palette shots took their place (Zest, Murano, Pitlane, Gallery, Modena,
Grove, Fizz; DECISIONS N-276).

**What stays in the app on purpose:** their launcher aliases (`.IconSorbet`, `.IconPolar`, `.IconAfterhours`,
`.IconSignal` in `AndroidManifest.xml`), off and showing the Light or Dark icon. Removing an alias that a phone had
turned on would drop PRISM from its launcher; `AppIcons.moveOffRetired` moves such a phone to the Light or Dark icon at
the next start. `PrismLooks.retired` opens a saved Sorbet as Light and the other three as Dark.

**Files here:**

- `Looks-removed.kt.txt`: their `ThemeType` entries, font families and `PrismLook` blocks (from `design/Looks.kt`).
- `IntroScenes-removed.kt.txt`: their four openings and the `neon` helper (from `IntroScenes.kt`), with their
  `IntroStyle` sizes in the header.
- `WebThemes-removed.kt.txt`: their font lists and `faces` lines (from `WebThemes.kt`).
- `app/res/drawable/ic_prism_launcher_<theme>.xml`, `app/res/mipmap-anydpi/ic_prism_<theme>.xml`: their app icons.
- `app/res/font/`: Bricolage Grotesque, Unbounded, Sora and Plus Jakarta Sans (SIL OFL; notices in
  `licenses/ThemeFonts-OFL.txt`).
- `test/Beta86Test.kt`: Signal's icon and intro checks.

**To put one back** (Polar as the example):

1. Move its files back: `git mv removed_features/themes-rc11/app/res/<folder>/<file> app/src/main/res/<folder>/` for its
   icon and fonts.
2. Paste its font families, `ThemeType` and `PrismLook` back into `design/Looks.kt`; add it to `PrismLooks.all` and take
   it out of `PrismLooks.retired`. Paste its fonts and `faces` line back into `WebThemes.kt`.
3. In `tools/logo/icons.py` add its line back to `themes` (`"polar": ("#060D20", "#DCEBFF", "#FF5C7A")`;
   Sorbet `("#B0122B", "#FFF04D", None)`, Afterhours `("#0A0910", "#C9B6FF", None)`, Signal
   `("#090A10", "#FF7A1A", None)`) and run it; give its alias in the manifest the theme's icon and take it out of
   `PrismLooks.retired` so `AppIcons.moveOffRetired` leaves it alone; add it to `AppIcons.tiles` and `marks`.
4. Run `python3 tools/logo/splash.py` (it reads `PrismLooks` from `Looks.kt` and writes the splash styles).
5. Paste its opening back into `IntroScenes.kt`: its `IntroStyle` entry and its line in `drawIntro`'s `when`.
6. Update the theme counts in `Beta65Test`, `Beta85Test` and `Rc3Test`.
