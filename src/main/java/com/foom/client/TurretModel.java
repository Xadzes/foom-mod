package com.foom.client;

import com.foom.model.TurretRig;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

public final class TurretModel {
    private TurretGeometry geometry;

    public void reload(net.minecraft.server.packs.resources.ResourceManager resources) {
        geometry = TurretGeometry.load(resources);
    }

    public void render(PoseStack poses, MultiBufferSource buffers, int light, int overlay,
                       float yaw, float pitch, String state, int energy) {
        if (geometry == null) return;
        var head = aim(geometry.root(), yaw, pitch);
        geometry.root().render(poses, buffers.getBuffer(RenderType.entityCutout(geometry.texture())),
                light, overlay);
        int color = switch (state) {
            case "FIRING" -> 0xFFF5D9FF;
            case "CHARGING" -> 0xFFE6A2FF;
            case "TRACKING" -> 0xFFC05AFF;
            case "COOLDOWN" -> 0xFF7825D4;
            case "NO_ENERGY", "DISABLED" -> 0xFF34283B;
            default -> energy > 0 ? 0xFF7825D4 : 0xFF4A3A50;
        };
        poses.pushPose();
        geometry.root().translateAndRotate(poses);
        geometry.root().getChild("rotating_base").translateAndRotate(poses);
        head.translateAndRotate(poses);
        head.getChild("indicators").render(poses,
                buffers.getBuffer(RenderType.entityTranslucentEmissive(geometry.texture())),
                0xF000F0, overlay, color);
        poses.popPose();
    }

    static ModelPart aim(ModelPart root, float yaw, float pitch) {
        var rotatingBase = root.getChild("rotating_base");
        var head = rotatingBase.getChild("head");
        rotatingBase.resetPose();
        head.resetPose();
        rotatingBase.yRot = TurretRig.aimAngle(rotatingBase.yRot, yaw);
        head.xRot = TurretRig.aimAngle(head.xRot, pitch);
        return head;
    }

    TurretRig rig() {
        return geometry.rig();
    }

    public ResourceLocation texture() {
        return geometry == null ? null : geometry.texture();
    }
}
