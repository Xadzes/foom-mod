# FOOM — Project Vision & Development Roadmap

> Living design document for the Minecraft mod **FOOM** and a possible future standalone game.  
> Updated: 2026-11-23. This is a **plan**, not an instruction to implement every feature immediately.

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

**Current build** — FOOM **0.6.9**, Minecraft Java **1.21.1**, NeoForge **21.1.266**.

### Rideable fooms and equipment

- Giant rideable fooms spawn in five weighted colors (Forest, Twilight, Azure, Sand, and Eclipse). A foom can have up to three of five optional visual traits. Colors and traits persist. Ordinary fooms have five persistent eye shapes, recessed in the front corners of the head, and chitin mouth plates with mandibles. A Bombardier head model is available for testing, with a forward-facing crystal nozzle. Its active ability is planned.
- Fooms retain trailing segments, segment hitboxes, crystal taming, saddles, and mounted controls. Current length and inherited maximum are stored and synchronized. Natural spawns start with three body segments, with inherited maxima of 3 / 4 / 5 at **60% / 30% / 10%**. Distance-based growth and nutritional mix are still planned.
- Crystal taming uses current body length. Three segments accept any tier, four require tier II or III, and five require tier III. The respective success chances are **40% / 30% / 20%**.
- The unified mounted equipment screen builds its layout from the individual foom. The head has a dedicated saddle slot, and each body segment has one top mount and two side mounts. Wooden, iron, and diamond cargo modules provide **10 / 16 / 32 normal slots**. Installed modules and their contents persist. Weapon and armor categories exist in the layout, with gameplay implementations still planned.
- Six sounds are registered. Ambient, eating, steps, damage, and death are active. The hunger sound is reserved for a future hunger mechanic.

### Delivery contracts and economy

- The Foom Guide is issued once per player per world. It provides bilingual help, a one-time starter kit, nearby contract access, active delivery details, and confirmed cancellation. Its recipe pages use the world's recipe data for upgrades and all three taming crystals. The starter preview and administrator command use the same kit contents: **6 tier I Foom Crystals**, one saddle, and one wooden cargo module. Tier I crystals tame three-segment fooms. Foom Shards are a separate crafting resource.
- The guide can search for confirmed villages without loading their full chunks. A tracked village uses the crystal compass until the player changes or clears the target. Active deliveries take priority. The faceted 2.5D needle has a raised golden tip that tilts toward the destination, with violet, red, and turquoise accents shared by the guide. The compass shows distance and turns smoothly. **F8** toggles it with the delivery HUD.
- The starter quest uses a sender `!` marker and J-key interaction. Active deliveries show a `?` above the recipient, with distance within **72 blocks** of the recipient or destination village. The HUD shows direction, distance, server time, difficulty, and cargo state. **F8** toggles the HUD and compass by default.
- New offers prefer confirmed destinations outside the player's last three successful deliveries. History is saved per player. Existing offers keep their original routes and repeats are allowed when the search finds no alternative.
- All 13 working vanilla professions and the Foom Master use a shared catalog of **84 localized cargo templates**, split evenly between three difficulties. Personal boards offer up to one job per difficulty per server game day. Accepting a new job requires a nearby owned foom with a free contract slot.
- New contracts use **15 / 25 / 40 minutes** of running server game time, including time offline. Existing contracts retain their **24,000 online ticks** and original reward rules. Sealed cargo remains bound to its owner and module slot. Successful delivery pays emeralds once and can award one Aether Feather at **0% / 15% / 35%**, respectively.
- The first village can offer a route to an unvisited village. The server caches a bounded search for confirmed village structures and checks at most one candidate per tick. Unknown candidates are checked up to the structure-start stage through Minecraft’s scheduled chunk tasks, with one such probe in flight on the server. When no resident is known, the delivery is assigned to the village and a real villager is picked on arrival. Delivery validates the original target village.
- Medium and hard deliveries check for Crystallix ambushes after **90 seconds of active travel** and at least **100 blocks of net progress**. Waves use loaded neighboring chunks and cap ranged enemies at one. The Bone Guardian can defend a delivery and has a saddle and two improvement slots. Cargo slots are available only on ordinary fooms.
- The Crystal Network opens at the Crystal Beacon. The server keeps stable settlement names and records detected villages separately from activated stations. The beacon shows directions and opens the existing contract board. A contract bound to a village can use its active station for fallback delivery when no resident is available.
- New vanilla villages in plains, desert, savanna, taiga, and snowy terrain receive a 7×7 station through village generation. A station uses the existing Crystal Workbench job site and creates or claims one Foom Master. Previously generated villages keep villager contracts. Automatic station installation in older villages is deferred.
- The Crystal Workbench, the Foom Master’s existing trades, and the resource and equipment recipes remain in use.
- The **0.6.5** specification supersedes the earlier draft in `CONTRACTS_0.6.2.md` and the historical online timer proposal in this roadmap. The proposed version sequence below remains for design context. Multi-foom caravan automation is deferred.

