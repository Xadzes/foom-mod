package com.foom.road;

import com.foom.economy.FoomEconomy;
import com.foom.entity.RoadBuilder;
import java.util.BitSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom_roads")
@PrefixGameTestTemplate(false)
public final class RoadBuilderChecks {
    static void fund(GameTestHelper helper, RoadNetwork graph, RoadNetwork.Road road, UUID from) {
        var inv = helper.makeMockPlayer(GameType.SURVIVAL).getInventory();
        var materials = java.util.List.of(Items.COBBLESTONE, Items.DIRT, Items.SPRUCE_LOG, FoomEconomy.FOOM_COIN.get());
        for (int i=0;i<4;i++) {
            int required = RoadProject.view(road,"").cost()[i];
            int already = RoadProject.view(road,"").deposits()[i];
            inv.setItem(0, new ItemStack(materials.get(i), required+1));
            if(required==0){
                helper.assertTrue(!graph.order(from,road,inv,i)&&inv.getItem(0).getCount()==1,"Charged for unused material");
                continue;
            }
            helper.assertTrue(graph.order(from, road, inv, i) && !graph.order(road.key().other(from), road, inv, i)
                    && inv.getItem(0).getCount()==already+1, "Duplicate or missing deposit " + i);
        }
        helper.assertTrue(graph.order(from, road, inv, 4) && !graph.order(road.key().other(from), road, inv, 4),
                "Duplicate launch");
    }

    @GameTest(template = "caterpillar_check", batch = "road_order", timeoutTicks = 450)
    public static void depositsRecoveryAndPhysicalCompletion(GameTestHelper helper) {
        var level = helper.getLevel();
        var start = helper.absolutePos(new BlockPos(2, 0, 3)).atY(141);
        var tickets = new java.util.HashSet<net.minecraft.world.level.ChunkPos>();
        for (int x=-3;x<=23;x++) for (int z : new int[]{-3,3}) {
            var chunk = new net.minecraft.world.level.ChunkPos(start.offset(x,0,z));
            if (level.setChunkForced(chunk.x,chunk.z,true)) tickets.add(chunk);
        }
        var trip = CaravanRoadFixture.runway(level, start, false);
        var road = trip.road();
        road.finished.clear();
        road.paved = false;
        for (var point : road.points()) for (int side=-3; side<=3; side++)
            level.getChunkAt(point.south(side)).setData(RoadTerrain.FRESH, new BitSet());
        var chest = start.east(4).south(2).below();
        level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        var inv = helper.makeMockPlayer(GameType.SURVIVAL).getInventory();
        inv.setItem(0, new ItemStack(Items.COBBLESTONE, 2));
        helper.assertTrue(trip.roads().order(trip.from(), road, inv, 0) && inv.getItem(0).isEmpty()
                && !trip.roads().order(trip.to(), road, inv, 4), "Partial payment started a project");
        var graph = RoadNetwork.load(trip.roads().save(new CompoundTag(), level.registryAccess()), level.registryAccess());
        var paid = graph.road(road.key());
        helper.assertTrue(RoadProject.view(paid,"").deposits()[0]==2, "Lost contribution");
        fund(helper, graph, paid, trip.from());
        var obstacle = start.east(9);
        level.setBlockAndUpdate(obstacle, Blocks.BRICKS.defaultBlockState());
        var id = paid.project.worker;
        helper.onEachTick(() -> RoadConstruction.build(level, graph, paid));
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(paid.finished.cardinality()>=3, paid.project.pause))
                .thenExecute(() -> {
                    helper.assertTrue(!paid.open() && level.getEntity(id) instanceof RoadBuilder b && b.getMaxHealth()==100 && b.isNoGravity() && b.getBbWidth()==3F,
                            "Missing flying builder or premature completion");
                    var copy = RoadNetwork.load(graph.save(new CompoundTag(),level.registryAccess()),level.registryAccess())
                            .road(paid.key());
                    helper.assertTrue(copy.finished.equals(paid.finished) && copy.project.ready()
                            && id.equals(copy.project.worker), "Lost active road state");
                    level.getEntity(id).discard();
                }).thenWaitUntil(() -> helper.assertTrue((!paid.project.pause.isEmpty() || paid.project.detours>0)
                        && level.getEntity(id) instanceof RoadBuilder, "Worker failed to recover or stop"))
                .thenExecute(() -> {
                    helper.assertTrue(level.getBlockState(obstacle).is(Blocks.BRICKS), "Player structure removed");
                    if(paid.project.detours==0)level.removeBlock(obstacle, false);
                }).thenWaitUntil(() -> helper.assertTrue(paid.open(), "Closed road " + paid.project.pause))
                .thenExecute(() -> helper.assertTrue(paid.surfaced.cardinality() >= 15 && level.getEntity(id)==null
                        && (paid.project.detours==0 || level.getBlockState(obstacle).is(Blocks.BRICKS))
                        && level.getBlockState(chest).is(Blocks.CHEST) && !graph.order(trip.to(), paid, inv, 4),
                        "Invalid completed road"))
                .thenExecute(() -> tickets.forEach(chunk -> level.setChunkForced(chunk.x,chunk.z,false)))
                .thenSucceed();
    }
}
