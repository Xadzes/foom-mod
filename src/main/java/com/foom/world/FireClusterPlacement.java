package com.foom.world;

import com.foom.crystal.CrystalRegistry;
import com.foom.crystal.FireClusterBlock;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

final class FireClusterPlacement {
    private static final int SALT = "foom:fire".hashCode();
    private static final Direction[] FACES = {Direction.UP, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    @FunctionalInterface
    interface ChunkLookup {
        ChunkAccess find(int chunkX, int chunkZ);
    }

    record Candidate(BlockPos pos, Direction facing) {}

    static ClusterLayout layout(long seed, ClusterWorldgenConfig.Settings settings) {
        return new ClusterLayout(seed, SALT, settings);
    }

    static void place(long seed, ChunkAccess chunk, ClusterWorldgenConfig.FireSettings settings, ChunkLookup neighbors) {
        var layout = layout(seed, settings.layout());
        var state = CrystalRegistry.FIRE_CLUSTER.get().defaultBlockState();
        for (var site : layout.sites(chunk.getPos())) {
            var candidate = findCandidate(chunk, layout, site, settings.layout(), BlockState::isAir);
            if (candidate == null) continue;
            boolean nearLava = hasLava(candidate.pos(), settings.lavaRadius(), neighbors);
            if (RandomSource.create(site.probeSeed() ^ 0xb492b66fbe98f273L).nextDouble() < settings.chance(nearLava)) {
                chunk.setBlockState(candidate.pos(), state.setValue(FireClusterBlock.FACING, candidate.facing()), false);
            }
        }
    }

    // Choose a single suitable position before rolling, so repeated probes cannot compound the configured chance.
    static Candidate findCandidate(ChunkAccess chunk, ClusterLayout layout, ClusterLayout.Site site,
                                   ClusterWorldgenConfig.Settings settings, Predicate<BlockState> targetAllowed) {
        var pos = new BlockPos.MutableBlockPos();
        var support = new BlockPos.MutableBlockPos();
        ChunkPos owner = chunk.getPos();
        for (var probe : layout.probes(site)) {
            int surface = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, probe.x() & 15, probe.z() & 15);
            int top = Math.min(Math.min(probe.top(), surface - 4), chunk.getMaxBuildHeight() - 1);
            int bottom = Math.max(probe.bottom(), chunk.getMinBuildHeight() + 1);
            for (int y = top; y >= bottom; y--) {
                pos.set(probe.x(), y, probe.z());
                var target = chunk.getBlockState(pos);
                if (!targetAllowed.test(target) || !target.getFluidState().isEmpty()) continue;
                for (Direction facing : FACES) {
                    support.setWithOffset(pos, facing.getOpposite());
                    if (support.getX() >> 4 != owner.x || support.getZ() >> 4 != owner.z) continue;
                    var state = chunk.getBlockState(support);
                    if (settings.supports(state) && state.isFaceSturdy(chunk, support, facing)) {
                        return new Candidate(pos.immutable(), facing);
                    }
                }
            }
        }
        return null;
    }

    // Search once per eligible site. The LIGHT step cache supplies already decorated neighbors.
    // Section palettes reject lava-free sections before looking at individual voxels.
    static boolean hasLava(BlockPos pos, int radius, ChunkLookup chunks) {
        if (radius == 0) return false;
        int radiusSq = radius * radius;
        int minX = pos.getX() - radius, maxX = pos.getX() + radius;
        int minZ = pos.getZ() - radius, maxZ = pos.getZ() + radius;
        for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
            for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
                var chunk = chunks.find(cx, cz);
                if (chunk == null) continue;
                int minY = Math.max(chunk.getMinBuildHeight(), pos.getY() - radius);
                int maxY = Math.min(chunk.getMaxBuildHeight() - 1, pos.getY() + radius);
                for (int sy = minY >> 4; sy <= maxY >> 4; sy++) {
                    var section = chunk.getSection(chunk.getSectionIndex(sy << 4));
                    if (!section.maybeHas(state -> state.getFluidState().is(FluidTags.LAVA))) continue;
                    int fromY = Math.max(minY, sy << 4), toY = Math.min(maxY, (sy << 4) + 15);
                    int fromX = Math.max(minX, cx << 4), toX = Math.min(maxX, (cx << 4) + 15);
                    int fromZ = Math.max(minZ, cz << 4), toZ = Math.min(maxZ, (cz << 4) + 15);
                    for (int y = fromY; y <= toY; y++) {
                        for (int z = fromZ; z <= toZ; z++) {
                            for (int x = fromX; x <= toX; x++) {
                                if (pos.distToLowCornerSqr(x, y, z) <= radiusSq
                                        && section.getFluidState(x & 15, y & 15, z & 15).is(FluidTags.LAVA)) return true;
                            }
                        }
                    }
                }
            }
        }
        return false;
    }

    private FireClusterPlacement() {}
}
