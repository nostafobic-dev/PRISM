# QEFTO: rules for AI-assisted work

## The private notes (owner, 2026-12-25)
- **Where they are:** the handoff and its live log (`docs/NEXT_SESSION.md`), `docs/DECISIONS.md`, `docs/STATUS.md`, `docs/FUTURE.md`, `docs/ROADMAP.md`, `RECALL.md`, most of `docs/redesign/` and the `personal-app-standards` skill are in the owner's private notes repo: in its `Qefto/` folder with the same paths, the skill in its `.claude/skills/`. **A path named in these rules, SKELETON or a code comment that isn't in this repo is there.**
- **At the start:** get it next to this one, with push access: [AGENTS.md](AGENTS.md) says how to find it. Its `README.md` comes first: what to read, how to take over half-done work, how to leave yours. If you can't reach it, tell the owner and wait: without the handoff you can't see what another session is doing.
- **Files, not memory:** any agent must be able to carry on from the two repos alone. What the next one needs (a decision, a finding, where a half-done file stands) goes into the notes, never only into an assistant's memory or the chat.
- **Never in this repo:** what the notes say about the owner's plans, taste or reasons, the notes repo's name, or **the owner's words quoted**. In code comments, CHANGELOG, SKELETON, release notes and commit messages, say in your own words what was asked for. Quotes go in the notes only. (Older entries keep theirs.)
- **Never hidden:** the code, every commit, the Actions runs, what changed for users (CHANGELOG), known limits people should know about, and Claude's part in the work. F-Droid also wants to see the development in public.

## Start here
Read `docs/NEXT_SESSION.md` › Now and the latest few Live log entries first (sessions can overlap: pull, read the log, add to it at every start, push and stop). QEFTO (called PRISM up to 2.0.0, so history docs say PRISM; N-323; the first QEFTO version is 2.1.0, whose test builds 2.0.1-rc1 and rc2 still carry the old number, N-325) is a from-scratch rebuild of an Android media app (download, convert, vault, local hub, broadcast). Open `RECALL.md`, `docs/FUTURE.md`, `docs/ROADMAP.md` or `docs/DECISIONS.md` only when the task needs history or a past decision; search them (grep), don't read them whole.

## Saving tokens (owner, 2026-12-11)
- **One session per batch:** finish a batch, push, write the handoff in NEXT_SESSION, then stop and tell the owner to start a new session. Don't run several batches in one conversation.
- **Long sessions:** once a conversation gets long (it has been compacted, or many big files and logs have been read), warn the owner that a new session will give better accuracy and code quality. Do it at the next safe stop: commit and push what passes, write the handoff in NEXT_SESSION, then say so plainly.
- **Long lists, one APK at the end (owner, 2026-12-18):** when the owner sends more bugs or features than one session can do, split them into parts, one part per session. Each part ends with the full suite, a commit and push to `main`, its lines in one CHANGELOG entry for the coming build (headed "not built yet", **Test this** included) and the handoff. No APK and no version bump per part. Once every part is done, bump the version, build, sign and send one APK. If an APK in the middle seems worth it (a fix the owner should check on the phone before the next part builds on it), ask the owner first.
- **Tests:** focused tests (`--tests '*X*'`) while working; the full suite at the end of each part and before each APK.
- **Screenshots:** crop to the part that changed (python/PIL into the scratchpad) before looking at it.
- **Big files:** go by `docs/SKELETON.md`, then grep for the function; read line ranges, not whole files.

**To fix a bug or change one area, start from `docs/SKELETON.md`:** it says which files own each side (Media, Hub, Cloud, Files), the shared parts (frame, player, design kit), the links between sides, a symptom → files table and the tests per side. Read only the files it points to; leave the other sides alone. Keep it current: a commit that adds, moves, renames or deletes a file, or makes one side call another, updates SKELETON.md too.

