package com.foom.road;

import com.foom.crystal.CrystalNetworkData;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

public final class CaravanRoadFixture {
    public record Trip(RoadNetwork roads, RoadNetwork.Road road, UUID from, UUID to, UUID onward) {}

    public static Trip runway(ServerLevel level, BlockPos start, boolean onward) {
        RoadNetwork roads = onward ? RoadNetwork.get(level) : new RoadNetwork();
        BlockPos hub = start.east(19).above(onward ? 1 : 0);
        var first = node(level, start);
        var second = node(level, hub);
        roads.discover(first);
        roads.discover(second);
        var outbound = link(roads, first.id(), second.id(), line(level, start, 20, true, onward));
        UUID onwardId = null;
        if (onward) {
            var third = node(level, hub.south(19));
            roads.discover(third);
            link(roads, second.id(), third.id(), line(level, hub, 20, false, false));
            onwardId = third.id();
        }
        return new Trip(roads, outbound, first.id(), second.id(), onwardId);
    }

    public static RoadNetwork remoteCopy(ServerLevel level, Trip trip, int offset) {
        RoadNetwork roads = new RoadNetwork();
        var points = new ArrayList<>(trip.road().points().stream().map(point -> point.east(offset)).toList());
        if (!trip.road().key().first().equals(trip.from())) Collections.reverse(points);
        roads.discover(new CrystalNetworkData.Node(trip.from(), 1, level.dimension(), points.getFirst(), null, "", 0));
        roads.discover(new CrystalNetworkData.Node(trip.to(), 2, level.dimension(), points.getLast(), null, "", 0));
        link(roads, trip.from(), trip.to(), points);
        return roads;
    }

    // Synthetic nodes must not advance the global crystal discovery cursor.
    private static CrystalNetworkData.Node node(ServerLevel level, BlockPos position) {
        return new CrystalNetworkData.Node(UUID.randomUUID(), 0, level.dimension(), position, null, "", 0);
    }

    private static RoadNetwork.Road link(RoadNetwork roads, UUID from, UUID to, List<BlockPos> points) {
        var key = new RoadNetwork.Key(from, to);
        var road = roads.road(key);
        if (road == null) throw new IllegalStateException("Fixture road was not registered");
        if (!key.first().equals(from)) Collections.reverse(points);
        if (!roads.setRoute(road, points)) throw new IllegalStateException("Fixture road could not be opened");
        road.finished.set(0, points.size());
        road.paved = true;
        return road;
    }

    private static List<BlockPos> line(ServerLevel level, BlockPos from, int length, boolean east, boolean grade) {
        List<BlockPos> points = new ArrayList<>();
        for (int step = -3; step < length + 3; step++) {
            BlockPos center = east ? from.east(step) : from.south(step);
            if (grade && step >= length / 2) center = center.above();
            if (step >= 0 && step < length) points.add(center);
            for (int side = -3; side <= 3; side++) {
                var floor = east ? center.south(side).below() : center.east(side).below();
                level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
            }
        }
        return points;
    }

    private CaravanRoadFixture() {}
}
