# PRISM: rules for AI-assisted work

Read `docs/NEXT_SESSION.md` first (handoff, current state and the **Live log**: two Claude accounts work on this repo at once, so pull, read the log, and add to it at every start, push and stop), then `RECALL.md` for the history of this project. PRISM is a from-scratch rebuild of an Android media app (download, convert, vault, local hub, broadcast). Read `docs/FUTURE.md` first (the owner's plan and current phase), then `docs/ROADMAP.md` and the doc for the area you touch.

**To fix a bug or change one area, start from `docs/SKELETON.md`:** it says which files own each side (Media, Hub, Cloud, Files), the shared parts (frame, player, design kit), the links between sides, a symptom → files table and the tests per side. Read only the files it points to; leave the other sides alone. Keep it current: a commit that adds, moves, renames or deletes a file, or makes one side call another, updates SKELETON.md too.

## Ground rules
- Do only the step that was asked. No drive-by refactors, renames or reformatting.
- Work on `main` (owner's decision, 2026-12-03: all work happens there now). Commit each step that compiles and passes tests, then push `main`.
- Update docs in the same commit as the code: CHANGELOG (with **Test this**), ROADMAP status, README table, DECISIONS if a choice was made, `docs/SKELETON.md` if files moved or sides got linked.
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
- Look at the screenshot PNGs after any UI change.
- Maven Central sometimes answers 429 in the cloud container. Retry with `--max-workers=1` after a pause.
- Commit messages: `M<n>: <what changed>`.
