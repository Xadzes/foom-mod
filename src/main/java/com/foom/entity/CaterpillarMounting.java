package com.foom.entity;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.gameevent.GameEvent;

final class CaterpillarMounting {
    private CaterpillarMounting() {}

    static boolean canRide(Caterpillar caterpillar, Player player) {
        return caterpillar.isSaddled() && !caterpillar.isBaby() && caterpillar.isOwner(player);
    }

    static InteractionResult interact(Caterpillar caterpillar, Player player, InteractionHand hand) {
        if (!caterpillar.isOwner(player) || caterpillar.isBaby() || caterpillar.isVehicle()) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        boolean clientSide = caterpillar.level().isClientSide();
        if (!caterpillar.isSaddled() && held.is(Items.SADDLE)) {
            if (!clientSide) {
                caterpillar.setSaddle(held.copyWithCount(1));
                held.consume(1, player);
                caterpillar.playSound(SoundEvents.HORSE_SADDLE, 0.5F, 1.0F);
                caterpillar.gameEvent(GameEvent.EQUIP, player);
            }
            return InteractionResult.sidedSuccess(clientSide);
        }
        if (!caterpillar.isSaddled() || !held.isEmpty()) {
            return InteractionResult.PASS;
        }
        if (player.isSecondaryUseActive()) {
            if (!clientSide) {
                ItemStack removed = caterpillar.getSaddle();
                caterpillar.setSaddle(ItemStack.EMPTY);
                if (!CaterpillarEquipmentReturn.giveOrDrop(player, removed)) {
                    caterpillar.setSaddle(removed);
                }
            }
            return InteractionResult.sidedSuccess(clientSide);
        }
        if (clientSide) {
            return InteractionResult.SUCCESS;
        }
        if (caterpillar.isDancing()) {
            caterpillar.dance().interrupt();
        }
        if (!caterpillar.onGround() && caterpillar.dance().consumesDanceFall()) return InteractionResult.CONSUME;
        if (!player.startRiding(caterpillar)) {
            return InteractionResult.PASS;
        }
        caterpillar.getNavigation().stop();
        caterpillar.updateControlFlags();
        return InteractionResult.CONSUME;
    }

    static void dropSaddle(Caterpillar caterpillar) {
        ItemStack saddle = caterpillar.getSaddle();
        if (!saddle.isEmpty()) {
            caterpillar.spawnAtLocation(saddle);
            caterpillar.setSaddle(ItemStack.EMPTY);
        }
    }
}
