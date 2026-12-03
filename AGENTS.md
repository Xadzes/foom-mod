# Codex instructions — FOOM

Project: FOOM Minecraft mod, Java 1.21.1, NeoForge, mod ID `foom`, package `com.foom`.

## Working directory and context
- Use `G:\FOOM MOD` as the active project directory. Keep other worktrees independent unless the owner explicitly requests work there.
- Start with the relevant section of [`docs/ARCHITECTURE_MAP.md`](docs/ARCHITECTURE_MAP.md). For an isolated recipe, asset or similar change, read only the files and documentation needed for that change.
- Read relevant [roadmap sections](docs/ROADMAP.md) for gameplay direction, design decisions and milestone context.
- The roadmap is **context, not authorization**. Implement only the specific task the user requests. Do not silently start future roadmap features.
- Before editing, inspect the actual repository state; roadmap implementation status is owner-reported and may lag behind code.

## Engineering rules
- Preserve existing foom taming, saddles, movement/trailing segments, cargo modules, contract logic, sounds and correct persistence under the current version's formats.
- Keep `Caterpillar.java` focused; add appropriately scoped classes for distinct systems, without unnecessary architecture.
- Important state changes and validation belong on the server; avoid duplicate rewards/items and unauthorized interactions.
- Avoid expensive per-tick scans, forced chunk loading and uncontrolled block modification.
- Respect existing gamerules, world protections and configurable controls.
- Build with `gradlew build` and run relevant GameTests after changes; never claim manual client verification without doing it.
- Clearly report changed files, behavior, test results, unresolved issues and any assumptions.
- Do not rewrite the roadmap's priorities or mark features complete without the owner's confirmation.
- Reuse `run/` for regular development and keep its saves and configuration. Store temporary diagnostics under `build/dev-runs/` and retain important logs or reports under `build/diagnostics/`.
- Preview cleanup with `tools/cleanup-dev.ps1`. Verify paths and confirm the candidate list before applying it. Preserve release artifacts, important reports, source art, user data and dependency caches.

## Save compatibility before 1.0.0

- FOOM does not require backward compatibility with older worlds before version 1.0.0. This policy takes precedence over earlier requirements to support older worlds.
- Do not spend development time or resources migrating old saves, data structures, NBT, genetics, equipment, contracts or other gameplay systems. Remove obsolete code kept solely for backward compatibility.
- Storage formats, identifiers, architecture, world generation and gameplay mechanics may change without support for previous versions. An update may require starting a new world.
- Prioritize clean architecture, performance, current-version stability and the quality of new mechanics. Test primarily in fresh worlds.
- Never delete or modify user saves without explicit permission.
- Maintain compatibility with Minecraft 1.21.1, NeoForge and Sable 2.0.5.
- Revisit save compatibility when FOOM reaches 1.0.0.

## Codex resource budget
- Follow the permanent [FOOM resource rules](CODEX_BUDGET_RULES.md) for scoped searches, incremental builds, targeted checks and safe cleanup after successful tests.
- Use these limits to manage time, tool calls, and verification effort while continuing to meet all existing quality and testing requirements in this file.

## Gameplay priority
The game is about **dangerous cargo deliveries, living modular caterpillar mounts, and satisfying progression**. Favor fun and reliable journeys over feature count.
