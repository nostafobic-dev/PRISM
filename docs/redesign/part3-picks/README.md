# Qefto design picks (checkup part 3)

Before and after pictures of 19 changes to how Qefto looks. **None of them is in the app yet.** The owner says yes or no to each one, and only the yeses go into `main`. The pictures are of the real screens with made-up sample files. E11's second picture is only a sketch.

## For the owner

Read the changes below, then paste your answer to Claude in this form (or just write "yes to all except E11 and E12"):

```
Part 3 picks
Yes: E1, E2, …
No: E11, …
Note: anything to add
```

`index.html` is the same page with Yes and No buttons. GitHub shows only its code: download the repo as a ZIP and open the file in a browser, or ask Claude to make this folder an artifact in your account.

## For the Claude session that gets the picks

1. Read [NEXT_SESSION.md](../../NEXT_SESSION.md) › Now, then [CHECKUP-2.1.0.md](../CHECKUP-2.1.0.md) › Plan › 3: the commits, the one known conflict and the old tests that follow each pick.
2. The code is on the branch `claude/busy-goodall-61iaq9` (`git fetch origin claude/busy-goodall-61iaq9`). Cherry-pick only the picks onto `main`. Not picked means not changed.
3. The owner can't open the first account's artifact from another account. If they want the buttons, publish this folder as a new private artifact (`index.html` and `img/`).
4. An APK signed with the owner's key needs the `PRISM_RELEASE_*` and `PRISM_TELEGRAM_*` variables in the account's cloud environment. If they're missing, ask the owner to add them there. Never ask for them in chat and never commit them.

## All 19 at a glance

