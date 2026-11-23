package com.foom.entity;

import java.util.Locale;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

public record CaterpillarGenome(Body body, Form form, int organs, float scale) {
    public static final CaterpillarGenome LEGACY = new CaterpillarGenome(Body.STANDARD, Form.LAND, 0, 1);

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
        LAND(0, 84), SPRINTER(2, 8), AQUATIC(1, 6), FLYING(3, 2);

        public final int fixedSegments;
        final int weight;

        Form(int fixedSegments, int weight) {
            this.fixedSegments = fixedSegments;
            this.weight = weight;
        }
    }

    public enum Organ {
        ARMOR(Category.PROTECTION, 15, false),
        GILLS(Category.TRAVEL, 0, true),
        FINS(Category.TRAVEL, 0, false),
        FRONT_CLAWS(Category.COMBAT, 8, true),
        SCANNER(Category.SENSE, 8, true),
        GLOW_TIPS(Category.SENSE, 10, true),
        BOMBARDIER(Category.COMBAT, 4, true),
        ELECTRIC_SPINES(Category.COMBAT, 6, true),
        DIGGING_JAWS(Category.TRAVEL, 7, true),
        CAMOUFLAGE(Category.PROTECTION, 9, true),
        SPRING_LEGS(Category.TRAVEL, 8, true),
        SYMBIONT(Category.SPECIAL, 5, true),
        WINGS(Category.TRAVEL, 0, true);

        public enum Category { PROTECTION, TRAVEL, COMBAT, SENSE, SPECIAL }

        public final Category category;
        public final int spawnChance;
        public final boolean abilityPlanned;

        Organ(Category category, int spawnChance, boolean abilityPlanned) {
            this.category = category;
            this.spawnChance = spawnChance;
            this.abilityPlanned = abilityPlanned;
        }

        int bit() { return 1 << ordinal(); }
        public String key() { return "foom.anatomy." + name().toLowerCase(Locale.ROOT); }
    }

    private static final Organ[] ORGANS = Organ.values();
    private static final Form[] FORMS = Form.values();
    private static final int ORGAN_BITS = (1 << ORGANS.length) - 1;

    public CaterpillarGenome {
        scale = Float.isFinite(scale) ? Mth.clamp(scale, 0.85F, 1.15F) : 1;
        organs &= ORGAN_BITS;
        organs &= ~(Organ.GILLS.bit() | Organ.FINS.bit() | Organ.WINGS.bit());
        if (form == Form.AQUATIC) {
            organs = (organs | Organ.GILLS.bit() | Organ.FINS.bit()) & ~Organ.SPRING_LEGS.bit();
        } else if (form == Form.FLYING) {
            organs |= Organ.WINGS.bit();
        } else if (form == Form.SPRINTER) {
            body = Body.NARROW;
            organs &= ~Organ.ARMOR.bit();
        }
        if ((organs & Organ.BOMBARDIER.bit()) != 0) {
            organs &= ~Organ.DIGGING_JAWS.bit();
        }
    }

    public boolean has(Organ organ) { return (organs & organ.bit()) != 0; }

    public float rarity() {
        int chance = form == Form.LAND ? 100 : form.weight;
        for (var organ : ORGANS) {
            if (has(organ) && organ.spawnChance > 0) chance = Math.min(chance, organ.spawnChance);
        }
        return chance;
    }

    static CaterpillarGenome random(RandomSource random) {
        int choice = random.nextInt(100);
        Form form = Form.LAND;
        for (var candidate : FORMS) {
            choice -= candidate.weight;
            if (choice < 0) {
                form = candidate;
                break;
            }
        }
        int build = random.nextInt(100);
        Body body = build < 13 ? Body.NARROW : build < 24 ? Body.LARGE : Body.STANDARD;
        int organs = 0;
        for (var organ : ORGANS) {
            if (organ.spawnChance > 0 && random.nextInt(100) < organ.spawnChance) organs |= organ.bit();
        }
        return new CaterpillarGenome(body, form, organs, (85 + random.nextInt(31)) / 100F);
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putString("Body", body.name());
        tag.putString("Form", form.name());
        var ids = new net.minecraft.nbt.ListTag();
        for (var organ : ORGANS) {
            if (has(organ)) ids.add(net.minecraft.nbt.StringTag.valueOf(organ.name()));
        }
        tag.put("Organs", ids);
        tag.putFloat("Scale", scale);
        return tag;
    }

    static CaterpillarGenome load(CompoundTag tag) {
        int mask = 0;
        for (var id : tag.getList("Organs", Tag.TAG_STRING)) {
            var organ = find(Organ.class, id.getAsString(), null);
            if (organ != null) mask |= organ.bit();
        }
        return new CaterpillarGenome(find(Body.class, tag.getString("Body"), Body.STANDARD),
                find(Form.class, tag.getString("Form"), Form.LAND), mask,
                tag.contains("Scale", Tag.TAG_ANY_NUMERIC) ? tag.getFloat("Scale") : 1);
    }

    CaterpillarGenome withBombardier(boolean present) {
        int next = present ? organs | Organ.BOMBARDIER.bit() : organs & ~Organ.BOMBARDIER.bit();
        return next == organs ? this : new CaterpillarGenome(body, form, next, scale);
    }

    private static <T extends Enum<T>> T find(Class<T> type, String id, T fallback) {
        try {
            return Enum.valueOf(type, id);
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }
}
