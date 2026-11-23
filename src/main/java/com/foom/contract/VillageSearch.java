package com.foom.contract;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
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
    private static final int SEARCH_RADIUS = 3000;

    private VillageSearch() {}

    record Candidate(ChunkPos chunk, BlockPos anchor, RandomSpreadStructurePlacement placement,
                     List<Holder<Structure>> villages) {
        boolean exists(ServerLevel level) {
            return check(level).style != null;
        }

        CompletableFuture<String> confirm(ServerLevel level) {
            var result = check(level);
            if (result.style != null || !result.unknown || !level.getServer().getWorldData().worldGenOptions().generateStructures()) {
                return CompletableFuture.completedFuture(result.style);
            }
            var source = level.getChunkSource();
            // The off-thread entry point itself schedules on the chunk source's main executor.
            // Calling it directly on the server thread blocks in managedBlock until worldgen finishes.
            return CompletableFuture.supplyAsync(() -> source.getChunkFuture(chunk.x, chunk.z, ChunkStatus.STRUCTURE_STARTS, true),
                            Util.backgroundExecutor()).thenCompose(future -> future)
                    .thenApplyAsync(chunkResult -> styleOf(chunkResult.orElse(null)), level.getServer())
                    .exceptionally(exception -> {
                        com.mojang.logging.LogUtils.getLogger().warn("Could not verify FOOM village candidate {}", chunk, exception);
                        return null;
                    });
        }

        private record Check(String style, boolean unknown) {}

        private Check check(ServerLevel level) {
            boolean unknown = false;
            for (Holder<Structure> village : villages) {
                StructureCheckResult found = level.structureManager().checkStructurePresence(chunk, village.value(), placement, false);
                if (found == StructureCheckResult.START_PRESENT) {
                    return new Check(style(village), false);
                }
                unknown |= found == StructureCheckResult.CHUNK_LOAD_NEEDED;
            }
            return new Check(null, unknown);
        }

        private String styleOf(net.minecraft.world.level.chunk.ChunkAccess starts) {
            if (starts == null) return null;
            for (Holder<Structure> village : villages) {
                var start = starts.getStartForStructure(village.value());
                if (start != null && start.isValid()) return style(village);
            }
            return null;
        }

        private static String style(Holder<Structure> village) {
            return village.unwrapKey().map(key -> key.location().getPath().replace("village_", "")).orElse("");
        }
    }

    // Enumerate placement cells in a bounded area before checking starts, so a closer village
    // across a placement-cell boundary wins over a farther village in the player's own cell.
    static List<Candidate> candidates(ServerLevel level, BlockPos origin) {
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
                    BlockPos anchor = chunk.getMiddleBlockPosition(0);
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
