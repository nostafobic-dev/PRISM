# 2.1.0 (374): the owner's list of 2026-12-23, what was found, and what's still theirs to pick

After testing 373 the owner sent five recordings and a picture. Everything on the list is built (N-378, N-379, N-380; CHANGELOG › 2.1.0 (374)). The before and after page is the artifact "Qefto 374 before and after": its demos run the app's old and new motion side by side. It isn't in this folder, because it shows parts of the owner's own recordings and this repository is public.

## What was found

| The owner's words | Cause | Fix |
|---|---|---|
| "it can't handle all 300 videos from a channel at once … the app whole lags" | Download was one column: 300 rows with glass and pictures, all made at once and rebuilt on every tick | A lazy page, 50 rows and Show more, the first videos while the rest is read |
| "The tab bar glitches" | The pill's spring was stepped by hand and diverges once a frame takes about 31 ms | The spring's exact step (`Chase`) |
| "the tick icon looks cheap" | A "✓" typed in a chip, drawn by the phone's font | `TickRow`'s round tick |
| "can same thing happen in cloud side too … 300+/1k+/10k+?" | Its lists make only the rows on screen. What did grow with size: looking up a selection, telling every transfer's progress, saving the download queue | A set for selections, progress four times a second, one write of the queue. Share's Sending and Receive had the playlist's problem |
| "the animation doesn't look like a loop" | The sweep ran forwards, then the same backwards | Always forwards; three more loops had a seam |
| "some animations suddenly become fast" | A pop-up's height sprang toward the whole list, many screens long, and was cut at the screen's | Only the height on screen glides |
| "lists got cut and then the bottom part of every list restored" | A row reported 16 dp less than it drew, and a fading item is clipped to what it reports | A row's room is what it draws; the page's gap comes after the card |
| "the "Videos" button is in white colour" | Off-white main buttons at night, the owner's pick of 2026-12-21 (N-361) | The theme's colour, everywhere |

## Measured on a computer (a phone is several times slower)

| Milliseconds | 300 | 1,000 | 10,000 |
|---|---|---|---|
| Open and sort a cloud folder | 0.7 | 0.7 | 3.4 |
| Find the picked files after Select all: before, now | 1.5, 0.2 | 3.6, 0.3 | 253, 1.2 |
| Queue a playlist: before, now (one write, off the main thread) | 305, 1.6 | 1,934, 3.7 | not run, 52 |

The owner's channel, read with the app's own yt-dlp: the first 30 videos after 1.7 s, all of them after 4.2 s.

## The owner's picks (2026-12-23)

| | Pick | Final? |
|---|---|---|
| 1 The main button at night | **A**: the theme's colour, as built | **Not yet.** "I didn't understand the first point. Please give me a before/after. Then I can decide. For now, I choose option A, but that's not final, I'll decide after seeing the demo." The pictures were sent in the same chat; ask for the answer before the next build |
| 2 The Queue button of a long list | **A**: a bar in the tab bar's place | Yes |
| 3 More than 300 videos | **A**: load the next 300 at the end | Yes |
| 4 Custom path's folders | **A**: list every folder | Yes |

Nothing of 2, 3 and 4 is built yet. What the owner was told about them, and where they start:

- **2:** "It's always in reach, like Share's Send bar. A tap on its words opens the format and quality." The demo showed "300 chosen" over "MP4, best quality", and Queue at the end. `DownloadScreen.kt` (`item(key = "options")` is what it replaces), `LocalShellBars.current.bottom`, `ShareScreen.kt` (`SendBarPill` is private there: share it, don't copy it).
- **3:** "The page can take it now." `Playlists.LIMIT`, `MediaEngine.analyzePlaylist` (`--playlist-end`), `DownloadModel`. Tried on a computer with the owner's channel: `--playlist-items 301:601` with `--lazy-playlist` works, but yt-dlp pages through the first 300 again, so the first new item came after 4.1 s and the last after 7.2 s: show that it's reading, as the list's head does.
- **4:** `SettingsScreen.kt`, `shown.folders.take(30)`. The list is a plain column in the pop-up, so hundreds of folders need a lazy one (or Show more), not only the `take` gone.
- **1, a third option, offered on 2026-12-23 when the owner asked for "any better suggestion … according to unslop", with before/after pictures (not built, no answer yet):** **C**: the main button keeps the theme's colour and the switches (`GlassSegmented`: Go live / Watch, Files / Screen, Send / Receive / Clipboard…) turn quiet at night, as they already are by day. Broadcast then has two coloured pills instead of four alike: what to tap, and the tab you're on (unslop, signs.md: "Every element highlighted, so nothing stands out → one accent used once or twice per screen"). The tab bar, chips, ticks and toggles stay filled: the owner asked for filled choices in You → Style (N-363), and those are chips, not switches. As drawn for the pictures, at night: the highlight is the words' colour at 18 % over the well, a 1 dp hairline of it at 8 %, and its word in the words' colour (5:1 or better in all six themes; the highlight on its track about 1.6 to 1.8:1, so it's quieter than now). `Controls.kt`, `GlassSegmented`. The hub's web pages need the same look at their own switches.
- **1, if the owner goes back to off-white:** `primaryFill`/`onPrimaryFill` in the five night sets (`design/Looks.kt`; the old values are in the parent of M451), `CalmNightTest`, `CalmNightScreensTest`, `Final374Test`, `Final374ShareTest` and `tools/hub/theme-check.mjs` follow the pick.
