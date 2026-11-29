# FOOM — Development Roadmap

> **Project:** FOOM · Minecraft 1.21.1 · NeoForge · Mod ID `foom` · Java package `com.foom`  
> **Repository:** `Xadzes/foom-mod` · **Working directory:** `G:\FOOM MOD`  
> **Document:** design roadmap, reviewed against the local source tree on 2026-11-25.
> **Status source:** the current working-copy version is `0.7.5`. This is not a published-release claim; the worktree contains uncommitted changes. Feature details and evidence are summarized in [IMPLEMENTED_FEATURES_0.7.5.md](./IMPLEMENTED_FEATURES_0.7.5.md). Proposed scopes below remain design context unless explicitly marked as implemented.

## 1. Vision

FOOM is an exploration, companionship, logistics, breeding and combat mod about giant segmented caterpillar-like creatures called **fooms**. The world has survived a **magical apocalypse**. Settlements rely on fooms and crystal infrastructure to maintain trade across dangerous wilderness.

**Core fantasy:** ride a distinctive companion into the unknown; discover routes, settlements, creatures and mysteries; gradually build a caravan and a lineage of fooms. Deliveries provide reasons to travel, **not an obligation**. Quiet travel and exploration must remain fun independently of contracts.

**Design pillars**
1. Travel is intrinsically enjoyable: responsive mounts, readable navigation, varied environments and encounters.
2. Each foom is an individual: appearance, traits, stats, temperament and inherited features.
3. Gameplay has meaningful choices: speed vs cargo vs combat vs flight; no single universal best foom.
4. The world feels alive without the player: settlements, crystal beacons, Crystallixes, giant road-making fooms.
5. Progression is discoverable and fair: understandable GUI, transparent trait effects and risks, no unexplained permanent losses.
6. Server-authoritative mechanics, persistence, multiplayer compatibility and performance are requirements, not polish.

## 2. Current baseline: FOOM 0.7.5 working copy

The previous v0.6.5-only baseline and “not an audit” warning are superseded by the source review on 2026-11-25. The current snapshot includes the 0.6.6 Crystal Network, 0.6.7 delivery UX, foom genetics/forms and abilities, breeding, and new model tooling. See [IMPLEMENTED_FEATURES_0.7.5.md](./IMPLEMENTED_FEATURES_0.7.5.md) for the full inventory and limits.

- Minecraft Java **1.21.1**, NeoForge **21.1.266**, mod ID `foom`.
- Version property: **0.7.5**. The local working tree is dirty; do not treat this number as a release tag.
- Latest verification in this working session: `gradlew.bat build` succeeded and `gradlew.bat runGameTestServer` passed **121 required GameTests**.
- The ordinary foom Blockbench geometry pipeline and client probe are recorded as successful. Owner visual inspection in a normal world remains open.
- The Crystal Turret has functional server-side energy, owner/rider-gated targeting and firing, damage, cooldown and persistence, plus its dedicated UI and client beam/sound feedback. Owner visual verification of the turret in a normal world remains open.
- No new next milestone is assigned here. Do not infer one from the historical version sequence.

## 3. Version overview

