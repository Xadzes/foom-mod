package com.foom.entity;

import com.foom.contract.ContractManager;
import com.foom.equipment.EquipmentLayout;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Mount;
import com.foom.equipment.EquipmentLayout.Point;
import com.foom.equipment.EquipmentLayout.Segment;
import com.foom.equipment.FoomEquipmentItem;
import com.foom.item.CargoModuleItem;
import com.foom.item.FoomUpgradeItem;
import com.foom.item.FoomUpgradeItem.Upgrade;
import com.foom.menu.EquipmentMenu;
import com.foom.menu.TurretMenu;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class CaterpillarEquipment {
    private final Caterpillar mount;
    private final CaterpillarCargo[] cargo;
    private final Map<Address, ItemStack> extra = new HashMap<>();
    private EquipmentLayout layout;
    private int layoutSize;

    CaterpillarEquipment(Caterpillar mount) {
        this.mount = mount;
        cargo = new CaterpillarCargo[mount.supportsCargo() ? mount.bodyCapacity() : 0];
    }

    public EquipmentLayout layout() {
        if (mount instanceof BoneGuardianFoom) {
            return EquipmentLayout.boneGuardian();
        }
        int activeSegments = mount.getSegmentCount();
        if (layout == null || activeSegments != layoutSize) {
            layout = EquipmentLayout.standardFoom(activeSegments);
            layoutSize = activeSegments;
        }
        return layout;
    }

    public boolean accessibleWhileRiding(Player player) {
        return mount.isAlive() && !player.isSpectator() && player.level() == mount.level()
                && player.getVehicle() == mount && mount.getControllingPassenger() == player;
    }

    public boolean open(ServerPlayer player) {
        if (!accessibleWhileRiding(player)) {
            return false;
        }
        EquipmentLayout snapshot = layout();
        return player.openMenu(new SimpleMenuProvider(
                (id, inventory, viewer) -> new EquipmentMenu(id, inventory, mount, snapshot),
                Component.translatable("container.foom.equipment")), buffer -> {
            buffer.writeVarInt(mount.getId());
            snapshot.write(buffer);
        }).isPresent();
    }

    public boolean openCargo(Player player, int segment) {
        Segment entry = layout().segment(segment);
        if (!accessibleWhileRiding(player) || segment < 0 || entry == null || entry.mount(Point.TOP) == null) {
            return false;
        }
        CaterpillarCargo installed = cargo(segment);
        return installed != null && player.openMenu(installed).isPresent();
    }

    public boolean openTurret(ServerPlayer player, Address address) {
        if (!canOperateTurret(player, address)) {
            return false;
        }
        return player.openMenu(new SimpleMenuProvider(
                (id, inventory, viewer) -> new TurretMenu(id, inventory, mount, address),
                Component.translatable("container.foom.turret")), buffer -> {
            buffer.writeVarInt(mount.getId());
            buffer.writeVarInt(address.segment());
        }).isPresent();
    }

    CaterpillarCargo cargo(int segment) {
        return segment >= 0 && segment < cargo.length ? cargo[segment] : null;
    }

    void setCargo(int segment, CaterpillarCargo module) {
        cargo[segment] = module;
    }

    public boolean hasUpgrade(Upgrade upgrade) {
        if (mount instanceof BoneGuardianFoom) {
            return hasUpgrade(EquipmentLayout.HEAD, Point.LEFT, upgrade)
                    || hasUpgrade(BoneGuardianFoom.TAIL_SEGMENT, Point.LEFT, upgrade);
        }
        for (int segment = 0; segment < mount.getSegmentCount(); segment++) {
            if (hasUpgrade(segment, Point.LEFT, upgrade) || hasUpgrade(segment, Point.RIGHT, upgrade)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasUpgrade(int segment, Point point, Upgrade upgrade) {
        Address address = new Address(segment, point);
        if (mount.level().isClientSide()) {
            return upgrade.itemId().equals(visualItem(address));
        }
        return extra.getOrDefault(address, ItemStack.EMPTY).getItem() instanceof FoomUpgradeItem item
                && item.upgrade() == upgrade;
    }

    void collectOrDrop(ItemStack stack) {
        for (int segment = 0; segment < mount.getSegmentCount(); segment++) {
            CaterpillarCargo module = cargo(segment);
            if (module != null) {
                module.collectOne(stack);
                if (stack.isEmpty()) {
                    return;
                }
            }
        }
        mount.spawnAtLocation(stack);
    }

    public ItemStack display(Address address) {
        if (address.segment() == EquipmentLayout.HEAD && address.point() == Point.SADDLE) {
            return mount.getSaddle();
        }
        if (address.segment() >= 0 && address.segment() < cargo.length && address.point() == Point.TOP) {
            CaterpillarCargo installed = cargo(address.segment());
            if (installed != null) {
                return installed.installedItem();
            }
        }
        return extra.getOrDefault(address, ItemStack.EMPTY);
    }

    public boolean hasTurret(Address address) {
        return mount.level().isClientSide()
                ? com.foom.Foom.CRYSTAL_TURRET.getId().equals(visualItem(address))
                : display(address).is(com.foom.Foom.CRYSTAL_TURRET.get());
    }

    public boolean canInstall(Address address, ItemStack stack) {
        if (mount.isBaby()) return false;
        var cargo = CaterpillarCargo.validType(stack);
        if (mount.genome().has(CaterpillarGenome.Organ.WINGS) && cargo != null && cargo != com.foom.item.CargoModuleItem.Type.WOOD) {
            return false;
        }
        Segment segment = layout().segment(address.segment());
        Mount target = segment == null ? null : segment.mount(address.point());
        if (target == null || !target.editable() || stack.isEmpty()
                || !(stack.getItem() instanceof FoomEquipmentItem item)
                || !target.accepts().contains(item.equipmentCategory()) || !item.canEquip(stack)
                || occupied(segment, target.point())) {
            return false;
        }
        for (Point point : item.extraMounts(stack)) {
            Mount required = segment.mount(point);
            if (required == null || !required.editable() || occupied(segment, point)) {
                return false;
            }
        }
        return true;
    }

    public boolean refuelTurret(Player player, Address address, ItemStack crystal) {
        return canOperateTurret(player, address)
                && mount.weaponController().addCrystal(address, crystal);
    }

    public boolean toggleTurret(Player player, Address address) {
        return canOperateTurret(player, address)
                && mount.weaponController().toggleEnabled(address);
    }

    public boolean canOperateTurret(Player player, Address address) {
        return accessibleWhileRiding(player) && mount.isOwner(player) && hasTurret(address);
    }

    public int turretEnergy(Address address) {
        return mount.weaponController().energy(address);
    }

    public int turretCooldown(Address address) {
        return mount.weaponController().cooldown(address);
    }

    public boolean turretEnabled(Address address) {
        return mount.weaponController().enabled(address);
    }

    public int turretChargeTicks(Address address) {
        return mount.weaponController().chargeTicks(address);
    }

    public int turretStatusId(Address address) {
        return mount.weaponController().statusId(address);
    }

    int sprintLoadPercent() {
        double occupied = 0;
        int capacity = 0;
        for (int segment = 0; segment < mount.getSegmentCount(); segment++) {
            var module = cargo(segment);
            if (module == null) continue;
            int slots = module.type().capacity();
            capacity += slots;
            for (int slot = 0; slot < slots; slot++) {
                ItemStack stack = module.getItem(slot);
                if (!stack.isEmpty()) occupied += (double) stack.getCount() / stack.getMaxStackSize();
            }
            occupied += com.foom.contract.SealedCargo.volume(module.contractCargo());
        }
        if (capacity == 0 || occupied == 0) return 100;
        if (occupied * 3 <= capacity) return 115;
        return occupied * 3 <= capacity * 2 ? 135 : 160;
    }

    private boolean occupied(Segment segment, Point point) {
        for (Mount candidate : segment.mounts()) {
            ItemStack stack = display(new Address(segment.id(), candidate.point()));
            if (!stack.isEmpty() && (candidate.point() == point
                    || stack.getItem() instanceof FoomEquipmentItem item && item.extraMounts(stack).contains(point))) {
                return true;
            }
        }
        return false;
    }

    public boolean install(Player player, Address address, ItemStack stack) {
        if (mount.level().isClientSide() || !mount.isAlive() || !mount.isOwner(player) || player.level() != mount.level()
                || !canInstall(address, stack)) {
            return false;
        }
        if (stack.getItem() instanceof CargoModuleItem item) {
            mount.setCargo(address.segment(), new CaterpillarCargo(mount, address.segment(), stack, item.type()));
        } else {
            extra.put(address, stack.copyWithCount(1));
            syncExtraVisuals();
        }
        return true;
    }

    public ItemStack remove(Player player, Address address) {
        Segment segment = layout().segment(address.segment());
        Mount slot = segment == null ? null : segment.mount(address.point());
        if (mount.level().isClientSide() || !mount.isAlive() || !mount.isOwner(player) || player.level() != mount.level()
                || slot == null || !slot.editable()) {
            return ItemStack.EMPTY;
        }
        if (address.point() == Point.TOP && address.segment() >= 0 && cargo(address.segment()) != null) {
            if (ContractManager.validateSlot(mount, address.segment())) {
                ContractManager.tell(player, "module_loaded");
                return ItemStack.EMPTY;
            }
            ItemStack packed = cargo(address.segment()).pack();
            mount.setCargo(address.segment(), null);
            return packed;
        }
        ItemStack installed = extra.get(address);
        if (installed != null) {
            mount.weaponController().forgetStack(address, installed);
        }
        ItemStack removed = extra.remove(address);
        if (removed != null) {
            syncExtraVisuals();
            return removed;
        }
        return ItemStack.EMPTY;
    }

    void drop() {
        for (int segment = 0; segment < cargo.length; segment++) {
            CaterpillarCargo installed = cargo(segment);
            if (installed != null) {
                mount.spawnAtLocation(installed.pack());
                mount.setCargo(segment, null);
            }
        }
        extra.forEach((address, stack) -> {
            mount.weaponController().forgetStack(address, stack);
            mount.spawnAtLocation(stack);
        });
        extra.clear();
        syncExtraVisuals();
    }

    void saveExtra(CompoundTag tag) {
        ListTag entries = new ListTag();
        extra.forEach((address, stack) -> {
            mount.weaponController().saveStack(address, stack);
            CompoundTag entry = new CompoundTag();
            entry.putInt("Segment", address.segment());
            entry.putString("Mount", address.point().id());
            entry.put("Item", stack.save(mount.registryAccess()));
            entries.add(entry);
        });
        if (!entries.isEmpty()) {
            tag.put("MountedEquipment", entries);
        }
    }

    void loadExtra(CompoundTag tag) {
        mount.weaponController().clear();
        extra.clear();
        for (Tag value : tag.getList("MountedEquipment", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) value;
            Point point = Point.byId(entry.getString("Mount"));
            if (point != null && point != Point.SADDLE && entry.contains("Segment", Tag.TAG_INT)
                    && (entry.getInt("Segment") >= 0 || entry.getInt("Segment") == EquipmentLayout.HEAD
                            && mount instanceof BoneGuardianFoom && point == Point.LEFT)) {
                ItemStack stack = ItemStack.parseOptional(mount.registryAccess(), entry.getCompound("Item"));
                if (!stack.isEmpty() && !(stack.getItem() instanceof CargoModuleItem)) {
                    extra.putIfAbsent(new Address(entry.getInt("Segment"), point), stack);
                }
            }
        }
        syncExtraVisuals();
    }

    void syncExtraVisuals() {
        CompoundTag visuals = new CompoundTag();
        extra.forEach((address, stack) -> {
            String key = visualKey(address);
            visuals.putString(key, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            if (stack.is(com.foom.Foom.CRYSTAL_TURRET.get())) {
                CompoundTag data = mount.weaponController().visualData(address);
                if (data != null) {
                    visuals.put(key + "#turret", data);
                }
            }
        });
        mount.setEquipmentVisuals(visuals);
    }

    public ResourceLocation visualItem(Address address) {
        CompoundTag visuals = mount.getEquipmentVisuals();
        if (visuals.isEmpty()) {
            return null;
        }
        String key = visualKey(address);
        return visuals.contains(key, Tag.TAG_STRING) ? ResourceLocation.tryParse(visuals.getString(key)) : null;
    }

    public CompoundTag turretVisual(Address address) {
        return mount.getEquipmentVisuals().getCompound(visualKey(address) + "#turret");
    }

    private static String visualKey(Address address) {
        return address.segment() + "/" + address.point().id();
    }
}
