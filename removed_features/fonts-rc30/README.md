# Linen's and Velvet's old fonts (removed in rc30)

**What they were:** Linen's text face, Instrument Sans (400, 600, 700; its display face, Instrument Serif, stays in the
app because Gallery uses it), and Velvet's pair, Cormorant Garamond's semibold italic (its only display face, so its
titles were always italic) and Mulish (400, 600, 700). SIL OFL, from Fontsource; the notices stay in
`licenses/ThemeFonts-OFL.txt`.

**Why they went (owner, 2026-12-14, N-303):** "I don't like the fonts of linen and velvet, they looks cheap, use bold,
modern fonts." Linen now has Bricolage Grotesque ExtraBold with Manrope, Velvet Plus Jakarta Sans ExtraBold with
Figtree (the same TTFs the retired Sorbet, Signal, Polar and Fizz had, in `themes-rc11/` and `themes-rc19/`).

**To put them back:** move `app/res/font/*.ttf` back to `app/src/main/res/font/`, and in `design/Looks.kt` and
`WebThemes.kt` restore the families (`InstrumentSans`, `CormorantItalic` as `family(R.font.theme_cormorant_garamond_600_italic
to FontWeight.SemiBold)`, `Mulish`) and the two `ThemeType` lines as they were:
`LinenType(InstrumentSerif, InstrumentSans, FontWeight.Normal, false, 40.sp, 26.sp, (-0.6).sp)` and
`VelvetType(CormorantItalic, Mulish, FontWeight.SemiBold, false, 44.sp, 28.sp, (-0.4).sp)`; in `WebThemes.faces`,
`instrumentSerif to instrumentSans` and `cormorant to mulish` (git history before rc30 has the lists).
