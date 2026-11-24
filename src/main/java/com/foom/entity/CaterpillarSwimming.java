package com.foom.entity;

import com.foom.item.FoomUpgradeItem.Upgrade;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

final class CaterpillarSwimming {
    private CaterpillarSwimming() {}

    static boolean wantsWaterTravel(Caterpillar mount, Player rider) {
        return !mount.equipment().hasUpgrade(Upgrade.WATER_WALKERS)
                || mount.isEyeInFluid(FluidTags.WATER) || rider.zza > 0 && rider.getXRot() > 12;
    }

    static Vec3 input(Player rider, double strafe, double forward) {
        float pitch = Mth.clamp(rider.getXRot(), -70, 70) * Mth.DEG_TO_RAD;
        return new Vec3(strafe, -Mth.sin(pitch) * forward, Mth.cos(pitch) * forward);
    }
}
