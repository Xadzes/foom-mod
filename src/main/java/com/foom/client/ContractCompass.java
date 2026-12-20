package com.foom.client;

import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class ContractCompass {
    private static long previousFrame;
    private static float heading;

    private ContractCompass() {}

    static void reset() { previousFrame = 0; }

    static void render(GuiGraphics graphics, Vec3 player, Vec3 target, float playerYaw) {
        double dx = target.x - player.x;
        double dz = target.z - player.z;
        double distance = Math.hypot(dx, dz);
        long time = Util.getMillis();
        float desired = relativeHeading(dx, dz, playerYaw);
        if (previousFrame == 0 || time - previousFrame > 500) {
            heading = desired;
        } else if (distance >= 0.5) {
            float blend = 1 - (float) Math.exp(-(time - previousFrame) / 90.0);
            heading = Mth.wrapDegrees(heading + Mth.wrapDegrees(desired - heading) * blend);
        }
        previousFrame = time;
        int x = graphics.guiWidth() / 2;
        int y = 25;
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        int trim = distance < 24 ? 0xFFBAFFF3 : CrystalPalette.TURQUOISE;
        var buffer=graphics.bufferSource().getBuffer(RenderType.gui());
        ContractArt.DIAL.draw(pose.last().pose(),buffer);
        if (distance >= 0.5) {
            pose.translate(.5F,.5F,1);
            pose.mulPose(Axis.ZP.rotationDegrees(heading));
            pose.translate(-.5F,-.5F,0);
            ContractArt.NEEDLE.draw(pose.last().pose(),buffer);
        }
        graphics.flush();
        pose.popPose();

        var font = Minecraft.getInstance().font;
        Component label = Component.translatable("foom.contract.distance", Math.round(distance));
        int width = font.width(label);
        graphics.fill(x - width / 2 - 5, y + 26, x + width / 2 + 5, y + 38, CrystalPalette.INK);
        graphics.hLine(x - width / 2 - 3, x + width / 2 + 3, y + 26, CrystalPalette.PURPLE);
        graphics.drawCenteredString(font, label, x, y + 28, trim);
    }

    static float relativeHeading(double dx, double dz, float playerYaw) {
        return (float) Math.toDegrees(Math.atan2(-dx, dz)) - playerYaw;
    }
}
