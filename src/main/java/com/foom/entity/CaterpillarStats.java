package com.foom.entity;

import com.foom.Foom;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.NeoForgeMod;

public record CaterpillarStats(double health, double land, double swim, double damage) {
    private static final ResourceLocation GENOME = ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "anatomy");

    public static CaterpillarStats of(CaterpillarGenome genome) {
        boolean large = genome.body() == CaterpillarGenome.Body.LARGE;
        boolean sprint = genome.form().sprinter();
        boolean armor = genome.supports(CaterpillarAbility.ARMOR);
        double swim = 1 - (armor ? 0.15 : 0) + (genome.supports(CaterpillarAbility.FINS) ? 0.35 : 0);
        return new CaterpillarStats(1 + (large ? 0.10 : 0) + (armor ? 0.40 : 0) - (sprint ? 0.10 : 0),
                1 - (large ? 0.05 : 0) - (armor ? 0.20 : 0) + (sprint ? 0.20 : 0),
                genome.form() == CaterpillarGenome.Form.AQUATIC ? swim * 3 : swim,
                large ? 1.05 : 1);
    }

    void apply(Caterpillar foom) {
        apply(foom, Attributes.MAX_HEALTH, health);
        apply(foom, Attributes.MOVEMENT_SPEED, land);
        apply(foom, NeoForgeMod.SWIM_SPEED, swim);
        apply(foom, Attributes.ATTACK_DAMAGE, damage);
    }

    private static void apply(Caterpillar foom, Holder<Attribute> attribute, double multiplier) {
        var value = foom.getAttribute(attribute);
        if (multiplier == 1) {
            value.removeModifier(GENOME);
        } else {
            value.addOrUpdateTransientModifier(new AttributeModifier(GENOME, multiplier - 1,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
    }

    public static int defenseCooldown(Caterpillar foom) {
        return foom instanceof BoneGuardianFoom ? 50 : 40;
    }

    public static float defenseShotDamage(Caterpillar foom) {
        return foom instanceof BoneGuardianFoom ? (float) foom.getAttributeValue(Attributes.ATTACK_DAMAGE)
                : CrystallixShard.DAMAGE;
    }

    public static double equippedFlightSpeed() { return 0.34; }
    public static double naturalFlightSpeed() { return 0.43; }

    static float sprintMultiplier(CaterpillarGenome.Form form) {
        return form.sprinter() ? 1.45F : 1.25F;
    }

    static int sprintDrainPerSecond(CaterpillarGenome.Form form) {
        return form.sprinter() ? 3 : 5;
    }
}
