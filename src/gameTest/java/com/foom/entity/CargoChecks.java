package com.foom.entity;

import java.util.OptionalInt;
import java.util.UUID;

import com.foom.Foom;
import com.foom.item.CargoModuleItem.Type;
import com.foom.menu.CargoMenu;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom_equipment")
@PrefixGameTestTemplate(false)
public final class CargoChecks {
    private static final InteractionHand MAIN_HAND = InteractionHand.MAIN_HAND;
    private static final int[] CAPACITIES = {10, 16, 32};
    private static final Item[] LOADS = {Items.IRON_INGOT, Items.GOLD_INGOT, Items.DIAMOND};

    @GameTest(template = "caterpillar_check")
    public static void mixedModulesSaveAndDetachOnlyTheClickedSegment(GameTestHelper helper) {
        Caterpillar mob = spawn(helper);
        Player owner = player(helper, false);
        Player stranger = player(helper, false);
        helper.runAfterDelay(4, () -> {
            Entity[] parts = mob.getParts();
            owner.setItemInHand(MAIN_HAND, new ItemStack(Foom.CARGO_MODULE.get()));
            owner.interactOn(parts[0], MAIN_HAND);
            helper.assertTrue(mob.getCargoModuleType(0) == null, "A wild caterpillar accepted the module");
            mob.tame(owner);
            owner.interactOn(mob, MAIN_HAND);
            helper.assertTrue(!owner.getItemInHand(MAIN_HAND).isEmpty() && mob.getCargoModuleType(0) == null,
                    "The head accepted a cargo module");
            owner.setItemInHand(MAIN_HAND, new ItemStack(Items.SADDLE));
            owner.interactOn(mob, MAIN_HAND);

            Item[] modules = {Foom.CARGO_MODULE.get(), Foom.IRON_CARGO_MODULE.get(), Foom.DIAMOND_CARGO_MODULE.get()};
            CargoMenu[] beforeLoad = new CargoMenu[3];
            for (int i = 0; i < modules.length; i++) {
                approach(stranger, parts[i]);
                stranger.setItemInHand(MAIN_HAND, new ItemStack(modules[i]));
                stranger.interactOn(parts[i], MAIN_HAND);
                helper.assertTrue(mob.getCargoModuleType(i) == null, "Non-owner installed a module");

                approach(owner, parts[i]);
                owner.setItemInHand(MAIN_HAND, new ItemStack(modules[i]));
                helper.assertTrue(owner.interactOn(parts[i], MAIN_HAND).consumesAction()
                        && mob.getCargoModuleType(i) == Type.values()[i] && owner.getItemInHand(MAIN_HAND).isEmpty(),
                        "Module installed on the wrong segment or was not consumed");

                stranger.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
                stranger.setShiftKeyDown(false);
                stranger.interactOn(parts[i], MAIN_HAND);
                stranger.setShiftKeyDown(true);
                stranger.interactOn(parts[i], MAIN_HAND);
                helper.assertTrue(stranger.containerMenu == stranger.inventoryMenu && mob.getCargoModuleType(i) == Type.values()[i],
                        "Non-owner opened or removed the module");

                CargoMenu menu = open(helper, owner, parts[i], CAPACITIES[i]);
                beforeLoad[i] = menu;
                helper.assertTrue(menu.stillValid(owner) && !menu.stillValid(stranger), "Incorrect menu permissions");
                menu.getSlot(CAPACITIES[i] - 1).set(new ItemStack(LOADS[i], 7 + i));
                var padding = menu.getSlot(CAPACITIES[i]);
                helper.assertTrue(!padding.isActive() && !padding.mayPlace(new ItemStack(Items.STONE))
                        && !padding.mayPickup(owner) && !menu.getSlot(0).mayPlace(new ItemStack(modules[(i + 1) % 3])),
                        "Padding or cargo nesting was usable");
                menu.setCarried(new ItemStack(Items.STONE));
                menu.clicked(CAPACITIES[i], 0, ClickType.PICKUP, owner);
                helper.assertTrue(padding.getItem().isEmpty() && menu.getCarried().is(Items.STONE),
                        "A server click put an item in a padded slot");
                menu.setCarried(ItemStack.EMPTY);
            }

            CompoundTag saved = mob.saveWithoutId(new CompoundTag());
            Caterpillar replica = Foom.CATERPILLAR.get().create(helper.getLevel());
            var changes = mob.getEntityData().packDirty();
            helper.assertTrue(replica != null && changes != null, "Could not sync module types");
            replica.getEntityData().assignValues(changes);
            for (int i = 0; i < modules.length; i++) {
                helper.assertTrue(replica.getCargoModuleType(i) == Type.values()[i], "Incorrect type after sync");
            }
            mob.load(saved);
            for (int i = 0; i < modules.length; i++) {
                approach(owner, parts[i]);
                helper.assertTrue(!beforeLoad[i].stillValid(owner), "Reload left a stale cargo view open");
                assertStack(helper, open(helper, owner, parts[i], CAPACITIES[i]).getSlot(CAPACITIES[i] - 1).getItem(),
                        LOADS[i], 7 + i);
            }

            approach(owner, parts[1]);
            CargoMenu removedMenu = open(helper, owner, parts[1], 16);
            owner.setShiftKeyDown(true);
            owner.interactOn(parts[1], MAIN_HAND);
            helper.assertTrue(mob.getCargoModuleType(1) == null && mob.getCargoModuleType(0) == Type.WOOD
                    && mob.getCargoModuleType(2) == Type.DIAMOND && mob.isSaddled() && !removedMenu.stillValid(owner),
                    "Removing one module removed another module or the saddle");
            ItemStack packed = owner.getItemInHand(MAIN_HAND);
            assertPacked(helper, packed, Foom.IRON_CARGO_MODULE.get(), 15, Items.GOLD_INGOT, 8);
            owner.interactOn(parts[1], MAIN_HAND);
            helper.assertTrue(packed.getCount() == 1 && removedMenu.getSlot(15).getItem().getCount() == 8,
                    "Repeated removal changed the detached item");
            helper.succeed();
        });
    }

