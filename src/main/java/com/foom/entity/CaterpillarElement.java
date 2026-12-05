package com.foom.entity;

import net.minecraft.util.RandomSource;

public enum CaterpillarElement {
    NEUTRAL, ETHER, FIRE, WATER, EARTH, ICE, LIGHTNING, DARKNESS, LIGHT;

    static CaterpillarElement inherit(CaterpillarElement first, CaterpillarElement second, RandomSource random) {
        return first == second || random.nextBoolean() ? first : second;
    }

    static boolean preferNative(RandomSource random) {
        return random.nextInt(100) < 65;
    }
}
