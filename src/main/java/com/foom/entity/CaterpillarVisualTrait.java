package com.foom.entity;

import java.util.HashMap;
import java.util.Map;

public enum CaterpillarVisualTrait {
    LONG_ANTENNAE("long_antennae", 0x01),
    SIDE_SPIKES("side_spikes", 0x02),
    BONE_VISOR("bone_visor", 0x04),
    FLUFFY_CREST("fluffy_crest", 0x08),
    CRYSTAL_HORNS("crystal_horns", 0x10);

    private static final Map<String, CaterpillarVisualTrait> BY_ID;

    static {
        var traits = new HashMap<String, CaterpillarVisualTrait>();
        int used = 0;
        for (var trait : values()) {
            if (Integer.bitCount(trait.bit) != 1 || (used & trait.bit) != 0
                    || traits.putIfAbsent(trait.id, trait) != null) {
                throw new IllegalStateException("Duplicate or invalid foom visual trait: " + trait.id);
            }
            used |= trait.bit;
        }
        BY_ID = Map.copyOf(traits);
    }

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

    static CaterpillarVisualTrait byId(String id) {
        return BY_ID.get(id);
    }

    public boolean isSet(int mask) {
        return (mask & bit) != 0;
    }
}
