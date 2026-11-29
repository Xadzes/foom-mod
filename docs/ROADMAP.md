# FOOM — Project Vision & Development Roadmap

> Living design document for the Minecraft mod **FOOM** and a possible future standalone game.  
> Updated: 2026-11-25. This is a **plan**, not an instruction to implement every feature immediately.

## 1. Core vision

FOOM is a game about **dangerous deliveries through a magical post-apocalyptic world**. Settlements survive through couriers and caravan operators who tame giant magical caterpillars called **fooms**. A foom is simultaneously a living companion, modular vehicle, cargo carrier, and eventually a combat platform.

**Player fantasy:** begin as a poor village courier with a small foom; take increasingly valuable jobs; survive dangerous journeys; discover new species, resources and technology; upgrade weapons, cargo capacity and defenses; eventually command a moving caravan of companions and merchants.

**Design pillars:**
1. **Journey and survival:** terrain, distance, hostile creatures, route choices and preparation matter.
2. **Tangible progression:** better contracts, rarer fooms, more segments, modules, weapons and settlements.
3. **Living modular mount:** fooms are creatures, not cars; their movement, care, strengths and limitations should feel distinctive.
4. **Trade and logistics:** delivery and the economies of different settlements motivate travel.
5. **Cohesive world:** magic, crystals, mutated creatures, bandits and eventual story reinforce the same fantasy.

**Core loop:** accept contract → prepare and load foom → choose route → travel and face obstacles/threats → deliver → receive reward/resources → improve foom and equipment → accept harder contract.

## 2. Technical context and working rules

- Current implementation: **Minecraft Java 1.21.1 / NeoForge / Java**.
- Mod ID: `foom`; package root: `com.foom`.
- Repository: `https://github.com/Xadzes/foom-mod` (reference provided by project owner; do not assume remote access).
- Local project directory: `G:\FOOM MOD`.
- A future **standalone voxel-style game with a PS3-era aesthetic** is also desired. The Minecraft mod is a playable project in its own right and a design testbed; do **not** attempt to port Minecraft-specific code into a standalone engine automatically.
- Preserve modular architecture. Keep `Caterpillar.java` focused; place distinct systems in their own reasonably scoped classes.
- Treat the server as authoritative for contracts, ownership, inventories, combat outcomes, rewards and persistence.
- Preserve backwards compatibility of existing fooms, saddles, cargo modules and save data where feasible.
- Run `gradlew build` and relevant automated tests after changes; distinguish automated tests from manual in-game verification.
- **Do not implement future roadmap items unless the user explicitly asks.** Ask before changing scope or game balance substantially.

## 3. Current status

**Working-copy version:** FOOM **0.7.5**, Minecraft Java **1.21.1**, NeoForge **21.1.266**. The version comes from the current `gradle.properties`; the worktree contains uncommitted changes, so this is a source snapshot, not a claim about a published release.

The codebase now includes rideable fooms with genetics and forms, traversal abilities, equipment and cargo, contracts, a Crystal Network, village stations, Crystallix encounters, breeding, and client GUIs. The feature-by-feature inventory and its verification limits are in [IMPLEMENTED_FEATURES_0.7.5.md](./IMPLEMENTED_FEATURES_0.7.5.md).

**Current implementation:** the Crystal Turret now has server-side energy, owner/rider-gated target acquisition and firing, damage, cooldown, persistence, a dedicated interface, and client beam/sound feedback. The broader modular weapon/armor systems are still future work. Full caravan commands, cloning, distance-based growth and automatic trunk avoidance also remain future work.

**Verification snapshot:** `gradlew.bat build` succeeded and `gradlew.bat runGameTestServer` passed all 121 required GameTests after the turret implementation. The ordinary-foom geometry pipeline has a successful client probe, but owner-run visual verification of the turret and its interface in a normal world remains open.

## 4. Remaining roadmap (proposed sequence; version numbers flexible)

The entries below are historical design milestones, not a new priority order. Compare them with the current source inventory above before treating any bullet as outstanding work.

### 0.4.2 — Forest traversal & crystal healing — IMPLEMENTED IN CODE
Leaf clearing and crystal healing are present, with gamerule/protection and consumption checks. Gradual climbing and swimming clearance are also implemented. Automatic trunk avoidance while ridden remains planned; dense-forest play still needs owner verification.

### 0.5 — Crystal ecology — CORE IMPLEMENTED; EXPANSION PLANNED
**Goal:** give magic crystals a place in the world and introduce a first distinctive enemy.
Ground and flying Crystallix variants, drops and naturally generated Foom Crystal Ore are implemented. Additional deposit types, rarity tiers and economy balancing remain possible follow-up work.

