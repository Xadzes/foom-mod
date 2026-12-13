package com.foom.entity;

import com.foom.equipment.TurretWeapon;
import com.foom.model.AttachmentPose;
import com.foom.model.FoomEquipmentAnchors;
import com.foom.model.TurretRig;
import java.util.EnumMap;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Server-authoritative rig backed by the model resources shipped with the mod. */
record TurretGeometryData(Vec3 origin, Vec3 socket, Matrix4f frame, Matrix4f inverse, TurretRig rig) {
    private static final EnumMap<TurretWeapon, TurretRig> RIGS = new EnumMap<>(TurretWeapon.class);
    static {
        for (TurretWeapon weapon : TurretWeapon.values()) {
            RIGS.put(weapon, new TurretRig(AttachmentPose.packaged("anatomy/" + weapon.model + ".json")
                    .getAsJsonObject("root")));
        }
    }
    static TurretGeometryData mounted(Caterpillar mount, int segment, CaterpillarMotion motion) {
        return mounted(mount, segment, motion, TurretWeapon.CRYSTAL);
    }

    static TurretGeometryData mounted(Caterpillar mount, int segment, CaterpillarMotion motion, TurretWeapon weapon) {
        var anchor = FoomEquipmentAnchors.dorsal();
        var body = CaterpillarSegmentPose.sample(mount, segment, 1.0F, FoomEquipmentAnchors.segmentPivot(), motion);
        Matrix4f segmentFrame = body.localToOrigin();
        Vec3 socket = body.origin().add(TurretRig.point(segmentFrame, anchor.pivot()));
        TurretRig rig = RIGS.get(weapon);
        Matrix4f frame = segmentFrame.mul(rig.mountFrame(anchor));
        return new TurretGeometryData(body.origin(), socket, frame, new Matrix4f(frame).invert(), rig);
    }

    TurretRig.ShotPose shot(float yaw, float pitch) {
        var local = rig.shotPose(frame, yaw, pitch);
        return new TurretRig.ShotPose(local.muzzles().stream().map(origin::add).toList(), local.forward());
    }

    Vec3 targetDirection(Vec3 from, Vec3 to) {
        return TurretRig.direction(inverse, to.subtract(from)).normalize();
    }

}
