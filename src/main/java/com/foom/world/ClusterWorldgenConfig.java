package com.foom.world;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class ClusterWorldgenConfig {
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.IntValue ATTEMPTS, VERTICAL_SEARCH_RADIUS, MIN_Y, MAX_Y;
    private static final ModConfigSpec.IntValue FAVORED_MIN, FAVORED_MAX, FAVORED_WEIGHT;
    private static final ModConfigSpec.IntValue RADIUS, DENSITY, SPACING;
    private static final ModConfigSpec.ConfigValue<List<? extends String>> SUPPORTS;

    static {
        var builder = new ModConfigSpec.Builder();
        builder.comment("Settings apply to newly decorated chunks. Keep them fixed to preserve spacing across generation sessions.")
                .push("ether");
        ATTEMPTS = builder.comment("Column and height probes per eligible chunk. Zero disables generation.")
                .defineInRange("attemptsPerChunk", 20, 0, 128);
        VERTICAL_SEARCH_RADIUS = builder.comment("Vertical blocks searched above and below each sampled height.")
                .defineInRange("verticalSearchRadius", 5, 0, 12);
        MIN_Y = builder.defineInRange("minY", -48, -63, 319);
        MAX_Y = builder.defineInRange("maxY", 64, -63, 319);
        FAVORED_MIN = builder.defineInRange("favoredMinY", -32, -63, 319);
        FAVORED_MAX = builder.defineInRange("favoredMaxY", 16, -63, 319);
        FAVORED_WEIGHT = builder.comment("Height weight inside the favored interval, relative to 1 outside.")
                .defineInRange("favoredWeight", 3, 1, 16);
        RADIUS = builder.defineInRange("densityRadius", 10, 1, 24);
        DENSITY = builder.defineInRange("maxDensity", 2, 1, 8);
        SPACING = builder.defineInRange("minSpacing", 5, 1, 32);
        SUPPORTS = builder.comment("Exact block IDs allowed as the floor. An empty list disables placement.")
                .defineListAllowEmpty("supportBlocks", List.of("minecraft:stone", "minecraft:deepslate"),
                        () -> "minecraft:stone", value -> value instanceof String id && ResourceLocation.tryParse(id) != null);
        builder.pop();
        SPEC = builder.build();
    }

    public record Settings(int attempts, int verticalSearchRadius, int minY, int maxY, int favoredMin, int favoredMax, int favoredWeight,
                           int radius, int density, int spacing, List<ResourceLocation> supports) {
        public boolean supports(BlockState floor) {
            return supports.contains(BuiltInRegistries.BLOCK.getKey(floor.getBlock()));
        }
    }

    static Settings settings(ResourceLocation variant) {
        if (!CrystalClusterWorldgen.ETHER.equals(variant)) throw new IllegalArgumentException("Unknown cluster: " + variant);
        return new Settings(ATTEMPTS.get(), VERTICAL_SEARCH_RADIUS.get(), MIN_Y.get(), MAX_Y.get(), FAVORED_MIN.get(), FAVORED_MAX.get(),
                FAVORED_WEIGHT.get(), RADIUS.get(), DENSITY.get(), SPACING.get(),
                SUPPORTS.get().stream().map(ResourceLocation::parse).toList());
    }

    private ClusterWorldgenConfig() {}
}
