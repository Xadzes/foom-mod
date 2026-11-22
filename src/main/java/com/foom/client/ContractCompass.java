package com.foom.client;

import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

final class ContractCompass {
    private static final int PURPLE = 0xFFD65CFF;
    private static final int BORDER = 0xFF67328C;

    private ContractCompass() {}

    static void render(GuiGraphics graphics, Vec3 player, Vec3 recipient, float cameraYaw) {
        double dx = recipient.x - player.x;
        double dz = recipient.z - player.z;
        if (dx * dx + dz * dz < 0.25) {
            return;
        }

        float angle = (float) Math.atan2(-dx, dz) - (float) Math.toRadians(cameraYaw);
        var poses = graphics.pose();
        poses.pushPose();
        poses.translate(graphics.guiWidth() / 2.0, 21, 0);
        poses.mulPose(Axis.ZP.rotation(angle));
        for (int row = 0; row < 13; row++) {
            int y = row - 8;
            int halfWidth = row * 2 / 3;
            graphics.fill(-halfWidth, y, halfWidth + 1, y + 1, BORDER);
            if (halfWidth > 0 && row < 12) {
                graphics.fill(1 - halfWidth, y, halfWidth, y + 1, PURPLE);
            }
        }
        poses.popPose();
    }
}
