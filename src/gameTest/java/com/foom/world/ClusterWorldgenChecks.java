package com.foom.world;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom")
@PrefixGameTestTemplate(false)
public final class ClusterWorldgenChecks {
    private static final ClusterWorldgenConfig.Settings SETTINGS = new ClusterWorldgenConfig.Settings(
            20, -48, 64, -32, 16, 3, 10, 2, 5,
            List.of(ResourceLocation.withDefaultNamespace("stone"), ResourceLocation.withDefaultNamespace("deepslate")));

    @GameTest(template = "caterpillar_check")
    public static void requiresDryAirAndNaturalFullSupport(GameTestHelper helper) {
        var level = helper.getLevel();
        var floor = new BlockPos(2, 1, 2);
        var target = floor.above();
        helper.setBlock(target, Blocks.AIR);
        helper.setBlock(floor, Blocks.STONE);
        helper.assertTrue(CrystalClusterWorldgen.canPlace(level, helper.absolutePos(target), SETTINGS), "stone floor rejected");
        helper.setBlock(floor, Blocks.DEEPSLATE);
        helper.assertTrue(CrystalClusterWorldgen.canPlace(level, helper.absolutePos(target), SETTINGS), "deepslate floor rejected");
        helper.setBlock(target, Blocks.WATER);
        helper.assertTrue(!CrystalClusterWorldgen.canPlace(level, helper.absolutePos(target), SETTINGS), "flooded position accepted");
        helper.setBlock(target, Blocks.DIAMOND_ORE);
        helper.assertTrue(!CrystalClusterWorldgen.canPlace(level, helper.absolutePos(target), SETTINGS), "occupied position accepted");
        helper.setBlock(target, Blocks.AIR);
        helper.setBlock(floor, Blocks.DIAMOND_ORE);
        helper.assertTrue(!CrystalClusterWorldgen.canPlace(level, helper.absolutePos(target), SETTINGS), "ore support accepted");
        helper.setBlock(floor, Blocks.AIR);
        helper.assertTrue(!CrystalClusterWorldgen.canPlace(level, helper.absolutePos(target), SETTINGS), "floating position accepted");
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void deterministicReservationsAcrossNegativeChunkEdges(GameTestHelper helper) {
        var layout = new ClusterLayout(37121L, "foom:ether".hashCode(), SETTINGS);
        var first = new ChunkPos(-1, -1);
        var second = new ChunkPos(0, -1);
        var one = layout.acceptedSites(first);
        var two = layout.acceptedSites(second);
        var repeated = new ClusterLayout(37121L, "foom:ether".hashCode(), SETTINGS);
        helper.assertTrue(two.equals(repeated.acceptedSites(second)) && one.equals(repeated.acceptedSites(first)),
                "reservations depended on query order");
        for (var site : one) {
            for (var probe : layout.probes(site)) {
                for (int y : new int[]{probe.top(), probe.bottom()}) {
                    var boundary = new BlockPos(probe.x(), y, probe.z());
                    helper.assertTrue(first.equals(new ChunkPos(boundary)) && boundary.distSqr(site.center()) <= 16,
                            "candidate left its chunk or reservation sphere");
                }
            }
        }
        helper.succeed();
    }
}
