# 2.1.0 (373): the owner's five points, the demo and what was found

The owner's list of 2026-12-23, after testing 2.1.0 (372). Points 1, 3 and 4 are built (part 1). Points 2 and 5 wait for the owner's picks ("show a demo first. Add you suggestion there too").

- `index.html`: the before and after demo of points 2 and 5 and of ten other places without a motion, with eight questions (artifact "Qefto 373 picks").

## The owner's picks

Not in yet. The questions and my suggestions, by the names the page copies:

| | My suggestion |
|---|---|
| 2 The hub's link | **A**: one link; a tap opens the list right there (B: a pop-up with a QR code and the list) |
| 5 Change folder | **A**: slides in the direction you go, as signing in to the cloud does (B: fades in place) |
| 5, folder list | "Phone storage" instead of "0", and a way back up by one folder |
| Other places | All of them |
| 1, privacy policy | A line about the two Xiaomi switches (`PrivacyPolicy.VERSION` goes up, so everyone agrees again) |
| 3, LIVE badge | Readable in every theme (`LiveBadge` in `design/Interaction.kt` has one fixed pale pink) |
| 4, joined phones | The Clipboard page on a phone that joined a hub too (`HubScreen.kt` ~221 says "This works on the hub phone") |
| APK | One, once the picks are built too |

## What was found

| | Point | Cause | Fix |
|---|---|---|---|
| 1 | Only Xiaomi is named; Autostart opens App info; only the battery limit is checked | `PhoneMaker.kt`: every step ended in App info, so a list that had been renamed landed there | Built, N-375 |
| 2 | `qefto.local` comes in about two seconds after the address and pushes the page down | `NameResponder.taken` asks three times, a quarter of a second apart, before the name is the hub's; `HubViewModel.snapshot` reads the hub every 1.5 s | Starting stays until the name is the hub's or isn't coming (with a limit), and the snapshot follows the name instead of the clock. `HubName` knows whether the hub has the name; it can't know whether every other device opens it, so the address stays one tap away |
| 3 | Screen share: no motion, the picture froze twice (0.2 s) on Stop | `ScreenCastService.onDestroy` closed the encoder on the main thread; the page looked once a second | Built, N-375 |
| 4 | Clipboard goes to everyone | `HubBoard` had no "to" | Built, N-375 |
| 5 | Change folder swaps in one frame, its top jumps twice | `SettingsScreen.kt` `DestinationDialog`: `if (direct)`, and the folders come a frame later from `browse` | The picked motion; the folders read before the page changes |

The ten other places, from reading every `if` in a page or pop-up that follows a state: the Safe's PIN, password and recovery key (`CloudSafeScreens.kt` `SafeLocked`); Upload a folder's two pop-ups (`CloudUploadPicker.kt` `FolderTwinsGate`); Download's Bitrate (`DownloadScreen.kt` `QualityRow`); Free up space's checking line (`CloudSettingsPage.kt` `PhoneSpacePanel`); Photo albums' buttons (`AlbumsUi.kt` `PhotoAlbumsSettings`); "Back to 31125" (`HubScreen.kt`, hub settings); what's being sent (`ShareScreen.kt` `SendPage`); Allow in Keep Qefto connected (`BackgroundGuide.kt` `GuideSteps`); error and warning lines (`design/Controls.kt` `StatusNote`; ones that are there when a page opens mustn't move); the privacy policy's two versions (`PrivacyScreen.kt`). Also Reconnect's bar in You (`AppChrome.kt`) and "Opening your cloud" as something is shared to Qefto (`OpenWith.kt`).
