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
import net.minecraft.world.item.crafting.RecipeManager;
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
    // CreateWorldScreen passes the loaded server resources to a new pack manager.
    // RecipeManager belongs to those resources and is replaced atomically on successful reload.
    private record Snapshot(Map<Shop, Map<ResourceLocation, Offer>> shops,
                            Map<Shop,Integer> files, Map<Shop,Integer> rejected, CaravanGoods.Settings caravan) {}
    private static final Map<RecipeManager, Snapshot> SNAPSHOTS = Collections.synchronizedMap(new WeakHashMap<>());
    private final RecipeManager owner;
    private final RegistryAccess registries;

    private TradeCatalog(RegistryAccess registries, RecipeManager owner) {
        super(new Gson(), "trade");
        this.registries = registries;
        this.owner=owner;
    }

    @SubscribeEvent
    public static void register(AddReloadListenerEvent event) {
        event.addListener(new TradeCatalog(event.getRegistryAccess(),event.getServerResources().getRecipeManager()));
    }

    public static Map<ResourceLocation, Offer> offers(MinecraftServer server, Shop shop) {
        var snapshot=SNAPSHOTS.get(server.getRecipeManager());
        return snapshot==null ? Map.of() : snapshot.shops.get(shop);
    }

    public static CaravanGoods.Settings caravanSettings(MinecraftServer server) {
        var snapshot=SNAPSHOTS.get(server.getRecipeManager());
        return snapshot==null ? null : snapshot.caravan;
    }

    public static String diagnostics(MinecraftServer server, Shop shop) {
        var snapshot=SNAPSHOTS.get(server.getRecipeManager());
        if (snapshot==null) return "нет снимка каталога";
        var offers=snapshot.shops.get(shop);
        long available=offers.values().stream().filter(o -> o.result().getItem().isEnabled(server.overworld().enabledFeatures())).count();
        return "файлов "+snapshot.files.get(shop)+", загружено "+offers.size()+", отклонено "+
                snapshot.rejected.get(shop)+", доступно "+available;
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler) {
        var catalog = new EnumMap<Shop, Map<ResourceLocation, Offer>>(Shop.class);
        var counts=new EnumMap<Shop,Integer>(Shop.class);
        var rejected=new EnumMap<Shop,Integer>(Shop.class);
        for (Shop shop : Shop.values()) {
            counts.put(shop,0);
            rejected.put(shop,0);
            var offers = new LinkedHashMap<ResourceLocation, Offer>();
            String prefix = shop.path + "/";
            files.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
                var file = entry.getKey();
                if (!file.getPath().startsWith(prefix)) return;
                counts.merge(shop,1,Integer::sum);
                try {
                    var offer = parse(registries, file, entry.getValue());
                    if (offer != null) offers.put(file, offer);
                } catch (IllegalArgumentException | com.google.gson.JsonParseException exception) {
                    rejected.merge(shop,1,Integer::sum);
                    LOGGER.warn("Ignoring invalid {} trade {}: {}", shop.path, file, exception.getMessage());
                }
            });
            catalog.put(shop, Collections.unmodifiableMap(offers));
        }
        SNAPSHOTS.put(owner,new Snapshot(Map.copyOf(catalog),counts,rejected,CaravanGoods.load(files.get(CaravanGoods.FILE))));
        LOGGER.info("FOOM trades: files {}, rejected {}, master {}, market {}",counts,rejected,
                catalog.get(Shop.MASTER).size(),catalog.get(Shop.MARKET).size());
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
