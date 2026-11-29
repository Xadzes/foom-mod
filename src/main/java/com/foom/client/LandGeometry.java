package com.foom.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.foom.Foom;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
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

    static LandGeometry load(ResourceManager resources) {
        var id = ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "anatomy/land.json");
        try (var reader = resources.openAsReader(id)) {
            return read(reader);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load " + id, e);
        }
    }

    static LandGeometry read(Reader reader) {
        var json = JsonParser.parseReader(reader).getAsJsonObject();
        return new LandGeometry(root(json.getAsJsonObject("head"), 128, 64), root(json.getAsJsonObject("segment"), 128, 64),
                ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, json.get("texture").getAsString()));
    }

    static ModelPart studio(ResourceManager resources, String name) {
        var id = ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "anatomy/studio/" + name + ".json");
        try (var reader = resources.openAsReader(id)) {
            return readStudio(reader);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load " + id, e);
        }
    }

    static ModelPart readStudio(Reader reader) {
        var json = JsonParser.parseReader(reader).getAsJsonObject();
        return root(json.getAsJsonObject("children"), json.get("width").getAsInt(), json.get("height").getAsInt());
    }

    private static ModelPart root(JsonObject bindings, int width, int height) {
        return new ModelPart(List.of(), children(bindings, width, height));
    }

    private static Map<String, ModelPart> children(JsonObject json, int width, int height) {
        Map<String, ModelPart> parts = new LinkedHashMap<>();
        json.entrySet().forEach(entry -> parts.put(entry.getKey(), part(entry.getValue().getAsJsonObject(), width, height)));
        return parts;
    }

    private static ModelPart part(JsonObject json, int width, int height) {
        List<ModelPart.Cube> cubes = new ArrayList<>();
        json.getAsJsonArray("cubes").forEach(cube -> cubes.add(new TexturedCube(cube.getAsJsonObject(), width, height)));
        var part = new ModelPart(cubes, children(json.getAsJsonObject("children"), width, height));
        var p = vector(json.getAsJsonArray("pivot"));
        var r = vector(json.getAsJsonArray("angles"));
        part.setInitialPose(PartPose.offsetAndRotation(p.x, p.y, p.z, r.x, r.y, r.z));
        part.resetPose();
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
    private record Quad(Vector3f normal, Vertex[] vertices) {}

    /** Vanilla Cube only accepts box UV offsets. Keep independent fractional face UVs. */
    private static final class TexturedCube extends ModelPart.Cube {
        private final List<Quad> quads = new ArrayList<>(6);

        TexturedCube(JsonObject json, int width, int height) {
            this(vector(json.getAsJsonArray("from")), vector(json.getAsJsonArray("to")), json.getAsJsonObject("faces"), width, height);
        }

        private TexturedCube(Vector3f from, Vector3f to, JsonObject faces, int width, int height) {
            super(0, 0, from.x, from.y, from.z, to.x-from.x, to.y-from.y, to.z-from.z,
                    0, 0, 0, false, width, height, Set.of());
            for (Face face : Face.values()) {
                var uv = faces.getAsJsonArray(face.name().toLowerCase(java.util.Locale.ROOT));
                Vertex[] vertices = new Vertex[4];
                for (int i = 0; i < vertices.length; i++) {
                    int bits = face.corners[i];
                    vertices[i] = new Vertex(((bits & 4) == 0 ? from.x : to.x)/16,
                            ((bits & 2) == 0 ? from.y : to.y)/16, ((bits & 1) == 0 ? from.z : to.z)/16,
                            uv.get(i < 2 ? 0 : 2).getAsFloat()/width, uv.get(i == 1 || i == 2 ? 3 : 1).getAsFloat()/height);
                }
                quads.add(new Quad(face.normal, vertices));
            }
        }

        @Override
        public void compile(PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay, int color) {
            var scratch = new Vector3f();
            for (Quad quad : quads) {
                pose.transformNormal(quad.normal, scratch);
                float nx = scratch.x, ny = scratch.y, nz = scratch.z;
                for (Vertex v : quad.vertices) {
                    pose.pose().transformPosition(v.x, v.y, v.z, scratch);
                    buffer.addVertex(scratch.x, scratch.y, scratch.z, color, v.u, v.v, overlay, light, nx, ny, nz);
                }
            }
        }
    }
}
