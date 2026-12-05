package com.foom.client;

import com.foom.entity.CaterpillarMarkings.Pattern;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Vector3f;

/** Projects the existing designs onto the actual shell triangles at resource reload. */
final class PolygonMarkings {
    private static final float UNIT = PolygonSocket.UNIT;
    private final EnumMap<Pattern, float[][][]> patterns = new EnumMap<>(Pattern.class);
    private final float[][][] camouflage;

    PolygonMarkings(PolygonModel body) {
        var surface = new ArrayList<Triangle>();
        body.visitNamed(new PoseStack(), PolygonModel.REST, (part, texture, emissive, translucent, pose, vertices, skin) -> {
            if (!part.endsWith("_shell")) return;
            for (int i = 0; i < vertices.length; i += 4) {
                Vector3f a = point(pose, vertices[i]), b = point(pose, vertices[i + 1]), c = point(pose, vertices[i + 2]);
                var normal = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a)).normalize();
                int zone = normal.y > 0.6F && Math.abs(normal.x) < 0.2F ? 2 : normal.x < -0.15F ? 0 : normal.x > 0.15F ? 1 : -1;
                if (zone >= 0) surface.add(new Triangle(List.of(a, b, c), normal, zone));
            }
        });
        if (surface.isEmpty()) throw new IllegalArgumentException("Missing polygon segment shell");
        for (Pattern pattern : Pattern.values()) {
            if (pattern != Pattern.NONE) patterns.put(pattern, project(surface, patches(pattern), 0.018F));
        }
        camouflage = project(surface, List.of(
                new Patch(0, 6.7F, 9.5F, -4.4F, -1.1F), new Patch(0, 7.7F, 10.1F, 0.6F, 3.3F),
                new Patch(1, 6.7F, 8.6F, -4.6F, -1.3F), new Patch(1, 8.5F, 10.5F, -1.0F, 1.7F),
                new Patch(1, 6.1F, 7.5F, 2.45F, 4.9F)), 0.009F);
    }

    private static List<Patch> patches(Pattern pattern) {
        var result = new ArrayList<Patch>();
        for (int side : new int[]{0, 1}) {
            switch (pattern) {
                case SPOTS -> {
                    spot(result, side, 8.0F, -2.65F, 1.55F);
                    spot(result, side, 9.2F, 2.5F, 1.35F);
                }
                case LENGTHWISE -> {
                    result.add(new Patch(side, 7.8F, 8.35F, -5.55F, 5.55F));
                    result.add(new Patch(side, 9.35F, 10.05F, -4.7F, 4.7F));
                }
                case CROSSBANDS -> {
                    result.add(new Patch(side, 6.9F, 10.9F, -2.3F, -1.6F));
                    result.add(new Patch(side, 7.3F, 10.7F, 1.8F, 2.45F));
                }
                case RINGS -> rings(result, side);
                case SPECKLES -> {
                    spot(result, side, 8.9F, -3, 0.55F);
                    spot(result, side, 7.55F, -1, 0.72F);
                    spot(result, side, 10.15F, 0.75F, 0.60F);
                    spot(result, side, 8.15F, 3.05F, 0.54F);
                }
                case ASYMMETRIC -> {
                    spot(result, side, side == 0 ? 7.7F : 8.95F, side == 0 ? -2.7F : 1.9F, 1.95F);
                    spot(result, side, 8.6F, side == 0 ? 1.35F : -3, 0.90F);
                }
                case NONE -> { }
            }
        }
        if (pattern == Pattern.RINGS) rings(result, 2);
        return result;
    }

    private static void rings(List<Patch> target, int side) {
        target.add(new Patch(side, 6.1F, 14, -5.40F, -4.75F));
        target.add(new Patch(side, 6.1F, 14, 4.75F, 5.40F));
    }

    private static void spot(List<Patch> target, int side, float y, float z, float size) {
        target.add(new Patch(side, y - size * 0.5F, y + size * 0.5F, z - size * 0.27F, z + size * 0.27F));
        target.add(new Patch(side, y - size * 0.30F, y + size * 0.30F, z - size * 0.48F, z - size * 0.27F));
        target.add(new Patch(side, y - size * 0.30F, y + size * 0.30F, z + size * 0.27F, z + size * 0.48F));
    }

    private static float[][][] project(List<Triangle> triangles, List<Patch> patches, float lift) {
        var zones = List.of(new ArrayList<float[]>(), new ArrayList<float[]>(), new ArrayList<float[]>());
        for (var triangle : triangles) for (var patch : patches) {
            if (triangle.zone != patch.zone) continue;
            var clipped = clip(triangle.points, 1, patch.lowY, true);
            clipped = clip(clipped, 1, patch.highY, false);
            clipped = clip(clipped, 2, patch.lowZ, true);
            clipped = clip(clipped, 2, patch.highZ, false);
            for (int i = 1; i + 1 < clipped.size(); i++) {
                var a = clipped.getFirst();
                var b = clipped.get(i);
                var c = clipped.get(i + 1);
                if (new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a)).lengthSquared() < 1e-10F) continue;
                var output = zones.get(patch.zone);
                output.add(vertex(a, triangle.normal, lift));
                output.add(vertex(b, triangle.normal, lift));
                var end = vertex(c, triangle.normal, lift);
                output.add(end);
                output.add(end);
            }
        }
        return zones.stream().map(zone -> zone.toArray(float[][]::new)).toArray(float[][][]::new);
    }

    private static List<Vector3f> clip(List<Vector3f> polygon, int axis, float plane, boolean positive) {
        if (polygon.isEmpty()) return polygon;
        var result = new ArrayList<Vector3f>();
        var previous = polygon.getLast();
        for (var point : polygon) {
            float a = previous.get(axis) - plane, b = point.get(axis) - plane;
            boolean in = positive ? b >= 0 : b <= 0;
            if (in != (positive ? a >= 0 : a <= 0)) result.add(new Vector3f(previous).lerp(point, a / (a - b)));
            if (in) result.add(point);
            previous = point;
        }
        return result;
    }

    private static float[] vertex(Vector3f point, Vector3f normal, float lift) {
        // A radial offset keeps adjacent clipped triangles joined across the chamfer.
        var shifted = new Vector3f(point).add(0, -8.2F, 0).normalize(lift).add(point).mul(UNIT);
        return new float[]{shifted.x, shifted.y, shifted.z, 0.5F, 0.5F, normal.x, normal.y, normal.z};
    }

    private static Vector3f point(PoseStack.Pose pose, float[] vertex) {
        return pose.pose().transformPosition(vertex[0], vertex[1], vertex[2], new Vector3f()).mul(16);
    }

    float[][] geometry(Pattern pattern, int zone) { return patterns.get(pattern)[zone]; }

    void draw(PoseStack poses, StudioRender studio, Pattern pattern, int tint, int light, int overlay,
              boolean skinChange, boolean top, boolean left, boolean right) {
        if (studio.outlined()) return;
        if (skinChange) {
            var buffer = studio.polygonBuffer(PolygonPalette.SURFACE, true);
            for (int i = 0; i < 2; i++) PolygonModel.emit(buffer, poses.last(), camouflage[i],
                    studio.color("inherit", 0xD852653D), light, overlay);
        }
        var surface = patterns.get(pattern);
        if (surface == null) return;
        var buffer = studio.preview() == null ? studio.buffers().getBuffer(RenderType.entityTranslucentEmissive(PolygonPalette.SURFACE))
                : studio.preview().buffer(PolygonPalette.SURFACE, true);
        tint = studio.color("inherit", tint);
        if (!left) PolygonModel.emit(buffer, poses.last(), surface[0], tint, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        if (!right) PolygonModel.emit(buffer, poses.last(), surface[1], tint, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        if (!top) PolygonModel.emit(buffer, poses.last(), surface[2], tint, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
    }

    private record Triangle(List<Vector3f> points, Vector3f normal, int zone) {}
    private record Patch(int zone, float lowY, float highY, float lowZ, float highZ) {}
}