| Version | Theme | Status |
|---|---|---|
| **0.6.5** | Contracts and ambushes | Implemented in code; field verification remains limited |
| **0.6.6** | Crystal Network: stations, beacons, undiscovered villages | Implemented in code and covered by historical GameTests |
| **0.6.7** | Delivery UX and route diversity | Implemented in code; some full-route client checks remain open |
| **0.7.0** | Multi-foom caravans | Not implemented as a commandable caravan system; owner-follow exists |
| **0.7.1** | Living fooms: visuals, animation, size variation, Guardian redesign | Core genome/visual changes implemented; ordinary-form model tooling under owner review |
| **0.7.2** | New anatomical traits and specialized movement/combat | Forms and multiple abilities implemented in code |
| **0.7.3** | Breeding, inherited traits, genetics and stats UI | Implemented in code; GameTests cover inheritance and save/load |
| **0.7.4** | Cloning, mutations and risk | Natural mutations/genetics exist; cloning station and risk procedure not implemented |
| **0.7.5** | Current source snapshot and Blockbench integration | Version property is 0.7.5; working tree is uncommitted; the Crystal Turret is functional in code |
| **0.8.0** | Modular weapons and elemental systems | Broader weapon modules and elemental systems remain planned; the Crystal Turret is implemented in the 0.7.5 working source |
| **0.8.1** | Flying foom and flying Crystallixes | Flying form/upgrades and flying Crystallix exist; further species/gameplay expansion remains |
| **0.8.5** | Giant neutral road fooms and speed roads | Experimental concept |
| **0.9.0** | Mega-boss with breakable body parts | Planned |
| **0.9.5** | Balancing, polish, accessibility and stability | Planned |
| **1.0.0** | Public release | Goal |

Version numbers are planning milestones, not release promises. The sections below preserve earlier design/acceptance criteria; a heading marked implemented is not an instruction to reimplement it. Smaller patches (`0.x.y`) may be inserted for bug fixes.

---

## 4. FOOM 0.6.6 — Crystal Network — IMPLEMENTED IN CODE

**Current status:** the Crystal Beacon, persisted village registry, generated stations in the supported vanilla village styles, Foom Master integration, bounded village search and station delivery fallback exist in the source. Automated coverage is present. A full, uninterrupted fresh-world ride through the complete loop is not claimed as manually verified.

### Player experience

A player creates a fresh world, finds their **first village**, encounters a Foom Master and a small station with a glowing cyan crystal beacon, and accepts a contract to a **real village they have never visited**. The compass guides the journey. Crystal beacons are infrastructure left by survivors of the magical apocalypse; their network keeps settlements connected.

### Scope

- Add a recognizable compact Foom Station (target footprint around 5×5–9×9) to **every newly generated vanilla village** in relevant biomes: plains, desert, savanna, taiga, snowy.
- Provide a Foom Master in every village without duplicating villagers or forcibly replacing unrelated professions. Ensure job-site logic and the existing 15 trades remain functional.
- Add `foom:crystal_beacon` (unless equivalent ID already exists) with localized name, model, subtle cyan beam, particles and right-click Crystal Network UI.
- Show actual discoverable village destinations, direction, distance, discovery/activation state, and available contract difficulties. Keep compass as primary travel navigation; raw coordinates can be secondary.
- **Critical:** do not require the player to explore a destination before a contract can be offered.
- Discover real village structures using verified 1.21.1/NeoForge APIs, bounded search and persisted server cache. Never invent villages. Do not scan the world every tick, synchronously search unbounded regions per GUI click, or access worldgen state unsafely from background threads.
- Separate **located village** (structure position known) from **activated station** (actual beacon confirmed in loaded world).
- Bind a new contract to a village identity/dimension/position; select a valid recipient upon arrival if necessary. Allow a carefully validated destination-beacon fallback if villagers are missing. Do not allow delivery in the wrong village or double reward.
- Preserve existing contract records, item IDs, player data, and trade behavior.
- **Testing assumption:** the developer currently creates a fresh world for each test. **Automatic retrofit/migration of buildings into old villages is explicitly deferred.** However, existing saved contracts and IDs must not break.

### Risks / implementation notes

- Vanilla structure-location APIs may search expensively or have constraints on unexplored terrain. Codex must first inspect actual APIs and explain limitations. A visible “searching” state is preferable to freezing the server.
- Guaranteed station placement via village jigsaw/structure pools is not trivial. Test generation across many seeds and biomes. If absolute coverage is not achieved, report exceptions rather than claiming guarantee.
- Do not build an unrelated second contract system inside the beacon GUI.

### Acceptance criteria

