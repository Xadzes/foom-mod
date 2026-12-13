package com.foom.entity;

import com.foom.FoomSounds;
import com.foom.item.MagicCrystalItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.EventHooks;

final class CaterpillarTaming {
    private static final int[] CHANCES_OUT_OF_TEN = {4, 3, 2};

    private CaterpillarTaming() {}

    static InteractionResult interact(Caterpillar caterpillar, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!(held.getItem() instanceof MagicCrystalItem crystal)) {
            return InteractionResult.PASS;
        }
        if (caterpillar.isTame()) {
            return heal(caterpillar, player, held, crystal);
        }
        int requiredTier = requiredTier(caterpillar);
        if (crystal.tier() < requiredTier) {
            return InteractionResult.PASS;
        }
        if (!caterpillar.level().isClientSide()) {
            player.setItemInHand(hand, held.copyWithCount(held.getCount() - 1));
            boolean success = successfulRoll(caterpillar, caterpillar.getRandom())
                    && !EventHooks.onAnimalTame(caterpillar, player);
            caterpillar.playCaterpillarSound(FoomSounds.EAT.get(), 0.45F);
            if (success) {
                caterpillar.tame(player);
                if (player instanceof net.minecraft.server.level.ServerPlayer owner)
                    FoomCompanions.tamed(owner, caterpillar);
                caterpillar.getNavigation().stop();
                caterpillar.cueContent();
            }
            caterpillar.level().broadcastEntityEvent(caterpillar, success ? (byte) 7 : (byte) 6);
        }
        return InteractionResult.sidedSuccess(caterpillar.level().isClientSide());
    }

    static int requiredTier(Caterpillar caterpillar) {
        return caterpillar instanceof BoneGuardianFoom || caterpillar.hasBombardierOrgan() ? 3
                : Math.max(1, caterpillar.getSegmentCount() - Caterpillar.MIN_BODY_SEGMENTS + 1);
    }

    static boolean successfulRoll(Caterpillar caterpillar, net.minecraft.util.RandomSource random) {
        return random.nextInt(10) < (caterpillar.hasBombardierOrgan() ? 1 : CHANCES_OUT_OF_TEN[requiredTier(caterpillar) - 1]);
    }

    private static InteractionResult heal(Caterpillar caterpillar, Player player, ItemStack held, MagicCrystalItem crystal) {
        if (!caterpillar.isAlive() || !caterpillar.isOwner(player)) {
            return InteractionResult.PASS;
        }
        float amount = switch (crystal.tier()) {
            case 1 -> 4.0F;
            case 2 -> 10.0F;
            case 3 -> 20.0F;
            default -> 0.0F;
        };
        if (amount == 0.0F) {
            return InteractionResult.PASS;
        }
        float before = caterpillar.getHealth();
        boolean clientSide = caterpillar.level().isClientSide();
        if (!clientSide && before < caterpillar.getMaxHealth()) {
            caterpillar.heal(amount);
            if (caterpillar.getHealth() > before) {
                held.consume(1, player);
                caterpillar.playCaterpillarSound(FoomSounds.EAT.get(), 0.45F);
                caterpillar.cueContent();
            }
        }
        // Claim the interaction even at full health so the client does not also try the other hand.
        return InteractionResult.sidedSuccess(clientSide);
    }
}
