package com.foom.entity;

import com.foom.Foom;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

final class CaterpillarCargo extends SimpleContainer {
    private static final int SIZE = 9;
    private final Caterpillar caterpillar;
    private final ItemStack module;

    CaterpillarCargo(Caterpillar caterpillar, ItemStack stack) {
        super(SIZE);
        this.caterpillar = caterpillar;
        module = stack.copyWithCount(1);
        module.remove(DataComponents.CONTAINER);
        contents(stack).copyInto(getItems());
    }

    static boolean canInstall(ItemStack stack) {
        return stack.is(Foom.CARGO_MODULE.get()) && contents(stack).stream().skip(SIZE).allMatch(ItemStack::isEmpty);
    }

    private static ItemContainerContents contents(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
    }

    ItemStack pack() {
        ItemStack stack = module.copy();
        if (!isEmpty()) {
            stack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(getItems()));
        }
        return stack;
    }

    @Override
    public boolean stillValid(Player player) {
        return caterpillar.canAccessCargo(this, player);
    }

    ChestMenu createMenu(int id, Inventory playerInventory) {
        return new ChestMenu(MenuType.GENERIC_9x1, id, playerInventory, this, 1) {
            @Override
            protected Slot addSlot(Slot slot) {
                if (slot.container instanceof CaterpillarCargo) {
                    slot = new Slot(slot.container, slot.getContainerSlot(), slot.x, slot.y) {
                        @Override
                        public boolean mayPlace(ItemStack stack) {
                            return !stack.is(Foom.CARGO_MODULE.get());
                        }
                    };
                }
                return super.addSlot(slot);
            }
        };
    }
}
