package com.foom.model;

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
    public static Vec3 segmentPivot() { return SEGMENT_PIVOT; }
}
