package com.foom.world;

import com.foom.FoomSounds;
import com.foom.crystal.CrystalRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom")
@PrefixGameTestTemplate(false)
public final class CrystalEffectsChecks {
    @GameTest(template = "caterpillar_check")
    public static void elementalClustersUseDistinctBlockSoundsAndSteadyLight(GameTestHelper helper) {
        var ether = new BlockPos(2, 2, 2);
        var fire = new BlockPos(7, 2, 7);
        var level = helper.getLevel();
        helper.setBlock(ether.below(), Blocks.STONE);
        helper.setBlock(fire.below(), Blocks.STONE);
        helper.setBlock(ether, CrystalRegistry.ETHER_CLUSTER.get());
        helper.setBlock(fire, CrystalRegistry.FIRE_CLUSTER.get());
        var etherState = level.getBlockState(helper.absolutePos(ether));
        var fireState = level.getBlockState(helper.absolutePos(fire));
        var etherSound = etherState.getSoundType(level, helper.absolutePos(ether), null);
        var fireSound = fireState.getSoundType(level, helper.absolutePos(fire), null);
        helper.assertTrue(etherSound.getHitSound() == FoomSounds.ETHER_CLUSTER_HIT.get()
                && etherSound.getBreakSound() == FoomSounds.ETHER_CLUSTER_BREAK.get(), "Wrong ether mining sounds");
        helper.assertTrue(fireSound.getHitSound() == FoomSounds.FIRE_CLUSTER_HIT.get()
                && fireSound.getBreakSound() == FoomSounds.FIRE_CLUSTER_BREAK.get(), "Wrong fire mining sounds");
        helper.assertTrue(etherState.getLightEmission() == 9 && fireState.getLightEmission() == 12
                && !etherState.isRandomlyTicking() && !fireState.isRandomlyTicking(),
                "The crystals must use steady block light and no random server ticks");
        helper.succeedWhen(() -> helper.assertTrue(
                level.getBrightness(LightLayer.BLOCK, helper.absolutePos(ether.above())) >= 8
                        && level.getBrightness(LightLayer.BLOCK, helper.absolutePos(fire.above())) >= 11,
                "Vanilla block light did not propagate around both clusters"));
    }

    private CrystalEffectsChecks() {}
}
