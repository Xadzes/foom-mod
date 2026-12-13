package com.foom.world;

import com.foom.crystal.CrystalRegistry;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

final class MineralDeposits extends Feature<NoneFeatureConfiguration> {
    MineralDeposits() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        if (!(context.level() instanceof WorldGenRegion region)
                || !region.getLevel().dimension().equals(Level.OVERWORLD)) return false;
        var center = region.getCenter();
        if (!center.equals(new ChunkPos(context.origin()))
                || !(region.getChunk(center.x, center.z) instanceof ProtoChunk chunk)
                || chunk.isUpgrading() || chunk.getPersistedStatus().isOrAfter(ChunkStatus.FEATURES)) return false;
        chunk.setData(CrystalClusterWorldgen.PENDING_MINERALS, true);
        return true;
    }

    static void decorate(long seed, ProtoChunk chunk) {
        if (chunk.hasAnyStructureReferences() || !chunk.getAllStarts().isEmpty()) return;
        tryGroup(seed, chunk, CrystalRegistry.ICE_CLUSTER.get(), ClusterWorldgenConfig.ICE_CHANCE.get(), 31079);
        tryGroup(seed, chunk, CrystalRegistry.LIGHTNING_CLUSTER.get(), ClusterWorldgenConfig.LIGHTNING_CHANCE.get(), 90781);
        tryGroup(seed, chunk, CrystalRegistry.DARKNESS_CLUSTER.get(), ClusterWorldgenConfig.DARKNESS_CHANCE.get(), 58741);
    }

    private static void tryGroup(long seed, ProtoChunk chunk, Block block, double chance, int salt) {
        var owner = chunk.getPos();
        var random = RandomSource.create(seed ^ (owner.toLong() * 0x9E3779B97F4A7C15L) ^ salt);
        if (random.nextDouble() >= chance) return;
        boolean cave = block == CrystalRegistry.DARKNESS_CLUSTER.get();
        int roll = random.nextInt(100);
        int target = roll < 5 ? 12 : roll < 32 ? 6 : 3;
        int radius = target == 12 ? 5 : target == 6 ? 4 : 2;
        var sites = new ArrayList<BlockPos>(target);
        for (int probe = 0; probe < 10; probe++) {
            int x = owner.getBlockX(6 + random.nextInt(4));
            int z = owner.getBlockZ(6 + random.nextInt(4));
            var center = find(chunk, block, x, z, cave ? -12 : 319, cave ? -55 : 50);
            if (center == null) continue;
            sites.add(center);
            for (int n = 0; n < target * 5 && sites.size() < target; n++) {
                int dx = random.nextIntBetweenInclusive(-radius, radius);
                int dz = random.nextIntBetweenInclusive(-radius, radius);
                if (dx * dx + dz * dz > radius * radius) continue;
                var pos = find(chunk, block, x + dx, z + dz, Math.min(cave ? -12 : 319, center.getY() + 2),
                        Math.max(cave ? -55 : 50, center.getY() - 2));
                if (pos != null && !sites.contains(pos)) sites.add(pos);
            }
            if (sites.size() >= 2) {
                // Preserve the deposit frequency and halve the actual successful sites.
                int count = sites.size();
                if (block == CrystalRegistry.LIGHTNING_CLUSTER.get()) count = lightningCount(count, random.nextBoolean());
                for (int i = 0; i < count; i++) chunk.setBlockState(sites.get(i), block.defaultBlockState(), false);
                return;
            }
            sites.clear();
        }
    }

    static int lightningCount(int sites, boolean roundUp) {
        return (sites + (roundUp ? 1 : 0)) / 2;
    }

    private static BlockPos find(ProtoChunk chunk, Block block, int x, int z, int top, int bottom) {
        int surface = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
        boolean cave = block == CrystalRegistry.DARKNESS_CLUSTER.get();
        if (!cave) {
            var surfacePos = new BlockPos(x, surface, z);
            int y = chunk.getBlockState(surfacePos).is(Blocks.SNOW) ? surface : surface + 1;
            if (y < bottom || y > top || y >= chunk.getMaxBuildHeight() - 1) return null;
            if (block == CrystalRegistry.ICE_CLUSTER.get()) {
                if (!chunk.getNoiseBiome(x >> 2, y >> 2, z >> 2).value().coldEnoughToSnow(surfacePos)) return null;
            } else if (y < 100) return null;
            top = bottom = y;
        } else {
            top = Math.min(top, surface - 12);
        }
        var pos = new BlockPos.MutableBlockPos();
        for (int y = top; y >= bottom; y--) {
            pos.set(x, y, z);
            var state = chunk.getBlockState(pos);
            if (!(state.isAir() || (!cave && state.is(Blocks.SNOW))) || !chunk.getBlockState(pos.above()).isAir()) continue;
            var below = pos.below();
            var floor = chunk.getBlockState(below);
            if (!(floor.is(BlockTags.BASE_STONE_OVERWORLD) || !cave && (floor.is(Blocks.GRASS_BLOCK)
                    || floor.is(Blocks.SNOW_BLOCK) || floor.is(Blocks.PACKED_ICE) || floor.is(Blocks.BLUE_ICE)
                    || floor.is(Blocks.GRAVEL) || floor.is(Blocks.ICE))) || !floor.isFaceSturdy(chunk, below, Direction.UP)) continue;
            if (cave && (!chunk.getBlockState(pos.above(3)).isSolidRender(chunk, pos.above(3))
                    && !chunk.getBlockState(pos.above(7)).isSolidRender(chunk, pos.above(7)))) continue;
            boolean clear = true;
            for (var near : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 1, 1))) {
                var other = chunk.getBlockState(near);
                if (other.getLightEmission() > 0 || !other.getFluidState().isEmpty()) {
                    clear = false;
                    break;
                }
            }
            if (clear) return pos.immutable();
        }
        return null;
    }
}
