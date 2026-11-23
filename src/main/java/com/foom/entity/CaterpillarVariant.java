package com.foom.entity;

import net.minecraft.util.RandomSource;

public enum CaterpillarVariant {
    FOREST("forest", 30),
    TWILIGHT("twilight", 27),
    AZURE("azure", 27),
    SAND("sand", 15),
    ECLIPSE("eclipse", 1),
    AMETHYST("amethyst", 8),
    OBSIDIAN("obsidian", 5),
    TURQUOISE("turquoise", 10);

    private static final CaterpillarVariant[] VARIANTS = values();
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
        int roll = random.nextInt(100);
        if (roll < AMETHYST.weight) return AMETHYST;
        if (roll < AMETHYST.weight + OBSIDIAN.weight) return OBSIDIAN;
        if (roll < AMETHYST.weight + OBSIDIAN.weight + TURQUOISE.weight) return TURQUOISE;
        roll = random.nextInt(100);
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
            case "amethyst" -> AMETHYST;
            case "obsidian" -> OBSIDIAN;
            case "turquoise" -> TURQUOISE;
            default -> FOREST;
        };
    }
}
