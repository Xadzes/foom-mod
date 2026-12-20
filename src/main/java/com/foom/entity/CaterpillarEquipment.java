package com.foom.entity;

import com.foom.Foom;
import com.foom.equipment.WeaponRack;
import com.foom.equipment.EquipmentLayout;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Mount;
import com.foom.equipment.EquipmentLayout.Point;
import com.foom.equipment.EquipmentLayout.Segment;
import com.foom.equipment.FoomEquipmentDefinitions;
import com.foom.equipment.FoomEquipmentItem;
import com.foom.item.CargoModuleItem;
import com.foom.item.CrystalTurretItem;
import com.foom.item.ElementalArmorItem;
import com.foom.equipment.TurretWeapon;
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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public final class CaterpillarEquipment {
    private final Caterpillar mount;
    private final CaterpillarCargo[] cargo;
    private final Map<Address, ItemStack> extra = new HashMap<>();
    private final CaterpillarWeaponController weapons;
    private EquipmentLayout layout;
    private int layoutSize;

    CaterpillarEquipment(Caterpillar mount) {
        this.mount = mount;
        cargo = new CaterpillarCargo[mount.supportsCargo() ? mount.bodyCapacity() : 0];
        weapons = new CaterpillarWeaponController(mount, this::display);
    }

    void tick(ServerLevel level) {
        if (extra.isEmpty()) return;
        if (weapons.tick(level)) publishVisuals();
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
        return open(player, EquipmentLayout.HEAD);
    }

    public boolean open(ServerPlayer player, int segment) {
        if (!accessibleWhileRiding(player)) {
            return false;
        }
        EquipmentLayout snapshot = layout();
        return player.openMenu(new SimpleMenuProvider(
                (id, inventory, viewer) -> {
                    var menu = new EquipmentMenu(id, inventory, mount, snapshot);
                    if (segment >= 0) menu.selectSegment(segment);
                    return menu;
                },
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
            buffer.writeEnum(address.point());
        }).isPresent();
    }

    CaterpillarCargo cargo(int segment) {
        return segment >= 0 && segment < cargo.length ? cargo[segment] : null;
    }

    void setCargo(int segment, CaterpillarCargo module) {
        if (!mount.supportsCargo()) {
            return;
        }
        cargo[segment] = module;
        mount.setCargoModuleType(segment, module == null ? null : module.type());
    }

    boolean canAccessContractSlot(Player player, int segment) {
        CaterpillarCargo installed = cargo(segment);
        return installed != null && canAccessCargo(segment, installed, player);
    }

    ItemStack contractCargo(int segment) {
        CaterpillarCargo installed = cargo(segment);
        return installed == null ? ItemStack.EMPTY : installed.contractCargo();
    }

    boolean setContractCargo(int segment, ItemStack stack) {
        CaterpillarCargo installed = cargo(segment);
        if (installed == null || !stack.isEmpty()
                && (segment >= mount.getSegmentCount() || !stack.is(Foom.SEALED_CARGO.get()))) {
            return false;
        }
        installed.setContractCargo(stack);
        return true;
    }

    boolean canAccessCargo(int segment, CaterpillarCargo installed, Player player) {
        return segment >= 0 && segment < mount.getSegmentCount() && cargo(segment) == installed
                && mount.isAlive() && mount.isOwner(player) && player.level() == mount.level()
                && (mount.isVehicle() ? accessibleWhileRiding(player) : cargoDistanceSquared(segment, player) < 64.0);
    }

    InteractionResult interactWithCargo(int segment, Player player, InteractionHand hand) {
        if (!mount.supportsCargo() || segment < 0 || segment >= mount.getSegmentCount() || !mount.isAlive()
                || mount.isVehicle() || !mount.isOwner(player) || player.level() != mount.level()
                || cargoDistanceSquared(segment, player) >= 64.0) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        if (mount.getCargoModuleType(segment) == null) {
            if (CaterpillarCargo.validType(held) == null) {
                return InteractionResult.PASS;
            }
            if (!mount.level().isClientSide()) {
                if (!install(player, new Address(segment, Point.TOP), held)) {
                    return InteractionResult.PASS;
                }
                // Installing transfers the module, including its contents, even in creative mode.
                player.setItemInHand(hand, held.copyWithCount(held.getCount() - 1));
            }
            return InteractionResult.sidedSuccess(mount.level().isClientSide());
        }
        if (!held.isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!mount.level().isClientSide()) {
            CaterpillarCargo installed = cargo(segment);
            if (installed == null || !canAccessCargo(segment, installed, player)) {
                return InteractionResult.PASS;
            }
            if (player.isSecondaryUseActive()) {
                ItemStack packed = remove(player, new Address(segment, Point.TOP));
                if (!packed.isEmpty() && !CaterpillarEquipmentReturn.giveOrDrop(player, packed)) {
                    setCargo(segment, installed);
                }
            } else {
                player.openMenu(installed);
            }
        }
        return InteractionResult.sidedSuccess(mount.level().isClientSide());
    }

    private double cargoDistanceSquared(int segment, Player player) {
        return mount.segmentBounds(segment).distanceToSqr(player.getEyePosition());
    }

    public boolean hasUpgrade(Upgrade upgrade) {
        if (mount.level().isClientSide() ? mount.getEquipmentVisuals().isEmpty() : extra.isEmpty()) return false;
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
            ResourceLocation id = visualItem(address);
            return id != null && BuiltInRegistries.ITEM.getOptional(id)
                    .filter(item -> FoomEquipmentDefinitions.hasUpgrade(item, upgrade)).isPresent();
        }
        return FoomEquipmentDefinitions.hasUpgrade(extra.getOrDefault(address, ItemStack.EMPTY).getItem(), upgrade);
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
        return turretItem(address) instanceof CrystalTurretItem;
    }

    public Item turretItem(Address address) {
        if (!mount.level().isClientSide()) return display(address).getItem();
        var id = visualItem(address);
        return id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
    }

    public boolean canInstall(Address address, ItemStack stack) {
        if (mount.isBaby()) return false;
        Segment segment = layout().segment(address.segment());
        Mount target = segment == null ? null : segment.mount(address.point());
        if (target == null || !target.editable() || stack.isEmpty()
                || !(stack.getItem() instanceof FoomEquipmentItem item)) {
            return false;
        }
        if (address.point().socket()) {
            var parent = display(new Address(address.segment(), Point.TOP));
            var rack = WeaponRack.of(parent);
            var size = rack == null ? null : rack.socket(address.point(), WeaponRack.mirrored(parent));
            var weapon = TurretWeapon.of(stack.getItem());
            if (size == null || weapon == null || !size.accepts(weapon.size())) return false;
        }
        var definition = FoomEquipmentDefinitions.forItem(stack.getItem());
        var category = definition == null ? item.equipmentCategory() : definition.category();
        if (!target.accepts().contains(category) || !item.canEquip(stack)
                || definition != null && !definition.slots().contains(address.point())
                || mount.genome().supports(CaterpillarAbility.WINGS) && !flightCompatible(stack, definition)
                || occupied(segment, target.point())) {
            return false;
        }
        for (Point point : FoomEquipmentDefinitions.reservedMounts(stack, item, definition)) {
            Mount required = segment.mount(point);
            if (required == null || !required.editable() || occupied(segment, point)) {
                return false;
            }
        }
        return true;
    }

    private static boolean flightCompatible(ItemStack stack, FoomEquipmentDefinitions.Definition definition) {
        if (definition != null) return definition.flightCompatible();
        // Cargo items registered by other mods still follow the original weight rule.
        var cargo = CaterpillarCargo.validType(stack);
        return cargo == null || cargo == CargoModuleItem.Type.WOOD;
    }

    public boolean refuelTurret(Player player, Address address, ItemStack pack) {
        return canOperateTurret(player, address)
                && weapons.loadPack(address, pack);
    }

    public boolean toggleTurret(Player player, Address address) {
        return canOperateTurret(player, address)
                && weapons.toggleEnabled(address);
    }

    public boolean canOperateTurret(Player player, Address address) {
        return accessibleWhileRiding(player) && mount.isOwner(player) && hasTurret(address);
    }

    public int turretEnergy(Address address) {
        return weapons.energy(address);
    }

    public int turretCooldown(Address address) {
        return weapons.cooldown(address);
    }

    public boolean turretEnabled(Address address) {
        return weapons.enabled(address);
    }

    public int turretChargeTicks(Address address) {
        return weapons.chargeTicks(address);
    }

    public int turretStatusId(Address address) {
        return weapons.statusId(address);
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
            occupied += module.sealedCargoVolume();
        }
        if (capacity == 0 || occupied == 0) return 100;
        if (occupied * 3 <= capacity) return 115;
        return occupied * 3 <= capacity * 2 ? 135 : 160;
    }

    private boolean occupied(Segment segment, Point point) {
        for (Mount candidate : segment.mounts()) {
            ItemStack stack = display(new Address(segment.id(), candidate.point()));
            if (!stack.isEmpty() && (candidate.point() == point
                    || stack.getItem() instanceof FoomEquipmentItem item
                    && FoomEquipmentDefinitions.reservedMounts(stack, item,
                            FoomEquipmentDefinitions.forItem(stack.getItem())).contains(point))) {
                return true;
            }
        }
        return false;
    }

    public boolean install(Player player, Address address, ItemStack stack) {
        if (!mount.isOwner(player) || player.level() != mount.level()) return false;
        return install(address, stack);
    }

    boolean install(Address address, ItemStack stack) {
        if (mount.level().isClientSide() || !mount.isAlive() || !canInstall(address, stack)) {
            return false;
        }
        if (stack.getItem() instanceof CargoModuleItem item) {
            setCargo(address.segment(), new CaterpillarCargo(mount, address.segment(), stack, item.type()));
        } else {
            extra.put(address, stack.copyWithCount(1));
            syncExtraVisuals();
        }
        return true;
    }

    // NPC loadouts own both items. A failed installation must leave the segment empty.
    boolean equipTurret(Address address, ItemStack stack, int energy) {
        if (address.point() != Point.TOP || TurretWeapon.of(stack.getItem()) == null) return false;
        ItemStack rack = Foom.RACKS.get(WeaponRack.MEDIUM).get().getDefaultInstance();
        if (!install(address, rack)) return false;
        CaterpillarWeaponController.setInitialEnergy(stack, energy);
        if (install(new Address(address.segment(), Point.PORT), stack)) return true;
        extra.remove(address);
        syncExtraVisuals();
        return false;
    }

    public boolean mirror(Player player, int segment) {
        if (mount.level().isClientSide() || !accessibleWhileRiding(player) || !mount.isOwner(player)
                || segment < 0 || segment >= mount.getSegmentCount()) return false;
        var parent = display(new Address(segment, Point.TOP));
        var rack = WeaponRack.of(parent);
        if (rack == null || !rack.asymmetric()) return false;
        var left = new Address(segment, Point.PORT);
        var right = new Address(segment, Point.STARBOARD);
        var port = extra.remove(left);
        var starboard = extra.remove(right);
        if (port != null) {
            weapons.forgetStack(left, port);
            extra.put(right, port);
        }
        if (starboard != null) {
            weapons.forgetStack(right, starboard);
            extra.put(left, starboard);
        }
        WeaponRack.flip(parent);
        syncExtraVisuals();
        return true;
    }

    public boolean mirrored(int segment) {
        return mount.getEquipmentVisuals().getBoolean(segment + "/mirror");
    }

    void banditTrophy(LivingEntity source, int chance) {
        var random = mount.getRandom();
        if (!extra.isEmpty() && random.nextInt(100) < chance) {
            var entry = new java.util.ArrayList<>(extra.entrySet()).get(random.nextInt(extra.size()));
            weapons.forgetStack(entry.getKey(), entry.getValue());
            source.spawnAtLocation(entry.getValue());
        }
        weapons.clear();
        extra.clear();
        syncExtraVisuals();
    }

    public ItemStack remove(Player player, Address address) {
        Segment segment = layout().segment(address.segment());
        Mount slot = segment == null ? null : segment.mount(address.point());
        if (mount.level().isClientSide() || !mount.isAlive() || !mount.isOwner(player) || player.level() != mount.level()
                || slot == null || !slot.editable()) {
            return ItemStack.EMPTY;
        }
        CaterpillarCargo installedCargo = address.point() == Point.TOP ? cargo(address.segment()) : null;
        if (installedCargo != null) {
            if (!installedCargo.canDetach(player)) {
                return ItemStack.EMPTY;
            }
            ItemStack packed = installedCargo.pack();
            setCargo(address.segment(), null);
            return packed;
        }
        if (address.point() == Point.TOP && segment.mounts().stream().anyMatch(child ->
                child.point().socket() && extra.containsKey(new Address(segment.id(), child.point())))) {
            return ItemStack.EMPTY;
        }
        ItemStack installed = extra.get(address);
        if (installed != null) {
            weapons.forgetStack(address, installed);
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
                setCargo(segment, null);
            }
        }
        extra.forEach((address, stack) -> {
            weapons.forgetStack(address, stack);
            mount.spawnAtLocation(stack);
        });
        extra.clear();
        syncExtraVisuals();
    }

    void saveExtra(CompoundTag tag) {
        ListTag entries = new ListTag();
        extra.forEach((address, stack) -> {
            weapons.saveStack(address, stack);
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
        weapons.clear();
        extra.clear();
        var entries = tag.getList("MountedEquipment", Tag.TAG_COMPOUND);
        // A socket is valid only after the parent rack has been restored.
        for (boolean sockets : new boolean[]{false, true}) {
            loadLayer(entries, sockets);
        }
        syncExtraVisuals();
    }

    private void loadLayer(ListTag entries, boolean sockets) {
        for (Tag value : entries) {
            CompoundTag entry = (CompoundTag) value;
            Point point = Point.byId(entry.getString("Mount"));
            if (point != null && point.socket() == sockets && point != Point.SADDLE && entry.contains("Segment", Tag.TAG_INT)
                    && (entry.getInt("Segment") >= 0 || entry.getInt("Segment") == EquipmentLayout.HEAD
                            && mount instanceof BoneGuardianFoom && point == Point.LEFT)) {
                ItemStack stack = ItemStack.parseOptional(mount.registryAccess(), entry.getCompound("Item"));
                if (!stack.isEmpty() && !(stack.getItem() instanceof CargoModuleItem)) {
                    var address = new Address(entry.getInt("Segment"), point);
                    if (sockets ? canInstall(address, stack) : !(stack.getItem() instanceof CrystalTurretItem)) {
                        extra.putIfAbsent(address, stack);
                    }
                }
            }
        }
    }

    private void syncExtraVisuals() {
        weapons.equipmentChanged(extra.keySet());
        publishVisuals();
    }

    private void publishVisuals() {
        CompoundTag visuals = new CompoundTag();
        extra.forEach((address, stack) -> {
            if (WeaponRack.of(stack) != null && WeaponRack.mirrored(stack)) {
                visuals.putBoolean(address.segment() + "/mirror", true);
            }
            if (stack.getItem() instanceof ElementalArmorItem) return;
            String key = visualKey(address);
            visuals.putString(key, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            if (stack.getItem() instanceof CrystalTurretItem) {
                CompoundTag data = weapons.visualData(address);
                if (data != null) {
                    visuals.put(key + "#turret", data);
                }
            }
        });
        mount.setEquipmentVisuals(visuals);
    }

    private CompoundTag cachedVisuals;
    private Map<Address, ResourceLocation> visualIds;

    public boolean hasVisualItems() {
        return !mount.getEquipmentVisuals().isEmpty();
    }

    public ResourceLocation visualItem(Address address) {
        CompoundTag visuals = mount.getEquipmentVisuals();
        if (visuals.isEmpty()) return null;
        // The entity tracker replaces the whole tag. Cache empty sockets as well as installed items.
        if (visuals != cachedVisuals) {
            cachedVisuals = visuals;
            if (visualIds == null) visualIds = new HashMap<>();
            else visualIds.clear();
        }
        if (visualIds.containsKey(address)) return visualIds.get(address);
        String key = visualKey(address);
        ResourceLocation id = visuals.contains(key, Tag.TAG_STRING) ? ResourceLocation.tryParse(visuals.getString(key)) : null;
        visualIds.put(address, id);
        return id;
    }

    public CompoundTag turretVisual(Address address) {
        return mount.getEquipmentVisuals().getCompound(visualKey(address) + "#turret");
    }

    private static String visualKey(Address address) {
        return address.segment() + "/" + address.point().id();
    }
}
