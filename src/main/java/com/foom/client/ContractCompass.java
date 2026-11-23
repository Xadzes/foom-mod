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
    private record Point(float x, float y, float z) {}

    private static final Point TIP = new Point(0, -21, 0);
    private static final Point LEFT = new Point(-10, 3, 0);
    private static final Point RIGHT = new Point(10, 3, 0);
    private static final Point TAIL = new Point(0, 19, 0);
    private static final Point RIDGE = new Point(0, 0, 8);
    private static final Point UNDER = new Point(0, 2, -4);
    private static final Point GOLD_LEFT = between(TIP, LEFT, 0.47F);
    private static final Point GOLD_RIGHT = between(TIP, RIGHT, 0.47F);
    private static final Point GOLD_RIDGE = between(TIP, RIDGE, 0.47F);
    private static final Point RED_LEFT = between(TAIL, LEFT, 0.40F);
    private static final Point RED_RIGHT = between(TAIL, RIGHT, 0.40F);
    private static final Point RED_RIDGE = between(TAIL, RIDGE, 0.40F);
    private static final Point INLAY_START = new Point(0, 0, 8.1F);
    private static final Point INLAY_END = new Point(0, 15, 1.8F);
    private static final Point INLAY_EDGE = new Point(-1.3F, 3, 6.1F);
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
        dial(graphics);
        if (distance >= 0.5) {
            pose.pushPose();
            float wave = Mth.sin((time % 2400) * Mth.TWO_PI / 2400F);
            pose.translate(0, wave * 0.6F, 24);
            pose.mulPose(Axis.ZP.rotationDegrees(heading));
            pose.mulPose(Axis.XP.rotationDegrees(-29 + wave * 4));
            drawCrystal(graphics, trim);
            pose.popPose();
        }
        pose.popPose();

        var font = Minecraft.getInstance().font;
        Component label = Component.translatable("foom.contract.distance", Math.round(distance));
        int width = font.width(label);
        graphics.fill(x - width / 2 - 5, y + 23, x + width / 2 + 5, y + 35, CrystalPalette.INK);
        graphics.hLine(x - width / 2 - 3, x + width / 2 + 3, y + 23, CrystalPalette.PURPLE);
        graphics.drawCenteredString(font, label, x, y + 25, trim);
    }

    static float relativeHeading(double dx, double dz, float playerYaw) {
        return (float) Math.toDegrees(Math.atan2(-dx, dz)) - playerYaw;
    }

    private static void dial(GuiGraphics graphics) {
        octagon(graphics, 21, 11, CrystalPalette.GOLD);
        octagon(graphics, 20, 11, CrystalPalette.PURPLE);
        octagon(graphics, 18, 10, CrystalPalette.PANEL);
        octagon(graphics, 16, 9, CrystalPalette.INK);
        graphics.fill(-1, -20, 2, -16, CrystalPalette.TURQUOISE);
        graphics.fill(-1, 17, 2, 21, CrystalPalette.TURQUOISE);
        graphics.fill(-20, -1, -16, 2, CrystalPalette.TURQUOISE);
        graphics.fill(17, -1, 21, 2, CrystalPalette.TURQUOISE);
    }

    private static void octagon(GuiGraphics graphics, int radius, int shoulder, int color) {
        graphics.fill(-radius, -shoulder, radius + 1, shoulder + 1, color);
        for (int row = shoulder + 1; row <= radius; row++) {
            int half = radius + shoulder - row;
            graphics.fill(-half, -row, half + 1, 1 - row, color);
            graphics.fill(-half, row, half + 1, row + 1, color);
        }
    }

    private static void drawCrystal(GuiGraphics graphics, int trim) {
        Matrix4f pose = graphics.pose().last().pose();
        VertexConsumer buffer = graphics.bufferSource().getBuffer(RenderType.gui());
        triangle(buffer, pose, TIP, LEFT, UNDER, 0xFF742C58);
        triangle(buffer, pose, TIP, UNDER, RIGHT, CrystalPalette.RED);
        triangle(buffer, pose, TAIL, UNDER, LEFT, 0xFF5B2147);
        triangle(buffer, pose, TAIL, RIGHT, UNDER, 0xFFA43457);
        triangle(buffer, pose, RED_LEFT, TAIL, RED_RIDGE, CrystalPalette.RED);
        triangle(buffer, pose, RED_RIGHT, RED_RIDGE, TAIL, 0xFF8B2C53);
        quad(buffer, pose, LEFT, RED_LEFT, RED_RIDGE, RIDGE, CrystalPalette.PURPLE);
        quad(buffer, pose, RIGHT, RIDGE, RED_RIDGE, RED_RIGHT, 0xFF522772);
        quad(buffer, pose, GOLD_LEFT, LEFT, RIDGE, GOLD_RIDGE, 0xFFA473CF);
        quad(buffer, pose, GOLD_RIGHT, GOLD_RIDGE, RIDGE, RIGHT, 0xFF743E9D);
        triangle(buffer, pose, TIP, GOLD_LEFT, GOLD_RIDGE, 0xFFFFE9AA);
        triangle(buffer, pose, TIP, GOLD_RIDGE, GOLD_RIGHT, CrystalPalette.GOLD);
        triangle(buffer, pose, INLAY_START, INLAY_END, INLAY_EDGE, trim);
        graphics.flush();
    }

    private static Point between(Point start, Point end, float fraction) {
        return new Point(Mth.lerp(fraction, start.x(), end.x()), Mth.lerp(fraction, start.y(), end.y()),
                Mth.lerp(fraction, start.z(), end.z()));
    }

    private static void triangle(VertexConsumer buffer, Matrix4f pose, Point a, Point b, Point c, int color) {
        quad(buffer, pose, a, b, c, c, color);
    }

    private static void quad(VertexConsumer buffer, Matrix4f pose, Point a, Point b, Point c, Point d, int color) {
        buffer.addVertex(pose, a.x(), a.y(), a.z()).setColor(color);
        buffer.addVertex(pose, b.x(), b.y(), b.z()).setColor(color);
        buffer.addVertex(pose, c.x(), c.y(), c.z()).setColor(color);
        buffer.addVertex(pose, d.x(), d.y(), d.z()).setColor(color);
    }
}
