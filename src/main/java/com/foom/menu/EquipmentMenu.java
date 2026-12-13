package com.foom.menu;

import com.foom.Foom;
import com.foom.equipment.WeaponRack;
import com.foom.entity.Caterpillar;
import com.foom.equipment.EquipmentLayout;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Mount;
import com.foom.equipment.EquipmentLayout.Point;
import com.foom.equipment.EquipmentLayout.Segment;
import com.foom.item.CargoModuleItem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForgeMod;

public final class EquipmentMenu extends AbstractContainerMenu {
    public static final int OPEN_CARGO_BUTTON = 0;
    public static final int FIRST_SEGMENT_BUTTON = 1;
    public static final int SCANNER_BUTTON = 100;
    public static final int DIGGING_BUTTON = 101;
    public static final int OPEN_TURRET_BUTTON = 102;
    public static final int MIRROR_BUTTON = 105;
    public static final List<Point> SOCKETS = List.of(Point.PORT, Point.STARBOARD, Point.CENTER);
    public static final int WIDTH = 314;
    private static final int PLAYER_X = (WIDTH - 9 * 18) / 2 + 1;

    private final Caterpillar mount;
    private final int mountId;
    private final EquipmentLayout layout;
    private final Inventory inventory;
    private final List<EquipmentSlot> equipmentSlots = new ArrayList<>();
    private final DataSlot selection = DataSlot.standalone();
    private final DataSlot health = DataSlot.standalone();
    private final DataSlot maxHealth = DataSlot.standalone();
    private final DataSlot landSpeed = DataSlot.standalone();
    private final DataSlot swimSpeed = DataSlot.standalone();
    private final DataSlot attackDamage = DataSlot.standalone();
    private final DataSlot scannerSeconds = DataSlot.standalone();
    private final int inventoryY = 148;
    private final List<DataSlot> effects = new ArrayList<>();
    private final DataSlot flight = DataSlot.standalone();
    private boolean inspecting;

    public void inspect(boolean value) { inspecting = value; }
    public double flightSpeed() { return flight.get() / 1000.0; }
    public boolean hasEffect(int id) { return (effects.get(id / 15).get() & (1 << (id % 15))) != 0; }

    public EquipmentMenu(int menuId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(menuId, inventory, null, buffer.readVarInt(), EquipmentLayout.read(buffer));
    }

    public EquipmentMenu(int menuId, Inventory inventory, Caterpillar mount, EquipmentLayout layout) {
        this(menuId, inventory, mount, mount.getId(), layout);
    }

