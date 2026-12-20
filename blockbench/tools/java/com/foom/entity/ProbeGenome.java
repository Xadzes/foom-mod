package com.foom.entity;

public final class ProbeGenome {
    private ProbeGenome() {}

    public static CaterpillarGenome create(CaterpillarGenome.Form form, CaterpillarGenome.Organ mutation) {
        return new CaterpillarGenome(CaterpillarGenome.Body.STANDARD, form, mutation, 1);
    }
}
