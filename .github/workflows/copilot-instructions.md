
# FOOM MOD — Project Instructions

## Project
A Minecraft 1.21.1 mod built with NeoForge and ModDevGradle.

Java version: 21.
Mod ID: foom.
Mod name: FOOM.

## Game concept
An open-world fantasy post-apocalyptic game about riding, breeding and upgrading giant magical caterpillars.

The player rides caterpillars as modular living vehicles.

Core gameplay:
- Cargo delivery and transportation.
- Real-time combat while riding.
- Modular caterpillar segments.
- Elemental weapons.
- Creature taming and progression.
- Exploration of a living world.
- Settlements, NPCs and caravans.

## Development rules

1. Use NeoForge APIs compatible with Minecraft 1.21.1.
2. Use Java 21.
3. Never use Forge-only APIs or APIs from other Minecraft versions.
4. Keep gameplay logic server-authoritative.
5. Client-side input must be communicated to the server using proper network packets.
6. Separate entity logic, registration, networking, rendering and gameplay systems.
7. Avoid giant classes. Prefer modular architecture.
8. Do not introduce dependencies without explaining why.
9. Do not rewrite working systems unnecessarily.
10. Preserve existing functionality when modifying code.

## Development workflow

- Work on one clearly defined feature at a time.
- Inspect existing project structure before modifying files.
- Explain the implementation plan before making substantial changes.
- Compile after implementing each feature.
- Fix compilation errors before moving to the next feature.
- Never claim something works without verification.
- Report changed files and explain their purpose.

## Current milestone

Create the first playable caterpillar prototype:

1. Register a custom caterpillar entity.
2. Spawn it in the world.
3. Allow the player to mount it.
4. Implement server-authoritative movement.
5. Allow directional control while mounted.
6. Add health and damage.
7. Implement one mounted weapon.

Do not implement future systems until the current milestone works.
