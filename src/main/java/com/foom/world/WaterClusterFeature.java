package com.foom.world;

import com.foom.crystal.CrystalRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.Fluids;

final class WaterClusterFeature extends Feature<NoneFeatureConfiguration> {
    private static final long SALT = 0x02faf5afec5612b9L;

    WaterClusterFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        if (!(context.level() instanceof WorldGenRegion region)
                || !region.getLevel().dimension().equals(Level.OVERWORLD)) return false;
        var center = region.getCenter();
        if (!center.equals(new ChunkPos(context.origin())) || !region.hasChunk(center.x, center.z)
                || !(region.getChunk(center.x, center.z) instanceof ProtoChunk chunk)
                || chunk.isUpgrading() || chunk.getPersistedStatus().isOrAfter(ChunkStatus.FEATURES)) return false;
        chunk.setData(CrystalClusterWorldgen.PENDING_WATER, true);
        return true;
    }

    static void decorate(long seed, int seaLevel, ChunkAccess chunk, ClusterWorldgenConfig.WaterSettings settings) {
        // References include structures whose starts are in neighboring chunks. Skip the entire
        // affected chunk without resolving any references or reading those neighbors.
        if (chunk.hasAnyStructureReferences() || !chunk.getAllStarts().isEmpty()) return;
        var owner = chunk.getPos();
        var random = RandomSource.create(seed ^ SALT ^ owner.toLong());
        boolean tryOcean = random.nextDouble() < settings.oceanChance();
        boolean tryCaves = random.nextDouble() < settings.caveChance();
        if (tryOcean) {
            for (int i = 0; i < settings.oceanColumns(); i++) {
                int x = random.nextInt(16);
                int z = random.nextInt(16);
                int y = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z) + 1;
                var pos = owner.getBlockAt(x, y, z);
                if (y <= seaLevel - 2 && chunk.getNoiseBiome(QuartPos.fromBlock(pos.getX()), QuartPos.fromBlock(y),
                        QuartPos.fromBlock(pos.getZ())).is(BiomeTags.IS_OCEAN) && tryPlace(chunk, pos, true)) return;
            }
        }
        if (!tryCaves) return;
        var pos = new BlockPos.MutableBlockPos();
        int bottom = Math.max(settings.caveMinY(), chunk.getMinBuildHeight() + 1);
        for (int i = 0; i < settings.caveColumns(); i++) {
            int x = random.nextInt(16);
            int z = random.nextInt(16);
            int surface = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
            int top = Math.min(settings.caveMaxY(), surface - 6);
            for (int y = top; y >= bottom; y--) {
                pos.set(owner.getBlockX(x), y, owner.getBlockZ(z));
                if (tryPlace(chunk, pos, false)) return;
            }
        }
    }

    static boolean tryPlace(ChunkAccess chunk, BlockPos pos, boolean ocean) {
        if (!chunk.getPos().equals(new ChunkPos(pos)) || pos.getY() <= chunk.getMinBuildHeight()
                || pos.getY() >= chunk.getMaxBuildHeight() - 1) return false;
        var target = chunk.getBlockState(pos);
        boolean submerged = sourceWater(target);
        if (ocean) {
            if (!submerged || !sourceWater(chunk.getBlockState(pos.above()))) return false;
        } else if (!submerged && !target.isAir()) {
            return false;
        }

        var floorPos = pos.below();
        var floor = chunk.getBlockState(floorPos);
        if (!(stone(floor) || ocean && sediment(floor)) || !floor.isFaceSturdy(chunk, floorPos, Direction.UP)) return false;
        if (!ocean && ((!submerged && !waterAtBank(chunk, pos)) || !hasCaveRoof(chunk, pos))) return false;

        var cluster = CrystalRegistry.WATER_CLUSTER.get().defaultBlockState()
                .setValue(AmethystClusterBlock.WATERLOGGED, submerged);
        return chunk.setBlockState(pos, cluster, false) != null;
    }

    private static boolean waterAtBank(ChunkAccess chunk, BlockPos pos) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            var adjacent = pos.relative(side);
            if (!chunk.getPos().equals(new ChunkPos(adjacent))) continue;
            var sideState = chunk.getBlockState(adjacent);
            if (sourceWater(sideState) || sideState.isAir() && sourceWater(chunk.getBlockState(adjacent.below()))) return true;
        }
        return false;
    }

    private static boolean hasCaveRoof(ChunkAccess chunk, BlockPos pos) {
        int top = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, pos.getX() & 15, pos.getZ() & 15);
        var roof = pos.mutable();
        for (int y = pos.getY() + 2; y <= top; y++) {
            var state = chunk.getBlockState(roof.setY(y));
            if ((stone(state) || sediment(state)) && state.isFaceSturdy(chunk, roof, Direction.DOWN)) return true;
        }
        return false;
    }

    private static boolean stone(BlockState state) {
        return state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(Blocks.DRIPSTONE_BLOCK) || state.is(Blocks.CALCITE);
    }

    private static boolean sediment(BlockState state) {
        return state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL) || state.is(Blocks.CLAY)
                || state.is(BlockTags.DIRT) || state.is(Blocks.MUD);
    }

    private static boolean sourceWater(BlockState state) {
        return state.is(Blocks.WATER) && state.getFluidState().is(Fluids.WATER) && state.getFluidState().isSource();
    }
}