    @GameTest(template = "caterpillar_check")
    public static void migratesLegacyCargoAndRestoresCargoOnReturnedSegment(GameTestHelper helper) {
        Caterpillar mob = spawn(helper);
        Player owner = player(helper, false);
        mob.tame(owner);
        ItemStack legacy = new ItemStack(Foom.CARGO_MODULE.get());
        var oldContents = net.minecraft.core.NonNullList.withSize(9, ItemStack.EMPTY);
        oldContents.set(8, new ItemStack(Items.COPPER_INGOT, 12));
        legacy.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(oldContents));
        CompoundTag tag = mob.saveWithoutId(new CompoundTag());
        tag.put("CargoModule", legacy.save(helper.getLevel().registryAccess()));
        tag.putInt("MaxSegments", 5);
        tag.putInt("SegmentCount", 5);
        mob.load(tag);

        helper.runAfterDelay(4, () -> {
            Entity first = mob.getParts()[0];
            Entity last = mob.getParts()[4];
            approach(owner, first);
            helper.assertTrue(mob.getCargoModuleType(0) == Type.WOOD, "Legacy cargo did not migrate to the wooden slot");
            assertStack(helper, open(helper, owner, first, 10).getSlot(8).getItem(), Items.COPPER_INGOT, 12);

            approach(owner, last);
            owner.setItemInHand(MAIN_HAND, new ItemStack(Foom.DIAMOND_CARGO_MODULE.get()));
            owner.interactOn(last, MAIN_HAND);
            CargoMenu lastMenu = open(helper, owner, last, 32);
            lastMenu.getSlot(31).set(new ItemStack(Items.EMERALD, 5));
            CompoundTag shortened = mob.saveWithoutId(new CompoundTag());
            shortened.putInt("SegmentCount", 3);
            mob.load(shortened);
            helper.assertTrue(!last.isPickable() && !lastMenu.stillValid(owner)
                    && !last.interact(owner, MAIN_HAND).consumesAction(), "Inactive segment was still accessible");

            CompoundTag regrown = mob.saveWithoutId(new CompoundTag());
            regrown.putInt("SegmentCount", 5);
            mob.load(regrown);
            helper.assertTrue(mob.getCargoModuleType(4) == Type.DIAMOND, "Dormant module was lost");
            assertStack(helper, open(helper, owner, last, 32).getSlot(31).getItem(), Items.EMERALD, 5);
            helper.succeed();
        });
    }

    @GameTest(template = "caterpillar_check")
    public static void fullCreativeInventoryDropsOnePackedModule(GameTestHelper helper) {
        Caterpillar mob = spawn(helper);
        Player owner = player(helper, true);
        Entity segment = mob.getParts()[0];
        mob.tame(owner);
        helper.runAfterDelay(4, () -> {
            approach(owner, segment);
            owner.setItemInHand(MAIN_HAND, new ItemStack(Foom.DIAMOND_CARGO_MODULE.get()));
            owner.interactOn(segment, MAIN_HAND);
            helper.assertTrue(owner.getItemInHand(MAIN_HAND).isEmpty(), "Creative retained a copy of installed module");
            CargoMenu open = open(helper, owner, segment, 32);
            open.getSlot(31).set(new ItemStack(Items.IRON_INGOT, 7));
            for (int slot = 0; slot < 36; slot++) {
                owner.getInventory().setItem(slot, new ItemStack(Items.STONE, 64));
            }
            owner.setShiftKeyDown(true);
            owner.interactOn(segment, InteractionHand.OFF_HAND);
            owner.interactOn(segment, InteractionHand.OFF_HAND);
            helper.assertTrue(mob.getCargoModuleType(0) == null && !open.stillValid(owner), "Removed cargo stayed available");
            var drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, owner.getBoundingBox().inflate(1),
                    entity -> entity.getItem().is(Foom.DIAMOND_CARGO_MODULE.get()));
            helper.assertTrue(drops.size() == 1, "Full inventory did not result in exactly one packed drop");
            assertPacked(helper, drops.getFirst().getItem(), Foom.DIAMOND_CARGO_MODULE.get(), 31, Items.IRON_INGOT, 7);
            helper.succeed();
        });
    }

    private static CargoMenu open(GameTestHelper helper, Player player, Entity part, int capacity) {
        helper.assertTrue(player.interactOn(part, MAIN_HAND).consumesAction()
                && player.containerMenu instanceof CargoMenu, "Owner could not open the clicked module");
        CargoMenu menu = (CargoMenu) player.containerMenu;
        helper.assertTrue(menu.capacity() == capacity && menu.slots.stream().filter(slot -> slot.isActive()).count() == capacity + 36L,
                "The menu had an incorrect number of active slots");
        return menu;
    }

    private static void assertPacked(GameTestHelper helper, ItemStack packed, Item module, int slot, Item load, int count) {
        assertStack(helper, packed, module, 1);
        var contents = packed.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        assertStack(helper, contents.stream().skip(slot).findFirst().orElse(ItemStack.EMPTY), load, count);
        helper.assertTrue(contents.nonEmptyStream().count() == 1, "Packed module held duplicate contents");
    }

    private static void assertStack(GameTestHelper helper, ItemStack stack, Item item, int count) {
        helper.assertTrue(stack.is(item) && stack.getCount() == count, "Unexpected item or count: " + stack);
    }

    private static Caterpillar spawn(GameTestHelper helper) {
        for (int x = 0; x < 10; x++) {
            for (int z = 0; z < 10; z++) {
                helper.setBlock(x, 0, z, Blocks.STONE);
            }
        }
        return helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 7);
    }

    private static void approach(Player player, Entity segment) {
        player.setPos(segment.position().add(1.3, 0, 0));
    }

    private static Player player(GameTestHelper helper, boolean creative) {
        Player player = new Player(helper.getLevel(), BlockPos.ZERO, 0.0F,
                new GameProfile(UUID.randomUUID(), "cargo-test-player")) {
            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return creative;
            }

            @Override
            public OptionalInt openMenu(MenuProvider provider) {
                containerMenu = provider.createMenu(1, getInventory(), this);
                RegistryFriendlyByteBuf data = new RegistryFriendlyByteBuf(Unpooled.buffer(), registryAccess());
                try {
                    provider.writeClientSideData(containerMenu, data);
                    CargoMenu replica = Foom.CARGO_MENU.get().create(1, getInventory(), data);
                    helper.assertTrue(replica.capacity() == ((CargoMenu) containerMenu).capacity()
                            && replica.slots.size() == containerMenu.slots.size(), "Client menu layout mismatched");
                } finally {
                    data.release();
                }
                return OptionalInt.of(1);
            }
        };
        player.getAbilities().instabuild = creative;
        return player;
    }
}
