package com.foom.client;

import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;

/** Development-only source snapshot of built cubes, before renderer animation. */
public final class StudioCapture {
    private record Vertex(List<Float> position, List<Float> uv) {}
    private record Face(List<Float> normal, List<Vertex> vertices) {}
    private record Cube(List<Float> from, List<Float> to, Map<String, Face> faces) {}
    private record Part(List<Float> pivot, List<Float> angles, List<Float> scale,
                        List<Cube> cubes, Map<String, Part> children) {}

    private static List<Float> xyz(float x, float y, float z) {
        return List.of(x, y, z);
    }

    private static String direction(Vector3f normal) {
        if (normal.x > 0) return "east";
        if (normal.x < 0) return "west";
        if (normal.y > 0) return "up";
        if (normal.y < 0) return "down";
        return normal.z > 0 ? "south" : "north";
    }

    @SuppressWarnings("unchecked")
    private static Part snapshot(ModelPart part) throws ReflectiveOperationException {
        var children = new TreeMap<String, Part>();
        for (var entry : ((Map<String, ModelPart>) Capture.field(part, "children")).entrySet()) {
            children.put(entry.getKey(), snapshot(entry.getValue()));
        }
        var cubes = new ArrayList<Cube>();
        for (var cube : (List<ModelPart.Cube>) Capture.field(part, "cubes")) {
            var faces = new LinkedHashMap<String, Face>();
            for (var polygon : (Object[]) Capture.field(cube, "polygons")) {
                var normal = (Vector3f) Capture.field(polygon, "normal");
                var vertices = new ArrayList<Vertex>();
                for (var vertex : (Object[]) Capture.field(polygon, "vertices")) {
                    var point = (Vector3f) Capture.field(vertex, "pos");
                    vertices.add(new Vertex(xyz(point.x, point.y, point.z),
                            List.of((float) Capture.field(vertex, "u"), (float) Capture.field(vertex, "v"))));
                }
                if (faces.put(direction(normal), new Face(xyz(normal.x, normal.y, normal.z), vertices)) != null) {
                    throw new IllegalStateException("Duplicate cube normal " + normal);
                }
            }
            cubes.add(new Cube(xyz(cube.minX, cube.minY, cube.minZ), xyz(cube.maxX, cube.maxY, cube.maxZ), faces));
        }
        return new Part(xyz(part.x, part.y, part.z), xyz(part.xRot, part.yRot, part.zRot),
                xyz(part.xScale, part.yScale, part.zScale), cubes, children);
    }

    private static ModelPart root(Object model) throws ReflectiveOperationException {
        return (ModelPart) Capture.field(model, "root");
    }

    @SuppressWarnings("unchecked")
    static Map<String, ModelPart> modelParts() throws ReflectiveOperationException {
        var foom = new CaterpillarModel();
        var models = new TreeMap<String, ModelPart>();
        models.put("foom", root(foom));
        models.put("face", root(Capture.field(foom, "face")));
        models.put("traits", root(new CaterpillarTraitsModel()));
        models.put("organs", root(new CaterpillarOrganModel()));
        models.put("guardian", root(new BoneGuardianModel()));
        models.put("crystallix", root(new CrystallixModel()));
        models.put("guardian_shard", CrystallixShardRenderer.createProjectile());
        var patterns = new TreeMap<String, ModelPart>();
        var markings = (Map<Enum<?>, ModelPart>) Capture.field(new CaterpillarMarkingsModel(), "patterns");
        for (var entry : markings.entrySet()) patterns.put(entry.getKey().name(), entry.getValue());
        models.put("markings", new ModelPart(List.of(), patterns));
        return models;
    }

    public static void main(String[] args) throws Exception {
        var models = new TreeMap<String, Part>();
        for (var entry : modelParts().entrySet()) models.put(entry.getKey(), snapshot(entry.getValue()));
        Path output = Path.of(args[0]);
        Files.createDirectories(output.getParent());
        Files.writeString(output, new Gson().toJson(models));
    }
}
