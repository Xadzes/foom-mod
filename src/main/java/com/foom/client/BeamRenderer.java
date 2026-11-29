package com.foom.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class BeamRenderer {
    private BeamRenderer() {}

    static void render(PoseStack poses, MultiBufferSource buffers, CompoundTag turret) {
        if (!turret.contains("beam", Tag.TAG_COMPOUND)) {
            return;
        }
        CompoundTag beam = turret.getCompound("beam");
        Vec3 left = local(poses, readVec(beam, "left"));
        Vec3 right = local(poses, readVec(beam, "right"));
        Vec3 center = local(poses, readVec(beam, "center"));
        Vec3 convergence = local(poses, readVec(beam, "convergence"));
        Vec3 end = local(poses, readVec(beam, "end"));
        boolean firing = beam.getBoolean("firing");
        int charge = turret.getInt("charge");
        int alpha = firing ? 0xD0 : 0x60 + Math.min(0x70, charge * 7);
        VertexConsumer vertices = buffers.getBuffer(RenderType.lightning());
        PoseStack.Pose pose = poses.last();

        drawTube(vertices, pose, left, convergence, 0.045, alpha << 24 | 0x00C05AFF);
        drawTube(vertices, pose, right, convergence, 0.045, alpha << 24 | 0x00C05AFF);
        drawTube(vertices, pose, center, convergence, 0.045, alpha << 24 | 0x00C05AFF);
        drawTube(vertices, pose, left, convergence, 0.018, 0xFFF5D9FF);
        drawTube(vertices, pose, right, convergence, 0.018, 0xFFF5D9FF);
        drawTube(vertices, pose, center, convergence, 0.018, 0xFFF5D9FF);
        if (firing) {
            drawTube(vertices, pose, convergence, end, 0.16, 0x507825D4);
            drawTube(vertices, pose, convergence, end, 0.10, 0xC0C05AFF);
            drawTube(vertices, pose, convergence, end, 0.04, 0xFFF5D9FF);
        }
        drawOctahedron(vertices, pose, convergence, firing ? 0.12 : 0.09,
                firing ? 0xFFF5D9FF : 0xBFC05AFF);
    }

    private static Vec3 local(PoseStack poses, Vec3 world) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Matrix4f inverse = new Matrix4f(poses.last().pose()).invert();
        Vector3f point = new Vector3f((float) (world.x - camera.x), (float) (world.y - camera.y),
                (float) (world.z - camera.z));
        inverse.transformPosition(point);
        return new Vec3(point.x, point.y, point.z);
    }

    private static Vec3 readVec(CompoundTag parent, String key) {
        CompoundTag point = parent.getCompound(key);
        return new Vec3(point.getDouble("x"), point.getDouble("y"), point.getDouble("z"));
    }

    private static void drawTube(VertexConsumer vertices, PoseStack.Pose pose, Vec3 from, Vec3 to,
                                 double radius, int color) {
        Vec3 direction = to.subtract(from);
        if (direction.lengthSqr() < 1.0E-8) {
            return;
        }
        direction = direction.normalize();
        Vec3 reference = Math.abs(direction.y) < 0.9
                ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 first = direction.cross(reference).normalize().scale(radius);
        Vec3 second = direction.cross(first).normalize().scale(radius);
        final int sides = 8;
        for (int i = 0; i < sides; i++) {
            double a0 = Math.PI * 2 * i / sides;
            double a1 = Math.PI * 2 * (i + 1) / sides;
            Vec3 offset0 = first.scale(Math.cos(a0)).add(second.scale(Math.sin(a0)));
            Vec3 offset1 = first.scale(Math.cos(a1)).add(second.scale(Math.sin(a1)));
            Vec3 p0 = from.add(offset0);
            Vec3 p1 = from.add(offset1);
            Vec3 p2 = to.add(offset1);
            Vec3 p3 = to.add(offset0);
            triangle(vertices, pose, p0, p1, p2, color);
            triangle(vertices, pose, p0, p2, p3, color);
            triangle(vertices, pose, p2, p1, p0, color);
            triangle(vertices, pose, p3, p2, p0, color);
        }
    }

    private static void drawOctahedron(VertexConsumer vertices, PoseStack.Pose pose, Vec3 center,
                                       double radius, int color) {
        Vec3 top = center.add(0, radius, 0);
        Vec3 bottom = center.add(0, -radius, 0);
        Vec3[] ring = {
                center.add(radius, 0, 0),
                center.add(0, 0, radius),
                center.add(-radius, 0, 0),
                center.add(0, 0, -radius)
        };
        for (int i = 0; i < ring.length; i++) {
            Vec3 current = ring[i];
            Vec3 next = ring[(i + 1) % ring.length];
            triangle(vertices, pose, top, current, next, color);
            triangle(vertices, pose, bottom, next, current, color);
        }
    }

    private static void triangle(VertexConsumer vertices, PoseStack.Pose pose, Vec3 a, Vec3 b, Vec3 c, int color) {
        vertex(vertices, pose, a, color);
        vertex(vertices, pose, b, color);
        vertex(vertices, pose, c, color);
    }

    private static void vertex(VertexConsumer vertices, PoseStack.Pose pose, Vec3 point, int color) {
        vertices.addVertex(pose, (float) point.x, (float) point.y, (float) point.z).setColor(color);
    }
}
