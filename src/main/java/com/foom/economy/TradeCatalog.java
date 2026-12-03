package com.foom.economy;

import com.foom.Foom;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import org.slf4j.Logger;

@EventBusSubscriber(modid = Foom.MOD_ID)
public final class TradeCatalog extends SimpleJsonResourceReloadListener {
    public enum Shop {
        MASTER("master"), MARKET("market");

        private final String path;

        Shop(String path) {
            this.path = path;
        }
    }

    public record Offer(ResourceLocation id, ItemStack result, int price, String category, int stock) {
        public Offer(ResourceLocation id, ItemStack result, int price, String category) {
            this(id, result, price, category, -1);
        }

        public Offer {
            result = result.copy();
        }

        @Override
        public ItemStack result() {
            return result.copy();
        }
    }

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<ResourceManager, Map<Shop, Map<ResourceLocation, Offer>>> SNAPSHOTS =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<ResourceManager, CaravanGoods.Settings> CARAVAN_SETTINGS =
            Collections.synchronizedMap(new WeakHashMap<>());
    private final RegistryAccess registries;

    private TradeCatalog(RegistryAccess registries) {
        super(new Gson(), "trade");
        this.registries = registries;
    }

    @SubscribeEvent
    public static void register(AddReloadListenerEvent event) {
        event.addListener(new TradeCatalog(event.getRegistryAccess()));
    }

    public static Map<ResourceLocation, Offer> offers(MinecraftServer server, Shop shop) {
        return SNAPSHOTS.getOrDefault(server.getResourceManager(), Map.of()).getOrDefault(shop, Map.of());
    }

    public static CaravanGoods.Settings caravanSettings(MinecraftServer server) {
        return CARAVAN_SETTINGS.get(server.getResourceManager());
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler) {
        var catalog = new EnumMap<Shop, Map<ResourceLocation, Offer>>(Shop.class);
        for (Shop shop : Shop.values()) {
            var offers = new LinkedHashMap<ResourceLocation, Offer>();
            String prefix = shop.path + "/";
            files.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
                var file = entry.getKey();
                if (!file.getPath().startsWith(prefix)) return;
                try {
                    var offer = parse(registries, file, entry.getValue());
                    if (offer != null) offers.put(file, offer);
                } catch (IllegalArgumentException | com.google.gson.JsonParseException exception) {
                    LOGGER.warn("Ignoring invalid {} trade {}: {}", shop.path, file, exception.getMessage());
                }
            });
            catalog.put(shop, Collections.unmodifiableMap(offers));
        }
        SNAPSHOTS.put(resources, Map.copyOf(catalog));
        CARAVAN_SETTINGS.put(resources, CaravanGoods.load(files.get(CaravanGoods.FILE)));
    }

    static Offer parse(RegistryAccess registries, ResourceLocation id, JsonElement json) {
        var object = GsonHelper.convertToJsonObject(json, "trade offer");
        if (!GsonHelper.getAsBoolean(object, "enabled", true)) return null;
        int price = GsonHelper.getAsInt(object, "price");
        String category = GsonHelper.getAsString(object, "category");
        if (price <= 0 || !category.matches("[a-z][a-z0-9_]{0,63}")) {
            throw new IllegalArgumentException("Expected a positive price and a category key");
        }
        var stack = ItemStack.STRICT_CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, registries),
                GsonHelper.getAsJsonObject(object, "result")).getOrThrow(IllegalArgumentException::new);
        if (stack.is(FoomEconomy.FOOM_COIN.get())) throw new IllegalArgumentException("Cannot sell Fumar");
        return new Offer(id, stack, price, category);
    }
}
