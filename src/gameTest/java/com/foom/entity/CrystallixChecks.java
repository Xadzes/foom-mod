package com.foom.entity;

import com.foom.Foom;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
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
        var overworldBiomes = biomes.holders().filter(holder -> holder.is(BiomeTags.IS_OVERWORLD)).toList();
        helper.assertTrue(!overworldBiomes.isEmpty(), "Overworld biome tag is empty");
        for (var biome : overworldBiomes) {
            var settings = biome.value().getMobSettings();
            var foom = settings.getMobs(MobCategory.CREATURE).unwrap().stream()
                    .filter(entry -> entry.type == Foom.CATERPILLAR.get()).findFirst();
            helper.assertTrue(foom.isPresent() && foom.get().getWeight().asInt() == com.foom.world.WildlifeConfig.foomWeight()
                            && foom.get().minCount == 1 && foom.get().maxCount == 1,
                    "Missing foom spawn for " + biome.unwrapKey().orElseThrow().location());
            for (var type : List.of(Foom.CRYSTALLIX.get(), Foom.FLYING_CRYSTALLIX.get())) {
                var spawn = settings.getMobs(MobCategory.MONSTER).unwrap().stream()
                        .filter(entry -> entry.type == type).findFirst();
                boolean ground = type == Foom.CRYSTALLIX.get();
                helper.assertTrue(spawn.isPresent() && spawn.get().getWeight().asInt() == (ground ? 24 : com.foom.world.WildlifeConfig.flyingWeight())
                                && spawn.get().minCount == 1 && spawn.get().maxCount == (ground ? 3 : 1),
                        "Missing Crystallix group spawn for " + biome.unwrapKey().orElseThrow().location());
            }
        }
        helper.assertTrue(SpawnPlacements.getPlacementType(Foom.CRYSTALLIX.get()) == SpawnPlacementTypes.ON_GROUND,
                "Ground Crystallix must use ground placement");
        helper.assertTrue(SpawnPlacements.getPlacementType(Foom.FLYING_CRYSTALLIX.get()) == SpawnPlacementTypes.ON_GROUND,
                "Flying Crystallix must spawn above a valid surface");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void flyingCrystallixSpawnsInDaylightAndAtNight(GameTestHelper helper) {
        var level = helper.getLevel();
        helper.setBlock(4, 0, 4, Blocks.STONE);
        BlockPos spawnPos = helper.absolutePos(new BlockPos(4, 1, 4));
        level.setDayTime(6000);
        boolean daytime = SpawnPlacements.checkSpawnRules(Foom.FLYING_CRYSTALLIX.get(), level,
                MobSpawnType.NATURAL, spawnPos, level.getRandom());
        level.setDayTime(18000);
        boolean nighttime = SpawnPlacements.checkSpawnRules(Foom.FLYING_CRYSTALLIX.get(), level,
                MobSpawnType.NATURAL, spawnPos, level.getRandom());
        helper.assertTrue(daytime && nighttime, "Flying Crystallix spawn rules must be independent of time and light");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 130)
    public static void flyingCrystallixFiresOneThreeDamageBeamEveryHundredTicks(GameTestHelper helper) {
        for (int x = 0; x <= 9; x++) {
            helper.setBlock(x, 0, 4, Blocks.STONE);
        }
        FlyingCrystallix shooter = helper.spawn(Foom.FLYING_CRYSTALLIX.get(), 0, 1, 4);
        var target = helper.spawn(EntityType.COW, 8, 1, 4);
        shooter.setNoAi(true);
        target.setNoAi(true);
        target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        float initialHealth = target.getHealth();
        var targetPosition = target.position();
        target.setPos(shooter.getX() + 7.75, shooter.getY(), shooter.getZ());
        helper.assertTrue(!shooter.tryShoot(target), "Flying Crystallix fired within eight blocks");
        target.setPos(shooter.getX() + 32.25, shooter.getY(), shooter.getZ());
        helper.assertTrue(!shooter.tryShoot(target), "Flying Crystallix fired beyond 32 blocks");
        target.setPos(targetPosition);
        var ally = helper.spawn(Foom.CRYSTALLIX.get(), 8, 1, 6);
        ally.setNoAi(true);
        float allyHealth = ally.getHealth();
        helper.assertTrue(!shooter.tryShoot(ally) && ally.getHealth() == allyHealth, "Flying Crystallix fired at an ally");
        helper.setBlock(4, 1, 4, Blocks.STONE);
        helper.assertTrue(!shooter.tryShoot(target) && target.getHealth() == initialHealth,
                "The beam damaged a target through a stone wall");
        helper.setBlock(4, 1, 4, Blocks.AIR);
        helper.assertTrue(shooter.getHealth() == 4.0F && shooter.getMaxHealth() == 4.0F,
                "Flying Crystallix must have four health");
        helper.assertTrue(shooter.tryShoot(target), "Flying Crystallix did not fire at a visible target");
        helper.assertTrue(target.getHealth() == initialHealth - 3 && !shooter.getAttackBeam().isEmpty(),
                "The beam did not deal exactly three immediate damage");
        helper.assertEntityNotPresent(Foom.CRYSTALLIX_SHARD.get());
        helper.assertTrue(!shooter.tryShoot(target), "Flying Crystallix fired twice before its cooldown");
        helper.runAfterDelay(10, () -> helper.assertTrue(shooter.getAttackBeam().isEmpty(), "The beam did not expire"));
        helper.runAfterDelay(99, () -> helper.assertTrue(!shooter.tryShoot(target),
                "Flying Crystallix fired before 100 ticks"));
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(shooter.tryShoot(target), "Flying Crystallix did not fire again after 100 ticks");
            helper.assertTrue(target.getHealth() == initialHealth - 6, "The beam dealt damage more than once per shot");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 50)
    public static void flyingCrystallixMovesWithoutGrounding(GameTestHelper helper) {
        FlyingCrystallix flyer = helper.spawn(Foom.FLYING_CRYSTALLIX.get(), 2, 3, 4);
        var target = helper.spawn(EntityType.COW, 8, 3, 4);
        flyer.setNoAi(false);
        target.setNoAi(true);
        flyer.setTarget(target);
        var start = flyer.position();
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(flyer.isNoGravity() && flyer.position().distanceToSqr(start) > 1.0,
                    "Flying Crystallix did not move: start=" + start + ", current=" + flyer.position()
                            + ", velocity=" + flyer.getDeltaMovement() + ", onGround=" + flyer.onGround()
                            + ", moveControl=" + flyer.getMoveControl().getClass().getSimpleName());
            helper.succeed();
        });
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
