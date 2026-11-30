package com.foom.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.RenderTypeGroup;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;
import org.joml.Vector3f;

/** Static item geometry baked by Minecraft on each resource reload. Display transforms are vanilla. */
record StudioItemGeometry(List<ResourceLocation> sprites, List<StudioItemGeometry.Face> faces)
        implements IUnbakedGeometry<StudioItemGeometry> {
    record Vertex(Vector3f position, float u, float v) {}
    record Face(int texture, Vector3f normal, List<Vertex> vertices) {}

    static StudioItemGeometry read(JsonObject file) {
        List<ResourceLocation> sprites = new ArrayList<>();
        for (var texture : file.getAsJsonArray("sprites")) sprites.add(ResourceLocation.parse(texture.getAsString()));
        List<Face> faces = new ArrayList<>();
        for (var source : file.getAsJsonArray("quads")) {
            var face = source.getAsJsonObject();
            int texture = face.get("texture").getAsInt();
            var normal = vector(face, "normal").normalize();
            var vertices = new ArrayList<Vertex>(4);
            for (var value : face.getAsJsonArray("vertices")) {
                var vertex = value.getAsJsonObject();
                var uv = vertex.getAsJsonArray("uv");
                float u = uv.get(0).getAsFloat(), v = uv.get(1).getAsFloat();
                if (!(u >= 0 && u <= 1 && v >= 0 && v <= 1)) throw new JsonParseException("Invalid item UV");
                vertices.add(new Vertex(vector(vertex, "position"), u, v));
            }
            if (texture < 0 || texture >= sprites.size() || vertices.size() != 4 || !normal.isFinite()) {
                throw new JsonParseException("Invalid Studio item quad");
            }
            faces.add(new Face(texture, normal, List.copyOf(vertices)));
        }
        if (faces.isEmpty()) throw new JsonParseException("Studio item has no quads");
        return new StudioItemGeometry(List.copyOf(sprites), List.copyOf(faces));
    }

    private static Vector3f vector(JsonObject value, String key) {
        var xyz = value.getAsJsonArray(key);
        var result = new Vector3f(xyz.get(0).getAsFloat(), xyz.get(1).getAsFloat(), xyz.get(2).getAsFloat());
        if (!result.isFinite()) throw new JsonParseException("Invalid item " + key);
        return result;
    }

    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker,
                           Function<Material, TextureAtlasSprite> spriteGetter, ModelState state, ItemOverrides overrides) {
        var textures = sprites.stream().map(id -> spriteGetter.apply(new Material(InventoryMenu.BLOCK_ATLAS, id))).toList();
        var builder = new SimpleBakedModel.Builder(context.useAmbientOcclusion(), context.useBlockLight(),
                true, context.getTransforms(), overrides).particle(textures.getFirst());
        // Item models are loaded directly, with identity blockstate rotation.
        var consumer = new QuadBakingVertexConsumer();
        consumer.setShade(true);
        for (Face face : faces) {
            var sprite = textures.get(face.texture);
            var n = face.normal;
            consumer.setSprite(sprite);
            consumer.setDirection(Direction.getNearest(n.x, n.y, n.z));
            for (Vertex vertex : face.vertices) {
                var p = vertex.position;
                consumer.addVertex(p.x, p.y, p.z).setColor(255, 255, 255, 255)
                        .setNormal(n.x, n.y, n.z).setUv(sprite.getU(vertex.u), sprite.getV(vertex.v));
            }
            builder.addUnculledFace(consumer.bakeQuad());
        }
        var hint = context.getRenderTypeHint();
        return builder.build(hint == null ? RenderTypeGroup.EMPTY : context.getRenderType(hint));
    }
}
