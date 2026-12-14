package com.foom.road;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/** Bounded A* over resident terrain. Ordered surveys move a ticket window with the frontier. */
final class RoadSearch {
    private static final int MAX_EXPANDED = 65_536;
    private static final int EXPANSIONS_PER_STEP = 16;
    private static final int FRONTIER_PROBES = 24;
    private static final int MARGIN = 128;
    private static final int DETOUR_COST = 320;
    private static final int[] OUTSKIRTS = {42, 52, 64, 34, 76, 88, 96};
    private static final int[] SIDE_STEPS = {0, 7, -7, 14, -14, 24, -24};

    private final ServerLevel level;
    private final BlockPos from;
    private final BlockPos to;
    private final int variant;
    private final Map<Long, Integer> surface = new HashMap<>();
    // Each tile includes the two-block halo needed by a step and the 3x3 clearance tests.
    // The cache is disposable. Only the search graph and frontier need persistence.
    private final java.util.Set<Long> prepared = new java.util.HashSet<>();
    private final java.util.Set<Long> wet = new java.util.HashSet<>();
    private final Map<Long, Integer> tiles = new HashMap<>();

    void dropSamples() {
        tiles.clear();
        surface.clear();
        wet.clear();
        prepared.clear();
    }

    private boolean sampled(BlockPos pos) {
        return tiles.getOrDefault(ChunkPos.asLong(pos), 0) == 400;
    }

    private boolean sampleTile(BlockPos pos, RoadTickets tickets) {
        if (sampled(pos)) return true;
        var chunk = new ChunkPos(pos);
        if (!tickets.request(level, chunk.getMiddleBlockPosition(0))) return false;
        int offset = tiles.getOrDefault(chunk.toLong(), 0);
        int limit = Math.min(400, offset + 100);
        for (; offset < limit; offset++) {
            int x = chunk.getMinBlockX() - 2 + offset % 20;
            int z = chunk.getMinBlockZ() - 2 + offset / 20;
            if (height(x, z) == RoadTerrain.UNKNOWN) break;
        }
        tiles.put(chunk.toLong(), offset);
        return offset == 400;
    }

    private final Map<Long, Step> best = new HashMap<>();
    private final PriorityQueue<Step> open = new PriorityQueue<>(Comparator.comparingInt(Step::priority)
            .thenComparingInt(step -> -step.cost()).thenComparingLong(step -> column(step.pos())));
    private final ArrayDeque<Frontier> frontier = new ArrayDeque<>();
    private final java.util.TreeMap<Integer, Integer> frontierPriorities = new java.util.TreeMap<>();
    private BlockPos start;
    private BlockPos end;
    private int expanded;
    private long retryFrontier;
    private String failure;
    private final boolean reversed;
    private boolean managed;
    private final java.util.Set<Long> closed = new java.util.HashSet<>();
    private int startProbe, endProbe;
    private int bridges;

    // A flat 3x3 patch can be an isolated ledge. Reject small pockets at either end
    // before committing thousands of steps to an unreachable goal. The probe stays
    // within the loaded 17x17 window, including clearance around its perimeter.
    private boolean hasApproach(int x, int y, int z) {
        var seen = new BitSet(225);
        var queue = new ArrayDeque<BlockPos>();
        queue.add(new BlockPos(x,y,z));
        seen.set(112);
        while (!queue.isEmpty() && seen.cardinality() < 80) {
            var point = queue.removeFirst();
            for (var dir : Direction.Plane.HORIZONTAL) {
                var next = point.relative(dir);
                int dx = next.getX() - x, dz = next.getZ() - z;
                if (Math.abs(dx) > 7 || Math.abs(dz) > 7) continue;
                int index = (dz+7)*15+dx+7;
                if (seen.get(index)) continue;
                int h = corridor(next.getX(),next.getZ());
                if (h <= RoadTerrain.BLOCKED || Math.abs(h - point.getY()) > 1) continue;
                seen.set(index);
                queue.add(next.atY(h));
            }
        }
        return seen.cardinality() >= 80;
    }

