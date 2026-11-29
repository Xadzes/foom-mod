package com.foom.client;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

record StudioMaterial(ResourceLocation texture, Mode mode, String tint, List<Layer> layers) {
    enum Mode {
        INHERIT, SOLID, CUTOUT, TRANSLUCENT;

        RenderType renderType(ResourceLocation texture, boolean outlined, boolean faded) {
            if (outlined) return RenderType.outline(texture);
            if (faded || this == TRANSLUCENT) return RenderType.entityTranslucent(texture);
            return this == SOLID ? RenderType.entitySolid(texture) : RenderType.entityCutoutNoCull(texture);
        }
    }

    record Layer(ResourceLocation texture, boolean emissive, String tint) {}

    static StudioMaterial read(JsonObject definition, ResourceManager resources, String context) {
        requireKeys(definition, Set.of("texture", "mode", "tint", "layers"), context);
        ResourceLocation texture = definition.has("texture") ? texture(definition, resources, context) : null;
        String blend = string(definition, "mode", "inherit");
        Mode mode;
        try {
            mode = Mode.valueOf(blend.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException error) {
            throw new IllegalArgumentException(context + ": unknown draw mode " + blend, error);
        }
        String tint = tint(definition, "inherit", context);
        List<Layer> layers = new ArrayList<>();
        if (definition.has("layers")) {
            for (var entry : definition.getAsJsonArray("layers")) {
                var layer = entry.getAsJsonObject();
                requireKeys(layer, Set.of("texture", "emissive", "tint"), context);
                layers.add(new Layer(texture(layer, resources, context),
                        layer.has("emissive") && layer.get("emissive").getAsBoolean(), tint(layer, "white", context)));
            }
        }
        return new StudioMaterial(texture, mode, tint, List.copyOf(layers));
    }

    static void requireKeys(JsonObject object, Set<String> allowed, String context) {
        for (String key : object.keySet()) {
            if (!allowed.contains(key)) throw new IllegalArgumentException(context + ": unknown field " + key);
        }
    }

    private static ResourceLocation texture(JsonObject object, ResourceManager resources, String context) {
        if (!object.has("texture")) throw new IllegalArgumentException(context + ": expected PNG texture");
        var id = ResourceLocation.parse(object.get("texture").getAsString());
        if (!id.getPath().startsWith("textures/") || !id.getPath().endsWith(".png") || resources.getResource(id).isEmpty()) {
            throw new IllegalArgumentException(context + ": missing PNG texture " + id);
        }
        return id;
    }

    private static String tint(JsonObject object, String fallback, String context) {
        String tint = string(object, "tint", fallback);
        if (!Set.of("inherit", "white", "genetic.body", "genetic.glow", "genetic.eyes", "elemental").contains(tint)
                && !tint.matches("#[a-fA-F0-9]{6}")) {
            throw new IllegalArgumentException(context + ": unknown tint channel " + tint);
        }
        return tint;
    }

    private static String string(JsonObject object, String key, String fallback) {
        return object.has(key) ? object.get(key).getAsString() : fallback;
    }
}
