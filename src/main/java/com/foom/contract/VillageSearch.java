package com.foom.contract;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

final class VillageSearch {
    private static final int SEARCH_RADIUS = 2048;

    private VillageSearch() {}

    record Candidate(ChunkPos chunk, BlockPos anchor, RandomSpreadStructurePlacement placement,
                     List<Holder<Structure>> villages) {
        boolean exists(ServerLevel level) {
            for (Holder<Structure> village : villages) {
                StructureCheckResult found = level.structureManager().checkStructurePresence(chunk, village.value(), placement, false);
                if (found == StructureCheckResult.START_PRESENT) {
                    return true;
                }
                if (found == StructureCheckResult.CHUNK_LOAD_NEEDED) {
                    var start = level.getChunk(chunk.x, chunk.z, ChunkStatus.STRUCTURE_STARTS)
                            .getStartForStructure(village.value());
                    if (start != null && start.isValid()) {
                        return true;
                    }
                }
            }
            return false;
        }
    }

    // Enumerate placement cells in a bounded area before checking starts, so a closer village
    // across a placement-cell boundary wins over a farther village in the player's own cell.
    static List<Candidate> candidates(ServerLevel level, BlockPos origin) {
        if (!level.getServer().getWorldData().worldGenOptions().generateStructures()) {
            return List.of();
        }
        var state = level.getChunkSource().getGeneratorState();
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        Map<RandomSpreadStructurePlacement, List<Holder<Structure>>> placements = new HashMap<>();
        for (Holder<Structure> village : registry.getTagOrEmpty(StructureTags.VILLAGE)) {
            for (var placement : state.getPlacementsForStructure(village)) {
                if (placement instanceof RandomSpreadStructurePlacement spread) {
                    placements.computeIfAbsent(spread, key -> new ArrayList<>()).add(village);
                }
            }
        }
        List<Candidate> candidates = new ArrayList<>();
        for (var entry : placements.entrySet()) {
            var placement = entry.getKey();
            int spacing = placement.spacing();
            int minX = Math.floorDiv((origin.getX() - SEARCH_RADIUS) >> 4, spacing);
            int maxX = Math.floorDiv((origin.getX() + SEARCH_RADIUS) >> 4, spacing);
            int minZ = Math.floorDiv((origin.getZ() - SEARCH_RADIUS) >> 4, spacing);
            int maxZ = Math.floorDiv((origin.getZ() + SEARCH_RADIUS) >> 4, spacing);
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    ChunkPos chunk = placement.getPotentialStructureChunk(state.getLevelSeed(), x * spacing, z * spacing);
                    BlockPos anchor = placement.getLocatePos(chunk);
                    if (distanceSquared(origin, anchor) <= SEARCH_RADIUS * SEARCH_RADIUS
                            && level.getWorldBorder().isWithinBounds(chunk)) {
                        candidates.add(new Candidate(chunk, anchor, placement, entry.getValue()));
                    }
                }
            }
        }
        candidates.sort(Comparator.comparingLong(candidate -> distanceSquared(origin, candidate.anchor)));
        return candidates;
    }

    static long distanceSquared(BlockPos first, BlockPos second) {
        long dx = (long) first.getX() - second.getX();
        long dz = (long) first.getZ() - second.getZ();
        return dx * dx + dz * dz;
    }
}
