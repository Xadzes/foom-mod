package com.foom.client;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.FaceInfo;
import net.minecraft.client.renderer.FaceInfo.Constants;
import net.minecraft.client.renderer.block.model.ItemModelGenerator;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceMetadata;

/** Captures the alpha-extruded geometry from Minecraft's actual generated-item implementation. */
public final class StudioItems {
    private record Point(float x, float y, float z, float u, float v) {}
    private record Item(String texture, int width, int height, List<List<Point>> quads) {}

    private static Item load(String name) throws Exception {
        Path assets = Path.of("src/main/resources/assets");
        var itemPath = assets.resolve("foom/models/item/" + name + ".json");
        var model = JsonParser.parseString(Files.readString(itemPath)).getAsJsonObject();
        if (model.has("loader") && model.get("loader").getAsString().equals("foom:studio_item")) return null;
        if (!model.get("parent").getAsString().equals("minecraft:item/generated")) {
            throw new IllegalArgumentException("Expected a generated-item material in " + itemPath);
        }
        var layer = ResourceLocation.parse(model.getAsJsonObject("textures").get("layer0").getAsString());
        var texture = assets.resolve(layer.getNamespace() + "/textures/" + layer.getPath() + ".png");
        try (var stream = Files.newInputStream(texture); var image = NativeImage.read(stream)) {
            int width = image.getWidth(), height = image.getHeight();
            var sprite = new SpriteContents(layer, new FrameSize(width, height), image, ResourceMetadata.EMPTY);
            var quads = new ArrayList<List<Point>>();
            for (var cube : new ItemModelGenerator().processFrames(0, "layer0", sprite)) {
                for (var entry : cube.faces.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
                    var vertices = FaceInfo.fromFacing(entry.getKey());
                    var uv = entry.getValue().uv();
                    var quad = new ArrayList<Point>(4);
                    for (int index = 0; index < 4; index++) {
                        var vertex = vertices.getVertexInfo(index);
                        quad.add(new Point(vertex.xFace == Constants.MIN_X ? cube.from.x : cube.to.x,
                                vertex.yFace == Constants.MIN_Y ? cube.from.y : cube.to.y,
                                vertex.zFace == Constants.MIN_Z ? cube.from.z : cube.to.z,
                                uv.getU(index) * width / 16, uv.getV(index) * height / 16));
                    }
                    quads.add(quad);
                }
            }
            return new Item(texture.toString().replace('\\', '/'), width, height, quads);
        }
    }

    public static void main(String[] args) throws Exception {
        var items = new LinkedHashMap<String, Item>();
        for (int i = 1; i < args.length; i++) {
            Item item = load(args[i]);
            if (item != null) items.put(args[i], item);
        }
        var output = Path.of(args[0]);
        Files.createDirectories(output.getParent());
        Files.writeString(output, new Gson().toJson(items));
    }
}
