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

## Waiting for the owner's pick

1. **The main button at night:** the theme's colour (as built), or off-white again.
2. **The Queue button of a long list:** a bar in the tab bar's place (suggested), or under the list as now.
3. **More than 300 videos:** load the next 300 at the end (suggested), or 300 as the most.
4. **Custom path lists only the first 30 folders** (`SettingsScreen.kt`, `take(30)`): list every one (suggested), or leave it.
