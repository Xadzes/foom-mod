package com.foom.world;

import com.foom.crystal.CrystalRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

final class EarthClusterFeature extends Feature<NoneFeatureConfiguration> {
    private static final long SALT = 0x746625fc7a5733b3L;
    private static final int COLUMNS = 8;

    EarthClusterFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        if (!(context.level() instanceof WorldGenRegion region)
                || !region.getLevel().dimension().equals(Level.OVERWORLD)
                || ClusterWorldgenConfig.EARTH_CAVE_CHANCE.get() == 0) return false;
        var center = region.getCenter();
        if (!center.equals(new ChunkPos(context.origin())) || !region.hasChunk(center.x, center.z)
                || !(region.getChunk(center.x, center.z) instanceof ProtoChunk chunk)
                || chunk.isUpgrading() || chunk.getPersistedStatus().isOrAfter(ChunkStatus.FEATURES)) return false;
        var random = RandomSource.create(region.getLevel().getSeed() ^ SALT ^ center.toLong());
        if (random.nextDouble() >= ClusterWorldgenConfig.EARTH_CAVE_CHANCE.get()) return false;
        chunk.setData(CrystalClusterWorldgen.PENDING_EARTH, true);
        return true;
    }

    static void decorate(long seed, ProtoChunk chunk) {
        if (chunk.hasAnyStructureReferences() || !chunk.getAllStarts().isEmpty()) return;
        var owner = chunk.getPos();
        var random = RandomSource.create(seed ^ ~SALT ^ owner.toLong());
        var pos = new BlockPos.MutableBlockPos();
        int bottom = Math.max(-48, chunk.getMinBuildHeight() + 1);
        for (int column = 0; column < COLUMNS; column++) {
            int x = random.nextInt(16);
            int z = random.nextInt(16);
            int top = Math.min(64, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 6);
            for (int y = top; y >= bottom; y--) {
                pos.set(owner.getBlockX(x), y, owner.getBlockZ(z));
                if (!chunk.getBlockState(pos).isAir() || !chunk.getBlockState(pos.above()).isAir()) continue;
                var floorPos = pos.below();
                var floor = chunk.getBlockState(floorPos);
                boolean caveFloor = floor.is(BlockTags.BASE_STONE_OVERWORLD) || floor.is(Blocks.MOSS_BLOCK)
                        || floor.is(Blocks.CLAY);
                if (caveFloor && floor.isFaceSturdy(chunk, floorPos, Direction.UP)) {
                    chunk.setBlockState(pos, CrystalRegistry.EARTH_CLUSTER.get().defaultBlockState(), false);
                    return;
                }
            }
        }
    }
}
