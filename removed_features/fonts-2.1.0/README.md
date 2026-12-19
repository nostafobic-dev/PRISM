# The themes' text faces and Geist (removed in 2.1.0)

**What they were:** the text face of each theme (everything but the page and dialog titles) and Geist, the text face of
Light and Dark and of the hub's own pages: Crema's Archivo (400, 600, 700), Linen's Manrope, Matcha's DM Sans, Zest's
Rubik (400, 600, 700), Murano's Outfit (400, 600), Pitlane's Barlow, Gallery's Jost, Obsidian's Hanken Grotesk, Velvet's
Figtree, Tide's Nunito Sans, Aurora's Inter, Indigo's Work Sans, Cognac's Karla and Slate's Public Sans (each 400, 600,
700 unless named), and Geist (400, 600, 700 as TTF, and the hub's variable `geist.woff2`). SIL OFL; the theme fonts'
notices stay in `licenses/ThemeFonts-OFL.txt`, Geist's is `Geist-OFL.txt` here.

**Why they went (owner, 2026-12-19, N-326, N-329, N-331):** the 2.1.0 design review's N9, "one text face for everything
else", which the owner said yes to, asking for one that is "modern, rich and premium … unique", and picked **Host
Grotesk** from three shown on QEFTO's own screens. Each theme keeps its display face for titles (Outfit 700 for Matcha
and Rubik 900 for Zest stay in the app for that); the wordmark stays Inlay.

**To put them back:** move `app/res/font/*.ttf` back to `app/src/main/res/font/` and `app/assets/hub/geist.woff2` to
`app/src/main/assets/hub/`; in `design/Looks.kt` give `ThemeType` its `text` parameter back with each theme's family (git
history before 2.1.0 part 4, e.g. `CremaType(ArchivoBlack, Archivo, …)`), in `design/Type.kt` the `Geist` family, in
`WebThemes.kt` each theme's text list, and in the hub's CSS and `HubHttp.kt` Geist in place of Host Grotesk.

**Old pictures:** `docs/redesign/tools/font_candidates.py`, `mockups.py` and `night_sheet.py` (the 2.1.0 review's
pictures) read Geist and the themes' text faces from a font folder: give them `removed_features/fonts-2.1.0/app/res/font`
(with `app/src/main/res/font` for the faces that stay) to render those pictures as they were.
