package com.foom.model;

import com.google.gson.JsonObject;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The crystal turret's binding paths and aim channels. Both logical sides use degrees for aim. */
public final class TurretRig {
    private static final float MOUNT_SCALE = 0.90F;
    private static final Vec3 FORWARD = new Vec3(0, 0, -1);
    private final List<List<AttachmentPose>> muzzles;
    private final Matrix4f inverseMount;

    public TurretRig(JsonObject root) {
        var head = root.getAsJsonObject("children").getAsJsonObject("rotating_base")
                .getAsJsonObject("children").getAsJsonObject("head").getAsJsonObject("children");
        muzzles = head.has("barrel_left")
                ? List.of(muzzlePath(root, "left"), muzzlePath(root, "right"), muzzlePath(root, "center"))
                : List.of(muzzlePath(root, "center"));
        inverseMount = new Matrix4f();
        for (AttachmentPose part : AttachmentPose.path(root, "turret_anchor")) part.appendTo(inverseMount);
        inverseMount.invert();
    }

    private static List<AttachmentPose> muzzlePath(JsonObject root, String side) {
        return AttachmentPose.path(root, "rotating_base", "head", "barrel_" + side, "muzzle_" + side);
    }

    public Matrix4f mountFrame(AttachmentPose socket) {
        return socket.appendTo(new Matrix4f()).rotateY(Mth.PI).scale(MOUNT_SCALE).mul(inverseMount);
    }

    public static float aimAngle(float restRadians, float aimDegrees) {
        return restRadians + aimDegrees * Mth.DEG_TO_RAD;
    }

    public ShotPose shotPose(Matrix4f mountFrame, float yaw, float pitch) {
        List<AttachmentPose> center = muzzles.getLast();
        Matrix4f head = center.getFirst().appendTo(new Matrix4f(mountFrame));
        AttachmentPose base = center.get(1);
        AttachmentPose gun = center.get(2);
        new AttachmentPose(base.pivot(), base.x(), aimAngle(base.y(), yaw), base.z(), base.scale()).appendTo(head);
        new AttachmentPose(gun.pivot(), aimAngle(gun.x(), pitch), gun.y(), gun.z(), gun.scale()).appendTo(head);
        List<Vec3> points = muzzles.stream().map(path -> {
            Matrix4f emitter = path.get(3).appendTo(new Matrix4f(head));
            path.get(4).appendTo(emitter);
            return point(emitter, Vec3.ZERO);
        }).toList();
        return new ShotPose(points, direction(head, FORWARD).normalize());
    }

    public static Vec3 point(Matrix4f frame, Vec3 point) {
        return vec(frame.transformPosition((float) point.x, (float) point.y, (float) point.z, new Vector3f()));
    }

    public static Vec3 direction(Matrix4f frame, Vec3 direction) {
        return vec(frame.transformDirection((float) direction.x, (float) direction.y, (float) direction.z, new Vector3f()));
    }

    private static Vec3 vec(Vector3f vector) {
        return new Vec3(vector.x, vector.y, vector.z);
    }

    public record ShotPose(List<Vec3> muzzles, Vec3 forward) {
        public Vec3 center() {
            Vec3 sum = Vec3.ZERO;
            for (Vec3 muzzle : muzzles) sum = sum.add(muzzle);
            return sum.scale(1.0 / muzzles.size());
        }
    }
}
