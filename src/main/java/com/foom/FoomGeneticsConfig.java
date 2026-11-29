package com.foom;

import com.foom.entity.CaterpillarGenome.Form;
import com.foom.entity.CaterpillarGenome.Organ;
import java.util.HashMap;
import java.util.Locale;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class FoomGeneticsConfig {
    public static final ModConfigSpec SPEC;
    private static final HashMap<Form, ModConfigSpec.IntValue> FORMS = new HashMap<>();
    private static final HashMap<Organ, ModConfigSpec.IntValue> ORGANS = new HashMap<>();

    static {
        var builder = new ModConfigSpec.Builder();
        builder.comment("Relative weights when a natural foom rolls a specialized phenotype.").push("phenotypes");
        for (Form form : Form.values()) {
            if (form != Form.LAND && form.weight > 0) FORMS.put(form, builder.defineInRange(key(form.name()), form.weight, 1, 1000));
        }
        builder.pop().comment("Relative weights when a compatible additional mutation is rolled.").push("mutations");
        for (Organ organ : Organ.values()) {
            if (organ.spawnChance > 0) ORGANS.put(organ, builder.defineInRange(key(organ.name()), organ.spawnChance, 1, 1000));
        }
        builder.pop();
        SPEC = builder.build();
    }

    public static int weight(Form form) {
        var value = FORMS.get(form);
        return SPEC.isLoaded() && value != null ? value.get() : form.weight;
    }

    public static int weight(Organ organ) {
        var value = ORGANS.get(organ);
        return SPEC.isLoaded() && value != null ? value.get() : organ.spawnChance;
    }

    private static String key(String id) { return id.toLowerCase(Locale.ROOT); }
    private FoomGeneticsConfig() {}
}