    // Resolve each outskirts candidate with its own local window, then follow the cheapest open step.
    List<BlockPos> advance(RoadTickets tickets) {
        managed=true;
        if (start==null || end==null) {
            boolean first=start==null;
            int probe=first ? startProbe : endProbe;
            if (probe>=OUTSKIRTS.length*SIDE_STEPS.length) {
                failure="Нет безопасной стоянки";
                return List.of();
            }
            var a=first?from:to;
            var b=first?to:from;
            double length=Math.max(1,Math.sqrt(RoadNetwork.horizontalDistance(a,b)));
            int forward=Math.min(OUTSKIRTS[probe/SIDE_STEPS.length],(int)length/3);
            int side=SIDE_STEPS[probe%SIDE_STEPS.length];
            int x=a.getX()+(int)Math.round((forward*(b.getX()-a.getX())-side*(b.getZ()-a.getZ()))/length);
            int z=a.getZ()+(int)Math.round((forward*(b.getZ()-a.getZ())+side*(b.getX()-a.getX()))/length);
            if (!tickets.request(level,new BlockPos(x,0,z))) return List.of();
            int y=corridor(x,z);
            if (first) startProbe++; else endProbe++;
            if (y>RoadTerrain.BLOCKED && hasApproach(x,y,z) && !level.getBlockState(new BlockPos(x,y-1,z)).is(net.minecraft.world.level.block.Blocks.WATER)) {
                if (first) start=new BlockPos(x,y,z); else end=new BlockPos(x,y,z);
            }
            return List.of();
        }
        BlockPos focus=open.isEmpty()?start:open.peek().pos();
        if (!sampleTile(focus, tickets)) return List.of();
        return advance();
    }
    int bridges() { return bridges; }
    private BitSet preparation = new BitSet();

    private record Step(BlockPos pos, Step previous, int cost, int priority, boolean needsPreparation, boolean water) {}
    private record Frontier(Step step, int missing) {}

    RoadSearch(ServerLevel level, BlockPos from, BlockPos to, BlockPos firstHub, BlockPos secondHub) {
        this(level, from, to, firstHub, secondHub, 0);
    }

    RoadSearch(ServerLevel level, BlockPos from, BlockPos to, BlockPos firstHub, BlockPos secondHub, int variant) {
        this(level, from, to, firstHub, secondHub, variant, RoadTerrain.loaded(level, from.getX(), from.getZ()) == null);
    }

    private RoadSearch(ServerLevel level, BlockPos from, BlockPos to, BlockPos firstHub, BlockPos secondHub,
                       int variant, boolean reversed) {
        this.level = level;
        this.reversed = reversed;
        this.variant = variant;
        this.from = reversed ? to : from;
        this.to = reversed ? from : to;
        start = reversed ? secondHub : firstHub;
        end = reversed ? firstHub : secondHub;
    }

    boolean failed() { return failure != null; }
    int expanded() { return expanded; }
    BitSet preparation() { return preparation; }
    boolean waiting() {
        return start == null || open.isEmpty() || waitingForBetterFrontier();
    }

    String status() {
        if (failed()) return failure;
        if (start == null) return "нет доступной исходной стоянки";
        if (waiting()) return "ожидание чанков, исследовано " + expanded;
        return "поиск, исследовано " + expanded;
    }

