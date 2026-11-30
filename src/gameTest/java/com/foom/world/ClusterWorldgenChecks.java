package com.foom.world;

import com.foom.crystal.CrystalRegistry;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom")
@PrefixGameTestTemplate(false)
public final class ClusterWorldgenChecks {
    private static final ClusterWorldgenConfig.Settings SETTINGS = new ClusterWorldgenConfig.Settings(
            20, 5, -48, 64, -32, 16, 3, 10, 2, 5,
            List.of(ResourceLocation.withDefaultNamespace("stone"), ResourceLocation.withDefaultNamespace("deepslate")));

    @GameTest(template = "caterpillar_check")
    public static void chunkLoadNeverGeneratesClusters(GameTestHelper helper) {
        var level = helper.getLevel();
        var variant = CrystalClusterWorldgen.ETHER;
        var settings = ClusterWorldgenConfig.settings(variant);
        var layout = new ClusterLayout(level.getSeed(), variant.toString().hashCode(), settings);
        for (int x = 0; x < 32; x++) {
            var chunkPos = new ChunkPos(x, -32);
            for (var site : layout.sites(chunkPos)) {
                var probes = layout.probes(site);
                if (probes.isEmpty()) continue;
                var probe = probes.getFirst();
                var target = new BlockPos(probe.x(), probe.top(), probe.z());
                // The detached chunk has the only eligible floor directly below the first probe.
                var chunk = new LevelChunk(level, chunkPos);
                chunk.setBlockState(target.below(), Blocks.STONE.defaultBlockState(), false);
                chunk.setBlockState(target.above(4), Blocks.STONE.defaultBlockState(), false);
                helper.assertTrue(CrystalClusterWorldgen.canPlace(chunk, target, settings), "fixture has no eligible floor");

                NeoForge.EVENT_BUS.post(new ChunkEvent.Load(chunk, false));
                helper.assertTrue(chunk.getBlockState(target).isAir(), "cluster placed on reload");
                NeoForge.EVENT_BUS.post(new ChunkEvent.Load(chunk, true));
                helper.assertTrue(chunk.getBlockState(target).isAir(), "cluster placed on first load");

                chunk.setBlockState(target, CrystalRegistry.ETHER_CLUSTER.get().defaultBlockState(), false);
                NeoForge.EVENT_BUS.post(new ChunkEvent.Load(chunk, false));
                helper.assertTrue(chunk.getBlockState(target).is(CrystalRegistry.ETHER_CLUSTER.get()),
                        "existing cluster was lost on reload");
                helper.succeed();
                return;
            }
        }
        helper.fail("no probe found for chunk-load regression fixture");
    }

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
    public static void deterministicProbesStayWithinTheirChunkAndHeightRange(GameTestHelper helper) {
        var layout = new ClusterLayout(37121L, "foom:ether".hashCode(), SETTINGS);
        var repeated = new ClusterLayout(37121L, "foom:ether".hashCode(), SETTINGS);
        for (int x = -2; x <= 2; x++) {
            var chunk = new ChunkPos(x, -1);
            var sites = layout.sites(chunk);
            repeated.sites(new ChunkPos(x + 1, -1));
            helper.assertTrue(sites.equals(repeated.sites(chunk)), "search areas depended on query order");
            int probes = 0;
            for (var site : sites) {
                var candidates = layout.probes(site);
                helper.assertTrue(candidates.equals(repeated.probes(site)), "probes depended on query order");
                probes += candidates.size();
                for (var probe : candidates) {
                    int dx = probe.x() - site.x();
                    int dz = probe.z() - site.z();
                    helper.assertTrue(chunk.equals(new ChunkPos(new BlockPos(probe.x(), probe.top(), probe.z())))
                                    && dx * dx + dz * dz <= ClusterLayout.SEARCH * ClusterLayout.SEARCH
                                    && probe.bottom() >= SETTINGS.minY() && probe.top() <= SETTINGS.maxY(),
                            "probe left its chunk, search area or configured heights");
                }
            }
            helper.assertTrue(sites.isEmpty() || probes == SETTINGS.attempts(), "incorrect per-chunk probe budget");
        }
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void anyPlacementsInDistinctSearchAreasObeySpacingAndDensity(GameTestHelper helper) {
        var layout = new ClusterLayout(37121L, "foom:ether".hashCode(), SETTINGS);
        var sites = new ArrayList<ClusterLayout.Site>();
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) sites.addAll(layout.sites(new ChunkPos(x, z)));
        }
        helper.assertTrue(sites.size() > 3, "no meaningful set of adjacent search areas");
        int spacing = SETTINGS.spacing() + 2 * ClusterLayout.SEARCH;
        int diameter = 2 * (SETTINGS.radius() + ClusterLayout.SEARCH);
        for (int a = 0; a < sites.size(); a++) {
            for (int b = a + 1; b < sites.size(); b++) {
                int ab = horizontalSquared(sites.get(a), sites.get(b));
                helper.assertTrue(ab >= spacing * spacing, "positions can fall below the minimum spacing");
                if (ab > diameter * diameter) continue;
                for (int c = b + 1; c < sites.size(); c++) {
                    int ac = horizontalSquared(sites.get(a), sites.get(c));
                    int bc = horizontalSquared(sites.get(b), sites.get(c));
                    helper.assertTrue(Math.max(ac, bc) > diameter * diameter,
                            "three placements can fit in one density sphere");
                }
            }
        }
        helper.succeed();
    }

    private static int horizontalSquared(ClusterLayout.Site a, ClusterLayout.Site b) {
        int dx = a.x() - b.x();
        int dz = a.z() - b.z();
        return dx * dx + dz * dz;
    }
}
