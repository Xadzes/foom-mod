package com.foom.economy;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class TradePurchase {
    public enum Result { SUCCESS, NOT_ENOUGH_COINS, INVENTORY_FULL, UNAVAILABLE }

    private TradePurchase() {}

    public static int balance(Inventory inventory) {
        int total = 0;
        for (ItemStack stack : inventory.items) {
            if (isCoin(stack)) total += stack.getCount();
        }
        return total;
    }

    public static Result buy(Inventory inventory, TradeCatalog.Offer offer) {
        if (offer == null) return Result.UNAVAILABLE;
        return transact(inventory, offer.price(), offer.result());
    }

    public static boolean pay(Inventory inventory, int price) {
        return price > 0 && transact(inventory, price, ItemStack.EMPTY) == Result.SUCCESS;
    }

    private static Result transact(Inventory inventory, int price, ItemStack item) {
        if (balance(inventory) < price) return Result.NOT_ENOUGH_COINS;

        // Plan against the inventory after payment, including slots emptied by the payment.
        var planned = inventory.items.stream().map(ItemStack::copy).toArray(ItemStack[]::new);
        int owed = price;
        for (int slot = 0; slot < planned.length && owed > 0; slot++) {
            var stack = planned[slot];
            if (isCoin(stack)) {
                int debit = Math.min(stack.getCount(), owed);
                stack.shrink(debit);
                owed -= debit;
            }
        }

        int limit = Math.min(item.getMaxStackSize(), inventory.getMaxStackSize());
        for (ItemStack stack : planned) {
            if (item.isEmpty()) break;
            if (ItemStack.isSameItemSameComponents(stack, item) && stack.getCount() < limit) {
                int added = Math.min(item.getCount(), limit - stack.getCount());
                stack.grow(added);
                item.shrink(added);
            }
        }
        for (int slot = 0; slot < planned.length && !item.isEmpty(); slot++) {
            if (planned[slot].isEmpty()) planned[slot] = item.split(limit);
        }
        if (!item.isEmpty()) return Result.INVENTORY_FULL;

        for (int slot = 0; slot < planned.length; slot++) {
            if (!ItemStack.matches(inventory.items.get(slot), planned[slot])) {
                inventory.setItem(slot, planned[slot]);
            }
        }
        inventory.setChanged();
        return Result.SUCCESS;
    }

    private static boolean isCoin(ItemStack stack) {
        return stack.is(FoomEconomy.FOOM_COIN.get());
    }
}
