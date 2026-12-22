# Qefto web page picks (checkup part 4)

Before and after pictures of 11 changes to the pages a browser opens from the phone's hub. **All 11 are in the code (N-368), not in an APK yet.** The owner answered on 2026-12-22: **yes to all 11**, with one change to E19a: on a computer the logo on top, “Your local hub” right under it, and the rest of the text under that, in the middle (the pictures of E19a below are from before this change). The pictures are of the real pages with a stand-in hub and made-up names and files.

E16b and E24 weren't in the checkup: E16b goes with E16a, and E24 is a bug found while taking the pictures.

## For the owner

Read the changes below, then paste your answer to Claude in this form (or just write "yes to all except E17"):

```
Part 4 picks
Yes: A2, E14a, …
No: …
Note: anything to add
```

`index.html` is the same page with Yes and No buttons. GitHub shows only its code: download the repo as a ZIP and open the file in a browser, or ask Claude to make this folder an artifact in your account.

## For the Claude session that gets the picks

1. Read [NEXT_SESSION.md](../../NEXT_SESSION.md) › Now, then [CHECKUP-2.1.0.md](../CHECKUP-2.1.0.md) › Plan › 4: the known conflicts, the tests that follow and the checks to run.
2. The code is on the branch `claude/funny-faraday-zxuysx` (`git fetch origin claude/funny-faraday-zxuysx`). Cherry-pick only the picks onto `main`, in the table's order. Not picked means not changed. E14b needs E14a.
3. The owner can't open the first account's artifact from another account. If they want the buttons, publish this folder as a new private artifact (`index.html` and `img/`).

## All 11 at a glance

