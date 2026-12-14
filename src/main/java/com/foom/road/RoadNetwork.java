package com.foom.road;

import com.foom.crystal.CrystalNetworkData.Node;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

/** Persistent, undirected road graph for a single dimension. */
public final class RoadNetwork extends SavedData {
    static final int MAX_POINTS = 8192;
    private static final int CELL_SIZE = 256;
    private static final int MAX_CONNECTIONS = 3;
    private static final Factory<RoadNetwork> FACTORY = new Factory<>(RoadNetwork::new, RoadNetwork::load);

    public enum Condition {
        RUINED, RESTORED, IMPROVED
    }

    public record Key(UUID first, UUID second) {
        public Key {
            if (first.equals(second)) throw new IllegalArgumentException("Road endpoints must differ");
            if (first.compareTo(second) > 0) {
                var previous = first;
                first = second;
                second = previous;
            }
        }

        public UUID other(UUID end) {
            if (first.equals(end)) return second;
            if (second.equals(end)) return first;
            throw new IllegalArgumentException("Settlement does not belong to this road");
        }
    }

    public record RoutePoint(Road road, int index) {
        public BlockPos position() { return road.points().get(index); }
    }

    public static final class Road {
        private final Key key;
        private List<BlockPos> points = List.of();
        // Missing bits still need a construction attempt. Some verified routes use natural ground.
        final BitSet finished = new BitSet();
        final BitSet surfaced = new BitSet();
        final BitSet preparation = new BitSet();
        final BitSet restored = new BitSet();
        final BitSet improved = new BitSet();
        boolean paved;
        transient long retryAt;
        final RoadProject project = new RoadProject();
        int failedSurveys;
        UUID surveyor;
        boolean paused;
        transient boolean running;
        transient boolean waitingForChunks;
        int idleTicks;
        int lastExpanded;
        public boolean exploring() { return surveyor != null && !paused && !surveyed() && failedSurveys==0; }
        public boolean unavailable() { return !surveyed() && failedSurveys>0; }
        public int explored() { return search!=null ? search.expanded() : savedSearch!=null ?
                savedSearch.getInt("Expanded") : lastExpanded; }
        RoadSearch search;
        CompoundTag savedSearch;
        String planningStatus = "ожидание исследованных окраин";

        Road(Key key) { this.key = key; }

        public Key key() { return key; }
        public List<BlockPos> points() { return points; }
        public boolean open() { return paved && navigable() && finished.cardinality() == points.size(); }
        public boolean surveyed() { return !points.isEmpty(); }
        public boolean navigable() { return surveyed() && preparation.isEmpty(); }
        boolean needsWork() { return !open(); }
        public Condition condition(int point) {
            if (improved.get(point)) return Condition.IMPROVED;
            return restored.get(point) ? Condition.RESTORED : Condition.RUINED;
        }
    }

    final Map<Key, Road> roads = new LinkedHashMap<>();
    private final Map<UUID, List<Road>> connections = new HashMap<>();
    private final Map<UUID, BlockPos> settlements = new LinkedHashMap<>();
    private final Map<UUID, BlockPos> hubs = new HashMap<>();
    private final Map<Long, List<UUID>> spatial = new HashMap<>();
    private final Map<Long, BitSet> centerLines = new HashMap<>();
    private final Map<Long, List<RoutePoint>> routeSamples = new HashMap<>();
    private int lastSettlement;

