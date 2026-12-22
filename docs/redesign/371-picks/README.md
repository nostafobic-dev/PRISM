# 2.1.0 (371): the owner's twelve points, the demo and what was found

The owner's list of 2026-12-22, after testing 2.1.0 (370), and two additions the same day (13 and 14 below). Parts 1 (1, 2, 3, 5, 12, 14), 2 (13, 6) and 3 (9, 10, 11) are done, on `main`; part 4 (4, 7, 8, then the APK) isn't started. **The plan in parts: [NEXT_SESSION.md](../../NEXT_SESSION.md) › 2.1.0 (371) plan.** The decisions: N-370.

- `index.html`: the before and after demo of points 4, 9 and 11 (artifact "Qefto fixes: before and after").
- `tips.html`: the same for the additions, tips and Playback (artifact "Qefto tips and Playback: before and after").

## The owner's picks (2026-12-22)

| | Pick |
|---|---|
| 4 Free up space | **A**: one list, largest first |
| 9 Send to | **B**: one line that opens a sheet |
| 11 Hub start and stop | **A**: the hub's sign lights up |
| Tick shape (4 and 9) | **Round**, like the picked files in Files |
| 7 when a video ends | The next video in the folder plays, as now |
| 7 with songs in the broadcast | "All videos"; "All files" only if there are songs in it |
| APK | One, when all parts are done |
| 13 Tip motion | **A**: they grow out of what they point at |
| 13 A tap beside a tip | Closes nothing; Got it (or Next) lights up for a moment, so it doesn't feel frozen |
| 13 Daily tip card | The same rule: only its buttons close it |
| 14 Playback | Yes, like the demo |

Everything under "Cause" was read from the code and the owner's recordings. "To confirm" means it wasn't proven yet: write a failing test first.

| | Point | Cause | Fix |
|---|---|---|---|
| 1 | The delete progress shows after the first file is gone | `JobsMark.kt` `JobPopup.SHOW_AFTER_MS` = 700 ms before the window opens | Open at once, at 0 of N, for cloud deletes (`cloud/CloudFolders.kt`); phone deletes (`files/FileJobs.kt`) too, unless they end at once |
| 2 | The page shakes as folder backup is turned on | `CloudBackupPage.kt` ~393: the status `Note(line)` flips between one and two lines on each toggle, and the progress and Wi-Fi rows come in at once | One steady height; the first appearance unfolds |
| 3 | The value on the right starts in the wrong place, then moves | `design/Sections.kt` ~107 `SectionLabel`: `Crossfade` lines the old and new words up at the start of the wider one | Line them up at the end. Look at the other value labels too: `FilesScreen.kt`, `HubScreen.kt`, `AppChrome.kt`, `PlayerUi.kt`, `CloudSignIn.kt`, `BroadcastActivity.kt`, `QeftoShell.kt` |
| 4 | Free up space: "and 80 more" can't be opened, nothing can be left out | `CloudSettingsPage.kt` ~150: five `Note`s and a count | Demo, version A or B. `PhoneSpace.free` already takes the list of copies to delete |
| 5 | The Safe's settings jump with Unlock with fingerprint | `CloudSafeScreens.kt` ~290: `if (finger) ToggleRow("Ask for both")` | Unfold and fold it (`AnimatedVisibility`), the sheet's top following |
| 6 | A tip is see-through at Basic | `design/TipKit.kt` ~397: `glass(shape, …, solid = false)`, and Basic has no blur | Solid when `LocalEffects.current.liveBlur` is off; check `TipCard`, `TipInline` and other floating glass |
| 7 | Web broadcast: no Up next, no select button, "All videos" | `assets/hub/watch.html` `#upnext`, `#select`, `#selection-bar`; `watch.js` `renderQueue`, `setSelecting`, crumbs ("All files") | Remove them. Repeat and Shuffle are already in the settings menu |
| 8 | The web search bar looks patched | `themed.css` line 56 gives every `input` a background and an inset line, so the field inside `.search` gets its own | None on `.search input` |
| 9 | Send to shows devices at random places | `ShareScreen.kt` ~277: chips in a `FlowRow`, in the hub's order | Demo, version A or B. Qefto phones first, then browsers, by name |
| 10 | An installed app can't be sent to a browser | `Sharing.outgoingStep`: for a browser, "complete" (accepted) is already `Done`; `tidy()` then deletes the temporary APK (`ShareFile.temp`), and `/api/received/` answers with an error, saved as JSON | Keep the temporary file until the browser has read it all (or the offer ends), and say "sent" only then. To confirm for app to app: the file stays until it's read whole, but a download that breaks right at the end can't start again. Two sends of the same app share one file name in `app-backup/` |
| 11 | The page freezes on Stop, and Start gives wrong advice | `HubService.onDestroy` closes the hub (`HubRuntime.close`) on the main thread: 1.2 s and 2.2 s in the recording. On Start `HubScreen.kt` takes "no address yet" for "no Wi-Fi" (`NoWifiCard`, the status line) for 1.5 s | Demo, version A or B: Stopping and Starting states, the closing off the main thread, the Wi-Fi advice only once the hub has looked. Also Stop in Hub settings and in the notification, and a port change (stop, then start) |
| 12 | Play during Up next's countdown plays the next video; the picture is squeezed | `PlayerActivity.playPause` calls `play()` while the player waits at the item's end (`UpNext`, `pauseAtEndOfMediaItems`), so it moves on. The shape: **not** the next video's size, as first guessed: at the end the player lets go of its decoder and reports 0 × 0, and `PlayerActivity`'s 16:9 guess took over (found in part 1, `Final371PlayerTest`) | At the end, Play starts the same video again and closes the card (also the picture-in-picture button); the ended video keeps its shape |
| 13 | Tips: "the mistouch is still there … show all the tips first, don't delay it … no animation while the tip appears/dismisses … remove the empty space to dismiss, only "Got it" or "Skip" can dismiss it. Make it everywhere … because of the delay, I swipe the page … and the option/card which the tip was about to highlight moves somewhere else" | `AppChrome.kt` ~311: a walk or a floating tip waits `delay(1_200)` with the page live (370 left that on purpose, N-369 (4): wrong). `SideHint` is drawn 500 ms late. Between two steps of a walk the whole layer, dim too, is made anew (`key(walk.id, walk.at)`), and a closed tip is simply gone: no way out is drawn. The fade in is 280 ms with an 8 dp rise, hard to notice. Floating tips (`TipBubble`) leave the page live and go by themselves after 15 s; the daily card (`TipCard`) comes after 4 s, goes with a sideways swipe or after 25 s | Demo `tips.html`; the plan's part 2 |
| 14 | Playback: "the options on the top are positioned randomly … align them (2x2) and compact them" (the picture that came without a point) | `PlayerUi.kt` `PlaybackOptions`: `PlayerChip`s in a `FlowRow`, as wide as their words. Sideways the sheet's grab bar (`design/Sheet.kt` ~255) stands where the content starts | Demo `tips.html`; the plan's part 1 |

The log for point 10 didn't arrive, and isn't needed.
