package com.foom.entity;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.SpawnGroupData;

final class CrystallixPack implements SpawnGroupData {
    private static final int SINGLE_RANGED_CHANCE = 20;
    private static final int GROUP_RANGED_CHANCE = 40;

    private final int rangedIndex;
    private int joined;

    private CrystallixPack(int rangedIndex) {
        this.rangedIndex = rangedIndex;
    }

    static CrystallixPack roll(int size, RandomSource random) {
        int chance = size == 1 ? SINGLE_RANGED_CHANCE : GROUP_RANGED_CHANCE;
        return new CrystallixPack(random.nextInt(100) < chance ? random.nextInt(size) : -1);
    }

    CrystallixVariant next() {
        return joined++ == rangedIndex ? CrystallixVariant.RANGED : CrystallixVariant.MELEE;
    }
}
