package com.foom.entity;

import com.foom.equipment.TurretWeapon;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

public final class CaravanMountFixture {
    public static BanditRider bandit(ServerLevel level, BlockPos site) {
        return BanditRaids.spawn(level, site, 0, TurretWeapon.CRYSTAL);
    }

    public static void acquireCaravan(ServerLevel level, BanditRider bandit) {
        bandit.pursue(level, (Caterpillar) bandit.getVehicle());
    }

    public static boolean canFireAt(Caterpillar mount, net.minecraft.world.entity.LivingEntity target) {
        return CaterpillarTargets.turretHostile(mount, target);
    }
    public static void standardize(Caterpillar mount) {
        mount.setGenome(CaterpillarGenome.DEFAULT);
        mount.setSegmentCounts(3, 3);
        mount.setHealth(mount.getMaxHealth());
    }

    private CaravanMountFixture() {}
}
