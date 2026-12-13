package com.foom.road;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class RoadConfig {
    public static final ModConfigSpec SPEC;
    static final ModConfigSpec.BooleanValue BUILD;
    static final ModConfigSpec.BooleanValue ALLOW_PAVING;

    static boolean constructionEnabled() {
        return ALLOW_PAVING.get() && BUILD.get();
    }
    static final ModConfigSpec.IntValue LINK_DISTANCE;
    public static final ModConfigSpec.IntValue MAX_CARAVANS;
    public static final ModConfigSpec.IntValue SMALL_WEIGHT;
    public static final ModConfigSpec.IntValue MEDIUM_WEIGHT;
    public static final ModConfigSpec.IntValue GUARDED_WEIGHT;

    static {
        var builder = new ModConfigSpec.Builder();
        // Existing worlds may already have automaticConstruction=true.
        ALLOW_PAVING = builder.comment("Opt in to legacy physical road placement. Route planning stays active.")
                .define("allowLegacyPaving", false);
        BUILD = builder.comment("Lay physical road surfaces on verified natural terrain.")
                .define("automaticConstruction", true);
        LINK_DISTANCE = builder.comment("Maximum horizontal distance between linked settlements.")
                .defineInRange("maximumLinkDistance", 3000, 128, 3000);
        builder.push("caravans");
        MAX_CARAVANS = builder.comment("Maximum active caravans in the Overworld. Set to 0 to disable.")
                .defineInRange("maximumActive", 4, 0, 24);
        SMALL_WEIGHT = builder.defineInRange("smallWeight", 55, 0, 1000);
        MEDIUM_WEIGHT = builder.defineInRange("mediumWeight", 30, 0, 1000);
        GUARDED_WEIGHT = builder.defineInRange("guardedWeight", 15, 0, 1000);
        builder.pop();
        SPEC = builder.build();
    }

    private RoadConfig() {}
}
