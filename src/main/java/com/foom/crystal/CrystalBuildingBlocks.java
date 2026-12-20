package com.foom.crystal;

import java.util.List;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

final class CrystalBuildingBlocks {
    private CrystalBuildingBlocks() {}

    static List<DeferredItem<BlockItem>> registerFamily(
            String element, DeferredRegister.Blocks blocks, DeferredRegister.Items items) {
        var raw = blocks.register(element + "_crystal_block", () -> new Block(properties(SoundType.AMETHYST_CLUSTER)));
        var bricks = blocks.register(element + "_crystal_bricks", () -> new Block(properties(SoundType.AMETHYST)));
        var veined = blocks.register(element + "_veined_basalt", () -> new Block(properties(SoundType.BASALT)));
        var lamp = blocks.register(element + "_elemental_lamp",
                () -> new Block(properties(SoundType.GLASS).lightLevel(state -> 15)));
        if ("ascended_ether".equals(element)) {
            return List.of(raw, bricks, veined, lamp).stream().map(items::registerSimpleBlockItem).toList();
        }
        var cut = blocks.register("cut_" + element + "_crystal", () -> new Block(properties(SoundType.AMETHYST)));
        var slab = blocks.register(element + "_crystal_slab", () -> new SlabBlock(properties(SoundType.AMETHYST)));
        var stairs = blocks.register(element + "_crystal_stairs",
                () -> new StairBlock(bricks.get().defaultBlockState(), properties(SoundType.AMETHYST)));
        var pillar = blocks.register(element + "_crystal_pillar",
                () -> new RotatedPillarBlock(properties(SoundType.AMETHYST)));
        return List.of(raw, cut, bricks, slab, stairs, pillar, veined, lamp).stream().map(items::registerSimpleBlockItem).toList();
    }

    private static BlockBehaviour.Properties properties(SoundType sound) {
        return BlockBehaviour.Properties.of().strength(2.5F, 5.0F).sound(sound).requiresCorrectToolForDrops();
    }
}
