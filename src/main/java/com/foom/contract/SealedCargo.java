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
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(manifest(contract)));
        if (contract.difficulty != null) {
            stack.set(DataComponents.ITEM_NAME, net.minecraft.network.chat.Component.translatable("foom.contract.cargo." + contract.cargoId));
        }
        return stack;
    }

    private static CompoundTag manifest(CargoContract contract) {
        CompoundTag data = new CompoundTag();
        data.putUUID("Contract", contract.id);
        data.putUUID("Owner", contract.owner);
        data.putString("Goods", contract.goods.name());
        data.putInt("Volume", contract.volume);
        data.putLong("Destination", contract.destination.asLong());
        if (contract.difficulty != null) {
            data.putString("CargoId", contract.cargoId);
            data.putString("SenderProfession", contract.senderProfession);
            data.putString("Difficulty", contract.difficulty.name());
            data.putString("State", "sealed");
        }
        return data;
    }

    static boolean matches(ItemStack stack, CargoContract contract) {
        return stack.is(Foom.SEALED_CARGO.get()) && stack.getCount() == 1
                && stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().equals(manifest(contract));
    }

    public static int volume(ItemStack stack) {
        if (!stack.is(Foom.SEALED_CARGO.get())) return 0;
        return Math.max(0, stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getInt("Volume"));
    }
}