    private EquipmentMenu(int menuId, Inventory inventory, Caterpillar mount, int mountId, EquipmentLayout layout) {
        super(Foom.EQUIPMENT_MENU.get(), menuId);
        this.mount = mount;
        this.mountId = mountId;
        this.layout = layout;
        this.inventory = inventory;
        addDataSlot(selection);
        int slotsCount = layout.segments().stream().mapToInt(segment -> segment.mounts().size()).sum();
        SimpleContainer clientSlots = new SimpleContainer(slotsCount);
        for (int i = 0; i < layout.segments().size(); i++) {
            Segment segment = layout.segments().get(i);
            if (i > 0 && layout.segments().get(selection.get()).id() == EquipmentLayout.HEAD
                    && segment.id() != EquipmentLayout.HEAD) {
                selection.set(i);
            }
            for (int j = 0; j < segment.mounts().size(); j++) {
                Mount definition = segment.mounts().get(j);
                EquipmentSlot slot = new EquipmentSlot(clientSlots, equipmentSlots.size(),
                        switch (definition.point()) {
                            case LEFT -> 213;
                            case RIGHT -> 279;
                            case PORT -> 222;
                            case STARBOARD -> 270;
                            default -> 246;
                        }, definition.point().socket() ? 101 : 65,
                        i, new Address(segment.id(), definition.point()), definition);
                if (definition.point().socket()) addDataSlot(slot.energy);
                equipmentSlots.add(slot);
                addSlot(slot);
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, row * 9 + col + 9, PLAYER_X + col * 18, inventoryY + row * 18) {
                @Override public boolean isActive() { return !inspecting; }
            });
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, PLAYER_X + col * 18, inventoryY + 58) {
                @Override public boolean isActive() { return !inspecting; }
            });
        }
        addDataSlot(flight);
        for (int id = 0; id < net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.size(); id += 15)
            effects.add(addDataSlot(DataSlot.standalone()));
        refreshStats();
        addDataSlot(health);
        addDataSlot(maxHealth);
        addDataSlot(landSpeed);
        addDataSlot(swimSpeed);
        addDataSlot(attackDamage);
        addDataSlot(scannerSeconds);
    }



    public int mountId() {
        return mountId;
    }

    public EquipmentLayout layout() {
        return layout;
    }

    public void selectSegment(int segment) {
        for (int i=0; i<layout.segments().size(); i++) {
            if (layout.segments().get(i).id()==segment) {
                selection.set(i);
                return;
            }
        }
    }

    public int selectedIndex() {
        return selection.get();
    }



    public int inventoryY() {
        return inventoryY;
    }

    public float health() {
        return health.get() / 10F;
    }

    public float maxHealth() {
        return maxHealth.get() / 10F;
    }

    public double landSpeed() { return landSpeed.get() / 1000.0; }
    public double swimSpeed() { return swimSpeed.get() / 1000.0; }
    public double attackDamage() { return attackDamage.get() / 100.0; }
    public int scannerSeconds() { return scannerSeconds.get(); }

    public List<EquipmentSlot> equipmentSlots() {
        return List.copyOf(equipmentSlots);
    }

    public ItemStack selectedCargo() {
        ItemStack stack = selectedTopItem();
        return stack.getItem() instanceof CargoModuleItem ? stack : ItemStack.EMPTY;
    }

    public boolean selectedTurret(Point point) {
        for (EquipmentSlot slot : equipmentSlots) {
            if (slot.address.point() == point && slot.isActive()
                    && slot.getItem().getItem() instanceof com.foom.item.CrystalTurretItem) return true;
        }
        return false;
    }

    public boolean canMirror() {
        var rack = WeaponRack.of(selectedTopItem());
        return rack != null && rack.asymmetric();
    }

    public WeaponRack.Size socket(Point point) {
        var parent = selectedTopItem();
        var rack = WeaponRack.of(parent);
        return rack == null ? null : rack.socket(point, WeaponRack.mirrored(parent));
    }

    private ItemStack selectedTopItem() {
        for (EquipmentSlot slot : equipmentSlots) {
            if (slot.address.point() == Point.TOP && slot.isActive()) {
                return slot.getItem();
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return mount == null || mount.equipment().accessibleWhileRiding(player) && mount.equipment().layout() == layout;
    }

    @Override
    public void broadcastChanges() {
        refreshStats();
        super.broadcastChanges();
    }

    private void refreshStats() {
        if (mount != null) {
            health.set(Math.round(mount.getHealth() * 10));
            maxHealth.set(Math.round(mount.getMaxHealth() * 10));
            landSpeed.set((int) Math.round(mount.getAttributeValue(Attributes.MOVEMENT_SPEED) * 1000));
            swimSpeed.set((int) Math.round(mount.getAttributeValue(NeoForgeMod.SWIM_SPEED) * 1000));
            attackDamage.set((int) Math.round(mount.getAttributeValue(Attributes.ATTACK_DAMAGE) * 100));
            scannerSeconds.set(mount.scannerSeconds());
            for (var slot : equipmentSlots) if (slot.address.point().socket())
                slot.energy.set(mount.equipment().turretEnergy(slot.address));
            flight.set((int) Math.round(1000 * (mount.genome().supports(com.foom.entity.CaterpillarAbility.WINGS)
                    ? com.foom.entity.CaterpillarStats.naturalFlightSpeed()
                    : mount.equipment().hasUpgrade(com.foom.item.FoomUpgradeItem.Upgrade.ICARUS_WINGS)
                    ? com.foom.entity.CaterpillarStats.equippedFlightSpeed() : 0)));
            for (var bits : effects) bits.set(0);
            for (var effect : mount.getActiveEffects()) {
                int id = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getId(effect.getEffect().value());
                if (id < 0 || id / 15 >= effects.size()) continue;
                var bits = effects.get(id / 15);
                bits.set(bits.get() | (1 << (id % 15)));
            }
        }
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (mount == null || !stillValid(player)) {
            return false;
        }
        if (id == OPEN_CARGO_BUTTON) {
            return !selectedCargo().isEmpty() && mount.equipment().openCargo(player, layout.segments().get(selectedIndex()).id());
        }
        int segment = layout.segments().get(selectedIndex()).id();
        if (id == MIRROR_BUTTON) return mount.equipment().mirror(player, segment);
        if (id >= OPEN_TURRET_BUTTON && id < OPEN_TURRET_BUTTON + SOCKETS.size()) {
            Point point = SOCKETS.get(id - OPEN_TURRET_BUTTON);
            return player instanceof net.minecraft.server.level.ServerPlayer serverPlayer && selectedTurret(point)
                    && mount.equipment().openTurret(serverPlayer, new Address(segment, point));
        }
        if (id == SCANNER_BUTTON) return mount.activateScanner(player);
        if (id == DIGGING_BUTTON) return mount.toggleDigging(player);
        int index = id - FIRST_SEGMENT_BUTTON;
        if (index < 0 || index >= layout.segments().size()) {
            return false;
        }
        selection.set(index);
        return true;
    }

    @Override
    public void clicked(int index, int button, ClickType clickType, Player player) {
        if (!stillValid(player)) {
            return;
        }
        if (index < 0 || index >= equipmentSlots.size()) {
            super.clicked(index, button, clickType, player);
            return;
        }
        EquipmentSlot slot = equipmentSlots.get(index);
        if (mount == null || !slot.isActive() || !slot.definition.editable()) {
            return;
        }
        if (clickType == ClickType.QUICK_MOVE) {
            quickMoveStack(player, index);
        } else if (clickType == ClickType.PICKUP && (button == 0 || button == 1)) {
            ItemStack carried = getCarried();
            if (carried.isEmpty()) {
                setCarried(mount.equipment().remove(player, slot.address));
            } else if (mount.equipment().install(player, slot.address, carried)) {
                setCarried(carried.copyWithCount(carried.getCount() - 1));
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (mount == null || !stillValid(player) || index < 0 || index >= slots.size()) {
            return ItemStack.EMPTY;
        }
        if (index < equipmentSlots.size()) {
            EquipmentSlot slot = equipmentSlots.get(index);
            int free = inventory.getFreeSlot();
            if (!slot.isActive() || !slot.definition.editable() || free < 0) {
                return ItemStack.EMPTY;
            }
            ItemStack removed = mount.equipment().remove(player, slot.address);
            if (!removed.isEmpty()) {
                inventory.setItem(free, removed);
            }
            return removed;
        }
        Slot from = getSlot(index);
        ItemStack stack = from.getItem();
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack original = stack.copy();
        for (EquipmentSlot slot : equipmentSlots) {
            if (slot.isActive() && mount.equipment().install(player, slot.address, stack)) {
                from.remove(1);
                from.setChanged();
                return original;
            }
        }
        int firstPlayer = equipmentSlots.size();
        int firstHotbar = firstPlayer + 27;
        boolean hotbar = index >= firstHotbar;
        if (!moveItemStackTo(stack, hotbar ? firstPlayer : firstHotbar, hotbar ? firstHotbar : slots.size(), false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            from.setByPlayer(ItemStack.EMPTY);
        } else {
            from.setChanged();
        }
        return original;
    }

    @Override
    public boolean canDragTo(Slot slot) {
        return !(slot instanceof EquipmentSlot);
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return !(slot instanceof EquipmentSlot) && super.canTakeItemForPickAll(stack, slot);
    }

    public final class EquipmentSlot extends Slot {
        private final int segmentIndex;
        private final Address address;
        private final Mount definition;
        private final DataSlot energy = DataSlot.standalone();
        public int energy() { return energy.get(); }
        public Address address() { return address; }

        private EquipmentSlot(SimpleContainer container, int index, int x, int y, int segmentIndex,
                              Address address, Mount definition) {
            super(container, index, x, y);
            this.segmentIndex = segmentIndex;
            this.address = address;
            this.definition = definition;
        }

        public Mount definition() {
            return definition;
        }

        @Override
        public boolean isActive() {
            return !inspecting && segmentIndex == selectedIndex() && (!address.point().socket() || socket(address.point()) != null);
        }

        @Override
        public ItemStack getItem() {
            return mount == null ? super.getItem() : mount.equipment().display(address);
        }

        // The equipment transfer path above validates both the slot definition and the installed module.
        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }
    }
}