- Fresh-world first village has a functioning Foom Station, beacon and Foom Master across tested biome variants.
- First-village player can accept a contract to a **not-yet-visited real village**.
- Compass navigates to target, cargo is delivered once, and correct reward is granted.
- World/server restart preserves network and contract state; multiplayer cannot spoof destinations.
- No visible client/server freeze, runaway chunk generation, duplicate villagers/stations, or regressions to existing GameTests.

## 5. FOOM 0.6.7 — Route and delivery UX — IMPLEMENTED IN CODE

**Current status:** route history/diversity, contract HUD and markers, crystal compass and configurable riding camera zoom exist. Some journey and visual scenarios still need normal-world client checks.

### Scope

- **Destination diversity:** the destination village must not repeat any of the **last three completed delivery destination villages** for the same player when at least one valid alternative exists. Define whether abandoned/expired contracts count (default: completed only). Persist rolling history, including village identity + dimension; do not compare only coordinates or names. When fewer than four eligible villages exist, relax the restriction in a documented deterministic order instead of making contracts impossible.
- Make the delivery objective a legible **3D world-space marker**, inspired by readable waypoint markers in 2000s racing games. Show destination/turn-in point, distance and unobtrusive animation; avoid excessive screen clutter, occlusion and through-wall confusion. Offer visibility settings.
- When mounting a foom, smoothly **pull back the third-person camera** for better visibility of the mount and terrain. Restore previous camera behavior on dismount. Avoid clipping, nausea and unwanted forced perspective changes; respect first-person preference and other camera mods where possible.
- Improve route hints, UI clarity, failure messages, target identification and contract compass feedback.

### Acceptance criteria

- Last-three rule works per player across logout/restart and handles scarce villages.
- Waypoint is readable in daylight, night, forest and village; no HUD overlap.
- Camera behavior is smooth, reversible and configurable; mount/dismount does not leave persistent offsets.

## 6. FOOM 0.7.0 — Caravans — NOT IMPLEMENTED AS A FULL SYSTEM

**Current status:** a tamed foom can follow its owner and recover from long distances using safe-position checks. There is no persistent caravan roster, group command UI, formation management or complete multi-foom pathing system. Keep this milestone open.

### Scope

- Player can assemble a caravan of multiple tamed fooms with one leader; other fooms follow at safe distances.
- Support follower cargo fooms, group commands (follow, wait, regroup, dismiss), and UI showing members/cargo status.
- Safe formation, collision avoidance, pathing around obstacles and recovery when followers lag behind.
- Define how combat escorts (including Bone Guardian) protect the group without being used as cargo carriers.
- Prevent item duplication or loss when a caravan is unloaded, disbanded, teleported by commands, or the server restarts.
- Keep contracts optional: caravans also work for free exploration and ordinary inventory transport.

### Acceptance criteria

- Several fooms can travel over natural terrain without persistent traffic jams.
- Cargo, ownership and follower links survive reload; no duplication.
- Leader dismount/death, follower death, dimension changes and unloaded chunks have safe, documented outcomes.
- Multiplayer caravans do not merge or steal ownership.

## 7. FOOM 0.7.1 — Living fooms and Guardian redesign — PARTIAL

**Current status:** persistent appearance/genome, scale variation, eyes, markings, temperament, articulated models and Guardian behavior are present in code. The current Blockbench integration is for the ordinary foom; owner review of in-game appearance and remaining forms is still open.

### Scope

- Improve ride animation: leg motion, body articulation, turns, idle breathing, acceleration/deceleration and terrain response.
- Introduce **overall per-foom size variation 0.85–1.15** (baseline 1.0), seeded and persisted per creature.
- Introduce **independent per-segment size variation**, within a visually controlled range (proposed starting range 0.85–1.15, tune after testing). Avoid clipping, hitbox mismatch and broken saddle/cargo attachment.
- Add varied **eye shapes and facial expressions** (e.g. calm, curious, sleepy, alert, angry); ensure recognizable color variants and readable face at normal camera distance.
- **Redesign Bone Guardian Foom** while preserving exactly **head + one body segment + scorpion tail**, its combat-escort role, no cargo and existing ownership behavior.
- Bone Guardians should **spawn naturally in pairs**. Clarify whether pair spawning applies only to natural spawns (recommended) or also to breeding/commands; do not multiply already spawned individuals after reload.
- Keep visual randomness deterministic and synchronized across clients.