### Traversal and care

- While ridden, fooms clear obstructing natural leaves near the head and trailing segments, subject to block protection, loaded chunks, and the `foomCaterpillarClearsVegetation` gamerule, which is enabled by default in new worlds. Clearing leaves produces no drops, experience, or healing. The eating sound has a 30-tick cooldown.
- Owners can heal their tamed fooms with small, medium, and large crystals for **4 / 10 / 20 HP**, capped at maximum health. Successful healing consumes one crystal in survival.
- Fooms can climb ledges up to **two blocks on land** and **three blocks from water**. Water climbing checks clearance for the mount and rider. Head rotation is limited to **65° per side**. In 0.5.5, lateral sway runs at half the previous rate and peaks at **0.035 blocks**.
- Third-person riding zoom increases by **35%** over **400 ms** and recedes when dismounting. The vanilla camera still clips against walls. The effect can be disabled with `mountCameraZoom` in the client config.
- Land climbing rises in smaller increments and cancels when the rider stops or turns away. Fences, fence gates with blocking collision, and walls cannot serve as automatic step surfaces.
- Automatic trunk avoidance while ridden is still planned. Dense-forest trips with three- and five-segment fooms still need manual verification.

### Crystal ecology

- Ground Crystallix is the first distinct hostile creature. Its melee and ranged variants share one entity type and segmented model. The melee variant has one large dorsal crystal, **14 HP**, and a movement speed of **2.25×** normal player walking speed. The ranged variant has two side crystals and one rear crystal angled forward, **10 HP**, and **1.5×** normal walking speed. Its projectile requires line of sight and has a **40-tick** minimum shot interval.
- A flying Crystallix uses the ranged model, has **4 HP**, flies with Phantom-like steering, and fires every **100 ticks**. Its natural spawn rule does not require darkness and it does not burn in sunlight.
- Fooms and both Crystallix types are added to the `#minecraft:is_overworld` spawn tag. Fooms have weight **8** and spawn singly; ground and flying Crystallix each have weight **12** and groups of **1–3**. The flying type can spawn in either daylight or darkness. Vanilla position checks and mob caps can still affect actual spawn counts.
- Crystallix drops small crystals. Naturally generated crystal deposits remain planned. In 0.5.5 both variants use an alternating leg gait driven by movement.

### Verification

- `gradlew build` passed for **0.6.9**, and all **81 required GameTests** passed. Tests cover persistence and sync of the new head anatomy, the corrected starter kit, contracts, Crystallix spawn registration and flight, and foom defense. A client test scene checked all five eye shapes and the Bombardier head from the front, side, and three-quarter angles. Riding and extreme scale checks remain open, along with the compass, guide appearance, flying model, and natural encounters.
- `gradlew build` and all **74 GameTests** passed for the local 0.6.7 P0 build. A client test scene confirmed a third-person distance of 4.0 blocks on foot and 5.4 blocks mounted, vanilla wall clipping, and a return to 4.0 blocks after dismount. The marker and HUD were visible during the test contract and cleared after completion.
- `gradlew build` and all **71 GameTests** passed for 0.6.6. The dedicated GameTest server covered village generation, station registration and persistence, the Master’s job site, route authorization, and one-time fallback delivery. The full hand-played station-to-station ride in a fresh world remains open.
- The 0.6.6 station integration check found one non-overlapping station, a live Foom Master, and an active node at each of 14 sampled vanilla villages. The three fresh normal-world seeds were `13731`, `420660`, and `-4381902`, covering all five village styles.
- `gradlew build` and all **68 GameTests** passed for the local 0.6.5 build with first-village routing. A fresh normal world also verified that a farmer offers a delivery before the destination chunk and villager load, that a native villager is assigned on arrival, and that delivery pays out. This client test used teleportation between villages. GitHub Actions is configured to run both automated checks on pushes and pull requests.
- In the Minecraft client, a prepared world with generated villages verified Shift+T, the three difficulty tabs, ordinary T chat, cargo loading, the HUD and compass, and an easy delivery paying 10 emeralds. Travel between villages was shortened by teleporting the player and cargo foom for this check. Full rides with naturally triggered ambushes, and separate restart and multiplayer playthroughs, remain open.
- The earlier 0.4.4 client scene verified its three colors, the saddle, and all three cargo modules. Manual verification of the 0.5.5 gait, slower foom sway, and Crystallix encounters in a normal world remains open.

