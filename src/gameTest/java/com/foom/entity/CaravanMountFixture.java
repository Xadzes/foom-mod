package com.foom.entity;

public final class CaravanMountFixture {
    public static void standardize(Caterpillar mount) {
        mount.setGenome(CaterpillarGenome.LEGACY);
        mount.setSegmentCounts(3, 3);
        mount.setHealth(mount.getMaxHealth());
    }

    private CaravanMountFixture() {}
}
