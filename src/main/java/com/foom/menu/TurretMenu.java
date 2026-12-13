package com.foom.menu;

import com.foom.Foom;
import com.foom.equipment.TurretWeapon;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Point;
import com.foom.entity.Caterpillar;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class TurretMenu extends AbstractContainerMenu {
    public static final int REFUEL_BUTTON = 0;
    public static final int TOGGLE_BUTTON = 1;
    public static final int BACK_BUTTON = 2;
    public static final int WIDTH = 316;
    public static final int HEIGHT = 236;
    public static final int PLAYER_X = 12;
    public static final int PLAYER_Y = 154;

    private final Caterpillar mount;
    private final Address address;
    private final SimpleContainer fuel = new SimpleContainer(1);
    private final DataSlot energy = DataSlot.standalone();
    private final DataSlot enabled = DataSlot.standalone();
    private final DataSlot state = DataSlot.standalone();
    private final DataSlot cooldown = DataSlot.standalone();
    private final DataSlot charge = DataSlot.standalone();
    private boolean fuelReturned;

    public TurretMenu(int menuId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(menuId, inventory, resolveMount(inventory, buffer.readVarInt()),
                new Address(buffer.readVarInt(), buffer.readEnum(Point.class)));
    }

    public TurretMenu(int menuId, Inventory inventory, Caterpillar mount, Address address) {
        super(Foom.TURRET_MENU.get(), menuId);
        this.mount = mount;
        this.address = address;
        addSlot(new Slot(fuel, 0, 13, 128) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(weapon().ammo());
            }
        });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, row * 9 + col + 9,
                        PLAYER_X + col * 18, PLAYER_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, PLAYER_X + col * 18, PLAYER_Y + 58));
        }
        addDataSlot(energy);
        addDataSlot(enabled);
        addDataSlot(state);
        addDataSlot(cooldown);
        addDataSlot(charge);
        refreshData();
    }

    private static Caterpillar resolveMount(Inventory inventory, int id) {
        return inventory.player.level().getEntity(id) instanceof Caterpillar mount ? mount : null;
    }

    public Address address() {
        return address;
    }

    public ItemStack turretStack() {
        return mount == null ? ItemStack.EMPTY : new ItemStack(mount.equipment().turretItem(address));
    }

    public TurretWeapon weapon() {
        var installed = mount == null ? null : TurretWeapon.of(mount.equipment().turretItem(address));
        return installed == null ? TurretWeapon.CRYSTAL : installed;
    }

    public int energy() {
        return energy.get();
    }

    public boolean enabled() {
        return enabled.get() != 0;
    }

    public int state() {
        return state.get();
    }

    public int cooldown() {
        return cooldown.get();
    }

    public int charge() {
        return charge.get();
    }

    public int mountId() {
        return mount == null ? -1 : mount.getId();
    }

    @Override
    public boolean stillValid(Player player) {
        return mount != null && mount.equipment().canOperateTurret(player, address);
    }

    @Override
    public void broadcastChanges() {
        refreshData();
        super.broadcastChanges();
    }

    private void refreshData() {
        if (mount == null) {
            return;
        }
        energy.set(mount.equipment().turretEnergy(address));
        enabled.set(mount.equipment().turretEnabled(address) ? 1 : 0);
        cooldown.set(mount.equipment().turretCooldown(address));
        charge.set(mount.equipment().turretChargeTicks(address));
        state.set(mount.equipment().turretStatusId(address));
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!stillValid(player)) {
            return false;
        }
        if (id == BACK_BUTTON && player instanceof net.minecraft.server.level.ServerPlayer server)
            return mount.equipment().open(server, address.segment());
        if (id == REFUEL_BUTTON) {
            ItemStack crystal = fuel.getItem(0);
            if (mount.equipment().refuelTurret(player, address, crystal)) {
                crystal.shrink(1);
                if (crystal.isEmpty()) {
                    fuel.setItem(0, ItemStack.EMPTY);
                }
                fuel.setChanged();
                return true;
            }
            return false;
        }
        return id == TOGGLE_BUTTON && mount.equipment().toggleTurret(player, address);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (!stillValid(player) || index < 0 || index >= slots.size()) {
            return ItemStack.EMPTY;
        }
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index == 0) {
            if (!moveItemStackTo(stack, 1, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
            slot.onQuickCraft(stack, original);
        } else if (stack.is(weapon().ammo())) {
            if (!moveItemStackTo(stack, 0, 1, false)) {
                return ItemStack.EMPTY;
            }
        } else {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(player, stack);
        return original;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!fuelReturned && !player.level().isClientSide()) {
            fuelReturned = true;
            ItemStack remaining = fuel.removeItemNoUpdate(0);
            if (!remaining.isEmpty() && !player.getInventory().add(remaining)) {
                player.drop(remaining, false);
            }
        }
    }
}
