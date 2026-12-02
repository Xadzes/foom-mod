package com.foom.entity;

import com.foom.Foom;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CaterpillarVegetationChecks {
    @GameTest(template = "caterpillar_check")
    public static void eatBerryBushesBeforeContact(GameTestHelper helper) {
        var foom = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        foom.setNoAi(true);
        foom.setYHeadRot(0);
        berry(helper, 4, 2, 3);
        berry(helper, 4, 6, 0);
        berry(helper, 4, 8, 3);
        helper.setBlock(3, 0, 6, Blocks.DIRT);
        helper.setBlock(3, 1, 6, Blocks.DANDELION);
        var griefing = helper.getLevel().getGameRules().getRule(GameRules.RULE_MOBGRIEFING);
        boolean original = griefing.get();
        try {
            griefing.set(false, helper.getLevel().getServer());
            foom.move(MoverType.SELF, new Vec3(0, 0, 0.05));
            helper.assertBlockPresent(Blocks.SWEET_BERRY_BUSH, 4, 1, 6);
        } finally {
            griefing.set(original, helper.getLevel().getServer());
        }
        foom.move(MoverType.SELF, new Vec3(0, 0, 0.05));
        helper.assertBlockPresent(Blocks.AIR, 4, 1, 6);
        helper.assertBlockPresent(Blocks.SWEET_BERRY_BUSH, 4, 1, 2);
        helper.assertBlockPresent(Blocks.SWEET_BERRY_BUSH, 4, 1, 8);
        helper.assertBlockPresent(Blocks.DANDELION, 3, 1, 6);
        helper.assertItemEntityNotPresent(Items.SWEET_BERRIES);

        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(foom.position());
        foom.tame(player);
        foom.setSaddle(new ItemStack(Items.SADDLE));
        helper.assertTrue(player.startRiding(foom), "Could not mount the foom");
        berry(helper, 4, 6, 2);
        helper.setBlock(4, 1, 5, Blocks.STONE);
        foom.move(MoverType.PLAYER, new Vec3(0, 0, 0.05));
        helper.assertBlockPresent(Blocks.SWEET_BERRY_BUSH, 4, 1, 6);
        helper.setBlock(4, 1, 5, Blocks.AIR);
        foom.move(MoverType.PLAYER, new Vec3(0, 0, 0.05));
        helper.assertBlockPresent(Blocks.AIR, 4, 1, 6);
        player.stopRiding();
        foom.discard();

        var guardian = helper.spawn(Foom.BONE_GUARDIAN_FOOM.get(), 4, 1, 4);
        guardian.setYHeadRot(0);
        berry(helper, 4, 6, 1);
        guardian.move(MoverType.SELF, new Vec3(0, 0, 0.05));
        helper.assertBlockPresent(Blocks.AIR, 4, 1, 6);
        helper.succeed();
    }

    private static void berry(GameTestHelper helper, int x, int z, int age) {
        helper.setBlock(x, 0, z, Blocks.DIRT);
        helper.setBlock(x, 1, z, Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, age));
    }
}
