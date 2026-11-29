package com.foom.entity;

import java.util.Arrays;

import com.foom.Foom;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CaterpillarGrowthChecks {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    @GameTest(template = "caterpillar_check")
    public static void naturalSpawnStartsAtThreeWithWeightedMaximum(GameTestHelper helper) {
        Caterpillar mob = Foom.CATERPILLAR.get().create(helper.getLevel());
        helper.assertTrue(mob != null, "No caterpillar entity");
        var level = helper.getLevel();
        var difficulty = level.getCurrentDifficultyAt(helper.absolutePos(net.minecraft.core.BlockPos.ZERO));
        int[] results = new int[3];
        mob.getRandom().setSeed(110722L);
        for (int sample = 0; sample < 1000; sample++) {
            mob.finalizeSpawn(level, difficulty, MobSpawnType.NATURAL, null);
            helper.assertTrue(mob.getSegmentCount() == 3 && mob.getMaxSegments() >= 3 && mob.getMaxSegments() <= 5,
                    "Natural spawn has invalid counts");
            results[mob.getMaxSegments() - 3]++;
        }
        helper.assertTrue(Math.abs(results[0] - 600) < 70 && Math.abs(results[1] - 300) < 70
                && Math.abs(results[2] - 100) < 45, "Unexpected distribution: " + Arrays.toString(results));
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void lengthSyncAndStablePartsHandleLegacyAndNewSaves(GameTestHelper helper) {
        for (int x = 0; x < 10; x++) {
            for (int z = 0; z < 10; z++) {
                helper.setBlock(x, 0, z, Blocks.STONE);
            }
        }
        Caterpillar mob = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 7);
        Entity[] reservedParts = mob.getParts().clone();
        Caterpillar replica = Foom.CATERPILLAR.get().create(helper.getLevel());
        helper.assertTrue(replica != null, "Could not create sync replica");
        CompoundTag legacy = mob.saveWithoutId(new CompoundTag());
        legacy.remove("SegmentCount");
        legacy.remove("MaxSegments");
        mob.load(legacy);
        helper.assertTrue(mob.getSegmentCount() == 3 && mob.getMaxSegments() == 3, "Legacy defaults are invalid");
        helper.runAfterDelay(4, () -> {
            assertParts(helper, mob, 3, reservedParts);
            CompoundTag data = legacy.copy();
            data.putInt("SegmentCount", 5);
            data.putInt("MaxSegments", 4);
            mob.load(data);
            helper.assertTrue(mob.getSegmentCount() == 4 && mob.getMaxSegments() == 4, "Length exceeded its maximum");

            data.putInt("MaxSegments", 50);
            mob.load(data);
            helper.assertTrue(mob.getSegmentCount() == 5 && mob.getMaxSegments() == 5, "Invalid maximum was not clamped");
            CompoundTag saved = mob.saveWithoutId(new CompoundTag());
            helper.assertTrue(saved.getInt("SegmentCount") == 5 && saved.getInt("MaxSegments") == 5, "Counts were not saved");
            var changed = mob.getEntityData().packDirty();
            helper.assertTrue(changed != null, "Counts did not mark entity data dirty");
            replica.getEntityData().assignValues(changed);
            helper.assertTrue(replica.getSegmentCount() == 5 && replica.getMaxSegments() == 5, "Counts were not synchronized");
            helper.succeedWhen(() -> {
                helper.assertTrue(mob.getParts()[4].getBoundingBox().getSize() > 0, "New part did not become physical for hits");
                assertParts(helper, mob, 5, reservedParts);
            });
        });
    }

    private static void assertParts(GameTestHelper helper, Caterpillar mob, int activeCount, Entity[] reservedParts) {
        Player tester = helper.makeMockPlayer(GameType.SURVIVAL);
        Entity[] parts = mob.getParts();
        helper.assertTrue(parts.length == 5, "Reserved part count changed");
        for (int index = 0; index < parts.length; index++) {
            Entity part = parts[index];
            helper.assertTrue(part == reservedParts[index] && part.getId() == mob.getId() + index + 1,
                    "Reserved part identity or relative ID changed on load");
            helper.assertTrue(part.position().distanceToSqr(mob.getSegmentPosition(index, 1.0F)) < 1.0E-12,
                    "Part did not follow the current trail position");
            boolean active = index < activeCount;
            helper.assertTrue(part.isPickable() == active && part.isAttackable() == active
                    && (part.getBoundingBox().getSize() > 0) == active, "Part activation did not match visible length");
            helper.assertTrue(ServerboundInteractPacket.createInteractionPacket(part, false, HAND)
                    .getTarget(helper.getLevel()) == part, "Part ID missing from the network registry");
            if (!active) {
                helper.assertTrue(!part.interact(tester, HAND).consumesAction()
                        && !part.hurt(mob.damageSources().generic(), 1.0F), "Inactive part responded to player action");
            }
        }
    }

    @GameTest(template = "caterpillar_check")
    public static void crystalTiersAndChanceBoundaries(GameTestHelper helper) {
        Item[] crystals = {Foom.SMALL_MAGIC_CRYSTAL.get(), Foom.SATURATED_MAGIC_CRYSTAL.get(),
                Foom.CONCENTRATED_MAGIC_CRYSTAL.get()};
        int[] chances = {4, 3, 2};
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);

        for (int length = 3; length <= 5; length++) {
            Caterpillar mob = Foom.CATERPILLAR.get().create(helper.getLevel());
            helper.assertTrue(mob != null, "Could not create new wild caterpillar");
            CompoundTag data = mob.saveWithoutId(new CompoundTag());
            data.putInt("SegmentCount", length);
            data.putInt("MaxSegments", 5);
            mob.load(data);
            int tierIndex = length - 3;
            if (tierIndex > 0) {
                owner.setItemInHand(HAND, new ItemStack(crystals[tierIndex - 1], 2));
                seedRoll(mob, 0);
                helper.assertTrue(!mob.interact(owner, HAND).consumesAction() && !mob.isTame()
                        && owner.getItemInHand(HAND).getCount() == 2
                        && mob.getRandom().nextInt(10) == 0, "A low tier was accepted, consumed, or rolled for taming");
            }
            owner.setItemInHand(HAND, new ItemStack(crystals[tierIndex], 2));
            seedRoll(mob, chances[tierIndex]);
            helper.assertTrue(mob.interact(owner, HAND).consumesAction() && !mob.isTame()
                    && owner.getItemInHand(HAND).getCount() == 1, "Failed roll did not consume one suitable crystal");

            owner.setItemInHand(HAND, new ItemStack(crystals[2], 2));
            seedRoll(mob, chances[tierIndex] - 1);
            helper.assertTrue(mob.interact(owner, HAND).consumesAction() && mob.isTame()
                    && owner.getUUID().equals(mob.getOwnerUUID()) && owner.getItemInHand(HAND).getCount() == 1
                    && mob.getMaxSegments() == 5,
                    "A suitable crystal did not tame the caterpillar on a successful roll");
        }
        helper.succeed();
    }

    private static void seedRoll(Caterpillar mob, int desired) {
        long seed = 0;
        while (RandomSource.create(seed).nextInt(10) != desired) {
            seed++;
        }
        mob.getRandom().setSeed(seed);
    }
}
