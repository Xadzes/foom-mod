package com.foom.entity;

/** A behavior shared by intrinsic organs and additional mutations. */
public enum CaterpillarAbility {
    ARMOR(0, CaterpillarElement.EARTH),
    GILLS(0, CaterpillarElement.WATER),
    FINS(0, CaterpillarElement.WATER),
    FRONT_CLAWS(200),
    SCANNER(3600),
    GLOW_TIPS(0),
    BOMBARDIER(120, CaterpillarElement.FIRE),
    RUNNER_LEGS(0),
    ELECTRIC_SPINES(300, CaterpillarElement.LIGHTNING),
    DIGGING_JAWS(10, CaterpillarElement.EARTH),
    CAMOUFLAGE(0, CaterpillarElement.DARKNESS),
    SPRING_LEGS(160),
    SYMBIONT(200),
    FUR_BED(0),
    WINGS(0, CaterpillarElement.ETHER);

    private final int interval;
    private final CaterpillarElement element;

    CaterpillarAbility(int interval) {
        this(interval, CaterpillarElement.NEUTRAL);
    }

    CaterpillarAbility(int interval, CaterpillarElement element) {
        this.interval = interval;
        this.element = element;
    }

    public int interval() {
        return interval;
    }

    public CaterpillarElement element() {
        return element;
    }
}
