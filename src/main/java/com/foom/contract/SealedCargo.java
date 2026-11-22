package com.foom.contract;

import com.foom.Foom;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

public final class SealedCargo extends Item {
    public SealedCargo() {
        super(new Properties().stacksTo(1));
    }

    @Override
    public boolean canFitInsideContainerItems() {
        return false;
    }

    // Only a module's dedicated slot receives a manifest. The player never handles a valid stack.
    static ItemStack seal(CargoContract contract) {
        ItemStack stack = new ItemStack(Foom.SEALED_CARGO.get());
        CompoundTag data = new CompoundTag();
        data.putUUID("Contract", contract.id);
        data.putUUID("Owner", contract.owner);
        data.putString("Goods", contract.goods.name());
        data.putInt("Volume", contract.volume);
        data.putLong("Destination", contract.destination.asLong());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        return stack;
    }

    static boolean matches(ItemStack stack, CargoContract contract) {
        return stack.is(Foom.SEALED_CARGO.get()) && ItemStack.matches(stack, seal(contract));
    }
}
