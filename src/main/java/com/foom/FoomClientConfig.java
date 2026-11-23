package com.foom;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class FoomClientConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue MOUNT_CAMERA;

    static {
        var builder = new ModConfigSpec.Builder();
        MOUNT_CAMERA = builder.comment("Ease out the third-person camera while riding a foom.")
                .define("mountCameraZoom", true);
        SPEC = builder.build();
    }

    private FoomClientConfig() {}
}
