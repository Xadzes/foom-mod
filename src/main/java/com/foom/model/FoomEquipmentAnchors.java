package com.foom.model;

import com.foom.equipment.EquipmentLayout.Point;
import net.minecraft.world.phys.Vec3;

/** Packaged attachment points shared by rendered and server-authoritative equipment. */
public final class FoomEquipmentAnchors {
    private static final AttachmentPose DORSAL;
    private static final Vec3 SEGMENT_PIVOT;

    static {
        var segment = AttachmentPose.packaged("anatomy/land.json").getAsJsonObject("segment");
        DORSAL = AttachmentPose.read(segment.getAsJsonObject("dorsal_anchor"));
        SEGMENT_PIVOT = AttachmentPose.read(segment.getAsJsonObject("segment_front")).pivot()
                .lerp(AttachmentPose.read(segment.getAsJsonObject("segment_back")).pivot(), 0.5);
    }

    private FoomEquipmentAnchors() {}

    public static AttachmentPose dorsal() { return DORSAL; }
    private static final AttachmentPose PORT = socket(-1);
    private static final AttachmentPose STARBOARD = socket(1);
    private static final AttachmentPose CENTER = socket(0);

    private static AttachmentPose socket(int side) {
        return new AttachmentPose(new Vec3(side * 10, side == 0 ? 16 : 10.75, 0).scale(1.0 / 16),
                0, side * (float) Math.PI / 2, 0, new Vec3(1, 1, 1));
    }

    public static AttachmentPose weapon(Point point) {
        return switch (point) {
            case PORT -> PORT;
            case STARBOARD -> STARBOARD;
            case CENTER -> CENTER;
            default -> throw new IllegalArgumentException("Not a rack socket: " + point);
        };
    }

    public static Vec3 segmentPivot() { return SEGMENT_PIVOT; }
}
