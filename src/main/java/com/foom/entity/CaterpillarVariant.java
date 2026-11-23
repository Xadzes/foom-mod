package com.foom.entity;

import net.minecraft.util.RandomSource;

public enum CaterpillarVariant {
    FOREST("forest", 30),
    TWILIGHT("twilight", 27),
    AZURE("azure", 27),
    SAND("sand", 15),
    ECLIPSE("eclipse", 1);

    private static final CaterpillarVariant[] VARIANTS = values();
    private static final int TOTAL_WEIGHT = java.util.Arrays.stream(VARIANTS).mapToInt(variant -> variant.weight).sum();
    private final String id;
    private final int weight;

    CaterpillarVariant(String id, int weight) {
        this.id = id;
        this.weight = weight;
    }

    public String id() {
        return id;
    }

    static CaterpillarVariant random(RandomSource random) {
        int roll = random.nextInt(TOTAL_WEIGHT);
        for (CaterpillarVariant variant : VARIANTS) {
            roll -= variant.weight;
            if (roll < 0) {
                return variant;
            }
        }
        throw new IllegalStateException("Invalid foom color weights");
    }

    static CaterpillarVariant byId(String id) {
        return switch (id) {
            case "green_yellow", "forest" -> FOREST;
            case "purple_orange", "twilight" -> TWILIGHT;
            case "blue_lime", "azure" -> AZURE;
            case "sand" -> SAND;
            case "eclipse" -> ECLIPSE;
            default -> FOREST;
        };
    }
}
