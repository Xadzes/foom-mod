package com.foom.world;

import com.foom.Foom;
import com.google.gson.GsonBuilder;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Unattended natural-spawn measurement. The embedded observer is the only player. */
@EventBusSubscriber(modid = Foom.MOD_ID)
public final class WildlifeSurvey {
    private static final boolean GUARD_ROUTE = "wildlife-guard-route".equals(System.getProperty("foom.clusterSurvey"));
    private static final boolean ENABLED = GUARD_ROUTE || "wildlife".equals(System.getProperty("foom.clusterSurvey"));
    private static final int PHASE = 600;
    private static final int WARMUP = 125;
    private static final int SITES = GUARD_ROUTE ? 4 : 2;
    private static final Map<String, Integer> COUNTS = new TreeMap<>();
    private static final HashSet<UUID> SEEN = new HashSet<>();
    private static final ArrayList<Double> TICKS = new ArrayList<>();
    private static final ArrayList<String> CENTERS = new ArrayList<>();
    private static int firstTick;
    private static int site;
    private static long tickStart;
    private static ServerPlayer observer;
    private static BlockPos center;

    static void start(MinecraftServer server) {
        startSite(server);
    }

    static void checkConfig(MinecraftServer server) throws IOException {
        var plains = server.overworld().registryAccess().registryOrThrow(Registries.BIOME)
                .getHolderOrThrow(Biomes.PLAINS).value().getMobSettings();
        var leaders = plains.getMobs(Foom.CATERPILLAR.get().getCategory()).unwrap();
        var monsters = plains.getMobs(Foom.FLYING_CRYSTALLIX.get().getCategory()).unwrap();
        var flying = monsters.stream().filter(entry -> entry.type == Foom.FLYING_CRYSTALLIX.get()).findFirst().orElseThrow();
        if (WildlifeConfig.foomWeight() != 0 || leaders.stream().anyMatch(entry -> entry.type == Foom.CATERPILLAR.get())
                || WildlifeConfig.flyingWeight() != 7 || flying.getWeight().asInt() != 7
                || flying.minCount != 1 || flying.maxCount != 1
                || WildlifeConfig.minHerd() != 4 || WildlifeConfig.maxHerd() != 4
                || WildlifeConfig.guardedShare() != 0.0) {
            throw new IllegalStateException("Wildlife config overrides did not apply");
        }
        String report = "Overridden spawn lists: no foom leader, flying Crystallix weight = 7 and group size = 1. "
                + "Herd bounds normalized to 4, guarded share = 0, maximum guards = 1.";
        Files.writeString(Path.of("wildlife-config-report.txt"), report);
        System.out.println("FOOM wildlife config: " + report);
        server.halt(false);
    }

