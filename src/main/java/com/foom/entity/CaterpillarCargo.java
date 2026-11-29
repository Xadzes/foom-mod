package com.foom.entity;

import com.foom.contract.ContractManager;
import com.foom.contract.SealedCargo;
import com.foom.item.CargoModuleItem;
import com.foom.item.CargoModuleItem.Type;
import com.foom.menu.CargoMenu;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

final class CaterpillarCargo extends SimpleContainer implements MenuProvider, CargoMenu.ContractSlot {
    private final Caterpillar caterpillar;
    private final int segment;
    private final Type type;
    private final ItemStack module;
    private ItemStack contractCargo = ItemStack.EMPTY;

    CaterpillarCargo(Caterpillar caterpillar, int segment, ItemStack stack, Type type) {
        super(type.rows() * 9);
        this.caterpillar = caterpillar;
        this.segment = segment;
        this.type = type;
        module = stack.copyWithCount(1);
        module.remove(DataComponents.CONTAINER);
        contents(stack).copyInto(getItems());
    }

    static Type validType(ItemStack stack) {
        if (!stack.isEmpty() && stack.getItem() instanceof CargoModuleItem item
                && item.canEquip(stack)) {
            return item.type();
        }
        return null;
    }

    Type type() {
        return type;
    }

    void collectOne(ItemStack stack) {
        for (int slot = 0; slot < type.capacity(); slot++) {
            ItemStack stored = getItem(slot);
            if (ItemStack.isSameItemSameComponents(stored, stack) && stored.getCount() < stored.getMaxStackSize()) {
                stored.grow(1);
                stack.shrink(1);
                setChanged();
                return;
            }
        }
        for (int slot = 0; slot < type.capacity(); slot++) {
            if (getItem(slot).isEmpty()) {
                setItem(slot, stack.split(1));
                return;
            }
        }
    }

    ItemStack installedItem() {
        return module;
    }

    ItemStack contractCargo() {
        return contractCargo;
    }

    void setContractCargo(ItemStack stack) {
        contractCargo = stack;
    }

    int sealedCargoVolume() {
        return SealedCargo.volume(contractCargo);
    }

    boolean canDetach(Player player) {
        if (!ContractManager.validateSlot(caterpillar, segment)) {
            return true;
        }
        ContractManager.tell(player, "module_loaded");
        return false;
    }

    @Override
    public int state(ServerPlayer player) {
        return ContractManager.slotState(player, caterpillar, segment);
    }

    @Override
    public boolean load(ServerPlayer player) {
        return ContractManager.load(player, caterpillar, segment);
    }

    @Override
    public boolean mountedAccess(Player player) {
        return caterpillar.equipment().accessibleWhileRiding(player);
    }

    @Override
    public boolean openEquipment(ServerPlayer player) {
        return caterpillar.equipment().open(player);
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
        return caterpillar.equipment().canAccessCargo(segment, this, player);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.foom.caterpillar_cargo");
    }

    @Override
    public CargoMenu createMenu(int id, Inventory playerInventory, Player player) {
        return new CargoMenu(id, playerInventory, this, type, mountedAccess(player));
    }

    @Override
    public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
        buffer.writeEnum(type);
        buffer.writeBoolean(((CargoMenu) menu).mounted());
    }
}
