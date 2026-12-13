package com.foom.world;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class ClusterWorldgenConfig {
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.IntValue ATTEMPTS, VERTICAL_SEARCH_RADIUS, MIN_Y, MAX_Y, FAVORED_MIN, FAVORED_MAX, FAVORED_WEIGHT;
    private static final ModConfigSpec.IntValue RADIUS, DENSITY, SPACING;
    private static final ModConfigSpec.ConfigValue<List<? extends String>> SUPPORTS;
    private static final ModConfigSpec.IntValue FIRE_ATTEMPTS, FIRE_VERTICAL_SEARCH, FIRE_MIN_Y, FIRE_MAX_Y,
            FIRE_DENSITY_RADIUS, FIRE_DENSITY, FIRE_SPACING, FIRE_LAVA_RADIUS;
    private static final ModConfigSpec.DoubleValue FIRE_CHANCE, FIRE_LAVA_MULTIPLIER;
    private static final ModConfigSpec.ConfigValue<List<? extends String>> FIRE_SUPPORTS;
    private static final ModConfigSpec.DoubleValue WATER_OCEAN_CHANCE, WATER_CAVE_CHANCE;
    static final ModConfigSpec.DoubleValue EARTH_CAVE_CHANCE, ICE_CHANCE, LIGHTNING_CHANCE, DARKNESS_CHANCE;
    private static final ModConfigSpec.IntValue WATER_OCEAN_COLUMNS, WATER_CAVE_COLUMNS, WATER_CAVE_MIN_Y, WATER_CAVE_MAX_Y;

    static {
        var builder = new ModConfigSpec.Builder();
        builder.comment("Settings apply to newly decorated chunks. Keep them fixed to preserve spacing across generation sessions.")
                .push("ether");
        ATTEMPTS = builder.comment("Candidate budget per chunk. Zero disables generation.")
                .defineInRange("attemptsPerChunk", 20, 0, 128);
        VERTICAL_SEARCH_RADIUS = builder.comment("Vertical blocks searched above and below each sampled height.")
                .defineInRange("verticalSearchRadius", 3, 0, 12);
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
        builder.comment("Overworld fire clusters. Changes affect newly decorated chunks only. Keep spacing settings fixed between sessions.")
                .push("fire");
        FIRE_ATTEMPTS = builder.comment("Maximum vertical probes per chunk. Zero disables generation.")
                .defineInRange("attemptsPerChunk", 36, 0, 128);
        FIRE_VERTICAL_SEARCH = builder.defineInRange("verticalSearchRadius", 5, 0, 12);
        FIRE_MIN_Y = builder.defineInRange("minY", -48, -63, 319);
        FIRE_MAX_Y = builder.defineInRange("maxY", 64, -63, 319);
        FIRE_DENSITY_RADIUS = builder.defineInRange("densityRadius", 10, 1, 24);
        FIRE_DENSITY = builder.defineInRange("maxDensity", 2, 1, 8);
        FIRE_SPACING = builder.defineInRange("minSpacing", 5, 1, 32);
        FIRE_CHANCE = builder.comment("Base placement probability per eligible reserved site in a dry cave.")
                .defineInRange("placementChance", 0.24, 0.0, 1.0);
        FIRE_LAVA_RADIUS = builder.comment("Spherical lava search radius. Zero disables the lava bonus.")
                .defineInRange("lavaRadius", 8, 0, 16);
        FIRE_LAVA_MULTIPLIER = builder.comment("Relative placement probability near lava, capped at 100%.")
                .defineInRange("lavaMultiplier", 3.0, 1.0, 16.0);
        FIRE_SUPPORTS = builder.comment("Exact block IDs allowed as natural floor and wall supports.")
                .defineListAllowEmpty("supportBlocks", List.of("minecraft:stone", "minecraft:deepslate",
                                "minecraft:andesite", "minecraft:diorite", "minecraft:granite", "minecraft:tuff",
                                "minecraft:calcite", "minecraft:dripstone_block"),
                        () -> "minecraft:stone", value -> value instanceof String id && ResourceLocation.tryParse(id) != null);
        builder.pop();
        builder.comment("Water clusters in newly decorated Overworld chunks. Zero chance disables that habitat.")
                .push("water");
        WATER_OCEAN_CHANCE = builder.defineInRange("oceanChancePerChunk", 0.26, 0.0, 1.0);
        WATER_CAVE_CHANCE = builder.defineInRange("caveChancePerChunk", 0.045, 0.0, 1.0);
        WATER_OCEAN_COLUMNS = builder.defineInRange("oceanColumnsPerChunk", 8, 1, 32);
        WATER_CAVE_COLUMNS = builder.defineInRange("caveColumnsPerChunk", 8, 1, 32);
        WATER_CAVE_MIN_Y = builder.defineInRange("caveMinY", -54, -63, 319);
        WATER_CAVE_MAX_Y = builder.defineInRange("caveMaxY", 48, -63, 319);
        builder.pop();
        builder.push("earth");
        EARTH_CAVE_CHANCE = builder.comment("Chance to search a new Overworld chunk for a dry cave floor. Zero disables generation.")
                .defineInRange("caveChancePerChunk", 0.10, 0.0, 1.0);
        builder.pop();
        ICE_CHANCE = builder.defineInRange("ice.chancePerChunk", 0.14, 0.0, 1.0);
        LIGHTNING_CHANCE = builder.defineInRange("lightning.chancePerChunk", 0.12, 0.0, 1.0);
        DARKNESS_CHANCE = builder.defineInRange("darkness.chancePerChunk", 0.065, 0.0, 1.0);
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

    record FireSettings(Settings layout, double chance, int lavaRadius, double lavaMultiplier) {
        double chance(boolean nearLava) {
            return nearLava ? Math.min(1.0, chance * lavaMultiplier) : chance;
        }
    }

    static FireSettings fireSettings() {
        int minY = FIRE_MIN_Y.get();
        int maxY = FIRE_MAX_Y.get();
        var layout = new Settings(FIRE_ATTEMPTS.get(), FIRE_VERTICAL_SEARCH.get(), minY, maxY, minY, maxY, 1,
                FIRE_DENSITY_RADIUS.get(), FIRE_DENSITY.get(), FIRE_SPACING.get(),
                FIRE_SUPPORTS.get().stream().map(ResourceLocation::parse).toList());
        return new FireSettings(layout, FIRE_CHANCE.get(), FIRE_LAVA_RADIUS.get(), FIRE_LAVA_MULTIPLIER.get());
    }

    record WaterSettings(double oceanChance, double caveChance, int oceanColumns, int caveColumns,
                         int caveMinY, int caveMaxY) {}

    static WaterSettings waterSettings() {
        return new WaterSettings(WATER_OCEAN_CHANCE.get(), WATER_CAVE_CHANCE.get(), WATER_OCEAN_COLUMNS.get(),
                WATER_CAVE_COLUMNS.get(), WATER_CAVE_MIN_Y.get(), WATER_CAVE_MAX_Y.get());
    }

    private ClusterWorldgenConfig() {}
}
