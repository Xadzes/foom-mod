package com.foom.world;

import com.foom.Foom;
import com.mojang.logging.LogUtils;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = Foom.MOD_ID)
public final class WildlifeSpawnDiagnostics {
    private static final Map<String, LongAdder> COUNTS = new ConcurrentHashMap<>();

    public static void add(String key, int amount) {
        COUNTS.computeIfAbsent(key, ignored -> new LongAdder()).add(amount);
    }

    public static void count(String key) { add(key, 1); }

    public static void reject(EntityType<?> type, String reason) {
        if (type == Foom.CATERPILLAR.get() || type == Foom.CRYSTALLIX.get() || type == Foom.FLYING_CRYSTALLIX.get()) {
            count(BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath() + "." + reason);
        }
    }

    public static Map<String, Long> snapshot() {
        var result = new TreeMap<String, Long>();
        COUNTS.forEach((key, count) -> result.put(key, count.sum()));
        return result;
    }

    @SubscribeEvent
    public static void reset(ServerAboutToStartEvent event) { COUNTS.clear(); }

    @SubscribeEvent
    public static void log(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 1200 == 0 && WildlifeConfig.logDiagnostics()
                && event.getServer().getLevel(Level.OVERWORLD) != null) {
            LogUtils.getLogger().info("FOOM wildlife counters: {}", snapshot());
        }
    }

    private WildlifeSpawnDiagnostics() {}
}
