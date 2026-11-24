// Development-only snapshot of the Minecraft model after its Java builders and loops have run.
package com.foom.client;

import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;

public final class Capture {
    static Object field(Object object, String name) throws ReflectiveOperationException {
        var field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> bone(ModelPart part) throws ReflectiveOperationException {
        var children = new TreeMap<String, Object>();
        var parts = (Map<String, ModelPart>) field(part, "children");
        for (var child : parts.entrySet()) children.put(child.getKey(), bone(child.getValue()));
        var cubes = new ArrayList<Object>();
        for (var cube : (List<ModelPart.Cube>) field(part, "cubes")) {
            var faces = new TreeMap<String, Object>();
            for (Object polygon : (Object[]) field(cube, "polygons")) {
                Vector3f n = (Vector3f) field(polygon, "normal");
                String face = n.x > 0 ? "east" : n.x < 0 ? "west" : n.y > 0 ? "up" : n.y < 0 ? "down" : n.z > 0 ? "south" : "north";
                var corners = new LinkedHashMap<String, Object>();
                for (Object vertex : (Object[]) field(polygon, "vertices")) {
                    Vector3f p = (Vector3f) field(vertex, "pos");
                    String key = (p.x == cube.maxX ? "1" : "0") + (p.y == cube.maxY ? "1" : "0") + (p.z == cube.maxZ ? "1" : "0");
                    corners.put(key, List.of((float)field(vertex,"u") * 128, (float)field(vertex,"v") * 64));
                }
                faces.put(face, corners);
            }
            cubes.add(Map.of("from", List.of(cube.minX,cube.minY,cube.minZ), "to", List.of(cube.maxX,cube.maxY,cube.maxZ), "faces",faces));
        }
        return Map.of("pivot",List.of(part.x,part.y,part.z), "angles",List.of(part.xRot,part.yRot,part.zRot),
                "children",children,"cubes",cubes);
    }

    public static void main(String[] args) throws Exception {
        var model = new CaterpillarModel();
        var face = (CaterpillarFaceModel)field(model,"face");
        Path path = Path.of(args[0]);
        Files.createDirectories(path.getParent());
        Files.writeString(path,new Gson().toJson(Map.of("body",bone((ModelPart)field(model,"root")),
                "face",bone((ModelPart)field(face,"root")))));
    }
}
