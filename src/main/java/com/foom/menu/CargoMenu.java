package com.foom.menu;

import com.foom.Foom;
import com.foom.item.CargoModuleItem;
import com.foom.item.CargoModuleItem.Type;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class CargoMenu extends ChestMenu {
    private final Type type;

    public CargoMenu(int id, Inventory inventory, RegistryFriendlyByteBuf data) {
        this(id, inventory, data.readEnum(Type.class));
    }

    private CargoMenu(int id, Inventory inventory, Type type) {
        this(id, inventory, new SimpleContainer(type.rows() * 9), type);
    }

    public CargoMenu(int id, Inventory inventory, Container cargo, Type type) {
        super(Foom.CARGO_MENU.get(), id, inventory, cargo, type.rows());
        this.type = type;
        for (int index = 0; index < type.rows() * 9; index++) {
            Slot original = getSlot(index);
            boolean active = index < type.capacity();
            Slot slot = new Slot(cargo, index, original.x, original.y) {
                @Override
                public boolean isActive() {
                    return active;
                }

                @Override
                public boolean mayPickup(Player player) {
                    return active;
                }

                @Override
                public boolean mayPlace(ItemStack stack) {
                    return active && !(stack.getItem() instanceof CargoModuleItem);
                }
            };
            slot.index = original.index;
            slots.set(index, slot);
        }
    }

    public int capacity() {
        return type.capacity();
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.isActive() && super.canTakeItemForPickAll(stack, slot);
    }
}
