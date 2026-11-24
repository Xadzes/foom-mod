package com.foom.entity;

import com.foom.item.FoomUpgradeItem.Upgrade;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

final class CaterpillarTraversalUpgrades {
    private static final double GLIDE_DESCENT = -0.16;
    private static final double FLIGHT_VERTICAL_SPEED = 0.22;

    private CaterpillarTraversalUpgrades() {}

    static boolean supportsFluid(Caterpillar mount, FluidState fluid) {
        return fluid.is(FluidTags.WATER) && mount.equipment().hasUpgrade(Upgrade.WATER_WALKERS)
                || fluid.is(FluidTags.LAVA) && mount.equipment().hasUpgrade(Upgrade.LAVA_WALKERS);
    }

    static boolean mountedFlight(Caterpillar mount) {
        return mount.getControllingPassenger() instanceof Player
                && (CaterpillarFlight.eligible(mount) || mount.equipment().hasUpgrade(Upgrade.ICARUS_WINGS));
    }

    static boolean fly(Caterpillar mount, Vec3 input) {
        if (!mountedFlight(mount) || mount.abilities().springMotion()) {
            return false;
        }
        var rider = mount.getControllingPassenger();
        if (CaterpillarFlight.eligible(mount)) return CaterpillarFlight.ridden(mount, rider, input);
        if (mount.isControlledByLocalInstance()) {
            float yaw = rider.getYRot() * Mth.DEG_TO_RAD;
            float pitch = rider.getXRot() * Mth.DEG_TO_RAD;
            Vec3 horizontal = new Vec3(input.x, 0.0, input.z).yRot(-yaw).scale(CaterpillarStats.equippedFlightSpeed());
            double rise = -Mth.sin(pitch) * input.z * FLIGHT_VERTICAL_SPEED;
            mount.setDeltaMovement(Vec3.ZERO);
            mount.move(MoverType.SELF, horizontal.add(0.0, rise, 0.0));
        }
        mount.resetFallDistance();
        mount.calculateEntityAnimation(false);
        return true;
    }

    static void glide(Caterpillar mount, Vec3 input) {
        if (mount.getControllingPassenger() != null && mount.isControlledByLocalInstance() && !mount.onGround()
                && !mount.isInLiquid() && input.z > 0.0 && mount.equipment().hasUpgrade(Upgrade.FEATHER_GLIDER)) {
            Vec3 motion = mount.getDeltaMovement();
            if (motion.y < GLIDE_DESCENT) {
                mount.setDeltaMovement(motion.x, GLIDE_DESCENT, motion.z);
            }
        }
    }

    static void floatInSupportedFluid(Caterpillar mount) {
        if (!mount.isInLiquid() || !mount.isControlledByLocalInstance()) {
            return;
        }
        var pos = mount.blockPosition();
        var level = mount.level();
        FluidState fluid = level.getFluidState(pos);
        if (!supportsFluid(mount, fluid)) {
            return;
        }
        if (!level.getFluidState(pos.above()).getType().isSame(fluid.getType())
                && CollisionContext.of(mount).isAbove(LiquidBlock.STABLE_SHAPE, pos, true)) {
            mount.setOnGround(true);
            return;
        }
        Vec3 motion = mount.getDeltaMovement();
        mount.setDeltaMovement(motion.x, Math.max(motion.y, 0.06), motion.z);
    }
}