## Ground rules
- **Use independent judgment.** Check the owner's proposed approach against their goal and the evidence. If an assumption looks wrong or a different approach would work better, say so before acting. Explain the risk or trade-off, recommend a concrete alternative when possible, and respect the owner's informed choice.
- Do only the step that was asked. No drive-by refactors, renames or reformatting.
- Work on `main` (owner's decision, 2026-12-03: all work happens there now). Commit each step that compiles and passes tests, then push `main`. **Except F-Droid build work** (WebP, yt-dlp, TDLib, the dependency list; N-386): it stays on its own branch until the owner has tested it on a real phone and asks for the merge; its rules are in NEXT_SESSION › F-Droid plan.
- Update docs with the code, and only these. In the same commit: CHANGELOG (with **Test this**), `docs/SKELETON.md` if files moved or sides got linked, the README's version and APK table when the version changes. In the private notes, committed and pushed right after (`Qefto: <what>`): the NEXT_SESSION Live log and Now line, DECISIONS only when a real choice was made. STATUS, RECALL and ROADMAP are frozen at 2.0.0-rc1 (history only); don't update them, except STATUS's Bucket list.
- Ask the owner before anything that changes privacy, security, licensing, package ID or signing.
- Never log or commit codes, cookies, tokens, passphrases or release keys. `app/debug.keystore` is a deliberate public debug key.

## Code
- Package `dev.nostafobic.qefto`. No `androidx.compose.material*` imports, ever. Use `design/` components and extend the kit when something is missing.
- Spacing from `QeftoSpace`, radii from `QeftoRadius`, colors from `QeftoColors`, text from `Qefto.type`.
- The cloud's purposes inside the encryption keep the old name on purpose (`prism-cloud-master-v1`, `prism-cloud-op-v1`, `prism-safe-index-v1`, the checkpoint purposes, the `PRSM` file magic; N-323), as do PRISM's hub hello and the `PRISM_*` build settings: never rename them, or existing clouds and builds break. The labels people see in the channel are Qefto's since 2.1.0-rc6 (`qefto:op1:`, `qefto:key1:`…, `.qefto` files, the `[qefto-cloud:v1]` marker, "Qefto Cloud"; N-342, N-347); PRISM's and QEFTO's old ones (`prism:op1:`…, `.prsm`, `[prism-cloud:v1]`, "PRISM Cloud", "QEFTO Cloud") are read forever: never drop them.
- Read animated values in layout/draw lambdas; no timer-driven recomposition of whole screens.
- Long-running work must be cancellable and must destroy its process on cancel.
- Port logic from `reference/v1.2.0/` only after checking its findings in `docs/reference/v1.2.0-master-audit.md`. Never edit `reference/`. It is kept out of the public repo (`.gitignore`); it is only in the owner's zips.
- Hub web pages (`app/src/main/assets/hub/`, N-268): lengths in rem (px only for hairlines ≤ 1.5 px and media queries; `Rc8Test` checks); the root size comes from the screen (vw/svh), and an upright touch screen takes the phone layout. Check changes with the preinstalled Playwright at a phone size, a zoomed phone (e.g. 328×600 at DPR 3.9, as ColorOS's larger text does) and desktop: same proportions, Send and pairing without scrolling.

## Skills (owner, 2026-12-12: "use them from now on"; unslop 2026-12-18: "use it for every ui based decision from now on")
The owner's `personal-app-standards` is in the private notes repo (`.claude/skills/`). `.claude/skills/` here holds [unslop](https://github.com/heydamir/unslop) (commit `7b01aa9`, CC BY 4.0 by Damir Sokolovsky: `.claude/skills/UNSLOP-LICENSE`; keep its credit lines in every copy; N-325) and seven skills from [ui-ux-pro-max-skill](https://github.com/nextlevelbuilder/ui-ux-pro-max-skill) (v2.15.0, commit `24355cf`, MIT: `.claude/skills/UI-UX-PRO-MAX-LICENSE`; N-269).
- **Every UI decision** (app screens, design kit, themes, web pages, icons, copy on screen, motion): run it through `unslop` first: its audit (`references/signs.md`), the five-line direction, then its nine passes in order, values from `references/tokens.md`. It is written for web: in the app, px means dp, its lucide and font picks become the app's own icons and `Qefto.type`, and its "set the direction and stop" step means showing the owner the audit and direction before changing code. Its `scripts/` only work on web pages (`snapshot.mjs` saves a page; `story.mjs` renders a before/after video, only when the owner asks); its image generation is never used without asking.
- **Then** use `ui-ux-pro-max` and `personal-app-standards`. Search one concern at a time, e.g. `python3 .claude/skills/ui-ux-pro-max/scripts/search.py "badge count screen reader" --domain ux`, and `--stack jetpack-compose` for Compose code (the web pages are plain HTML/CSS, no framework). Before handing over app UI, go through `ui-ux-pro-max/references/pro-rules.md` › Pre-Delivery Checklist.
- **Who wins:** the owner's request › these rules (design kit, no Material, `QeftoSpace`/`QeftoColors`/`Qefto.type`, the decisions in DECISIONS, and the owner's core ideas such as the side changing) › `personal-app-standards`' [E] and [O] rules (the owner's own words, accessibility, security) › `unslop` › the rest of `personal-app-standards` › the other skills, whose results are suggestions. When unslop overrides a standards rule, say so in the report. Never bring Tailwind, shadcn, GSAP or Material into the app; don't write the skills' `design-system/` output (`--persist`) into the repo unless asked.
- `design-system`, `brand`, `design`, `ui-styling`, `banner-design`, `slides` are for web, brand and marketing work (store graphics, banners, slides); use them only when the task is that.
- **Privacy:** `design`'s logo, icon and CIP generators send prompts to outside AI services (Gemini, Atlas Cloud, MuAPI, UberLLM) with API keys: ask the owner first, never commit keys or `.env` files. `ui-styling/scripts/shadcn_add.py` runs `npx`: not for QEFTO. Keep project details out of search queries.
- **Updating them:** clone the repo into the scratchpad, read what changed (SKILL.md files and scripts), copy its `.claude/skills/*` (unslop: `skills/unslop/*`) over these, note the new commit here.

