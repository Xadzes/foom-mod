package com.foom.entity;

import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** A server AI supplies a destination. The mount remains responsible for all movement. */
public interface NpcFoomRider {
    // Both NPC types have vanilla AI disabled. Replicate head yaw through the normal entity tracker.
    static void faceRoute(LivingEntity rider, @Nullable LivingEntity focus) {
        if (rider.level().isClientSide || !(rider.getVehicle() instanceof Caterpillar mount)) return;
        float heading = mount.yBodyRot;
        float yaw = heading, pitch = 0;
        if (focus != null && focus.isAlive() && focus.level() == mount.level()) {
            Vec3 delta = focus.getEyePosition().subtract(rider.getEyePosition());
            float target = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
            yaw += Mth.clamp(Mth.wrapDegrees(target-heading), -65F, 65F);
            pitch = Mth.clamp((float) -Math.toDegrees(Math.atan2(delta.y,delta.horizontalDistance())), -35F, 35F);
        }
        rider.setYRot(Mth.approachDegrees(rider.getYRot(), heading, 18));
        rider.setYBodyRot(rider.getYRot());
        rider.setYHeadRot(Mth.approachDegrees(rider.getYHeadRot(), yaw, 15));
        rider.setXRot(Mth.approachDegrees(rider.getXRot(), pitch, 8));
    }

    boolean canControlFoom(Caterpillar mount);

    default boolean canOperateFoomWeapons(Caterpillar mount) { return false; }

    @Nullable
    Vec3 foomWaypoint(Caterpillar mount);
}
