package com.foom.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;

/** Module-local sockets in the approved Blockbench units. Pairs use positive X on the right. */
enum PolygonSocket {
    HEAD(0, 0, 0), MUZZLE(0, 6.65F, 8.15F), HEAD_TOP(0, 14.45F, 2.8F),
    EYES(4.6F, 9.5F, 3.2F), ANTENNA(2.9F, 13.7F, 1.9F), GILL(5.8F, 8.8F, -4.1F),
    HEAD_CHEEK(5.9F, 11.55F, 3.65F), HORN(3.55F, 13.3F, 2.75F),
    SEGMENT_TOP(0, 13.55F, 0), SIDE(5.8F, 8.35F, 1.65F), BELLY(0, 3.55F, 0),
    LIMB(4.0F, 5.2F, 0), CLAW(4.1F, 5.05F, 2.8F), FIN(4.5F, 5.15F, -0.75F),
    ARMOR_MOUNT(5.4F, 10.5F, 0), ELECTRIC(5.5F, 10.2F, -2.35F), WING(4.3F, 12.05F, 0.9F),
    JOINT_FRONT(0, 8.2F, 3.25F), JOINT_REAR(0, 8.2F, -3.25F), TAIL(0, 7.7F, -5.4F);

    static final float UNIT = 1F / 16F;
    final float x, y, z;

    PolygonSocket(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    void translate(PoseStack poses, int side) {
        poses.translate(side * x * UNIT, y * UNIT, z * UNIT);
    }

    void fit(PoseStack poses, int side, ModelPart part, float sx, float sy, float sz) {
        var source = part.getInitialPose();
        fit(poses, side, source.x, source.y, source.z, sx, sy, sz);
    }

    void fit(PoseStack poses, int side, float ox, float oy, float oz, float sx, float sy, float sz) {
        translate(poses, side);
        poses.scale(sx, sy, sz);
        poses.translate(-ox * UNIT, -oy * UNIT, -oz * UNIT);
    }
}
