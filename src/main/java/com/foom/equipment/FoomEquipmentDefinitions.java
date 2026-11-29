package com.foom.equipment;

import com.foom.Foom;
import com.foom.equipment.EquipmentLayout.Category;
import com.foom.equipment.EquipmentLayout.Point;
import com.foom.item.FoomUpgradeItem;
import com.foom.item.FoomUpgradeItem.Upgrade;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class FoomEquipmentDefinitions {
    private static final String PATH = "/data/foom/equipment/modules.json";
    private static final Map<ResourceLocation, Definition> DEFINITIONS = read();

    private FoomEquipmentDefinitions() {}

    public record Definition(Category category, Set<Point> slots, Set<Point> reserves,
                             boolean flightCompatible, boolean registerItem, Upgrade upgrade) {}

    public static Definition forItem(Item item) {
        return DEFINITIONS.get(BuiltInRegistries.ITEM.getKey(item));
    }

    public static boolean hasUpgrade(Item item, Upgrade upgrade) {
        if (item instanceof FoomUpgradeItem stock) return stock.upgrade() == upgrade;
        Definition definition = forItem(item);
        return definition != null && definition.upgrade() == upgrade;
    }

    public static Set<Point> reservedMounts(ItemStack stack, FoomEquipmentItem item, Definition definition) {
        Set<Point> declared = item.extraMounts(stack);
        if (definition == null || definition.reserves().isEmpty()) return declared;
        if (declared.isEmpty()) return definition.reserves();
        var combined = EnumSet.noneOf(Point.class);
        combined.addAll(definition.reserves());
        combined.addAll(declared);
        return combined;
    }

    public static void registerItems(DeferredRegister.Items items) {
        registerItems(items, DEFINITIONS);
    }

    static void registerItems(DeferredRegister.Items items, Map<ResourceLocation, Definition> definitions) {
        definitions.forEach((id, definition) -> {
            if (definition.registerItem()) {
                items.register(id.getPath(), () -> new DefinedEquipmentItem(definition.category()));
            }
        });
    }

    static Map<ResourceLocation, Definition> parse(JsonArray rows) {
        var definitions = new LinkedHashMap<ResourceLocation, Definition>();
        for (var element : rows) {
            var row = element.getAsJsonObject();
            var name = row.get("id").getAsString();
            try {
                var id = ResourceLocation.parse(name);
                if (!id.getNamespace().equals(Foom.MOD_ID) || definitions.containsKey(id)) {
                    throw new IllegalArgumentException("Invalid namespace or duplicate item ID");
                }
                var category = Category.valueOf(row.get("category").getAsString());
                var slots = points(row, "slots");
                var reserves = points(row, "reserves");
                boolean register = row.has("register_item") && row.get("register_item").getAsBoolean();
                boolean flight = !row.has("flight_compatible") || row.get("flight_compatible").getAsBoolean();
                Upgrade upgrade = row.has("upgrade") ? Upgrade.valueOf(row.get("upgrade").getAsString()) : null;
                if (slots.isEmpty() || !Collections.disjoint(slots, reserves)) {
                    throw new IllegalArgumentException("Placement slots must be present and separate from reservations");
                }
                if (register && (category == Category.SADDLE || category == Category.CARGO)) {
                    throw new IllegalArgumentException("This category requires a dedicated item implementation");
                }
                if (upgrade != null && category != Category.UPGRADE) {
                    throw new IllegalArgumentException("Only equipment of category UPGRADE can bind an upgrade");
                }
                definitions.put(id, new Definition(category, slots, reserves, flight, register, upgrade));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException(PATH + " " + name + ": " + e.getMessage(), e);
            }
        }
        return Collections.unmodifiableMap(definitions);
    }

    private static Set<Point> points(JsonObject row, String key) {
        var values = EnumSet.noneOf(Point.class);
        if (row.has(key)) for (var element : row.getAsJsonArray(key)) {
            var id = element.getAsString();
            var point = Point.byId(id);
            if (point == null || !values.add(point)) {
                throw new IllegalArgumentException("Unknown or duplicate point in " + key + ": " + id);
            }
        }
        return Set.copyOf(values);
    }

    private static Map<ResourceLocation, Definition> read() {
        try (var stream = FoomEquipmentDefinitions.class.getResourceAsStream(PATH)) {
            if (stream == null) throw new IllegalStateException("Missing " + PATH);
            return parse(JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonArray());
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + PATH, e);
        }
    }

    private static final class DefinedEquipmentItem extends Item implements FoomEquipmentItem {
        private final Category category;

        DefinedEquipmentItem(Category category) {
            super(new Properties().stacksTo(1));
            this.category = category;
        }

        @Override public Category equipmentCategory() { return category; }
    }
}
