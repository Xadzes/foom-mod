package com.foom.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;

/** Seed-shifted search areas that can each place one cluster without reading neighboring chunks. */
final class ClusterLayout {
    static final int SEARCH = 4;
    private static final List<BlockPos> COLUMNS = columns();

    record Site(int x, int z, long probeSeed, int budget, ChunkPos owner) {}
    record Probe(int x, int z, int top, int bottom) {}

    private final long seed;
    private final ClusterWorldgenConfig.Settings settings;
    private final int[] heights;
    private final int pitch;
    private final int originX;
    private final int originZ;

    ClusterLayout(long seed, int salt, ClusterWorldgenConfig.Settings settings) {
        this.seed = mix(seed ^ salt);
        this.settings = settings;
        int expandedRadius = settings.radius() + SEARCH;
        // A density violation implies that the corresponding grid points also fit in a
        // disk, enlarged by SEARCH. Three distinct square-grid points always contain
        // a pair at least pitch*sqrt(2) apart. When the disk diameter is below 2*pitch,
        // it spans at most two grid rows and two columns, which limits density to four.
        int densityPitch = switch (settings.density()) {
            case 1 -> 2 * expandedRadius + 1;
            case 2, 3 -> (int) (Math.sqrt(2) * expandedRadius) + 1;
            default -> expandedRadius + 1;
        };
        pitch = Math.max(densityPitch, settings.spacing() + 2 * SEARCH);
        var random = RandomSource.create(this.seed);
        originX = random.nextInt(pitch);
        originZ = random.nextInt(pitch);
        int span = Math.max(0, settings.maxY() - settings.minY() + 1);
        int favored = Math.max(0, Math.min(settings.maxY(), settings.favoredMax())
                - Math.max(settings.minY(), settings.favoredMin()) + 1);
        heights = new int[span + favored * (settings.favoredWeight() - 1)];
        int index = 0;
        for (int y = settings.minY(); y <= settings.maxY(); y++) {
            int weight = y >= settings.favoredMin() && y <= settings.favoredMax() ? settings.favoredWeight() : 1;
            for (int n = 0; n < weight; n++) heights[index++] = y;
        }
    }

    List<Site> sites(ChunkPos chunk) {
        if (heights.length == 0 || settings.attempts() == 0) return List.of();
        int firstX = chunk.getMinBlockX() + Math.floorMod(originX - chunk.getMinBlockX(), pitch);
        int firstZ = chunk.getMinBlockZ() + Math.floorMod(originZ - chunk.getMinBlockZ(), pitch);
        if (firstX > chunk.getMaxBlockX() || firstZ > chunk.getMaxBlockZ()) return List.of();
        int count = (1 + (chunk.getMaxBlockX() - firstX) / pitch) * (1 + (chunk.getMaxBlockZ() - firstZ) / pitch);
        List<Site> result = new ArrayList<>(Math.min(count, settings.attempts()));
        for (int z = firstZ; z <= chunk.getMaxBlockZ(); z += pitch) {
            for (int x = firstX; x <= chunk.getMaxBlockX(); x += pitch) {
                int budget = (settings.attempts() + count - 1 - result.size()) / count;
                if (budget == 0) return result;
                result.add(new Site(x, z, mix(seed ^ ChunkPos.asLong(x, z)), budget, chunk));
            }
        }
        return result;
    }

    List<Probe> probes(Site site) {
        List<BlockPos> available = COLUMNS.stream().filter(offset -> {
            int x = site.x() + offset.getX();
            int z = site.z() + offset.getZ();
            return x >= site.owner().getMinBlockX() && x <= site.owner().getMaxBlockX()
                    && z >= site.owner().getMinBlockZ() && z <= site.owner().getMaxBlockZ();
        }).toList();
        List<Probe> result = new ArrayList<>(site.budget());
        List<BlockPos> offsets = new ArrayList<>(available);
        var random = RandomSource.create(site.probeSeed());
        int vertical = settings.verticalSearchRadius();
        while (result.size() < site.budget()) {
            if (offsets.isEmpty()) offsets.addAll(available);
            int index = random.nextInt(offsets.size());
            BlockPos offset = offsets.get(index);
            BlockPos last = offsets.removeLast();
            if (index < offsets.size()) offsets.set(index, last);
            int y = heights[random.nextInt(heights.length)];
            result.add(new Probe(site.x() + offset.getX(), site.z() + offset.getZ(),
                    Math.min(settings.maxY(), y + vertical), Math.max(settings.minY(), y - vertical)));
        }
        return result;
    }

    private static List<BlockPos> columns() {
        List<BlockPos> positions = new ArrayList<>();
        for (int x = -SEARCH; x <= SEARCH; x++) {
            for (int z = -SEARCH; z <= SEARCH; z++) {
                if (x * x + z * z <= SEARCH * SEARCH) positions.add(new BlockPos(x, 0, z));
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
