package com.foom.road;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/** Bounded A* over terrain already visible to the server. Missing chunks are revisited without tickets. */
final class RoadSearch {
    private static final int MAX_EXPANDED = 12_288;
    private static final int EXPANSIONS_PER_STEP = 16;
    private static final int MARGIN = 80;
    private static final int[] OUTSKIRTS = {42, 52, 64, 34};
    private static final int[] SIDE_STEPS = {0, 7, -7, 14, -14, 24, -24};

    private final ServerLevel level;
    private final BlockPos from;
    private final BlockPos to;
    private final Map<Long, Integer> surface = new HashMap<>();
    private final Map<Long, Integer> best = new HashMap<>();
    private final PriorityQueue<Step> open = new PriorityQueue<>(Comparator.comparingInt(Step::priority)
            .thenComparingInt(step -> -step.cost()));
    private final Map<Long, Step> waiting = new HashMap<>();
    private final Map<Long, Step> visited = new HashMap<>();
    private BlockPos start;
    private BlockPos end;
    private int expanded;
    private long retryFrontier;
    private boolean failed;
    private final boolean reversed;

    private record Step(BlockPos pos, Step previous, int cost, int priority) {}

    RoadSearch(ServerLevel level, BlockPos from, BlockPos to, BlockPos firstHub, BlockPos secondHub) {
        this.level = level;
        reversed = RoadTerrain.loaded(level, from.getX(), from.getZ()) == null;
        this.from = reversed ? to : from;
        this.to = reversed ? from : to;
        start = reversed ? secondHub : firstHub;
        end = reversed ? firstHub : secondHub;
    }

    boolean failed() { return failed; }

    List<BlockPos> advance() {
        long time = level.getGameTime();
        if (time >= retryFrontier) {
            if (start == null) start = outskirts(from, to);
            if (end == null) end = outskirts(to, from);
            Step found = end == null ? null : visited.get(column(end));
            if (found != null && found.pos().equals(end)) return unwind(found);
            if (start != null && best.isEmpty()) add(start, null, 0);
            open.addAll(waiting.values());
            waiting.clear();
            retryFrontier = time + 40;
        }
        if (start == null) return List.of();
        for (int budget = 0; budget < EXPANSIONS_PER_STEP && !open.isEmpty(); budget++) {
            if (++expanded > MAX_EXPANDED) {
                failed = true;
                break;
            }
            Step step = open.remove();
            if (best.get(column(step.pos())) != step.cost()) continue;
            if (step.pos().equals(end)) return unwind(step);
            visited.put(column(step.pos()), step);
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos next = step.pos().relative(direction);
                if (!inside(next)) continue;
                int height = corridor(next.getX(), next.getZ());
                if (height == RoadTerrain.UNKNOWN) {
                    waiting.put(column(step.pos()), step);
                    continue;
                }
                if (height == RoadTerrain.BLOCKED || Math.abs(height - next.getY()) > 1) continue;
                int climb = Math.abs(height - next.getY());
                int turn = step.previous() == null || column(step.previous().pos().relative(direction, 2)) == column(next) ? 0 : 2;
                add(next.atY(height), step, step.cost() + 10 + 7 * climb + turn);
            }
        }
        if (open.isEmpty() && waiting.isEmpty()) failed = true;
        return List.of();
    }

    private void add(BlockPos pos, Step previous, int cost) {
        long column = column(pos);
        if (cost >= best.getOrDefault(column, Integer.MAX_VALUE)) return;
        best.put(column, cost);
        BlockPos goal = end == null ? to : end;
        int remaining = Math.abs(pos.getX() - goal.getX()) + Math.abs(pos.getZ() - goal.getZ());
        open.add(new Step(pos, previous, cost, cost + 11 * remaining));
    }

    private boolean inside(BlockPos pos) {
        return pos.getX() >= Math.min(from.getX(), to.getX()) - MARGIN
                && pos.getX() <= Math.max(from.getX(), to.getX()) + MARGIN
                && pos.getZ() >= Math.min(from.getZ(), to.getZ()) - MARGIN
                && pos.getZ() <= Math.max(from.getZ(), to.getZ()) + MARGIN;
    }

    private BlockPos outskirts(BlockPos village, BlockPos other) {
        int dx = other.getX() - village.getX();
        int dz = other.getZ() - village.getZ();
        double length = Math.hypot(dx, dz);
        if (length < 16) return null;
        for (int radius : OUTSKIRTS) {
            int forward = Math.min(radius, (int) length / 3);
            for (int side : SIDE_STEPS) {
                int x = village.getX() + (int) Math.round((forward * dx - side * dz) / length);
                int z = village.getZ() + (int) Math.round((forward * dz + side * dx) / length);
                int y = corridor(x, z);
                if (y > RoadTerrain.BLOCKED) return new BlockPos(x, y, z);
            }
        }
        return null;
    }

    private int corridor(int x, int z) {
        // Resolve chunk boundaries even when the height of the center was cached.
        if (RoadTerrain.loaded(level, x - 2, z - 2) == null || RoadTerrain.loaded(level, x + 2, z + 2) == null
                || RoadTerrain.loaded(level, x + 2, z - 2) == null || RoadTerrain.loaded(level, x - 2, z + 2) == null) {
            return RoadTerrain.UNKNOWN;
        }
        int center = height(x, z);
        if (center <= RoadTerrain.BLOCKED) return center;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int sample = height(x + dx, z + dz);
                if (sample <= RoadTerrain.BLOCKED || Math.abs(sample - center) > 1) return RoadTerrain.BLOCKED;
            }
        }
        return center;
    }

    private int height(int x, int z) {
        return surface.computeIfAbsent(ChunkPos.asLong(x, z), key -> RoadTerrain.surface(level, x, z));
    }

    private static long column(BlockPos pos) { return ChunkPos.asLong(pos.getX(), pos.getZ()); }

    private List<BlockPos> unwind(Step step) {
        List<BlockPos> points = new ArrayList<>();
        while (step != null) {
            if (points.size() == RoadNetwork.MAX_POINTS) {
                failed = true;
                return List.of();
            }
            points.add(step.pos());
            step = step.previous();
        }
        if (!reversed) Collections.reverse(points);
        return points;
    }
}
