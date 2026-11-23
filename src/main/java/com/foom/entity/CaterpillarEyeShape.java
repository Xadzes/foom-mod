package com.foom.entity;

import net.minecraft.util.RandomSource;

public enum CaterpillarEyeShape {
    ROUND("round"),
    NARROW("narrow"),
    OVAL("oval"),
    HOODED("hooded"),
    ASYMMETRIC("asymmetric");

    private static final CaterpillarEyeShape[] SHAPES = values();
    private final String id;

    CaterpillarEyeShape(String id) {
        this.id = id;
    }

    String id() {
        return id;
    }

    static CaterpillarEyeShape byId(String id) {
        for (var shape : SHAPES) {
            if (shape.id.equals(id)) return shape;
        }
        return ROUND;
    }

    static CaterpillarEyeShape random(RandomSource random) {
        return SHAPES[random.nextInt(SHAPES.length)];
    }
}
