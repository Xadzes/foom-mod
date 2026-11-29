package com.foom.model;

import com.foom.Foom;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** A local model transform; pivots in baked assets use model pixels, frames use blocks. */
public record AttachmentPose(Vec3 pivot, float x, float y, float z, Vec3 scale) {
    public static final double PIXELS_PER_BLOCK = 16.0;
    private static final Vec3 UNIT_SCALE = new Vec3(1, 1, 1);

    public static JsonObject packaged(String path) {
        try (var stream = Foom.class.getResourceAsStream("/assets/foom/" + path)) {
            if (stream == null) throw new IllegalStateException("Missing model resource: " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read model resource: " + path, e);
        }
    }

    public static AttachmentPose read(JsonObject part) {
        var pivot = part.getAsJsonArray("pivot");
        var angles = part.getAsJsonArray("angles");
        return new AttachmentPose(new Vec3(pivot.get(0).getAsDouble(), pivot.get(1).getAsDouble(),
                pivot.get(2).getAsDouble()).scale(1 / PIXELS_PER_BLOCK),
                angles.get(0).getAsFloat(), angles.get(1).getAsFloat(), angles.get(2).getAsFloat(), UNIT_SCALE);
    }

    public static List<AttachmentPose> path(JsonObject root, String... names) {
        List<AttachmentPose> chain = new ArrayList<>();
        chain.add(read(root));
        JsonObject node = root;
        for (String name : names) {
            var children = node.getAsJsonObject("children");
            if (children == null || !children.has(name)) {
                throw new IllegalStateException("Missing model attachment: " + String.join("/", names));
            }
            node = children.getAsJsonObject(name);
            chain.add(read(node));
        }
        return List.copyOf(chain);
    }

    public Matrix4f appendTo(Matrix4f frame) {
        return frame.translate((float) pivot.x, (float) pivot.y, (float) pivot.z)
                .rotateZYX(z, y, x).scale((float) scale.x, (float) scale.y, (float) scale.z);
    }
}
