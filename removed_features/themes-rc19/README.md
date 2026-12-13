# Kiln, Voltage, Modena, Grove and Fizz (removed in rc19)

**What they were:** the night themes other than Dark. Kiln (clay, bone and an acid spark) and Voltage (cobalt, snow
and acid lime) came in beta65; Modena (dark brick, bone and Miami blue), Grove (forest, stone cream and electric
orange) and Fizz (tangerine, white and acid lime) in rc12. Each had its fonts, intro, app icon and splash colours.
They never had a texture (rc18 skipped them, knowing they would go).

**Why they went (owner, 2026-12-13, N-284):** "I want you to remove these theme's: kiln and fizz. And add four new
themes for night mode, so, both day and night mode have equal theme options", then "Remove all the night themes except
default one". Seven night themes took their place (Obsidian, Velvet, Tide, Aurora, Indigo, Cognac, Slate; N-287), so
day and night have eight each.

**What stays in the app on purpose:** their launcher aliases (`.IconKiln`, `.IconVoltage`, `.IconModena`,
`.IconGrove`, `.IconFizz` in `AndroidManifest.xml`), off and showing the Dark icon. Removing an alias that a phone had
turned on would drop PRISM from its launcher; `AppIcons.moveOffRetired` moves such a phone to the Dark icon at the next
start. `PrismLooks.retired` opens all five as Dark.

**Files here:**

- `Looks-removed.kt.txt`: the font families only they used, their `ThemeType` entries and `PrismLook` blocks (from
  `design/Looks.kt`). Kiln's text face, Archivo, is still in the app (Crema uses it).
- `IntroScenes-removed.kt.txt`: their five openings (from `IntroScenes.kt`), with their `IntroStyle` sizes in the
  header.
- `WebThemes-removed.kt.txt`: their font lists and `faces` lines (from `WebThemes.kt`).
- `app/res/drawable/ic_prism_launcher_<theme>.xml`, `app/res/mipmap-anydpi/ic_prism_<theme>.xml`: their app icons.
- `app/res/font/`: Anton, Big Shoulders Display, Space Grotesk, Manrope, DM Serif Display, Bebas Neue, Figtree and
  Outfit (SIL OFL; notices in `licenses/ThemeFonts-OFL.txt`).

**To put one back** (Grove as the example):

1. Move its files back: `git mv removed_features/themes-rc19/app/res/<folder>/<file> app/src/main/res/<folder>/` for
   its icon and fonts.
2. Paste its font families, `ThemeType` and `PrismLook` back into `design/Looks.kt`; add it to `PrismLooks.all` and take
   it out of `PrismLooks.retired`. Paste its fonts and `faces` line back into `WebThemes.kt`.
3. In `tools/logo/icons.py` add its line back to `themes` (`"grove": ("#FF5A10", "#0B4A35", None)`; Kiln
   `("#F2E8DC", "#C15334", None)`, Voltage `("#2A3BF5", "#F6F4EE", None)`, Modena `("#2F110B", "#20B2D4", None)`,
   Fizz `("#C8FD03", "#EE5001", None)`) and run it; give its alias in the manifest the theme's icon again; add it to
   `AppIcons.tiles` and `marks`.
4. Run `python3 tools/logo/splash.py .` (it reads `PrismLooks` from `Looks.kt` and writes the splash styles).
5. Paste its opening back into `IntroScenes.kt`: its `IntroStyle` entry and its line in `drawIntro`'s `when`.
6. Give it a texture: a maker in `tools/textures/textures.py`, its line in `Textures.all` with strengths that keep
   its words readable (`Rc18TextureTest`).
7. Update the theme counts and lists in `Beta65Test`, `Rc18Test` and `Rc19Test`.
