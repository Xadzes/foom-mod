package com.foom.world;

import com.foom.Foom;
import com.foom.crystal.CrystalRegistry;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WaterClusterChecks {
    private static final String TEMPLATE = "caterpillar_check";
    private static final ClusterWorldgenConfig.WaterSettings OCEAN_ONLY =
            new ClusterWorldgenConfig.WaterSettings(1, 0, 8, 8, -54, 48);
    private static final ClusterWorldgenConfig.WaterSettings CAVE_ONLY =
            new ClusterWorldgenConfig.WaterSettings(0, 1, 8, 8, -54, 48);

    @GameTest(template = TEMPLATE)
    public static void waterClusterGeneratesBelowOceanSurface(GameTestHelper helper) {
        var ocean = oceanFloor(helper, true);
        WaterClusterFeature.decorate(0, 63, ocean, OCEAN_ONLY);
        helper.assertTrue(countClusters(ocean, 40, true) == 1, "Ocean decoration must place one submerged cluster on the seabed");
        var shallow = oceanFloor(helper, false);
        WaterClusterFeature.decorate(0, 63, shallow, OCEAN_ONLY);
        helper.assertTrue(countClusters(shallow, 40, true) == 0, "A single layer of water would expose the crown");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void waterClusterGeneratesAtCaveWaterButNotInDryCaves(GameTestHelper helper) {
        var shore = caveFloor(helper, true, false);
        WaterClusterFeature.decorate(0, 63, shore, CAVE_ONLY);
        helper.assertTrue(countClusters(shore, 0, false) == 1, "A cave pool must allow a dry stone bank placement");
        var flooded = caveFloor(helper, true, true);
        WaterClusterFeature.decorate(0, 63, flooded, CAVE_ONLY);
        helper.assertTrue(countClusters(flooded, 0, true) == 1, "A flooded cave must allow a waterlogged placement");
        var dry = caveFloor(helper, false, false);
        WaterClusterFeature.decorate(0, 63, dry, CAVE_ONLY);
        helper.assertTrue(countClusters(dry, 0, false) == 0, "A fully dry cave must stay empty");
        var canopy = caveFloor(helper, true, true);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                canopy.setBlockState(new BlockPos(x, 10, z), Blocks.OAK_LOG.defaultBlockState(), false);
            }
        }
        WaterClusterFeature.decorate(0, 63, canopy, CAVE_ONLY);
        helper.assertTrue(countClusters(canopy, 0, true) == 0, "A surface pool under trees is not a cave");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void waterClusterFeatureExcludesNetherAndEnd(GameTestHelper helper) {
        var overworld = helper.getLevel();
        var id = ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "water_cluster");
        var placed = overworld.registryAccess().registryOrThrow(Registries.PLACED_FEATURE).get(id);
        var configured = overworld.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).get(id);
        var biomes = overworld.registryAccess().registryOrThrow(Registries.BIOME);
        helper.assertTrue(biomes.getOrThrow(Biomes.DEEP_OCEAN).getGenerationSettings().hasFeature(placed)
                && biomes.getOrThrow(Biomes.LUSH_CAVES).getGenerationSettings().hasFeature(placed),
                "The biome modifier must register water clusters for Overworld oceans and caves");
        for (var dimension : java.util.List.of(Level.NETHER, Level.END)) {
            var level = overworld.getServer().getLevel(dimension);
            helper.assertTrue(!level.getBiome(BlockPos.ZERO).value().getGenerationSettings().hasFeature(placed)
                    && !configured.place(level, level.getChunkSource().getGenerator(), level.getRandom(), BlockPos.ZERO),
                    "Water clusters must be excluded from " + dimension.location());
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void waterClusterSkipsStructuresAndOtherClusters(GameTestHelper helper) {
        var ocean = oceanFloor(helper, true);
        var structures = helper.getLevel().registryAccess().registryOrThrow(Registries.STRUCTURE);
        ocean.addReferenceForStructure(structures.getOrThrow(BuiltinStructures.OCEAN_RUIN_COLD), new ChunkPos(-1, 0).toLong());
        WaterClusterFeature.decorate(0, 63, ocean, OCEAN_ONLY);
        helper.assertTrue(countClusters(ocean, 40, true) == 0, "A referenced structure must prevent decoration in its chunk");

        var cave = caveFloor(helper, true, false);
        var pos = new BlockPos(2, 0, 2);
        for (var cluster : java.util.List.of(CrystalRegistry.ETHER_CLUSTER, CrystalRegistry.FIRE_CLUSTER,
                CrystalRegistry.ASCENDED_ETHER_CLUSTER)) {
            cave.setBlockState(pos, cluster.get().defaultBlockState(), false);
            helper.assertTrue(!WaterClusterFeature.tryPlace(cave, pos, false) && cave.getBlockState(pos).is(cluster.get()),
                    "Water decoration tried to replace " + cluster.getId());
        }
        cave.setBlockState(pos, Blocks.AIR.defaultBlockState(), false);
        cave.setBlockState(pos.below(), Blocks.STONE_BRICKS.defaultBlockState(), false);
        helper.assertTrue(!WaterClusterFeature.tryPlace(cave, pos, false), "Stone bricks are not a natural cave floor");
        helper.assertTrue(!WaterClusterFeature.tryPlace(cave, pos.west(3), false), "Water decoration wrote outside its owning chunk");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void waterClusterPlacesInWaterAndDropsCrystals(GameTestHelper helper) {
        var level = helper.getLevel();
        var target = new BlockPos(2, 2, 2);
        var support = target.below();
        helper.setBlock(support, Blocks.STONE);
        helper.setBlock(target, Blocks.WATER);
        var pos = helper.absolutePos(target);
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "water-cluster-test")) {};
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(pos.east(2)));
        var blockItem = CrystalRegistry.WATER_CLUSTER_ITEM.get();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(blockItem));
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, helper.absolutePos(support), false);
        var placement = player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        var state = level.getBlockState(pos);
        helper.assertTrue(placement.consumesAction() && state.is(CrystalRegistry.WATER_CLUSTER.get())
                && state.getValue(AmethystClusterBlock.WATERLOGGED) && state.getFluidState().is(Fluids.WATER),
                "Water cluster must place on a submerged surface and keep its water source");

        var pickaxe = new ItemStack(Items.WOODEN_PICKAXE);
        helper.assertTrue(pickaxe.isCorrectToolForDrops(state), "Water cluster must be mineable with a pickaxe");
        var loot = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos));
        var enchantments = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        var silk = pickaxe.copy();
        silk.enchant(enchantments.getHolderOrThrow(Enchantments.SILK_TOUCH), 1);
        var drops = state.getDrops(loot.withParameter(LootContextParams.TOOL, silk));
        helper.assertTrue(drops.size() == 1 && drops.getFirst().is(blockItem), "Silk Touch must drop the cluster");
        player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
        helper.assertTrue(player.gameMode.destroyBlock(pos) && level.getBlockState(pos).is(Blocks.WATER),
                "Mining a submerged cluster must leave a water source");
        var entities = helper.getEntities(EntityType.ITEM, target, 1);
        helper.assertTrue(entities.size() == 1 && entities.getFirst().getItem().is(CrystalRegistry.WATER_CRYSTAL.get())
                && entities.getFirst().getItem().getCount() >= 1 && entities.getFirst().getItem().getCount() <= 3,
                "Underwater mining must drop one to three water crystals");
        helper.succeed();
    }

    private static ProtoChunk testChunk(GameTestHelper helper) {
        var level = helper.getLevel();
        return new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, level,
                level.registryAccess().registryOrThrow(Registries.BIOME), null);
    }

    private static ProtoChunk oceanFloor(GameTestHelper helper, boolean deepEnough) {
        var chunk = testChunk(helper);
        var ocean = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.WARM_OCEAN);
        chunk.fillBiomesFromNoise((x, y, z, sampler) -> ocean, null);
        chunk.setPersistedStatus(ChunkStatus.BIOMES);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                chunk.setBlockState(new BlockPos(x, 39, z), Blocks.SAND.defaultBlockState(), false);
                chunk.setBlockState(new BlockPos(x, 40, z), Blocks.WATER.defaultBlockState(), false);
                if (deepEnough) chunk.setBlockState(new BlockPos(x, 41, z), Blocks.WATER.defaultBlockState(), false);
            }
        }
        return chunk;
    }

    private static ProtoChunk caveFloor(GameTestHelper helper, boolean wet, boolean flooded) {
        var chunk = testChunk(helper);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                chunk.setBlockState(new BlockPos(x, 10, z), Blocks.STONE.defaultBlockState(), false);
                chunk.setBlockState(new BlockPos(x, -1, z), Blocks.STONE.defaultBlockState(), false);
                if (wet && flooded) {
                    chunk.setBlockState(new BlockPos(x, 0, z), Blocks.WATER.defaultBlockState(), false);
                } else if (wet && x % 2 == 1) {
                    chunk.setBlockState(new BlockPos(x, -1, z), Blocks.WATER.defaultBlockState(), false);
                }
            }
        }
        return chunk;
    }

    private static int countClusters(ProtoChunk chunk, int y, boolean waterlogged) {
        int count = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                var state = chunk.getBlockState(new BlockPos(x, y, z));
                if (state.is(CrystalRegistry.WATER_CLUSTER.get())
                        && state.getValue(AmethystClusterBlock.WATERLOGGED) == waterlogged) count++;
            }
        }
        return count;
    }
}
