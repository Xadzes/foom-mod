package com.foom.world;

import com.foom.crystal.CrystalRegistry;
import com.foom.crystal.FireClusterBlock;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Opt-in measurement from fresh, fully generated chunks and a small save/restart check. */
final class FireClusterSurvey {
    private static final int SIDE = 16;
    private static final int FROM_X = 32;
    private static final int FROM_Z = -29;
    private static final Path REPORT = Path.of("fire-cluster-survey.json");

    static void run(MinecraftServer server, boolean reload) throws IOException {
        var level = server.overworld();
        if (reload) {
            var report = JsonParser.parseString(Files.readString(REPORT)).getAsJsonObject();
            if (report.get("seed").getAsLong() != level.getSeed()) throw new IllegalStateException("Survey seed changed");
            var snapshots = report.getAsJsonObject("snapshots");
            for (var entry : snapshots.entrySet()) {
                var pos = BlockPos.of(Long.parseLong(entry.getKey()));
                if (!level.getBlockState(pos).toString().equals(entry.getValue().getAsString())) {
                    throw new IllegalStateException("State changed after saving at " + pos);
                }
            }
            System.out.println("FOOM fire survey: verified " + snapshots.size() + " saved states after restart");
            server.halt(false);
            return;
        }
        var settings = ClusterWorldgenConfig.fireSettings();
        var layout = FireClusterPlacement.layout(level.getSeed(), settings.layout());
        var chunks = new LinkedHashMap<ChunkPos, ChunkAccess>();
        for (int z = FROM_Z - 1; z <= FROM_Z + SIDE; z++) {
            for (int x = FROM_X - 1; x <= FROM_X + SIDE; x++) {
                chunks.put(new ChunkPos(x, z), level.getChunk(x, z));
            }
            System.out.println("FOOM fire survey: decorated " + chunks.size() + " chunks including halo");
        }
        FireClusterPlacement.ChunkLookup lookup = (x, z) -> chunks.get(new ChunkPos(x, z));
        var fire = CrystalRegistry.FIRE_CLUSTER.get();
        var ether = CrystalRegistry.ETHER_CLUSTER.get();
        var snapshots = new HashMap<Long, String>();
        var allFire = new ArrayList<BlockPos>();
        var measured = new ArrayList<BlockPos>();
        int[] eligible = new int[2];
        int[] placed = new int[2];
        int[] pilotEligible = new int[2];
        int[] pilotPlaced = new int[2];
        int[] etherCount = {0};
        int wallCount = 0, fireChunks = 0, unsupported = 0;
        for (var entry : chunks.entrySet()) {
            var chunk = entry.getValue();
            scan(chunk, settings.layout().minY(), settings.layout().maxY(), pos -> {
                if (chunk.getBlockState(pos).is(fire)) allFire.add(pos.immutable());
            });
            if (!sample(entry.getKey())) continue;
            scan(chunk, -48, 64, pos -> {
                var state = chunk.getBlockState(pos);
                if (state.is(ether) && ++etherCount[0] <= 12) snapshots.put(pos.asLong(), state.toString());
            });
            int before = measured.size();
            for (var site : layout.sites(entry.getKey())) {
                var candidate = FireClusterPlacement.findCandidate(chunk, layout, site, settings.layout(),
                        state -> state.isAir() || state.is(fire));
                if (candidate == null) continue;
                var pos = candidate.pos();
                int group = FireClusterPlacement.hasLava(pos, settings.lavaRadius(), lookup) ? 1 : 0;
                boolean pilot = entry.getKey().x < FROM_X + 8 && entry.getKey().z < FROM_Z + 8;
                eligible[group]++;
                if (pilot) pilotEligible[group]++;
                var state = chunk.getBlockState(pos);
                if (state.is(fire)) {
                    placed[group]++;
                    if (pilot) pilotPlaced[group]++;
                    measured.add(pos);
                    if (measured.size() <= 12) snapshots.put(pos.asLong(), state.toString());
                    var facing = state.getValue(FireClusterBlock.FACING);
                    if (facing != Direction.UP) wallCount++;
                    if (facing != candidate.facing() || !state.canSurvive(level, pos)) unsupported++;
                }
            }
            if (measured.size() > before) fireChunks++;
        }
        long unexplained = allFire.stream().filter(pos -> sample(new ChunkPos(pos)) && !measured.contains(pos)).count();
        int spacing = 0;
        for (var first : measured) {
            for (var second : allFire) {
                if (!first.equals(second) && first.distSqr(second) < settings.layout().spacing() * settings.layout().spacing()) {
                    spacing++;
                }
            }
        }
        var nether = server.getLevel(Level.NETHER);
        int[] netherFire = {0};
        int netherChunks = 9;
        for (int z = 2; z < 5; z++) {
            for (int x = 2; x < 5; x++) {
                var chunk = nether.getChunk(x, z);
                scan(chunk, chunk.getMinBuildHeight(), chunk.getMaxBuildHeight() - 1, pos -> {
                    if (chunk.getBlockState(pos).is(fire)) netherFire[0]++;
                });
            }
        }
        var report = new LinkedHashMap<String, Object>();
        report.put("seed", level.getSeed());
        report.put("chunks", SIDE * SIDE);
        report.put("fireChunks", fireChunks);
        report.put("awayFromLava", counts(eligible[0], placed[0]));
        report.put("nearLava", counts(eligible[1], placed[1]));
        report.put("pilotFirst8x8", List.of(counts(pilotEligible[0], pilotPlaced[0]), counts(pilotEligible[1], pilotPlaced[1])));
        report.put("wallClusters", wallCount);
        report.put("etherClusters", etherCount[0]);
        report.put("netherChunks", netherChunks);
        report.put("netherClusters", netherFire[0]);
        report.put("unsupported", unsupported);
        report.put("unexplainedPlacements", unexplained);
        report.put("spacingViolations", spacing);
        report.put("snapshots", snapshots);
        Files.writeString(REPORT, new GsonBuilder().setPrettyPrinting().create().toJson(report));
        System.out.println("FOOM fire survey wrote " + REPORT.toAbsolutePath());
        if (unsupported != 0 || unexplained != 0 || spacing != 0 || netherFire[0] != 0 || measured.isEmpty()) {
            throw new IllegalStateException("Fire survey found an invalid placement. Inspect " + REPORT);
        }
        server.halt(false);
    }

    private static Map<String, Integer> counts(int eligible, int placed) {
        return Map.of("eligible", eligible, "placed", placed);
    }

    private static boolean sample(ChunkPos pos) {
        return pos.x >= FROM_X && pos.x < FROM_X + SIDE && pos.z >= FROM_Z && pos.z < FROM_Z + SIDE;
    }

    private static void scan(ChunkAccess chunk, int bottom, int top, Consumer<BlockPos> read) {
        var pos = new BlockPos.MutableBlockPos();
        for (int y = bottom; y <= top; y++) {
            for (int z = chunk.getPos().getMinBlockZ(); z <= chunk.getPos().getMaxBlockZ(); z++) {
                for (int x = chunk.getPos().getMinBlockX(); x <= chunk.getPos().getMaxBlockX(); x++) read.accept(pos.set(x, y, z));
            }
        }
    }

    private FireClusterSurvey() {}
}
