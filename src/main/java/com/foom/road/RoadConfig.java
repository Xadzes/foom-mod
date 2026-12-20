package com.foom.road;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class RoadConfig {
    public static final ModConfigSpec SPEC;
    static final ModConfigSpec.BooleanValue PAID_CONSTRUCTION;
    static final ModConfigSpec.IntValue LINK_DISTANCE;
    public static final ModConfigSpec.IntValue MAX_CARAVANS;
    public static final ModConfigSpec.IntValue SMALL_WEIGHT;
    public static final ModConfigSpec.IntValue MEDIUM_WEIGHT;
    public static final ModConfigSpec.IntValue GUARDED_WEIGHT;

    static final ModConfigSpec.IntValue WIDTH, HEIGHT, GRADE, PREFERRED, STEP, BAND, LIMIT, STRAIGHT, CUT, FILL, BRIDGE, TUNNEL, PIER, LIGHT, MICROS, JOBS, OPS, SPEED;
    static {
        var builder = new ModConfigSpec.Builder();
        PAID_CONSTRUCTION = builder.comment("Allow funded road projects to modify verified natural ground.")
                .define("paidConstruction", true);
        LINK_DISTANCE = builder.comment("Maximum horizontal distance between linked settlements.")
                .defineInRange("maximumLinkDistance", 3000, 128, 5000);
        builder.push("engineering");
        WIDTH = builder.defineInRange("roadWidth", 5, 5, 9);
        HEIGHT = builder.defineInRange("tunnelHeight", 6, 5, 10);
        GRADE = builder.defineInRange("minimumRunPerRise", 4, 4, 16);
        PREFERRED = builder.defineInRange("preferredRunPerRise", 10, 4, 24);
        STEP = builder.defineInRange("sampleStep", 12, 8, 16);
        BAND = builder.defineInRange("initialHalfWidth", 32, 8, 96);
        LIMIT = builder.defineInRange("maximumHalfWidth", 96, 32, 192);
        STRAIGHT = builder.defineInRange("straightnessWeight", 24, 1, 100);
        CUT = builder.defineInRange("excavationWeight", 2, 1, 50);
        FILL = builder.defineInRange("fillWeight", 3, 1, 50);
        BRIDGE = builder.defineInRange("bridgeWeight", 8, 1, 100);
        TUNNEL = builder.defineInRange("tunnelWeight", 6, 1, 100);
        PIER = builder.defineInRange("pierSpacing", 8, 3, 16);
        LIGHT = builder.defineInRange("lampSpacing", 7, 3, 10);
        MICROS = builder.defineInRange("surveyMicros", 2000, 250, 10000);
        JOBS = builder.defineInRange("activeSurveys", 3, 1, 8);
        OPS = builder.defineInRange("blocksPerTick", 12, 1, 64);
        SPEED = builder.defineInRange("botCentimetersPerTick", 32, 5, 100);
        builder.pop();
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
