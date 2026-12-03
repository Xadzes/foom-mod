package com.foom.road;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class RoadConfig {
    public static final ModConfigSpec SPEC;
    static final ModConfigSpec.BooleanValue BUILD;

    static {
        var builder = new ModConfigSpec.Builder();
        BUILD = builder.comment("Build roads on verified terrain in newly generated chunks.")
                .define("automaticConstruction", true);
        SPEC = builder.build();
    }

    private RoadConfig() {}
}
