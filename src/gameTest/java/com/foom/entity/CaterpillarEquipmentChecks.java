package com.foom.entity;

import com.foom.Foom;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout;
import com.foom.equipment.EquipmentLayout.Category;
import com.foom.equipment.EquipmentLayout.Mount;
import com.foom.equipment.EquipmentLayout.Point;
import com.foom.equipment.EquipmentLayout.Segment;
import com.foom.menu.CargoMenu;
import com.foom.menu.EquipmentMenu;
import com.foom.menu.TurretMenu;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CaterpillarEquipmentChecks {
    private static final String TEMPLATE = "caterpillar_check";

    @GameTest(template = TEMPLATE)
    public static void crystalTurretInstallsAndSavesOnTopMount(GameTestHelper helper) {
        Caterpillar foom = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        Player owner = mount(helper, foom);
        Address address = new Address(0, Point.TOP);
        ItemStack turret = new ItemStack(Foom.CRYSTAL_TURRET.get());

        helper.assertTrue(foom.equipment().canInstall(address, turret),
                "Crystal turret was rejected by the top weapon mount");
        helper.assertTrue(foom.equipment().install(owner, address, turret),
                "Crystal turret could not be installed");
        helper.assertTrue(foom.equipment().display(address).is(Foom.CRYSTAL_TURRET.get()),
                "Installed turret was not retained");
        helper.assertTrue(foom.equipment().visualItem(address).equals(Foom.CRYSTAL_TURRET.getId()),
                "Installed turret visual did not synchronize");

        CompoundTag nbt = foom.saveWithoutId(new CompoundTag());
        Caterpillar loaded = Foom.CATERPILLAR.get().create(helper.getLevel());
        loaded.load(nbt);
        helper.assertTrue(loaded.equipment().display(address).is(Foom.CRYSTAL_TURRET.get()),
                "Crystal turret did not survive entity save and reload");

        ItemStack removed = loaded.equipment().remove(owner, address);
        helper.assertTrue(removed.is(Foom.CRYSTAL_TURRET.get())
                        && loaded.equipment().display(address).isEmpty(),
                "Crystal turret removal lost or duplicated the item");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void equipmentLayoutComesFromTheMount(GameTestHelper helper) {
        Caterpillar foom = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        Player owner = mount(helper, foom);
        for (int count = 3; count <= 5; count++) {
            foom.setSegmentCounts(count, 5);
            foom.setHealth(11.5F);
            var menu = new EquipmentMenu(1, owner.getInventory(), foom, foom.equipment().layout());
            var client = clientMenu(helper, owner, menu.layout(), foom.getId());
            helper.assertTrue(client.layout().equals(menu.layout()) && client.mountId() == foom.getId()
                    && client.layout().segments().size() == count + 1 && client.equipmentSlots().size() == count * 3 + 1,
                    "Incorrect layout received for a foom with " + count + " body segments");
            helper.assertTrue(menu.health() == 11.5F && menu.maxHealth() == foom.getMaxHealth(), "Incorrect health data");
            helper.assertTrue(!menu.clickMenuButton(owner, Integer.MAX_VALUE)
                    && menu.clickMenuButton(owner, EquipmentMenu.FIRST_SEGMENT_BUTTON)
                    && menu.equipmentSlots().stream().filter(EquipmentMenu.EquipmentSlot::isActive).count() == 1,
                    "Selection ignored the head layout or accepted an out-of-range segment");
            helper.assertTrue(menu.equipmentSlots().getFirst().getItem().is(Items.SADDLE)
                    && !menu.equipmentSlots().getFirst().definition().editable(), "Incorrect saddle presentation");
        }
        var variable = new EquipmentLayout(List.of(new Segment(7, List.of(new Mount(Point.LEFT, Set.of(Category.UPGRADE), true))),
                new Segment(43, List.of(new Mount(Point.TOP, Set.of(Category.ARMOR), true), new Mount(Point.RIGHT, Set.of(), false)))));
        var customClient = clientMenu(helper, owner, variable, foom.getId());
        helper.assertTrue(customClient.layout().equals(variable) && customClient.equipmentSlots().size() == 3,
                "The menu replaced sparse segment IDs or nonuniform slot definitions with the standard layout");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void equippedCargoTransfersOnceAndUsesTheOriginalInventory(GameTestHelper helper) {
        Caterpillar foom = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        Player owner = mount(helper, foom);
        EquipmentMenu menu = new EquipmentMenu(1, owner.getInventory(), foom, foom.equipment().layout());
        int firstMain = activeSlot(menu, Point.TOP);
        helper.assertTrue(menu.clickMenuButton(owner, EquipmentMenu.FIRST_SEGMENT_BUTTON + 2), "Could not select the second segment");
        int main = activeSlot(menu, Point.TOP);
        int side = activeSlot(menu, Point.LEFT);
        ItemStack packed = new ItemStack(Foom.CARGO_MODULE.get());
        packed.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.IRON_INGOT, 5))));
        menu.setCarried(packed);
        menu.clicked(firstMain, 0, ClickType.PICKUP, owner);
        menu.clicked(side, 0, ClickType.PICKUP, owner);
        helper.assertTrue(!menu.getCarried().isEmpty() && foom.getCargoModuleType(0) == null
                && !menu.canDragTo(menu.getSlot(side)), "A hidden or incompatible slot accepted cargo");

        menu.setCarried(new ItemStack(Items.DIRT, 2));
        menu.clicked(main, 0, ClickType.PICKUP, owner);
        helper.assertTrue(menu.getCarried().getCount() == 2 && foom.getCargoModuleType(1) == null,
                "Ordinary blocks could be equipped");
        menu.setCarried(packed);
        menu.clicked(main, 0, ClickType.PICKUP, owner);
        helper.assertTrue(menu.getCarried().isEmpty() && foom.getCargoModuleType(1) != null, "Cargo was not equipped once");
        menu.clicked(main, 0, ClickType.SWAP, owner);
        menu.clicked(main, 0, ClickType.THROW, owner);
        helper.assertTrue(menu.getCarried().isEmpty() && foom.getCargo(1).getItem(0).getCount() == 5,
                "An unsupported click removed the module or changed its contents");

        helper.assertTrue(menu.clickMenuButton(owner, EquipmentMenu.OPEN_CARGO_BUTTON)
                && owner.containerMenu instanceof CargoMenu cargo && cargo.mounted() && cargo.capacity() == 10
                && cargo.getSlot(0).getItem().getCount() == 5, "The mounted menu did not open the existing cargo");
        CompoundTag nbt = foom.saveWithoutId(new CompoundTag());
        Caterpillar loaded = Foom.CATERPILLAR.get().create(helper.getLevel());
        loaded.load(nbt);
        helper.assertTrue(loaded.getCargoModuleType(1) != null && loaded.getCargo(1).getItem(0).getCount() == 5,
                "Cargo from the equipment screen did not survive an entity save and reload");

        for (int slot = 0; slot < 36; slot++) {
            owner.getInventory().setItem(slot, new ItemStack(Items.STONE, 64));
        }
        menu.clicked(main, 0, ClickType.QUICK_MOVE, owner);
        helper.assertTrue(foom.getCargoModuleType(1) != null, "A full inventory lost the installed cargo");
        owner.getInventory().setItem(0, ItemStack.EMPTY);
        menu.clicked(main, 0, ClickType.QUICK_MOVE, owner);
        menu.clicked(main, 0, ClickType.QUICK_MOVE, owner);
        var returned = owner.getInventory().getItem(0);
        helper.assertTrue(foom.getCargoModuleType(1) == null && returned.getCount() == 1
                && returned.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY)
                        .nonEmptyStream().mapToInt(ItemStack::getCount).sum() == 5, "Cargo was lost or duplicated on removal");
        int hotbar = menu.slots.size() - 9;
        menu.clicked(hotbar, 0, ClickType.QUICK_MOVE, owner);
        menu.clicked(hotbar, 0, ClickType.QUICK_MOVE, owner);
        helper.assertTrue(owner.getInventory().getItem(0).isEmpty() && foom.getCargo(1).getItem(0).getCount() == 5,
                "Shift-click installation lost or duplicated the item");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void staleAndForeignMenusCannotEquipOrDetach(GameTestHelper helper) {
        Caterpillar foom = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        Player owner = mount(helper, foom);
        Player stranger = player(helper);
        EquipmentMenu menu = new EquipmentMenu(1, owner.getInventory(), foom, foom.equipment().layout());
        int main = activeSlot(menu, Point.TOP);
        menu.setCarried(new ItemStack(Foom.IRON_CARGO_MODULE.get()));
        menu.clicked(main, 0, ClickType.PICKUP, stranger);
        helper.assertTrue(!menu.getCarried().isEmpty() && !menu.stillValid(stranger), "A foreign player used the menu");
        menu.clicked(main, 0, ClickType.PICKUP, owner);
        helper.assertTrue(menu.getCarried().isEmpty() && foom.getCargoModuleType(0) != null, "The owner could not install cargo");
        helper.assertTrue(menu.clickMenuButton(owner, EquipmentMenu.OPEN_CARGO_BUTTON), "Could not open mounted cargo menu");
        CargoMenu oldCargo = (CargoMenu) owner.containerMenu;
        owner.stopRiding();
        menu.clicked(main, 0, ClickType.PICKUP, owner);
        helper.assertTrue(!menu.stillValid(owner) && !oldCargo.stillValid(owner) && menu.getCarried().isEmpty()
                && foom.getCargoModuleType(0) != null, "A dismounted player could still alter equipment or cargo");

        foom.setHealth(0);
        foom.dropEquipment();
        foom.dropEquipment();
        var drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, foom.getBoundingBox().inflate(2),
                item -> item.getItem().is(Foom.IRON_CARGO_MODULE.get()));
        helper.assertTrue(foom.getCargoModuleType(0) == null && drops.size() == 1, "Death duplicated or lost the equipment");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void equipmentProfilesKeepFlightRulesAndSavedItemIds(GameTestHelper helper) {
        var mount = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        mount.setGenome(mount.genome().withForm(CaterpillarGenome.Form.FLYING));
        mount.setSegmentCounts(3, 3);
        var owner = player(helper);
        mount.tame(owner);
        var top = new Address(0, Point.TOP);
        var left = new Address(0, Point.LEFT);
        helper.assertTrue(!mount.equipment().canInstall(top, new ItemStack(Foom.IRON_CARGO_MODULE.get()))
                        && !mount.equipment().canInstall(top, new ItemStack(Foom.DIAMOND_CARGO_MODULE.get()))
                        && mount.equipment().install(owner, top, new ItemStack(Foom.CARGO_MODULE.get()))
                        && !mount.equipment().canInstall(top, new ItemStack(com.foom.economy.FoomEconomy.FEATHER_GLIDER.get()))
                        && mount.equipment().install(owner, left, new ItemStack(com.foom.economy.FoomEconomy.FEATHER_GLIDER.get())),
                "Equipment profiles changed flight or slot compatibility");
        var saved = mount.saveWithoutId(new CompoundTag());
        var cargo = saved.getList("CargoModules", net.minecraft.nbt.Tag.TAG_COMPOUND).getCompound(0);
        var upgrade = saved.getList("MountedEquipment", net.minecraft.nbt.Tag.TAG_COMPOUND).getCompound(0);
        helper.assertTrue(cargo.getCompound("Item").getString("id").equals("foom:cargo_module")
                        && upgrade.getCompound("Item").getString("id").equals("foom:feather_glider")
                        && upgrade.getString("Mount").equals("left"),
                "Installation changed the published equipment save format");
        var restored = Foom.CATERPILLAR.get().create(helper.getLevel());
        helper.assertTrue(restored != null, "Could not create a foom to load equipment");
        restored.load(saved);
        helper.assertTrue(restored.equipment().hasUpgrade(com.foom.item.FoomUpgradeItem.Upgrade.FEATHER_GLIDER)
                        && restored.equipment().display(top).is(Foom.CARGO_MODULE.get())
                        && restored.equipment().display(left).is(com.foom.economy.FoomEconomy.FEATHER_GLIDER.get()),
                "Stored module ID or upgrade effect was lost on load");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void turretEnergyIsAuthorizedBoundedAndPersistsOnRemoval(GameTestHelper helper) {
        Caterpillar foom = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        Player owner = mount(helper, foom);
        Player stranger = player(helper);
        Address address = new Address(0, Point.TOP);
        helper.assertTrue(foom.equipment().install(owner, address, new ItemStack(Foom.CRYSTAL_TURRET.get())),
                "Could not install turret");
        TurretMenu menu = new TurretMenu(3, owner.getInventory(), foom, address);
        helper.assertTrue(menu.stillValid(owner), "Owner could not access installed turret");

        menu.getSlot(0).set(new ItemStack(com.foom.economy.FoomEconomy.FOOM_CRYSTAL.get(), 3));
        helper.assertTrue(menu.clickMenuButton(owner, TurretMenu.REFUEL_BUTTON)
                        && menu.clickMenuButton(owner, TurretMenu.REFUEL_BUTTON)
                        && foom.equipment().turretEnergy(address) == 20,
                "Two crystals did not add exactly 20 energy");
        helper.assertTrue(menu.clickMenuButton(owner, TurretMenu.REFUEL_BUTTON)
                        && foom.equipment().turretEnergy(address) == 30
                        && menu.getSlot(0).getItem().getCount() == 0,
                "A third crystal did not fill the reservoir exactly");

        menu.getSlot(0).set(new ItemStack(com.foom.economy.FoomEconomy.FOOM_CRYSTAL.get()));
        helper.assertTrue(!menu.clickMenuButton(owner, TurretMenu.REFUEL_BUTTON)
                        && menu.getSlot(0).getItem().getCount() == 1
                        && foom.equipment().turretEnergy(address) == 30,
                "A full reservoir consumed a crystal");
        helper.assertTrue(!menu.clickMenuButton(stranger, TurretMenu.REFUEL_BUTTON)
                        && foom.equipment().turretEnergy(address) == 30,
                "A foreign player modified turret energy");

        helper.assertTrue(menu.clickMenuButton(owner, TurretMenu.TOGGLE_BUTTON)
                        && !foom.equipment().turretEnabled(address),
                "The owner could not disable the turret");
        ItemStack removed = foom.equipment().remove(owner, address);
        helper.assertTrue(removed.getOrDefault(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.EMPTY)
                        .copyTag().getCompound("foom_turret").getInt("Energy") == 30,
                "Turret energy was not saved to the removed item");
        helper.assertTrue(foom.equipment().install(owner, address, removed)
                        && foom.equipment().turretEnergy(address) == 30
                        && !foom.equipment().turretEnabled(address),
                "Removing and reinstalling the turret lost its energy or enabled state");
        CompoundTag saved = foom.saveWithoutId(new CompoundTag());
        Caterpillar restored = Foom.CATERPILLAR.get().create(helper.getLevel());
        helper.assertTrue(restored != null, "Could not create a foom to load the turret");
        restored.load(saved);
        helper.assertTrue(restored.equipment().turretEnergy(address) == 30
                        && !restored.equipment().turretEnabled(address),
                "Saving the mounted turret lost its energy or enabled state");
        menu.removed(owner);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 80)
    public static void unmountedTurretNeverAttacksAndReportsStandby(GameTestHelper helper) {
        Caterpillar foom = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        foom.setNoAi(true);
        Player owner = mount(helper, foom);
        Address address = new Address(0, Point.TOP);
        foom.equipment().install(owner, address, new ItemStack(Foom.CRYSTAL_TURRET.get()));
        foom.equipment().refuelTurret(owner, address,
                new ItemStack(com.foom.economy.FoomEconomy.FOOM_CRYSTAL.get()));
        owner.stopRiding();

        var enemy = helper.spawn(net.minecraft.world.entity.EntityType.ZOMBIE, 4, 1, 11);
        enemy.setNoAi(true);
        enemy.setInvulnerable(true);
        float initialHealth = enemy.getHealth();
        helper.runAfterDelay(35, () -> {
            CompoundTag turret = foom.getEquipmentVisuals().getCompound("0/top#turret");
            helper.assertTrue(enemy.getHealth() == initialHealth && turret.getString("state").equals("STANDBY")
                            && foom.equipment().turretEnergy(address) == 10,
                    "Unmounted turret mismatch: health " + initialHealth + " -> " + enemy.getHealth()
                            + ", state=" + turret.getString("state")
                            + ", energy=" + foom.equipment().turretEnergy(address));
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void mountedTurretConsumesOneCycleAndDamagesTheFirstTarget(GameTestHelper helper) {
        Caterpillar foom = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        foom.setNoAi(true);
        Player owner = mount(helper, foom);
        Address address = new Address(0, Point.TOP);
        foom.equipment().install(owner, address, new ItemStack(Foom.CRYSTAL_TURRET.get()));
        for (int i = 0; i < 3; i++) {
            foom.equipment().refuelTurret(owner, address,
                    new ItemStack(com.foom.economy.FoomEconomy.FOOM_CRYSTAL.get()));
        }

        helper.runAfterDelay(3, () -> {
            Vec3 muzzle = TurretGeometryData.muzzle(foom, 0, "center", 90, 0);
            Vec3 forward = TurretGeometryData.convergenceForward(foom, 0, 90, 0);
            Vec3 targetCenter = muzzle.add(forward.scale(5));
            var enemy = net.minecraft.world.entity.EntityType.ZOMBIE.create(helper.getLevel());
            helper.assertTrue(enemy != null, "Could not create the turret target");
            enemy.setPos(targetCenter.x, targetCenter.y - enemy.getBbHeight() / 2.0, targetCenter.z);
            helper.getLevel().addFreshEntity(enemy);
            enemy.setNoAi(true);
            helper.getLevel().setBlockAndUpdate(BlockPos.containing(targetCenter).above(3), Blocks.STONE.defaultBlockState());
            float initialHealth = enemy.getHealth();
            helper.runAfterDelay(60, () -> {
                CompoundTag turret = foom.getEquipmentVisuals().getCompound("0/top#turret");
                CompoundTag beam = turret.getCompound("beam");
                CompoundTag end = beam.getCompound("end");
                helper.assertTrue(enemy.getHealth() <= initialHealth - 4
                                && foom.equipment().turretEnergy(address) == 27,
                        "Turret did not complete shot: target=" + initialHealth + " -> " + enemy.getHealth()
                                + ", energy=" + foom.equipment().turretEnergy(address)
                                + ", status=" + turret.getString("state") + ", yaw=" + turret.getFloat("yaw")
                                + ", pitch=" + turret.getFloat("pitch") + ", charge=" + turret.getInt("charge")
                                + ", cooldown=" + turret.getInt("cooldown")
                                + ", targetAlive=" + enemy.isAlive()
                                + ", hostile=" + CaterpillarTargets.hostile(foom, enemy)
                                + ", nearby=" + CaterpillarTargets.nearby(foom,
                                        TurretGeometryData.muzzle(foom, 0, "center", turret.getFloat("yaw"),
                                                turret.getFloat("pitch")), 24).contains(enemy)
                                + ", clear=" + CaterpillarTargets.clear(foom,
                                        TurretGeometryData.muzzle(foom, 0, "center", turret.getFloat("yaw"),
                                                turret.getFloat("pitch")), enemy)
                                + ", targetPos=" + enemy.position()
                                + ", beamEnd=" + end.getDouble("x") + "," + end.getDouble("y") + "," + end.getDouble("z"));
                helper.succeed();
            });
        });
    }

    private static EquipmentMenu clientMenu(GameTestHelper helper, Player owner, EquipmentLayout layout, int mountId) {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        try {
            buf.writeVarInt(mountId);
            layout.write(buf);
            return new EquipmentMenu(2, owner.getInventory(), buf);
        } finally {
            buf.release();
        }
    }

    private static int activeSlot(EquipmentMenu menu, Point point) {
        return menu.equipmentSlots().stream().filter(slot -> slot.isActive() && slot.definition().point() == point)
                .findFirst().orElseThrow().index;
    }

    private static Player mount(GameTestHelper helper, Caterpillar foom) {
        Player owner = player(helper);
        owner.setPos(foom.position());
        foom.tame(owner);
        foom.setSaddle(new ItemStack(Items.SADDLE));
        helper.assertTrue(owner.startRiding(foom), "Could not mount the test foom");
        return owner;
    }

    private static Player player(GameTestHelper helper) {
        return new Player(helper.getLevel(), BlockPos.ZERO, 0, new GameProfile(UUID.randomUUID(), "equipment-test")) {
            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return false;
            }

            @Override
            public OptionalInt openMenu(MenuProvider provider) {
                AbstractContainerMenu opened = provider.createMenu(2, getInventory(), this);
                containerMenu = opened;
                return OptionalInt.of(opened.containerId);
            }
        };
    }
}
