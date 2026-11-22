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
        if (caterpillar.isTame() || !(held.getItem() instanceof MagicCrystalItem crystal)) {
            return InteractionResult.PASS;
        }
        int requiredTier = caterpillar.getSegmentCount() - Caterpillar.MIN_BODY_SEGMENTS + 1;
        if (crystal.tier() < requiredTier) {
            return InteractionResult.PASS;
        }
        if (!caterpillar.level().isClientSide()) {
            player.setItemInHand(hand, held.copyWithCount(held.getCount() - 1));
            boolean success = caterpillar.getRandom().nextInt(10) < CHANCES_OUT_OF_TEN[requiredTier - 1]
                    && !EventHooks.onAnimalTame(caterpillar, player);
            caterpillar.playCaterpillarSound(FoomSounds.EAT.get(), 0.45F);
            if (success) {
                caterpillar.tame(player);
                caterpillar.getNavigation().stop();
            }
            caterpillar.level().broadcastEntityEvent(caterpillar, success ? (byte) 7 : (byte) 6);
        }
        return InteractionResult.sidedSuccess(caterpillar.level().isClientSide());
    }
}
