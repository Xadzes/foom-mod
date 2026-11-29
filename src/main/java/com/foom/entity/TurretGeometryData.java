package com.foom.entity;

import com.google.gson.JsonObject;
import com.foom.model.AttachmentPose;
import com.foom.model.TurretRig;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Server-authoritative rig backed by the model resources shipped with the mod. */
record TurretGeometryData(Vec3 origin, Vec3 socket, Matrix4f frame, Matrix4f inverse) {
    private static final TurretRig RIG = new TurretRig(AttachmentPose.packaged("anatomy/turret.json").getAsJsonObject("root"));
    private static final JsonObject SEGMENT = AttachmentPose.packaged("anatomy/land.json").getAsJsonObject("segment");
    private static final AttachmentPose DORSAL_ANCHOR = AttachmentPose.read(SEGMENT.getAsJsonObject("dorsal_anchor"));
    private static final Vec3 SEGMENT_PIVOT = AttachmentPose.read(SEGMENT.getAsJsonObject("segment_front")).pivot()
            .lerp(AttachmentPose.read(SEGMENT.getAsJsonObject("segment_back")).pivot(), 0.5);

    static TurretGeometryData mounted(Caterpillar mount, int segment, CaterpillarMotion motion) {
        var body = CaterpillarSegmentPose.sample(mount, segment, 1.0F, SEGMENT_PIVOT, motion);
        Matrix4f segmentFrame = body.localToOrigin();
        Vec3 socket = body.origin().add(TurretRig.point(segmentFrame, DORSAL_ANCHOR.pivot()));
        Matrix4f frame = segmentFrame.mul(RIG.mountFrame(DORSAL_ANCHOR));
        return new TurretGeometryData(body.origin(), socket, frame, new Matrix4f(frame).invert());
    }

    TurretRig.ShotPose shot(float yaw, float pitch) {
        var local = RIG.shotPose(frame, yaw, pitch);
        return new TurretRig.ShotPose(local.muzzles().stream().map(origin::add).toList(), local.forward());
    }

    Vec3 targetDirection(Vec3 from, Vec3 to) {
        return TurretRig.direction(inverse, to.subtract(from)).normalize();
    }

}
