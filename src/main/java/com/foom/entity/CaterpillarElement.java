package com.foom.entity;

import net.minecraft.util.RandomSource;

public enum CaterpillarElement {
    NEUTRAL, ETHER, FIRE, WATER, EARTH, ICE, LIGHTNING, DARKNESS, LIGHT;

    public static final java.util.List<CaterpillarElement> ORDINARY =
            java.util.List.of(ETHER, FIRE, WATER, EARTH, ICE, LIGHTNING, DARKNESS);

    static CaterpillarElement ordinary(RandomSource random) {
        return ORDINARY.get(random.nextInt(ORDINARY.size()));
    }

    static CaterpillarElement inherit(CaterpillarElement first, CaterpillarElement second, RandomSource random) {
        return first == second || random.nextBoolean() ? first : second;
    }

    static boolean preferNative(RandomSource random) {
        return random.nextInt(100) < 65;
    }
}
