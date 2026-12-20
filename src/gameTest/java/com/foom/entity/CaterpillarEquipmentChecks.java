package com.foom.entity;

import com.foom.Foom;
import com.foom.equipment.WeaponRack;
import com.foom.equipment.WeaponRack.Size;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout;
import com.foom.equipment.EquipmentLayout.Category;
import com.foom.equipment.EquipmentLayout.Mount;
import com.foom.equipment.EquipmentLayout.Point;
import com.foom.equipment.EquipmentLayout.Segment;
import com.foom.equipment.TurretWeapon;
import com.foom.menu.CargoMenu;
import com.foom.menu.EquipmentMenu;
import com.foom.menu.TurretMenu;
import com.foom.model.AttachmentPose;
import com.foom.model.TurretRig;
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
import net.minecraft.util.Mth;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Matrix4f;

@GameTestHolder("foom_equipment")
@PrefixGameTestTemplate(false)
public final class CaterpillarEquipmentChecks {
    private static final String TEMPLATE = "caterpillar_check";

    @GameTest(template = TEMPLATE)
    public static void crystalTurretInstallsAndSavesOnSideMount(GameTestHelper helper) {
        Caterpillar foom = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        Player owner = mount(helper, foom);
        Address address = new Address(0, Point.PORT);
        helper.assertTrue(foom.equipment().install(owner, new Address(0, Point.TOP),
                new ItemStack(Foom.RACKS.get(com.foom.equipment.WeaponRack.MEDIUM).get())), "Missing medium rack");
        ItemStack turret = new ItemStack(Foom.CRYSTAL_TURRET.get());

        helper.assertTrue(foom.equipment().canInstall(address, turret),
                "Crystal turret was rejected by the side weapon mount");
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
                    && client.layout().segments().size() == count + 1 && client.equipmentSlots().size() == count * 6 + 1,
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
        mount.setGenome(CaterpillarGeneticsChecks.ascended(null));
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
    public static void syncedTurretSlotLetsTheOwnerOpenAndRefuel(GameTestHelper helper) {
        Caterpillar foom = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        var owner = GameTestPlayers.join(helper, GameType.CREATIVE);
        owner.setPos(foom.position());
        foom.tame(owner);
        foom.setSaddle(new ItemStack(Items.SADDLE));
        helper.assertTrue(owner.startRiding(foom), "Could not mount the test foom");

        var address = new Address(1, Point.PORT);
        helper.assertTrue(foom.equipment().install(owner, new Address(1, Point.TOP),
                new ItemStack(Foom.RACKS.get(com.foom.equipment.WeaponRack.MEDIUM).get())), "Missing medium rack");
        helper.assertTrue(foom.equipment().install(owner, address, new ItemStack(Foom.CRYSTAL_TURRET.get()))
                && foom.equipment().open(owner), "Could not install the turret or open equipment");
        var server = (EquipmentMenu) owner.containerMenu;
        var client = clientMenu(helper, owner, server.layout(), foom.getId());
        client.initializeContents(0, server.slots.stream().map(slot -> slot.getItem().copy()).toList(), ItemStack.EMPTY);
        helper.assertTrue(!client.selectedTurret(Point.PORT), "The button appeared on the wrong segment");

        helper.assertTrue(server.clickMenuButton(owner, EquipmentMenu.FIRST_SEGMENT_BUTTON + 2),
                "Could not select the turret's segment");
        client.setData(0, server.selectedIndex());
        helper.assertTrue(client.selectedTurret(Point.PORT), "Client did not expose the turret button after slot and selection sync");

        helper.assertTrue(server.clickMenuButton(owner, EquipmentMenu.OPEN_TURRET_BUTTON)
                        && owner.containerMenu instanceof TurretMenu opened && opened.address().equals(address),
                "The equipment button did not open the selected turret");
        var turret = (TurretMenu) owner.containerMenu;
        turret.getSlot(0).set(new ItemStack(TurretWeapon.CRYSTAL.ammo()));
        helper.assertTrue(turret.clickMenuButton(owner, TurretMenu.REFUEL_BUTTON)
                        && foom.equipment().turretEnergy(address) == 10,
                "A newly installed turret could not be armed through the menu");
        client.setItem(activeSlot(client, Point.PORT), 1, ItemStack.EMPTY);
        helper.assertTrue(!client.selectedTurret(Point.PORT), "The button survived removal of the turret from the synced slot");
        owner.closeContainer();
        owner.stopRiding();
        helper.getLevel().getServer().getPlayerList().remove(owner);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void turretEnergyIsAuthorizedBoundedAndPersistsOnRemoval(GameTestHelper helper) {
        Caterpillar foom = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        Player owner = mount(helper, foom);
        Player stranger = player(helper);
        Address address = new Address(0, Point.PORT);
        helper.assertTrue(foom.equipment().install(owner, new Address(0, Point.TOP),
                new ItemStack(Foom.RACKS.get(com.foom.equipment.WeaponRack.MEDIUM).get())), "Missing medium rack");
        helper.assertTrue(foom.equipment().install(owner, address, new ItemStack(Foom.CRYSTAL_TURRET.get())),
                "Could not install turret");
        TurretMenu menu = new TurretMenu(3, owner.getInventory(), foom, address);
        helper.assertTrue(menu.stillValid(owner), "Owner could not access installed turret");

        var loose = new ItemStack(com.foom.economy.FoomEconomy.FOOM_CRYSTAL.get());
        menu.getSlot(0).set(loose);
        helper.assertTrue(!menu.getSlot(0).mayPlace(loose) && !menu.clickMenuButton(owner, TurretMenu.REFUEL_BUTTON)
                && loose.getCount() == 1 && foom.equipment().turretEnergy(address) == 0, "Loose crystal accepted");
        menu.getSlot(0).set(new ItemStack(TurretWeapon.CRYSTAL.ammo(), 3));
        helper.assertTrue(menu.clickMenuButton(owner, TurretMenu.REFUEL_BUTTON)
                        && menu.clickMenuButton(owner, TurretMenu.REFUEL_BUTTON)
                        && foom.equipment().turretEnergy(address) == 20,
                "Two batteries did not add exactly 20 energy");
        helper.assertTrue(menu.clickMenuButton(owner, TurretMenu.REFUEL_BUTTON)
                        && foom.equipment().turretEnergy(address) == 30
                        && menu.getSlot(0).getItem().getCount() == 0,
                "A third battery did not fill the reservoir exactly");

        menu.getSlot(0).set(new ItemStack(TurretWeapon.CRYSTAL.ammo()));
        helper.assertTrue(!menu.clickMenuButton(owner, TurretMenu.REFUEL_BUTTON)
                        && menu.getSlot(0).getItem().getCount() == 1
                        && foom.equipment().turretEnergy(address) == 30,
                "A full reservoir consumed a battery");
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
        Address address = new Address(0, Point.PORT);
        helper.assertTrue(foom.equipment().install(owner, new Address(0, Point.TOP),
                new ItemStack(Foom.RACKS.get(com.foom.equipment.WeaponRack.MEDIUM).get())), "Missing medium rack");
        foom.equipment().install(owner, address, new ItemStack(Foom.CRYSTAL_TURRET.get()));
        foom.equipment().refuelTurret(owner, address,
                new ItemStack(TurretWeapon.CRYSTAL.ammo()));
        owner.stopRiding();

        var enemy = helper.spawn(net.minecraft.world.entity.EntityType.ZOMBIE, 4, 1, 11);
        enemy.setNoAi(true);
        enemy.setInvulnerable(true);
        float initialHealth = enemy.getHealth();
        helper.runAfterDelay(35, () -> {
            CompoundTag turret = foom.getEquipmentVisuals().getCompound("0/port#turret");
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
        Caterpillar foom = helper.spawn(Foom.CATERPILLAR.get(), 7, 1, 4); // Leave the port firing lane inside the arena.
        foom.setNoAi(true);
        foom.setNoGravity(true);
        foom.setGenome(CaterpillarGenome.DEFAULT);
        foom.yBodyRot = foom.yBodyRotO = 0;
        Player owner = mount(helper, foom);
        Address address = new Address(0, Point.PORT);
        helper.assertTrue(foom.equipment().install(owner, new Address(0, Point.TOP),
                new ItemStack(Foom.RACKS.get(com.foom.equipment.WeaponRack.MEDIUM).get())), "Missing medium rack");
        foom.equipment().install(owner, address, new ItemStack(Foom.CRYSTAL_TURRET.get()));
        for (int i = 0; i < 3; i++) {
            foom.equipment().refuelTurret(owner, address,
                    new ItemStack(TurretWeapon.CRYSTAL.ammo()));
        }

        helper.runAfterDelay(3, () -> {
            var shot = TurretGeometryData.mounted(foom, new Address(0, Point.PORT), CaterpillarMotion.sample(foom, 1), TurretWeapon.CRYSTAL).shot(0, 12);
            Vec3 targetCenter = shot.center().add(shot.forward().scale(3));
            var enemy = net.minecraft.world.entity.EntityType.ZOMBIE.create(helper.getLevel());
            helper.assertTrue(enemy != null, "Could not create the turret target");
            enemy.setPos(targetCenter.x, targetCenter.y - enemy.getBbHeight() / 2.0, targetCenter.z);
            helper.getLevel().addFreshEntity(enemy);
            enemy.setNoAi(true);
            enemy.setNoGravity(true);
            enemy.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            float initialHealth = enemy.getHealth();
            helper.runAfterDelay(60, () -> {
                CompoundTag turret = foom.getEquipmentVisuals().getCompound("0/port#turret");
                CompoundTag beam = turret.getCompound("beam");
                CompoundTag end = beam.getCompound("end");
                Vec3 muzzle = TurretGeometryData.mounted(foom, new Address(0, Point.PORT), CaterpillarMotion.sample(foom, 1), TurretWeapon.CRYSTAL)
                        .shot(turret.getFloat("yaw"), turret.getFloat("pitch")).center();
                helper.assertTrue(enemy.getHealth() <= initialHealth - 4
                                && foom.equipment().turretEnergy(address) == 27,
                        "Turret did not complete shot: target=" + initialHealth + " -> " + enemy.getHealth()
                                + ", energy=" + foom.equipment().turretEnergy(address)
                                + ", status=" + turret.getString("state") + ", yaw=" + turret.getFloat("yaw")
                                + ", pitch=" + turret.getFloat("pitch") + ", charge=" + turret.getInt("charge")
                                + ", cooldown=" + turret.getInt("cooldown")
                                + ", targetAlive=" + enemy.isAlive()
                                + ", hostile=" + CaterpillarTargets.hostile(foom, enemy)
                                + ", nearby=" + CaterpillarTargets.nearby(foom, muzzle, 24).contains(enemy)
                                + ", clear=" + CaterpillarTargets.clear(foom, muzzle, enemy)
                                + ", targetPos=" + enemy.position()
                                + ", beamEnd=" + end.getDouble("x") + "," + end.getDouble("y") + "," + end.getDouble("z"));
                helper.succeed();
            });
        });
    }

    @GameTest(template = TEMPLATE)
    public static void turretBeamStopsBeforeAndAfterMuzzle(GameTestHelper helper) {
        var level = helper.getLevel();
        Caterpillar foom = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        var controller = new CaterpillarWeaponController(foom, address -> ItemStack.EMPTY);
        var rig = new TurretRig(AttachmentPose.packaged("anatomy/turret.json").getAsJsonObject("root"));
        BlockPos pane = helper.absolutePos(new BlockPos(4, 3, 5));
        Vec3 socket = Vec3.atLowerCornerOf(pane).add(0.5, 0.05, 0.15);
        var frame = new Matrix4f().rotationY((float) Math.PI).scale(0.9F);
        var local = rig.shotPose(frame, 0, 0);
        var shot = new TurretRig.ShotPose(local.muzzles().stream().map(socket::add).toList(), local.forward());
        Vec3 convergence = shot.center().add(shot.forward().scale(0.8));
        Vec3 target = convergence.add(0, 0, 2.2);
        var enemy = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
        helper.assertTrue(enemy != null, "Could not create the beam target");
        enemy.setPos(target.x, target.y - enemy.getBbHeight() / 2, target.z);
        enemy.setNoAi(true);
        enemy.setNoGravity(true);
        level.addFreshEntity(enemy);

        var clear = controller.traceBeam(level, socket, shot);
        helper.assertTrue(clear.assemblyClear() && clear.hitEntity() == enemy,
                "Clear beam must reach the test target: assembly=" + clear.assemblyClear() + ", end=" + clear.end()
                        + ", hit=" + clear.hitEntity() + ", target=" + target);
        helper.assertTrue(BlockPos.containing(shot.muzzles().get(2)).equals(pane), "Thin barrier test must put the center muzzle past the pane plane");
        level.setBlockAndUpdate(pane, Blocks.GLASS_PANE.defaultBlockState());
        helper.assertTrue(CaterpillarTargets.clear(foom, shot.center(), enemy), "Target must be visible from the displaced muzzles");
        var obstructed = controller.traceBeam(level, socket, shot);
        helper.assertTrue(!obstructed.assemblyClear() && obstructed.hitEntity() == null
                && obstructed.end().z < shot.muzzles().get(2).z, "Beam crossed a pane between the mount and muzzle");

        level.setBlockAndUpdate(pane, Blocks.AIR.defaultBlockState());
        BlockPos afterMuzzle = BlockPos.containing(convergence.add(0, 0, 1));
        level.setBlockAndUpdate(afterMuzzle, Blocks.STONE.defaultBlockState());
        var stopped = controller.traceBeam(level, socket, shot);
        helper.assertTrue(stopped.assemblyClear() && stopped.hitEntity() == null
                && Math.abs(stopped.end().z - afterMuzzle.getZ()) < 0.001, "Main ray passed through solid stone");

        level.setBlockAndUpdate(afterMuzzle, Blocks.AIR.defaultBlockState());
        BlockPos beforeConvergence = BlockPos.containing(shot.muzzles().get(2).lerp(convergence, 0.75));
        level.setBlockAndUpdate(beforeConvergence, Blocks.STONE.defaultBlockState());
        var blockedAssembly = controller.traceBeam(level, socket, shot);
        helper.assertTrue(!blockedAssembly.assemblyClear() && blockedAssembly.hitEntity() == null,
                "Muzzle-to-convergence segment crossed solid stone");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void turretUsesTheMountedSegmentScaleAndAimDegrees(GameTestHelper helper) {
        var foom = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        foom.yBodyRot = foom.yBodyRotO = 0;
        for (int age : new int[]{0, -1200}) {
            foom.setAge(age);
            var motion = CaterpillarMotion.sample(foom, 1);
            for (int segment : new int[]{0, 1}) {
                var geometry = TurretGeometryData.mounted(foom, new Address(segment, Point.PORT), motion, TurretWeapon.CRYSTAL);
                var shot = geometry.shot(37, 24);
                var direction = geometry.targetDirection(shot.center(), shot.center().add(shot.forward().scale(8)));
                double yaw = Math.toDegrees(Math.atan2(-direction.x, -direction.z));
                double pitch = Math.toDegrees(Math.atan2(direction.y, direction.horizontalDistance()));
                helper.assertTrue(Math.abs(yaw - 37) < 0.001 && Math.abs(pitch - 24) < 0.001,
                        "The shot direction did not round-trip through the mount frame in degrees");
                helper.assertTrue(geometry.origin().equals(foom.getSegmentPosition(segment, 1.0F)),
                        "Turret did not use its own segment position");
                Vec3 neutral = geometry.shot(0, 0).muzzles().get(2);
                var marker = TurretRig.point(geometry.frame(), new Vec3(0, 14.0 / 16, -12.0 / 16)).add(geometry.origin());
                helper.assertTrue(neutral.distanceTo(marker) < 0.0001, "Expected exactly one conversion from model pixels");
            }
        }
        var motion = CaterpillarMotion.sample(foom, 1);
        var previous = TurretGeometryData.mounted(foom, new Address(1, Point.PORT), motion, TurretWeapon.CRYSTAL);
        var initialDirection = previous.shot(0, 0).forward();
        foom.setPos(foom.getX() + 2.5, foom.getY(), foom.getZ() + 1.5);
        foom.yBodyRot = foom.yBodyRotO = 90;
        foom.resetTrailHistory();
        var moved = TurretGeometryData.mounted(foom, new Address(1, Point.PORT), motion, TurretWeapon.CRYSTAL);
        helper.assertTrue(moved.origin().distanceTo(previous.origin()) > 1
                        && Math.abs(moved.shot(0, 0).forward().dot(initialDirection)) < 0.01,
                "Turret frame did not follow the translated and turned carrier");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void fittedGearKeepsRiderAndShotFramesOnShortAndLongMounts(GameTestHelper helper) {
        var foom = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        var rider = mount(helper, foom);
        var land = com.foom.model.AttachmentPose.packaged("anatomy/land.json").getAsJsonObject("segment");
        var socket = com.foom.model.FoomEquipmentAnchors.weapon(Point.PORT);
        var pivot = com.foom.model.AttachmentPose.read(land.getAsJsonObject("segment_front")).pivot()
                .lerp(com.foom.model.AttachmentPose.read(land.getAsJsonObject("segment_back")).pivot(), 0.5);
        var types = TurretWeapon.values();
        var rigs = new TurretRig[types.length];
        for (TurretWeapon type : types) {
            rigs[type.ordinal()] = new TurretRig(com.foom.model.AttachmentPose.packaged("anatomy/" + type.geometry() + ".json")
                    .getAsJsonObject("root"));
        }
        // Exercise both fixed forms and the maximum live body. The client check also renders six segments.
        for (int count : new int[]{1, 2, 3, Caterpillar.MAX_BODY_SEGMENTS}) {
            var form = switch (count) {
                case 1 -> CaterpillarGenome.Form.AQUATIC;
                case 2 -> CaterpillarGenome.Form.SPRINTER;
                default -> CaterpillarGenome.Form.ARMORED;
            };
            foom.setGenome(new CaterpillarGenome(CaterpillarGenome.Body.STANDARD, form, null, count <= 2 ? 0.85F : 1.15F));
            foom.setSegmentCounts(count, count);
            helper.assertTrue(foom.getSegmentCount() == count, "Fixture length changed for " + form.name() + " at " + count);
            for (float yaw : new float[]{0, 68}) {
                foom.setPos(foom.getX() + 0.3, foom.getY() + 0.1, foom.getZ() - 0.5);
                foom.setYRot(yaw);
                foom.yBodyRot = foom.yBodyRotO = yaw;
                foom.resetTrailHistory();
                var riderOffset = new Vec3(0, Caterpillar.HEAD_HEIGHT, -0.48).scale(foom.bodyScale())
                        .yRot(-yaw * Mth.DEG_TO_RAD);
                helper.assertTrue(foom.getPassengerRidingPosition(rider).subtract(foom.position()).distanceTo(riderOffset) < 0.0001,
                        "Fitting changed the physical rider attachment");
                var motion = CaterpillarMotion.sample(foom, 1);
                for (int segment = 0; segment < count; segment++) {
                    var body = CaterpillarSegmentPose.sample(foom, segment, 1, pivot, motion);
                    for (TurretWeapon type : types) {
                        var rig = rigs[type.ordinal()];
                        var oldShot = rig.shotPose(body.localToOrigin().mul(rig.mountFrame(socket)), -29, 21);
                        var newShot = TurretGeometryData.mounted(foom, new Address(segment, Point.PORT), motion, type).shot(-29, 21);
                        helper.assertTrue(oldShot.forward().distanceTo(newShot.forward()) < 0.0001,
                                "Fitting changed shot aim for " + type);
                        for (int muzzle = 0; muzzle < oldShot.muzzles().size(); muzzle++) {
                            helper.assertTrue(oldShot.muzzles().get(muzzle).add(body.origin()).distanceTo(newShot.muzzles().get(muzzle))
                                            < 0.0001,
                                    "Fitting changed the world muzzle for " + type + " on segment " + segment);
                        }
                    }
                }
            }
        }
        rider.stopRiding();
        helper.succeed();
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

    @GameTest(template = TEMPLATE)
    public static void racksValidateBothSidesAndSaveMirroredEquipment(GameTestHelper helper) {
        var foom = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        var owner = mount(helper, foom);
        var gear = foom.equipment();
        var top = new Address(0, Point.TOP);
        var left = new Address(0, Point.PORT);
        var right = new Address(0, Point.STARBOARD);
        var gun = new ItemStack(Foom.CRYSTAL_TURRET.get());
        helper.assertTrue(Size.MEDIUM.accepts(Size.SMALL) && !Size.SMALL.accepts(Size.MEDIUM)
                && !gear.canInstall(top, gun) && !gear.canInstall(left, gun), "Invalid bare weapon placement");
        var expected = List.of("S--", "SS-", "M--", "MS-", "MM-", "--L", "--G");
        for (var element : CaterpillarElement.ORDINARY) {
            var g = CaterpillarGenome.DEFAULT;
            foom.setGenome(new CaterpillarGenome(element, g.lineage(), g.bodyGene(), g.form(), g.mutations(),
                    g.scale(), g.pattern(), g.glowColor(), g.eyeColor()));
            for (var rack : WeaponRack.values()) {
                var menu = new EquipmentMenu(1, owner.getInventory(), foom, gear.layout());
                helper.assertTrue(gear.install(owner, top, new ItemStack(Foom.RACKS.get(rack).get()))
                        && !gear.canInstall(top, new ItemStack(Foom.CARGO_MODULE.get())), "Rack conflict " + rack);
                var layout = expected.get(rack.ordinal());
                for (int i = 0; i < 3; i++) {
                    var point = EquipmentMenu.SOCKETS.get(i);
                    var size = menu.socket(point);
                    helper.assertTrue((size == null ? '-' : "SMLG".charAt(size.ordinal())) == layout.charAt(i)
                            && gear.canInstall(new Address(0, point), gun) == (size == Size.MEDIUM),
                            "Unexpected socket " + point + " on " + rack + " / " + element);
                }
                boolean armed = rack.asymmetric() && gear.canInstall(left, gun);
                if (armed) helper.assertTrue(gear.install(owner, left, gun)
                        && gear.refuelTurret(owner, left, new ItemStack(TurretWeapon.CRYSTAL.ammo()))
                        && gear.remove(owner, top).isEmpty(), "Loaded rack detached");
                helper.assertTrue(!gear.mirror(player(helper), 0)
                        && menu.clickMenuButton(owner, EquipmentMenu.MIRROR_BUTTON) == rack.asymmetric(),
                        "Wrong mirror permissions");
                if (rack.asymmetric()) helper.assertTrue(menu.socket(Point.STARBOARD) == rack.socket(Point.PORT, false)
                        && menu.socket(Point.PORT) == rack.socket(Point.STARBOARD, false), "Mirror mismatch");
                if (armed) {
                    var restored = Foom.CATERPILLAR.get().create(helper.getLevel());
                    restored.load(foom.saveWithoutId(new CompoundTag()));
                    helper.assertTrue(restored.equipment().mirrored(0) && restored.equipment().turretEnergy(right) == 10
                            && restored.equipment().display(left).isEmpty() && gear.remove(owner, right).is(gun.getItem())
                            && gear.remove(owner, right).isEmpty(), "Mirrored gun lost or duplicated");
                }
                helper.assertTrue(gear.remove(owner, top).is(Foom.RACKS.get(rack).get())
                        && gear.remove(owner, top).isEmpty(), "Rack not returned exactly once");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "elemental_turret_range", timeoutTicks = 90, batch = "twin_rack")
    public static void twinRackTracksOppositeTargetsIndependently(GameTestHelper helper) {
        var foom = helper.spawn(Foom.CATERPILLAR.get(), 12, 1, 9);
        foom.setYRot(0);
        foom.setYBodyRot(0);
        foom.initializeHerdPose();
        foom.setNoAi(true);
        foom.setNoGravity(true);
        var owner = mount(helper, foom);
        var gear = foom.equipment();
        var left = new Address(0, Point.PORT);
        var right = new Address(0, Point.STARBOARD);
        helper.assertTrue(gear.install(owner, new Address(0, Point.TOP), new ItemStack(Foom.RACKS.get(WeaponRack.TWIN_MEDIUM).get())),
                "Twin rack installation");
        helper.runAfterDelay(3, () -> {
            for (var side : List.of(left, right)) {
                var type = side == left ? TurretWeapon.CRYSTAL : TurretWeapon.FIRE;
                var frame = TurretGeometryData.mounted(foom, side, CaterpillarMotion.sample(foom, 1), type);
                var shot = frame.shot(side == left ? 14 : -18, 8);
                var target = shot.center().add(shot.forward().scale(2.4));
                helper.assertTrue(frame.covers(target) && !frame.covers(frame.socket().subtract(shot.forward())),
                        "Inward sector available");
                var mob = net.minecraft.world.entity.EntityType.ZOMBIE.create(helper.getLevel());
                mob.setPos(target.x, target.y - mob.getBbHeight() / 2, target.z);
                mob.setNoGravity(true);
                mob.setNoAi(true);
                mob.setInvulnerable(true);
                helper.getLevel().addFreshEntity(mob);
                helper.assertTrue(gear.install(owner, side, new ItemStack(side == left ? Foom.CRYSTAL_TURRET.get() : Foom.FIRE_TURRET.get()))
                        && gear.refuelTurret(owner, side, new ItemStack(type.ammo())), "Side install or fuel failed");
            }
        });
        helper.runAfterDelay(40, () -> helper.assertTrue(gear.turretEnergy(left) == 7 && gear.turretEnergy(right) == 0
                && gear.turretVisual(left).getFloat("yaw") > 0 && gear.turretVisual(right).getFloat("yaw") < 0,
                "Independent aim and fuel " + gear.turretVisual(left) + gear.turretVisual(right)));
        helper.runAfterDelay(73, () -> {
            helper.assertTrue(gear.turretCooldown(right) > 0 && gear.turretCooldown(left) == 0, "Coupled cooldowns");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void innateRiderPowersUseOnlyTheElement(GameTestHelper helper) {
        for (var element : List.of(CaterpillarElement.ETHER, CaterpillarElement.LIGHTNING,
                CaterpillarElement.EARTH, CaterpillarElement.ICE)) {
            var foom = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
            var base = CaterpillarGenome.DEFAULT;
            foom.setGenome(new CaterpillarGenome(element, base.lineage(), base.bodyGene(), base.form(),
                    java.util.Map.of(), 1, base.pattern(), base.glowColor(), base.eyeColor()));
            var rider = mount(helper, foom);
            rider.setYRot(0);
            rider.getAbilities().mayBuild = true;
            foom.setOnGround(element != CaterpillarElement.ETHER);
            var target = foom.blockPosition().south();
            var water = target.south().below();
            var level = helper.getLevel();
            if (element == CaterpillarElement.EARTH) {
                level.setBlockAndUpdate(target, net.minecraft.world.level.block.Blocks.DIRT_PATH.defaultBlockState());
                foom.innate.activate(foom, rider);
                helper.assertTrue(foom.stamina()==100 && level.getBlockState(target).is(net.minecraft.world.level.block.Blocks.DIRT_PATH), "Road damaged");
                foom.innate.load(foom,new CompoundTag());
                level.setBlockAndUpdate(target, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState());
            }
            if (element == CaterpillarElement.ICE)
                level.setBlockAndUpdate(water, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState());
            foom.innate.activate(foom, player(helper));
            helper.assertTrue(foom.stamina()==100, "Non-rider used innate ability");
            foom.innate.activate(foom,rider);
            int after = foom.stamina();
            helper.assertTrue(after < 100 && switch (element) {
                case EARTH -> level.isEmptyBlock(target);
                case ICE -> !foom.canFreeze() && level.getBlockState(water).is(net.minecraft.world.level.block.Blocks.FROSTED_ICE);
                case ETHER -> foom.powered(element) && !CaterpillarFlight.eligible(foom);
                case LIGHTNING -> foom.powered(element) && foom.getRiddenSpeed(rider) > .3;
                default -> false;
            }, "Innate power failed " + element + " stamina " + after);
            foom.innate.activate(foom,rider);
            helper.assertTrue(foom.stamina()==after, "No cooldown");
            rider.stopRiding();
            foom.discard();
        }
        helper.succeed();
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
