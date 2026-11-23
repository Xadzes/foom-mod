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
    public static void spikesOnlyDefendAndShareCooldownWithHorns(GameTestHelper helper) {
        Caterpillar mount = helper.spawn(Foom.CATERPILLAR.get(), 2, 1, 4);
        keepStill(mount);
        int traits = CaterpillarVisualTrait.SIDE_SPIKES.bit() | CaterpillarVisualTrait.CRYSTAL_HORNS.bit();
        mount.setAppearance(CaterpillarVariant.ECLIPSE, traits);
        Crystallix enemy = helper.spawn(Foom.CRYSTALLIX.get(), 4, 1, 4);
        keepStill(enemy);
        mount.defense().tick(helper.getLevel());
        helper.assertTrue(enemy.getHealth() == 14 && !mount.areHornsCharged(), "Foom attacked a neutral Crystallix");
        enemy.setTarget(mount);
        helper.runAfterDelay(10, () -> {
            mount.defense().tick(helper.getLevel());
            helper.assertTrue(enemy.getHealth() == 11 && !mount.areHornsCharged(), "Melee was not prioritized in reach");
            enemy.setPos(enemy.position().add(4, 0, 0));
            mount.defense().tick(helper.getLevel());
            helper.assertTrue(!mount.areHornsCharged(), "Horns bypassed shared melee cooldown");
            var saved = mount.saveWithoutId(new CompoundTag());
            helper.assertTrue(saved.getInt("DefenseCooldown") == 40, "Shared cooldown did not save");
            helper.runAfterDelay(34, () -> {
                mount.defense().tick(helper.getLevel());
                helper.assertTrue(mount.areHornsCharged(), "Horns did not start winding up in the final six ticks");
            });
            helper.runAfterDelay(39, () -> {
                mount.defense().tick(helper.getLevel());
                helper.assertTrue(mount.areHornsCharged() && enemy.getHealth() == 11, "Horns released before 40 ticks");
            });
            helper.runAfterDelay(40, () -> {
                mount.defense().tick(helper.getLevel());
                helper.assertTrue(!mount.areHornsCharged() && mount.saveWithoutId(new CompoundTag()).getInt("DefenseCooldown") == 40,
                        "Horns did not release after 40 ticks");
                helper.succeed();
            });
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 60)
    public static void hornsRespectWallsAndIgnoreOtherCreatures(GameTestHelper helper) {
        Caterpillar mount = helper.spawn(Foom.CATERPILLAR.get(), 1, 1, 4);
        keepStill(mount);
        mount.setAppearance(CaterpillarVariant.AZURE, CaterpillarVisualTrait.CRYSTAL_HORNS.bit());
        Caterpillar ally = helper.spawn(Foom.CATERPILLAR.get(), 8, 1, 6);
        keepStill(ally);
        Crystallix enemy = helper.spawn(Foom.CRYSTALLIX.get(), 8, 1, 4);
        keepStill(enemy);
        var cow = helper.spawn(EntityType.COW, 5, 1, 4);
        keepStill(cow);
        enemy.setTarget(ally);
        helper.setBlock(4, 1, 4, Blocks.STONE);
        helper.setBlock(4, 2, 4, Blocks.STONE);
        var level = helper.getLevel();
        mount.defense().tick(level);
        helper.assertTrue(!mount.areHornsCharged(), "Horns charged through an opaque wall");
        helper.setBlock(4, 1, 4, Blocks.AIR);
        helper.setBlock(4, 2, 4, Blocks.AIR);
        mount.defense().tick(level);
        helper.assertTrue(mount.areHornsCharged(), "Horns did not signal charge to protect the herd");
        helper.runAfterDelay(6, () -> {
            mount.defense().tick(level);
            helper.assertTrue(!mount.areHornsCharged(), "Horns stayed charged after the shot");
        });
        helper.runAfterDelay(22, () -> {
            helper.assertTrue(enemy.getHealth() == 11 && cow.getHealth() == cow.getMaxHealth(),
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
                            shard -> shard.getOwner() == guardian).size() == 1,
                    "Projectile did not spawn at the stinger");
        });
        helper.runAfterDelay(22, () -> {
            helper.assertTrue(enemy.getHealth() == enemy.getMaxHealth() - 7, "Stinger did not deal 7 HP");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 50)
    public static void foomHornsDefendAgainstFlyingCrystallix(GameTestHelper helper) {
        Caterpillar mount = helper.spawn(Foom.CATERPILLAR.get(), 1, 1, 4);
        FlyingCrystallix enemy = helper.spawn(Foom.FLYING_CRYSTALLIX.get(), 8, 1, 4);
        keepStill(mount);
        keepStill(enemy);
        mount.setAppearance(CaterpillarVariant.AZURE, CaterpillarVisualTrait.CRYSTAL_HORNS.bit());
        enemy.setTarget(mount);
        mount.defense().tick(helper.getLevel());
        helper.assertTrue(mount.areHornsCharged(), "Foom did not recognize the flying Crystallix as a threat");
        helper.runAfterDelay(6, () -> {
            mount.defense().tick(helper.getLevel());
            helper.runAfterDelay(20, () -> {
                helper.assertTrue(enemy.getHealth() == 1.0F && !mount.areHornsCharged(),
                        "Foom's horns did not hit the flying Crystallix");
                helper.succeed();
            });
        });
    }

    @GameTest(template = TEMPLATE)
    public static void wildGuardianSpawnsByAndDefendsHerd(GameTestHelper helper) {
        var level = helper.getLevel();
        for (int x = -3; x <= 12; x++) {
            for (int z = -3; z <= 12; z++) {
                helper.setBlock(x, 0, z, Blocks.GRASS_BLOCK);
            }
        }
        Caterpillar leader = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        keepStill(leader);
        helper.assertTrue(GuardianHerd.spawnNear(leader, level), "No valid guardian position found by the herd");
        var guardian = level.getEntitiesOfClass(BoneGuardianFoom.class, leader.getBoundingBox().inflate(8))
                .stream().filter(candidate -> candidate.leader() == leader).findFirst().orElseThrow();
        helper.assertTrue(guardian.getSegmentCount() == 1, "Wrong wild guardian segment count");
        keepStill(guardian);
        var enemy = helper.spawn(Foom.CRYSTALLIX.get(), 4, 1, 4);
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

    private static void keepStill(Mob mob) {
        mob.setNoAi(true);
        mob.setNoGravity(true);
    }
}
