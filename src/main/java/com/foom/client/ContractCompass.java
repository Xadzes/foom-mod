package com.foom.client;

import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

final class ContractCompass {
    private static final int HEIGHT = 26;
    private static final int HALF_WIDTH = 17;
    private static final int BORDER_WIDTH = 2;
    private static final int TIP_HEIGHT = 8;
    private static final int PURPLE = 0xFFD65CFF;
    private static final int GOLD = 0xFFFFB928;
    private static final int GOLD_TIP = 0xFFFFDB72;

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
        poses.translate(graphics.guiWidth() / 2.0, 30, 0);
        poses.mulPose(Axis.ZP.rotation(angle));
        for (int row = 0; row < HEIGHT; row++) {
            int y = row - 16;
            int halfWidth = Math.max(1, (row + 1) * HALF_WIDTH / HEIGHT);
            graphics.fill(-halfWidth, y, halfWidth, y + 1, GOLD);
            if (halfWidth > BORDER_WIDTH && row < HEIGHT - BORDER_WIDTH) {
                int color = row < TIP_HEIGHT ? GOLD_TIP : PURPLE;
                graphics.fill(BORDER_WIDTH - halfWidth, y, halfWidth - BORDER_WIDTH, y + 1, color);
            }
        }
        poses.popPose();
    }
}
