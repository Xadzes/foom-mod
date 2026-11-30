package com.foom.world;

import com.foom.Foom;
import com.foom.crystal.CrystalRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;

@EventBusSubscriber(modid = Foom.MOD_ID)
public final class CrystalClusterWorldgen {
    static final ResourceLocation ETHER = ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "ether");

    @SubscribeEvent
    public static void onNewChunk(ChunkEvent.Load event) {
        if (!event.isNewChunk() || !(event.getLevel() instanceof ServerLevel level)
                || !level.dimension().equals(Level.OVERWORLD)
                || !(event.getChunk() instanceof LevelChunk chunk)) return;
        // FULL requires LIGHT, which requires INITIALIZE_LIGHT (and thus completed FEATURES)
        // in the surrounding 3x3. Neighboring vanilla decoration cannot subsequently replace our floor.
        generate(chunk, level.getSeed(), ETHER, CrystalRegistry.ETHER_CLUSTER.get().defaultBlockState(),
                ClusterWorldgenConfig.settings(ETHER));
    }

    private static void generate(LevelChunk chunk, long seed, ResourceLocation variant, BlockState state,
                                 ClusterWorldgenConfig.Settings settings) {
        if (settings.attempts() == 0 || settings.supports().isEmpty() || settings.minY() > settings.maxY()) return;
        var layout = new ClusterLayout(seed, variant.toString().hashCode(), settings);
        var pos = new BlockPos.MutableBlockPos();
        sites:
        for (var site : layout.acceptedSites(chunk.getPos())) {
            for (var probe : layout.probes(site)) {
                int surface = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, probe.x() & 15, probe.z() & 15);
                int top = Math.min(probe.top(), surface - 4);
                for (int y = top; y >= probe.bottom(); y--) {
                    pos.set(probe.x(), y, probe.z());
                    if (canPlace(chunk, pos, settings) && chunk.setBlockState(pos, state, false) != null) {
                        continue sites;
                    }
                }
            }
        }
    }

    static boolean canPlace(BlockGetter blocks, BlockPos pos, ClusterWorldgenConfig.Settings settings) {
        if (pos.getY() - 1 < blocks.getMinBuildHeight() || pos.getY() >= blocks.getMaxBuildHeight()) return false;
        BlockState target = blocks.getBlockState(pos);
        if (!target.isAir() || !target.getFluidState().isEmpty()) return false;
        BlockPos below = pos.below();
        BlockState floor = blocks.getBlockState(below);
        return settings.supports(floor) && floor.isFaceSturdy(blocks, below, Direction.UP);
    }

    private CrystalClusterWorldgen() {}
}
