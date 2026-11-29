package com.foom.entity;

import net.minecraft.util.RandomSource;

final class CaterpillarPack {
    private CaterpillarPack() {}

    static int roll(RandomSource random) {
        int roll = random.nextInt(100);
        if (roll < 60) return 2;
        if (roll < 80) return 3;
        if (roll < 95) return 4;
        return 5;
    }
}
