package com.foom.entity;

import com.foom.Foom;
import com.foom.economy.FoomEconomy;
import com.foom.equipment.EquipmentLayout;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Category;
import com.foom.equipment.EquipmentLayout.Point;
import com.foom.menu.EquipmentMenu;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CaterpillarDefenseChecks {
    private static final String TEMPLATE = "caterpillar_check";

    @GameTest(template = TEMPLATE, timeoutTicks = 80)
    public static void guardianSharesCooldownBetweenMeleeAndStinger(GameTestHelper helper) {
        Caterpillar mount = helper.spawn(Foom.BONE_GUARDIAN_FOOM.get(), 2, 1, 4);
        keepStill(mount);
        mount.tame(helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL));
        Crystallix enemy = helper.spawn(Foom.CRYSTALLIX.get(), 4, 1, 4);
        keepStill(enemy);
        mount.defense().tick(helper.getLevel());
        helper.assertTrue(enemy.getHealth() == 14 && !mount.areHornsCharged(), "Foom attacked a neutral Crystallix");
        enemy.setTarget(mount);
        helper.runAfterDelay(10, () -> {
            mount.defense().tick(helper.getLevel());
            helper.assertTrue(enemy.getHealth() == 7 && !mount.areHornsCharged(), "Melee was not prioritized in reach");
            enemy.setPos(enemy.position().add(4, 0, 0));
            mount.defense().tick(helper.getLevel());
            helper.assertTrue(!mount.areHornsCharged(), "Horns bypassed shared melee cooldown");
            var saved = mount.saveWithoutId(new CompoundTag());
            helper.assertTrue(saved.getInt("DefenseCooldown") == 50, "Shared cooldown did not save");
            helper.runAfterDelay(44, () -> {
                mount.defense().tick(helper.getLevel());
                helper.assertTrue(mount.areHornsCharged(), "Horns did not start winding up in the final six ticks");
            });
            helper.runAfterDelay(49, () -> {
                mount.defense().tick(helper.getLevel());
                helper.assertTrue(mount.areHornsCharged() && enemy.getHealth() == 7, "Stinger released before 50 ticks");
            });
            helper.runAfterDelay(50, () -> {
                mount.defense().tick(helper.getLevel());
                var volley = helper.getLevel().getEntitiesOfClass(CrystallixShard.class,
                        mount.getBoundingBox().inflate(10), shard -> shard.getOwner() == mount);
                helper.assertTrue(!mount.areHornsCharged() && volley.size() == 5
                        && volley.stream().map(CrystallixShard::getDeltaMovement).distinct().count() == 5
                        && mount.saveWithoutId(new CompoundTag()).getInt("DefenseCooldown") == 25,
                        "Tamed guardian did not release five spread shards with a 25-tick cooldown");
                helper.succeed();
            });
        });
    }

    @GameTest(template = TEMPLATE)
    public static void tamedGuardianFollowsAndDefendsOwnerInMelee(GameTestHelper helper) {
        var level = helper.getLevel();
        var guardian = helper.spawn(Foom.BONE_GUARDIAN_FOOM.get(), 2, 1, 4);
        keepStill(guardian);
        var owner = GameTestPlayers.join(helper, GameType.SURVIVAL);
        try {
            guardian.tame(owner);
            owner.setPos(guardian.position().add(7, 0, 0));
            helper.assertTrue(new CaterpillarFollowOwner.GoalImpl(guardian).canUse(), "Guardian did not follow its owner");
            guardian.setOrderedToSit(true);
            helper.assertTrue(!new CaterpillarFollowOwner.GoalImpl(guardian).canUse(), "Sitting guardian followed its owner");
            guardian.setOrderedToSit(false);
            var zombie = helper.spawn(EntityType.ZOMBIE, 4, 1, 4);
            keepStill(zombie);
            zombie.setTarget(owner);
            guardian.defense().tick(level);
            helper.assertTrue(zombie.getHealth() < zombie.getMaxHealth() && !guardian.areHornsCharged(),
                    "Guardian did not defend its owner with a melee hit");
            helper.succeed();
        } finally {
            level.getServer().getPlayerList().remove(owner);
        }
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 60)
    public static void stingerRespectsWallsAndIgnoresOtherCreatures(GameTestHelper helper) {
        Caterpillar mount = helper.spawn(Foom.BONE_GUARDIAN_FOOM.get(), 2, 1, 4);
        keepStill(mount);
        Caterpillar ally = helper.spawn(Foom.CATERPILLAR.get(), 8, 1, 6);
        keepStill(ally);
        Crystallix enemy = helper.spawn(Foom.CRYSTALLIX.get(), 8, 1, 4);
        keepStill(enemy);
        var cow = helper.spawn(EntityType.COW, 5, 1, 4);
        keepStill(cow);
        enemy.setTarget(ally);
        for (int y = 1; y <= 6; y++) {
            for (int z = 2; z <= 6; z++) helper.setBlock(4, y, z, Blocks.STONE);
        }
        var level = helper.getLevel();
        mount.defense().tick(level);
        helper.assertTrue(!mount.areHornsCharged(), "Horns charged through an opaque wall");
        for (int y = 1; y <= 6; y++) {
            for (int z = 2; z <= 6; z++) helper.setBlock(4, y, z, Blocks.AIR);
        }
        mount.defense().tick(level);
        helper.assertTrue(mount.areHornsCharged(), "Horns did not signal charge to protect the herd");
        helper.runAfterDelay(6, () -> {
            mount.defense().tick(level);
            helper.assertTrue(!mount.areHornsCharged(), "Horns stayed charged after the shot");
        });
        helper.runAfterDelay(22, () -> {
            helper.assertTrue(enemy.getHealth() == 7 && cow.getHealth() == cow.getMaxHealth(),
                    "Defensive projectile missed or harmed a non-Crystallix");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void unarmedFoomSelectsEscapeBehavior(GameTestHelper helper) {
        Caterpillar mount = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        keepStill(mount);
        mount.setAppearance(CaterpillarVariant.FOREST, 0);
        var enemy = helper.spawn(Foom.CRYSTALLIX.get(), 6, 1, 4);
        keepStill(enemy);
        enemy.setTarget(mount);
        mount.defense().tick(helper.getLevel());
        helper.assertTrue(new CaterpillarDefense.Movement(mount).canUse()
                && enemy.getHealth() == enemy.getMaxHealth() && !mount.areHornsCharged(),
                "Unarmed foom did not select threat avoidance or tried to fight");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void guardianHasOneBodySegmentAndTwoUpgradeSlots(GameTestHelper helper) {
        BoneGuardianFoom guardian = helper.spawn(Foom.BONE_GUARDIAN_FOOM.get(), 4, 1, 4);
        keepStill(guardian);
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(guardian.position());
        helper.assertTrue(guardian.getMaxHealth() == 60 && guardian.getArmorValue() == 12 && guardian.getParts().length == 1
                && guardian.getAttributeBaseValue(Attributes.ATTACK_DAMAGE) == 7
                && Math.abs(guardian.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) - 0.154) < 1.0E-6, "Wrong guardian stats");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Foom.SATURATED_MAGIC_CRYSTAL.get(), 10));
        guardian.interact(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(!guardian.isTame() && player.getMainHandItem().getCount() == 10, "Guardian accepted tier II");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Foom.CONCENTRATED_MAGIC_CRYSTAL.get(), 64));
        for (int attempt = 0; attempt < 64 && !guardian.isTame(); attempt++) {
            guardian.interact(player, InteractionHand.MAIN_HAND);
        }
        helper.assertTrue(guardian.isTame() && guardian.isOwner(player), "Guardian did not tame with tier III");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SADDLE));
        guardian.interact(player, InteractionHand.MAIN_HAND);
        guardian.interact(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(guardian.getControllingPassenger() == player, "Guardian could not be ridden");
        helper.assertTrue(!new CaterpillarDefense.Movement(guardian).canUse()
                && !new GuardianHerd.Follow(guardian).canUse(), "Riding does not suppress AI steering");
        var equipment = guardian.equipment();
        var layout = equipment.layout();
        var menu = new EquipmentMenu(1, player.getInventory(), guardian, layout);
        helper.assertTrue(layout.segments().size() == 2 && menu.equipmentSlots().size() == 3
                && menu.equipmentSlots().stream().filter(slot -> slot.definition().editable()).count() == 2
                && menu.equipmentSlots().stream().noneMatch(slot -> slot.definition().accepts().contains(Category.CARGO))
                && !menu.clickMenuButton(player, EquipmentMenu.OPEN_CARGO_BUTTON),
                "Guardian menu did not contain exactly two upgrades and a read-only saddle");
        Address head = new Address(EquipmentLayout.HEAD, Point.LEFT);
        Address body = new Address(0, Point.LEFT);
        ItemStack cargo = new ItemStack(Foom.IRON_CARGO_MODULE.get());
        helper.assertTrue(!equipment.install(player, new Address(0, Point.TOP), cargo)
                && !equipment.install(player, body, cargo), "Guardian accepted a cargo module");
        helper.assertTrue(equipment.install(player, head, new ItemStack(FoomEconomy.WATER_WALKERS.get()))
                && equipment.install(player, body, new ItemStack(FoomEconomy.LAVA_WALKERS.get())),
                "Could not install an upgrade on both segments");
        helper.assertTrue(guardian.canStandOnFluid(Blocks.WATER.defaultBlockState().getFluidState())
                && guardian.canStandOnFluid(Blocks.LAVA.defaultBlockState().getFluidState()), "An upgrade slot did not work");

        var restored = Foom.BONE_GUARDIAN_FOOM.get().create(helper.getLevel());
        var previous = guardian.saveWithoutId(new CompoundTag());
        previous.putInt("SegmentCount", 6);
        previous.putInt("MaxSegments", 6);
        var legacyCargo = new ListTag();
        var module = new CompoundTag();
        module.putInt("Segment", 0);
        module.put("Item", cargo.save(guardian.registryAccess()));
        legacyCargo.add(module);
        previous.put("CargoModules", legacyCargo);
        restored.load(previous);
        helper.assertTrue(restored.isOwner(player) && restored.isSaddled() && restored.getSegmentCount() == 1
                && restored.getMaxSegments() == 1 && restored.getCargo(0) == null
                && restored.equipment().display(head).is(FoomEconomy.WATER_WALKERS.get())
                && restored.equipment().display(body).is(FoomEconomy.LAVA_WALKERS.get()),
                "Reload did not shorten the guardian, kept cargo or lost compatible equipment");
        player.stopRiding();
        player.setItemInHand(InteractionHand.MAIN_HAND, cargo);
        var interaction = guardian.getParts()[0].interact(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(!interaction.consumesAction() && player.getMainHandItem().is(Foom.IRON_CARGO_MODULE.get())
                && guardian.getCargo(0) == null, "Clicking the body accepted a cargo module");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 60)
    public static void guardianFiresFromItsStinger(GameTestHelper helper) {
        var guardian = helper.spawn(Foom.BONE_GUARDIAN_FOOM.get(), 2, 1, 4);
        var enemy = helper.spawn(Foom.CRYSTALLIX.get(), 8, 1, 4);
        keepStill(guardian);
        keepStill(enemy);
        var level = helper.getLevel();
        guardian.defense().tick(level);
        helper.assertTrue(guardian.areHornsCharged(), "Guardian did not charge the stinger");
        helper.runAfterDelay(6, () -> {
            var muzzle = guardian.stingerMuzzle();
            guardian.defense().tick(level);
            helper.assertTrue(muzzle.y > guardian.getEyeY() && !guardian.areHornsCharged()
                    && level.getEntitiesOfClass(CrystallixShard.class, new net.minecraft.world.phys.AABB(muzzle, muzzle).inflate(0.15),
                            shard -> shard.getOwner() == guardian && shard.isGuardianShot()).size() == 1,
                    "Projectile did not spawn at the stinger");
        });
        helper.runAfterDelay(22, () -> {
            helper.assertTrue(enemy.getHealth() == enemy.getMaxHealth() - 7, "Stinger did not deal 7 HP");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 50)
    public static void guardianStingerDefendsAgainstFlyingCrystallix(GameTestHelper helper) {
        Caterpillar mount = helper.spawn(Foom.BONE_GUARDIAN_FOOM.get(), 2, 1, 4);
        FlyingCrystallix enemy = helper.spawn(Foom.FLYING_CRYSTALLIX.get(), 8, 1, 4);
        keepStill(mount);
        keepStill(enemy);
        enemy.setTarget(mount);
        mount.defense().tick(helper.getLevel());
        helper.assertTrue(mount.areHornsCharged(), "Foom did not recognize the flying Crystallix as a threat");
        helper.runAfterDelay(6, () -> {
            mount.defense().tick(helper.getLevel());
            helper.runAfterDelay(20, () -> {
                helper.assertTrue(!enemy.isAlive() && !mount.areHornsCharged(),
                        "The stinger did not hit the flying Crystallix");
                helper.succeed();
            });
        });
    }

    @GameTest(template = TEMPLATE)
    public static void wildGuardianSpawnsByAndDefendsHerd(GameTestHelper helper) {
        var level = helper.getLevel();
        buildGuardianPlatform(helper, Blocks.GRASS_BLOCK);
        Caterpillar leader = helper.spawn(Foom.CATERPILLAR.get(), 4, 10, 4);
        keepStill(leader);
        helper.assertTrue(spawnGuardianInDaylight(leader, level), "No valid guardian position found by the herd");
        var guardians = level.getEntitiesOfClass(BoneGuardianFoom.class, leader.getBoundingBox().inflate(16),
                candidate -> candidate.leader() == leader);
        helper.assertTrue(guardians.size() == 1, "The herd did not spawn exactly one guardian");
        var guardian = guardians.getFirst();
        guardian.setCoat(BoneGuardianFoom.Coat.SLATE);
        var saved = guardian.saveWithoutId(new CompoundTag());
        helper.assertTrue(saved.hasUUID("HerdLeader") && !saved.hasUUID("HerdPartner") && !saved.getBoolean("GuardianPending"),
                "The single guardian has invalid herd links");
        var restored = Foom.BONE_GUARDIAN_FOOM.get().create(level);
        restored.load(saved);
        helper.assertTrue(restored.getCoat() == BoneGuardianFoom.Coat.SLATE && restored.leader() == leader,
                "Guardian coloration or herd link was lost on reload");
        var clientCopy = Foom.BONE_GUARDIAN_FOOM.get().create(level);
        clientCopy.getEntityData().assignValues(guardian.getEntityData().getNonDefaultValues());
        helper.assertTrue(clientCopy.getCoat() == BoneGuardianFoom.Coat.SLATE, "Slate coat was not synchronized");
        saved.remove("GuardianCoat");
        restored.load(saved);
        helper.assertTrue(restored.getCoat() == BoneGuardianFoom.Coat.ASH, "A pre-coat save did not use the default appearance");
        helper.assertTrue(!spawnGuardianInDaylight(leader, level), "The herd produced a second guardian");
        helper.assertTrue(guardian.getSegmentCount() == 1, "Wrong wild guardian segment count");
        keepStill(guardian);
        var enemy = helper.spawn(Foom.CRYSTALLIX.get(), 4, 10, 4);
        keepStill(enemy);
        Vec3 towardLeader = leader.position().subtract(guardian.position()).multiply(1, 0, 1).normalize();
        enemy.setPos(guardian.position().add(towardLeader.scale(2.55)));
        enemy.setTarget(leader);
        guardian.defense().tick(level);
        int cooldown = guardian.saveWithoutId(new CompoundTag()).getInt("DefenseCooldown");
        helper.assertTrue(enemy.getHealth() == enemy.getMaxHealth() - 7 && cooldown == 50,
                "Wild guardian strike left target at " + enemy.getHealth() + " HP and cooldown at " + cooldown);
        enemy.discard();
        guardian.setPos(leader.position().add(8, 0, 0));
        helper.assertTrue(!new CaterpillarDefense.Movement(guardian).canUse() && new GuardianHerd.Follow(guardian).canUse(),
                "Guardian could not resume following the herd after combat");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void guardianRequiresAnUnobstructedPosition(GameTestHelper helper) {
        buildGuardianPlatform(helper, Blocks.STONE);
        helper.setBlock(4, 9, 10, Blocks.GRASS_BLOCK);
        helper.setBlock(4, 11, 10, Blocks.STONE);
        var leader = helper.spawn(Foom.CATERPILLAR.get(), 4, 10, 4);
        keepStill(leader);
        helper.assertTrue(!spawnGuardianInDaylight(leader, helper.getLevel())
                && helper.getLevel().getEntitiesOfClass(BoneGuardianFoom.class, leader.getBoundingBox().inflate(16)).isEmpty(),
                "A restricted site let a guardian spawn inside blocks");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void guardianSpawnEggProducesOnlyOneGuardian(GameTestHelper helper) {
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var floor = helper.absolutePos(new net.minecraft.core.BlockPos(4, 0, 4));
        helper.setBlock(4, 0, 4, Blocks.GRASS_BLOCK);
        var egg = new ItemStack(Foom.BONE_GUARDIAN_FOOM_SPAWN_EGG.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, egg);
        var hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atBottomCenterOf(floor.above()),
                net.minecraft.core.Direction.UP, floor, false);
        helper.assertTrue(egg.useOn(new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND,
                hit)).consumesAction(), "Spawn egg went unused");
        helper.runAfterDelay(4, () -> {
            var center = Vec3.atBottomCenterOf(floor.above());
            var spawned = helper.getLevel().getEntitiesOfClass(BoneGuardianFoom.class,
                    new net.minecraft.world.phys.AABB(center, center).inflate(4));
            helper.assertTrue(spawned.size() == 1, "The spawn egg did not produce exactly one guardian near the click");
            var guardian = spawned.getFirst();
            var saved = guardian.saveWithoutId(new CompoundTag());
            helper.assertTrue(!saved.hasUUID("HerdPartner") && !saved.getBoolean("GuardianPending"),
                    "A manually spawned guardian formed a pair");
            helper.succeed();
        });
    }

    private static void keepStill(Mob mob) {
        mob.setNoAi(true);
        mob.setNoGravity(true);
    }

    private static boolean spawnGuardianInDaylight(Caterpillar leader, net.minecraft.server.level.ServerLevel level) {
        long previousTime = level.getDayTime();
        try {
            level.setDayTime(6000);
            level.updateSkyBrightness();
            return GuardianHerd.spawnNear(leader, level);
        } finally {
            level.setDayTime(previousTime);
            level.updateSkyBrightness();
        }
    }

    private static void buildGuardianPlatform(GameTestHelper helper, net.minecraft.world.level.block.Block floor) {
        for (int x = -3; x <= 12; x++) {
            for (int z = -3; z <= 12; z++) {
                helper.setBlock(x, 9, z, floor);
                for (int y = 10; y <= 12; y++) helper.setBlock(x, y, z, Blocks.AIR);
            }
        }
    }
}
