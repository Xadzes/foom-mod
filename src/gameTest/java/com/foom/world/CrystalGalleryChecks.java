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
