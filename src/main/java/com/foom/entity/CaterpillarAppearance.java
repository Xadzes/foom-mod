package com.foom.entity;

import java.util.EnumSet;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;

final class CaterpillarAppearance {
    private static final String TRAITS = "VisualTraits";
    private static final CaterpillarVisualTrait[] TRAIT_TYPES = CaterpillarVisualTrait.values();
    // Cumulative probabilities for zero, one, two, or three traits.
    private static final int[] TRAIT_COUNT_THRESHOLDS = {10, 50, 85, 100};
    private static final int LEGACY_TRAITS = CaterpillarVisualTrait.SIDE_SPIKES.bit()
            | CaterpillarVisualTrait.BONE_VISOR.bit() | CaterpillarVisualTrait.FLUFFY_CREST.bit();

    private CaterpillarAppearance() {}

    static int randomTraits(RandomSource random) {
        int roll = random.nextInt(100);
        int count = 0;
        while (roll >= TRAIT_COUNT_THRESHOLDS[count]) {
            count++;
        }
        if (count == 0) {
            return 0;
        }
        var candidates = TRAIT_TYPES.clone();
        int mask = 0;
        for (int i = 0; i < count; i++) {
            int selected = i + random.nextInt(candidates.length - i);
            mask |= candidates[selected].bit();
            candidates[selected] = candidates[i];
        }
        return mask;
    }

    static Set<CaterpillarVisualTrait> traits(int mask) {
        EnumSet<CaterpillarVisualTrait> traits = EnumSet.noneOf(CaterpillarVisualTrait.class);
        for (var trait : TRAIT_TYPES) {
            if (trait.isSet(mask)) {
                traits.add(trait);
            }
        }
        return Set.copyOf(traits);
    }

    static void write(Caterpillar caterpillar, CompoundTag tag) {
        tag.putString("Variant", caterpillar.getVariant().id());
        tag.putString("EyeShape", caterpillar.getEyeShape().id());
        if (!caterpillar.genome().equals(CaterpillarGenome.LEGACY)) {
            tag.put("Genome", caterpillar.genome().save());
        }
        ListTag traits = new ListTag();
        int mask = caterpillar.getVisualTraitMask();
        for (var trait : TRAIT_TYPES) {
            if (trait.isSet(mask)) {
                traits.add(StringTag.valueOf(trait.id()));
            }
        }
        tag.put(TRAITS, traits);
    }

    static void read(Caterpillar caterpillar, CompoundTag tag) {
        int mask = LEGACY_TRAITS;
        if (tag.contains(TRAITS)) {
            mask = 0;
            for (Tag value : tag.getList(TRAITS, Tag.TAG_STRING)) {
                for (var trait : TRAIT_TYPES) {
                    if (trait.id().equals(value.getAsString())) {
                        mask |= trait.bit();
                        break;
                    }
                }
            }
        }
        caterpillar.setAppearance(CaterpillarVariant.byId(tag.getString("Variant")), mask);
        var genome = CaterpillarGenome.load(tag.getCompound("Genome"));
        caterpillar.setEyeShape(CaterpillarEyeShape.byId(tag.getString("EyeShape")));
        if (tag.getBoolean("BombardierOrgan")) genome = genome.withBombardier(true);
        int fixed = genome.form().fixedSegments;
        if (fixed != 0 && (hasEquipmentPast(tag, "CargoModules", fixed)
                || hasEquipmentPast(tag, "MountedEquipment", fixed))) {
            genome = new CaterpillarGenome(genome.body(), CaterpillarGenome.Form.LAND, genome.organs(), genome.scale());
        }
        caterpillar.setGenome(genome);
    }

    private static boolean hasEquipmentPast(CompoundTag tag, String key, int segmentCount) {
        for (var value : tag.getList(key, Tag.TAG_COMPOUND)) {
            int segment = ((CompoundTag) value).getInt("Segment");
            if (segment >= segmentCount && segment < Caterpillar.MAX_BODY_SEGMENTS) return true;
        }
        return false;
    }
}
