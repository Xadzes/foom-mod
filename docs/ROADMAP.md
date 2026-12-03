# FOOM — Project Vision & Development Roadmap

> Living design document for the Minecraft mod **FOOM** and a possible future standalone game.  
> Updated: 2026-12-03. Section 3 describes the current source snapshot. Future work requires the owner's approval.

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

- Target platform is **Minecraft Java 1.21.1, NeoForge 21.1.266 and Java 21**, with compatibility maintained for **Sable 2.0.5**.
- Mod ID: `foom`; package root: `com.foom`.
- Repository: `https://github.com/Xadzes/foom-mod` (reference provided by project owner; do not assume remote access).
- Local project directory: `G:\FOOM MOD`.
- A future **standalone voxel-style game with a PS3-era aesthetic** is also desired. The Minecraft mod is a playable project in its own right and a design testbed; do **not** attempt to port Minecraft-specific code into a standalone engine automatically.
- Preserve modular architecture. Keep `Caterpillar.java` focused; place distinct systems in their own reasonably scoped classes.
- Treat the server as authoritative for contracts, ownership, inventories, combat outcomes, rewards and persistence.
- Preserve reliable save and reload within the current version. Before 1.0, older worlds and data formats do not require migration, and an update may require a fresh world. Revisit this policy at 1.0.
- Run `gradlew build` and relevant automated tests after changes; distinguish automated tests from manual in-game verification.
- **Do not implement future roadmap items unless the user explicitly asks.** Ask before changing scope or game balance substantially.

## 3. Current status

**Working-copy version: FOOM 0.8.82.** Version from [gradle.properties](../gradle.properties). The local build artifact is `build/libs/foom-0.8.82.jar`.

The current survival loop runs from the starter kit through taming and the first delivery to trade, specialist mounts and equipment. Village stations, physical roads, travelling merchants and mounted bandits give players things to discover between deliveries.

### Start a journey

- Open the **Foom Guide** for recipes, breeding, trade, equipment and contracts. It is granted once per player and can also be crafted from a book and an amethyst shard. Claim the starter kit once per world for six basic taming crystals, a saddle and a wooden cargo module.
- Find wild fooms in the Overworld, use a crystal of the appropriate strength to tame one and equip a vanilla saddle. Three-segment fooms accept a basic crystal or stronger, four-segment fooms require a saturated crystal or stronger, and five-segment fooms require a concentrated crystal. Right-click a saddled adult foom with an empty hand to ride.
- Use normal movement and sprint controls. Watch stamina and cargo weight, leave room for trailing segments and choose a route around obstacles. Fooms can climb low obstacles, swim and clear obstructing natural foliage under the applicable gamerule and world protections.

### Raise and specialize a foom

- Compare individuals in the anatomy screen. Land, sprinter, aquatic and flying forms, body length, size, appearance, temperament, organs and compatible mutations make mounts suit different jobs. Natural herds can include a **Bone Guardian**. A tamed Guardian has its own equipment layout and can defend its owner, while ordinary fooms carry cargo.
- Breed two compatible adult fooms you own with a **Life Bud** for each parent. They must be unmounted and free of contract cargo. The offspring inherits traits, can express a compatible mutation and grows up while its area is ticking.
- Heal an owned foom with magic crystals or **Living Foliage**. Gathered ordinary leaves do not provide that healing. Pet your foom with sneak and an empty hand, watch temperament-driven habits, sleep on the free rear segment of a foom with **Fur Bed**, or play a jukebox record to see nearby fooms dance and form a conga line.
- Fit **Tree Eater** to clear obstructing trunks, **Water Walkers** or **Lava Walkers** to cross those surfaces, **Feather Glider** to glide and **Icarus Wings** for powered movement through the air. Winged fooms also occur naturally on the outer End islands. Built-in abilities include attack and defense organs, threat detection, camouflage, ally healing and digging, depending on phenotype and mutation.

### Load cargo and defend the trip

