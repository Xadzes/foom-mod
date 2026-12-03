package com.foom.entity;

import com.foom.FoomGeneticsConfig;
import com.foom.entity.CaterpillarMarkings.Color;
import com.foom.entity.CaterpillarMarkings.Pattern;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

public record CaterpillarGenome(Body body, Form form, Organ mutation, float scale,
                                Pattern pattern, Color glowColor, Color eyeColor) {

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
        }

        public static Form byId(String id) { return REGISTRY.get(id); }
        public static Form[] values() { return REGISTRY.values().toArray(Form[]::new); }
        public String name() { return id; }
        public String key() { return "foom.anatomy.form." + id.toLowerCase(Locale.ROOT); }
        public boolean sprinter() { return sprinter; }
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
        public static final Organ ELECTRIC_SPINES = registered("ELECTRIC_SPINES");
        public static final Organ DIGGING_JAWS = registered("DIGGING_JAWS");
        public static final Organ CAMOUFLAGE = registered("CAMOUFLAGE");
        public static final Organ SPRING_LEGS = registered("SPRING_LEGS");
        public static final Organ SYMBIONT = registered("SYMBIONT");
        public static final Organ FUR_BED = registered("FUR_BED");
        public static final Organ WINGS = registered("WINGS");

        private final String id;
        private final CaterpillarAbility ability;
        private final int legacyBit;
        public final int spawnChance;

        Organ(String id, CaterpillarAbility ability, int spawnChance, int legacyBit) {
            this.id = id;
            this.ability = ability;
            this.spawnChance = spawnChance;
            this.legacyBit = legacyBit;
        }

        public static Organ byId(String id) { return REGISTRY.get(id); }
        public static Organ[] values() { return REGISTRY.values().toArray(Organ[]::new); }
        public String name() { return id; }
        int bit() { return legacyBit; }
        public int interval() { return ability.interval(); }
        public String key() { return "foom.anatomy." + id.toLowerCase(Locale.ROOT); }

        private static Organ registered(String id) {
            Organ organ = byId(id);
            if (organ == null) throw new IllegalStateException("Missing built-in organ " + id);
            return organ;
        }

        @Override public String toString() { return id; }
    }

    private static final Form[] SPECIAL_FORMS = Arrays.stream(Form.values())
            .filter(form -> form != Form.LAND && form.weight > 0).toArray(Form[]::new);
    private static final Organ[] MUTATIONS = Arrays.stream(Organ.values()).filter(organ -> organ.spawnChance > 0)
            .toArray(Organ[]::new);
    private static final Organ[] LEGACY_MUTATIONS = Arrays.stream(MUTATIONS).filter(organ -> organ.bit() != 0)
            .sorted(Comparator.comparingInt(organ -> Integer.numberOfTrailingZeros(organ.bit()))).toArray(Organ[]::new);
    public static final CaterpillarGenome LEGACY = new CaterpillarGenome(Body.STANDARD, Form.LAND, 0, 1);

    public CaterpillarGenome {
        if (form.body != null) body = form.body;
        scale = Float.isFinite(scale) ? Mth.clamp(scale, 0.85F, 1.15F) : 1;
        if (mutation != null && !compatible(form, mutation)) mutation = null;
        if (pattern != Pattern.NONE && glowColor == Color.NATURAL) glowColor = Color.BLUE;
    }

    CaterpillarGenome(Body body, Form form, int organs, float scale) {
        this(body, primary(form, organs), firstCompatible(primary(form, organs), organs), scale,
                Pattern.NONE, Color.NATURAL, Color.NATURAL);
    }

    private static Form primary(Form form, int organs) {
        if (form != Form.LAND) return form;
        if ((organs & Organ.BOMBARDIER.bit()) != 0) return Form.BOMBARDIER;
        return (organs & Organ.ARMOR.bit()) != 0 ? Form.ARMORED : Form.LAND;
    }

    private static Organ firstCompatible(Form form, int organs) {
        for (var organ : LEGACY_MUTATIONS) {
            if ((organs & organ.bit()) != 0 && compatible(form, organ)) return organ;
        }
        return null;
    }

    public static boolean compatible(Form form, Organ mutation) {
        return mutation.spawnChance > 0
                && !form.abilities.contains(mutation.ability) && !form.excluded.contains(mutation.ability);
    }

    public boolean has(Organ organ) { return organ == mutation || organ != null && form.intrinsicOrgans().contains(organ); }

    public boolean supports(CaterpillarAbility ability) {
        return mutation != null && mutation.ability == ability || form.abilities.contains(ability);
    }

    public float rarity() {
        int chance = form == Form.LAND ? 100 : form.weight / 4;
        return mutation == null ? chance : Math.min(chance, mutation.spawnChance);
    }

    static CaterpillarGenome random(RandomSource random) {
        return random(random, false, false);
    }

    static CaterpillarGenome randomNatural(RandomSource random, boolean outerEnd) {
        return random(random, outerEnd, !outerEnd);
    }

    private static CaterpillarGenome random(RandomSource random, boolean winged, boolean excludeWings) {
        int category = random.nextInt(100);
        Form form = winged ? Form.FLYING : category < 75 ? Form.LAND : randomSpecialForm(random, excludeWings);
        Organ mutation = category >= 50 && category < 75 || category >= 95 ? randomMutation(form, random) : null;
        return new CaterpillarGenome(randomBody(random), form, mutation, (85 + random.nextInt(31)) / 100F,
                Pattern.random(random), Color.random(random), random.nextInt(3) == 0 ? Color.random(random) : Color.NATURAL);
    }

    static Body randomBody(RandomSource random) {
        int build = random.nextInt(100);
        return build < 13 ? Body.NARROW : build < 24 ? Body.LARGE : Body.STANDARD;
    }

    static Form randomSpecialForm(RandomSource random) {
        return randomSpecialForm(random, false);
    }

    private static Form randomSpecialForm(RandomSource random, boolean excludeWings) {
        int total = 0;
        for (Form form : SPECIAL_FORMS) {
            if (!excludeWings || !form.abilities.contains(CaterpillarAbility.WINGS)) total += FoomGeneticsConfig.weight(form);
        }
        int roll = random.nextInt(total);
        for (Form form : SPECIAL_FORMS) {
            if (excludeWings && form.abilities.contains(CaterpillarAbility.WINGS)) continue;
            roll -= FoomGeneticsConfig.weight(form);
            if (roll < 0) return form;
        }
        throw new IllegalStateException("Invalid phenotype weights");
    }

    static Organ randomMutation(Form form, RandomSource random) {
        int total = 0;
        for (Organ organ : MUTATIONS) {
            if (compatible(form, organ)) total += FoomGeneticsConfig.weight(organ);
        }
        if (total == 0) return null;
        int roll = random.nextInt(total);
        for (Organ organ : MUTATIONS) {
            if (compatible(form, organ)) {
                roll -= FoomGeneticsConfig.weight(organ);
                if (roll < 0) return organ;
            }
        }
        throw new IllegalStateException("Invalid mutation weights");
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putString("Body", body.name());
        tag.putString("Form", form.name());
        if (mutation != null) tag.putString("Mutation", mutation.name());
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
        if (tag.contains("Organs", Tag.TAG_LIST)) {
            int mask = 0;
            for (var id : tag.getList("Organs", Tag.TAG_STRING)) {
                var organ = Organ.byId(id.getAsString());
                if (organ != null) mask |= organ.bit();
            }
            return new CaterpillarGenome(body, form, mask, scale);
        }
        return new CaterpillarGenome(body, form, Organ.byId(tag.getString("Mutation")), scale,
                find(Pattern.class, tag.getString("Pattern"), Pattern.NONE),
                find(Color.class, tag.getString("GlowColor"), Color.NATURAL),
                find(Color.class, tag.getString("EyeColor"), Color.NATURAL));
    }

    CaterpillarGenome withForm(Form value) {
        return new CaterpillarGenome(body, value, mutation, scale, pattern, glowColor, eyeColor);
    }

    CaterpillarGenome withBombardier(boolean present) {
        return withForm(present ? Form.BOMBARDIER : form == Form.BOMBARDIER ? Form.LAND : form);
    }

    private static <T extends Enum<T>> T find(Class<T> type, String id, T fallback) {
        try {
            return Enum.valueOf(type, id);
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }
}
