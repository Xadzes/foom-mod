package com.foom.entity;

import com.foom.Foom;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Point;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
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
    public static void guardianStatsTamingAndSixthModuleSurviveReload(GameTestHelper helper) {
        BoneGuardianFoom guardian = helper.spawn(Foom.BONE_GUARDIAN_FOOM.get(), 4, 1, 4);
        keepStill(guardian);
        guardian.setSegmentCounts(6, 6);
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(guardian.position());
        helper.assertTrue(guardian.getMaxHealth() == 60 && guardian.getArmorValue() == 12 && guardian.getParts().length == 6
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
        helper.assertTrue(guardian.equipment().install(player, new Address(5, Point.TOP), new ItemStack(Foom.IRON_CARGO_MODULE.get())),
                "Sixth segment rejected a cargo module");
        guardian.getCargo(5).setItem(15, new ItemStack(Items.DIAMOND, 2));

        var restored = Foom.BONE_GUARDIAN_FOOM.get().create(helper.getLevel());
        restored.load(guardian.saveWithoutId(new CompoundTag()));
        helper.assertTrue(restored.isOwner(player) && restored.isSaddled() && restored.getSegmentCount() == 6
                && restored.getCargo(5).getItem(15).getCount() == 2, "Reload lost guardian ownership, saddle or cargo");
        helper.succeed();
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
        helper.assertTrue(guardian.getSegmentCount() >= 5 && guardian.getSegmentCount() <= 6, "Wrong wild guardian segment count");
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