### 0.6 — Foom classes, growth and specialization — PARTIAL
**Goal:** meaningful choice of mount rather than color-only variants.
Genome forms, body variants, configured phenotype/mutation weights, inherited segment maxima and a per-foom details screen exist. Travel-distance growth, a full cargo/combat archetype system, and species-scanning progression do not.

### 0.7 — Combat and caravan threats — PARTIAL
**Goal:** defending cargo becomes a deliberate part of the game.
Crystallix ambushes, foom combat organs, the Bone Guardian's defensive role and the functional Crystal Turret are implemented in code. The broader modular weapon system, armor modules, shields and mounted bandits remain unimplemented. Owner-follow behavior is not a multi-foom caravan system.

### 0.8 — Settlements, goods and economy
**Goal:** reasons to travel to different destinations.
- Different types of trading towns with production, needs and differentiated goods.
- Contract categories: ordinary delivery, escort, courier, combat, location-based spell use, emergency rescue.
- Prices, supply/demand and regional specialization; start with a simple deterministic system before simulating a complex economy.
- Longer routes, special cargo, route risk and payout balancing.
- Knowledge journal for foom species, weapons, goods, cities and routes.

### 0.9 — World, rare fooms and long-term progression
- Lava and water foom variants with terrain-specific advantages.
- Rare **legendary flying foom** as a late-game unlock, not an early transport shortcut.
- Magical anomalies, mutations, dangerous zones, lore quests and special settlements.
- NPC companions, merchants and a **mobile caravan outpost** as a long-term feature.
- For caravan movement outside loaded chunks, prefer an abstract route simulation rather than forcing permanent chunk loading.

### 1.0 — Cohesive release
- A complete, replayable progression from first courier job to advanced caravan operations.
- A unified narrative about the magical apocalypse, surviving settlements, crystal ecology and fooms.
- Onboarding, balancing, save migration, multiplayer safety, performance, localization and polish.
- Release scope should be **cut to what is fun and stable**, not defined by completing every idea above. Companion caravan, flying mounts and full story may ship after 1.0 if necessary.

## 5. Long-term concept backlog (NOT approved implementation tasks)

- Foom food, water, fatigue, personality, fears, illness and bonding.
- Deeper mutation systems, cloning and species-specific workshops in capitals.
- Ocarina/music-based taming for rare creatures.
- Multiple fooms traveling as a convoy; caravan NPC recruitment through quests.
- Moving home base with workers, crafting and trade; choose its destination on a world map.
- Map divided into regions with escalating hazards and distinct city cultures.
- Scanning wild fooms to unlock biological/technomagical modules.
- Deep reputation, city licenses, rare blueprints and late-game faction conflict.
- Standalone FOOM game: third-person, stylized voxel/low-poly PS3-era visual identity, original world and narrative.

## 6. Decisions already made

- The primary experience is **survival, travel and the satisfying accumulation of upgrades**; combat supports the journey rather than replacing it.
- Fooms should be **living companions**. Basic temperament exists; complex care systems remain deferred.
- Ordinary leaf consumption **does not heal**; crystals are the proposed healing resource.
- Keep existing normal cargo inventory slots and add a **separate contract-only slot**. Sealed contract cargo represents a logical 5–30 stacks; do not give those stacks to the player or permit vanilla-inventory transport.
- Contract timer initially **20 minutes / 24,000 online server ticks**, paused while player offline; no complex dynamic timer yet.
- One active contract per player in the initial implementation.
- Delivery requires the correct recipient and owned foom with matching sealed cargo nearby.
- Use **J** for contract interactions while preserving vanilla `T` chat.
- Purple `!` and `?` quest markers are client-rendered above the relevant villagers.
- Avoid full-world scans every tick and do not force-load distant chunks.

## 7. Definition of done for a feature

1. Scope and acceptance criteria are explicit.
2. Existing systems remain functional: taming, riding, segment trails, modules, contracts, audio and persistence.
3. Server-authoritative actions validate player, target, ownership and state.
4. Edge cases considered: reload, logout, unloaded chunks, death, duplicate actions and multiplayer.
5. Build and relevant GameTests pass; report exactly what was tested.
6. Manual client tests are listed separately when not performed.
7. Any balance numbers remain configurable or easy to revise where practical.
8. Update this roadmap's status only after the owner confirms the result.

## 8. Design guardrail

**Do not turn FOOM into a random collection of mobs and items.** Every new mechanic should strengthen at least one of: dangerous travel, modular foom care/equipment, trade, progression, or the magical world's story. Prioritize the smallest playable vertical slice, then iterate from actual player experience.
