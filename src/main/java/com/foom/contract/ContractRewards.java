package com.foom.contract;

import com.foom.economy.FoomEconomy;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class ContractRewards {
    private ContractRewards() {}

    static void pay(ServerPlayer player, ContractSavedData data, CargoContract contract) {
        if (contract == null || contract.status != CargoContract.Status.COMPLETED || contract.rewardPaid) {
            return;
        }
        if (!contract.emeraldPaid) {
            if (!give(player, new ItemStack(Items.EMERALD, contract.reward))) {
                return;
            }
            contract.emeraldPaid = true;
            data.setDirty();
            player.sendSystemMessage(Component.translatable("foom.contract.completed", contract.reward)
                    .withStyle(ChatFormatting.GREEN));
        }
        if (contract.featherPending) {
            if (!give(player, new ItemStack(FoomEconomy.AETHER_FEATHER.get()))) {
                return;
            }
            contract.featherPending = false;
            player.sendSystemMessage(Component.translatable("foom.contract.aether_feather_reward")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        contract.rewardPaid = true;
        data.setDirty();
    }

    private static boolean give(ServerPlayer player, ItemStack reward) {
        int slot = player.getInventory().getFreeSlot();
        if (slot >= 0 && player.getInventory().add(slot, reward)) {
            return true;
        }
        ItemEntity drop = new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), reward);
        drop.setDefaultPickUpDelay();
        drop.setTarget(player.getUUID());
        return player.level().addFreshEntity(drop);
    }
}
