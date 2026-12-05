package com.foom.entity;

import com.foom.Foom;
import com.foom.entity.CaterpillarGenome.Body;
import com.foom.entity.CaterpillarGenome.Form;
import com.foom.entity.CaterpillarGenome.Organ;
import com.foom.menu.EquipmentMenu;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CaterpillarGeneticsChecks.NAMESPACE)
@PrefixGameTestTemplate(false)
public final class CaterpillarAbilityChecks {
    private static final String TEMPLATE = "caterpillar_check";

    @GameTest(template = TEMPLATE)
    public static void scannerIsOwnedFilteredAndPersistent(GameTestHelper helper) {
        var mount = foom(helper, 2, 1, 4, Form.LAND, Organ.SCANNER);
        var owner = rider(helper, mount);
        var stranger = helper.makeMockPlayer(GameType.SURVIVAL);
        var enemy = helper.spawn(EntityType.ZOMBIE, 6, 1, 4);
        enemy.setNoAi(true);
        var peaceful = helper.spawn(EntityType.COW, 6, 1, 6);
        peaceful.setNoAi(true);
        var menu = new EquipmentMenu(1, owner.getInventory(), mount, mount.equipment().layout());
        helper.assertTrue(!menu.clickMenuButton(stranger, EquipmentMenu.SCANNER_BUTTON)
                && !enemy.hasEffect(MobEffects.GLOWING), "A stranger activated the scanner");
        helper.assertTrue(menu.clickMenuButton(owner, EquipmentMenu.SCANNER_BUTTON)
                && enemy.hasEffect(MobEffects.GLOWING) && enemy.getEffect(MobEffects.GLOWING).getDuration() == 200
                && !peaceful.hasEffect(MobEffects.GLOWING), "Scan did not filter and highlight correctly");
        helper.assertTrue(!menu.clickMenuButton(owner, EquipmentMenu.SCANNER_BUTTON), "The scanner ignored cooldown");
        var copy = Foom.CATERPILLAR.get().create(helper.getLevel());
        var saved = mount.saveWithoutId(new CompoundTag());
        copy.load(saved);
        helper.assertTrue(copy.scannerSeconds() == 180 && saved.getInt("ScannerCooldown") == 3600,
                "Scanner cooldown did not survive reload");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 235)
    public static void symbiontHealsOnlyFoomsAlliedToItsOwner(GameTestHelper helper) {
        var healer = foom(helper, 3, 1, 3, Form.LAND, Organ.SYMBIONT);
        var ally = foom(helper, 6, 1, 3, Form.LAND, Organ.SYMBIONT);
        var foreign = foom(helper, 3, 1, 7, Form.LAND, null);
        var owner = helper.makeMockPlayer(GameType.SURVIVAL);
        var stranger = helper.makeMockPlayer(GameType.SURVIVAL);
        healer.tame(owner);
        ally.tame(owner);
        foreign.tame(stranger);
        owner.setPos(healer.position());
        owner.setHealth(10);
        healer.setHealth(9);
        ally.setHealth(15.5F);
        foreign.setHealth(10);
        healer.abilities().tick(helper.getLevel());
        helper.assertTrue(healer.getHealth() == 10 && ally.getHealth() == 16 && foreign.getHealth() == 10
                && owner.getHealth() == 10, "Symbiont healed an invalid target or exceeded maximum HP");
        ally.abilities().tick(helper.getLevel());
        helper.assertTrue(healer.getHealth() == 11, "A healing pulse recursively triggered another pulse");
        healer.abilities().tick(helper.getLevel());
        helper.assertTrue(healer.getHealth() == 11, "Healing ignored the interval");
        helper.runAfterDelay(202, () -> {
            helper.assertTrue(healer.getHealth() == 13 && foreign.getHealth() == 10, "The next scheduled pulse did not heal");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 80)
    public static void aquaticRiderCanChangeDepthAndStaysMounted(GameTestHelper helper) {
        for (int x = 1; x <= 8; x++) {
            for (int z = 1; z <= 8; z++) {
                for (int y = 1; y <= 5; y++) helper.setBlock(x, y, z, Blocks.WATER);
            }
        }
        var mount = foom(helper, 4, 2, 4, Form.AQUATIC, null);
        var owner = rider(helper, mount);
        mount.setAirSupply(2);
        owner.setAirSupply(78);
        helper.runAfterDelay(8, () -> {
            helper.assertTrue(mount.usesAquaticRiding() && owner.getVehicle() == mount
                    && mount.getAirSupply() >= 2, "Aquatic check failed: water=" + mount.isInWater()
                    + ", mounted=" + (owner.getVehicle() == mount) + ", air=" + mount.getAirSupply());
            helper.assertTrue(!mount.hurt(mount.damageSources().drown(), 2), "The gills did not prevent drowning damage");
            helper.assertTrue(Math.abs(mount.getAttributeValue(NeoForgeMod.SWIM_SPEED) - 4.05) < 0.001,
                    "Incorrect fin swimming speed");
            owner.zza = 1;
            owner.setXRot(-45);
            Vec3 ascent = mount.getRiddenInput(owner, Vec3.ZERO);
            owner.setXRot(45);
            Vec3 descent = mount.getRiddenInput(owner, Vec3.ZERO);
            helper.assertTrue(ascent.y > 0.6 && descent.y < -0.6 && descent.z > 0.6,
                    "Pitch did not steer upward and downward with forward input");
            owner.stopRiding();
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void aquaticFoomCanDiveWithoutLosingWaterWalkers(GameTestHelper helper) {
        var mount = foom(helper, 4, 2, 4, Form.AQUATIC, null);
        var owner = rider(helper, mount);
        var address = new com.foom.equipment.EquipmentLayout.Address(0, com.foom.equipment.EquipmentLayout.Point.LEFT);
        helper.assertTrue(mount.equipment().install(owner, address, new ItemStack(com.foom.economy.FoomEconomy.WATER_WALKERS.get())),
                "An aquatic foom could not equip Water Walkers");
        var water = Blocks.WATER.defaultBlockState().getFluidState();
        owner.zza = 1;
        owner.setXRot(0);
        helper.assertTrue(mount.canStandOnFluid(water), "The aquatic phenotype disabled Water Walkers");
        owner.setXRot(45);
        helper.assertTrue(!mount.canStandOnFluid(water), "Water Walkers prevented intentional diving");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void aquaticTravelTriplesWaterDisplacementOnly(GameTestHelper helper) {
        for (int x = 1; x <= 8; x++) {
            for (int z = 2; z <= 6; z++) {
                for (int y = 1; y <= 4; y++) helper.setBlock(x, y, z, Blocks.WATER);
            }
        }
        var mount = foom(helper, 2, 2, 4, Form.AQUATIC, null);
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(mount.isInWater(), "Foom did not enter the test pool");
            mount.setNoAi(false);
            Vec3 start = mount.position();
            var swim = mount.getAttribute(NeoForgeMod.SWIM_SPEED);
            swim.setBaseValue(1.0 / 3.0);
            double before = swimDistance(mount, start);
            swim.setBaseValue(1);
            double after = swimDistance(mount, start);
            helper.assertTrue(before > 0.1 && Math.abs(after / before - 3) < 0.02,
                    "Water displacement before/after: " + before + "/" + after);
            helper.assertTrue(Math.abs(mount.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)
                    - 0.22) < 0.001, "Aquatic ground speed changed");
            helper.getLevel().getServer().sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "FOOM aquatic displacement over 8 travel steps: " + before + " -> " + after));
            mount.setPos(start);
            mount.setDeltaMovement(Vec3.ZERO);
            mount.setYRot(-90);
            mount.yBodyRot = -90;
            mount.setYHeadRot(-90);
            mount.setSaddle(new ItemStack(Items.SADDLE));
            mount.resetTrailHistory();
            mount.initializeHerdPose();
            var tail = mount.getParts()[0];
            int tailId = tail.getId();
            double oldTailX = tail.getX();
            for (int step = 0; step < 8; step++) {
                mount.setNoAi(false);
                mount.travel(new Vec3(0, 0, 1));
                mount.setNoAi(true);
                mount.tick();
            }
            helper.assertTrue(tail.getX() - oldTailX > 1 && tail.getId() == tailId && mount.isSaddled()
                    && Math.abs(tail.position().distanceTo(mount.position()) - mount.segmentSpacing(0)) < 0.1
                    && tail.position().distanceToSqr(mount.getSegmentPosition(0, 1)) < 0.0001
                    && tail.getBoundingBox().contains(tail.position().add(0, 0.1, 0)),
                    "Fast swimming detached the trailing pose, collider or saddle");
            helper.succeed();
        });
    }

    private static double swimDistance(Caterpillar mount, Vec3 start) {
        mount.setPos(start);
        mount.setDeltaMovement(Vec3.ZERO);
        for (int step = 0; step < 8; step++) mount.travel(new Vec3(1, 0, 0));
        return mount.position().subtract(start).horizontalDistance();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 235)
    public static void clawsHitInFrontAndRespectCooldown(GameTestHelper helper) {
        var mount = foom(helper, 4, 1, 4, Form.LAND, Organ.FRONT_CLAWS);
        var owner = rider(helper, mount);
        // Husks retain zombie hit points without taking independent damage from daylight.
        var enemy = helper.spawn(EntityType.HUSK, 4, 1, 6);
        var rear = helper.spawn(EntityType.HUSK, 4, 1, 2);
        enemy.setNoAi(true);
        rear.setNoAi(true);
        owner.setYRot(0);
        mount.setYHeadRot(0);
        helper.runAfterDelay(15, () -> {
            helper.assertTrue(enemy.getHealth() < 12 && rear.getHealth() == 20 && owner.getHealth() == 20,
                    "The claw strike missed, struck behind the mount, or hurt the rider");
            enemy.setHealth(20);
        });
        helper.runAfterDelay(195, () -> helper.assertTrue(enemy.getHealth() == 20, "Claws attacked again before 200 ticks"));
        helper.runAfterDelay(225, () -> {
            helper.assertTrue(enemy.getHealth() < 12, "Claws failed to attack after cooldown");
            owner.stopRiding();
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void electricalRetaliationFiltersAttackersAndHasCooldown(GameTestHelper helper) {
        var mount = foom(helper, 4, 1, 4, Form.LAND, Organ.ELECTRIC_SPINES);
        var owner = rider(helper, mount);
        var enemy = helper.spawn(EntityType.ZOMBIE, 4, 1, 7);
        enemy.setNoAi(true);
        mount.hurt(mount.damageSources().playerAttack(owner), 1);
        helper.assertTrue(owner.getHealth() == 20, "Spines struck the owner");
        mount.invulnerableTime = 0;
        mount.hurt(mount.damageSources().mobAttack(enemy), 1);
        helper.assertTrue(enemy.getHealth() == 16, "The hostile attacker did not take 4 damage");
        mount.invulnerableTime = 0;
        enemy.invulnerableTime = 0;
        mount.hurt(mount.damageSources().mobAttack(enemy), 1);
        helper.assertTrue(enemy.getHealth() == 16 && mount.saveWithoutId(new CompoundTag()).getInt("ShockCooldown") == 300,
                "Shock ignored its cooldown");
        owner.stopRiding();
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void electricalDischargeChainsToAtMostThreeEnemiesInWater(GameTestHelper helper) {
        for (int x = 2; x <= 7; x++) {
            for (int z = 2; z <= 7; z++) {
                for (int y = 1; y <= 3; y++) helper.setBlock(x, y, z, Blocks.WATER);
            }
        }
        var mount = foom(helper, 4, 1, 4, Form.AQUATIC, Organ.ELECTRIC_SPINES);
        var attacker = helper.spawn(EntityType.HUSK, 7, 1, 4);
        var enemies = java.util.List.of(attacker, helper.spawn(EntityType.HUSK, 4, 1, 6),
                helper.spawn(EntityType.HUSK, 4, 1, 2), helper.spawn(EntityType.HUSK, 2, 1, 4));
        for (var enemy : enemies) {
            enemy.setNoAi(true);
            enemy.setNoGravity(true);
        }
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(mount.isInWater(), "Test foom did not enter water");
            mount.hurt(mount.damageSources().mobAttack(attacker), 1);
            helper.assertTrue(attacker.getHealth() == 16 && enemies.stream().filter(enemy -> enemy.getHealth() == 16).count() == 3,
                    "Water discharge did not strike the attacker and exactly two other enemies");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 50)
    public static void bombHitsAndSpareAlliesAndBlocks(GameTestHelper helper) {
        var mount = foom(helper, 2, 1, 4, Form.BOMBARDIER, null);
        var owner = rider(helper, mount);
        var enemy = helper.spawn(EntityType.COW, 5, 1, 3);
        var direct = helper.spawn(EntityType.HUSK, 5, 1, 4);
        var splash = helper.spawn(EntityType.HUSK, 5, 1, 5);
        direct.setNoAi(true);
        splash.setNoAi(true);
        enemy.setNoAi(true);
        helper.setBlock(6, 1, 4, Blocks.DIRT);
        owner.setYRot(-90);
        mount.setYHeadRot(-90);
        helper.runAfterDelay(34, () -> {
            helper.assertTrue(direct.getHealth() == 12 && splash.getHealth() == 16 && enemy.getHealth() == 10
                    && mount.getHealth() == mount.getMaxHealth() && owner.getHealth() == 20,
                    "Bomb health direct/splash/cow: " + direct.getHealth() + "/" + splash.getHealth() + "/" + enemy.getHealth());
            helper.assertBlockPresent(Blocks.DIRT, 6, 1, 4);
            helper.assertTrue(mount.saveWithoutId(new CompoundTag()).getInt("BombCooldown") > 90,
                    "Bombardier did not start its recharge");
            owner.stopRiding();
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void bombardierTamingChanceIgnoresSegmentCount(GameTestHelper helper) {
        var mount = foom(helper, 3, 1, 4, Form.BOMBARDIER, null);
        for (int segments = 3; segments <= 5; segments++) {
            mount.setSegmentCounts(segments, segments);
            helper.assertTrue(CaterpillarTaming.requiredTier(mount) == 3, "Bombardier accepted a lower crystal tier");
            var actualRolls = net.minecraft.util.RandomSource.create(47);
            var expectedRolls = net.minecraft.util.RandomSource.create(47);
            for (int trial = 0; trial < 200; trial++) {
                helper.assertTrue(CaterpillarTaming.successfulRoll(mount, actualRolls) == (expectedRolls.nextInt(10) == 0),
                        "Bombardier taming roll was not one in ten");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void glowingAntennaeDoNotLeaveWorldBlocks(GameTestHelper helper) {
        var mount = foom(helper, 4, 1, 4, Form.LAND, Organ.GLOW_TIPS);
        helper.runAfterDelay(35, () -> {
            mount.discard();
            for (int x = 2; x <= 6; x++) {
                for (int z = 2; z <= 6; z++) {
                    for (int y = 1; y <= 3; y++) helper.assertBlockNotPresent(Blocks.LIGHT, x, y, z);
                }
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void diggingRequiresOptInAndRespectsGriefing(GameTestHelper helper) {
        var mount = foom(helper, 4, 1, 4, Form.LAND, Organ.DIGGING_JAWS);
        // Keep the fixture outside the POI radius of villages and neighboring GameTests.
        mount.setPos(mount.position().add(0, 80, 0));
        var owner = rider(helper, mount);
        var level = helper.getLevel();
        var digging = new CaterpillarDigging();
        var ahead = mount.blockPosition().relative(net.minecraft.core.Direction.fromYRot(owner.getYRot()));
        var originalBlock = level.getBlockState(ahead);
        owner.zza = 1;
        mount.setOnGround(true);
        level.setBlockAndUpdate(ahead, Blocks.DIRT.defaultBlockState());
        digging.tick(mount, level, owner);
        helper.assertTrue(level.getBlockState(ahead).is(Blocks.DIRT), "Digging defaulted to on");
        helper.assertTrue(mount.toggleDigging(owner), "Owner could not enable digging");
        var rule = level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING);
        boolean original = rule.get();
        var chunk = level.getChunkAt(ahead);
        var references = new java.util.HashMap<>(chunk.getAllReferences());
        try {
            // A generated village can also be referenced by this chunk even when its POIs are far below the fixture.
            chunk.setAllReferences(new java.util.HashMap<>());
            rule.set(false, level.getServer());
            digging.tick(mount, level, owner);
            helper.assertTrue(level.getBlockState(ahead).is(Blocks.DIRT), "Digging ignored mobGriefing");
            rule.set(true, level.getServer());
            level.setBlockAndUpdate(ahead, Blocks.CHEST.defaultBlockState());
            new CaterpillarDigging().tick(mount, level, owner);
            helper.assertTrue(level.getBlockState(ahead).is(Blocks.CHEST), "Digging destroyed a chest");
            level.setBlockAndUpdate(ahead, Blocks.DIRT.defaultBlockState());
            new CaterpillarDigging().tick(mount, level, owner);
            helper.assertTrue(level.getBlockState(ahead).isAir(), "Enabled digging did not break dirt");
        } finally {
            rule.set(original, level.getServer());
            chunk.setAllReferences(references);
            level.setBlockAndUpdate(ahead, originalBlock);
            owner.stopRiding();
            mount.discard();
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 145)
    public static void camouflageAffectsHostileTargetingAndRevealsOnDamage(GameTestHelper helper) {
        var mount = foom(helper, 3, 1, 4, Form.LAND, Organ.CAMOUFLAGE);
        var enemy = helper.spawn(Foom.CRYSTALLIX.get(), 7, 1, 4);
        enemy.setNoAi(true);
        var conditions = net.minecraft.world.entity.ai.targeting.TargetingConditions.forCombat().range(6);
        helper.assertTrue(conditions.test(enemy, mount), "Uncamouflaged foom was not initially detectable");
        helper.runAfterDelay(110, () -> {
            helper.assertTrue(mount.isCamouflaged() && !conditions.test(enemy, mount), "Hostile AI still detects camouflage at full range");
            enemy.setPos(mount.position().add(2.5, 0, 0));
            helper.assertTrue(conditions.test(enemy, mount), "Camouflage provided absolute invisibility");
            mount.hurt(mount.damageSources().mobAttack(enemy), 1);
            helper.assertTrue(!mount.isCamouflaged(), "Damage did not reveal the foom");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void springJumpStartsOnceAndDamagesOnLanding(GameTestHelper helper) {
        for (int x = 2; x <= 7; x++) {
            for (int z = 2; z <= 7; z++) helper.setBlock(x, 0, z, Blocks.STONE);
        }
        var mount = foom(helper, 4, 1, 4, Form.LAND, Organ.SPRING_LEGS);
        var owner = rider(helper, mount);
        var enemy = helper.spawn(EntityType.HUSK, 4, 1, 5);
        enemy.setNoAi(true);
        mount.setOnGround(true);
        mount.handleStartJump(100);
        helper.assertTrue(mount.springPhase() == CaterpillarAbilities.SPRING_READY && mount.stamina() == 100
                && mount.getDeltaMovement().y == 0 && !mount.canJump(), "The mount launched immediately or accepted duplicate preparation");
        helper.runAfterDelay(7, () -> helper.assertTrue(mount.stamina() == 100 && mount.springPhase() == CaterpillarAbilities.SPRING_READY,
                "Preparation lasted less than eight ticks"));
        helper.runAfterDelay(9, () -> {
            helper.assertTrue(mount.springPhase() == CaterpillarAbilities.SPRING_AIRBORNE && mount.stamina() == 75 && !mount.canJump(),
                    "Jump phase, cost, or air lock failed: " + mount.springPhase() + "/" + mount.stamina());
            Vec3 ground = mount.position();
            mount.setPos(ground.add(0, 0.8, 0));
            mount.abilities().tick(helper.getLevel());
            mount.handleStartJump(100);
            helper.assertTrue(mount.stamina() == 75 && !mount.canJump(), "An airborne mount accepted a second jump");
            mount.setPos(ground);
            mount.setOnGround(true);
            mount.abilities().tick(helper.getLevel());
            float after = enemy.getHealth();
            helper.assertTrue(after < 18 && owner.getHealth() == 20 && !mount.canJump(),
                    "Landing damage, ally filtering, or recharge failed");
            enemy.invulnerableTime = 0;
            mount.abilities().tick(helper.getLevel());
            helper.assertTrue(enemy.getHealth() == after, "Landing applied a second shockwave");
            owner.stopRiding();
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void flyingFoomHasThreeSegmentsAndRefusesHeavyCargo(GameTestHelper helper) {
        var mount = foom(helper, 4, 1, 4, Form.FLYING, null);
        var owner = rider(helper, mount);
        var top = new com.foom.equipment.EquipmentLayout.Address(0, com.foom.equipment.EquipmentLayout.Point.TOP);
        helper.assertTrue(mount.getSegmentCount() == 3 && CaterpillarFlight.eligible(mount)
                && !mount.equipment().canInstall(top, new ItemStack(Foom.IRON_CARGO_MODULE.get()))
                && mount.equipment().canInstall(top, new ItemStack(Foom.CARGO_MODULE.get())), "Flying phenotype or cargo limit failed");
        owner.setXRot(-40);
        helper.assertTrue(CaterpillarFlight.ridden(mount, owner, new Vec3(0, 0, 1)), "Natural flight did not accept ascent");
        owner.stopRiding();
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void naturalFlightMovesAndLandsWithoutFallDamage(GameTestHelper helper) {
        for (int x = 2; x <= 6; x++) {
            for (int z = 2; z <= 6; z++) helper.setBlock(x, 0, z, Blocks.STONE);
        }
        var mount = foom(helper, 4, 1, 4, Form.FLYING, null);
        double start = mount.getY();
        float health = mount.getHealth();
        mount.setAutonomousFlightInput(new Vec3(0, 0.23, 0));
        for (int tick = 0; tick < 20; tick++) mount.travel(Vec3.ZERO);
        helper.assertTrue(mount.getY() > start + 2.5, "Natural flight did not gain altitude");
        mount.setAutonomousFlightInput(new Vec3(0, -0.35, 0));
        for (int tick = 0; tick < 35; tick++) {
            mount.travel(Vec3.ZERO);
            helper.assertTrue(mount.getDeltaMovement().y >= -0.27, "Descent exceeded the speed limit");
        }
        helper.assertTrue(mount.onGround() && Math.abs(mount.getY() - start) < 0.1
                && mount.getHealth() == health, "Natural flight did not land safely: start=" + start
                + ", end=" + mount.getY() + ", grounded=" + mount.onGround() + ", health=" + mount.getHealth());
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void temperamentPersistsAndDangerInterruptsHabits(GameTestHelper helper) {
        var mount = foom(helper, 4, 1, 4, Form.LAND, null);
        mount.setTemperament(CaterpillarHabits.Temperament.PLAYFUL);
        var copy = Foom.CATERPILLAR.get().create(helper.getLevel());
        copy.load(mount.saveWithoutId(new CompoundTag()));
        helper.assertTrue(copy.temperament() == CaterpillarHabits.Temperament.PLAYFUL
                && copy.getMaxHealth() == mount.getMaxHealth(), "Temperament did not persist or changed health");
        mount.setHabit(CaterpillarHabits.Action.SLEEP);
        mount.hurt(mount.damageSources().generic(), 1);
        helper.assertTrue(mount.habit() == CaterpillarHabits.Action.NONE, "Damage did not immediately wake the foom");
        mount.setHabit(CaterpillarHabits.Action.PEBBLE);
        helper.assertTrue(mount.saveWithoutId(new CompoundTag()).getString("Temperament").equals("PLAYFUL"),
                "Temporary play changed persistent temperament");
        helper.succeed();
    }

    private static Caterpillar foom(GameTestHelper helper, int x, int y, int z, Form form, Organ organ) {
        var mount = helper.spawn(Foom.CATERPILLAR.get(), x, y, z);
        mount.setGenome(form == Form.FLYING ? CaterpillarGeneticsChecks.ascended(null)
                : new CaterpillarGenome(Body.STANDARD, form, organ, 1));
        mount.setSegmentCounts(3, 3);
        mount.setNoAi(true);
        mount.setNoGravity(true);
        return mount;
    }

    private static Player rider(GameTestHelper helper, Caterpillar mount) {
        var owner = helper.makeMockPlayer(GameType.SURVIVAL);
        owner.setPos(mount.position());
        mount.tame(owner);
        mount.setSaddle(new ItemStack(Items.SADDLE));
        helper.assertTrue(owner.startRiding(mount), "Could not mount the test foom");
        return owner;
    }
}