| | Change | My suggestion | Commit on the branch |
|---|---|---|---|
| [A2](#a2) | The message no longer covers the “Not encrypted” note | Yes | `8013993` |
| [E14a](#e14a) | Plain Dark: a flat page and solid buttons | Yes | `5347bf3` |
| [E14b](#e14b) | Plain Dark: solid cards, tabs and fields | Yes | `4da7aee` |
| [E15](#e15) | Room between the Clipboard form and the first item | Yes | `cb9bd41` |
| [E16a](#e16a) | “Send” and “Checked” in place of “Create offer” and “Verified by host” | Yes | `371b173` |
| [E16b](#e16b) | “Check again” in place of “Verify bytes” | Yes | `0f4f98c` |
| [E17](#e17) | Buttons big enough for a finger | Yes | `6b911c1` |
| [E18](#e18) | Titles whose letters don’t touch | Yes | `f45ac4d` |
| [E19a](#e19a) | Pairing page: no rings and no grey full stop | Yes | `07e3a7d` |
| [E19b](#e19b) | Broadcast card: the icon in line, its dot one colour | Yes | `35eca80` |
| [E24](#e24) | The recipient list shows its arrow again | Yes | `b65315f` |

<a id="a2"></a>

## A2 · The message no longer covers the “Not encrypted” note

The note at the bottom shows for 5 seconds. When a file is waiting, its message lands right on top of it, so you can’t read the note. Now the message sits above the note, and slides down once the note has gone.

**What it costs:** Nothing.

**I’d say yes:** The note is a safety warning, so it should be readable.

Light, on a phone:

| Now | After |
|---|---|
| <img src="img/A2-0-before.webp" width="300" alt="Light, on a phone: now"> | <img src="img/A2-0-after.webp" width="300" alt="Light, on a phone: after"> |

<a id="e14a"></a>

## E14a · Plain Dark: a flat page and solid buttons

The Dark web page still has coloured light in the corners and metallic buttons, which the app no longer has. This makes the page the app’s near-black and the buttons solid, on the hub page and the player page.

**What it costs:** The page looks plainer.

**I’d say yes:** The page then matches the app beside it.

Pairing, on a phone:

| Now | After |
|---|---|
| <img src="img/E14a-0-before.webp" width="300" alt="Pairing, on a phone: now"> | <img src="img/E14a-0-after.webp" width="300" alt="Pairing, on a phone: after"> |

The player page, on a computer:

| Now | After |
|---|---|
| <img src="img/E14a-1-before.webp" width="420" alt="The player page, on a computer: now"> | <img src="img/E14a-1-after.webp" width="420" alt="The player page, on a computer: after"> |

<a id="e14b"></a>

## E14b · Plain Dark: solid cards, tabs and fields

The see-through cards become solid ones in the app’s Dark colours, and the chosen tab is off-white with dark words, as in the app. These pictures show E14a and E14b together.

**What it costs:** It only works with E14a, so a yes here means both. The thin coloured line on top of the pairing card also goes, in Light as well. The player page keeps its glass.

**I’d say yes:** With E14a alone, the cards would still be glass on a flat page.

Clipboard, on a phone:

| Now | After |
|---|---|
| <img src="img/E14b-0-before.webp" width="300" alt="Clipboard, on a phone: now"> | <img src="img/E14b-0-after.webp" width="300" alt="Clipboard, on a phone: after"> |

Send, on a computer:

| Now | After |
|---|---|
| <img src="img/E14b-1-before.webp" width="420" alt="Send, on a computer: now"> | <img src="img/E14b-1-after.webp" width="420" alt="Send, on a computer: after"> |

<a id="e15"></a>

## E15 · Room between the Clipboard form and the first item

The form and the first item touch, with no gap at all. They get the same kind of gap as the other cards, and the form loses the extra space above its first label.

**What it costs:** Nothing.

**I’d say yes:** It’s a plain spacing mistake.

Light, on a phone:

| Now | After |
|---|---|
| <img src="img/E15-0-before.webp" width="300" alt="Light, on a phone: now"> | <img src="img/E15-0-after.webp" width="300" alt="Light, on a phone: after"> |

<a id="e16a"></a>

## E16a · “Send” and “Checked” in place of “Create offer” and “Verified by host”

The button that sends a file says “Create offer”. A received file says “Verified by host”. Plain words say the same thing.

**What it costs:** Nothing.

**I’d say yes:** Nobody thinks of sending a file as creating an offer.

Send:

| Now | After |
|---|---|
| <img src="img/E16a-0-before.webp" width="300" alt="Send: now"> | <img src="img/E16a-0-after.webp" width="300" alt="Send: after"> |

Receive:

| Now | After |
|---|---|
| <img src="img/E16a-1-before.webp" width="300" alt="Receive: now"> | <img src="img/E16a-1-after.webp" width="300" alt="Receive: after"> |

<a id="e16b"></a>

## E16b · “Check again” in place of “Verify bytes”

The button that compares a saved file with the original. Its answers also become plain: “Checked on this device. It’s the same file.” or “This copy isn’t the same as the original. Save it again.”

**What it costs:** Nothing.

**I’d say yes:** I added this one, because it goes with E16a.

Receive:

| Now | After |
|---|---|
| <img src="img/E16b-0-before.webp" width="300" alt="Receive: now"> | <img src="img/E16b-0-after.webp" width="300" alt="Receive: after"> |

<a id="e17"></a>

## E17 · Buttons big enough for a finger

On a phone the small buttons are 36 px tall, where 44 px is the usual minimum for a finger. Buttons, tabs, fields and the × become 44 px on touch screens. With a mouse nothing changes.

**What it costs:** Lists get slightly longer on a phone. Pairing and Send still fit without scrolling.

**I’d say yes:** Copy, Open and Save sit close together and are easy to miss.

Receive:

| Now | After |
|---|---|
| <img src="img/E17-0-before.webp" width="300" alt="Receive: now"> | <img src="img/E17-0-after.webp" width="300" alt="Receive: after"> |

Clipboard, in Dark:

| Now | After |
|---|---|
| <img src="img/E17-1-before.webp" width="300" alt="Clipboard, in Dark: now"> | <img src="img/E17-1-after.webp" width="300" alt="Clipboard, in Dark: after"> |

<a id="e18"></a>

## E18 · Titles whose letters don’t touch

The big titles are squeezed so tight that letters touch, such as the “boa” in “Clipboard”. This loosens them a little.

**What it costs:** Titles get a bit wider. None of them wraps onto a new line because of it.

**I’d say yes:** It’s small, but the titles are the first thing you read.

Clipboard, on a phone:

| Now | After |
|---|---|
| <img src="img/E18-0-before.webp" width="300" alt="Clipboard, on a phone: now"> | <img src="img/E18-0-after.webp" width="300" alt="Clipboard, on a phone: after"> |

Pairing, on a computer:

| Now | After |
|---|---|
| <img src="img/E18-1-before.webp" width="420" alt="Pairing, on a computer: now"> | <img src="img/E18-1-after.webp" width="420" alt="Pairing, on a computer: after"> |

<a id="e19a"></a>

## E19a · Pairing page: no rings and no grey full stop

The rings, the line of light and the glow round the logo go, and so does the grey full stop after the title. The logo stands in line with the words.

**What it costs:** The pairing page on a computer has less on it.

**I’d say yes:** The app dropped its glows too.

Light, on a computer:

| Now | After |
|---|---|
| <img src="img/E19a-0-before.webp" width="420" alt="Light, on a computer: now"> | <img src="img/E19a-0-after.webp" width="420" alt="Light, on a computer: after"> |

Dark, on a phone:

| Now | After |
|---|---|
| <img src="img/E19a-1-before.webp" width="300" alt="Dark, on a phone: now"> | <img src="img/E19a-1-after.webp" width="300" alt="Dark, on a phone: after"> |

<a id="e19b"></a>

## E19b · Broadcast card: the icon in line, its dot one colour

The icon stands in the middle while its words start at the left. It moves to the left too, and its dot turns one red while a broadcast is on, in place of a rainbow. Themes use their own colour.

**What it costs:** Nothing.

**I’d say yes:** Red already means “live” in the app.

Light, on a phone:

| Now | After |
|---|---|
| <img src="img/E19b-0-before.webp" width="300" alt="Light, on a phone: now"> | <img src="img/E19b-0-after.webp" width="300" alt="Light, on a phone: after"> |

<a id="e24"></a>

## E24 · The recipient list shows its arrow again

In Light and in the themes the list has lost its arrow, so it looks like a box to type in. Only Dark still shows it.

**What it costs:** Nothing.

**I’d say yes:** I found this bug while taking the pictures. It wasn’t in the checkup.

Light:

| Now | After |
|---|---|
| <img src="img/E24-0-before.webp" width="300" alt="Light: now"> | <img src="img/E24-0-after.webp" width="300" alt="Light: after"> |

The Zest theme:

| Now | After |
|---|---|
| <img src="img/E24-1-before.webp" width="300" alt="The Zest theme: now"> | <img src="img/E24-1-after.webp" width="300" alt="The Zest theme: after"> |
