# FOOM — Codex budget and verification policy

This document supplements the repository root `AGENTS.md`. It does not replace the existing engineering, safety, testing, or gameplay requirements. When instructions differ, use this document to decide **how to spend time and tool calls**, while preserving the original requirement to verify changes appropriately.

## 1. Scope and autonomy

- Implement only the explicitly requested task and its strictly necessary dependencies.
- Do not implement roadmap items, speculative enhancements, cosmetic polish, or adjacent fixes without asking the owner.
- Prefer the smallest safe change. Inspect relevant files first; avoid repository-wide reading or refactoring unless needed to locate the defect.
- If a task expands materially beyond its scope, describe the blocker and stop for authorization.
- Respect the current worktree and uncommitted changes. Never overwrite another worktree. No `commit`, `push`, `merge`, version release, or destructive cleanup without the owner's permission.

## 2. Progressive verification instead of repeated full suites

Use the least costly verification that can catch the current class of failure:

1. **Small/local edit:** relevant static inspection, `git diff --check`, and targeted compile or test if available.
2. **Behavioral logic change:** focused unit tests / GameTests for the affected subsystem.
3. **Integration/worldgen/network/rendering change:** focused integration or real-client test as appropriate. Do not equate server GameTests with visual verification.
4. **Final candidate JAR or significant cross-system change:** `gradlew build` and the relevant regression suite. Run the full suite when required by the root `AGENTS.md`, by impact, or by owner request.

- Do not invoke a full build after every tiny edit. Batch coherent edits, then run verification.
- Do not repeat an unchanged test suite on unchanged inputs. Re-run only when the code/configuration or test conditions have changed, or to confirm a suspected flaky failure.
- After one unexplained failure, inspect the precise failure evidence before retrying. Never loop through retries without a new hypothesis.
- Do not weaken, skip, or delete failing tests to produce a green result. Report failures clearly.
- If verification is blocked by resources, environment, or missing dependencies, report the limitation explicitly and provide a JAR for manual testing when possible.

## 3. Logs, context, and commands

- Before opening logs, use `rg`, `Select-String`, or equivalent filters for errors, stack traces, and task-specific markers.
- Prefer the last ~100–200 relevant lines, a narrow stack trace, or an exact file range. Expand only if evidence requires it.
- Avoid repeatedly reading the entire source tree, giant logs, or generated files into conversation context.
- Reuse already-established repository information and diagnostics within the same task.
- Prefer compact command output: exit code, relevant error summary, test counts, and artifact paths. Keep complete logs on disk; quote only relevant excerpts.
- Never expose access tokens, passwords, session identifiers, or other credentials from launcher logs and command output.

## 4. Controlled runtime testing

- Prefer manually supplied reproduction steps and owner-provided screenshots/logs when these answer the question.
- Do not launch multiple Minecraft clients or servers simultaneously.
- Avoid large world-generation surveys, dozens of seeds, lengthy soak tests, or screenshot loops unless the requested acceptance criterion depends on them.
- For statistical tasks, use a small pilot first, then one justified final sample. Record sample size, uncertainty, and known limitations.
- For visual changes, one focused client inspection is usually more valuable than repeated server-only tests. Ask the owner for a visual check when automation cannot verify it.
- Clean up only processes and test artifacts started by the current task; do not kill unrelated processes or delete existing worlds.

## 5. Work budget and checkpoints

- State a compact plan before nontrivial changes: target files, minimal verification, and expected deliverable.
- Stop after **two unsuccessful approaches to the same issue** and provide evidence plus the next hypothesis; request direction instead of escalating indefinitely.
- Avoid inventing new subprojects or expanding tests to unrelated systems.
- At the end of one cohesive task, report: (1) changes, (2) checks actually run and outcomes, (3) unchecked risks, (4) JAR path/version/worktree if produced, and (5) exact next action for the owner.
- When the user says "stop", stop; preserve unfinished work and summarize state. Do not claim completion or launch follow-on tasks.

## 6. FOOM-specific safeguards

- Preserve taming, mounting, movement, segment trailing, genetics, cargo, contracts, turret, sounds, persistence, worldgen, and existing items.
- Avoid chunk lifecycle hooks that synchronously load neighboring chunks. Keep worldgen changes within safe generation contexts; test with Sable when possible.
- Treat the `smooth-caterpillar` and `recovery-worldgen` worktrees as independent until an owner-authorized integration.
- For animation changes, prioritize a single observable client result before broad performance or multi-entity testing.
- Do not claim a visual animation is fixed solely because `gradlew build` or GameTests pass.

## Acceptance criterion

Each change should be as small as practical, correctly tested for its actual risks, honestly reported, and ready for the owner to play. **Spend context and test time on unresolved evidence, not repetition.**