    private static void startSite(MinecraftServer server) {
        var level = server.overworld();
        var target = site == 1 ? Biomes.FOREST : Biomes.PLAINS;
        var origin = switch (site) {
            case 0 -> new BlockPos(1456, 90, -128);
            case 1 -> new BlockPos(-1456, 90, 384);
            case 2 -> new BlockPos(-3500, 90, -1800);
            default -> new BlockPos(3600, 90, 2400);
        };
        var biome = level.findClosestBiome3d(b -> b.is(target), origin, 1536, 32, 32);
        if (biome == null) throw new IllegalStateException("No " + target.location() + " around " + origin);
        level.getChunkAt(biome.getFirst());
        center = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, biome.getFirst());
        CENTERS.add(target.location().getPath() + " " + center.toShortString());
        var chunk = new ChunkPos(center);
        for (int z = -3; z <= 3; z++) {
            for (int x = -3; x <= 3; x++) level.getChunk(chunk.x + x, chunk.z + z);
        }
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "WildlifeObserver"), false);
        observer = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        observer.connection = new ServerGamePacketListenerImpl(server, connection, observer, cookie);
        observer.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        observer.getAbilities().invulnerable = true;
        observer.setNoGravity(true);
        observer.setPos(center.getX() + 0.5, center.getY() + 5.0, center.getZ() + 0.5);
        level.addNewPlayer(observer);
        level.getRandom().setSeed(level.getSeed() ^ (21980L + site));
        level.setDayTime(6000);
        firstTick = server.getTickCount();
        System.out.println("FOOM wildlife survey: seed " + level.getSeed() + ", observation point " + center);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlacement(MobSpawnEvent.SpawnPlacementCheck event) {
        if (!ENABLED || !tracked(event.getEntityType()) || !natural(event.getSpawnType())) return;
        boolean pass = switch (event.getResult()) {
            case SUCCEED -> true;
            case FAIL -> false;
            case DEFAULT -> event.getDefaultResult();
        };
        count(id(event.getEntityType()) + ".placement." + (pass ? "pass" : "fail"));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!ENABLED || !(event.getEntity() instanceof Mob mob) || !tracked(mob.getType())
                || !event.getLevel().dimension().equals(Level.OVERWORLD) || !SEEN.add(mob.getUUID())) return;
        var reason = mob.getSpawnType();
        // The baseline adds herd companions with SPAWN_EGG internally. The observer never spawns entities.
        if (natural(reason) || reason == MobSpawnType.SPAWN_EGG) {
            count(id(mob.getType()) + ".joined." + reason.name());
            if (observer != null && mob.level() instanceof net.minecraft.server.level.ServerLevel level) {
                var pos = mob.blockPosition();
                var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
                if (chunk != null && pos.getY() >= chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        pos.getX() & 15, pos.getZ() & 15)) count(id(mob.getType()) + ".joined.surface");
            }
        }
    }

    @SubscribeEvent
    public static void beforeTick(ServerTickEvent.Pre event) {
        if (observer != null) tickStart = System.nanoTime();
    }

    @SubscribeEvent
    public static void afterTick(ServerTickEvent.Post event) throws IOException {
        if (observer == null) return;
        var server = event.getServer();
        int elapsed = server.getTickCount() - firstTick;
        if (elapsed == 100) {
            var state = server.overworld().getChunkSource().getLastSpawnState();
            System.out.println("FOOM wildlife survey: players " + server.overworld().players().size()
                    + ", spawnable chunks " + (state == null ? 0 : state.getSpawnableChunkCount())
                    + ", counts " + (state == null ? "none" : state.getMobCategoryCounts()));
        }
        if (elapsed < WARMUP) return;
        if (elapsed == WARMUP) server.tickRateManager().requestGameToSprint(2 * PHASE + 10);
        elapsed -= WARMUP;
        TICKS.add((System.nanoTime() - tickStart) / 1e6);
        if (elapsed == PHASE) server.overworld().setDayTime(18000);
        if (elapsed < 2 * PHASE) return;
        if (site + 1 < SITES) {
            endSite();
            server.tickRateManager().stopSprinting();
            site++;
            startSite(server);
            return;
        }
        var sorted = TICKS.stream().sorted().toList();
        String version = ModList.get().getModContainerById(Foom.MOD_ID).orElseThrow().getModInfo().getVersion().toString();
        var report = Map.of("seed", server.overworld().getSeed(), "sites", CENTERS, "ticks", SITES * 2 * PHASE,
                "version", version, "counts", COUNTS,
                "diagnostics", version.equals("0.7.14") ? Map.of() : WildlifeSpawnDiagnostics.snapshot(),
                "p95Mspt", sorted.get((int) ((sorted.size() - 1) * 0.95)),
                "meanMspt", sorted.stream().mapToDouble(Double::doubleValue).average().orElse(0));
        Path output = Path.of("wildlife-survey.json");
        Files.writeString(output, new GsonBuilder().setPrettyPrinting().create().toJson(report));
        System.out.println("FOOM wildlife survey: " + report);
        endSite();
        server.halt(false);
    }

    private static void endSite() {
        observer.serverLevel().removePlayerImmediately(observer, Entity.RemovalReason.DISCARDED);
        observer = null;
    }

    private static boolean tracked(net.minecraft.world.entity.EntityType<?> type) {
        return type == Foom.CATERPILLAR.get() || type == Foom.BONE_GUARDIAN_FOOM.get()
                || type == Foom.CRYSTALLIX.get() || type == Foom.FLYING_CRYSTALLIX.get();
    }

    private static boolean natural(MobSpawnType reason) {
        return reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION;
    }

    private static String id(net.minecraft.world.entity.EntityType<?> type) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
    }

    private static void count(String key) {
        COUNTS.merge(key, 1, Integer::sum);
    }
}