### Acceptance criteria

- Size/appearance stable after reload, not rerolled on each client.
- Rider position, collision and animation remain correct for smallest/largest creatures.
- Guardian naturally appears in pairs, without infinite duplicate spawning.
- Reasonable animation performance in a caravan.

## 8. FOOM 0.7.2 — New anatomical traits — IMPLEMENTED IN CODE

**Current status:** the SPRINTER, AQUATIC and FLYING forms, gills/fins, front-claw attack, and additional organs/abilities are represented in the current genome and gameplay code. Compatibility and ability behaviors have GameTest coverage. The numerical proposals below are historical design values; use current code/configuration rather than treating this list as authoritative balance data.

### Traits to add

1. **Streamlined body + narrow head + exactly two body segments**: speed **+20%**. Define trait identity, spawn rarity, compatibility with other body-count mutations and whether cargo capacity changes (not decided). The short two-segment anatomy must be visually real, not only a tooltip.
2. **Gills and flippers**: improve swimming and underwater traversal. Specify swim speed, breathing behavior and rider handling after prototype; do not silently grant unrelated water-walking effects.
3. **Front legs / striking forelimbs**: area-of-effect attack dealing **5 hearts = 10 HP** with a **10-second cooldown**. Define radius, target filters, animation, knockback and friendly-fire policy before coding. Server-authoritative cooldown; no hits on owner/allies.

### Integration

- Existing `LONG_ANTENNAE`, `SIDE_SPIKES`, `BONE_VISOR`, `FLUFFY_CREST`, `CRYSTAL_HORNS` remain valid.
- Each trait must have explicit **rarity**, visible anatomy, effects on **HP / movement speed / damage**, compatibility rules and stacking behavior. “No modifier” is a valid explicit value.
- Avoid impossible model combinations (e.g. mutually exclusive body morphs) and explain incompatibility in UI.
- Balance combat skills against existing spikes/horns and Bone Guardian.

### Acceptance criteria

- New traits appear on spawn, save/load and display correctly in UI.
- Speed bonus is measurable; swimming works in water; AoE damage and 10-second cooldown match spec.
- Owner, other tamed fooms and peaceful villagers are not accidentally attacked.

## 9. FOOM 0.7.3 — Breeding, inheritance and individual stats — IMPLEMENTED IN CODE

**Current status:** same-owner breeding, server-side inheritance, genome persistence, stat modifiers and the Foom Anatomy/Details UI exist. Breeding balance and full multiplayer play remain subject to testing.

### Core design

- Add breeding and offspring for compatible fooms. Parentage and inherited traits must be saved.
- **Weighted trait inheritance**: for each trait, configurable chance to inherit from parent A/B, chance of spontaneous emergence and any rarity modifier. Document actual probabilities and enforce exclusivity/trait-count constraints.
- Individual foom attributes: **max HP, movement speed, attack damage** (plus other attributes only if justified). Define base values, trait modifiers, possible inherited stat variance, clamps and stacking order.
- Offspring should be meaningfully distinct, but rare combinations must not make ordinary fooms useless.
- Prevent uncontrolled breeding farms from overwhelming servers: breeding cooldown, maturity time and entity limits where appropriate.
- Add a **Foom Details UI now**, not at 0.9.5: trait list, localized descriptions, rarity, concrete numeric effects on HP/speed/damage, inherited vs spontaneous traits where known, and total resulting stats.
- Provide accessible visual comparison between two fooms without hiding actual values behind flavor text.

