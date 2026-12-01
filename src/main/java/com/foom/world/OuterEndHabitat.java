package com.foom.world;

import com.foom.Foom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;

public final class OuterEndHabitat {
    private static final TagKey<Biome> BIOMES = TagKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "outer_end_islands"));

    public static boolean contains(ServerLevelAccessor level, BlockPos pos) {
        return level.getLevel().dimension().equals(Level.END) && level.getBiome(pos).is(BIOMES);
    }

    private OuterEndHabitat() {}
}
