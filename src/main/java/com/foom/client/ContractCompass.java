package com.foom.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

final class ContractCompass {
    private static final float[][] OUTLINE = {{0, -17}, {13, 10}, {0, 6}, {-13, 10}};
    private static final float[][] FACETS = {{0, -14}, {10, 7}, {0, 3}, {-10, 7}};
    private static final float[] RIDGE = {0, -1};
    private static final float[] TIP_RIGHT = {2.1F, -10};
    private static final float[] TIP_LEFT = {-2.1F, -10};
    private static long previousFrame;
    private static float heading;

    private ContractCompass() {}

    static void reset() { previousFrame = 0; }

    static void render(GuiGraphics graphics, Vec3 player, Vec3 target, float playerYaw) {
        double dx = target.x - player.x;
        double dz = target.z - player.z;
        double distance = Math.hypot(dx, dz);
        long time = Util.getMillis();
        float desired = (float) Math.toDegrees(Math.atan2(-dx, dz)) - playerYaw;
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
        int trim = distance < 24 ? 0xFFC6FFDA : 0xFF67EDD8;
        ring(graphics, trim);
        if (distance >= 0.5) {
            pose.pushPose();
            float wave = Mth.sin((time % 2400) * Mth.TWO_PI / 2400F);
            pose.translate(0, wave * 0.9F, 2);
            pose.mulPose(Axis.ZP.rotationDegrees(heading));
            pose.mulPose(Axis.XP.rotationDegrees(20 + wave * 5));
            drawCrystal(graphics, trim);
            pose.popPose();
        }
        pose.popPose();

        var font = Minecraft.getInstance().font;
        Component label = Component.translatable("foom.contract.distance", Math.round(distance));
        int width = font.width(label);
        graphics.fill(x - width / 2 - 4, y + 22, x + width / 2 + 4, y + 34, 0xDE112C32);
        graphics.drawCenteredString(font, label, x, y + 24, trim);
    }

    private static void ring(GuiGraphics graphics, int color) {
        for (int row = -18; row <= 18; row++) {
            int edge = Math.round(17 - Math.max(0, Math.abs(row) - 9) * 0.65F);
            graphics.fill(-edge, row, edge + 1, row + 1, 0xCF102D38);
        }
        graphics.hLine(-8, 8, -18, color);
        graphics.hLine(-8, 8, 18, 0xFF326C6D);
        graphics.vLine(-17, -5, 5, 0xFF326C6D);
        graphics.vLine(17, -5, 5, 0xFF326C6D);
    }

    private static void drawCrystal(GuiGraphics graphics, int trim) {
        Matrix4f pose = graphics.pose().last().pose();
        VertexConsumer buffer = graphics.bufferSource().getBuffer(RenderType.gui());
        for (int edge = 0; edge < OUTLINE.length; edge++) {
            var a = OUTLINE[edge];
            var b = OUTLINE[(edge + 1) % OUTLINE.length];
            vertex(buffer, pose, a, -3, 0xFF183651);
            vertex(buffer, pose, b, -3, 0xFF183651);
            vertex(buffer, pose, b, 1, 0xFF438DA5);
            vertex(buffer, pose, a, 1, 0xFF438DA5);
        }
        triangle(buffer, pose, OUTLINE[0], OUTLINE[1], OUTLINE[2], 1, trim);
        triangle(buffer, pose, OUTLINE[0], OUTLINE[2], OUTLINE[3], 1, trim);
        triangle(buffer, pose, FACETS[0], FACETS[1], RIDGE, 2, 0xFF52A2C0);
        triangle(buffer, pose, FACETS[0], RIDGE, FACETS[3], 2, 0xFFCBFFED);
        triangle(buffer, pose, FACETS[1], FACETS[2], RIDGE, 2, 0xFF28518A);
        triangle(buffer, pose, FACETS[2], FACETS[3], RIDGE, 2, 0xFF729FE2);
        triangle(buffer, pose, FACETS[0], TIP_RIGHT, TIP_LEFT, 3, 0xFFFFDB72);
        graphics.flush();
    }

    private static void triangle(VertexConsumer buffer, Matrix4f pose, float[] a, float[] b, float[] c, float z, int color) {
        vertex(buffer, pose, a, z, color);
        vertex(buffer, pose, b, z, color);
        vertex(buffer, pose, c, z, color);
        vertex(buffer, pose, c, z, color);
    }

    private static void vertex(VertexConsumer buffer, Matrix4f pose, float[] vertex, float z, int color) {
        buffer.addVertex(pose, vertex[0], vertex[1], z).setColor(color);
    }
}
