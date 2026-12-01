package com.foom.world;

import com.foom.Foom;
import com.foom.crystal.CrystalRegistry;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** Opt-in world generation measurement, loaded only with test sources. */
@EventBusSubscriber(modid = Foom.MOD_ID)
public final class ClusterSurvey {
    private static final int SIDE = 20;
    private static final int FROM_X = 32;
    private static final int FROM_Z = -29;

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent event) throws IOException {
        String order = System.getProperty("foom.clusterSurvey");
        if (order == null) return;
        if (order.equals("wildlife") || order.equals("wildlife-guard-route")) {
            WildlifeSurvey.start(event.getServer());
            return;
        }
        if (order.equals("wildlife-config")) {
            WildlifeSurvey.checkConfig(event.getServer());
            return;
        }
        if (order.equals("fire") || order.equals("fire-reload")) {
            FireClusterSurvey.run(event.getServer(), order.equals("fire-reload"));
            return;
        }
        if (order.equals("ecology") || order.equals("ecology-reload")) {
            CrystalEcologySurvey.run(event.getServer(), order.equals("ecology-reload"));
            return;
        }
        var server = event.getServer();
        var level = server.overworld();
        var positions = new ArrayList<ChunkPos>();
        int halo = Math.max(2, (2 * ClusterWorldgenConfig.settings(CrystalClusterWorldgen.ETHER).radius() + 15) / 16);
        for (int dz = -halo; dz < SIDE + halo; dz++) {
            for (int dx = -halo; dx < SIDE + halo; dx++) positions.add(new ChunkPos(FROM_X + dx, FROM_Z + dz));
        }
        if (order.equals("reverse")) Collections.reverse(positions);
        var chunks = new HashMap<ChunkPos, ChunkAccess>();
        for (ChunkPos pos : positions) {
            chunks.put(pos, level.getChunkSource().getChunk(pos.x, pos.z, ChunkStatus.FULL, true));
            if (chunks.size() % 100 == 0) System.out.println("FOOM cluster survey: "+chunks.size()+" decorated chunks");
        }
        var report = survey(level, chunks);
        report.put("order", order);
        var output = Path.of("survey-"+level.getSeed()+"-"+order+".json");
        Files.writeString(output, new GsonBuilder().setPrettyPrinting().create().toJson(report));
        System.out.println("FOOM cluster survey wrote "+output.toAbsolutePath());
        server.halt(false);
    }

    private static Map<String,Object> survey(ServerLevel level, Map<ChunkPos, ChunkAccess> chunks) {
        var id = CrystalClusterWorldgen.ETHER;
        var settings = ClusterWorldgenConfig.settings(id);
        var layout = new ClusterLayout(level.getSeed(), id.toString().hashCode(), settings);
        var centers = new ArrayList<BlockPos>();
        var measured = new ArrayList<BlockPos>();
        var heights = new TreeMap<Integer,Integer>();
        int iron = 0, exposed = 0, ironChunks = 0, exposedChunks = 0, clusterChunks = 0;
        int sites = 0, terrainProbes = 0, unmatched = 0, unsupported = 0;
        for (var entry : chunks.entrySet()) {
            var chunkPos = entry.getKey();
            var chunk = entry.getValue();
            boolean sample = chunkPos.x >= FROM_X && chunkPos.x < FROM_X+SIDE
                    && chunkPos.z >= FROM_Z && chunkPos.z < FROM_Z+SIDE;
            var local = new HashSet<BlockPos>();
            boolean anyIron = false, anyExposed = false;
            var pos = new BlockPos.MutableBlockPos();
            for (int z = chunkPos.getMinBlockZ(); z <= chunkPos.getMaxBlockZ(); z++) {
                for (int x = chunkPos.getMinBlockX(); x <= chunkPos.getMaxBlockX(); x++) {
                    for (int y = settings.minY(); y <= settings.maxY(); y++) {
                        var state = chunk.getBlockState(pos.set(x, y, z));
                        if (state.is(CrystalRegistry.ETHER_CLUSTER.get())) {
                            centers.add(pos.immutable());
                            if (sample) {
                                measured.add(pos.immutable());
                                local.add(pos.immutable());
                                heights.merge(y, 1, Integer::sum);
                                if (!settings.supports(chunk.getBlockState(pos.below()))) unsupported++;
                            }
                        } else if (sample && (state.is(Blocks.IRON_ORE) || state.is(Blocks.DEEPSLATE_IRON_ORE))) {
                            iron++;
                            anyIron = true;
                            if (adjacentToAir(chunks, pos)) {
                                exposed++;
                                anyExposed = true;
                            }
                        }
                    }
                }
            }
            if (!sample) continue;
            if (!local.isEmpty()) clusterChunks++;
            if (anyIron) ironChunks++;
            if (anyExposed) exposedChunks++;
            List<ClusterLayout.Site> searchAreas = layout.sites(chunkPos);
            sites += searchAreas.size();
            for (var site : searchAreas) {
                probes:
                for (var probe : layout.probes(site)) {
                    terrainProbes++;
                    for (int y = probe.top(); y >= probe.bottom(); y--) {
                        if (local.remove(pos.set(probe.x(),y,probe.z()))) break probes;
                    }
                }
            }
            unmatched += local.size();
        }
        measured.sort(BlockPos::compareTo);
        int spacingViolations = 0;
        double nearest = Double.POSITIVE_INFINITY;
        var checked = new HashSet<BlockPos>();
        Set<BlockPos> overloaded = new HashSet<>();
        int radius = settings.radius();
        for (BlockPos center : measured) {
            var nearby = new ArrayList<BlockPos>();
            for (BlockPos other : centers) {
                double squared = center.distSqr(other);
                if (squared <= 4*radius*radius) nearby.add(other);
                if (squared == 0) continue;
                nearest = Math.min(nearest, squared);
                if (squared < settings.spacing()*settings.spacing()
                        && (!measured.contains(other) || center.compareTo(other) < 0)) spacingViolations++;
            }
            for (BlockPos scan : BlockPos.betweenClosed(center.offset(-radius,-radius,-radius),
                    center.offset(radius,radius,radius))) {
                if (scan.distSqr(center) > radius*radius || !checked.add(scan.immutable())) continue;
                if (nearby.stream().filter(point -> scan.distSqr(point) <= radius*radius)
                        .limit(settings.density()+1L).count() > settings.density()) overloaded.add(scan.immutable());
            }
        }
        var report = new LinkedHashMap<String,Object>();
        report.put("seed", level.getSeed());
        report.put("chunks", SIDE*SIDE);
        report.put("scheduledCandidates", SIDE*SIDE*settings.attempts());
        report.put("reservedSites", sites);
        report.put("terrainProbesReconstructed", terrainProbes);
        report.put("clusters", measured.size());
        report.put("chunksWithClusters", clusterChunks);
        report.put("heightHistogram", heights);
        report.put("nearest", Double.isFinite(nearest) ? Math.sqrt(nearest) : null);
        report.put("spacingViolations", spacingViolations);
        report.put("densityViolations", overloaded.size());
        if (settings.density() == 2) {
            report.put("continuousDensityViolations", violatingTriples(centers,new HashSet<>(measured),radius));
        }
        report.put("unsupported", unsupported);
        report.put("placementOutsideCandidateList", unmatched);
        report.put("ironBlocks", iron);
        report.put("exposedIronBlocks", exposed);
        report.put("chunksWithIron", ironChunks);
        report.put("chunksWithExposedIron", exposedChunks);
        report.put("clusterPositions", measured.stream().map(p -> List.of(p.getX(),p.getY(),p.getZ())).toList());
        return report;
    }

    private static int violatingTriples(List<BlockPos> centers, Set<BlockPos> sample, int radius) {
        int count = 0;
        int diameterSquared = 4*radius*radius;
        for (int i = 0; i < centers.size(); i++) {
            BlockPos a = centers.get(i);
            for (int j = i+1; j < centers.size(); j++) {
                BlockPos b = centers.get(j);
                double ab = a.distSqr(b);
                if (ab > diameterSquared) continue;
                for (int k = j+1; k < centers.size(); k++) {
                    BlockPos c = centers.get(k);
                    double ac = a.distSqr(c), bc = b.distSqr(c);
                    if (ac > diameterSquared || bc > diameterSquared
                            || !(sample.contains(a) || sample.contains(b) || sample.contains(c))) continue;
                    double longest = Math.max(ab,Math.max(ac,bc));
                    // The enclosing sphere uses the longest side as diameter for an obtuse
                    // triangle, otherwise its radius is the circumradius in the triangle plane.
                    double radiusSquared = 2*longest >= ab+ac+bc ? longest/4
                            : ab*ac*bc / (2*(ab*ac+ab*bc+ac*bc)-ab*ab-ac*ac-bc*bc);
                    if (radiusSquared <= radius*radius) count++;
                }
            }
        }
        return count;
    }

    private static boolean adjacentToAir(Map<ChunkPos, ChunkAccess> chunks, BlockPos pos) {
        for (Direction direction : Direction.values()) {
            BlockPos neighbor = pos.relative(direction);
            if (chunks.get(new ChunkPos(neighbor)).getBlockState(neighbor).isAir()) return true;
        }
        return false;
    }

    private ClusterSurvey() {}
}
