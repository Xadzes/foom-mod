package com.foom.entity;

import com.foom.FoomGeneticsConfig;
import com.foom.entity.CaterpillarMarkings.Color;
import com.foom.entity.CaterpillarMarkings.Pattern;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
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

    public enum Form {
        LAND(0, 0), SPRINTER(2, 34), AQUATIC(1, 26), FLYING(3, 5),
        ARMORED(0, 28), BOMBARDIER(0, 7);

        public final int fixedSegments;
        public final int weight;

        Form(int fixedSegments, int weight) {
            this.fixedSegments = fixedSegments;
            this.weight = weight;
        }

        private boolean provides(Organ organ) {
            return switch (this) {
                case AQUATIC -> organ == Organ.GILLS || organ == Organ.FINS;
                case FLYING -> organ == Organ.WINGS;
                case ARMORED -> organ == Organ.ARMOR;
                case BOMBARDIER -> organ == Organ.BOMBARDIER;
                default -> false;
            };
        }
    }

    public enum Organ {
        ARMOR(0, 0), GILLS(0, 0), FINS(0, 0), FRONT_CLAWS(8, 200), SCANNER(8, 3600), GLOW_TIPS(10, 0),
        BOMBARDIER(0, 120), ELECTRIC_SPINES(6, 300), DIGGING_JAWS(7, 10), CAMOUFLAGE(9, 0),
        SPRING_LEGS(8, 160), SYMBIONT(5, 200), WINGS(0, 0);

        public final int spawnChance;
        public final int interval;

        Organ(int spawnChance, int interval) {
            this.spawnChance = spawnChance;
            this.interval = interval;
        }

        int bit() { return 1 << ordinal(); }
        public String key() { return "foom.anatomy." + name().toLowerCase(Locale.ROOT); }
    }

    private static final Map<Form, EnumSet<Organ>> INCOMPATIBLE = Map.of(
            Form.AQUATIC, EnumSet.of(Organ.SPRING_LEGS),
            Form.FLYING, EnumSet.of(Organ.SPRING_LEGS, Organ.DIGGING_JAWS),
            Form.BOMBARDIER, EnumSet.of(Organ.DIGGING_JAWS));
    private static final Form[] SPECIAL_FORMS = {Form.SPRINTER, Form.AQUATIC, Form.FLYING, Form.ARMORED, Form.BOMBARDIER};
    private static final Organ[] MUTATIONS = java.util.Arrays.stream(Organ.values()).filter(organ -> organ.spawnChance > 0)
            .toArray(Organ[]::new);
    public static final CaterpillarGenome LEGACY = new CaterpillarGenome(Body.STANDARD, Form.LAND, 0, 1);

    public CaterpillarGenome {
        body = switch (form) {
            case LAND -> Body.STANDARD;
            case SPRINTER -> Body.NARROW;
            case ARMORED -> Body.LARGE;
            default -> body;
        };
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
        for (var organ : MUTATIONS) {
            if ((organs & organ.bit()) != 0 && compatible(form, organ)) return organ;
        }
        return null;
    }

    public static boolean compatible(Form form, Organ mutation) {
        var excluded = INCOMPATIBLE.get(form);
        return mutation.spawnChance > 0 && (excluded == null || !excluded.contains(mutation));
    }

    public boolean has(Organ organ) { return organ == mutation || form.provides(organ); }

    public float rarity() {
        int chance = form == Form.LAND ? 100 : form.weight / 4;
        return mutation == null ? chance : Math.min(chance, mutation.spawnChance);
    }

    static CaterpillarGenome random(RandomSource random) {
        int category = random.nextInt(100);
        Form form = category < 75 ? Form.LAND : randomSpecialForm(random);
        Organ mutation = category >= 50 && category < 75 || category >= 95 ? randomMutation(form, random) : null;
        return new CaterpillarGenome(randomBody(random), form, mutation, (85 + random.nextInt(31)) / 100F,
                Pattern.random(random), Color.random(random), random.nextInt(3) == 0 ? Color.random(random) : Color.NATURAL);
    }

    static Body randomBody(RandomSource random) {
        int build = random.nextInt(100);
        return build < 13 ? Body.NARROW : build < 24 ? Body.LARGE : Body.STANDARD;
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
        int total = 0;
        for (Organ organ : MUTATIONS) {
            if (compatible(form, organ)) total += FoomGeneticsConfig.weight(organ);
        }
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
        Form form = find(Form.class, tag.getString("Form"), Form.LAND);
        float scale = tag.contains("Scale", Tag.TAG_ANY_NUMERIC) ? tag.getFloat("Scale") : 1;
        if (tag.contains("Organs", Tag.TAG_LIST)) {
            int mask = 0;
            for (var id : tag.getList("Organs", Tag.TAG_STRING)) {
                var organ = find(Organ.class, id.getAsString(), null);
                if (organ != null) mask |= organ.bit();
            }
            return new CaterpillarGenome(body, form, mask, scale);
        }
        return new CaterpillarGenome(body, form, find(Organ.class, tag.getString("Mutation"), null), scale,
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
