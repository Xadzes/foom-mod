package com.foom.world;

import com.foom.crystal.CrystalRegistry;
import com.foom.crystal.FireClusterBlock;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom")
@PrefixGameTestTemplate(false)
public final class FireClusterChecks {
    @GameTest(template = "caterpillar_check")
    public static void fireClusterPlacesOnWallsAndUsesVanillaLoot(GameTestHelper helper) {
        var level = helper.getLevel();
        var block = CrystalRegistry.FIRE_CLUSTER.get();
        var blockItem = CrystalRegistry.FIRE_CLUSTER_ITEM.get();
        var crystal = CrystalRegistry.FIRE_CRYSTAL.get();
        CreativeModeTabs.tryRebuildTabContents(level.enabledFeatures(), false, level.registryAccess());
        var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(ResourceLocation.parse("foom:foom"));
        var items = tab.getDisplayItems().stream().map(ItemStack::getItem).toList();
        int fire = items.indexOf(crystal);
        helper.assertTrue(fire >= 0 && items.indexOf(CrystalRegistry.FIRE_CORE.get()) == fire + 1 && items.contains(blockItem),
                "Missing or misordered crystal entries in the FOOM tab");
        helper.assertTrue(new ItemStack(crystal).getMaxStackSize() == 64, "Fire Crystal must stack to 64");

        var target = new BlockPos(2, 2, 2);
        var wall = target.west();
        var pos = helper.absolutePos(target);
        helper.setBlock(wall, Blocks.STONE);
        helper.setBlock(target, Blocks.AIR);
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "fire-cluster-test")) {};
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(pos.getX() + 2.5, pos.getY(), pos.getZ() + 0.5);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(blockItem));
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(-0.5, 0, 0), Direction.EAST, helper.absolutePos(wall), false);
        var result = player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        var state = level.getBlockState(pos);
        helper.assertTrue(result.consumesAction() && state.is(block) && state.getValue(FireClusterBlock.FACING) == Direction.EAST
                && state.getLightEmission() == 12, "Fire cluster failed to place against a wall or emit level 12 light");

        var enchantments = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        var fortune = new ItemStack(Items.WOODEN_PICKAXE);
        fortune.enchant(enchantments.getHolderOrThrow(Enchantments.FORTUNE), 3);
        boolean increased = false;
        for (int i = 0; i < 32 && !increased; i++) {
            var drops = state.getDrops(new LootParams.Builder(level)
                    .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                    .withParameter(LootContextParams.TOOL, fortune));
            helper.assertTrue(drops.size() == 1 && drops.getFirst().is(crystal)
                    && drops.getFirst().getCount() >= 1 && drops.getFirst().getCount() <= 12, "Invalid Fortune III loot");
            increased = drops.getFirst().getCount() > 3;
        }
        helper.assertTrue(increased, "Fortune III never increased the drop above the normal range");
        var drops = mine(helper, player, target, new ItemStack(Items.WOODEN_PICKAXE));
        helper.assertTrue(drops.size() == 1 && drops.getFirst().is(crystal)
                && drops.getFirst().getCount() >= 1 && drops.getFirst().getCount() <= 3, "Invalid normal loot");
        var silk = new ItemStack(Items.WOODEN_PICKAXE);
        silk.enchant(enchantments.getHolderOrThrow(Enchantments.SILK_TOUCH), 1);
        helper.setBlock(target, state);
        drops = mine(helper, player, target, silk);
        helper.assertTrue(drops.size() == 1 && drops.getFirst().is(blockItem) && drops.getFirst().getCount() == 1,
                "Silk Touch must drop the cluster");
        helper.setBlock(target, state);
        helper.assertTrue(mine(helper, player, target, new ItemStack(Items.WOODEN_AXE)).isEmpty(), "Axe harvested the cluster");
        helper.setBlock(target, state);
        player.setGameMode(GameType.CREATIVE);
        helper.assertTrue(mine(helper, player, target, silk).isEmpty(), "Creative breaking dropped loot");
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void fireLavaSearchUsesOnlySuppliedChunks(GameTestHelper helper) {
        var west = new LevelChunk(helper.getLevel(), new ChunkPos(-1, 0));
        var east = new LevelChunk(helper.getLevel(), new ChunkPos(0, 0));
        var target = new BlockPos(-1, 0, 8);
        var lava = target.east(8);
        east.setBlockState(lava, Blocks.LAVA.defaultBlockState(), false);
        var settings = ClusterWorldgenConfig.fireSettings();
        FireClusterPlacement.ChunkLookup lookup = (x, z) -> z == 0 ? (x == -1 ? west : x == 0 ? east : null) : null;
        helper.assertTrue(FireClusterPlacement.hasLava(target, 8, lookup), "Cross-chunk lava at radius 8 missed");
        helper.assertTrue(!FireClusterPlacement.hasLava(target, 7, lookup), "Out-of-radius lava counted");
        helper.assertTrue(!FireClusterPlacement.hasLava(target, 8, (x, z) -> x == -1 && z == 0 ? west : null),
                "Lava in an unavailable chunk counted");
        helper.assertTrue(Math.abs(settings.chance(true) - Math.min(1.0, settings.chance() * settings.lavaMultiplier())) < 1e-8,
                "Lava roll is not relative or capped");
        west.setBlockState(target, CrystalRegistry.FIRE_CLUSTER.get().defaultBlockState(), false);
        NeoForge.EVENT_BUS.post(new ChunkEvent.Load(west, false));
        helper.assertTrue(west.getBlockState(target).is(CrystalRegistry.FIRE_CLUSTER.get()), "Reload changed an existing fire cluster");
        helper.succeed();
    }

    private static List<ItemStack> mine(GameTestHelper helper, FakePlayer player, BlockPos pos, ItemStack tool) {
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        helper.assertTrue(player.gameMode.destroyBlock(helper.absolutePos(pos))
                && helper.getLevel().getBlockState(helper.absolutePos(pos)).isAir(), "Fire cluster was not broken");
        var entities = helper.getEntities(EntityType.ITEM, pos, 1);
        var drops = entities.stream().map(ItemEntity::getItem).toList();
        entities.forEach(ItemEntity::discard);
        return drops;
    }
}