## Build & test
```sh
export ANDROID_HOME=/root/android-sdk     # cloud container; Android Studio sets this itself
# A fresh cloud container has no SDK (no $ANDROID_HOME/platforms): install it once (≈ 2 min), from the repo root:
#   mkdir -p $ANDROID_HOME/cmdline-tools && curl -sSfL -o /tmp/clt.zip https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip
#   unzip -q -o /tmp/clt.zip -d $ANDROID_HOME/cmdline-tools && mv $ANDROID_HOME/cmdline-tools/cmdline-tools $ANDROID_HOME/cmdline-tools/latest
#   yes | $ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager --sdk_root=$ANDROID_HOME "platforms;android-36" "build-tools;36.0.0" "platform-tools"
#   echo "sdk.dir=$ANDROID_HOME" > local.properties     # gitignored
# In the cloud, always pass -I tools/cloud/mirror.gradle (Maven Central answers 429 there; this routes it through Google's mirror).
./gradlew -I tools/cloud/mirror.gradle :app:testDebugUnitTest --tests '*X*' --console=plain   # focused, while working
./gradlew -I tools/cloud/mirror.gradle :app:testDebugUnitTest --console=plain   # full suite ≈ 15 min: run it in the background
./gradlew -I tools/cloud/mirror.gradle :app:lintDebug :app:assembleOptimized --console=plain   # before each APK (≈ 5 min)
```
- Unit + screenshot tests write `app/build/screenshots/*.png`; look at them after any UI change, cropped to what changed. Results: sum `tests`/`failures`/`errors` over `app/build/test-results/testDebugUnitTest/*.xml`.
- APK: `app/build/outputs/apk/optimized/app-arm64-v8a-optimized.apk`; check it with `$ANDROID_HOME/build-tools/36.0.0/aapt2 dump badging <apk> | head -1`, copy it to the scratchpad as `QEFTO-<version>-arm64-v8a-optimized.apk` and send it to the owner.
- A new release: `versionCode`/`versionName` in `app/build.gradle.kts`, the README's status line and APK table, a CHANGELOG entry with **Test this**, `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (≤ 500 characters; `tools/readme/store.py --check`), the Now line (next versionCode and decision number).
- If Maven still answers 429, retry with `--max-workers=1` after a pause.
- Commit messages: `M<n>: <what changed>`.
