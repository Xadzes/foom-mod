package com.foom.entity;

import net.minecraft.util.RandomSource;

public enum CaterpillarVariant {
    GREEN_YELLOW("green_yellow"),
    PURPLE_ORANGE("purple_orange"),
    BLUE_LIME("blue_lime");

    private static final CaterpillarVariant[] VARIANTS = values();
    private final String id;

    CaterpillarVariant(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    static CaterpillarVariant random(RandomSource random) {
        return VARIANTS[random.nextInt(VARIANTS.length)];
    }

    static CaterpillarVariant byId(String id) {
        for (CaterpillarVariant variant : VARIANTS) {
            if (variant.id.equals(id)) {
                return variant;
            }
        }
        return GREEN_YELLOW;
    }
}
