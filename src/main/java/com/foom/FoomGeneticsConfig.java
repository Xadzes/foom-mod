package com.foom;

import com.foom.entity.CaterpillarGenome.Form;
import com.foom.entity.CaterpillarGenome.Organ;
import java.util.EnumMap;
import java.util.Locale;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class FoomGeneticsConfig {
    public static final ModConfigSpec SPEC;
    private static final EnumMap<Form, ModConfigSpec.IntValue> FORMS = new EnumMap<>(Form.class);
    private static final EnumMap<Organ, ModConfigSpec.IntValue> ORGANS = new EnumMap<>(Organ.class);

    static {
        var builder = new ModConfigSpec.Builder();
        builder.comment("Relative weights when a natural foom rolls a specialized phenotype.").push("phenotypes");
        for (Form form : Form.values()) {
            if (form != Form.LAND) FORMS.put(form, builder.defineInRange(id(form), form.weight, 1, 1000));
        }
        builder.pop().comment("Relative weights when a compatible additional mutation is rolled.").push("mutations");
        for (Organ organ : Organ.values()) {
            if (organ.spawnChance > 0) ORGANS.put(organ, builder.defineInRange(id(organ), organ.spawnChance, 1, 1000));
        }
        builder.pop();
        SPEC = builder.build();
    }

    public static int weight(Form form) { return SPEC.isLoaded() ? FORMS.get(form).get() : form.weight; }
    public static int weight(Organ organ) { return SPEC.isLoaded() ? ORGANS.get(organ).get() : organ.spawnChance; }

    private static String id(Enum<?> value) { return value.name().toLowerCase(Locale.ROOT); }
    private FoomGeneticsConfig() {}
}
