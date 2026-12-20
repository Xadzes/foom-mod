package com.foom.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.Util;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Reusable client geometry in segment-local coordinates, prepared on resource reload. */
final class PolygonModel {
    private static final Function<ResourceLocation, RenderType> EMISSIVE = Util.memoize(texture ->
            RenderType.create("foom_polygon_emissive", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS,
                    1536, true, true, RenderType.CompositeState.builder()
                            .setShaderState(RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                            .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                            .setCullState(RenderStateShard.CULL)
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                            .setOverlayState(RenderStateShard.OVERLAY)
                            .createCompositeState(false)));
    private final Part root;
    private final Map<String, List<Part>> attachments;

    private PolygonModel(List<Material> materials, JsonObject root) {
        Map<String, List<Part>> bindings = new HashMap<>();
        this.root = new Part(root, materials, false, bindings, new ArrayList<>());
        attachments = Map.copyOf(bindings);
    }

    static PolygonModel load(ResourceManager resources, ResourceLocation id) {
        return read(StudioVisuals.read(resources, id), texture -> {
            if (resources.getResource(texture).isEmpty()) throw new IllegalArgumentException("Missing texture " + texture);
        });
    }

    static PolygonModel read(JsonObject model, Consumer<ResourceLocation> checkTexture) {
        if (!"foom:polygon/1".equals(model.get("format").getAsString())) {
            throw new IllegalArgumentException("Unknown polygon model format");
        }
        List<Material> materials = new ArrayList<>();
        for (var entry : model.getAsJsonArray("materials")) {
            var definition = entry.getAsJsonObject();
            var texture = ResourceLocation.parse(definition.get("texture").getAsString());
            var emissive = definition.has("emissive") ? ResourceLocation.parse(definition.get("emissive").getAsString()) : null;
            checkTexture.accept(texture);
            if (emissive != null) checkTexture.accept(emissive);
            materials.add(new Material(texture, emissive, definition.get("translucent").getAsBoolean()));
        }
        return new PolygonModel(materials, model.getAsJsonObject("root"));
    }

    // FOOM B2: transform external head organs with the active head resource.
    // The V2 author origin is (0,-9,0), and its root pivot is (0,9/16,0).
    org.joml.Matrix4f externalHeadFit() {
        return new org.joml.Matrix4f().translation(root.pivot.x, root.pivot.y, root.pivot.z)
                .scale(root.scale.x, root.scale.y, root.scale.z).translate(0, -9F / 16F, 0);
    }

    void applyExternalHeadFit(PoseStack poses) {
        poses.translate(root.pivot.x, root.pivot.y, root.pivot.z);
        poses.scale(root.scale.x, root.scale.y, root.scale.z);
        poses.translate(0, -9F / 16F, 0);
    }

    static final Motion REST = (channel, poses) -> true;

    @FunctionalInterface
    interface Motion {
        boolean apply(String channel, PoseStack poses);

        default float[][] deform(String channel, float[][] vertices) { return vertices; }

        default float[][] cover(String channel, float[][] vertices) { return null; }
    }

    @FunctionalInterface
    interface Surfaces {
        void draw(ResourceLocation texture, ResourceLocation emissive, boolean translucent,
                  PoseStack.Pose pose, float[][] vertices, boolean skin);
    }

    @FunctionalInterface
    interface NamedSurfaces {
        void draw(String part, ResourceLocation texture, ResourceLocation emissive, boolean translucent,
                  PoseStack.Pose pose, float[][] vertices, boolean skin);
    }

    void render(PoseStack poses, StudioRender studio, int light, int overlay, int skinColor, Motion motion) {
        visit(poses, motion, (texture, emissive, translucent, pose, vertices, skin) -> {
            int color = studio.color(skin ? "inherit" : "white", skinColor);
            draw(studio, texture, emissive, translucent, pose, vertices, color, light, overlay);
        });
    }

    static void draw(StudioRender studio, ResourceLocation texture, ResourceLocation emissive, boolean translucent,
                     PoseStack.Pose pose, float[][] vertices, int color, int light, int overlay) {
        emit(studio.polygonBuffer(texture, translucent), pose, vertices, color, light, overlay);
        if (emissive != null) glow(studio, emissive, pose, vertices, color, overlay);
    }

    static void glow(StudioRender studio, ResourceLocation emissive, PoseStack.Pose pose,
                     float[][] vertices, int color, int overlay) {
        if (!studio.outlined()) {
            var target = studio.preview() == null ? studio.buffers().getBuffer(EMISSIVE.apply(emissive))
                    : studio.preview().buffer(emissive, true);
            emit(target, pose, vertices, color, LightTexture.FULL_BRIGHT, overlay);
        }
    }

    void visit(PoseStack poses, Motion motion, Surfaces surfaces) {
        visitNamed(poses, motion, (part, texture, emissive, translucent, pose, vertices, skin) ->
                surfaces.draw(texture, emissive, translucent, pose, vertices, skin));
    }

    void visitNamed(PoseStack poses, Motion motion, NamedSurfaces surfaces) {
        root.visit(poses, motion, surfaces, false);
    }

    interface AnimatedBatch {
        void accept(String name, String motion, float[][] vertices);
    }

    void forEachAnimatedBatch(AnimatedBatch consumer) {
        root.forEachAnimatedBatch(consumer);
    }

    boolean applyAttachment(String name, PoseStack poses, Motion motion) {
        var chain = attachments.get(name);
        if (chain == null) return false;
        for (var part : chain) part.transform(poses, motion);
        return true;
    }

    static void emit(VertexConsumer target, PoseStack.Pose pose, float[][] vertices,
                     int color, int light, int overlay) {
        // Vanilla entity materials batch quads. A repeated last corner gives the second raster triangle zero area.
        for (float[] v : vertices) {
            target.addVertex(pose, v[0], v[1], v[2]).setColor(color).setUv(v[3], v[4])
                    .setOverlay(overlay).setLight(light).setNormal(pose, v[5], v[6], v[7]);
        }
    }

    private record Material(ResourceLocation texture, ResourceLocation emissive, boolean translucent) {}

    private record Batch(Material material, float[][] vertices) {
        static Batch read(JsonObject data, List<Material> materials, boolean reflected) {
            Material material = materials.get(data.get("texture").getAsInt());
            List<float[]> vertices = new ArrayList<>();
            for (var value : data.getAsJsonArray("vertices")) {
                float[] vertex = floats(value.getAsJsonArray(), 8);
                if (vertex[3] < 0 || vertex[3] > 1 || vertex[4] < 0 || vertex[4] > 1
                        || Math.abs(new Vector3f(vertex[5], vertex[6], vertex[7]).lengthSquared() - 1) > 0.001F) {
                    throw new IllegalArgumentException("Invalid polygon UV or normal");
                }
                vertices.add(vertex);
            }
            var indices = data.getAsJsonArray("indices");
            if (indices.isEmpty() || indices.size() % 3 != 0) throw new IllegalArgumentException("Invalid polygon index count");
            float[][] corners = new float[indices.size() / 3 * 4][];
            for (int i = 0, j = 0; i < indices.size(); i += 3, j += 4) {
                corners[j] = vertices.get(indices.get(i).getAsInt());
                corners[j + 1] = vertices.get(indices.get(i + (reflected ? 2 : 1)).getAsInt());
                corners[j + 2] = vertices.get(indices.get(i + (reflected ? 1 : 2)).getAsInt());
                corners[j + 3] = corners[j + 2];
            }
            return new Batch(material, corners);
        }
    }

    private static final class Part {
        private final String name;
        private final Vector3f pivot;
        private final Quaternionf rotation;
        private final Vector3f scale;
        private final String tint;
        private final String motion;
        private final Vector3f motionPivot;
        private final List<Batch> batches;
        private final List<Part> children;

        private Part(JsonObject data, List<Material> materials, boolean reflected,
                     Map<String, List<Part>> attachments, List<Part> ancestors) {
            name = data.get("name").getAsString();
            pivot = vector(data, "pivot");
            Vector3f angles = vector(data, "rotation");
            rotation = new Quaternionf().rotationZYX(angles.z, angles.y, angles.x);
            scale = vector(data, "scale");
            if (scale.x == 0 || scale.y == 0 || scale.z == 0) throw new IllegalArgumentException("Singular polygon scale");
            reflected ^= (scale.x < 0) ^ (scale.y < 0) ^ (scale.z < 0);
            tint = data.has("tint") ? data.get("tint").getAsString() : null;
            motion = data.has("motion") ? data.get("motion").getAsString() : null;
            motionPivot = data.has("motionPivot") ? vector(data, "motionPivot") : new Vector3f();
            List<Batch> geometry = new ArrayList<>();
            for (var batch : data.getAsJsonArray("batches")) geometry.add(Batch.read(batch.getAsJsonObject(), materials, reflected));
            batches = List.copyOf(geometry);
            ancestors.add(this);
            if (data.has("attachment") && attachments.putIfAbsent(data.get("attachment").getAsString(),
                    List.copyOf(ancestors)) != null) {
                throw new IllegalArgumentException("Duplicate polygon attachment");
            }
            List<Part> parts = new ArrayList<>();
            for (var child : data.getAsJsonArray("children")) {
                parts.add(new Part(child.getAsJsonObject(), materials, reflected, attachments, ancestors));
            }
            children = List.copyOf(parts);
            ancestors.removeLast();
        }

        private boolean transform(PoseStack poses, Motion animation) {
            poses.translate(pivot.x, pivot.y, pivot.z);
            poses.mulPose(rotation);
            poses.scale(scale.x, scale.y, scale.z);
            if (motion == null) return true;
            poses.translate(motionPivot.x, motionPivot.y, motionPivot.z);
            boolean visible = animation.apply(motion, poses);
            poses.translate(-motionPivot.x, -motionPivot.y, -motionPivot.z);
            return visible;
        }

        private void visit(PoseStack poses, Motion animation, NamedSurfaces surfaces, boolean skin) {
            poses.pushPose();
            if (transform(poses, animation)) {
                if (tint != null) skin = "skin".equals(tint);
                for (Batch batch : batches) {
                    var material = batch.material;
                    var vertices = motion == null ? batch.vertices : animation.deform(motion, batch.vertices);
                    surfaces.draw(name, material.texture, material.emissive, material.translucent,
                            poses.last(), vertices, skin);
                    var cover = motion == null ? null : animation.cover(motion, batch.vertices);
                    if (cover != null) {
                        surfaces.draw("lid", material.texture, null, material.translucent, poses.last(), cover, false);
                    }
                }
                for (Part child : children) child.visit(poses, animation, surfaces, skin);
            }
            poses.popPose();
        }

        private void forEachAnimatedBatch(AnimatedBatch consumer) {
            if (motion != null) {
                for (Batch batch : batches) consumer.accept(name, motion, batch.vertices);
            }
            for (Part child : children) child.forEachAnimatedBatch(consumer);
        }

        private static Vector3f vector(JsonObject data, String key) {
            return new Vector3f(floats(data.getAsJsonArray(key), 3));
        }
    }

    private static float[] floats(JsonArray values, int length) {
        if (values.size() != length) throw new IllegalArgumentException("Invalid polygon vector length");
        float[] result = new float[length];
        for (int i = 0; i < length; i++) {
            result[i] = values.get(i).getAsFloat();
            if (!Float.isFinite(result[i])) throw new IllegalArgumentException("Non-finite polygon coordinate");
        }
        return result;
    }
}