    List<BlockPos> advance() {
        long time = level.getGameTime();
        if (time >= retryFrontier) {
            if (start == null) start = outskirts(from, to);
            if (end == null) end = outskirts(to, from);
            Step found = end == null ? null : best.get(column(end));
            if (found != null && found.pos().equals(end)) return unwind(found);
            retryFrontier = time + 40;
        }
        if (start == null) return List.of();
        if (best.isEmpty()) {
            int height = corridor(start.getX(), start.getZ());
            if (height == RoadTerrain.UNKNOWN) return List.of();
            if (height != start.getY()) {
                failure = "исходная стоянка перекрыта";
                return List.of();
            }
            add(start, null, 0);
        }
        wakeFrontier();
        int limit = waitingForBetterFrontier() ? 1 : EXPANSIONS_PER_STEP;
        for (int budget = 0; budget < limit && !open.isEmpty(); budget++) {
            if (budget > 0 && waitingForBetterFrontier()) break;
            if (managed && !sampled(open.peek().pos())) break;
            Step step = open.remove();
            if (best.get(column(step.pos())) != step) continue;
            if (step.pos().equals(end)) return unwind(step);
            if (++expanded > MAX_EXPANDED) {
                failure = "исчерпан бюджет поиска";
                break;
            }
            int missing = 0;
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos next = step.pos().relative(direction);
                if (!inside(next)) continue;
                int height = corridor(next.getX(), next.getZ());
                if (height == RoadTerrain.UNKNOWN) {
                    missing |= 1 << direction.get2DDataValue();
                    continue;
                }
                if (height == RoadTerrain.BLOCKED || Math.abs(height - next.getY()) > 1) continue;
                int climb = Math.abs(height - next.getY());
                int turn = step.previous() == null || column(step.previous().pos().relative(direction, 2)) == column(next) ? 0 : 2;
                add(next.atY(height), step, step.cost() + 10 + 7 * climb + turn);
            }
            if (missing != 0) defer(new Frontier(step, missing));
            else if (managed) closed.add(column(step.pos()));
        }
        if (managed && open.isEmpty() && !frontier.isEmpty()) {
            failure="Недоступная граница участка";
        }
        if (open.isEmpty() && frontier.isEmpty()) {
            if (end != null) failure = "нет проходимого коридора";
            else if (RoadTerrain.loaded(level, to.getX(), to.getZ()) != null) failure = "нет доступной конечной стоянки";
        }
        return List.of();
    }

    private boolean waitingForBetterFrontier() {
        return !frontierPriorities.isEmpty() && !open.isEmpty()
                && open.peek().priority() > frontierPriorities.firstKey() + DETOUR_COST;
    }

    private void defer(Frontier entry) {
        frontier.add(entry);
        frontierPriorities.merge(entry.step().priority(), 1, Integer::sum);
    }

    private void wakeFrontier() {
        for (int probes = Math.min(FRONTIER_PROBES, frontier.size()); probes > 0; probes--) {
            Frontier entry = frontier.remove();
            Step step = entry.step();
            frontierPriorities.compute(step.priority(), (key, count) -> count == 1 ? null : count - 1);
            if (best.get(column(step.pos())) != step) continue;
            boolean ready = false;
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                if ((entry.missing() & 1 << direction.get2DDataValue()) == 0) continue;
                var target = step.pos().relative(direction);
                if (corridor(target.getX(), target.getZ()) != RoadTerrain.UNKNOWN) {
                    ready = true;
                    break;
                }
            }
            if (ready) open.add(step);
            else defer(entry);
        }
    }

    private void add(BlockPos pos, Step previous, int cost) {
        long column = column(pos);
        if (closed.contains(column)) return;
        Step previousBest = best.get(column);
        if (previousBest != null && cost >= previousBest.cost()) return;
        BlockPos goal = end == null ? to : end;
        int remaining = Math.abs(pos.getX() - goal.getX()) + Math.abs(pos.getZ() - goal.getZ());
        int preference = variant == 1 ? 16 : variant == 2 ? 24 : 20;
        boolean water = wet.contains(column);
        if (water) {
            int span = 1;
            for (Step back = previous; back != null && back.water(); back = back.previous()) {
                if (++span > 48) return;
            }
        }
        Step step = new Step(pos, previous, cost, cost + preference * remaining, prepared.contains(column), water);
        best.put(column, step);
        open.add(step);
    }

    private boolean inside(BlockPos pos) {
        int margin = MARGIN + 64 * variant;
        return pos.getX() >= Math.min(from.getX(), to.getX()) - margin
                && pos.getX() <= Math.max(from.getX(), to.getX()) + margin
                && pos.getZ() >= Math.min(from.getZ(), to.getZ()) - margin
                && pos.getZ() <= Math.max(from.getZ(), to.getZ()) + margin;
    }

    private BlockPos outskirts(BlockPos village, BlockPos other) {
        int dx = other.getX() - village.getX();
        int dz = other.getZ() - village.getZ();
        double length = Math.hypot(dx, dz);
        if (length < 16) return null;
        for (int radius : OUTSKIRTS) {
            int forward = Math.min(radius, (int) length / 3);
            for (int i = 0; i < SIDE_STEPS.length; i++) {
                int side = SIDE_STEPS[(i + 2 * variant) % SIDE_STEPS.length];
                int x = village.getX() + (int) Math.round((forward * dx - side * dz) / length);
                int z = village.getZ() + (int) Math.round((forward * dz + side * dx) / length);
                int y = corridor(x, z);
                if (y > RoadTerrain.BLOCKED) return new BlockPos(x, y, z);
            }
        }
        return null;
    }

    private int corridor(int x, int z) {
        if (!managed && !loadedCorridor(x, z)) return RoadTerrain.UNKNOWN;
        int center = height(x, z);
        if (center <= RoadTerrain.BLOCKED) return center;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int sample = height(x + dx, z + dz);
                if (sample == RoadTerrain.UNKNOWN) return RoadTerrain.UNKNOWN;
                if (sample == RoadTerrain.BLOCKED || Math.abs(sample - center) > Math.abs(dx) + Math.abs(dz)) {
                    return RoadTerrain.BLOCKED;
                }
            }
        }
        return center;
    }

    private boolean loadedCorridor(int x, int z) {
        return RoadTerrain.loaded(level, x - 1, z - 1) != null && RoadTerrain.loaded(level, x + 1, z + 1) != null
                && RoadTerrain.loaded(level, x + 1, z - 1) != null && RoadTerrain.loaded(level, x - 1, z + 1) != null;
    }

    private int height(int x, int z) {
        long key = ChunkPos.asLong(x, z);
        Integer cached = surface.get(key);
        if (cached != null) return cached;
        int height = RoadTerrain.surveySurface(level, x, z);
        if (height != RoadTerrain.UNKNOWN) surface.put(key, height);
        if (height > RoadTerrain.BLOCKED) {
            var pos = new BlockPos(x, height, z);
            if (RoadTerrain.needsPreparation(level, pos)) prepared.add(key);
            if (level.getBlockState(pos.below()).is(net.minecraft.world.level.block.Blocks.WATER)) wet.add(key);
        }
        return height;
    }

    private static long column(BlockPos pos) { return ChunkPos.asLong(pos.getX(), pos.getZ()); }

    private List<BlockPos> unwind(Step step) {
        List<Step> path = new ArrayList<>();
        while (step != null) {
            if (path.size() == RoadNetwork.MAX_POINTS) {
                failure = "маршрут превышает лимит контрольных точек";
                return List.of();
            }
            path.add(step);
            step = step.previous();
        }
        if (!reversed) Collections.reverse(path);
        List<BlockPos> points = new ArrayList<>(path.size());
        preparation = new BitSet(path.size());
        for (Step entry : path) {
            if (entry.water()) bridges++;
            if (entry.needsPreparation()) preparation.set(points.size());
            points.add(entry.pos());
        }
        return points;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Reversed", reversed);
        tag.putInt("Variant", variant);
        if (start != null) tag.putLong("Start", start.asLong());
        if (end != null) tag.putLong("End", end.asLong());
        tag.putInt("Expanded", expanded);
        tag.putInt("StartProbe",startProbe);
        tag.putInt("EndProbe",endProbe);
        var ids = new IdentityHashMap<Step, Integer>();
        var nodes = new ArrayList<Step>();
        for (Step root : best.values()) {
            var chain = new ArrayDeque<Step>();
            for (Step step = root; step != null && !ids.containsKey(step); step = step.previous()) chain.push(step);
            for (Step step : chain) {
                ids.put(step, nodes.size());
                nodes.add(step);
            }
        }
        long[] positions = new long[nodes.size()];
        int[] links = new int[nodes.size() * 4];
        for (int i = 0; i < nodes.size(); i++) {
            Step step = nodes.get(i);
            positions[i] = step.pos().asLong();
            links[i * 4] = step.previous() == null ? -1 : ids.get(step.previous());
            links[i * 4 + 1] = step.cost();
            links[i * 4 + 2] = step.priority();
            links[i * 4 + 3] = (best.get(column(step.pos())) == step ? 1 : 0) | (step.needsPreparation() ? 2 : 0) | (step.water() ? 4 : 0) | (closed.contains(column(step.pos())) ? 8 : 0);
        }
        tag.putLongArray("Positions", positions);
        tag.putIntArray("Links", links);
        tag.putIntArray("Open", open.stream().filter(step -> best.get(column(step.pos())) == step)
                .mapToInt(ids::get).toArray());
        var waiting = new int[frontier.size() * 2];
        int index = 0;
        for (Frontier entry : frontier) {
            if (best.get(column(entry.step().pos())) != entry.step()) continue;
            waiting[index++] = ids.get(entry.step());
            waiting[index++] = entry.missing();
        }
        tag.putIntArray("Waiting", java.util.Arrays.copyOf(waiting, index));
        return tag;
    }

    static RoadSearch load(ServerLevel level, BlockPos from, BlockPos to, CompoundTag tag) {
        boolean reversed = tag.getBoolean("Reversed");
        BlockPos start = tag.contains("Start") ? BlockPos.of(tag.getLong("Start")) : null;
        BlockPos end = tag.contains("End") ? BlockPos.of(tag.getLong("End")) : null;
        var search = new RoadSearch(level, from, to, reversed ? end : start, reversed ? start : end,
                tag.getInt("Variant"), reversed);
        search.expanded = tag.getInt("Expanded");
        search.startProbe=tag.getInt("StartProbe");
        search.endProbe=tag.getInt("EndProbe");
        long[] positions = tag.getLongArray("Positions");
        int[] links = tag.getIntArray("Links");
        var nodes = new ArrayList<Step>(positions.length);
        for (int i = 0; i < positions.length; i++) {
            int parent = links[i * 4];
            Step step = new Step(BlockPos.of(positions[i]), parent == -1 ? null : nodes.get(parent),
                    links[i * 4 + 1], links[i * 4 + 2], (links[i * 4 + 3] & 2) != 0, (links[i * 4 + 3] & 4) != 0);
            nodes.add(step);
            if ((links[i * 4 + 3] & 8) != 0) search.closed.add(column(step.pos()));
            if ((links[i * 4 + 3] & 1) != 0) search.best.put(column(step.pos()), step);
        }
        for (int id : tag.getIntArray("Open")) search.open.add(nodes.get(id));
        int[] waiting = tag.getIntArray("Waiting");
        for (int i = 0; i < waiting.length; i += 2) {
            search.defer(new Frontier(nodes.get(waiting[i]), waiting[i + 1]));
        }
        return search;
    }
}
