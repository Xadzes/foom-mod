package com.foom.road;

import com.foom.Foom;
import com.foom.crystal.CrystalNetworkData;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RoadNetworkChecks {
    @GameTest(template = "caterpillar_check")
    public static void closestSettlementsConnectOnceAndRoundTrip(GameTestHelper helper) {
        RoadNetwork network = new RoadNetwork();
        var places = new ArrayList<CrystalNetworkData.Node>();
        for (int i = 0; i < 6; i++) {
            BlockPos pos = new BlockPos(i * 72, 72, 0);
            var dimension = helper.getLevel().dimension();
            var node = new CrystalNetworkData.Node(CrystalNetworkData.nodeId(dimension, pos), i + 1,
                    dimension, pos, null, "", 0);
            places.add(node);
            network.discover(node);
            network.discover(node);
        }
        for (var place : places) {
            var roads = network.connections(place.id());
            helper.assertTrue(roads.size() <= 3 && !roads.isEmpty(), "Unexpected road degree");
            helper.assertTrue(roads.stream().map(RoadNetwork.Road::key).distinct().count() == roads.size(), "Duplicate road");
        }
        var key = new RoadNetwork.Key(places.get(1).id(), places.getFirst().id());
        var road = network.road(key);
        helper.assertTrue(road != null && road == network.road(new RoadNetwork.Key(key.second(), key.first())),
                "The closest road was missing or duplicated");
        var points = List.of(new BlockPos(25, 71, 2), new BlockPos(26, 72, 2));
        network.setRoute(road, points);
        road.finished.set(0, 2);
        road.restored.set(0);
        road.improved.set(1);
        road.paved = true;
        var lookup = helper.getLevel().registryAccess();
        var copy = RoadNetwork.load(network.save(new CompoundTag(), lookup), lookup);
        var restored = copy.road(key);
        helper.assertTrue(copy.roads.size() == network.roads.size() && restored.open() && restored.points().equals(points)
                        && restored.condition(0) == RoadNetwork.Condition.RESTORED
                        && restored.condition(1) == RoadNetwork.Condition.IMPROVED,
                "The persisted route, work or road conditions changed");
        helper.assertTrue(copy.inCorridor(points.getFirst().south(2)) && !copy.inCorridor(points.getFirst().south(3)),
                "The road verge could obstruct its restored corridor");
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void plansWideLoadedRouteWithSingleBlockGrades(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO).atY(24);
        for (int x = 0; x < 10; x++) {
            for (int z = 0; z < 10; z++) {
                level.setBlockAndUpdate(origin.offset(x, x < 5 ? -1 : 0, z), Blocks.STONE.defaultBlockState());
            }
        }
        BlockPos first = origin.offset(2, 0, 5);
        BlockPos second = origin.offset(7, 1, 5);
        var search = new RoadSearch(level, first, second, first, second);
        var points = search.advance();
        helper.assertTrue(!points.isEmpty() && points.getFirst().equals(first) && points.getLast().equals(second),
                "The road search did not cross a loaded terraced corridor");
        for (int i = 1; i < points.size(); i++) {
            var before = points.get(i - 1);
            var after = points.get(i);
            helper.assertTrue(RoadNetwork.horizontalDistance(before, after) == 1
                    && Math.abs(before.getY() - after.getY()) <= 1 && RoadTerrain.passable(level, after),
                    "The resulting route contains an unsafe step");
        }
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void pavingPreservesUnknownAndEditedTerrain(GameTestHelper helper) {
        var level = helper.getLevel();
        // The surface query reads the entire column. Keep this platform above the other road fixtures.
        BlockPos center = helper.absolutePos(new BlockPos(5, 1, 5)).atY(96);
        var chunk = RoadTerrain.loaded(level, center.getX(), center.getZ());
        var previous = chunk.removeData(RoadTerrain.FRESH);
        try {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    level.setBlockAndUpdate(center.offset(dx, -1, dz), Blocks.DIRT.defaultBlockState());
                    for (int dy = 0; dy < 4; dy++) {
                        level.setBlockAndUpdate(center.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                    }
                }
            }
            helper.assertTrue(RoadTerrain.passable(level, center), "A flat five-block corridor was rejected at "
                    + center + " with surface " + RoadTerrain.surface(level, center.getX(), center.getZ()));
            helper.assertTrue(!RoadTerrain.pave(level, center, Direction.EAST, false), "Unknown terrain was paved");
            chunk.setData(RoadTerrain.FRESH, new BitSet());
            BlockPos edited = center.below();
            level.setBlockAndUpdate(edited, Blocks.STONE_BRICKS.defaultBlockState());
            level.setBlockAndUpdate(edited, Blocks.DIRT.defaultBlockState());
            helper.assertTrue(!RoadTerrain.mayPave(level, chunk, edited), "An edited column was accepted");
            if (RoadTerrain.loaded(level, center.getX(), center.getZ() + 1) == chunk) {
                helper.assertTrue(RoadTerrain.mayPave(level, chunk, edited.south()), "A fresh column was rejected");
            }
            RoadTerrain.pave(level, center, Direction.EAST, false);
            helper.assertTrue(level.getBlockState(edited).is(Blocks.DIRT), "Player terrain was overwritten");
            level.setBlockAndUpdate(center.east(), Blocks.WATER.defaultBlockState());
            helper.assertTrue(!RoadTerrain.passable(level, center), "A flooded corridor was accepted");
        } finally {
            if (previous == null) chunk.removeData(RoadTerrain.FRESH);
            else chunk.setData(RoadTerrain.FRESH, previous);
        }
        helper.succeed();
    }
}