- Outfit a foom through its equipment screen. Segment slots support cargo and weapons, while side slots take traversal upgrades. Wooden, iron and diamond cargo modules hold **10, 16 and 32** ordinary item slots respectively. Modules preserve their contents when removed. A separate slot holds the sealed delivery cargo.
- Install and charge one of three mounted weapons through its own screen. The **Crystal Turret** fires a beam, the **Incinerator** attacks with a cone of fire, and the **Bubble Cannon** lifts small enemies on impact, including underwater. The weapons serve different ranges and use their corresponding crystal charges. The mount and cannon parts sold by the Foom Master can also be assembled into these turrets.
- Fight or avoid ground **Crystallixes**, including melee and ranged variants, and **flying Crystallixes** with beam attacks. Mounted bandits can threaten travellers and NPC caravans.

### Deliver, navigate and trade

- Open the contract board through the guide, a suitable working villager or a connected Crystal Beacon. With an owned foom and a free contract slot nearby, accept one contract, open the cargo module to load the sealed shipment, then use the compass, HUD and villager markers to find the destination. Use **J** by default to interact with the recipient and **F8** to toggle the delivery HUD. The destination beacon can accept delivery when the recipient is unavailable and validation succeeds.
- Difficulty changes the distance, deadline and reward. Medium and hard deliveries can trigger Crystallix ambushes and award an Aether Feather. Deadlines start on acceptance and follow server game time, including while the player is offline and the server keeps ticking.

| Contract | Distance | Deadline | Reward |
|---|---:|---:|---:|
| Easy | 200–600 blocks | 15 min | 10–15 FM |
| Medium | 600–1,500 blocks | 25 min | 20–35 FM |
| Hard | 1,500–3,000 blocks | 40 min | 40–55 FM |

- Find **Foom Stations** and **Crystal Beacons** in villages. The **Crystal Network** distinguishes located villages from active stations and can offer jobs to destinations the player has not visited. From the network you can see nearby routes and station names, rename a station you can access, and teleport to an eligible active beacon in a loaded area, including with your ridden foom. On approach, station titles and crystal arcs help identify the network in the world.
- Earn **fumars (FM)** from deliveries. Spend them at the **Foom Master** on FOOM materials, cargo modules, upgrades and turret parts, at the **Crystal Trade Terminal** on vanilla goods and enchanted books, or with a **caravan trader** on provisions, supplies and equipment.
- The **Foom Master** keeps the vanilla villager model and job behaviour. The current working copy applies the authored profession clothing and a separate accessory layer using the vanilla head and body poses.

### Explore roads and gather resources

- Physical roads connect eligible Overworld settlements as the surrounding terrain loads. They use waypoints and shared stops, respect terrain and construction protections, and have a server setting for automatic construction.
- NPC caravans ride those routes with cargo fooms and, depending on the group, Bone Guardians. Their stock is finite, they wait while the player trades, and they refresh goods after reaching a settlement. A caravan outside the loaded world continues along its saved route through abstract simulation. Mounted bandits can attack caravans, and caravans can retreat when threatened.
- Mine **Foom Crystal Ore** and explore for **ether, fire and water clusters**. Water clusters can appear on the ocean floor or in suitable caves. Outer End islands contain **ascended ether clusters** and wild winged fooms.
- Use the **Crystal Workbench** and standard crafting recipes to make crystals, cores, modules, traversal upgrades and assembled turrets. Wear **Ether Boots** for speed and slow falling, **Fire Armor** for fire resistance, and a **Water Helmet** for night vision and underwater breathing.
- The guide, loadout and cargo menus, anatomy screen, turret controls, trade screens and contract/navigation interfaces are available with Russian and English text. The creative inventory includes a FOOM tab and spawn eggs for fooms, Bone Guardians and both ground and flying Crystallixes.

### Verification

