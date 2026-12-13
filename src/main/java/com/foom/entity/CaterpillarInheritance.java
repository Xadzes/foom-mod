package com.foom.entity;

import com.foom.Foom;
import com.foom.FoomGeneticsConfig;
import com.foom.economy.FoomEconomy;
import com.foom.entity.CaterpillarGenome.Form;
import com.foom.entity.CaterpillarGenome.Lineage;
import com.foom.entity.CaterpillarGenome.MutationSlot;
import com.foom.entity.CaterpillarGenome.Organ;
import com.foom.entity.CaterpillarMarkings.Color;
import com.foom.entity.CaterpillarMarkings.Pattern;
import java.util.EnumMap;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;

final class CaterpillarInheritance {
    private CaterpillarInheritance() {}

    static boolean eligible(Caterpillar foom) {
        return foom.getType() == Foom.CATERPILLAR.get() && foom.isAlive() && foom.isTame()
                && foom.getOwnerUUID() != null && !foom.isBaby() && (foom.level().isClientSide() || foom.getAge() == 0)
                && !foom.isVehicle() && !foom.hasContractCargo();
    }

    static InteractionResult feed(Caterpillar foom, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        boolean client = foom.level().isClientSide();
        if (!stack.is(FoomEconomy.LIFE_BUD.get()) || player.isSpectator() || !foom.isOwner(player)
                || !player.isSecondaryUseActive() || !eligible(foom) || !client && !foom.canFallInLove()) {
            return InteractionResult.PASS;
        }
        if (!client) {
            stack.consume(1, player);
            foom.setInLove(player);
            foom.cueContent();
            foom.playCaterpillarSound(com.foom.FoomSounds.EAT.get(), 0.45F);
        }
        return InteractionResult.sidedSuccess(client);
    }

    static boolean compatibleParents(Caterpillar first, Animal other) {
        return other instanceof Caterpillar second && first != second && eligible(first) && eligible(second)
                && first.getOwnerUUID().equals(second.getOwnerUUID());
    }

    static Caterpillar offspring(ServerLevel level, Caterpillar first, Caterpillar second) {
        if (!compatibleParents(first, second)) return null;
        var baby = Foom.CATERPILLAR.get().create(level);
        if (baby == null) return null;
        RandomSource random = first.getRandom();
        var genome = inherit(first.genome(), second.genome(), random);
        baby.setGenome(genome);
        int maximum = pick(random, first.getMaxSegments(), second.getMaxSegments(),
                () -> (random.nextBoolean() ? first.getMaxSegments() : second.getMaxSegments())
                        + (random.nextBoolean() ? 1 : -1));
        baby.setSegmentCounts(Caterpillar.MIN_BODY_SEGMENTS, maximum);
        baby.setAppearance(pick(random, first.getVariant(), second.getVariant(), () -> CaterpillarVariant.random(random, genome.element())),
                pick(random, first.getVisualTraitMask(), second.getVisualTraitMask(), () -> CaterpillarAppearance.randomTraits(random)));
        baby.setEyeShape(pick(random, first.getEyeShape(), second.getEyeShape(), () -> CaterpillarEyeShape.random(random)));
        var temperaments = CaterpillarHabits.Temperament.values();
        baby.setTemperament(pick(random, first.temperament(), second.temperament(),
                () -> temperaments[random.nextInt(temperaments.length)]));
        baby.setOwnerUUID(first.getOwnerUUID());
        baby.setTame(true, false);
        baby.setBaby(true);
        baby.setHealth(baby.getMaxHealth());
        return baby;
    }

    static CaterpillarGenome inherit(CaterpillarGenome first, CaterpillarGenome second, RandomSource random) {
        var inherited = CaterpillarElement.inherit(first.element(), second.element(), random);
        Form form = pick(random, first.form(), second.form(),
                () -> random.nextInt(4) == 0 ? CaterpillarGenome.randomSpecialForm(random) : Form.LAND);
        var lineage = Lineage.COMMON;
        if (form.winged()) {
            if (inherited == CaterpillarElement.ETHER
                    && (first.lineage() == Lineage.ASCENDED_ETHER || second.lineage() == Lineage.ASCENDED_ETHER)) {
                lineage = Lineage.ASCENDED_ETHER;
            } else {
                form = Form.LAND;
            }
        }
        // A neutral legacy allele cannot grant ascended flight, even when resolved as ordinary ether.
        var element = inherited == CaterpillarElement.NEUTRAL ? CaterpillarElement.ordinary(random) : inherited;
        var mutations = new EnumMap<MutationSlot, Organ>(MutationSlot.class);
        for (MutationSlot slot : MutationSlot.values()) {
            if (random.nextInt(100) >= FoomGeneticsConfig.inheritPercent(slot)) continue;
            Organ a = first.mutations().get(slot);
            Organ b = second.mutations().get(slot);
            boolean chooseFirst = random.nextBoolean();
            Organ chosen = chooseFirst ? a : b;
            if (chosen == null) continue;
            if (!CaterpillarGenome.eligible(element, form, chosen, mutations)) chosen = chooseFirst ? b : a;
            if (chosen != null && CaterpillarGenome.eligible(element, form, chosen, mutations)) mutations.put(slot, chosen);
        }
        if (random.nextInt(100) < FoomGeneticsConfig.newMutationPercent()) {
            Organ mutation = CaterpillarGenome.randomMutation(form, element, null, mutations, random);
            if (mutation != null) mutations.put(mutation.slot(), mutation);
        }
        float scale = (first.scale() + second.scale()) / 2 + (random.nextFloat() - 0.5F) * 0.08F;
        return new CaterpillarGenome(element, lineage,
                pick(random, first.bodyGene(), second.bodyGene(), () -> CaterpillarGenome.randomBody(element, random)),
                form, mutations, scale, pick(random, first.pattern(), second.pattern(), () -> Pattern.random(random)),
                pick(random, first.glowColor(), second.glowColor(), () -> Color.random(random)),
                pick(random, first.eyeColor(), second.eyeColor(), () -> Color.random(random)));
    }

    private static <T> T pick(RandomSource random, T first, T second, Supplier<T> variation) {
        int roll = random.nextInt(100);
        if (roll < 45) return first;
        if (roll < 90) return second;
        return variation.get();
    }
}
