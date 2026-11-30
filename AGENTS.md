# Codex instructions — FOOM

Project: FOOM Minecraft mod, Java 1.21.1, NeoForge, mod ID `foom`, package `com.foom`.

## Read first
- Read [`docs/ROADMAP.md`](docs/ROADMAP.md) to understand the overall game vision, current status, design decisions and proposed milestones.
- The roadmap is **context, not authorization**. Implement only the specific task the user requests. Do not silently start future roadmap features.
- Before editing, inspect the actual repository state; roadmap implementation status is owner-reported and may lag behind code.

## Engineering rules
- Preserve existing foom taming, saddles, movement/trailing segments, cargo modules, contract logic, sounds and persistence.
- Keep `Caterpillar.java` focused; add appropriately scoped classes for distinct systems, without unnecessary architecture.
- Important state changes and validation belong on the server; avoid duplicate rewards/items and unauthorized interactions.
- Avoid expensive per-tick scans, forced chunk loading and uncontrolled block modification.
- Respect existing gamerules, world protections and configurable controls.
- Build with `gradlew build` and run relevant GameTests after changes; never claim manual client verification without doing it.
- Clearly report changed files, behavior, test results, unresolved issues and any assumptions.
- Do not rewrite the roadmap's priorities or mark features complete without the owner's confirmation.

## Codex resource budget
- Follow [`CODEX_BUDGET_RULES.md`](CODEX_BUDGET_RULES.md) for all subsequent tasks in this repository.
- Use these limits to manage time, tool calls, and verification effort while continuing to meet all existing quality and testing requirements in this file.

## Gameplay priority
The game is about **dangerous cargo deliveries, living modular caterpillar mounts, and satisfying progression**. Favor fun and reliable journeys over feature count.
