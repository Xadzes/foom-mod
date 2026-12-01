package com.foom.entity;

import com.foom.world.WildlifeConfig;
import net.minecraft.util.RandomSource;

final class CaterpillarPack {
    private CaterpillarPack() {}

    static int roll(RandomSource random) {
        if (random.nextInt(100) < 14) return 1;
        int min = WildlifeConfig.minHerd();
        return min + random.nextInt(WildlifeConfig.maxHerd() - min + 1);
    }
}
