package com.foom.world;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Opt-in stratified sample. One row per occupied chunk and block ID. */
final class MineralSurvey {
    static void run(ServerLevel level, int side) throws IOException {
        var source = level.getChunkSource();
        var biomes = source.getGenerator().getBiomeSource();
        var sampler = source.randomState().sampler();
        var centers = new TreeMap<String, ChunkPos>();
        centers.put("fixed", new ChunkPos(32, -29));
        for (int i = 1; i < 800 && centers.size() < 4; i++) {
            int x = i * 37 % 521 - 260;
            int z = i * 71 % 499 - 249;
            var biome = biomes.getNoiseBiome(x * 4, 25, z * 4, sampler);
            if (biome.is(BiomeTags.IS_MOUNTAIN)) centers.putIfAbsent("mountain", new ChunkPos(x,z));
            else if (biome.is(BiomeTags.IS_OCEAN)) centers.putIfAbsent("ocean", new ChunkPos(x,z));
            else if (biome.value().coldEnoughToSnow(new BlockPos(x * 16, 75, z * 16)))
                centers.putIfAbsent("cold", new ChunkPos(x,z));
        }
        var ids = new java.util.HashMap<Block, String>();
        BuiltInRegistries.BLOCK.forEach(block -> {
            var id = BuiltInRegistries.BLOCK.getKey(block);
            if (id.getNamespace().equals("foom") && id.getPath().endsWith("_cluster")) ids.put(block, id.getPath());
        });
        var rows = new StringBuilder("seed,region,x,z,block,count,minY,maxY\n");
        for (var entry : centers.entrySet()) {
            var center = entry.getValue();
            for (int i = 0; i < side * side; i++) {
                int x = center.x + i % side - side / 2;
                int z = center.z + i / side - side / 2;
                var chunk = source.getChunk(x, z, ChunkStatus.FULL, true);
                var counts = new TreeMap<String, java.util.IntSummaryStatistics>();
                for (int s = 0; s < chunk.getSectionsCount(); s++) {
                    var section = chunk.getSection(s);
                    if (!section.maybeHas(state -> ids.containsKey(state.getBlock()))) continue;
                    for (int n = 0; n < 4096; n++) {
                        var id = ids.get(section.getBlockState(n & 15, n >> 8, n >> 4 & 15).getBlock());
                        if (id != null) counts.computeIfAbsent(id, k -> new java.util.IntSummaryStatistics())
                                .accept(chunk.getSectionYFromSectionIndex(s) * 16 + (n >> 8));
                    }
                }
                String prefix = level.getSeed() + "," + entry.getKey() + "," + x + "," + z + ",";
                if (counts.isEmpty()) rows.append(prefix).append("empty,0,,\n");
                counts.forEach((id, stat) -> rows.append(prefix).append(id).append(',').append(stat.getCount())
                        .append(',').append(stat.getMin()).append(',').append(stat.getMax()).append('\n'));
            }
            System.out.println("FOOM minerals " + entry);
            Files.writeString(Path.of("minerals.csv"), rows);
        }
    }
}
