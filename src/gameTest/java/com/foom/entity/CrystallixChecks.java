package com.foom.entity;

import com.foom.Foom;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CrystallixChecks {
    private static final String TEMPLATE = "caterpillar_check";

    @GameTest(template = TEMPLATE)
    public static void packDistribution(GameTestHelper helper) {
        RandomSource random = RandomSource.create(19531);
        int trials = 6_000;
        for (int size = 1; size <= 3; size++) {
            int groupsWithRanged = 0;
            int[] positions = new int[size];
            for (int trial = 0; trial < trials; trial++) {
                CrystallixPack pack = CrystallixPack.roll(size, random);
                int rangedCount = 0;
                for (int member = 0; member < size; member++) {
                    if (pack.next() == CrystallixVariant.RANGED) {
                        rangedCount++;
                        positions[member]++;
                    }
                }
                helper.assertTrue(rangedCount <= 1, "Natural pack contains multiple shooters");
                helper.assertTrue(pack.next() == CrystallixVariant.MELEE, "Pack generated a replacement shooter");
                groupsWithRanged += rangedCount;
            }
            double expectedChance = size == 1 ? 0.20 : 0.40;
            helper.assertTrue(Math.abs((double) groupsWithRanged / trials - expectedChance) < 0.025,
                    "Unexpected ranged chance for size " + size);
            for (int count : positions) {
                helper.assertTrue(Math.abs((double) count / groupsWithRanged - 1.0 / size) < 0.04,
                        "Shooter positions are biased for size " + size);
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void naturalSpawnRegistration(GameTestHelper helper) {
        var biomes = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        for (var biome : List.of(Biomes.PLAINS, Biomes.FOREST, Biomes.BIRCH_FOREST, Biomes.DARK_FOREST, Biomes.MEADOW)) {
            var spawn = biomes.getHolderOrThrow(biome).value().getMobSettings().getMobs(MobCategory.MONSTER).unwrap()
                    .stream().filter(entry -> entry.type == Foom.CRYSTALLIX.get()).findFirst();
            helper.assertTrue(spawn.isPresent() && spawn.get().minCount == 1 && spawn.get().maxCount == 3,
                    "Missing group spawn for " + biome.location());
        }
        helper.assertTrue(SpawnPlacements.getPlacementType(Foom.CRYSTALLIX.get()) == SpawnPlacementTypes.ON_GROUND,
                "Natural spawns must use ground placement");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void variantStatsApplyToNewAndSavedMobs(GameTestHelper helper) {
        Crystallix mob = Foom.CRYSTALLIX.get().create(helper.getLevel());
        double walking = helper.makeMockPlayer(GameType.SURVIVAL).getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
        helper.assertTrue(mob.getHealth() == 14.0F && mob.getMaxHealth() == 14.0F, "Wrong melee health");
        helper.assertTrue(mob.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == walking * 2.25, "Wrong melee speed");

        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20.0);
        mob.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.169);
        mob.setHealth(18.0F);
        CompoundTag legacy = new CompoundTag();
        mob.addAdditionalSaveData(legacy);
        legacy.remove("Variant");
        mob.readAdditionalSaveData(legacy);
        helper.assertTrue(mob.getHealth() == 14.0F && mob.getMaxHealth() == 14.0F, "Legacy health was not clamped");
        helper.assertTrue(mob.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == walking * 2.25, "Legacy melee speed");

        legacy.putString("Variant", "ranged");
        mob.readAdditionalSaveData(legacy);
        helper.assertTrue(mob.getHealth() == 10.0F && mob.getMaxHealth() == 10.0F, "Wrong ranged health");
        helper.assertTrue(mob.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == walking * 1.5, "Wrong ranged speed");
        mob.setHealth(6.0F);
        CompoundTag injured = new CompoundTag();
        mob.addAdditionalSaveData(injured);
        mob.readAdditionalSaveData(injured);
        helper.assertTrue(mob.getHealth() == 6.0F, "Loading healed an injured mob");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void savedVariantSyncsAndLegacyDefaultsToMelee(GameTestHelper helper) {
        Crystallix original = Foom.CRYSTALLIX.get().create(helper.getLevel());
        Crystallix restored = Foom.CRYSTALLIX.get().create(helper.getLevel());
        CompoundTag ranged = new CompoundTag();
        ranged.putString("Variant", "ranged");
        original.readAdditionalSaveData(ranged);
        CompoundTag saved = new CompoundTag();
        original.addAdditionalSaveData(saved);
        restored.readAdditionalSaveData(saved);
        helper.assertTrue(restored.getVariant() == CrystallixVariant.RANGED, "Ranged variant lost on save/load");

        restored.readAdditionalSaveData(new CompoundTag());
        helper.assertTrue(restored.getVariant() == CrystallixVariant.MELEE, "Legacy mob did not default to melee");
        restored.getEntityData().assignValues(original.getEntityData().packDirty());
        helper.assertTrue(restored.getVariant() == CrystallixVariant.RANGED, "Ranged variant did not synchronize");
        ranged.putString("Variant", "invalid");
        restored.readAdditionalSaveData(ranged);
        helper.assertTrue(restored.getVariant() == CrystallixVariant.MELEE, "Invalid variant did not default to melee");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 80)
    public static void shardRespectsLineOfSightTargetsAndCooldown(GameTestHelper helper) {
        for (int x = 0; x < 10; x++) {
            helper.setBlock(x, 0, 4, Blocks.STONE);
        }
        Crystallix shooter = helper.spawn(Foom.CRYSTALLIX.get(), 0, 1, 4);
        Crystallix melee = helper.spawn(Foom.CRYSTALLIX.get(), 9, 1, 4);
        var target = helper.spawn(EntityType.COW, 8, 1, 4);
        shooter.setNoAi(true);
        melee.setNoAi(true);
        target.setNoAi(true);
        CompoundTag ranged = new CompoundTag();
        shooter.addAdditionalSaveData(ranged);
        ranged.putString("Variant", "ranged");
        shooter.readAdditionalSaveData(ranged);
        helper.assertTrue(!shooter.tryShoot(melee) && !melee.doHurtTarget(shooter), "Friendly fire accepted");
        helper.assertTrue(!melee.tryShoot(target), "Melee mob fired a shard");
        helper.setBlock(4, 1, 4, Blocks.STONE);
        helper.setBlock(4, 2, 4, Blocks.STONE);
        helper.assertTrue(!shooter.tryShoot(target), "Shooter fired through a stone wall");
        helper.setBlock(4, 1, 4, Blocks.AIR);
        helper.setBlock(4, 2, 4, Blocks.AIR);
        shooter.getSensing().tick();
        helper.assertTrue(shooter.tryShoot(target), "Shooter did not fire at a visible target");
        helper.assertTrue(!shooter.tryShoot(target), "Shooter fired twice in the same tick");
        helper.runAfterDelay(15, () -> helper.assertTrue(target.getHealth() == target.getMaxHealth() - CrystallixShard.DAMAGE,
                "Shard did not damage its target exactly once"));
        helper.runAfterDelay(39, () -> helper.assertTrue(!shooter.tryShoot(target), "Shooter fired before 40 ticks"));
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(shooter.tryShoot(target), "Shooter could not fire again after 40 ticks");
            helper.succeed();
        });
    }
}
