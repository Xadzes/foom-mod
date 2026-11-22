package com.foom.entity;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

final class CaterpillarEquipmentReturn {
    private CaterpillarEquipmentReturn() {}

    static boolean giveOrDrop(Player player, ItemStack stack) {
        Inventory inventory = player.getInventory();
        // The general inventory insertion can silently discard a remainder in creative mode.
        int freeSlot = inventory.getFreeSlot();
        if (freeSlot >= 0 && inventory.add(freeSlot, stack)) {
            return true;
        }
        ItemEntity drop = new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), stack);
        drop.setDefaultPickUpDelay();
        return player.level().addFreshEntity(drop);
    }
}
