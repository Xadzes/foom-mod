package com.foom.entity;

public enum CaterpillarVisualTrait {
    LONG_ANTENNAE("long_antennae", 0x01),
    SIDE_SPIKES("side_spikes", 0x02),
    BONE_VISOR("bone_visor", 0x04),
    FLUFFY_CREST("fluffy_crest", 0x08),
    CRYSTAL_HORNS("crystal_horns", 0x10);

    private final String id;
    private final int bit;

    CaterpillarVisualTrait(String id, int bit) {
        this.id = id;
        this.bit = bit;
    }

    public String id() {
        return id;
    }

    int bit() {
        return bit;
    }

    public boolean isSet(int mask) {
        return (mask & bit) != 0;
    }
}
