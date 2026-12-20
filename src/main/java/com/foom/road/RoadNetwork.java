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
        transient int stalledAttempts;
        int idleTicks;
        int lastExpanded;
        public boolean exploring() { return surveyor != null && !paused && !surveyed() && failedSurveys==0; }
        public boolean unavailable() { return !surveyed() && failedSurveys>0; }
        public int explored() { return search!=null ? search.expanded() : savedSearch!=null ?
                savedSearch.getInt("Expanded") : lastExpanded; }
        CivilPlan plan;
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
    private final Map<Long, int[]> centerLines = new HashMap<>();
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
        boolean resume=road.project.blocked;
        if (roads.get(road.key) != road || !road.project.apply(road, from, inventory, action)) return false;
        if (action==4 && inventory.player.level() instanceof ServerLevel serverLevel && this==get(serverLevel))
            RoadConstruction.schedule(serverLevel,road);
        if (!resume && action == 4 && workshop != null && inventory.player.level() instanceof ServerLevel level) {
            var project = road.project;
            project.position = net.minecraft.world.phys.Vec3.atBottomCenterOf(workshop).add(0, 3.5, 0);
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
                || road.surveyor!=null && !player.equals(road.surveyor) && !(action==5&&road.unavailable()))) return false;
        if (action == 5) {
            if (road!=null && (road.surveyed() || road.exploring())) return false;
            if (roads.values().stream().filter(Road::exploring).limit(16).count()>=16) return false;
            if (road==null) { connect(key); road=roads.get(key); }
            if (road.unavailable()) {
                road.search=null;
                road.savedSearch=null;
                road.failedSurveys=0;
                road.lastExpanded=0;
                road.planningStatus="";
            }
            road.surveyor=player;
            road.paused=false;
            road.idleTicks=0;
            road.retryAt=0;
        } else if (road!=null && player.equals(road.surveyor) && !road.surveyed()) {
            if (action==6 && road.exploring()) {
                road.paused=true;
                if(road.search!=null)road.search.suspend();
            }
            else if (action==7) {
                road.surveyor=null;
                road.paused=false;
                road.failedSurveys=road.lastExpanded=0;
                road.planningStatus="";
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
    // Reuse a hub only on its outward side. Other directions need their own safe approach.
    BlockPos exit(UUID settlement,BlockPos end){
        var hub=hubs.get(settlement);
        if(hub==null)return null;
        var origin=position(settlement);
        double x=end.getX()-origin.getX(),z=end.getZ()-origin.getZ();
        double hx=hub.getX()-origin.getX(),hz=hub.getZ()-origin.getZ();
        return x*hx+z*hz>0 && Math.abs(x*hz-z*hx)<=Math.hypot(x,z)*16 ? hub:null;
    }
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
        if (road.plan==null && (!first.equals(points.getFirst()) || !second.equals(points.getLast()))) return false;
        if (road.plan!=null && road.plan.strips.size()!=points.size()) return false;
        hubs.put(road.key.first(), first);
        hubs.put(road.key.second(), second);
        road.points = List.copyOf(points);
        road.project.quote(road, 0);
        indexRoute(road);
        setDirty();
        return true;
    }

    // Work in travel order, then restore the graph's canonical direction.
    void replacePending(ServerLevel level, Road road, int from, int until, List<BlockPos> path) {
        var old = road.points;
        int n = old.size() + path.size() - (until - from);
        var updated = new ArrayList<BlockPos>(n);
        boolean reverse = road.project.index(road, 0) != 0;
        var flags = List.of(road.finished, road.surfaced, road.preparation, road.restored, road.improved);
        var mapped = flags.stream().map(bits -> new BitSet(n)).toList();
        for (int step = 0; step < n; step++) {
            int index = reverse ? n - 1 - step : step;
            if (step >= from && step < from + path.size()) {
                var pos = path.get(step - from);
                updated.add(pos);
                if (RoadTerrain.needsPreparation(level, pos)) mapped.get(2).set(index);
            } else {
                int source = road.project.index(road, step < from ? step : step + old.size() - n);
                updated.add(old.get(source));
                for (int j = 0; j < flags.size(); j++)
                    if (flags.get(j).get(source)) mapped.get(j).set(index);
            }
        }
        if (reverse) java.util.Collections.reverse(updated);
        for (int j = 0; j < flags.size(); j++) {
            flags.get(j).clear();
            flags.get(j).or(mapped.get(j));
        }
        var touched = new java.util.HashSet<Long>();
        for (var point : old) {
            long chunk = ChunkPos.asLong(point);
            centerLines.get(chunk)[(point.getX() & 15) | (point.getZ() & 15) << 4]--;
            if (touched.add(chunk) && routeSamples.containsKey(chunk))
                routeSamples.get(chunk).removeIf(sample -> sample.road() == road);
        }
        road.points = List.copyOf(updated);
        indexRoute(road);
        setDirty();
    }

    private void indexRoute(Road road) {
        for (int i = 0; i < road.points().size(); i++) {
            BlockPos point = road.points().get(i);
            long chunk = ChunkPos.asLong(point);
            int column = (point.getX() & 15) | (point.getZ() & 15) << 4;
            centerLines.computeIfAbsent(chunk, ignored -> new int[256])[column]++;
            if (i % 4 == 0 || i == road.points().size() - 1) {
                routeSamples.computeIfAbsent(chunk, ignored -> new ArrayList<>()).add(new RoutePoint(road, i));
            }
        }
    }

    boolean nearRouteChunk(BlockPos pos){
        int cx=pos.getX()>>4,cz=pos.getZ()>>4;
        for(int x=cx-1;x<=cx+1;x++)for(int z=cz-1;z<=cz+1;z++)
            if(routeSamples.containsKey(ChunkPos.asLong(x,z)))return true;
        return false;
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
        return bits != null && bits[(pos.getX() & 15) | (pos.getZ() & 15) << 4] > 0;
    }

    public boolean inCorridor(BlockPos pos) {
        for (int x = pos.getX() - 2; x <= pos.getX() + 2; x++) {
            for (int z = pos.getZ() - 2; z <= pos.getZ() + 2; z++) {
                var columns = centerLines.get(ChunkPos.asLong(x >> 4, z >> 4));
                if (columns != null && columns[(x & 15) | (z & 15) << 4] > 0) return true;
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
        tag.putInt("SurveyVersion",RoadSearch.VERSION);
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
            if(road.plan!=null) entry.put("Civil",road.plan.save());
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
            if(entry.contains("Civil")) road.plan=CivilPlan.load(entry.getCompound("Civil"));
            road.project.load(entry.getCompound("Project"));
            if(points.length==0 && tag.getInt("SurveyVersion")!=RoadSearch.VERSION){
                // Discard only unfinished survey data. Paid and completed alignments have points.
                if(entry.hasUUID("Surveyor") && entry.getInt("FailedSurveys")==0){
                    road.surveyor=entry.getUUID("Surveyor");
                    road.paused=entry.getBoolean("Paused");
                }
                road.planningStatus="";
                continue;
            }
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
