package com.foom.entity;

import com.foom.Foom;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class TurretGeometryData {
    private static final JsonObject TURRET = read("anatomy/turret.json").getAsJsonObject("root");
    private static final JsonObject SEGMENT = read("anatomy/land.json").getAsJsonObject("segment");
    private static final Vec3 DORSAL_ANCHOR = marker(SEGMENT, "dorsal_anchor");
    private static final Vec3 SEGMENT_PIVOT = marker(SEGMENT, "segment_front")
            .lerp(marker(SEGMENT, "segment_back"), 0.5);
    private static final Map<String, String> MUZZLES = Map.of(
            "left", "muzzle_left",
            "right", "muzzle_right",
            "center", "muzzle_center");

    private TurretGeometryData() {}

    static Vec3 muzzle(Caterpillar mount, int segment, String side, float yaw, float pitch) {
        String marker = MUZZLES.get(side);
        if (marker == null) {
            throw new IllegalArgumentException("Unknown turret muzzle: " + side);
        }
        Matrix4f markerTransform = findTransform(TURRET, "root", marker, new Matrix4f(), yaw, pitch);
        if (markerTransform == null) {
            throw new IllegalStateException("Missing turret muzzle marker: " + marker);
        }
        Vector3f local = markerTransform.transformPosition(0, 0, 0, new Vector3f());
        Vec3 turretLocal = DORSAL_ANCHOR.add(-local.x * 0.9 / 16.0, local.y * 0.9 / 16.0, -local.z * 0.9 / 16.0);
        return toWorld(mount, segment, turretLocal);
    }

    static Vec3 convergenceForward(Caterpillar mount, int segment, float yaw, float pitch) {
        Vec3 localDirection = new Vec3(
                (float) Math.sin(yaw * Mth.DEG_TO_RAD) * Math.cos(pitch),
                Math.sin(pitch),
                (float) Math.cos(yaw * Mth.DEG_TO_RAD) * Math.cos(pitch));
        return bodyDirectionToWorld(mount, segment, localDirection);
    }

    static Vec3 segmentPivot() {
        return SEGMENT_PIVOT;
    }

    static Vec3 toWorld(Caterpillar mount, int segment, Vec3 local) {
        Vec3 scaled = new Vec3(
                local.x * mount.genome().body().width,
                local.y,
                local.z * mount.genome().body().length)
                .scale(Caterpillar.MODEL_SCALE * mount.segmentSize(segment));
        Vec3 pivot = new Vec3(
                SEGMENT_PIVOT.x * mount.genome().body().width,
                SEGMENT_PIVOT.y,
                SEGMENT_PIVOT.z * mount.genome().body().length)
                .scale(Caterpillar.MODEL_SCALE * mount.segmentSize(segment));
        float yaw = segmentYaw(mount, segment);
        float pitch = segmentPitch(mount, segment);
        Vec3 bent = rotateX(scaled.subtract(pivot), pitch).add(pivot);
        Vec3 world = bent.yRot(yaw);
        return mount.getSegmentPosition(segment, 1.0F).add(world);
    }

    static Vec3 bodyDirectionToWorld(Caterpillar mount, int segment, Vec3 local) {
        float yaw = segmentYaw(mount, segment);
        float pitch = segmentPitch(mount, segment);
        return rotateX(new Vec3(local.x * mount.genome().body().width, local.y,
                local.z * mount.genome().body().length), pitch).yRot(yaw).normalize();
    }

    static Vec3 targetDirectionInModel(Caterpillar mount, int segment, Vec3 from, Vec3 to) {
        Vec3 direction = to.subtract(from);
        float yaw = segmentYaw(mount, segment);
        float pitch = segmentPitch(mount, segment);
        Vec3 local = rotateX(direction.yRot(-yaw), -pitch);
        double scale = Caterpillar.MODEL_SCALE * mount.segmentSize(segment);
        local = new Vec3(local.x / (scale * mount.genome().body().width),
                local.y / scale, local.z / (scale * mount.genome().body().length));
        return new Vec3(-local.x, local.y, -local.z).normalize();
    }

    static float segmentYaw(Caterpillar mount, int segment) {
        Vec3 ahead = segment == 0 ? mount.getPosition(1.0F) : mount.getSegmentPosition(segment - 1, 1.0F);
        Vec3 position = mount.getSegmentPosition(segment, 1.0F);
        Vec3 behind = segment + 1 < mount.getSegmentCount()
                ? mount.getSegmentPosition(segment + 1, 1.0F) : position;
        Vec3 front = ahead.subtract(position);
        Vec3 back = position.subtract(behind);
        Vec3 tangent = front.normalize().add(back.normalize());
        Vec3 facing = tangent.horizontalDistanceSqr() < 0.01 ? front : tangent;
        if (facing.horizontalDistanceSqr() < 0.0001) {
            return -mount.yBodyRot * Mth.DEG_TO_RAD;
        }
        return (float) Mth.atan2(facing.x, facing.z);
    }

    static float segmentPitch(Caterpillar mount, int segment) {
        Vec3 ahead = segment == 0 ? mount.getPosition(1.0F) : mount.getSegmentPosition(segment - 1, 1.0F);
        Vec3 position = mount.getSegmentPosition(segment, 1.0F);
        Vec3 behind = segment + 1 < mount.getSegmentCount()
                ? mount.getSegmentPosition(segment + 1, 1.0F) : position;
        Vec3 front = ahead.subtract(position);
        Vec3 back = position.subtract(behind);
        Vec3 tangent = front.normalize().add(back.normalize());
        Vec3 facing = tangent.horizontalDistanceSqr() < 0.01 ? front : tangent;
        return Mth.clamp((float) -Mth.atan2(facing.y, facing.horizontalDistance()), -0.28F, 0.28F);
    }

    private static Vec3 rotateX(Vec3 vector, float angle) {
        double cos = Mth.cos(angle);
        double sin = Mth.sin(angle);
        return new Vec3(vector.x, vector.y * cos - vector.z * sin, vector.y * sin + vector.z * cos);
    }

    private static Matrix4f findTransform(JsonObject node, String name, String wanted, Matrix4f parent,
                                          float yaw, float pitch) {
        Matrix4f transform = partTransform(node, name, parent, yaw, pitch);
        if (name.equals(wanted)) {
            return transform;
        }
        if (node.has("children")) {
            for (var entry : node.getAsJsonObject("children").entrySet()) {
                Matrix4f result = findTransform(entry.getValue().getAsJsonObject(), entry.getKey(), wanted,
                        transform, yaw, pitch);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }

    private static Matrix4f partTransform(JsonObject part, String name, Matrix4f parent, float yaw, float pitch) {
        if (!part.has("pivot")) {
            return new Matrix4f(parent);
        }
        JsonArray pivot = part.getAsJsonArray("pivot");
        JsonArray angles = part.has("angles") ? part.getAsJsonArray("angles") : new JsonArray();
        Matrix4f transform = new Matrix4f(parent).translate(
                pivot.get(0).getAsFloat() / 16.0F,
                pivot.get(1).getAsFloat() / 16.0F,
                pivot.get(2).getAsFloat() / 16.0F);
        transform.rotateZ(angle(angles, 2))
                .rotateY(angle(angles, 1))
                .rotateX(angle(angles, 0));
        if (name.equals("rotating_base")) {
            transform.rotateY(yaw * Mth.DEG_TO_RAD);
        } else if (name.equals("head")) {
            transform.rotateX(pitch);
        }
        return transform;
    }

    private static float angle(JsonArray angles, int index) {
        return index < angles.size() ? angles.get(index).getAsFloat() : 0;
    }

    private static Vec3 marker(JsonObject root, String marker) {
        JsonObject markerPart = root.has(marker) ? root.getAsJsonObject(marker) : null;
        if (markerPart == null) {
            throw new IllegalStateException("Missing geometry marker: " + marker);
        }
        Matrix4f transform = partTransform(markerPart, marker, new Matrix4f(), 0, 0);
        Vector3f point = transform.transformPosition(0, 0, 0, new Vector3f());
        return new Vec3(point.x, point.y, point.z);
    }

    private static JsonObject read(String path) {
        try (var stream = Foom.class.getResourceAsStream("/assets/foom/" + path)) {
            if (stream == null) {
                throw new IllegalStateException("Missing geometry resource: " + path);
            }
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read geometry resource: " + path, e);
        }
    }
}
