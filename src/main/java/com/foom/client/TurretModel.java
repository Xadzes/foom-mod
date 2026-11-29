package com.foom.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class TurretModel {
    private TurretGeometry geometry;

    public void reload(net.minecraft.server.packs.resources.ResourceManager resources) {
        geometry = TurretGeometry.load(resources);
    }

    public void render(PoseStack poses, MultiBufferSource buffers, int light, int overlay,
                       float yaw, float pitch, String state, int energy) {
        if (geometry == null) return;
        var rotatingBase = geometry.root().getChild("rotating_base");
        var head = rotatingBase.getChild("head");
        rotatingBase.yRot = yaw * Mth.DEG_TO_RAD;
        head.xRot = pitch * Mth.DEG_TO_RAD;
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
        head.getChild("indicators").render(poses,
                buffers.getBuffer(RenderType.entityTranslucentEmissive(geometry.texture())),
                0xF000F0, overlay, color);
    }

    public ResourceLocation texture() {
        return geometry == null ? null : geometry.texture();
    }
}
