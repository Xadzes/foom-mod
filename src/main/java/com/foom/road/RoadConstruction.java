package com.foom.road;

import com.foom.Foom;
import com.foom.crystal.CrystalNetworkData;
import com.foom.road.RoadNetwork.Road;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid = Foom.MOD_ID)
public final class RoadConstruction {
    private static final int RETRY_DELAY = 1200;
    private static final Map<ServerLevel, RoadConstruction> LEVELS = new WeakHashMap<>();

    private final ArrayDeque<Road> work = new ArrayDeque<>();
    private final ArrayDeque<CrystalNetworkData.Node> discovered = new ArrayDeque<>();
    private long nextDiscovery;
    private int observedSettlements;

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.dimension().equals(Level.OVERWORLD)
                || level.players().isEmpty()) return;
        RoadNetwork network = RoadNetwork.get(level);
        LEVELS.computeIfAbsent(level, key -> new RoadConstruction(network)).tick(level, network);
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) LEVELS.remove(level);
    }

    private RoadConstruction(RoadNetwork network) {
        for (Road road : network.roads.values()) if (road.needsWork()) work.add(road);
    }

    private void tick(ServerLevel level, RoadNetwork network) {
        long now = level.getGameTime();
        if (discovered.isEmpty() && now >= nextDiscovery) {
            nextDiscovery = now + 200;
            var crystal = CrystalNetworkData.get(level);
            if (observedSettlements < crystal.latestSettlementNumber()) {
                observedSettlements = crystal.latestSettlementNumber();
                crystal.nodes().stream().filter(node -> node.number() > network.lastSettlement()
                                && node.dimension().equals(level.dimension()))
                        .sorted(Comparator.comparingInt(CrystalNetworkData.Node::number)).forEach(discovered::add);
            }
        }
        if (!discovered.isEmpty()) {
            var node = discovered.remove();
            network.discover(node);
            work.addAll(network.connections(node.id()));
        }
        // Choose at most one expensive work item and skip a bounded number of deferred ones.
        for (int probes = Math.min(work.size(), 8); probes > 0; probes--) {
            Road road = work.remove();
            if (!road.needsWork()) continue;
            work.add(road);
            if (now < road.retryAt) continue;
            if (road.points().isEmpty()) {
                if (!plan(level, network, road, now)) continue;
            } else if (RoadConfig.constructionEnabled()) {
                build(level, network, road);
            } else {
                continue;
            }
            break;
        }
    }

    private boolean plan(ServerLevel level, RoadNetwork network, Road road, long now) {
        if (road.search == null) {
            BlockPos a = network.position(road.key().first());
            BlockPos b = network.position(road.key().second());
            if (road.savedSearch == null && RoadTerrain.loaded(level, a.getX(), a.getZ()) == null
                    && RoadTerrain.loaded(level, b.getX(), b.getZ()) == null) return false;
            road.search = road.savedSearch == null
                    ? new RoadSearch(level, a, b, network.hub(road.key().first()), network.hub(road.key().second()),
                            road.failedSurveys % 3)
                    : RoadSearch.load(level, a, b, road.savedSearch);
            road.savedSearch = null;
        }
        var points = road.search.advance();
        road.planningStatus = road.search.status();
        network.setDirty();
        if (!points.isEmpty()) {
            if (!network.setRoute(road, points)) {
                road.planningStatus = "изменилась общая стоянка";
                road.retryAt = now + 40;
            } else {
                road.preparation.or(road.search.preparation());
                road.failedSurveys = 0;
            }
            road.search = null;
        } else if (road.search.failed()) {
            road.search = null;
            road.retryAt = now + RETRY_DELAY * (1L << Math.min(4, road.failedSurveys++));
        } else if (road.search.waiting()) {
            road.retryAt = now + 20;
        }
        return true;
    }

    static void build(ServerLevel level, RoadNetwork network, Road road) {
        var points = road.points();
        for (int probes = 0; probes < 16 && probes < points.size(); probes++) {
            int index = road.buildCursor++ % points.size();
            if (road.buildCursor == points.size()) road.buildCursor = 0;
            BlockPos point = points.get(index);
            if (road.preparation.get(index)
                    && RoadTerrain.surface(level, point.getX(), point.getZ()) == point.getY()) {
                road.preparation.clear(index);
                network.setDirty();
            }
            if (road.finished.get(index)) continue;
            if (!RoadTerrain.canBuildAt(level, point)) continue;
            BlockPos next = index + 1 < points.size() ? points.get(index + 1) : point;
            BlockPos previous = index > 0 ? points.get(index - 1) : point;
            Direction direction = direction(point.equals(next) ? previous : point, next);
            boolean paved = RoadTerrain.pave(level, point, direction, next.getY() > point.getY());
            Direction incoming = direction(previous, point);
            if (direction != incoming && index > 0) {
                paved |= RoadTerrain.pave(level, point, incoming, false);
            }
            if (paved) road.surfaced.set(index);
            road.paved |= paved;
            if (road.preparation.get(index)
                    && RoadTerrain.surface(level, point.getX(), point.getZ()) == point.getY()) road.preparation.clear(index);
            RoadTerrain.roadside(level, network, point, direction.getClockWise(), index == 0 || index == points.size() - 1);
            road.finished.set(index);
            network.setDirty();
            return;
        }
    }

    private static Direction direction(BlockPos from, BlockPos to) {
        int dx = to.getX() - from.getX();
        int dz = to.getZ() - from.getZ();
        if (dx != 0) return dx > 0 ? Direction.EAST : Direction.WEST;
        return dz > 0 ? Direction.SOUTH : Direction.NORTH;
    }
}
