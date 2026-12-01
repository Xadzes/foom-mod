package com.foom.world;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class WildlifeConfig {
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.IntValue FOOM_WEIGHT, FLYING_WEIGHT, MIN_HERD, MAX_HERD;
    private static final ModConfigSpec.DoubleValue GUARDED_CHANCE;
    private static final ModConfigSpec.BooleanValue LOG_DIAGNOSTICS;

    static {
        var builder = new ModConfigSpec.Builder();
        FOOM_WEIGHT = builder.comment("CREATURE spawn-list weight. Restart after changing; zero disables new leaders.")
                .defineInRange("foomWeight", 32, 0, 100);
        FLYING_WEIGHT = builder.comment("MONSTER spawn-list weight. Restart after changing; zero disables natural flyers.")
                .defineInRange("flyingCrystallixWeight", 4, 0, 100);
        MIN_HERD = builder.defineInRange("minHerdSize", 2, 2, 4);
        MAX_HERD = builder.comment("Values below minHerdSize use minHerdSize.")
                .defineInRange("maxHerdSize", 4, 2, 4);
        GUARDED_CHANCE = builder.comment("Target share of successfully formed herds with guards.")
                .defineInRange("guardedHerdChance", 0.20, 0, 1);
        LOG_DIAGNOSTICS = builder.comment("Log cumulative natural spawn counters once per minute.")
                .define("logDiagnostics", false);
        SPEC = builder.build();
    }

    public static int foomWeight() { return FOOM_WEIGHT.get(); }
    public static int flyingWeight() { return FLYING_WEIGHT.get(); }
    public static int minHerd() { return MIN_HERD.get(); }
    public static int maxHerd() { return Math.max(minHerd(), MAX_HERD.get()); }
    public static boolean logDiagnostics() { return LOG_DIAGNOSTICS.get(); }

    public static double guardedShare() { return GUARDED_CHANCE.get(); }

    private WildlifeConfig() {}
}