### Decisions to finalize before implementation

- Breeding item/ritual, growth time, whether colors are inherited, trait cap, exact inheritance weights and mutation chance.
- Whether size variation and eye shape are inheritable or independently randomized.
- How existing fooms without genetics data are migrated: safe defaults, never reroll existing stats destructively.

### Acceptance criteria

- Two parents can produce offspring with reproducible, server-side weighted trait selection.
- Thousands of deterministic simulation tests approximate configured probabilities within reasonable statistical tolerance.
- Child traits/stats/appearance persist after restart and show correctly in UI.
- No duplication, cross-owner breeding abuse or runaway population growth.

## 10. FOOM 0.7.4 — Cloning and mutation — PARTIAL

**Current status:** naturally generated and inherited mutations exist as part of the foom genome. A cloning station, explicit cloning procedure, risk odds and clone-specific loss protection are not implemented.

### Scope

- Add a **crystal cloning station/laboratory** (name and crafting cost to finalize) using established crystal resources.
- Player selects a foom and initiates a **costly, risky cloning procedure**. Results may include a successful copy, an altered/mutated clone or **death/loss** according to clearly displayed odds.
- **Important fairness decision:** default recommended implementation risks the *clone/embryo*, **not the original companion**, unless the player explicitly opts into a clearly warned high-risk procedure. Do not destroy a beloved mount through hidden RNG.
- Mutations can change traits, appearance, individual stats or rarity within explicit bounds. Never create illegal combinations or invalid entity data.
- Prevent cloning duplication exploits: unique identities, atomic resource consumption, save-safe procedure state, cooldown/costs.
- Give players a reason to breed naturally rather than cloning everything: tradeoffs in cost, mutation risk and lineage diversity.

### Acceptance criteria

- All outcomes and their odds are displayed before confirmation.
- Failure states are clear and reversible only where designed; no silent loss of unrelated inventory.
- No dupes on logout, crash, chunk unload or multiplayer simultaneous interaction.
- Existing foom data remains compatible.

## 11. FOOM 0.8.0 — Weapons and elements — PARTIAL

**Current status:** the Crystal Turret is implemented in the 0.7.5 working source, including energy storage, automatic targeting, aiming, firing, damage, cooldowns and a dedicated charging screen. The expanded modular weapon and elemental systems below remain planned; manual client verification of the turret remains open.

### Scope

- Expand modular foom equipment with **shotgun**, **sniper cannon**, **laser gun** and other justified weapon modules.
- Connect modules to **elements** (element list not yet approved; prototype a small set and agree on effects). Elemental identity should change tactics, not just projectile color.
- Define slot cost, ammunition/energy consumption, range, damage, cooldown, recoil/heat, targeting, crafting and rarity for each weapon.
- Balance against `SIDE_SPIKES`, `CRYSTAL_HORNS`, Bone Guardian projectile and AoE forelimbs.
- Clear controls for mounted attacks and caravan escorts; server-side damage, PvP/team checks, particles and sounds.
- Protect terrain and friendly structures from unintended griefing by default.

### Acceptance criteria

- Distinct weapon roles: shotgun short-range spread, sniper long-range precision, laser sustained/energy-focused behavior (exact tuning after prototype).
- Each elemental effect is visible, documented and tested.
- No infinite ammo/energy, duplicate projectiles, friendly-fire regressions or client/server desync.

## 12. FOOM 0.8.1 — Airborne creatures — PARTIAL

**Current status:** the FLYING foom form, equipped flight upgrades and a natural flying Crystallix are already implemented. This does not imply that every proposed flight creature, combat matchup or manual playtest in the section below is complete.

### Scope

