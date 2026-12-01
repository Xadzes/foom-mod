# FOOM — Codex budget and verification policy

This document supplements the repository root `AGENTS.md`. It does not replace the existing engineering, safety, testing, or gameplay requirements. When instructions differ, use this document to decide **how to spend time and tool calls**, while preserving the original requirement to verify changes appropriately.
These rules apply to every FOOM task. Resource savings must preserve quality, required verification and existing gameplay.

## 1. Scope and autonomy

- Implement only the explicitly requested task and its strictly necessary dependencies.
- Do not implement roadmap items, speculative enhancements, cosmetic polish, or adjacent fixes without asking the owner.
- Prefer the smallest safe change. Inspect relevant files first; avoid repository-wide reading or refactoring unless needed to locate the defect.
- Use the relevant entries in `docs/ARCHITECTURE_MAP.md`. A local recipe or resource edit needs only the related files and documentation. Read the matching roadmap section when gameplay or milestone direction matters.
- Reuse existing implementations across elements and related creatures. Add classes and abstractions when they solve an actual need. Update the architecture map for substantial structural changes and keep unrelated optimizations out of local tasks.
- If a task expands materially beyond its scope, describe the blocker and stop for authorization.
- Respect the current worktree and uncommitted changes. Never overwrite another worktree. No `commit`, `push`, `merge`, version release, or destructive cleanup without the owner's permission.

## 2. Progressive verification instead of repeated full suites

Use the least costly verification that can catch the current class of failure:

1. **Small/local edit:** relevant static inspection, `git diff --check`, and targeted compile or test if available.
2. **Behavioral logic change:** focused unit tests / GameTests for the affected subsystem.
3. **Integration/worldgen/network/rendering change:** focused integration or real-client test as appropriate. Do not equate server GameTests with visual verification.
4. **Final candidate JAR or significant cross-system change:** `gradlew build` and the relevant regression suite. Run the full suite when required by the root `AGENTS.md`, by impact, or by owner request.

- Do not invoke a full build after every tiny edit. Batch coherent edits, then run verification.
- Use incremental Gradle builds. Skip routine `gradlew clean`; reserve cleaning for a specific diagnosed need.
- Reuse applicable build output and test results. Repeat a build for a changed input, a diagnosed failure, or an explicitly requested measurement.
- Do not repeat an unchanged test suite on unchanged inputs. Re-run only when the code/configuration or test conditions have changed, or to confirm a suspected flaky failure.
- After one unexplained failure, inspect the precise failure evidence before retrying. Never loop through retries without a new hypothesis.
- Do not weaken, skip, or delete failing tests to produce a green result. Report failures clearly.
- If verification is blocked by resources, environment, or missing dependencies, report the limitation explicitly and provide a JAR for manual testing when possible.

## 3. Logs, context, and commands

- Before opening logs, use `rg`, `Select-String`, or equivalent filters for errors, stack traces, and task-specific markers.
- Prefer the last ~100–200 relevant lines, a narrow stack trace, or an exact file range. Expand only if evidence requires it.
- Avoid repeatedly reading the entire source tree, giant logs, or generated files into conversation context.
- Exclude `build/`, `.gradle/`, `.git/`, `run/`, temporary worlds and backups from recursive search by default. Search them only when the task needs specific evidence from those paths.
- Read generated output, binaries and large logs only for a specific check. Filter command output and reuse the contents of unchanged files already read.
- Reuse already-established repository information and diagnostics within the same task.
- Prefer compact command output: exit code, relevant error summary, test counts, and artifact paths. Keep complete logs on disk; quote only relevant excerpts.
- Never expose access tokens, passwords, session identifiers, or other credentials from launcher logs and command output.

## 4. Controlled runtime testing

- Prefer manually supplied reproduction steps and owner-provided screenshots/logs when these answer the question.
- Do not launch multiple Minecraft clients or servers simultaneously.
- Launch a Minecraft client only when visual or client-side verification is needed.
- Avoid large world-generation surveys, dozens of seeds, lengthy soak tests, or screenshot loops unless the requested acceptance criterion depends on them.
- For statistical tasks, use a small pilot first, then one justified final sample. Record sample size, uncertainty, and known limitations.
- For visual changes, one focused client inspection is usually more valuable than repeated server-only tests. Ask the owner for a visual check when automation cannot verify it.
- Keep ordinary work in `run/`. Put isolated runs under `build/dev-runs/` and saved diagnostics under `build/diagnostics/`. Record the command, version and result for noteworthy runs.
- Clean up only processes and test artifacts started by the current task or explicitly authorized historical artifacts. Preserve user worlds, profiles, release JARs, original art, dependency caches and diagnostic evidence.
- Preview `tools/cleanup-dev.ps1` before using `-Apply`. Check resolved paths, links, tracked files and active processes for any additional candidate. Leave uncertain files for owner review.
- After successful checks, automatically run the approved cleanup for confirmed disposable test worlds. After failures, keep the relevant world state, logs and reports for diagnosis.
- Preserve the global Gradle cache. Remove local caches only to address a confirmed need.
- Keep the current JAR and previous stable JAR. Avoid accumulating intermediate JAR copies. Preserve editable models, original artwork and user saves.

## 5. Work budget and checkpoints

- State a compact plan before nontrivial changes: target files, minimal verification, and expected deliverable.
- Stop after **two unsuccessful approaches to the same issue** and provide evidence plus the next hypothesis; request direction instead of escalating indefinitely.
- Avoid inventing new subprojects or expanding tests to unrelated systems.
- End each task with a compact report covering changes, checks and outcomes, remaining limitations, the current JAR path when applicable, and which temporary artifacts were cleaned.
- When the user says "stop", stop; preserve unfinished work and summarize state. Do not claim completion or launch follow-on tasks.

## 6. FOOM-specific safeguards

- Preserve taming, mounting, movement, segment trailing, genetics, cargo, contracts, turret, sounds, persistence, worldgen, and existing items.
- Avoid chunk lifecycle hooks that synchronously load neighboring chunks. Keep worldgen changes within safe generation contexts; test with Sable when possible.
- `G:\FOOM MOD` is the active project directory. Treat every other worktree as independent until an owner-authorized integration.
- For animation changes, prioritize a single observable client result before broad performance or multi-entity testing.
- Do not claim a visual animation is fixed solely because `gradlew build` or GameTests pass.

## Acceptance criterion

Each change should be as small as practical, correctly tested for its actual risks, honestly reported, and ready for the owner to play. **Spend context and test time on unresolved evidence, not repetition.**
