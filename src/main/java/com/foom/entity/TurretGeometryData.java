package com.foom.entity;

import com.foom.equipment.TurretWeapon;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Point;
import com.foom.model.AttachmentPose;
import com.foom.model.FoomEquipmentAnchors;
import com.foom.model.TurretRig;
import java.util.EnumMap;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Server-authoritative rig backed by the model resources shipped with the mod. */
record TurretGeometryData(Point point, Vec3 origin, Vec3 socket, Matrix4f frame, Matrix4f inverse, TurretRig rig) {
    private static final EnumMap<TurretWeapon, TurretRig> RIGS = new EnumMap<>(TurretWeapon.class);
    static {
        for (TurretWeapon weapon : TurretWeapon.values()) {
            RIGS.put(weapon, new TurretRig(AttachmentPose.packaged("anatomy/" + weapon.geometry() + ".json")
                    .getAsJsonObject("root")));
        }
    }
    static TurretGeometryData mounted(Caterpillar mount, Address address, CaterpillarMotion motion, TurretWeapon weapon) {
        var anchor = FoomEquipmentAnchors.weapon(address.point());
        var body = CaterpillarSegmentPose.sample(mount, address.segment(), 1.0F, FoomEquipmentAnchors.segmentPivot(), motion);
        Matrix4f segmentFrame = body.localToOrigin();
        Vec3 socket = body.origin().add(TurretRig.point(segmentFrame, anchor.pivot()));
        TurretRig rig = RIGS.get(weapon);
        Matrix4f frame = segmentFrame.mul(rig.mountFrame(anchor));
        return new TurretGeometryData(address.point(), body.origin(), socket, frame, new Matrix4f(frame).invert(), rig);
    }

    TurretRig.ShotPose shot(float yaw, float pitch) {
        var local = rig.shotPose(frame, yaw, pitch);
        return new TurretRig.ShotPose(local.muzzles().stream().map(origin::add).toList(), local.forward());
    }

    float limitYaw(float yaw) {
        return point == Point.CENTER ? yaw : net.minecraft.util.Mth.clamp(yaw, -85F, 85F);
    }

    boolean covers(Vec3 target) {
        Vec3 local = targetDirection(socket, target);
        float yaw = (float) Math.toDegrees(Math.atan2(-local.x, -local.z));
        return limitYaw(yaw) == yaw;
    }

    Vec3 targetDirection(Vec3 from, Vec3 to) {
        return TurretRig.direction(inverse, to.subtract(from)).normalize();
    }

}
