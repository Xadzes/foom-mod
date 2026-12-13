package com.foom.entity;

import com.foom.FoomGeneticsConfig;
import com.foom.entity.CaterpillarMarkings.Color;
import com.foom.entity.CaterpillarMarkings.Pattern;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

public record CaterpillarGenome(CaterpillarElement element, Lineage lineage, Body bodyGene, Form form,
                                Map<MutationSlot, Organ> mutations, float scale,
                                Pattern pattern, Color glowColor, Color eyeColor) {

    public enum Lineage { COMMON, ASCENDED_ETHER }

    public enum MutationSlot { ELEMENTAL, NON_ELEMENTAL }

    public enum Body {
        STANDARD(1, 1), NARROW(0.83F, 1.08F), LARGE(1.11F, 1.04F);

        public final float width;
        public final float length;

        Body(float width, float length) {
            this.width = width;
            this.length = length;
        }
    }

    public static final class Form {
        private static final Map<String, Form> REGISTRY = CaterpillarDefinitions.forms();
        public static final Form LAND = registered("LAND");
        public static final Form SPRINTER = registered("SPRINTER");
        public static final Form AQUATIC = registered("AQUATIC");
        public static final Form FLYING = registered("FLYING");
        public static final Form ARMORED = registered("ARMORED");
        public static final Form BOMBARDIER = registered("BOMBARDIER");

        private final String id;
        public final int fixedSegments;
        public final int weight;
        private final Body body;
        private final boolean sprinter;
        private final Set<Organ> organs;
        private final Set<CaterpillarAbility> abilities;
        private final Set<CaterpillarAbility> excluded;

        Form(String id, int fixedSegments, int weight, Body body, boolean sprinter,
             Set<Organ> organs, Set<CaterpillarAbility> excluded) {
            this.id = id;
            this.fixedSegments = fixedSegments;
            this.weight = weight;
            this.body = body;
            this.sprinter = sprinter;
            this.organs = organs;
            this.abilities = organs.stream().map(organ -> organ.ability).collect(Collectors.toUnmodifiableSet());
            this.excluded = excluded;
            for (Organ organ : organs) {
                if (excluded.contains(organ.ability)
                        || organs.stream().anyMatch(other -> other != organ && organ.conflictsWith(other))) {
                    throw new IllegalArgumentException("Conflicting intrinsic organ " + organ.name());
                }
            }
        }

        public static Form byId(String id) { return REGISTRY.get(id); }
        public static Form[] values() { return REGISTRY.values().toArray(Form[]::new); }
        public String name() { return id; }
        public String key() { return "foom.anatomy.form." + id.toLowerCase(Locale.ROOT); }
        public boolean sprinter() { return sprinter; }
        public boolean winged() { return abilities.contains(CaterpillarAbility.WINGS); }
        Set<Organ> intrinsicOrgans() { return organs; }

        private static Form registered(String id) {
            Form form = byId(id);
            if (form == null) throw new IllegalStateException("Missing built-in phenotype " + id);
            return form;
        }

        @Override public String toString() { return id; }
    }

    public static final class Organ {
        private static final Map<String, Organ> REGISTRY = CaterpillarDefinitions.organs();
        public static final Organ ARMOR = registered("ARMOR");
        public static final Organ GILLS = registered("GILLS");
        public static final Organ FINS = registered("FINS");
        public static final Organ FRONT_CLAWS = registered("FRONT_CLAWS");
        public static final Organ SCANNER = registered("SCANNER");
        public static final Organ GLOW_TIPS = registered("GLOW_TIPS");
        public static final Organ BOMBARDIER = registered("BOMBARDIER");
        public static final Organ RUNNER_LEGS = registered("RUNNER_LEGS");
        public static final Organ ELECTRIC_SPINES = registered("ELECTRIC_SPINES");
        public static final Organ DIGGING_JAWS = registered("DIGGING_JAWS");
        public static final Organ CAMOUFLAGE = registered("CAMOUFLAGE");
        public static final Organ SPRING_LEGS = registered("SPRING_LEGS");
        public static final Organ SYMBIONT = registered("SYMBIONT");
        public static final Organ FUR_BED = registered("FUR_BED");
        public static final Organ WINGS = registered("WINGS");

        private final String id;
        private final CaterpillarAbility ability;
        private final Set<CaterpillarAbility> excluded;
        private final boolean slotEnabled;
        public final int spawnChance;

        Organ(String id, CaterpillarAbility ability, int spawnChance, Set<CaterpillarAbility> excluded, boolean slotEnabled) {
            this.id = id;
            this.ability = ability;
            this.spawnChance = spawnChance;
            this.excluded = excluded;
            this.slotEnabled = slotEnabled;
        }

        public static Organ byId(String id) { return REGISTRY.get(id); }
        public static Organ[] values() { return REGISTRY.values().toArray(Organ[]::new); }
        public String name() { return id; }
        public CaterpillarElement element() { return ability.element(); }
        public MutationSlot slot() {
            return element() == CaterpillarElement.NEUTRAL ? MutationSlot.NON_ELEMENTAL : MutationSlot.ELEMENTAL;
        }
        public int interval() { return ability.interval(); }
        public String key() { return "foom.anatomy." + id.toLowerCase(Locale.ROOT); }

        boolean conflictsWith(Organ other) {
            return ability == other.ability || excluded.contains(other.ability) || other.excluded.contains(ability);
        }

        private static Organ registered(String id) {
            Organ organ = byId(id);
            if (organ == null) throw new IllegalStateException("Missing built-in organ " + id);
            return organ;
        }

        @Override public String toString() { return id; }
    }

    private static final Form[] SPECIAL_FORMS = Arrays.stream(Form.values())
            .filter(form -> form != Form.LAND && form.weight > 0 && !form.winged())
            .toArray(Form[]::new);
    private static final Organ[] MUTATIONS = Arrays.stream(Organ.values()).filter(organ -> organ.spawnChance > 0)
            .toArray(Organ[]::new);
    public static final CaterpillarGenome DEFAULT = new CaterpillarGenome(Body.STANDARD, Form.LAND, null, 1);

    public CaterpillarGenome {
        if (element != CaterpillarElement.ETHER) lineage = Lineage.COMMON;
        if (lineage != Lineage.ASCENDED_ETHER && form.winged()) form = Form.LAND;
        scale = Float.isFinite(scale) ? Mth.clamp(scale, 0.85F, 1.15F) : 1;
        var accepted = new EnumMap<MutationSlot, Organ>(MutationSlot.class);
        for (MutationSlot slot : MutationSlot.values()) {
            Organ organ = mutations.get(slot);
            if (organ != null && organ.slot() == slot && compatible(form, organ, accepted)) accepted.put(slot, organ);
        }
        mutations = Collections.unmodifiableMap(accepted);
    }

    CaterpillarGenome(Body body, Form form, Organ mutation, float scale) {
        this(body, form, mutation, scale, Pattern.NONE, Color.NATURAL, Color.NATURAL);
    }

    CaterpillarGenome(Body body, Form form, Organ mutation, float scale, Pattern pattern, Color glowColor, Color eyeColor) {
        this(CaterpillarElement.NEUTRAL, Lineage.COMMON, body, form, slots(mutation), scale, pattern, glowColor, eyeColor);
    }

    static Map<MutationSlot, Organ> slots(Organ organ) {
        return organ == null ? Map.of() : Map.of(organ.slot(), organ);
    }

    public Body body() { return form.body == null ? bodyGene : form.body; }

    public Color visibleGlowColor() {
        return pattern != Pattern.NONE && glowColor == Color.NATURAL ? Color.BLUE : glowColor;
    }

    public static boolean compatible(Form form, Organ organ) {
        return organ.ability != CaterpillarAbility.WINGS && organ.slotEnabled
                && !form.excluded.contains(organ.ability)
                && form.intrinsicOrgans().stream().noneMatch(organ::conflictsWith);
    }

    static boolean compatible(Form form, Organ organ, Map<MutationSlot, Organ> occupied) {
        return !occupied.containsKey(organ.slot()) && compatible(form, organ)
                && occupied.values().stream().noneMatch(organ::conflictsWith);
    }

    // Only new rolls and transfers use this gate. Stored genotypes remain lossless.
    static boolean eligible(CaterpillarElement element, Form form, Organ organ, Map<MutationSlot, Organ> occupied) {
        return MutationMatrix.allows(element, organ.ability) && compatible(form, organ, occupied);
    }

    public boolean has(Organ organ) {
        return organ != null && (mutations.get(organ.slot()) == organ || form.intrinsicOrgans().contains(organ));
    }

    public boolean supports(CaterpillarAbility ability) {
        if (MutationMatrix.innate(element, ability) || form.abilities.contains(ability)) return true;
        Organ organ = mutations.get(ability.element() == CaterpillarElement.NEUTRAL ? MutationSlot.NON_ELEMENTAL : MutationSlot.ELEMENTAL);
        return organ != null && organ.ability == ability;
    }

    public boolean sprinter() { return form.sprinter() || supports(CaterpillarAbility.RUNNER_LEGS); }

    public float rarity() {
        int chance = form == Form.LAND ? 100 : form.weight / 4;
        for (Organ organ : mutations.values()) {
            if (organ.spawnChance > 0) chance = Math.min(chance, organ.spawnChance);
        }
        return chance;
    }

    static CaterpillarGenome random(RandomSource random) {
        return randomNatural(random, false);
    }

    static CaterpillarGenome randomNatural(RandomSource random, boolean outerEnd) {
        int category = random.nextInt(100);
        var element = outerEnd ? CaterpillarElement.ETHER : CaterpillarElement.ordinary(random);
        var lineage = outerEnd ? Lineage.ASCENDED_ETHER : Lineage.COMMON;
        Form form = outerEnd ? Form.FLYING : category < 75 ? Form.LAND : randomSpecialForm(random);
        var selected = new EnumMap<MutationSlot, Organ>(MutationSlot.class);
        boolean elemental = random.nextInt(100) < FoomGeneticsConfig.spawnPercent(MutationSlot.ELEMENTAL);
        boolean functional = random.nextInt(100) < FoomGeneticsConfig.spawnPercent(MutationSlot.NON_ELEMENTAL);
        for (MutationSlot slot : MutationSlot.values()) {
            if (slot == MutationSlot.ELEMENTAL ? elemental : functional) {
                Organ organ = randomMutation(form, element, slot, selected, random);
                if (organ != null) selected.put(slot, organ);
            }
        }
        return new CaterpillarGenome(element, lineage, randomBody(element, random), form, selected,
                (85 + random.nextInt(31)) / 100F,
                Pattern.random(random), Color.random(random), random.nextInt(3) == 0 ? Color.random(random) : Color.NATURAL);
    }

    static Body randomBody(CaterpillarElement element, RandomSource random) {
        int narrow = FoomGeneticsConfig.bodyWeight(element, Body.NARROW);
        int large = FoomGeneticsConfig.bodyWeight(element, Body.LARGE);
        int total = narrow + large + FoomGeneticsConfig.bodyWeight(element, Body.STANDARD);
        if (total == 0) return Body.STANDARD;
        int build = random.nextInt(total);
        return build < narrow ? Body.NARROW : build < narrow + large ? Body.LARGE : Body.STANDARD;
    }

    static Form randomSpecialForm(RandomSource random) {
        int total = 0;
        for (Form form : SPECIAL_FORMS) total += FoomGeneticsConfig.weight(form);
        int roll = random.nextInt(total);
        for (Form form : SPECIAL_FORMS) {
            roll -= FoomGeneticsConfig.weight(form);
            if (roll < 0) return form;
        }
        throw new IllegalStateException("Invalid phenotype weights");
    }

    static Organ randomMutation(Form form, RandomSource random) {
        return randomMutation(form, CaterpillarElement.NEUTRAL, null, Map.of(), random);
    }

    static Organ randomMutation(Form form, CaterpillarElement element, MutationSlot slot,
                                Map<MutationSlot, Organ> occupied, RandomSource random) {
        var pool = new ArrayList<Organ>();
        for (Organ organ : MUTATIONS) {
            if ((slot == null || organ.slot() == slot) && eligible(element, form, organ, occupied)) pool.add(organ);
        }
        Organ rolled = weightedMutation(pool, random);
        if (rolled == null || rolled.slot() != MutationSlot.ELEMENTAL
                || element == CaterpillarElement.NEUTRAL || element == CaterpillarElement.LIGHT) return rolled;
        var nativePool = new ArrayList<Organ>();
        var otherPool = new ArrayList<Organ>();
        for (Organ organ : pool) {
            if (organ.slot() == MutationSlot.ELEMENTAL) (organ.element() == element ? nativePool : otherPool).add(organ);
        }
        if (nativePool.isEmpty() || otherPool.isEmpty()) return rolled;
        return weightedMutation(CaterpillarElement.preferNative(random) ? nativePool : otherPool, random);
    }

    private static Organ weightedMutation(List<Organ> pool, RandomSource random) {
        if (pool.isEmpty()) return null;
        int total = 0;
        for (Organ organ : pool) total += FoomGeneticsConfig.weight(organ);
        int roll = random.nextInt(total);
        for (Organ organ : pool) {
            roll -= FoomGeneticsConfig.weight(organ);
            if (roll < 0) return organ;
        }
        throw new IllegalStateException("Invalid mutation weights");
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putString("Element", element.name());
        tag.putString("Lineage", lineage.name());
        tag.putString("Body", bodyGene.name());
        tag.putString("Form", form.name());
        if (!mutations.isEmpty()) {
            var slots = new CompoundTag();
            mutations.forEach((slot, organ) -> slots.putString(slot.name(), organ.name()));
            tag.put("Mutations", slots);
        }
        tag.putFloat("Scale", scale);
        tag.putString("Pattern", pattern.name());
        tag.putString("GlowColor", glowColor.name());
        tag.putString("EyeColor", eyeColor.name());
        return tag;
    }

    static CaterpillarGenome load(CompoundTag tag) {
        Body body = find(Body.class, tag.getString("Body"), Body.STANDARD);
        Form form = Form.byId(tag.getString("Form"));
        if (form == null) form = Form.LAND;
        float scale = tag.contains("Scale", Tag.TAG_ANY_NUMERIC) ? tag.getFloat("Scale") : 1;
        var mutations = new EnumMap<MutationSlot, Organ>(MutationSlot.class);
        var slots = tag.getCompound("Mutations");
        for (MutationSlot slot : MutationSlot.values()) {
            var organ = Organ.byId(slots.getString(slot.name()));
            if (organ != null) mutations.put(slot, organ);
        }
        return new CaterpillarGenome(find(CaterpillarElement.class, tag.getString("Element"), CaterpillarElement.NEUTRAL),
                find(Lineage.class, tag.getString("Lineage"), Lineage.COMMON), body, form, mutations, scale,
                find(Pattern.class, tag.getString("Pattern"), Pattern.NONE),
                find(Color.class, tag.getString("GlowColor"), Color.NATURAL),
                find(Color.class, tag.getString("EyeColor"), Color.NATURAL));
    }

    CaterpillarGenome withForm(Form value) {
        return new CaterpillarGenome(element, lineage, bodyGene, value, mutations, scale, pattern, glowColor, eyeColor);
    }

    private static <T extends Enum<T>> T find(Class<T> type, String id, T fallback) {
        try {
            return Enum.valueOf(type, id);
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }
}
