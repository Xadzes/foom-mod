package com.foom;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class FoomClientConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue MOUNT_CAMERA;
    public static final ModConfigSpec.BooleanValue EXPERIMENTAL_POLYGON_HEAD;

    static {
        var builder = new ModConfigSpec.Builder();
        MOUNT_CAMERA = builder.comment("Ease out the third-person camera while riding a foom.")
                .define("mountCameraZoom", true);
        EXPERIMENTAL_POLYGON_HEAD = builder.comment("Use the experimental Blockbench head if the default polygon anatomy cannot load.")
                .define("experimentalPolygonHead", false);
        SPEC = builder.build();
    }

    private FoomClientConfig() {}
}
