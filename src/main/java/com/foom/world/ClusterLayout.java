package com.foom.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;

/** A terrain-independent reservation layout. It never reads a neighboring chunk. */
final class ClusterLayout {
    private static final int SEARCH = 4;
    private static final int HEIGHT_STRATUM = 24;
    private static final List<BlockPos> COLUMNS = columns();

    record Site(BlockPos center, long priority, long probeSeed, int index, ChunkPos owner) {}
    record Probe(int x, int z, int top, int bottom) {}

    private final long seed;
    private final ClusterWorldgenConfig.Settings settings;
    private final int[] heights;
    private final int siteCount;

    ClusterLayout(long seed, int salt, ClusterWorldgenConfig.Settings settings) {
        this.seed = mix(seed ^ salt);
        this.settings = settings;
        int span = Math.max(0, settings.maxY() - settings.minY() + 1);
        int favored = Math.max(0, Math.min(settings.maxY(), settings.favoredMax())
                - Math.max(settings.minY(), settings.favoredMin()) + 1);
        heights = new int[span + favored * (settings.favoredWeight() - 1)];
        int index = 0;
        for (int y = settings.minY(); y <= settings.maxY(); y++) {
            int weight = y >= settings.favoredMin() && y <= settings.favoredMax() ? settings.favoredWeight() : 1;
            for (int n = 0; n < weight; n++) heights[index++] = y;
        }
        siteCount = Math.min(settings.attempts(), (span + HEIGHT_STRATUM - 1) / HEIGHT_STRATUM);
    }

    List<Site> acceptedSites(ChunkPos chunk) {
        List<Site> own = sites(chunk);
        if (own.isEmpty()) return own;
        List<Site> competitors = new ArrayList<>(own);
        int reach = Math.max(2 * settings.radius(), settings.spacing()) + 2 * SEARCH;
        int chunks = (reach + 15) / 16;
        for (int dz = -chunks; dz <= chunks; dz++) {
            for (int dx = -chunks; dx <= chunks; dx++) {
                if (dx != 0 || dz != 0) competitors.addAll(sites(new ChunkPos(chunk.x + dx, chunk.z + dz)));
            }
        }
        return own.stream().filter(site -> accepted(site, competitors)).toList();
    }

    private boolean accepted(Site site, List<Site> competitors) {
        int higherRanked = 0;
        int separation = settings.spacing() + 2 * SEARCH;
        int diameter = 2 * (settings.radius() + SEARCH);
        // If N+1 final positions fit in one sphere, every pair is at most its diameter apart.
        // Allow for both probe offsets, then the lowest ranked reservation always loses.
        for (Site other : competitors) {
            if (!outranks(other, site)) continue;
            double squared = other.center().distSqr(site.center());
            if (squared < separation * separation) return false;
            if (squared <= diameter * diameter && ++higherRanked >= settings.density()) return false;
        }
        return true;
    }

    private static boolean outranks(Site a, Site b) {
        int rank = Long.compareUnsigned(a.priority(), b.priority());
        if (rank != 0) return rank < 0;
        if (a.owner().x != b.owner().x) return a.owner().x < b.owner().x;
        if (a.owner().z != b.owner().z) return a.owner().z < b.owner().z;
        return a.index() < b.index();
    }

    private List<Site> sites(ChunkPos chunk) {
        List<Site> result = new ArrayList<>(siteCount);
        long chunkSeed = mix(seed ^ chunk.toLong());
        for (int i = 0; i < siteCount; i++) {
            long siteSeed = mix(chunkSeed + 0x9e3779b97f4a7c15L * (i + 1));
            var random = RandomSource.create(siteSeed);
            int lo = i * heights.length / siteCount;
            int hi = (i + 1) * heights.length / siteCount;
            int y = heights[lo + random.nextInt(hi - lo)];
            result.add(new Site(chunk.getBlockAt(random.nextInt(16), y, random.nextInt(16)),
                    mix(siteSeed), random.nextLong(), i, chunk));
        }
        return result;
    }

    List<Probe> probes(Site site) {
        int budget = (settings.attempts() + siteCount - 1 - site.index()) / siteCount;
        List<Probe> result = new ArrayList<>(budget);
        List<BlockPos> offsets = new ArrayList<>(COLUMNS);
        var random = RandomSource.create(site.probeSeed());
        while (!offsets.isEmpty() && result.size() < budget) {
            int index = random.nextInt(offsets.size());
            BlockPos offset = offsets.get(index);
            BlockPos last = offsets.removeLast();
            if (index < offsets.size()) offsets.set(index, last);
            BlockPos pos = site.center().offset(offset);
            if (!site.owner().equals(new ChunkPos(pos))) continue;
            int vertical = (int) Math.sqrt(SEARCH*SEARCH - offset.getX()*offset.getX() - offset.getZ()*offset.getZ());
            result.add(new Probe(pos.getX(), pos.getZ(), Math.min(settings.maxY(), pos.getY()+vertical),
                    Math.max(settings.minY(), pos.getY()-vertical)));
        }
        return result;
    }

    private static List<BlockPos> columns() {
        List<BlockPos> positions = new ArrayList<>();
        for (int x = -SEARCH; x <= SEARCH; x++) {
            for (int z = -SEARCH; z <= SEARCH; z++) {
                if (x*x + z*z < SEARCH*SEARCH) positions.add(new BlockPos(x,0,z));
            }
        }
        return List.copyOf(positions);
    }

    private static long mix(long value) {
        value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
        value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
        return value ^ (value >>> 31);
    }
}