- The recorded **0.8.8 baseline** run with Sable 2.0.5 passed **201 required GameTests**. A separate recorded client probe confirmed a caravan purchase, stock synchronization and mounted bandit rendering. See the local logs `build/diagnostics/foom-088-verification.log` and `build/diagnostics/foom-088-natural-client-verified.log`.
- The **working copy with the Foom Master redesign** passed `gradlew.bat build --offline`, with static checks of the exported geometry and both PNG files. GameTests and the client were not run for that art change. Its in-game appearance awaits visual review.
- [Architecture map](./ARCHITECTURE_MAP.md) lists the current code entry points. [The 0.7.5 feature audit](./IMPLEMENTED_FEATURES_0.7.5.md) and [the detailed earlier roadmap](./ROADMAP_2.md) are historical references.

## 4. Remaining roadmap (proposed sequence; version numbers flexible)

The entries below are historical design milestones, not a new priority order. Compare them with the current source inventory above before treating any bullet as outstanding work.

### 0.4.2 — Forest traversal & crystal healing — IMPLEMENTED IN CODE
Leaf clearing and crystal healing are present, with gamerule/protection and consumption checks. Gradual climbing and swimming clearance are also implemented. Tree Eater can remove obstructing trunks. Automatic navigation around trunks while the player rides is an open idea.

### 0.5 — Crystal ecology — CORE IMPLEMENTED; EXPANSION PLANNED
**Goal:** give magic crystals a place in the world and introduce a first distinctive enemy.
Ground and flying Crystallix variants, drops, naturally generated Foom Crystal Ore, fire, water and ether clusters and the outer End's ascended ether tier are present. Further rarity tiers, encounters and economy balancing remain possible follow-up work.

### 0.6 — Foom classes, growth and specialization — PARTIAL
**Goal:** meaningful choice of mount rather than color-only variants.
Genome forms, body variants, configured phenotype/mutation weights, inherited segment maxima and a per-foom details screen exist. Travel-distance growth, a full cargo/combat archetype system, and species-scanning progression do not.

### 0.7 — Combat and caravan threats — PARTIAL
**Goal:** defending cargo becomes a deliberate part of the game.
Crystallix ambushes, combat organs, Bone Guardians, three mounted turrets and mounted bandits are present. Additional weapon types, foom armor modules and shields remain open. Elemental armor currently equips on the player. NPC trade caravans already travel between settlements, while player commands for organizing several owned fooms into a caravan remain planned.

### 0.8 — Settlements, goods and economy
**Goal:** reasons to travel to different destinations.
Village stations, fumars, merchant catalogs, physical roads, mobile caravan trade and mounted bandit raids are present. The following design ideas extend that foundation.
- Different types of trading towns with production, needs and differentiated goods.
- Contract categories: ordinary delivery, escort, courier, combat, location-based spell use, emergency rescue.
- Prices, supply/demand and regional specialization; start with a simple deterministic system before simulating a complex economy.
- Longer routes, special cargo, route risk and payout balancing.
- Knowledge journal for foom species, weapons, goods, cities and routes.

### 0.9 — World, rare fooms and long-term progression
- Aquatic forms and water/lava traversal upgrades already exist. Further terrain-specific foom variants remain a design option.
- Natural winged fooms and equipped flight already exist. A distinct **legendary flying foom** remains a proposed late-game unlock.
- Magical anomalies, mutations, dangerous zones, lore quests and special settlements.
- NPC companions, merchants and a **mobile caravan outpost** as a long-term feature.
- Extend the existing abstract route simulation if future caravan features need travel beyond loaded chunks.

### 1.0 — Cohesive release
- A complete, replayable progression from first courier job to advanced caravan operations.
- A unified narrative about the magical apocalypse, surviving settlements, crystal ecology and fooms.
- Onboarding, balancing, review of the save compatibility policy, multiplayer safety, performance, localization and polish.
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
- Ordinary vegetation clearance does not heal. Magic crystals and Living Foliage can heal an owned foom.
- Keep existing normal cargo inventory slots and add a **separate contract-only slot**. Sealed contract cargo represents a logical 5–30 stacks; do not give those stacks to the player or permit vanilla-inventory transport.
- Contract deadlines are **15, 25 and 40 minutes** by difficulty and use server game time.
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
