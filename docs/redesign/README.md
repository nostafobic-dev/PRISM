# PRISM redesign: start here

The plan to make PRISM look and feel premium. Written 2026-12-14 at `2.0.0-rc24`.

| File | What it is | Read it when |
|---|---|---|
| [CHECKUP-2.1.0.md](CHECKUP-2.1.0.md) | **2026-12-22, rc16:** the checkup for low-spec phones (RAM, smoothness, code that can go) and a second unslop audit, with a four-part plan. Waits for the owner's answers. | Before any part of that plan. |
| [part3-picks/](part3-picks/README.md) | **2026-12-22:** before and after pictures of the 19 changes checkup part 3 proposes, with the branch commits of each. Waits for the owner's picks. | The owner answers with "Part 3 picks". |
| [UNSLOP-2.1.0.md](UNSLOP-2.1.0.md) | **2026-12-18, with the unslop skill (N-325):** the direction, a rated review of today's UI, why the night themes look cheap and a proposal for them (`img/night-2.1.0.jpg`, `night-2.1.0.json`, `tools/night_palettes.py` + `tools/night_sheet.py`), and the owner's decisions N1–N9. **Newest: wins where it differs from REVIEW.md** (D3 is dropped: the sides stay). | First. |
| [REVIEW.md](REVIEW.md) | The review of the audit: plain-language summary with before/after pictures (§1), checks and corrections (§2), screens newly rendered (§3), additions (§4), decisions (§5), **session-by-session plan with a prompt to paste (§6)**, ten phone checks (§7). **Wins where it differs from AUDIT.md.** | First. |
| [AUDIT.md](AUDIT.md) | The full audit and redesign plan (the owner's uploaded document, five corrections marked *Corrected*): design system, every screen, change register (§14), phases (§15), test checklist (§17). | For the session you're in: grep it for the IDs and sections REVIEW §6 names; don't read it whole. |
| [theme-roles.json](theme-roles.json) | Every theme's generated colour roles and contrast, today and after (REVIEW §4.1). | Session 2 (themes). |
| `img/` | Before/after pictures: `themes-day.jpg`, `themes-night.jpg`, `screens.jpg`, `texture.jpg`. | To see the direction. |
| `tools/` | The prototype scripts behind the pictures (`theme_roles.py`, `theme_sheet.py`, `mockups.py`). Not app code. | To regenerate a picture or add a theme. |

## Decisions (fill in at session 0)

| ID | Question (REVIEW §5) | Recommendation | Owner's answer | N-number |
|---|---|---|---|---|
| D1 | What is a theme? | Colours only | | |
| D2 | Which themes stay? | 4 day + 4 night (or all 16 regenerated) | | |
| D3 | How are the four sides reached? | Bottom bar | Dropped: the sides and changing side are the owner's core idea (2026-12-18) | N-325 |
| D4 | Where does Day/Night/Auto go? | Settings › Appearance + avatar long-press | | |
| D5 | The texture | Keep, refined (page only, fine grain) | Off at night, finer and fainter by day (N3) | N-326 |
| D6 | Icon style choice | One family | One family (N8) | N-326 |
| D7 | Motion style choice | One set | | |
| D8 | Tab bar choice | One bar | | |
| D9 | When to redesign | After 2.0.0 stable, as 2.1.0 | Stable 2.0.0 first, then the redesign as 2.1.0 (2026-12-14) | N-293 |
| D10 | The opening | Full once a day, short otherwise, tap to skip | | |
| D11 | Primary button in named themes | Accent fill (ink in Light/Dark) | One accent-filled button per card (N5) | N-326 |

## Progress

| # | Session (REVIEW §6) | Status | Version |
|---|---|---|---|
| 2.1.0 | UNSLOP-2.1.0.md's four parts (night colours; glows and texture; titles, buttons, explanations; icons and font), then 2.1.0-rc3 | all four parts done (N-327, N-328, N-330, N-331) | 2.1.0-rc3 |
| 0 | Decisions | not started | |
| 1 | Tokens | not started | |
| 2 | Themes | not started | |
| 3–18 | See REVIEW §6 | not started | |

Update this table at the end of each redesign session, with the Live log in `docs/NEXT_SESSION.md`.
