package com.foom.world;

import java.util.ArrayList;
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
        var one = layout.sites(first);
        var two = layout.sites(second);
        var repeated = new ClusterLayout(37121L, "foom:ether".hashCode(), SETTINGS);
        helper.assertTrue(two.equals(repeated.sites(second)) && one.equals(repeated.sites(first)),
                "reservations depended on query order");
        for (var site : one) {
            for (var probe : layout.probes(site)) {
                for (int y : new int[]{probe.top(), probe.bottom()}) {
                    var boundary = new BlockPos(probe.x(), y, probe.z());
                    int dx = probe.x() - site.x(), dz = probe.z() - site.z();
                    helper.assertTrue(first.equals(new ChunkPos(boundary))
                                    && dx*dx + dz*dz <= ClusterLayout.SEARCH*ClusterLayout.SEARCH
                                    && y >= SETTINGS.minY() && y <= SETTINGS.maxY(),
                            "candidate left its chunk or reservation sphere");
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void reservationEnvelopesKeepSpacingAndDensityAcrossChunks(GameTestHelper helper) {
        var layout = new ClusterLayout(37121L, "foom:ether".hashCode(), SETTINGS);
        var sites = new ArrayList<ClusterLayout.Site>();
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) sites.addAll(layout.sites(new ChunkPos(x,z)));
        }
        helper.assertTrue(sites.size() > 3, "missing grid sites");
        int spacingWithSearch = SETTINGS.spacing() + 2*ClusterLayout.SEARCH;
        int diameterWithSearch = 2*(SETTINGS.radius()+ClusterLayout.SEARCH);
        for (int a = 0; a < sites.size(); a++) {
            for (int b = a+1; b < sites.size(); b++) {
                int ab = horizontalSquared(sites.get(a),sites.get(b));
                helper.assertTrue(ab >= spacingWithSearch*spacingWithSearch, "search areas can place too close");
                if (ab > diameterWithSearch*diameterWithSearch) continue;
                for (int c = b+1; c < sites.size(); c++) {
                    int ac = horizontalSquared(sites.get(a),sites.get(c));
                    int bc = horizontalSquared(sites.get(b),sites.get(c));
                    helper.assertTrue(Math.max(ac,bc) > diameterWithSearch*diameterWithSearch,
                            "three search areas can reach one density sphere");
                }
            }
        }
        helper.succeed();
    }

    private static int horizontalSquared(ClusterLayout.Site a, ClusterLayout.Site b) {
        int x = a.x()-b.x(), z = a.z()-b.z();
        return x*x+z*z;
    }
}
