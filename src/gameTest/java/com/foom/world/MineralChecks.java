package com.foom.world;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom")
@PrefixGameTestTemplate(false)
public final class MineralChecks {
    private static ResourceLocation id(String key) {
        return ResourceLocation.fromNamespaceAndPath("foom", key);
    }

    @GameTest(template = "caterpillar_check")
    public static void sevenMineralFamilies(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        var pick = new ItemStack(Items.IRON_PICKAXE);
        var silk = pick.copy();
        silk.enchant(level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SILK_TOUCH), 1);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        for (String e : List.of("ether", "fire", "water", "earth", "ice", "lightning", "darkness")) {
            String prefix = e + "_crystal";
            var block = BuiltInRegistries.BLOCK.get(id(e.equals("ether") ? "ether_crystal_cluster" : e + "_cluster"));
            var state = block.defaultBlockState();
            level.setBlockAndUpdate(pos, state);
            helper.assertTrue(pick.isCorrectToolForDrops(state) && !state.isRandomlyTicking()
                    && !state.hasBlockEntity() && state.canSurvive(level, pos), e + " cluster state");
            var crystal = new ItemStack(BuiltInRegistries.ITEM.get(id(prefix)));
            var drops = Block.getDrops(state, level, pos, null, null, pick);
            helper.assertTrue(drops.size() == 1 && drops.getFirst().is(crystal.getItem())
                    && drops.getFirst().getCount() > 0 && drops.getFirst().getCount() <= 3, e + " drops");
            var whole = Block.getDrops(state, level, pos, null, null, silk);
            helper.assertTrue(whole.size() == 1 && whole.getFirst().is(block.asItem()), e + " silk touch");
            var input = CraftingInput.of(3, 2, List.of(ItemStack.EMPTY, crystal, ItemStack.EMPTY,
                    crystal, new ItemStack(Items.IRON_INGOT), crystal));
            var core = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                    .orElseThrow().value().assemble(input, level.registryAccess());
            helper.assertTrue(core.is(BuiltInRegistries.ITEM.get(id(e + "_core"))), e + " core");
            for (String key : List.of(prefix + "_block", "cut_" + prefix, prefix + "_bricks",
                    prefix + "_pillar", prefix + "_slab", prefix + "_stairs")) {
                var material = BuiltInRegistries.BLOCK.get(id(key));
                var base = material.defaultBlockState();
                helper.assertTrue(material != Blocks.AIR && pick.isCorrectToolForDrops(base)
                        && level.getRecipeManager().byKey(id(key)).isPresent(), key + " recipe or tool");
                if (key.endsWith("_pillar")) helper.assertTrue(base.hasProperty(RotatedPillarBlock.AXIS), key);
                if (key.endsWith("_stairs")) helper.assertTrue(base.hasProperty(StairBlock.FACING), key);
                for (var variant : material.getStateDefinition().getPossibleStates()) {
                    helper.assertTrue(!variant.getCollisionShape(level, pos).isEmpty(), key + " collision");
                    int count = material instanceof SlabBlock && variant.getValue(SlabBlock.TYPE) == SlabType.DOUBLE ? 2 : 1;
                    var loot = Block.getDrops(variant, level, pos, null, null, pick);
                    helper.assertTrue(loot.size() == 1 && loot.getFirst().is(material.asItem())
                            && loot.getFirst().getCount() == count, key + " loot");
                }
            }
        }
        helper.succeed();
    }
}
