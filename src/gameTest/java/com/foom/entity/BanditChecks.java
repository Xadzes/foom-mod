package com.foom.entity;

import com.foom.Foom;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Point;
import com.foom.equipment.TurretWeapon;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BanditChecks {
    private static final String RANGE = "elemental_turret_range";

    @GameTest(template = RANGE, timeoutTicks = 200)
    public static void npcOperatesCrystalTurret(GameTestHelper helper) { checkShot(helper, TurretWeapon.CRYSTAL); }

    @GameTest(template = RANGE, timeoutTicks = 200)
    public static void npcOperatesFireTurret(GameTestHelper helper) { checkShot(helper, TurretWeapon.FIRE); }

    @GameTest(template = RANGE, timeoutTicks = 200)
    public static void npcOperatesWaterTurret(GameTestHelper helper) { checkShot(helper, TurretWeapon.WATER); }

    private static void checkShot(GameTestHelper helper, TurretWeapon weapon) {
        var level = helper.getLevel();
        var site = helper.absolutePos(new BlockPos(10, 1, 10));
        var player = GameTestPlayers.join(helper, GameType.SURVIVAL);
        player.setPos(site.getX() + 4.5, site.getY(), site.getZ() + 0.5);
        helper.runAfterDelay(64, () -> verifyShot(helper, weapon, site, player));
    }

    private static void verifyShot(GameTestHelper helper, TurretWeapon weapon, BlockPos site,
                                   net.minecraft.server.level.ServerPlayer player) {
        var level = helper.getLevel();
        var rider = BanditRaids.spawn(level, site, 0, weapon);
        helper.assertTrue(rider != null && rider.getVehicle() instanceof Caterpillar, "Bandit failed to mount");
        var mount = (Caterpillar) rider.getVehicle();
        var address = matchingSlot(mount, weapon);
        helper.assertTrue(address != null && mount.getControllingPassenger() == rider
                && mount.getSegmentCount() == 3, "Incorrect mounted bandit equipment");
        int energy = mount.equipment().turretEnergy(address);
        var aim = TurretGeometryData.mounted(mount, address.segment(), CaterpillarMotion.sample(mount, 1), weapon).shot(0, 0);
        var position = aim.center().add(aim.forward().scale(5));
        player.setPos(position.x, Math.max(site.getY(), position.y - player.getBbHeight() / 2), position.z);
        helper.succeedWhen(() -> {
            helper.assertTrue(rider.getTarget() == player, "The rider has not acquired the player");
            helper.assertTrue(mount.equipment().turretEnergy(address) <= energy - weapon.cost,
                    "The NPC weapon has not paid for a shot: " + mount.equipment().turretVisual(address));
            helper.assertTrue(player.getHealth() < player.getMaxHealth(), "The shot has not hit the player");
            player.setPos(mount.position().add(0, 64, 0));
            rider.pursue(level, mount);
            helper.assertTrue(rider.getTarget() == null && !rider.canOperateFoomWeapons(mount),
                    "The NPC still pursues a target beyond its range");
            mount.kill();
            helper.assertTrue(rider.isRemoved(), "A defeated mount left its bandit active");
            level.getServer().getPlayerList().remove(player);
        });
    }

    @GameTest(template = RANGE)
    public static void banditsAreAlliedAndOnePatrolCannotDropEquipmentTwice(GameTestHelper helper) {
        var level = helper.getLevel();
        var site = helper.absolutePos(new BlockPos(9, 1, 9));
        var leader = BanditRaids.spawn(level, site, 2, TurretWeapon.CRYSTAL);
        var escort = BanditRaids.spawn(level, site.offset(5, 0, 0), 0, TurretWeapon.WATER);
        helper.assertTrue(leader != null && escort != null, "Bandit pairs could not spawn");
        var mount = (Caterpillar) leader.getVehicle();
        var other = (Caterpillar) escort.getVehicle();
        helper.assertTrue(!CaterpillarTargets.hostile(mount, escort) && !CaterpillarTargets.turretHostile(mount, other),
                "Bandits can target allies");
        long loadedWeapons = java.util.stream.IntStream.range(0, mount.getSegmentCount())
                .filter(segment -> TurretWeapon.of(mount.equipment().display(new Address(segment, Point.TOP)).getItem()) != null)
                .count();
        helper.assertTrue(loadedWeapons >= 2 && loadedWeapons <= mount.getSegmentCount(), "Chief has an invalid loadout");
        leader.kill();
        helper.assertTrue(mount.isRemoved(), "A defeated bandit left its mount active");
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(site).inflate(3));
        helper.assertTrue(drops.stream().filter(drop -> TurretWeapon.of(drop.getItem().getItem()) != null).count() <= 1,
                "The rider and mount yielded multiple equipped turrets");
        other.kill();
        helper.succeed();
    }

    private static Address matchingSlot(Caterpillar mount, TurretWeapon weapon) {
        for (int segment = 0; segment < mount.getSegmentCount(); segment++) {
            var address = new Address(segment, Point.TOP);
            if (TurretWeapon.of(mount.equipment().display(address).getItem()) == weapon) return address;
        }
        return null;
    }
}
