package com.foom.entity;

import com.foom.Foom;
import com.foom.economy.FoomEconomy;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.entity.player.CanContinueSleepingEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CaterpillarGeneticsChecks.NAMESPACE)
@PrefixGameTestTemplate(false)
public final class CaterpillarFurBedChecks {
    @GameTest(template = "caterpillar_check")
    public static void livingFoliageHealsWithoutStartingBreeding(GameTestHelper helper) {
        var mount = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        var owner = helper.makeMockPlayer(GameType.SURVIVAL);
        mount.tame(owner);
        mount.setHealth(mount.getMaxHealth() - 3);
        var foliage = new ItemStack(FoomEconomy.LIVING_FOLIAGE.get(), 5);
        owner.setItemInHand(InteractionHand.MAIN_HAND, foliage);
        var result = mount.mobInteract(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(result.consumesAction() && foliage.getCount() == 4
                && mount.getHealth() == mount.getMaxHealth() - 2 && !mount.isInLove(),
                "Foliage should restore one HP with one item and preserve normal breeding eligibility");
        owner.setShiftKeyDown(true);
        mount.mobInteract(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(foliage.getCount() == 3 && mount.getHealth() == mount.getMaxHealth() - 1 && !mount.isInLove(),
                "Sneaking with foliage should heal without setting the parent in love");
        var stranger = helper.makeMockPlayer(GameType.SURVIVAL);
        var strangerFoliage = new ItemStack(FoomEconomy.LIVING_FOLIAGE.get());
        stranger.setItemInHand(InteractionHand.MAIN_HAND, strangerFoliage);
        mount.mobInteract(stranger, InteractionHand.MAIN_HAND);
        helper.assertTrue(strangerFoliage.getCount() == 1 && mount.getHealth() == mount.getMaxHealth() - 1,
                "A stranger could spend foliage on the mount");
        mount.mobInteract(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(foliage.getCount() == 2 && mount.getHealth() == mount.getMaxHealth(), "Last point did not heal");
        helper.assertTrue(!mount.mobInteract(owner, InteractionHand.MAIN_HAND).consumesAction()
                && foliage.getCount() == 2 && !mount.isInLove(), "Full-health foom consumed foliage or entered breeding");
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void ownerSleepsOnLastSegmentWithoutCreatingABed(GameTestHelper helper) {
        var mount = helper.spawn(Foom.CATERPILLAR.get(), 5, 1, 7);
        mount.setGenome(new CaterpillarGenome(CaterpillarGenome.Body.STANDARD, CaterpillarGenome.Form.LAND,
                CaterpillarGenome.Organ.FUR_BED, 1, CaterpillarMarkings.Pattern.NONE,
                CaterpillarMarkings.Color.NATURAL, CaterpillarMarkings.Color.NATURAL));
        mount.setSegmentCounts(Caterpillar.MIN_BODY_SEGMENTS, Caterpillar.MIN_BODY_SEGMENTS);
        mount.yBodyRot = 0;
        mount.initializeHerdPose();
        mount.setOnGround(true);
        int tail = mount.getSegmentCount() - 1;
        var level = helper.getLevel();
        var owner = GameTestPlayers.join(helper, GameType.CREATIVE);
        long time = level.getDayTime();
        try {
            level.setDayTime(18000);
            level.updateSkyBrightness();
            mount.tame(owner);
            owner.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            owner.setPos(mount.getSegmentPosition(tail, 1).add(1, 0, 0));
            var spawn = owner.getRespawnPosition();
            mount.getParts()[0].interactAt(owner, owner.position(), InteractionHand.MAIN_HAND);
            helper.assertTrue(!owner.isSleeping(), "Fur bed activated on an earlier segment");
            BlockPos aboveTail = BlockPos.containing(mount.getSegmentPosition(tail, 1)).above(2);
            helper.assertTrue(level.isEmptyBlock(aboveTail), "Tail crossed the boundary of the test structure");
            level.setBlockAndUpdate(aboveTail, Blocks.BARRIER.defaultBlockState());
            mount.getParts()[tail].interactAt(owner, owner.position(), InteractionHand.MAIN_HAND);
            level.setBlockAndUpdate(aboveTail, Blocks.AIR.defaultBlockState());
            helper.assertTrue(!owner.isSleeping(), "Owner entered an obstructed fur bed");
            var interaction = mount.getParts()[tail].interactAt(owner, owner.position(), InteractionHand.MAIN_HAND);
            helper.assertTrue(interaction.consumesAction() && owner.isSleeping()
                    && java.util.Objects.equals(owner.getRespawnPosition(), spawn)
                    && owner.getSleepingPos().filter(level::isEmptyBlock).isPresent(),
                    "Tail did not start vanilla sleep on air or changed the respawn point");
            var check = new CanContinueSleepingEvent(owner,
                    net.minecraft.world.entity.player.Player.BedSleepingProblem.NOT_POSSIBLE_HERE);
            CaterpillarFurBed.continueSleeping(check);
            helper.assertTrue(check.mayContinueSleeping(), "Vanilla missing-bed check cancelled fur-bed sleep");
            mount.discard();
            CaterpillarFurBed.continueSleeping(check);
            helper.assertTrue(!check.mayContinueSleeping(), "Removed mount could still hold a sleeper");
            helper.succeed();
        } finally {
            if (owner.isSleeping()) owner.stopSleeping();
            level.setDayTime(time);
            level.updateSkyBrightness();
            level.getServer().getPlayerList().remove(owner);
        }
    }
}
