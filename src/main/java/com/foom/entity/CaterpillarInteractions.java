package com.foom.entity;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;

final class CaterpillarInteractions {
    private CaterpillarInteractions() {}

    static InteractionResult interact(Caterpillar mount, Player player, InteractionHand hand) {
        if (!mount.level().isClientSide() && mount.isOwner(player)) mount.habits().interrupt(true);
        InteractionResult breeding = CaterpillarInheritance.feed(mount, player, hand);
        if (breeding.consumesAction()) return breeding;
        InteractionResult taming = CaterpillarTaming.interact(mount, player, hand);
        if (taming.consumesAction()) return taming;
        InteractionResult mounting = CaterpillarMounting.interact(mount, player, hand);
        if (mounting.consumesAction() && !mount.level().isClientSide() && mount.isOwner(player)) mount.cueContent();
        return mounting;
    }

    static InteractionResult pet(Caterpillar mount, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !player.getItemInHand(hand).isEmpty()
                || !player.isSecondaryUseActive() || !mount.isOwner(player) || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (!mount.level().isClientSide() && !player.isPassenger()
                && canPet(mount) && mount.pettingAge(0) >= Caterpillar.PETTING_TICKS) {
            mount.habits().interrupt(false);
            long now = mount.level().getGameTime();
            mount.setPettingStarted(now);
            mount.cueContent();
            mount.getNavigation().stop();
            mount.audio().delayAmbient(now);
            mount.playPurr();
        }
        return InteractionResult.sidedSuccess(mount.level().isClientSide());
    }

    static boolean canPet(Caterpillar mount) {
        return mount.isAlive() && !mount.isVehicle() && mount.hurtTime == 0 && !mount.areHornsCharged()
                && !mount.defense().hasThreat() && (mount.getTarget() == null || !mount.getTarget().isAlive());
    }
}
