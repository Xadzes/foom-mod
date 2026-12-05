package com.foom.client;

import com.foom.entity.Caterpillar;
import com.foom.equipment.TurretWeapon;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Render transforms fitted around the existing head, segment and weapon frames. */
final class PolygonEquipmentFit {
    private static final float UNIT = PolygonSocket.UNIT;
    private static final float STRAP_HINGE_Y = 9 * UNIT;
    static final Vec3 SOURCE_SEAT = new Vec3(0, 15.15F * UNIT, -3.65F * UNIT);

    private PolygonEquipmentFit() {}

    static Vec3 displayedRiderOffset(Caterpillar mount, float partialTick) {
        var passenger = mount.getFirstPassenger();
        if (passenger == null) return null;
        var offset = mount.getPassengerRidingPosition(passenger).subtract(mount.position());
        return offset.yRot(Mth.wrapDegrees(mount.getYRot() - Mth.rotLerp(partialTick, mount.yRotO, mount.getYRot()))
                * Mth.DEG_TO_RAD);
    }

    static Matrix4f saddle(Matrix4f headFrame, Vec3 passengerOffset) {
        // Keep the seat surface at the original passenger anchor and narrow the wrapping straps.
        var fit = new Matrix4f().translation(0, -0.15F * UNIT, (-3.84F + 3.65F * 0.95F) * UNIT).scale(0.92F, 1, 0.95F);
        if (passengerOffset == null) return fit;
        var target = new Matrix4f(headFrame).invert().transformPosition((float) passengerOffset.x,
                (float) passengerOffset.y, (float) passengerOffset.z, new Vector3f());
        var seat = fit.transformPosition(0, (float) SOURCE_SEAT.y, (float) SOURCE_SEAT.z, new Vector3f());
        var correction = target.sub(seat).div(seat.y - STRAP_HINGE_Y);
        // The pad follows the rider while the strap and buckle height remains fixed on the skull.
        float rise = Math.max(-0.75F, correction.y);
        return new Matrix4f().m10(correction.x).m11(1 + rise).m12(correction.z)
                .m30(-correction.x * STRAP_HINGE_Y).m31(-rise * STRAP_HINGE_Y).m32(-correction.z * STRAP_HINGE_Y).mul(fit);
    }

    static void cargo(PoseStack poses) {
        PolygonSocket.SEGMENT_TOP.translate(poses, 1);
        poses.translate(0, 0.18F * UNIT, 0);
        poses.scale(0.91F, 1, 0.96F);
    }

    static void side(PoseStack poses, int side) {
        PolygonSocket.SIDE.translate(poses, side);
        poses.mulPose(Axis.YP.rotationDegrees(side * 90F));
    }

    static Matrix4f foundation(TurretWeapon weapon, float collar) {
        float drop = 1.45F;
        float width = switch (weapon) {
            case CRYSTAL, WATER -> 0.72F;
            case FIRE -> 0.55F;
            case EARTH -> 0.79F;
        };
        float length = switch (weapon) {
            case CRYSTAL, WATER -> 0.88F;
            case FIRE -> 0.75F;
            case EARTH -> 0.95F;
        };
        // Feet reach the shell. The collar remains at the same height as the unmodified gun rig.
        float height = collar > 0 ? (collar + drop) / collar : 1;
        return new Matrix4f().translation(0, -drop * UNIT, 0).scale(width, height, length);
    }
}