- Add a **unique flying foom** with exactly **head + three body segments**; distinct silhouette, animation, flight controls, stamina/energy or other meaningful constraint (to decide).
- Distinguish the creature from existing flight upgrades such as feather glider / Icarus wings; preserve the value of both.
- Add **flying Crystallixes** with aerial pathing, readable attack telegraphs, appropriate drops and fair counterplay for ground fooms.
- Integrate flying enemies into world encounters carefully; do not retroactively make EASY contracts dangerous without a design decision.
- Optimize airborne pathfinding, despawning and combat near unloaded chunks.

### Acceptance criteria

- Flying foom can be mounted, controlled and landed reliably; no permanent stuck-in-air states.
- Flying Crystallixes can be fought by grounded and airborne players; attacks have telegraphs and counterplay.
- Exact segment count and persistence are tested.

## 13. FOOM 0.8.5 — Giant road fooms (experimental)

### Fantasy

The player rides across wilderness, discovers a huge **neutral gray road stretching from nowhere to nowhere**, hears a distant growing rumble, and eventually meets a **colossal gray foom** whose migration leaves the road behind. It does not serve the player or exist as a boss: it is an indifferent, ancient part of the ecosystem.

### Gameplay

- Neutral, rare, colossal gray road fooms; not tameable (current design preference).
- Long roads not necessarily connected to villages or contracts; roads should feel like traces of migration.
- **Normal rideable fooms gain +25% movement speed while traveling on designated road surfaces.** Define detection by block tag and ensure the bonus does not apply while merely adjacent or while flying.
- Distant low rumble, environmental cues and strong visual reveal; keep audio adjustable.

### Recommended staged implementation

**A. Road prototype:** generate rare long road structures/pathways with safe terrain adaptation and a tagged surface; test +25% speed.  
**B. Giant encounter:** spawn a visually convincing large foom that follows a precomputed road. Simulate only nearby; persist abstract position for distant travel.  
**C. Optional later:** real-time road creation behind a moving creature **only if** block edits can be bounded and protected. Never destroy player builds, village structures, chests or important terrain by default.

**Do not promise live, infinite terrain carving in v0.8.5.** Use visual illusion where it preserves the experience at much lower technical cost. Large segmented rendering, hitboxes, chunk boundaries and pathfinding require profiling.

### Acceptance criteria

- Roads appear in multiple fresh seeds without blocking villages or breaking terrain catastrophically.
- Road bonus measures +25% on the tagged surface and ends when leaving it.
- Giant is visually impressive, neutral and performant; no chunk-loading runaway.
- Player constructions are not destroyed.

## 14. FOOM 0.9.0 — Mega-boss: Monster Hunter-style part breaking

### Scope

- Design a unique giant boss whose body consists of **independently damageable/breakable parts** (e.g. head, limbs, armor plates, tail; exact anatomy TBD).
- Each part has its own durability/threshold, damage response, animation and reward consequences. Broken parts visibly change the fight: disabled attacks, altered movement, exposed weak points, stagger windows.
- Distinct combat phases and readable telegraphs; no unavoidable one-shot attacks.
- Reward skilled preparation: breeding, specialized fooms, caravan tactics, elemental modules and exploration gear.
- Balance solo and cooperative play; make performance acceptable with multiple mounted players and projectiles.
- Unique materials/blueprints as rewards; do not gate the entire base exploration loop behind the boss.

### Acceptance criteria

- Breaking a part changes behavior, not only drops.
- Server/client consistently agree on part health and destruction.
- Boss persists/restarts safely, has meaningful counterplay, and is not trivially cheesed by terrain or flight.

## 15. FOOM 0.9.5 — Polish and balance

- Review every trait and individual stat; finalize rarity tables, inheritance weights, speed/HP/damage caps and breeding balance.
- Improve Foom Details UI with comparisons, tooltips, accessibility and localization; **initial functional UI already ships in 0.7.3**.
- Tune cargo economy, contract difficulty, travel times, route variety, ambush rates and reward inflation.
- Profile rendering/AI/networking with caravans, giant road fooms and flying mobs.
- Improve sounds, animation transitions, VFX, camera behavior, keybind conflicts, GUI scaling and tooltips.
- Complete RU/EN translations and check missing keys.
- Verify dedicated-server startup (no client-only class loads), multiplayer permissions and data persistence.
- Resolve major crashes, data loss, item duplication, griefing and softlocks before feature additions.