| | Change | My suggestion | Commits on the branch |
|---|---|---|---|
| [E1](#e1) | Darker grey text in Light | Yes | `7b60da0` |
| [E2](#e2) | An outline round the pickers | Yes | `6befd25` |
| [E3](#e3) | One sort button in folders | Yes | `ddaad6e` |
| [E4](#e4) | A file list as one card | Yes | `595ad54`, `3bdeba1` |
| [E5](#e5) | A magnifier in the Library’s search | Yes | `0c67267` |
| [E6](#e6) | The Cloud’s first tab is called Cloud | Yes | `fa343d3`, `3dbe9c9` |
| [E7](#e7) | Joining a hub starts with the scan | Yes | `060e500`, `0c4ed0f` |
| [E8](#e8) | “No duplicates” said once | Yes | `b3736f0` |
| [E9](#e9) | Room above the photo pages’ buttons | Yes | `a7abd3a` |
| [E10](#e10) | The swipe hint without the buttons under it | Yes | `5bc976a`, `c7e132f` |
| [E11](#e11) | One Settings page for the whole app | No | none, a sketch |
| [E12](#e12) | Night textures at half strength | No | `20644e5` |
| [E13a](#e13a) | The Safe card says what is on | Yes | `0d47dd0`, `75fffbd` (shared by E13a–d) |
| [E13b](#e13b) | “Backup is on” in place of “All set!” | Yes | `0d47dd0`, `75fffbd` (shared by E13a–d) |
| [E13c](#e13c) | No “Folder” under every folder | Yes | `0d47dd0`, `75fffbd` (shared by E13a–d) |
| [E13d](#e13d) | No coloured glow under the Meniscus ball | Yes | `0d47dd0`, `75fffbd` (shared by E13a–d) |
| [E20](#e20) | The chosen tab’s name, whole | Yes | `fea2899` |
| [E21](#e21) | Button words are never cut | Yes | `3110336` |
| [E22](#e22) | A shorter top on small phones | Yes | `42dc7ac`, `6f220fd` |
| Q1 | No weave at Basic effects (question from part 2) | Yes | |
| Q2 | Build 2.1.0-rc17 now (question from part 2) | Build it now | |

<a id="e1"></a>

## E1 · Darker grey text in Light

The small grey text in Light measures 3.7–4.4:1 against its background, where 4.5:1 is the readable minimum. This makes it 4.5–5.4:1. Hints inside fields go from about 2.2:1 to the same grey.

**What it costs:** A hint looks a little more like something typed. Typed text stays black.

**I'd say yes:** Light is the default theme, and most of the app’s explanations are in this grey.

| Now | After |
|---|---|
| <img src="img/E1-0-before.webp" width="380" alt="Darker grey text in Light: now"> | <img src="img/E1-0-after.webp" width="380" alt="Darker grey text in Light: after"> |

<a id="e2"></a>

## E2 · An outline round the pickers

In Light a picker is white on almost white, so MP4 or Best looks like plain text. It gets the outline text fields already have.

**What it costs:** Four more thin lines on this page.

**I'd say yes:** You can see what can be tapped.

| Now | After |
|---|---|
| <img src="img/E2-0-before.webp" width="380" alt="An outline round the pickers: now"> | <img src="img/E2-0-after.webp" width="380" alt="An outline round the pickers: after"> |

<a id="e3"></a>

## E3 · One sort button in folders

Name, Size, Date and Type take the whole row and push the other buttons to a second one. One button shows the current sort and opens the choices. Select and the folder’s own buttons stay in one row.

**What it costs:** Changing the sort takes two taps, where it was one.

**I'd say yes:** You look at files far more often than you change their order, and the list starts one row higher.

| Now | After |
|---|---|
| <img src="img/E3-0-before.webp" width="380" alt="One sort button in folders: now"> | <img src="img/E3-0-after.webp" width="380" alt="One sort button in folders: after"> |

What the button opens:

<img src="img/E3-1-after.webp" width="320" alt="One sort button in folders: What the button opens">

<a id="e4"></a>

## E4 · A file list as one card

Every file is a card of its own today, 80 dp from one to the next. As rows of one card they are 64 dp apart, so about a quarter more files fit on a screen. This covers folders, search, Large files, duplicates, sending apps and files, and choosing a folder.

**What it costs:** Files stand apart a little less, and the preview is 40 dp, where it was 48.

**I'd say yes:** You liked this one before. A thin line starts under the name, so the previews keep a clear column.

**Light**

| Now | After |
|---|---|
| <img src="img/E4-0-before.webp" width="380" alt="Light, A file list as one card: now"> | <img src="img/E4-0-after.webp" width="380" alt="Light, A file list as one card: after"> |

**Cobalt**

| Now | After |
|---|---|
| <img src="img/E4-1-before.webp" width="380" alt="Cobalt, A file list as one card: now"> | <img src="img/E4-1-after.webp" width="380" alt="Cobalt, A file list as one card: after"> |

<a id="e5"></a>

## E5 · A magnifier in the Library’s search

The search field shows the QR scan icon.

**What it costs:** Nothing.

**I'd say yes:** It is the wrong icon.

| Now | After |
|---|---|
| <img src="img/E5-0-before.webp" width="380" alt="A magnifier in the Library’s search: now"> | <img src="img/E5-0-after.webp" width="380" alt="A magnifier in the Library’s search: after"> |

<a id="e6"></a>

## E6 · The Cloud’s first tab is called Cloud

“Files” is the name of a side and also of the Cloud’s first tab, so “on the Files tab” can mean two places. Two sentences that sent you to the Files tab change with it.

**What it costs:** The Cloud’s home then says Cloud three times: the side, the title and the tab. The Hub already does this.

**I'd say yes:** If you’d rather not repeat it, “Browse” also works, as on the Files side. Write that in the note at the end.

| Now | After |
|---|---|
| <img src="img/E6-0-before.webp" width="380" alt="The Cloud’s first tab is called Cloud: now"> | <img src="img/E6-0-after.webp" width="380" alt="The Cloud’s first tab is called Cloud: after"> |

<a id="e7"></a>

## E7 · Joining a hub starts with the scan

The card shows four ways in at once. Scanning comes first; a screenshot and typing are quieter under it. “Type it instead” opens the name, the code and Connect.

**What it costs:** Typing takes one tap more.

**I'd say yes:** Scanning is the quickest way in, and Remote access moves up onto the screen.

| Now | After |
|---|---|
| <img src="img/E7-0-before.webp" width="380" alt="Joining a hub starts with the scan: now"> | <img src="img/E7-0-after.webp" width="380" alt="Joining a hub starts with the scan: after"> |

After a tap on “Type it instead”:

<img src="img/E7-1-after.webp" width="320" alt="Joining a hub starts with the scan: After a tap on “Type it instead”">

<a id="e8"></a>

## E8 · “No duplicates” said once

After a search with nothing found, the page says “0 groups · 0 B in extra copies”, then “No duplicates”, and a notice on top says it again. The page says it once. The notice stays only for Look again, where the page itself doesn’t change.

**What it costs:** Nothing.

**I'd say yes:** You asked for a notice on Look again, so that one is kept.

| Now | After |
|---|---|
| <img src="img/E8-0-before.webp" width="380" alt="“No duplicates” said once: now"> | <img src="img/E8-0-after.webp" width="380" alt="“No duplicates” said once: after"> |

<a id="e9"></a>

## E9 · Room above the photo pages’ buttons

On Images and albums the buttons sit 4 dp under the summary. Every other page has 16 dp.

**What it costs:** The first photos start 24 dp lower.

**I'd say yes:** It matches the other pages.

| Now | After |
|---|---|
| <img src="img/E9-0-before.webp" width="380" alt="Room above the photo pages’ buttons: now"> | <img src="img/E9-0-after.webp" width="380" alt="Room above the photo pages’ buttons: after"> |

<a id="e10"></a>

## E10 · The swipe hint without the buttons under it

The first time a video goes full screen, the hint about swiping is drawn over the play button. The buttons wait until the hint has gone. A tap ends it early.

**What it costs:** The first time only, the buttons come a few seconds later.

**I'd say yes:** Neither can be read now.

| Now | After |
|---|---|
| <img src="img/E10-0-before.webp" width="380" alt="The swipe hint without the buttons under it: now"> | <img src="img/E10-0-after.webp" width="380" alt="The swipe hint without the buttons under it: after"> |

<a id="e11"></a>

## E11 · One Settings page for the whole app

Each side has its own Settings tab. This would put all four behind one switch, opened from You. The second picture is a sketch; nothing of it is built.

**What it costs:** Every setting is one or two taps further away: open You, then Settings, then the side.

**I'd say no:** Today a side’s settings are one tap from where you use them. The tabs are also what make the bar tight on a small phone, and E20 fixes that without moving anything.

| Now | Sketch |
|---|---|
| <img src="img/E11-0-before.webp" width="380" alt="One Settings page for the whole app: now"> | <img src="img/E11-0-after.webp" width="380" alt="One Settings page for the whole app: sketch"> |

<a id="e12"></a>

## E12 · Night textures at half strength

The weave behind the night themes makes soft blotches, also behind small labels. This halves its light and its shade in all six.

**What it costs:** The nights look plainer, the hub’s web pages follow, and it frees no memory.

**I'd say no:** On 20 December you asked for the night textures back at this strength, and every word on them passes the contrast rule. Judge it by “Kinds” and “Places”.

**Orchid**

| Now | After |
|---|---|
| <img src="img/E12-0-before.webp" width="380" alt="Orchid, Night textures at half strength: now"> | <img src="img/E12-0-after.webp" width="380" alt="Orchid, Night textures at half strength: after"> |

**Cobalt**

| Now | After |
|---|---|
| <img src="img/E12-1-before.webp" width="380" alt="Cobalt, Night textures at half strength: now"> | <img src="img/E12-1-after.webp" width="380" alt="Cobalt, Night textures at half strength: after"> |

**Espresso**

| Now | After |
|---|---|
| <img src="img/E12-2-before.webp" width="380" alt="Espresso, Night textures at half strength: now"> | <img src="img/E12-2-after.webp" width="380" alt="Espresso, Night textures at half strength: after"> |

**Radar**

| Now | After |
|---|---|
| <img src="img/E12-3-before.webp" width="380" alt="Radar, Night textures at half strength: now"> | <img src="img/E12-3-after.webp" width="380" alt="Radar, Night textures at half strength: after"> |

**Jade**

| Now | After |
|---|---|
| <img src="img/E12-4-before.webp" width="380" alt="Jade, Night textures at half strength: now"> | <img src="img/E12-4-after.webp" width="380" alt="Jade, Night textures at half strength: after"> |

<a id="e13a"></a>

## E13a · The Safe card says what is on

It always says “and fingerprint”, which has been off unless you turn it on since rc11. It now says so only when it is on.

**What it costs:** Nothing.

**I'd say yes:** It is wrong for anyone who hasn’t turned it on.

| Now | After |
|---|---|
| <img src="img/E13a-0-before.webp" width="380" alt="The Safe card says what is on: now"> | <img src="img/E13a-0-after.webp" width="380" alt="The Safe card says what is on: after"> |

<a id="e13b"></a>

## E13b · “Backup is on” in place of “All set!”

The tip when you first turn a folder on.

**What it costs:** Nothing.

**I'd say yes:** It says what happened.

| Now | After |
|---|---|
| <img src="img/E13b-0-before.webp" width="380" alt="“Backup is on” in place of “All set!”: now"> | <img src="img/E13b-0-after.webp" width="380" alt="“Backup is on” in place of “All set!”: after"> |

<a id="e13c"></a>

## E13c · No “Folder” under every folder

When you choose a folder, every row says Folder under its name. Only the ones in use keep a line.

**What it costs:** Nothing.

**I'd say yes:** The page is only folders.

| Now | After |
|---|---|
| <img src="img/E13c-0-before.webp" width="380" alt="No “Folder” under every folder: now"> | <img src="img/E13c-0-after.webp" width="380" alt="No “Folder” under every folder: after"> |

<a id="e13d"></a>

## E13d · No coloured glow under the Meniscus ball

By day the ball throws its own colour under the bar. It gets a plain shadow, as at night.

**What it costs:** The day themes lose a little colour there.

**I'd say yes:** The ball already carries the colour.

| Now | After |
|---|---|
| <img src="img/E13d-0-before.webp" width="380" alt="No coloured glow under the Meniscus ball: now"> | <img src="img/E13d-0-after.webp" width="380" alt="No coloured glow under the Meniscus ball: after"> |

<a id="e20"></a>

## E20 · The chosen tab’s name, whole

On a small phone with larger text, five tabs leave “Bro…”, “Sea…”, “Cle…” and “Sett…”. The tabs stand closer so the name fits. If it still doesn’t, the icon stands alone.

**What it costs:** On such a phone the other tabs are 44 dp wide, where they were 50. Their icons keep the size you asked for in beta94. Bigger phones don’t change.

**I'd say yes:** Half a name says less than none.

| Now | After |
|---|---|
| <img src="img/E20-0-before.webp" width="380" alt="The chosen tab’s name, whole: now"> | <img src="img/E20-0-after.webp" width="380" alt="The chosen tab’s name, whole: after"> |

<a id="e21"></a>

## E21 · Button words are never cut

Where an icon and its word don’t fit, the icon goes and the word stays whole. All of the app’s buttons follow it.

**What it costs:** On a small phone some buttons lose their icon.

**I'd say yes:** “Scan QR …” hides the word that matters.

| Now | After |
|---|---|
| <img src="img/E21-0-before.webp" width="380" alt="Button words are never cut: now"> | <img src="img/E21-0-after.webp" width="380" alt="Button words are never cut: after"> |

<a id="e22"></a>

## E22 · A shorter top on small phones

On screens under 700 dp tall, the bar is 48 dp, the title a fifth smaller and the side’s name stands on one line. Content starts about 24 dp higher.

**What it costs:** The word QEFTO isn’t in the bar on those phones. Bigger phones don’t change.

**I'd say yes:** The gain is small, from 30% of the screen to 26%, but it is on every page.

| Now | After |
|---|---|
| <img src="img/E22-0-before.webp" width="380" alt="A shorter top on small phones: now"> | <img src="img/E22-0-after.webp" width="380" alt="A shorter top on small phones: after"> |

## Two questions from part 2

**Q1 · No weave at Basic effects.** From part 2, and I sent its picture then. On the Basic level the background would be a plain colour, which saves drawing on weak phones. My suggestion: yes. (That picture was sent in part 2's chat and isn't in this folder.)

**Q2 · Build 2.1.0-rc17 now.** For your 2019 Samsung, with parts 1 and 2: less memory and smoother scrolling. The alternative is one build once parts 3 and 4 are in. My suggestion: build it now.

For Q2, please also give the Samsung's model and Android version (Settings › About phone).

## Everything together

A cloud folder now, and with every suggestion that touches it:

| Now | After |
|---|---|
| <img src="img/hero-before.webp" width="380" alt="A cloud folder as it is now"> | <img src="img/hero-after.webp" width="380" alt="The same folder with every suggestion"> |
