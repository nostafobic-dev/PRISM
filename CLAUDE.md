# PRISM: rules for AI-assisted work

Read `docs/NEXT_SESSION.md` › Now and the latest few Live log entries first (two Claude accounts work on this repo at once: pull, read the log, add to it at every start, push and stop). PRISM is a from-scratch rebuild of an Android media app (download, convert, vault, local hub, broadcast). Open `RECALL.md`, `docs/FUTURE.md`, `docs/ROADMAP.md` or `docs/DECISIONS.md` only when the task needs history or a past decision; search them (grep), don't read them whole.

## Saving tokens (owner, 2026-12-11)
- **One session per batch:** finish a batch, push, write the handoff in NEXT_SESSION, then stop and tell the owner to start a new session. Don't run several batches in one conversation.
- **Long sessions:** once a conversation gets long (it has been compacted, or many big files and logs have been read), warn the owner that a new session will give better accuracy and code quality. Do it at the next safe stop: commit and push what passes, write the handoff in NEXT_SESSION, then say so plainly.
- **Tests:** focused tests (`--tests '*X*'`) while working; the full suite once, before each APK.
- **Screenshots:** crop to the part that changed (python/PIL into the scratchpad) before looking at it.
- **Big files:** go by `docs/SKELETON.md`, then grep for the function; read line ranges, not whole files.

**To fix a bug or change one area, start from `docs/SKELETON.md`:** it says which files own each side (Media, Hub, Cloud, Files), the shared parts (frame, player, design kit), the links between sides, a symptom → files table and the tests per side. Read only the files it points to; leave the other sides alone. Keep it current: a commit that adds, moves, renames or deletes a file, or makes one side call another, updates SKELETON.md too.

## Ground rules
- Do only the step that was asked. No drive-by refactors, renames or reformatting.
- Work on `main` (owner's decision, 2026-12-03: all work happens there now). Commit each step that compiles and passes tests, then push `main`.
- Update docs in the same commit as the code, and only these: CHANGELOG (with **Test this**), the NEXT_SESSION Live log and Now line, `docs/SKELETON.md` if files moved or sides got linked, DECISIONS only when a real choice was made, the README's version and APK table when the version changes. STATUS, RECALL and ROADMAP are frozen at 2.0.0-rc1 (history only); don't update them, except STATUS's Bucket list.
- Ask the owner before anything that changes privacy, security, licensing, package ID or signing.
- Never log or commit codes, cookies, tokens, passphrases or release keys. `app/debug.keystore` is a deliberate public debug key.

## Code
- Package `dev.nostafobic.prism`. No `androidx.compose.material*` imports, ever. Use `design/` components and extend the kit when something is missing.
- Spacing from `PrismSpace`, radii from `PrismRadius`, colors from `PrismColors`, text from `Prism.type`.
- Read animated values in layout/draw lambdas; no timer-driven recomposition of whole screens.
- Long-running work must be cancellable and must destroy its process on cancel.
- Port logic from `reference/v1.2.0/` only after checking its findings in `docs/reference/v1.2.0-master-audit.md`. Never edit `reference/`. It is kept out of the public repo (`.gitignore`); it is only in the owner's zips.

## Build & test
```sh
export ANDROID_HOME=/root/android-sdk     # cloud container; Android Studio sets this itself
./gradlew :app:testDebugUnitTest --console=plain   # unit + screenshot tests → app/build/screenshots/*.png
./gradlew :app:assembleDebug --console=plain
```
- Look at the screenshot PNGs after any UI change, cropped to what changed.
- Maven Central sometimes answers 429 in the cloud container. Retry with `--max-workers=1` after a pause.
- Commit messages: `M<n>: <what changed>`.
