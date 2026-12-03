package com.foom.entity;

/** A behavior shared by intrinsic organs and additional mutations. */
public enum CaterpillarAbility {
    ARMOR(0),
    GILLS(0),
    FINS(0),
    FRONT_CLAWS(200),
    SCANNER(3600),
    GLOW_TIPS(0),
    BOMBARDIER(120),
    ELECTRIC_SPINES(300),
    DIGGING_JAWS(10),
    CAMOUFLAGE(0),
    SPRING_LEGS(160),
    SYMBIONT(200),
    FUR_BED(0),
    WINGS(0);

    private final int interval;

    CaterpillarAbility(int interval) {
        this.interval = interval;
    }

    public int interval() {
        return interval;
    }
}
