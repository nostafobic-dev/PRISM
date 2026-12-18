# The serif themes' old fonts (removed in 2.0.1)

**What they were:** the display faces of six themes and Murano's text face: Matcha's Fraunces (600, 700), Murano's
Bodoni Moda (400) and Newsreader (400, 600, 700), Gallery's Instrument Serif (400 and its italic), Obsidian's Cinzel
(600), Indigo's Zilla Slab (700) and Cognac's Young Serif (400). SIL OFL, from Fontsource; the notices stay in
`licenses/ThemeFonts-OFL.txt`.

**Why they went (owner, 2026-12-18, N-322):** "some themes have italic type fonts, it's old-fashioned, change it to
modern fonts", and, asked which, "all six serif themes". Matcha now has Outfit Bold, Murano Sora SemiBold with Outfit,
Gallery Space Grotesk Bold, Obsidian Unbounded SemiBold, Indigo Lexend Bold, Cognac Epilogue ExtraBold.

**To put them back:** move `app/res/font/*.ttf` back to `app/src/main/res/font/`, and in `design/Looks.kt` and
`WebThemes.kt` restore the families and the six `ThemeType` lines as they were (git history before 2.0.1 part 5b):
`MatchaType(Fraunces, DmSans, FontWeight.Bold, false, 36.sp, 23.sp, (-1.0).sp)`,
`MuranoType(BodoniModa, Newsreader, FontWeight.Normal, false, 42.sp, 26.sp, (-0.8).sp)`,
`GalleryType(InstrumentSerif, Jost, FontWeight.Normal, true, 48.sp, 27.sp, (-0.6).sp)`,
`ObsidianType(Cinzel, HankenGrotesk, FontWeight.SemiBold, true, 34.sp, 22.sp, 1.2.sp)`,
`IndigoType(ZillaSlab, WorkSans, FontWeight.Bold, false, 40.sp, 25.sp, (-0.6).sp)`,
`CognacType(YoungSerif, Karla, FontWeight.Normal, false, 38.sp, 24.sp, (-0.8).sp)`.