## 16. FOOM 1.0.0 — Release criteria

- A complete optional gameplay arc: discover foom → tame → equip → travel → find villages → deliver → caravan → breed/clone → explore threats → challenge boss.
- Fresh-world first-village onboarding works and remains understandable without a wiki.
- All major creature types, traits, modules and systems have documented controls and meaningful tradeoffs.
- Multiplayer, dedicated servers, save/reload and chunk unloading work reliably.
- Reasonable performance on representative hardware; configurable visual effects and audio.
- No known critical dupes, irreversible unintended losses, game-breaking crashes or destructive worldgen.
- Full RU/EN localization, release notes, changelog, installation instructions and tested distributable JAR.

---

## 17. Cross-system technical rules

### Save and network safety

- Server owns contracts, rewards, breeding RNG, trait rolls, mutation outcomes, combat, cargo and world structure registration.
- Persist stable IDs and versioned data for fooms, lineage, contracts, stations and route history. Never use client-only appearance RNG as source of truth.
- Handle disconnects, restart, crashes, chunk unload, death and multiplayer races; prefer idempotent completion/consumption.
- Preserve existing registry IDs and item data; provide explicit migrations when schemas change.

### Worldgen and performance

- Avoid unbounded structure searches, forced chunk generation, per-tick global scans and AI for distant entities.
- Test new worldgen on multiple seeds and all target village biomes.
- Do not edit player constructions or vanilla villages destructively without explicit permission.
- Use configurable limits and graceful fallback for scarce structures or unusual terrain.

### Balance and UX

- Display actual stats, rarity, cooldowns and risk probabilities rather than vague descriptions.
- Keep travel pleasant and deliveries optional; allow both casual exploration and advanced optimization.
- Avoid one dominant build: short fast foom, cargo carrier, swimmer, aerial scout and combat escort should all have niches.
- Preserve accessible controls and avoid forcing camera changes on players who opt out.

### Development workflow for Codex

For each milestone:
1. Inspect the current repository and `docs/ROADMAP.md` before editing. Distinguish **implemented**, **reported**, **planned**, **deferred** and **blocked**.
2. Provide a short design/technical feasibility note for risky systems before implementation.
3. Work in small independently testable increments; do not rewrite functioning systems unnecessarily.
4. Add unit/GameTests and, where needed, explicit manual test scenarios.
5. Run `gradlew build`; report **actual** number of tests, pass/fail, client checks, dedicated-server checks and limitations.
6. Update the Current Status section and changelog with what was actually completed. Never silently mark roadmap items done.
7. **Do not `git push` without explicit user authorization.**

## 18. Remaining open design decisions (do not silently invent final values)

| Topic | Decision needed |
|---|---|
| Caravan | Group commands, formation, long-distance recovery and unloaded-chunk behavior |
| Cloning | Exact outcome probabilities, resource cost and whether original is ever at risk |
| Weapons/elements | Element types, defenses, energy/ammunition, controls and friendly-fire policy |
| Road foom | Size, road material, generation density and simulated travel model |
| Mega-boss | Appearance, biome/arena, parts, phases, rewards and co-op scaling |
| Existing foom forms | Balance and accessibility after owner playtesting; do not silently change current code values |
| Old villages | Whether to add a safe opt-in retrofit for stations; current worlds are not automatically modified |

## 19. Immediate next action

The former immediate action—building and testing the **0.6.6 Crystal Network**—is obsolete: that system is present in the current source. No replacement milestone is selected in this audit. Consult the current status in [ROADMAP.md](./ROADMAP.md) and get owner confirmation before changing project priorities.
