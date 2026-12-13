package com.foom.world;

import com.foom.Foom;
import com.foom.crystal.CrystalRegistry;
import com.mojang.serialization.Codec;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class CrystalClusterWorldgen extends Feature<NoneFeatureConfiguration> {
    static final ResourceLocation ETHER = ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "ether");
    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, Foom.MOD_ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Foom.MOD_ID);
    private static final Supplier<AttachmentType<Boolean>> PENDING = ATTACHMENTS.register("pending_ether_clusters",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).build());
    private static final Supplier<AttachmentType<Boolean>> PENDING_FIRE = ATTACHMENTS.register("pending_fire_clusters",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).build());
    static final Supplier<AttachmentType<Boolean>> PENDING_WATER = ATTACHMENTS.register("pending_water_clusters",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).build());
    static final Supplier<AttachmentType<Boolean>> PENDING_EARTH = ATTACHMENTS.register("pending_earth_clusters",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).build());
    static final Supplier<AttachmentType<Boolean>> PENDING_MINERALS = ATTACHMENTS.register("pending_mineral_clusters",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).build());
    private final boolean fire;

    static {
        FEATURES.register("ether_cluster", () -> new CrystalClusterWorldgen(false));
        FEATURES.register("fire_cluster", () -> new CrystalClusterWorldgen(true));
        FEATURES.register("ascended_ether_cluster", AscendedEtherClusterFeature::new);
        FEATURES.register("water_cluster", WaterClusterFeature::new);
        FEATURES.register("mineral_clusters", MineralDeposits::new);
        FEATURES.register("earth_cluster", EarthClusterFeature::new);
    }

    public static void register(IEventBus modBus) {
        FEATURES.register(modBus);
        ATTACHMENTS.register(modBus);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        if (!(context.level() instanceof WorldGenRegion region)
                || !region.getLevel().dimension().equals(Level.OVERWORLD)) return false;
        ChunkPos center = region.getCenter();
        if (!center.equals(new ChunkPos(context.origin()))
                || !(region.getChunk(center.x, center.z) instanceof ProtoChunk chunk)
                || chunk.isUpgrading()
                || chunk.getPersistedStatus().isOrAfter(ChunkStatus.FEATURES)) return false;

        var fireSettings = fire ? ClusterWorldgenConfig.fireSettings() : null;
        var settings = fire ? fireSettings.layout() : ClusterWorldgenConfig.settings(ETHER);
        if (!enabled(settings)) return false;
        if (fire && fireSettings.chance() == 0) return false;
        chunk.setData(fire ? PENDING_FIRE : PENDING, true);
        return true;
    }

    // LIGHT requires INITIALIZE_LIGHT (and thus FEATURES) in the surrounding 3x3.
    // The chunk is still a ProtoChunk, so placement can update heightmaps and queue lighting in place.
    public static void finishDecoration(ServerLevel level, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess access) {
        if (!(access instanceof ProtoChunk chunk) || chunk.getPersistedStatus() != ChunkStatus.INITIALIZE_LIGHT
                || !(chunk.hasData(PENDING) || chunk.hasData(PENDING_FIRE) || chunk.hasData(PENDING_WATER)
                || chunk.hasData(PENDING_MINERALS) || chunk.hasData(PENDING_EARTH))) return;
        if (!level.dimension().equals(Level.OVERWORLD) || chunk.isUpgrading()) return;
        if (Boolean.TRUE.equals(chunk.removeData(PENDING))) placeEther(level, chunk);
        if (Boolean.TRUE.equals(chunk.removeData(PENDING_FIRE))) {
            var settings = ClusterWorldgenConfig.fireSettings();
            if (enabled(settings.layout()) && settings.chance() > 0) {
                FireClusterPlacement.place(level.getSeed(), chunk, settings, (x, z) ->
                        cache.contains(x, z) ? cache.get(x, z).getChunkIfPresentUnchecked(ChunkStatus.INITIALIZE_LIGHT) : null);
            }
        }
        if (Boolean.TRUE.equals(chunk.removeData(PENDING_WATER))) {
            WaterClusterFeature.decorate(level.getSeed(), level.getSeaLevel(), chunk, ClusterWorldgenConfig.waterSettings());
        }
        if (Boolean.TRUE.equals(chunk.removeData(PENDING_EARTH))) EarthClusterFeature.decorate(level.getSeed(), chunk);
        if (Boolean.TRUE.equals(chunk.removeData(PENDING_MINERALS))) MineralDeposits.decorate(level.getSeed(), chunk);
    }

    private static void placeEther(ServerLevel level, ProtoChunk chunk) {
        var settings = ClusterWorldgenConfig.settings(ETHER);
        if (!enabled(settings)) return;
        var layout = new ClusterLayout(level.getSeed(), ETHER.toString().hashCode(), settings);
        BlockState state = CrystalRegistry.ETHER_CLUSTER.get().defaultBlockState();
        var pos = new BlockPos.MutableBlockPos();
        // Site spacing makes any eligible placement safe even when neighboring sites find no valid floor.
        sites:
        for (var site : layout.sites(chunk.getPos())) {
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

    private static boolean enabled(ClusterWorldgenConfig.Settings settings) {
        return settings.attempts() > 0 && !settings.supports().isEmpty() && settings.minY() <= settings.maxY();
    }

    static boolean canPlace(BlockGetter blocks, BlockPos pos, ClusterWorldgenConfig.Settings settings) {
        if (pos.getY() - 1 < blocks.getMinBuildHeight() || pos.getY() >= blocks.getMaxBuildHeight()) return false;
        BlockState target = blocks.getBlockState(pos);
        if (!target.isAir() || !target.getFluidState().isEmpty()) return false;
        BlockPos below = pos.below();
        BlockState floor = blocks.getBlockState(below);
        return settings.supports(floor) && floor.isFaceSturdy(blocks, below, Direction.UP);
    }

    private CrystalClusterWorldgen(boolean fire) {
        super(NoneFeatureConfiguration.CODEC);
        this.fire = fire;
    }
}
