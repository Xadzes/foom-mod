package com.foom.client;

import com.foom.Foom;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

final class StudioVisuals {
    private StudioVisuals() {}

    static ResourceLocation definition(String tree, String variant) {
        return ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "anatomy/visuals/" + tree + "/" + variant + ".json");
    }

    static JsonObject read(ResourceManager resources, ResourceLocation id) {
        try (var reader = resources.openAsReader(id)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load " + id, e);
        }
    }

    static void apply(ResourceManager resources, ResourceLocation id, JsonObject model,
                      Map<String, StudioMaterial> materials) {
        if (resources.getResource(id).isEmpty()) return;
        JsonObject definition = read(resources, id);
        StudioMaterial.requireKeys(definition, Set.of("parts", "materials"), id.toString());
        JsonObject parts = definition.getAsJsonObject("parts");
        if (parts != null) {
            for (var entry : parts.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
                String path = entry.getKey();
                String context = id + "/" + path;
                JsonObject binding = entry.getValue().getAsJsonObject();
                StudioMaterial.requireKeys(binding, Set.of("model", "part"), context);
                ResourceLocation sourceId = ResourceLocation.parse(binding.get("model").getAsString());
                JsonObject source = read(resources, sourceId);
                if (!source.has("format") || !source.get("format").getAsString().equals("foom:studio_component/1")) {
                    throw new IllegalArgumentException(context + ": bake " + sourceId + " with studio-component.mjs");
                }
                JsonObject replacement = part(source, binding.get("part").getAsString(), context).deepCopy();
                JsonObject current = part(model, path, context);
                requireBindings(current, replacement, context);
                replacement.add("pivot", current.get("pivot"));
                replacement.add("angles", current.get("angles"));
                int separator = path.lastIndexOf('/');
                JsonObject parent = separator < 0 ? model : part(model, path.substring(0, separator), context);
                parent.getAsJsonObject("children").add(path.substring(separator + 1), replacement);
            }
        }
        JsonObject definitions = definition.getAsJsonObject("materials");
        if (definitions != null) {
            for (var entry : definitions.entrySet()) {
                String context = id + "/" + entry.getKey();
                part(model, entry.getKey(), context);
                materials.put(entry.getKey(), StudioMaterial.read(entry.getValue().getAsJsonObject(), resources, context));
            }
        }
    }

    static Map<String, StudioMaterial> materials(ResourceManager resources, String tree, String variant, JsonObject model) {
        Map<String, StudioMaterial> materials = new LinkedHashMap<>();
        apply(resources, definition(tree, "default"), model, materials);
        if (!variant.equals("default")) apply(resources, definition(tree, variant), model, materials);
        return materials;
    }

    private static JsonObject part(JsonObject model, String path, String context) {
        JsonObject current = model;
        for (String name : path.split("/", -1)) {
            JsonObject children = current.getAsJsonObject("children");
            if (children == null || !children.has(name)) {
                throw new IllegalArgumentException(context + ": unknown model group " + path);
            }
            current = children.getAsJsonObject(name);
        }
        return current;
    }

    private static void requireBindings(JsonObject old, JsonObject replacement, String context) {
        JsonObject children = replacement.getAsJsonObject("children");
        for (var child : old.getAsJsonObject("children").entrySet()) {
            if (children == null || !children.has(child.getKey())) {
                throw new IllegalArgumentException(context + ": replacement lacks binding " + child.getKey());
            }
            requireBindings(child.getValue().getAsJsonObject(), children.getAsJsonObject(child.getKey()), context + "/" + child.getKey());
        }
    }
}
