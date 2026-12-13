package com.foom.client;

import com.foom.Foom;
import com.foom.equipment.TurretWeapon;
import com.foom.model.TurretRig;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Vector3f;

final class TurretGeometry {
    private final ResourceLocation texture;
    private final ModelPart root;
    private final TurretRig rig;
    private final ModelPart foundation;
    private final org.joml.Matrix4f foundationFit;

    private TurretGeometry(JsonObject data, TurretWeapon weapon) {
        JsonObject root = data.getAsJsonObject("root");
        this.texture = ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, data.get("texture").getAsString() + ".png");
        this.root = part(root);
        this.rig = new TurretRig(root);
        foundation = this.root.getChild(weapon == TurretWeapon.EARTH ? "mount" : "base");
        foundationFit = PolygonEquipmentFit.foundation(weapon, this.root.getChild("rotating_base").getInitialPose().y);
    }

    static TurretGeometry load(ResourceManager resources, TurretWeapon weapon) {
        ResourceLocation model = ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "anatomy/" + weapon.model + ".json");
        try (Reader reader = resources.openAsReader(model)) {
            return new TurretGeometry(JsonParser.parseReader(reader).getAsJsonObject(), weapon);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load " + model, e);
        }
    }

    ModelPart root() {
        return root;
    }

    ResourceLocation texture() {
        return texture;
    }

    TurretRig rig() {
        return rig;
    }

    void render(PoseStack poses, VertexConsumer target, int light, int overlay, boolean fitted) {
        if (!fitted || !foundation.visible) {
            root.render(poses, target, light, overlay);
            return;
        }
        poses.pushPose();
        root.translateAndRotate(poses);
        poses.mulPose(foundationFit);
        foundation.render(poses, target, light, overlay);
        poses.popPose();

        // The rotor, gun and emitter markers keep their authored transforms.
        foundation.visible = false;
        try {
            root.render(poses, target, light, overlay);
        } finally {
            foundation.visible = true;
        }
    }

    private static ModelPart part(JsonObject json) {
        List<ModelPart.Cube> cubes = new ArrayList<>();
        if (json.has("cubes")) {
            for (var value : json.getAsJsonArray("cubes")) {
                JsonObject cube = value.getAsJsonObject();
                cubes.add(new TexturedCube(vector(cube.getAsJsonArray("from")),
                        vector(cube.getAsJsonArray("to")), cube.getAsJsonObject("faces")));
            }
        }
        Map<String, ModelPart> children = new LinkedHashMap<>();
        if (json.has("children")) {
            json.getAsJsonObject("children").entrySet().forEach(entry ->
                    children.put(entry.getKey(), part(entry.getValue().getAsJsonObject())));
        }
        ModelPart part = new ModelPart(cubes, children);
        Vector3f pivot = vector(json.getAsJsonArray("pivot"));
        Vector3f angles = vector(json.getAsJsonArray("angles"));
        part.setInitialPose(PartPose.offsetAndRotation(pivot.x, pivot.y, pivot.z, angles.x, angles.y, angles.z));
        part.resetPose();
        return part;
    }

    private static Vector3f vector(JsonArray xyz) {
        return new Vector3f(xyz.get(0).getAsFloat(), xyz.get(1).getAsFloat(), xyz.get(2).getAsFloat());
    }

    private enum Face {
        DOWN(0, -1, 0, 0, 4, 5, 1),
        UP(0, 1, 0, 2, 3, 7, 6),
        WEST(-1, 0, 0, 2, 0, 1, 3),
        NORTH(0, 0, -1, 6, 4, 0, 2),
        EAST(1, 0, 0, 7, 5, 4, 6),
        SOUTH(0, 0, 1, 3, 1, 5, 7);

        final Vector3f normal;
        final int[] corners;

        Face(int x, int y, int z, int... corners) {
            normal = new Vector3f(x, y, z);
            this.corners = corners;
        }
    }

    private record Vertex(float x, float y, float z, float u, float v) {}
    private record Quad(Vector3f normal, Vertex[] vertices) {}

    private static final class TexturedCube extends ModelPart.Cube {
        private final List<Quad> quads = new ArrayList<>(6);

        TexturedCube(Vector3f from, Vector3f to, JsonObject faces) {
            super(0, 0, from.x, from.y, from.z, to.x - from.x, to.y - from.y, to.z - from.z,
                    0, 0, 0, false, 128, 128, Set.of());
            for (Face face : Face.values()) {
                JsonArray uv = faces.getAsJsonObject(face.name().toLowerCase(Locale.ROOT)).getAsJsonArray("uv");
                Vertex[] vertices = new Vertex[4];
                for (int i = 0; i < vertices.length; i++) {
                    int bits = face.corners[i];
                    vertices[i] = new Vertex(
                            ((bits & 4) == 0 ? from.x : to.x) / 16.0F,
                            ((bits & 2) == 0 ? from.y : to.y) / 16.0F,
                            ((bits & 1) == 0 ? from.z : to.z) / 16.0F,
                            (i < 2 ? uv.get(0).getAsFloat() : uv.get(2).getAsFloat()) / 128.0F,
                            (i == 1 || i == 2 ? uv.get(3).getAsFloat() : uv.get(1).getAsFloat()) / 128.0F);
                }
                quads.add(new Quad(face.normal, vertices));
            }
        }

        @Override
        public void compile(PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay, int color) {
            Vector3f scratch = new Vector3f();
            for (Quad quad : quads) {
                pose.transformNormal(quad.normal, scratch);
                float nx = scratch.x, ny = scratch.y, nz = scratch.z;
                for (Vertex vertex : quad.vertices) {
                    pose.pose().transformPosition(vertex.x, vertex.y, vertex.z, scratch);
                    buffer.addVertex(scratch.x, scratch.y, scratch.z, color, vertex.u, vertex.v,
                            overlay, light, nx, ny, nz);
                }
            }
        }
    }
}
