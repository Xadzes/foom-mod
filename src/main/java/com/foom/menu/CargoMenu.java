package com.foom.menu;

import com.foom.Foom;
import com.foom.contract.ContractManager;
import com.foom.item.CargoModuleItem;
import com.foom.item.CargoModuleItem.Type;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class CargoMenu extends ChestMenu {
    public static final int LOAD_CONTRACT_BUTTON = 0;
    public static final int RETURN_TO_EQUIPMENT_BUTTON = 1;

    public interface ContractSlot {
        int state(ServerPlayer player);

        boolean load(ServerPlayer player);

        boolean mountedAccess(Player player);

        boolean openEquipment(ServerPlayer player);
    }

    private final Type type;
    private final Player viewer;
    private final ContractSlot contractSlot;
    private final boolean mounted;
    private final DataSlot contractState = DataSlot.standalone();

    public CargoMenu(int id, Inventory inventory, RegistryFriendlyByteBuf data) {
        this(id, inventory, data.readEnum(Type.class), data.readBoolean());
    }

    private CargoMenu(int id, Inventory inventory, Type type, boolean mounted) {
        this(id, inventory, new SimpleContainer(type.rows() * 9), type, mounted);
    }

    public CargoMenu(int id, Inventory inventory, Container cargo, Type type, boolean mounted) {
        super(Foom.CARGO_MENU.get(), id, inventory, cargo, type.rows());
        this.type = type;
        this.mounted = mounted;
        viewer = inventory.player;
        contractSlot = cargo instanceof ContractSlot slot ? slot : null;
        addDataSlot(contractState);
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
                    return active && !(stack.getItem() instanceof CargoModuleItem) && !stack.is(Foom.SEALED_CARGO.get());
                }
            };
            slot.index = original.index;
            slots.set(index, slot);
        }
    }

    public int capacity() {
        return type.capacity();
    }

    public boolean mounted() {
        return mounted;
    }

    @Override
    public boolean stillValid(Player player) {
        return super.stillValid(player) && (!mounted || contractSlot == null || contractSlot.mountedAccess(player));
    }

    public int contractState() {
        return contractState.get();
    }

    @Override
    public void broadcastChanges() {
        if (contractSlot != null && viewer instanceof ServerPlayer player) {
            contractState.set(contractSlot.state(player));
        }
        super.broadcastChanges();
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (contractSlot == null || !(player instanceof ServerPlayer serverPlayer) || !stillValid(player)) {
            return false;
        }
        return switch (id) {
            case LOAD_CONTRACT_BUTTON -> contractSlot.load(serverPlayer);
            case RETURN_TO_EQUIPMENT_BUTTON -> mounted && contractSlot.openEquipment(serverPlayer);
            default -> false;
        };
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.isActive() && super.canTakeItemForPickAll(stack, slot);
    }
}