    public static RoadNetwork get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, "foom_roads");
    }

    boolean order(UUID from, Road road, net.minecraft.world.entity.player.Inventory inventory, int action) {
        return order(from, road, inventory, action, null);
    }

    public boolean order(UUID from, Road road, net.minecraft.world.entity.player.Inventory inventory, int action,
                         BlockPos workshop) {
        if (roads.get(road.key) != road || !road.project.apply(road, from, inventory, action)) return false;
        if (action==4 && inventory.player.level() instanceof ServerLevel serverLevel && this==get(serverLevel))
            RoadConstruction.schedule(serverLevel,road);
        if (action == 4 && workshop != null && inventory.player.level() instanceof ServerLevel level) {
            var project = road.project;
            var hub = road.points().get(project.index(road, 0));
            project.position = RoadTerrain.departure(level, workshop, hub);
            inventory.player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "Зодчий выходит от " + BlockPos.containing(project.position).toShortString()));
        }
        setDirty();
        return true;
    }

    public List<UUID> destinations(UUID from) {
        if (!settlements.containsKey(from)) return List.of();
        var ids = new ArrayList<>(nearbySettlements(position(from), RoadConfig.LINK_DISTANCE.get()));
        ids.remove(from);
        return ids;
    }

    public int distance(UUID a, UUID b) {
        return (int)Math.round(Math.sqrt(horizontalDistance(position(a), position(b))));
    }

    // 5 start/resume, 6 pause, 7 cancel. Material deposits lock the surveyed path.
    public boolean survey(UUID from, UUID to, UUID player, int action) {
        if (from.equals(to) || !settlements.containsKey(from) || !settlements.containsKey(to)
                || horizontalDistance(position(from),position(to)) > (long)RoadConfig.LINK_DISTANCE.get()*RoadConfig.LINK_DISTANCE.get())
            return false;
        Key key = new Key(from,to);
        Road road = roads.get(key);
        if (road != null && (road.open() || road.project.committed()
                || road.surveyor!=null && !player.equals(road.surveyor))) return false;
        if (action == 5) {
            if (road!=null && (road.surveyed() || road.exploring())) return false;
            // One runnable job per player. Bound the total even when players disconnect.
            if (roads.values().stream().filter(r -> r.exploring() && !player.equals(r.surveyor))
                    .limit(16).count() >= 16) return false;
            if (road==null) { connect(key); road=roads.get(key); }
            for (Road other:roads.values()) {
                if (other.exploring() && player.equals(other.surveyor)) {
                    other.paused=true;
                    other.running=false;
                    if (other.search != null) other.search.dropSamples();
                }
            }
            if (road.unavailable()) {
                road.search=null;
                road.savedSearch=null;
                road.failedSurveys=0;
                road.lastExpanded=0;
            }
            road.surveyor=player;
            road.paused=false;
            road.idleTicks=0;
            road.retryAt=0;
        } else if (road!=null && player.equals(road.surveyor) && !road.surveyed()) {
            if (action==6 && road.exploring()) {
                road.paused=true;
                if (road.search != null) road.search.dropSamples();
            }
            else if (action==7) {
                road.surveyor=null;
                road.paused=false;
                road.failedSurveys=road.lastExpanded=0;
                road.search=null;
                road.savedSearch=null;
            } else return false;
            road.running=false;
        } else return false;
        setDirty();
        return true;
    }

    public Road road(Key key) { return roads.get(key); }
    int settlementCount() { return settlements.size(); }
    public List<Road> connections(UUID settlement) {
        return List.copyOf(connections.getOrDefault(settlement, List.of()));
    }
    public BlockPos position(UUID settlement) { return settlements.get(settlement); }
    BlockPos hub(UUID settlement) { return hubs.get(settlement); }
    int lastSettlement() { return lastSettlement; }

    void discover(Node node) {
        lastSettlement = Math.max(lastSettlement, node.number());
        if (settlements.containsKey(node.id())) return;
        BlockPos position = node.village();
        index(node.id(), position);
        var nearby = nearbySettlements(position, RoadConfig.LINK_DISTANCE.get());
        for (UUID id : nearby) {
            if (degree(node.id()) == MAX_CONNECTIONS) break;
            if (!id.equals(node.id()) && degree(id)<MAX_CONNECTIONS) connect(new Key(node.id(), id));
        }
        setDirty();
    }

    public List<UUID> nearbySettlements(BlockPos position, int range) {
        List<UUID> nearby = new ArrayList<>();
        for (int x = cell(position.getX() - range); x <= cell(position.getX() + range); x++) {
            for (int z = cell(position.getZ() - range); z <= cell(position.getZ() + range); z++) {
                nearby.addAll(spatial.getOrDefault(ChunkPos.asLong(x, z), List.of()));
            }
        }
        return nearby.stream()
                .filter(id -> horizontalDistance(position, settlements.get(id)) <= (long) range * range)
                .sorted(Comparator.<UUID>comparingLong(id -> horizontalDistance(position, settlements.get(id)))
                        .thenComparing(Comparator.naturalOrder()))
                .toList();
    }

    boolean setRoute(Road road, List<BlockPos> points) {
        BlockPos first = hubs.getOrDefault(road.key.first(), points.getFirst());
        BlockPos second = hubs.getOrDefault(road.key.second(), points.getLast());
        if (!first.equals(points.getFirst()) || !second.equals(points.getLast())) return false;
        hubs.put(road.key.first(), first);
        hubs.put(road.key.second(), second);
        road.points = List.copyOf(points);
        road.project.quote(road, 0);
        indexRoute(road);
        setDirty();
        return true;
    }

    private void indexRoute(Road road) {
        for (int i = 0; i < road.points().size(); i++) {
            BlockPos point = road.points().get(i);
            long chunk = ChunkPos.asLong(point);
            int column = (point.getX() & 15) | (point.getZ() & 15) << 4;
            centerLines.computeIfAbsent(chunk, ignored -> new BitSet(256)).set(column);
            if (i % 4 == 0 || i == road.points().size() - 1) {
                routeSamples.computeIfAbsent(chunk, ignored -> new ArrayList<>()).add(new RoutePoint(road, i));
            }
        }
    }

    public List<RoutePoint> nearbyRoutePoints(BlockPos position, int minimum, int maximum) {
        List<RoutePoint> samples = new ArrayList<>();
        for (int x = (position.getX() - maximum) >> 4; x <= (position.getX() + maximum) >> 4; x++) {
            for (int z = (position.getZ() - maximum) >> 4; z <= (position.getZ() + maximum) >> 4; z++) {
                for (RoutePoint point : routeSamples.getOrDefault(ChunkPos.asLong(x, z), List.of())) {
                    long distance = horizontalDistance(position, point.position());
                    if (distance >= minimum * minimum && distance <= maximum * maximum) samples.add(point);
                }
            }
        }
        return samples;
    }

    boolean onCenter(BlockPos pos) {
        var bits = centerLines.get(ChunkPos.asLong(pos));
        return bits != null && bits.get((pos.getX() & 15) | (pos.getZ() & 15) << 4);
    }

    public boolean inCorridor(BlockPos pos) {
        for (int x = pos.getX() - 2; x <= pos.getX() + 2; x++) {
            for (int z = pos.getZ() - 2; z <= pos.getZ() + 2; z++) {
                var columns = centerLines.get(ChunkPos.asLong(x >> 4, z >> 4));
                if (columns != null && columns.get((x & 15) | (z & 15) << 4)) return true;
            }
        }
        return false;
    }

    private void connect(Key key) {
        if (roads.containsKey(key)) return;
        Road road = new Road(key);
        roads.put(key, road);
        connections.computeIfAbsent(key.first(), ignored -> new ArrayList<>()).add(road);
        connections.computeIfAbsent(key.second(), ignored -> new ArrayList<>()).add(road);
    }

    private int degree(UUID id) { return connections.getOrDefault(id, List.of()).size(); }

    private void index(UUID id, BlockPos pos) {
        settlements.put(id, pos);
        spatial.computeIfAbsent(ChunkPos.asLong(cell(pos.getX()), cell(pos.getZ())), ignored -> new ArrayList<>()).add(id);
    }

    private static int cell(int coordinate) { return Math.floorDiv(coordinate, CELL_SIZE); }

    static long horizontalDistance(BlockPos a, BlockPos b) {
        long x = a.getX() - (long) b.getX();
        long z = a.getZ() - (long) b.getZ();
        return x * x + z * z;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("LastSettlement", lastSettlement);
        ListTag endpoints = new ListTag();
        settlements.forEach((id, pos) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Id", id);
            entry.putLong("Pos", pos.asLong());
            if (hubs.containsKey(id)) entry.putLong("Hub", hubs.get(id).asLong());
            endpoints.add(entry);
        });
        tag.put("Settlements", endpoints);
        ListTag links = new ListTag();
        for (Road road : roads.values()) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("A", road.key.first());
            entry.putUUID("B", road.key.second());
            entry.putLongArray("Points", road.points.stream().mapToLong(BlockPos::asLong).toArray());
            entry.putLongArray("Finished", road.finished.toLongArray());
            entry.putLongArray("Surfaced", road.surfaced.toLongArray());
            entry.putLongArray("Preparation", road.preparation.toLongArray());
            entry.putLongArray("Restored", road.restored.toLongArray());
            entry.putLongArray("Improved", road.improved.toLongArray());
            entry.putBoolean("Paved", road.paved);
            entry.put("Project", road.project.save());
            if (road.search != null) entry.put("Survey", road.search.save());
            else if (road.savedSearch != null) entry.put("Survey", road.savedSearch);
            entry.putString("PlanningStatus", road.planningStatus);
            entry.putInt("FailedSurveys", road.failedSurveys);
            if (road.surveyor!=null) entry.putUUID("Surveyor", road.surveyor);
            entry.putBoolean("Paused",road.paused);
            entry.putInt("Explored",road.explored());
            links.add(entry);
        }
        tag.put("Roads", links);
        return tag;
    }

    static RoadNetwork load(CompoundTag tag, HolderLookup.Provider registries) {
        RoadNetwork network = new RoadNetwork();
        network.lastSettlement = tag.getInt("LastSettlement");
        for (Tag value : tag.getList("Settlements", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) value;
            if (!entry.hasUUID("Id")) continue;
            UUID id = entry.getUUID("Id");
            network.index(id, BlockPos.of(entry.getLong("Pos")));
            if (entry.contains("Hub")) network.hubs.put(id, BlockPos.of(entry.getLong("Hub")));
        }
        for (Tag value : tag.getList("Roads", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) value;
            if (!entry.hasUUID("A") || !entry.hasUUID("B")) continue;
            UUID a = entry.getUUID("A");
            UUID b = entry.getUUID("B");
            if (a.equals(b) || network.position(a) == null || network.position(b) == null) continue;
            Key key = new Key(a, b);
            network.connect(key);
            Road road = network.road(key);
            long[] points = entry.getLongArray("Points");
            if (road == null || points.length > MAX_POINTS) continue;
            List<BlockPos> positions = new ArrayList<>(points.length);
            for (long point : points) positions.add(BlockPos.of(point));
            road.points = List.copyOf(positions);
            network.indexRoute(road);
            road.finished.or(BitSet.valueOf(entry.getLongArray("Finished")).get(0, points.length));
            road.surfaced.or(BitSet.valueOf(entry.getLongArray("Surfaced")).get(0, points.length));
            road.preparation.or(BitSet.valueOf(entry.getLongArray("Preparation")).get(0, points.length));
            road.restored.or(BitSet.valueOf(entry.getLongArray("Restored")).get(0, points.length));
            road.improved.or(BitSet.valueOf(entry.getLongArray("Improved")).get(0, points.length));
            road.paved = entry.getBoolean("Paved");
            road.project.load(entry.getCompound("Project"));
            if (points.length == 0 && entry.contains("Survey", Tag.TAG_COMPOUND)) {
                road.savedSearch = entry.getCompound("Survey");
            }
            if (entry.contains("PlanningStatus", Tag.TAG_STRING)) road.planningStatus = entry.getString("PlanningStatus");
            if (entry.hasUUID("Surveyor")) {
                road.surveyor=entry.getUUID("Surveyor");
                road.paused=entry.getBoolean("Paused");
                road.failedSurveys=entry.getInt("FailedSurveys");
                road.lastExpanded=entry.getInt("Explored");
            }
        }
        return network;
    }
}