## 4. Near-term roadmap (proposed sequence; version numbers flexible)

### 0.4.2 — Forest traversal & crystal healing — NEXT
**Goal:** make normal-world journeys enjoyable without removing terrain as a challenge.
- Automatically clear **only obstructing leaf blocks** in the foom's immediate travel corridor, respecting `foomCaterpillarClearsVegetation`, permissions/protection hooks and loaded chunks. Do not break logs or other solid structures; do not drop items from consumed leaves.
- Reuse throttled eating sound for leaf consumption; **no healing from leaves**.
- Implement gentle obstacle avoidance around tree trunks while the player rides and holds forward. Player steering has priority. Do not teleport or allow clipping through solid blocks.
- Account for full segment clearance and trailing body, not just the head.
- Heal **owned tamed fooms** with crystals via interaction: initial balance proposal small +4 HP, medium +10 HP, large +20 HP. Consume only when healing occurs; retain wild-foom taming behavior.
- Test 3- and 5-segment mounts in dense forest, along with contracts, modules and save/reload.

### 0.5 — Crystal ecology
**Goal:** give magic crystals a place in the world and introduce a first distinctive enemy.
- Add **hostile crystal fooms**: roughly one block long, compact body, central crystalline mohawk, red angry eyes behind a skeletal face grille.
- Lore: magical hunger drives them to attack creatures, especially normal fooms. Exact AI priorities, damage, group sizes and spawn conditions require playtesting.
- Drop crystals on defeat; avoid making rare large crystals trivially farmable.
- Add naturally generated crystal deposits, with different rarities/sizes.
- Review/replace legacy crystal crafting recipes after world acquisition is reliable.
- Keep resource acquisition and taming progression achievable in a new survival world.

### 0.6 — Foom classes, growth and specialization
**Goal:** meaningful choice of mount rather than color-only variants.
- Growth/rarity by segment count (3 / 4 / 5); preserve proposed taming gates: 3 segments any crystal, 4 medium or large, 5 large only, subject to verification and balancing.
- Foom archetypes: **cargo** (heavy modules, slower, fewer weapons), **speed** (roughly +50% speed as an initial concept, low HP, up to 3 segments), **combat** (weapon/armor emphasis), **magic** (elemental weapons/shields). Numbers are prototypes, not fixed balance.
- Define per-segment equipment layout: **one primary cargo/weapon slot plus two side attachment slots**, as in the original concept; evolve existing cargo modules carefully.
- Species scanning and specialized city workshops could unlock crafting of new segment classes. Explore only after the base progression is stable.

### 0.7 — Combat and caravan threats
**Goal:** defending cargo becomes a deliberate part of the game.
- Physical cannons, elemental cannons, armor modules, energy shields.
- Bandits riding armed fooms; stolen goods and encounter rewards.
- Distinct enemy tactics, readable attacks and counterplay.
- Threat scaling that does not make early deliveries impossible.
- Make cargo vs armor vs weapon loadouts an actual trade-off.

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
- Mutations, cloning and species-specific workshops in capitals.
- Ocarina/music-based taming for rare creatures.
- Multiple fooms traveling as a convoy; caravan NPC recruitment through quests.
- Moving home base with workers, crafting and trade; choose its destination on a world map.
- Map divided into regions with escalating hazards and distinct city cultures.
- Scanning wild fooms to unlock biological/technomagical modules.
- Deep reputation, city licenses, rare blueprints and late-game faction conflict.
- Standalone FOOM game: third-person, stylized voxel/low-poly PS3-era visual identity, original world and narrative.

## 6. Decisions already made

- The primary experience is **survival, travel and the satisfying accumulation of upgrades**; combat supports the journey rather than replacing it.
- Fooms should be **living companions**, but complex personality/care systems are deferred.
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
