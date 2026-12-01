package com.foom.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.foom.Foom;
import com.foom.model.AttachmentPose;
import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Render-only trees baked once when the entity renderer is created/reloaded. */
record LandGeometry(ModelPart head, ModelPart segment, ResourceLocation texture) {
    Vec3 segmentPivot() {
        return anchor(segment, "segment_front").lerp(anchor(segment, "segment_back"), 0.5);
    }

    static Vec3 anchor(ModelPart root, String name) {
        ModelPart marker = root.getChild(name);
        return new Vec3(marker.x / 16.0, marker.y / 16.0, marker.z / 16.0);
    }

    static AttachmentPose attachment(ModelPart root, String name) {
        ModelPart marker = root.getChild(name);
        return new AttachmentPose(anchor(root, name), marker.xRot, marker.yRot, marker.zRot,
                new Vec3(marker.xScale, marker.yScale, marker.zScale));
    }

    static LandGeometry load(ResourceManager resources) {
        var id = ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "anatomy/land.json");
        var model = StudioVisuals.read(resources, id);
        return new LandGeometry(landPart(resources, model, "head"), landPart(resources, model, "segment"),
                ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, model.get("texture").getAsString()));
    }

    private static ModelPart landPart(ResourceManager resources, JsonObject model, String name) {
        JsonObject tree = new JsonObject();
        tree.add("children", model.getAsJsonObject(name));
        var materials = StudioVisuals.materials(resources, "land_" + name, "default", tree);
        return new ModelPart(List.of(), children(tree.getAsJsonObject("children"), 128, 64, "", materials, null));
    }

    static LandGeometry read(Reader reader) {
        var json = JsonParser.parseReader(reader).getAsJsonObject();
        return new LandGeometry(root(json.getAsJsonObject("head"), 128, 64), root(json.getAsJsonObject("segment"), 128, 64),
                ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, json.get("texture").getAsString()));
    }

    static ModelPart studio(ResourceManager resources, String name) {
        return studio(resources, name, "default");
    }

    static ModelPart studio(ResourceManager resources, String name, String variant) {
        var id = ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "anatomy/studio/" + name + ".json");
        var model = StudioVisuals.read(resources, id);
        return readStudio(model, StudioVisuals.materials(resources, name, variant, model));
    }

    static ModelPart readStudio(Reader reader) {
        return readStudio(JsonParser.parseReader(reader).getAsJsonObject(), Map.of());
    }

    static ModelPart component(ResourceManager resources, String name) {
        var id = ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "anatomy/components/" + name + ".json");
        var model = StudioVisuals.read(resources,id);
        if (!"foom:studio_component/1".equals(model.get("format").getAsString())) {
            throw new IllegalArgumentException("Invalid Studio component " + id);
        }
        return root(model.getAsJsonObject("children"),16,16);
    }

    private static ModelPart readStudio(JsonObject json, Map<String, StudioMaterial> materials) {
        return new ModelPart(List.of(), children(json.getAsJsonObject("children"),
                json.get("width").getAsInt(), json.get("height").getAsInt(), "", materials, null));
    }

    private static ModelPart root(JsonObject bindings, int width, int height) {
        return new ModelPart(List.of(), children(bindings, width, height, "", Map.of(), null));
    }

    private static Map<String, ModelPart> children(JsonObject json, int width, int height, String prefix,
                                                   Map<String, StudioMaterial> materials, StudioMaterial inherited) {
        Map<String, ModelPart> parts = new LinkedHashMap<>();
        json.entrySet().forEach(entry -> {
            String path = prefix + entry.getKey();
            parts.put(entry.getKey(), part(entry.getValue().getAsJsonObject(), width, height, path,
                    materials, materials.getOrDefault(path, inherited)));
        });
        return parts;
    }

    private static ModelPart part(JsonObject json, int width, int height, String path,
                                  Map<String, StudioMaterial> materials, StudioMaterial material) {
        List<ModelPart.Cube> cubes = new ArrayList<>();
        json.getAsJsonArray("cubes").forEach(cube -> cubes.add(new TexturedCube(cube.getAsJsonObject(), width, height, material)));
        var part = new ModelPart(cubes, children(json.getAsJsonObject("children"), width, height, path + "/", materials, material));
        var p = vector(json.getAsJsonArray("pivot"));
        var r = vector(json.getAsJsonArray("angles"));
        part.setInitialPose(PartPose.offsetAndRotation(p.x, p.y, p.z, r.x, r.y, r.z));
        part.resetPose();
        if (json.has("scale")) {
            var scale = vector(json.getAsJsonArray("scale"));
            if (!scale.isFinite() || scale.x == 0 || scale.y == 0 || scale.z == 0) {
                throw new IllegalArgumentException(path + ": invalid model group scale");
            }
            part.xScale = scale.x;
            part.yScale = scale.y;
            part.zScale = scale.z;
        }
        return part;
    }

    private static Vector3f vector(JsonArray xyz) {
        return new Vector3f(xyz.get(0).getAsFloat(), xyz.get(1).getAsFloat(), xyz.get(2).getAsFloat());
    }

    // Corners in exterior winding, starting at Blockbench's upper left. Bits select max X/Y/Z.
    private enum Face {
        DOWN(0,-1,0, 1,0,4,5), UP(0,1,0, 2,3,7,6),
        WEST(-1,0,0, 2,0,1,3), NORTH(0,0,-1, 6,4,0,2),
        EAST(1,0,0, 7,5,4,6), SOUTH(0,0,1, 3,1,5,7);
        final Vector3f normal;
        final int[] corners;
        Face(int x, int y, int z, int... corners) {
            normal = new Vector3f(x,y,z);
            this.corners = corners;
        }
    }

    private record Vertex(float x, float y, float z, float u, float v) {}
    private record Quad(Vector3f normal, Vertex[] vertices, ResourceLocation texture) {}

    /** Vanilla Cube only accepts box UV offsets. Keep independent fractional face UVs. */
    private static final class TexturedCube extends ModelPart.Cube {
        private final List<Quad> quads = new ArrayList<>(6);
        private final StudioMaterial material;
        private final boolean routed;

        TexturedCube(JsonObject json, int width, int height, StudioMaterial material) {
            this(vector(json.getAsJsonArray("from")), vector(json.getAsJsonArray("to")), json, width, height, material);
        }

        private TexturedCube(Vector3f from, Vector3f to, JsonObject json, int width, int height, StudioMaterial material) {
            super(0, 0, from.x, from.y, from.z, to.x-from.x, to.y-from.y, to.z-from.z,
                    0, 0, 0, false, width, height, Set.of());
            this.material = material;
            if (json.has("quads")) {
                json.getAsJsonArray("quads").forEach(value -> quads.add(bakedQuad(value.getAsJsonObject())));
                routed = material != null || quads.stream().anyMatch(quad -> quad.texture != null);
                return;
            }
            routed = material != null;
            JsonObject faces = json.getAsJsonObject("faces");
            for (Face face : Face.values()) {
                var uv = faces.getAsJsonArray(face.name().toLowerCase(java.util.Locale.ROOT));
                Vertex[] vertices = new Vertex[4];
                for (int i = 0; i < vertices.length; i++) {
                    int bits = face.corners[i];
                    vertices[i] = new Vertex(((bits & 4) == 0 ? from.x : to.x)/16,
                            ((bits & 2) == 0 ? from.y : to.y)/16, ((bits & 1) == 0 ? from.z : to.z)/16,
                            uv.get(i < 2 ? 0 : 2).getAsFloat()/width, uv.get(i == 1 || i == 2 ? 3 : 1).getAsFloat()/height);
                }
                quads.add(new Quad(face.normal, vertices, null));
            }
        }

        private static Quad bakedQuad(JsonObject face) {
            var source = face.getAsJsonArray("vertices");
            if (source.size() != 4) throw new IllegalStateException("Expected four vertices in baked model face");
            Vertex[] vertices = new Vertex[4];
            for (int i = 0; i < vertices.length; i++) {
                var data = source.get(i).getAsJsonObject();
                var position = vector(data.getAsJsonArray("position")).div(16);
                var uv = data.getAsJsonArray("uv");
                vertices[i] = new Vertex(position.x, position.y, position.z, uv.get(0).getAsFloat(), uv.get(1).getAsFloat());
            }
            var texture = face.has("texture") ? ResourceLocation.parse(face.get("texture").getAsString()) : null;
            return new Quad(vector(face.getAsJsonArray("normal")), vertices, texture);
        }

        @Override
        public void compile(PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay, int color) {
            var scratch = new Vector3f();
            boolean reflected = pose.pose().determinant3x3() < 0;
            StudioRender routing = buffer instanceof StudioRender studio ? studio : null;
            if (routing != null && !routed) {
                buffer = routing.fallbackBuffer();
                color = routing.color("inherit", color);
            }
            for (Quad quad : quads) {
                pose.transformNormal(quad.normal, scratch);
                float nx = scratch.x, ny = scratch.y, nz = scratch.z;
                if (routing == null || !routed) {
                    emit(quad, reflected, pose, scratch, buffer, light, overlay, color, nx, ny, nz);
                    continue;
                }
                ResourceLocation texture = material != null && material.texture() != null ? material.texture() : quad.texture;
                var mode = material == null ? StudioMaterial.Mode.INHERIT : material.mode();
                String tint = material == null ? "inherit" : material.tint();
                emit(quad, reflected, pose, scratch, routing.baseBuffer(texture, mode),
                        light, overlay, routing.color(tint, color), nx, ny, nz);
            }
            if (routing != null && material != null && !routing.outlined()) {
                for (var layer : material.layers()) {
                    var target = routing.layerBuffer(layer);
                    int layerLight = layer.emissive() ? LightTexture.FULL_BRIGHT : light;
                    int layerColor = routing.color(layer.tint(), color);
                    for (Quad quad : quads) {
                        pose.transformNormal(quad.normal, scratch);
                        emit(quad, reflected, pose, scratch, target, layerLight, overlay, layerColor,
                                scratch.x, scratch.y, scratch.z);
                    }
                }
            }
        }

        private static void emit(Quad quad, boolean reflected, PoseStack.Pose pose, Vector3f scratch,
                                 VertexConsumer buffer, int light, int overlay, int color, float nx, float ny, float nz) {
            for (int i = 0; i < 4; i++) {
                Vertex v = quad.vertices[reflected ? 3 - i : i];
                pose.pose().transformPosition(v.x, v.y, v.z, scratch);
                buffer.addVertex(scratch.x, scratch.y, scratch.z, color, v.u, v.v, overlay, light, nx, ny, nz);
            }
        }
    }
}
