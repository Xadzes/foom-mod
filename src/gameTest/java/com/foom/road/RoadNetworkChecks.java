package com.foom.road;

import com.foom.Foom;
import com.foom.crystal.CrystalNetworkData;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom_roads")
@PrefixGameTestTemplate(false)
public final class RoadNetworkChecks {
    @GameTest(template = "caterpillar_check")
    public static void playerSelectsBeyondAutomaticLinks(GameTestHelper helper) {
        var graph = new RoadNetwork();
        var level = helper.getLevel();
        var ids = new ArrayList<java.util.UUID>();
        for (int i = 0; i < 7; i++) {
            var pos = new BlockPos(i * 300, 70, 0);
            var id = CrystalNetworkData.nodeId(level.dimension(), pos);
            ids.add(id);
            graph.discover(new CrystalNetworkData.Node(id, i + 1, level.dimension(), pos, null, "plains", "Берег", 0));
        }
        var a = ids.getFirst();
        var player = java.util.UUID.randomUUID();
        helper.assertTrue(graph.destinations(a).equals(ids.subList(1,7)), "Directions missing or unsorted");
        var key = new RoadNetwork.Key(a, ids.get(6));
        helper.assertTrue(graph.road(key) == null && graph.survey(a, ids.get(6), player, 5), "Manual link refused");
        helper.assertTrue(!graph.survey(a, ids.get(6), java.util.UUID.randomUUID(), 7), "Foreign cancellation");
        helper.assertTrue(graph.survey(a, ids.get(5), player, 5) && graph.road(key).exploring(), "Concurrent job displaced the first survey");
        helper.assertTrue(graph.survey(a, ids.get(6), player, 6), "Explicit pause failed");
        var copy = RoadNetwork.load(graph.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
        helper.assertTrue(copy.road(key).paused && copy.survey(a, ids.get(6), player, 5)
                && copy.survey(a, ids.get(6), player, 7) && !copy.road(key).exploring(), "Resume/cancel failed");
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void unpaidRoadCannotBuild(GameTestHelper helper) {
        var trip = CaravanRoadFixture.runway(helper.getLevel(), helper.absolutePos(BlockPos.ZERO).atY(137), false);
        var road = trip.road();
        road.finished.clear();
        road.paved = false;
        RoadConstruction.build(helper.getLevel(), trip.roads(), road);
        helper.assertTrue(road.finished.isEmpty() && !road.open(), "Unpaid road built");
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void linksSettlementsBeyondTheOldRange(GameTestHelper helper) {
        var network = new RoadNetwork();
        var level = helper.getLevel();
        var from = new BlockPos(0, 64, 0);
        var to = new BlockPos(2990, 64, 0);
        var beyond = new BlockPos(-3010, 64, 0);
        var points = List.of(from, to, beyond);
        for (int index = 0; index < points.size(); index++) {
            var pos = points.get(index);
            network.discover(new CrystalNetworkData.Node(CrystalNetworkData.nodeId(level.dimension(), pos),
                    index + 1, level.dimension(), pos, null, "", 0));
        }
        helper.assertTrue(network.roads.size() == 1 && network.lastSettlement() == 3,
                "Road graph did not respect the configured 3000-block range");
        helper.succeed();
    }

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
                level.setBlockAndUpdate(origin.offset(x,-2,z),Blocks.STONE.defaultBlockState());
            }
        }
        BlockPos first = origin.offset(2, 0, 5);
        BlockPos second = origin.offset(7, 1, 5);
        var search = new RoadSearch(level, first, second, first, second);
        // Engineered roads require proven natural foundations even on a short incline.
        var columns=new HashMap<LevelChunk,BitSet>();
        for(int x=0;x<10;x++)for(int z=0;z<10;z++){
            var chunk=RoadTerrain.loaded(level,origin.getX()+x,origin.getZ()+z);
            if(!columns.containsKey(chunk))columns.put(chunk,chunk.hasData(RoadTerrain.FRESH)?chunk.getData(RoadTerrain.FRESH):null);
        }
        List<BlockPos> points;
        try{
            columns.keySet().forEach(c->c.setData(RoadTerrain.FRESH,new BitSet()));
            points=search.advance();
            // The profile can intentionally cut a step. Validate the finished cross sections.
            for(int i=0;i<points.size();i++)for(int code:search.plan.strips.get(i)){
                var pos=search.plan.at(points.get(i),code);
                helper.assertTrue(CivilWorks.allowed(level,pos,level.getBlockState(pos),true),"Unsafe grade operation");
                RoadTerrain.place(level,pos,CivilPlan.action(code).block.defaultBlockState());
            }
        }finally{
            columns.forEach((c,data)->{if(data==null)c.removeData(RoadTerrain.FRESH);else c.setData(RoadTerrain.FRESH,data);});
        }
        helper.assertTrue(!points.isEmpty() && points.getFirst().equals(first) && points.getLast().equals(second),
                "The road search did not cross a loaded terraced corridor "+search.status());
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
    public static void shallowsNeedASafeDeckBeforeTravel(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos center = helper.absolutePos(new BlockPos(5, 1, 5)).atY(112);
        var columns = new HashMap<LevelChunk, BitSet>();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                var ground = center.offset(dx, -1, dz);
                var chunk = RoadTerrain.loaded(level, ground.getX(), ground.getZ());
                helper.assertTrue(chunk != null, "Bridge fixture crosses an unloaded test chunk");
                if (!columns.containsKey(chunk)) columns.put(chunk, chunk.hasData(RoadTerrain.FRESH)
                        ? chunk.getData(RoadTerrain.FRESH) : null);
                level.setBlockAndUpdate(ground.below(), Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(ground,
                        (Math.abs(dx) <= 1 ? Blocks.WATER : Blocks.STONE).defaultBlockState());
            }
        }
        try {
            columns.keySet().forEach(chunk -> chunk.setData(RoadTerrain.FRESH, new BitSet()));
            helper.assertTrue(RoadTerrain.surveySurface(level, center.getX(), center.getZ()) == center.getY()
                            && !RoadTerrain.passable(level, center), "Shallows should require construction before passage");
            for (int dx = -1; dx <= 1; dx++) {
                helper.assertTrue(RoadTerrain.pave(level, center.east(dx), Direction.EAST, false),
                        "A bridge row could not be built");
            }
            var deck = level.getBlockState(center.below());
            helper.assertTrue(deck.is(Blocks.OAK_SLAB) && deck.getValue(SlabBlock.TYPE) == SlabType.TOP
                            && deck.getValue(SlabBlock.WATERLOGGED) && RoadTerrain.passable(level, center),
                    "The crossing did not retain water under a passable deck");
        } finally {
            columns.forEach((chunk, data) -> {
                if (data == null) chunk.removeData(RoadTerrain.FRESH);
                else chunk.setData(RoadTerrain.FRESH, data);
            });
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
