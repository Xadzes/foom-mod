package com.foom;

import com.foom.entity.CaterpillarElement;
import com.foom.entity.CaterpillarGenome.Body;
import com.foom.entity.CaterpillarGenome.Form;
import com.foom.entity.CaterpillarGenome.MutationSlot;
import com.foom.entity.CaterpillarGenome.Organ;
import com.foom.entity.CaterpillarVariant;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class FoomGeneticsConfig {
    public static final ModConfigSpec SPEC;
    private static final HashMap<Form, ModConfigSpec.IntValue> FORMS = new HashMap<>();
    private static final HashMap<Organ, ModConfigSpec.IntValue> ORGANS = new HashMap<>();
    private static final EnumMap<MutationSlot, ModConfigSpec.IntValue> INHERITANCE = new EnumMap<>(MutationSlot.class);
    private static final ModConfigSpec.IntValue NEW_MUTATION;
    private static final ModConfigSpec.IntValue ELEMENTAL, FUNCTIONAL;

    public static int spawnPercent(MutationSlot slot) {
        boolean elemental = slot == MutationSlot.ELEMENTAL;
        return SPEC.isLoaded() ? (elemental ? ELEMENTAL : FUNCTIONAL).get() : elemental ? 35 : 25;
    }
    private static final EnumMap<CaterpillarElement, EnumMap<Body, ModConfigSpec.IntValue>> BODY_WEIGHTS =
            new EnumMap<>(CaterpillarElement.class);
    private static final EnumMap<CaterpillarElement, ModConfigSpec.ConfigValue<List<? extends String>>> PALETTES =
            new EnumMap<>(CaterpillarElement.class);

    static {
        var builder = new ModConfigSpec.Builder();
        builder.comment("Relative weights when a natural foom rolls a specialized phenotype.").push("phenotypes");
        for (Form form : Form.values()) {
            if (form != Form.LAND && !form.winged() && form.weight > 0) {
                FORMS.put(form, builder.defineInRange(key(form.name()), form.weight, 1, 1000));
            }
        }
        builder.pop().comment("Relative weights when a compatible additional mutation is rolled.").push("mutations");
        for (Organ organ : Organ.values()) {
            if (organ.spawnChance > 0) ORGANS.put(organ, builder.defineInRange(key(organ.name()), organ.spawnChance, 1, 1000));
        }
        builder.pop();
        builder.push("naturalSpawn");
        ELEMENTAL = builder.defineInRange("elementalPercent", 35, 0, 100);
        FUNCTIONAL = builder.defineInRange("functionalPercent", 25, 0, 100);
        builder.pop().push("inheritance");
        for (MutationSlot slot : MutationSlot.values()) {
            INHERITANCE.put(slot, builder.comment("Percent chance to copy this slot from one parent, chosen equally.")
                    .defineInRange(key(slot.name()), 90, 0, 100));
        }
        NEW_MUTATION = builder.comment("Percent chance per birth to roll one compatible new mutation in a vacant slot.")
                .defineInRange("newMutation", 5, 0, 100);
        builder.pop().push("elements");
        for (var element : CaterpillarElement.values()) {
            builder.push(key(element.name()));
            PALETTES.put(element, builder.comment("Existing palette IDs with affinity to this element. Empty uses the common pool.")
                    .defineListAllowEmpty("nativePalettes", List.of(), () -> CaterpillarVariant.FOREST.id(),
                            value -> value instanceof String id
                                    && Arrays.stream(CaterpillarVariant.values()).anyMatch(variant -> variant.id().equals(id))));
            builder.comment("Relative weights for a new inherited body proportion. Existing anatomy may constrain expression.")
                    .push("bodyWeights");
            var weights = new EnumMap<Body, ModConfigSpec.IntValue>(Body.class);
            for (Body body : Body.values()) weights.put(body, builder.defineInRange(key(body.name()), defaultBodyWeight(body), 0, 1000));
            BODY_WEIGHTS.put(element, weights);
            builder.pop(2);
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

    public static int inheritPercent(MutationSlot slot) {
        return SPEC.isLoaded() ? INHERITANCE.get(slot).get() : 90;
    }

    public static int newMutationPercent() {
        return SPEC.isLoaded() ? NEW_MUTATION.get() : 5;
    }

    public static int bodyWeight(CaterpillarElement element, Body body) {
        return SPEC.isLoaded() ? BODY_WEIGHTS.get(element).get(body).get() : defaultBodyWeight(body);
    }

    public static Set<String> nativePalettes(CaterpillarElement element) {
        return SPEC.isLoaded() ? Set.copyOf(PALETTES.get(element).get()) : Set.of();
    }

    private static int defaultBodyWeight(Body body) {
        return switch (body) {
            case STANDARD -> 76;
            case NARROW -> 13;
            case LARGE -> 11;
        };
    }

    private static String key(String id) { return id.toLowerCase(Locale.ROOT); }
    private FoomGeneticsConfig() {}
}
