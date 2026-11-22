package com.foom.entity;

import com.foom.Foom;
import com.foom.FoomSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CaterpillarFeedingChecks {
    private static final String TEMPLATE = "caterpillar_check";
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    @GameTest(template = TEMPLATE)
    public static void ownerCrystalsHealOnceThroughHeadOrSegment(GameTestHelper helper) {
        Caterpillar mount = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        mount.getAttribute(Attributes.MAX_HEALTH).setBaseValue(40);
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        Player stranger = helper.makeMockPlayer(GameType.SURVIVAL);
        Player creative = helper.makeMockPlayer(GameType.CREATIVE);
        GameType.CREATIVE.updatePlayerAbilities(creative.getAbilities());
        mount.tame(owner);
        var crystals = List.of(Foom.SMALL_MAGIC_CRYSTAL.get(), Foom.SATURATED_MAGIC_CRYSTAL.get(),
                Foom.CONCENTRATED_MAGIC_CRYSTAL.get());
        int[] healing = {4, 10, 20};
        List<Long> sounds = new ArrayList<>();
        Consumer<PlayLevelSoundEvent> listener = listenForEating(mount, sounds);
        NeoForge.EVENT_BUS.addListener(listener);
        try {
            for (int i = 0; i < healing.length; i++) {
                mount.setHealth(5);
                ItemStack stack = new ItemStack(crystals.get(i), 2);
                owner.setItemInHand(HAND, stack);
                var target = i == 0 ? mount : mount.getParts()[i - 1];
                helper.assertTrue(target.interact(owner, HAND).consumesAction()
                        && mount.getHealth() == 5 + healing[i] && stack.getCount() == 1
                        && sounds.size() == i + 1, "Wrong healing, cost or sound for crystal tier " + (i + 1));
            }
            mount.setHealth(39);
            ItemStack crystal = new ItemStack(crystals.getLast(), 2);
            owner.setItemInHand(HAND, crystal);
            mount.getParts()[0].interact(owner, HAND);
            mount.interact(owner, HAND);
            helper.assertTrue(mount.getHealth() == 40 && crystal.getCount() == 1 && sounds.size() == 4,
                    "Healing exceeded maximum health or charged for a full-health interaction");

            mount.setHealth(15);
            stranger.setItemInHand(HAND, new ItemStack(crystals.getLast()));
            mount.getParts()[0].interact(stranger, HAND);
            helper.assertTrue(mount.getHealth() == 15 && stranger.getItemInHand(HAND).getCount() == 1 && sounds.size() == 4,
                    "A stranger could feed the mount");

            mount.tame(creative);
            creative.setItemInHand(HAND, new ItemStack(crystals.getFirst()));
            mount.interact(creative, HAND);
            helper.assertTrue(mount.getHealth() == 19 && creative.getItemInHand(HAND).getCount() == 1 && sounds.size() == 5,
                    "Creative healing failed or consumed a crystal");
        } finally {
            NeoForge.EVENT_BUS.unregister(listener);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void clearingRespectsSweepsAndProtectedBlocks(GameTestHelper helper) {
        Caterpillar mount = ridden(helper);
        Player rider = (Player) mount.getControllingPassenger();
        helper.setBlock(4, 1, 4, Blocks.BIRCH_LEAVES);
        helper.setBlock(4, 2, 4, Blocks.SPRUCE_LEAVES);
        helper.setBlock(4, 1, 3, Blocks.OAK_LOG);
        helper.setBlock(4, 1, 2, Blocks.ACACIA_LEAVES);
        helper.setBlock(1, 1, 6, Blocks.MANGROVE_LEAVES);
        helper.setBlock(1, 1, 8, Blocks.CHERRY_LEAVES);
        var segment = (CaterpillarPart) mount.getParts()[2];
        Vec3 segmentEnd = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 1, 6)));
        segment.follow(segmentEnd.add(-0.25, 0, 0), segmentEnd);
        mount.setHealth(4);
        BlockPos protectedLeaf = helper.absolutePos(new BlockPos(4, 2, 4));
        Consumer<BlockEvent.BreakEvent> protection = event -> {
            if (event.getLevel() == helper.getLevel() && event.getPos().equals(protectedLeaf) && event.getPlayer() == rider) {
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(protection);
        try {
            withClearing(helper, () -> {
                rider.zza = 0;
                helper.assertTrue(!CaterpillarVegetation.clearInFront(mount, helper.getLevel(), rider),
                        "A stationary mount ate leaves");
                helper.assertBlockPresent(Blocks.BIRCH_LEAVES, 4, 1, 4);
                rider.zza = 1;
                helper.assertTrue(CaterpillarVegetation.clearInFront(mount, helper.getLevel(), rider),
                        "No blocking leaves were removed");
            });
        } finally {
            NeoForge.EVENT_BUS.unregister(protection);
        }
        helper.assertBlockPresent(Blocks.AIR, 4, 1, 4);
        helper.assertBlockPresent(Blocks.AIR, 1, 1, 6);
        helper.assertBlockPresent(Blocks.SPRUCE_LEAVES, 4, 2, 4);
        helper.assertBlockPresent(Blocks.OAK_LOG, 4, 1, 3);
        helper.assertBlockPresent(Blocks.ACACIA_LEAVES, 4, 1, 2);
        helper.assertBlockPresent(Blocks.CHERRY_LEAVES, 1, 1, 8);
        var area = mount.getBoundingBox().inflate(6);
        helper.assertTrue(mount.getHealth() == 4
                && helper.getLevel().getEntitiesOfClass(ItemEntity.class, area).isEmpty()
                && helper.getLevel().getEntitiesOfClass(ExperienceOrb.class, area).isEmpty(),
                "Clearing generated healing, items or experience");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void leafEatingSoundHasIndependentCooldown(GameTestHelper helper) {
        Caterpillar mount = ridden(helper);
        Player rider = (Player) mount.getControllingPassenger();
        rider.zza = 1;
        CaterpillarVegetation clearing = new CaterpillarVegetation();
        List<Long> sounds = new ArrayList<>();
        Consumer<PlayLevelSoundEvent> listener = listenForEating(mount, sounds);
        NeoForge.EVENT_BUS.addListener(listener);
        int align = 3 - Math.floorMod(helper.getLevel().getGameTime() + mount.getId(), 3);
        for (int delay : new int[]{align, align + 3, align + 30}) {
            helper.runAfterDelay(delay, () -> {
                mount.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 1, 4))).add(0.3, 0, 0));
                helper.setBlock(4, 1, 4, Blocks.OAK_LEAVES);
                withClearing(helper, () -> clearing.tick(mount, helper.getLevel(), rider));
            });
        }
        helper.runAfterDelay(align + 31, () -> {
            NeoForge.EVENT_BUS.unregister(listener);
            helper.assertBlockPresent(Blocks.AIR, 4, 1, 4);
            helper.assertTrue(sounds.size() == 2 && sounds.getLast() - sounds.getFirst() == 30,
                    "Leaf eating sound was missing or repeated too quickly");
            helper.succeed();
        });
    }

    private static Caterpillar ridden(GameTestHelper helper) {
        for (int x = 0; x < 9; x++) {
            for (int z = 0; z < 10; z++) {
                helper.setBlock(x, 0, z, Blocks.STONE);
            }
        }
        Caterpillar mount = helper.spawn(Foom.CATERPILLAR.get(), 2, 1, 4);
        mount.setNoAi(true);
        mount.move(MoverType.SELF, new Vec3(0.3, 0, 0));
        Player rider = helper.makeMockPlayer(GameType.SURVIVAL);
        rider.setYRot(-90);
        rider.setPos(mount.position());
        mount.tame(rider);
        rider.setItemInHand(HAND, new ItemStack(Items.SADDLE));
        mount.interact(rider, HAND);
        helper.assertTrue(mount.interact(rider, HAND).consumesAction() && mount.getControllingPassenger() == rider,
                "Could not mount the test foom");
        return mount;
    }

    private static void withClearing(GameTestHelper helper, Runnable action) {
        var rules = helper.getLevel().getGameRules();
        var vegetation = rules.getRule(Foom.CATERPILLAR_CLEARS_VEGETATION);
        var griefing = rules.getRule(GameRules.RULE_MOBGRIEFING);
        boolean oldVegetation = vegetation.get();
        boolean oldGriefing = griefing.get();
        try {
            vegetation.set(true, null);
            griefing.set(true, null);
            action.run();
        } finally {
            vegetation.set(oldVegetation, null);
            griefing.set(oldGriefing, null);
        }
    }

    private static Consumer<PlayLevelSoundEvent> listenForEating(Caterpillar mount, List<Long> sounds) {
        return event -> {
            if (event instanceof PlayLevelSoundEvent.AtEntity atEntity && atEntity.getEntity() == mount
                    && event.getSound() != null && event.getSound().value() == FoomSounds.EAT.get()) {
                sounds.add(mount.level().getGameTime());
            }
        };
    }
}
