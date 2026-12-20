package com.foom.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom_crystals")
@PrefixGameTestTemplate(false)
public final class CrystalGalleryChecks {
    @GameTest(template = "caterpillar_check")
    public static void survivalItemsAndDecor(GameTestHelper helper) {
        var level = helper.getLevel();
        var items = BuiltInRegistries.ITEM;
        var available = new java.util.HashSet<net.minecraft.world.item.Item>();
        // Mining, enemy loot (including BanditRaids), and contract-only cargo.
        for (String id : java.util.List.of("foom_crystal", "foom_coin", "turret_mount", "sealed_cargo")) {
            available.add(items.get(ResourceLocation.parse("foom:" + id)));
        }
        var pick = new ItemStack(Items.DIAMOND_PICKAXE);
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        for (String element : java.util.List.of("ether", "fire", "earth", "water", "ice", "lightning", "darkness", "ascended_ether")) {
            var crystal = items.get(ResourceLocation.parse("foom:" + element + "_crystal"));
            var cluster = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("foom:" + element
                    + (element.equals("ether") ? "_crystal_cluster" : "_cluster")));
            var loot = Block.getDrops(cluster.defaultBlockState(), level, pos, null, null, pick);
            helper.assertTrue(loot.stream().anyMatch(s -> s.is(crystal)), "Missing crystal drop " + element);
            available.add(crystal);
            available.add(cluster.asItem()); // Silk Touch
            for (String suffix : java.util.List.of("_crystal_block", "_crystal_bricks", "_veined_basalt", "_elemental_lamp")) {
                var id = ResourceLocation.parse("foom:" + element + suffix);
                var block = BuiltInRegistries.BLOCK.get(id);
                var state = block.defaultBlockState();
                helper.assertTrue(!state.isAir() && level.setBlockAndUpdate(pos, state), "Placement " + id);
                helper.assertTrue(pick.isCorrectToolForDrops(state), "Pickaxe tag " + id);
                var drops = Block.getDrops(state, level, pos, null, null, pick);
                helper.assertTrue(drops.size() == 1 && drops.getFirst().is(block.asItem()), "Mining " + id);
                if (suffix.equals("_elemental_lamp")) helper.assertTrue(state.getLightEmission(level, pos) == 15, "Lamp " + id);
            }
        }
        var recipes = level.getRecipeManager().getRecipes().stream()
                .filter(r -> r.id().getNamespace().equals("foom")).toList();
        boolean changed;
        do {
            changed = false;
            for (var holder : recipes) {
                var recipe = holder.value();
                if (recipe.getIngredients().stream().allMatch(ingredient -> ingredient.isEmpty()
                        || java.util.Arrays.stream(ingredient.getItems()).anyMatch(stack -> !stack.isEmpty()
                        && (!items.getKey(stack.getItem()).getNamespace().equals("foom") || available.contains(stack.getItem()))))) {
                    changed |= available.add(recipe.getResultItem(level.registryAccess()).getItem());
                }
            }
        } while (changed);
        var missing = items.keySet().stream().filter(id -> id.getNamespace().equals("foom")
                && !id.getPath().endsWith("_spawn_egg") && !available.contains(items.get(id))).toList();
        helper.assertTrue(missing.isEmpty(), "Unreachable FOOM items " + missing);
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void denseGalleryPlacementAndMining(GameTestHelper helper) {
        var level = helper.getLevel();
        var pick = new ItemStack(Items.DIAMOND_PICKAXE);
        String[] names = {"ether","water","fire","earth","ice","lightning","darkness","ascended_ether"};
        var origin = helper.absolutePos(new BlockPos(1, 2, 1));
        for (int i=0; i<64; i++) level.setBlockAndUpdate(origin.offset(i%8,-1,i/8), Blocks.SNOW_BLOCK.defaultBlockState());
        long start = System.nanoTime();
        for (int i=0; i<64; i++) {
            var name = names[i%8];
            var key = name.equals("ether") ? "ether_crystal_cluster" : name+"_cluster";
            var state = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("foom:"+key)).defaultBlockState();
            var pos = origin.offset(i%8,0,i/8);
            helper.assertTrue(level.setBlockAndUpdate(pos,state) && state.canSurvive(level,pos), key);
            helper.assertTrue(!state.hasBlockEntity() && !state.isRandomlyTicking(), "Unexpected tick cost "+key);
            for (var shape : java.util.List.of(state.getShape(level,pos),state.getCollisionShape(level,pos))) {
                helper.assertTrue(!shape.isEmpty() && !Block.isShapeFullBlock(shape), "Invalid shape "+key);
            }
        }
        System.out.println("FOOM V3 64 placements and shape checks (us): "+(System.nanoTime()-start)/1000);
        for (int i=0; i<64; i++) {
            var pos=origin.offset(i%8,0,i/8);
            var state=level.getBlockState(pos);
            var drops=Block.getDrops(state,level,pos,null,null,pick);
            var expected=BuiltInRegistries.ITEM.get(ResourceLocation.parse("foom:"+names[i%8]+"_crystal"));
            helper.assertTrue(drops.size()==1 && drops.getFirst().is(expected) && level.destroyBlock(pos,false),
                    "Mining "+state+" gave "+drops);
        }
        helper.succeed();
    }
}
