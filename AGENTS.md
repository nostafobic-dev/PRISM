# For any AI agent working on Qefto

Everything you need is in files. Don't count on an assistant's memory, yours or another's.

## Working for the owner

1. **Get both repos,** with the right to push: this one, and the owner's private notes repo, which holds the handoff, the decisions and how the owner works. It may be next to this one already. If not, look through the repos you can reach for the private one whose README opens with a "Start here" for AI agents; if you can't find or open it, ask the owner to add it, and wait. Without it you can't see what another agent has half done.
2. **Start at that repo's `README.md`.** It tells you what to read, how to take over half-done work, and how to leave yours so the next agent can.
3. **Read [CLAUDE.md](CLAUDE.md):** the rules here, for every agent, with the build and test commands.
4. **Start code work from [docs/SKELETON.md](docs/SKELETON.md),** the map of which files own what. For each skill that applies, read its `SKILL.md` directly under `.claude/skills/`; for UI changes, CLAUDE.md › Skills gives the order.

## Working for someone else

You can't see the private notes and don't need them. Read [CONTRIBUTING.md](CONTRIBUTING.md), [docs/SKELETON.md](docs/SKELETON.md) and [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md), then follow CLAUDE.md's Code and Build & test sections. Numbers such as N-386 and paths that aren't in this repo point into the owner's notes: skip them.
