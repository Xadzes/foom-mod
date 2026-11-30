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
    private static final int FROM_X = 32;
    private static final int FROM_Z = -29;

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent event) throws IOException {
        String order = System.getProperty("foom.clusterSurvey");
        if (order == null) return;
        int side = Integer.getInteger("foom.clusterSurveySide", 20);
        var server = event.getServer();
        var level = server.overworld();
        var positions = new ArrayList<ChunkPos>();
        var settings = ClusterWorldgenConfig.settings(CrystalClusterWorldgen.ETHER);
        int halo = (Math.max(2 * settings.radius(), settings.spacing()) + 15) / 16;
        for (int dz = -halo; dz < side + halo; dz++) {
            for (int dx = -halo; dx < side + halo; dx++) positions.add(new ChunkPos(FROM_X + dx, FROM_Z + dz));
        }
        if (order.equals("reverse")) Collections.reverse(positions);
        var chunks = new HashMap<ChunkPos, ChunkAccess>();
        for (ChunkPos pos : positions) {
            chunks.put(pos, level.getChunkSource().getChunk(pos.x, pos.z, ChunkStatus.FULL, true));
            if (chunks.size() % 100 == 0) System.out.println("FOOM cluster survey: "+chunks.size()+" decorated chunks");
        }
        var report = survey(level, chunks, side);
        report.put("order", order);
        var output = Path.of("survey-"+level.getSeed()+"-"+order+".json");
        Files.writeString(output, new GsonBuilder().setPrettyPrinting().create().toJson(report));
        System.out.println("FOOM cluster survey wrote "+output.toAbsolutePath());
        server.halt(false);
    }

    private static Map<String,Object> survey(ServerLevel level, Map<ChunkPos, ChunkAccess> chunks, int side) {
        var id = CrystalClusterWorldgen.ETHER;
        var settings = ClusterWorldgenConfig.settings(id);
        var layout = new ClusterLayout(level.getSeed(), id.toString().hashCode(), settings);
        var centers = new ArrayList<BlockPos>();
        var measured = new ArrayList<BlockPos>();
        var heights = new TreeMap<Integer,Integer>();
        int iron = 0, exposed = 0, ironChunks = 0, exposedChunks = 0, clusterChunks = 0;
        int sites = 0, availableProbes = 0, visitedProbes = 0, unmatched = 0, unsupported = 0;
        for (var entry : chunks.entrySet()) {
            var chunkPos = entry.getKey();
            var chunk = entry.getValue();
            boolean sample = chunkPos.x >= FROM_X && chunkPos.x < FROM_X+side
                    && chunkPos.z >= FROM_Z && chunkPos.z < FROM_Z+side;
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
                var probes = layout.probes(site);
                availableProbes += probes.size();
                // Each area stops at its first placement. Saved centers identify those stopping points.
                probes:
                for (var probe : probes) {
                    visitedProbes++;
                    for (int y = probe.top(); y >= probe.bottom(); y--) {
                        if (local.remove(pos.set(probe.x(),y,probe.z()))) break probes;
                    }
                }
            }
            unmatched += local.size();
        }
        measured.sort(BlockPos::compareTo);
        int spacingViolations = 0;
        int potentialDensityTriples = 0;
        double nearest = Double.POSITIVE_INFINITY;
        var checked = new HashSet<BlockPos>();
        Set<BlockPos> sampleCenters = new HashSet<>(measured);
        Set<BlockPos> overloaded = new HashSet<>();
        int radius = settings.radius();
        int diameterSquared = 4 * radius * radius;
        for (BlockPos center : measured) {
            var nearby = new ArrayList<BlockPos>();
            for (BlockPos other : centers) {
                double squared = center.distSqr(other);
                if (squared <= diameterSquared) nearby.add(other);
                if (squared == 0) continue;
                nearest = Math.min(nearest, squared);
                if (squared < settings.spacing()*settings.spacing()
                        && (!sampleCenters.contains(other) || center.compareTo(other) < 0)) spacingViolations++;
            }
            if (settings.density() == 2) {
                // An upper bound for all sphere centers, including those between block coordinates.
                var peers = nearby.stream().filter(other -> !other.equals(center)
                        && (!sampleCenters.contains(other) || center.compareTo(other) < 0)).toList();
                for (int a = 0; a < peers.size(); a++) {
                    for (int b = a + 1; b < peers.size(); b++) {
                        if (peers.get(a).distSqr(peers.get(b)) <= diameterSquared) potentialDensityTriples++;
                    }
                }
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
        report.put("chunks", side*side);
        report.put("searchAreas", sites);
        report.put("candidateProbesAvailable", availableProbes);
        report.put("candidateProbesVisited", visitedProbes);
        report.put("successfulPlacements", measured.size() - unmatched);
        report.put("clusters", measured.size());
        report.put("chunksWithClusters", clusterChunks);
        report.put("heightHistogram", heights);
        report.put("nearest", Double.isFinite(nearest) ? Math.sqrt(nearest) : null);
        report.put("spacingViolations", spacingViolations);
        report.put("densityViolations", overloaded.size());
        if (settings.density() == 2) report.put("potentialDensityTriples", potentialDensityTriples);
        report.put("unsupported", unsupported);
        report.put("placementOutsideCandidateList", unmatched);
        report.put("ironBlocks", iron);
        report.put("exposedIronBlocks", exposed);
        report.put("chunksWithIron", ironChunks);
        report.put("chunksWithExposedIron", exposedChunks);
        report.put("clusterPositions", measured.stream().map(p -> List.of(p.getX(),p.getY(),p.getZ())).toList());
        return report;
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
