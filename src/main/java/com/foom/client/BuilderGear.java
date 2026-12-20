package com.foom.client;

import com.foom.entity.RoadBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

/** Builderbot uses absolute Y-up geometry, zero bind rotations and a 128px atlas. */
final class BuilderGear extends EntityRenderer<RoadBuilder> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("foom", "roadbuilder/builderbot.png");
    private record Vertex(Vector3f point, float u, float v, Vector3f normal) {}
    private record Part(Vector3f pivot, List<Vertex> vertices) {}
    private final List<Part> parts = new ArrayList<>();

    BuilderGear(EntityRendererProvider.Context context) {
        super(context);
        var model = StudioVisuals.read(context.getResourceManager(),
                ResourceLocation.fromNamespaceAndPath("foom", "roadbuilder/builderbot.json"));
        var elements = new HashMap<String, JsonObject>();
        for (var e : model.getAsJsonArray("elements"))
            elements.put(e.getAsJsonObject().get("uuid").getAsString(), e.getAsJsonObject());
        for (var child : model.getAsJsonArray("outliner").get(0).getAsJsonObject().getAsJsonArray("children")) {
            var group = child.getAsJsonObject();
            var vertices = new ArrayList<Vertex>();
            collect(group, elements, vertices);
            parts.add(new Part(vec(group.getAsJsonArray("origin")), vertices));
        }
    }

    private static Vector3f vec(JsonArray a) {
        return new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()).div(16);
    }

    // Corner bits select the maximum X, Y and Z of each cuboid.
    private static final Map<String, String> SIDES = Map.of("north","2310", "south","7645",
            "east","3751", "west","6204", "up","6732", "down","0154");

    private static void collect(JsonObject group, Map<String, JsonObject> elements, List<Vertex> out) {
        for (var child : group.getAsJsonArray("children")) {
            if (child.isJsonObject()) {
                collect(child.getAsJsonObject(), elements, out);
                continue;
            }
            var e = elements.get(child.getAsString());
            for (var entry : e.getAsJsonObject("faces").entrySet()) {
                var face = entry.getValue().getAsJsonObject();
                Vector3f[] points = new Vector3f[4];
                float[] uv = new float[8];
                if (e.has("vertices")) {
                    var keys = face.getAsJsonArray("vertices");
                    for (int i = 0; i < 4; i++) {
                        String key = keys.get(Math.min(i, keys.size()-1)).getAsString();
                        points[i] = vec(e.getAsJsonObject("vertices").getAsJsonArray(key));
                        var pair = face.getAsJsonObject("uv").getAsJsonArray(key);
                        uv[i*2] = pair.get(0).getAsFloat();
                        uv[i*2+1] = pair.get(1).getAsFloat();
                    }
                } else {
                    var lo = vec(e.getAsJsonArray("from"));
                    var hi = vec(e.getAsJsonArray("to"));
                    var rect = face.getAsJsonArray("uv");
                    for (int i = 0; i < 4; i++) {
                        int bits = SIDES.get(entry.getKey()).charAt(i) - '0';
                        points[i] = new Vector3f((bits&1)==0 ? lo.x : hi.x, (bits&2)==0 ? lo.y : hi.y,
                                (bits&4)==0 ? lo.z : hi.z);
                        uv[i*2] = rect.get(i==1 || i==2 ? 2 : 0).getAsFloat();
                        uv[i*2+1] = rect.get(i<2 ? 1 : 3).getAsFloat();
                    }
                }
                var normal = new Vector3f(points[1]).sub(points[0]).cross(new Vector3f(points[2]).sub(points[0])).normalize();
                for (int i=0; i<4; i++) out.add(new Vertex(points[i], uv[2*i]/128, uv[2*i+1]/128, normal));
            }
        }
    }

    @Override public ResourceLocation getTextureLocation(RoadBuilder bot) { return TEXTURE; }

    @Override public void render(RoadBuilder bot, float yaw, float partial, PoseStack poses,
                                 MultiBufferSource buffers, int light) {
        float age = bot.tickCount + partial;
        var buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        poses.pushPose();
        poses.translate(0, .075 * Math.sin(age * .12), 0);
        poses.scale(2F, 2F, 2F);
        poses.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        int index = 0;
        for (var part : parts) {
            poses.pushPose();
            var p = part.pivot;
            if (p.x != 0 || p.z != 0) {
                float stroke = (float)Math.sin(age * .19 + index++ * 1.57);
                float swing = 4 * stroke + 23 * (float)Math.sin(Math.PI * Math.max(0, bot.workTicks-partial)/10);
                poses.translate(p.x, p.y, p.z);
                poses.mulPose(Axis.XP.rotationDegrees(swing * Math.signum(p.z)));
                poses.mulPose(Axis.ZP.rotationDegrees(-swing * Math.signum(p.x)));
                poses.translate(-p.x, -p.y, -p.z);
            }
            var pose = poses.last();
            for (var v : part.vertices) {
                buffer.addVertex(pose, v.point.x, v.point.y, v.point.z).setColor(-1).setUv(v.u, v.v)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                        .setNormal(pose, v.normal.x, v.normal.y, v.normal.z);
            }
            poses.popPose();
        }
        poses.popPose();
        super.render(bot, yaw, partial, poses, buffers, light);
    }
}
