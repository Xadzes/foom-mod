package com.foom.contract;

import com.foom.economy.FoomEconomy;

import com.foom.Foom;
import com.foom.contract.CargoContract.Status;
import com.foom.contract.ContractNetwork.Marker;
import com.foom.entity.Caterpillar;
import com.foom.menu.CargoMenu;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ContractChecks {
    private static final String TEMPLATE = "caterpillar_check";
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    @GameTest(template = TEMPLATE)
    public static void introductionAndVillageSurviveReload(GameTestHelper helper) {
        TestPlayer player = new TestPlayer(helper);
        ContractManager.login(player);
        ContractManager.login(player);
        helper.assertTrue(player.hasMessage("quest", 1) && player.hasMessage("welcome", 1),
                "The tutorial was skipped or issued twice");
        ContractSavedData data = ContractSavedData.get(player.server);
        data.players.get(player.getUUID()).village = new BlockPos(-544, 0, 128);
        ContractSavedData reloaded = reload(helper, data);
        helper.assertTrue(!reloaded.begin(player.getUUID()) && reloaded.players.get(player.getUUID()).village
                .equals(new BlockPos(-544, 0, 128)), "The tutorial or starting village was lost");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void professionSelectionAndPersonalMarkers(GameTestHelper helper) {
        TestPlayer player = new TestPlayer(helper);
        Villager sender = villager(helper, 2, VillagerProfession.MASON);
        Villager unsuitable = villager(helper, 3, VillagerProfession.NITWIT);
        BlockPos start = new BlockPos(400, 0, 400);
        BlockPos end = new BlockPos(640, 0, 400);
        helper.assertTrue(ContractGenerator.createOffer(player.getUUID(), sender, start, end,
                List.of(unsuitable), RandomSource.create(1L)) == null, "An unsuitable recipient was assigned");
        Villager recipient = villager(helper, 6, VillagerProfession.LIBRARIAN);
        CargoContract contract = ContractGenerator.createOffer(player.getUUID(), sender, start, end,
                List.of(unsuitable, recipient), RandomSource.create(1L));
        helper.assertTrue(contract != null && contract.goods == CargoContract.Goods.PAPER
                && contract.recipient.equals(recipient.getUUID()) && contract.volume >= 5 && contract.volume <= 30
                && contract.reward == CargoContract.rewardFor(contract.volume, start, end), "Wrong offer for the librarian");
        var offer = ContractNetwork.view(contract, true);
        helper.assertTrue(offer.open() && offer.marker() == Marker.SENDER && offer.villager().equals(sender.getUUID())
                && offer.remaining() == 24_000, "Wrong sender view");
        ContractSavedData data = ContractSavedData.get(player.server);
        helper.assertTrue(ContractManager.accept(data, contract) && !ContractManager.accept(data, contract),
                "A contract could be accepted twice");
        var active = ContractNetwork.view(contract, false);
        recipient.setPos(recipient.position().add(0, 0, 1));
        helper.assertTrue(!active.open() && active.marker() == Marker.RECIPIENT
                && active.villager().equals(recipient.getUUID()), "The recipient marker was not tied to the moving villager");
        contract.status = Status.FAILED;
        helper.assertTrue(ContractNetwork.view(contract, false).marker() == Marker.NONE, "A failed contract still had a marker");
        helper.assertTrue(VillageSearch.distanceSquared(start, end) == 57_600
                && VillageSearch.distanceSquared(start, new BlockPos(416, 160, 400)) == 256,
                "Village range did not use horizontal distance");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void wallAndDistanceBlockVillagerInteraction(GameTestHelper helper) {
        TestPlayer player = new TestPlayer(helper);
        Villager recipient = villager(helper, 6, VillagerProfession.FARMER);
        setPlayerFacing(helper, player, 2);
        helper.assertTrue(ContractVillagers.lookingAt(player, recipient), "A visible villager within five blocks did not work");
        helper.setBlock(4, 2, 4, Blocks.STONE);
        helper.assertTrue(!ContractVillagers.lookingAt(player, recipient), "Interaction passed through a wall");
        helper.setBlock(4, 2, 4, Blocks.AIR);
        setPlayerFacing(helper, player, 0);
        helper.assertTrue(!ContractVillagers.lookingAt(player, recipient), "Interaction exceeded five blocks");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void loadAndDeliverExactlyOnce(GameTestHelper helper) {
        Setup setup = setup(helper);
        TestPlayer stranger = new TestPlayer(helper);
        helper.runAfterDelay(3, () -> {
            CargoMenu second = installAndOpen(helper, setup, 1);
            second.getSlot(0).set(new ItemStack(Items.GOLD_INGOT, 7));
            stranger.setPos(setup.player.position());
            helper.assertTrue(!ContractManager.load(stranger, setup.mount, 1), "A stranger loaded another player's foom");
            setup.mount.tame(stranger);
            helper.assertTrue(!ContractManager.load(setup.player, setup.mount, 1), "The player loaded a stranger's foom");
            setup.mount.tame(setup.player);
            helper.assertTrue(second.clickMenuButton(setup.player, CargoMenu.LOAD_CONTRACT_BUTTON)
                    && !second.clickMenuButton(setup.player, CargoMenu.LOAD_CONTRACT_BUTTON),
                    "The selected cargo menu could not load exactly one shipment");
            helper.assertTrue(setup.contract.berth.segment() == 1
                    && setup.mount.getContractCargo(0).isEmpty()
                    && SealedCargo.matches(setup.mount.getContractCargo(1), setup.contract), "Cargo landed in the wrong berth");
            helper.assertTrue(!second.getSlot(0).mayPlace(SealedCargo.seal(setup.contract)),
                    "Ordinary slots accept a sealed manifest");
            setup.player.setShiftKeyDown(true);
            setup.mount.getParts()[1].interact(setup.player, HAND);
            setup.player.setShiftKeyDown(false);
            helper.assertTrue(!setup.mount.getContractCargo(1).isEmpty() && setup.mount.getCargoModuleType(1) != null,
                    "The occupied module was removed");

            setup.recipient.setPos(setup.mount.position().add(13, 0, 0));
            helper.assertTrue(!ContractManager.deliver(setup.player, setup.recipient, setup.data, setup.progress),
                    "A foom outside delivery range was accepted");
            setup.recipient.setPos(setup.mount.position().add(2, 0, 0));
            setup.mount.setContractCargo(1, new ItemStack(Foom.SEALED_CARGO.get()));
            helper.assertTrue(!ContractManager.deliver(setup.player, setup.recipient, setup.data, setup.progress),
                    "An unsigned cargo item was accepted");
            setup.mount.setContractCargo(1, SealedCargo.seal(setup.contract));
            helper.assertTrue(ContractManager.deliver(setup.player, setup.recipient, setup.data, setup.progress)
                    && !ContractManager.deliver(setup.player, setup.recipient, setup.data, setup.progress),
                    "Delivery failed or was accepted twice");
            helper.assertTrue(setup.contract.rewardPaid && setup.contract.status == Status.COMPLETED
                    && setup.player.getInventory().countItem(Items.EMERALD) == setup.contract.reward
                    && setup.player.getInventory().countItem(FoomEconomy.AETHER_FEATHER.get()) == 0,
                    "An incorrect emerald reward was issued");
            helper.assertTrue(setup.mount.getContractCargo(1).isEmpty() && second.getSlot(0).getItem().getCount() == 7
                    && ContractNetwork.view(setup.contract, false).marker() == Marker.NONE,
                    "Delivery kept the marker or changed ordinary cargo");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void difficultDeliveryPaysAtMostOneFeather(GameTestHelper helper) {
        Setup setup = setup(helper);
        CargoContract hard = new CargoContract(UUID.randomUUID(), setup.player.getUUID(), UUID.randomUUID(),
                setup.recipient.getUUID(), BlockPos.ZERO, new BlockPos(1536, 0, 0),
                CargoContract.Goods.WHEAT, "farmer", 30, 46);
        setup.progress.contract = hard;
        ContractManager.accept(setup.data, hard);
        helper.assertTrue(hard.featherChance() == 35 && setup.contract.featherChance() == 0,
                "Contract difficulty ranges are incorrect");
        helper.runAfterDelay(3, () -> {
            var menu = installAndOpen(helper, setup, 0);
            helper.assertTrue(menu.clickMenuButton(setup.player, CargoMenu.LOAD_CONTRACT_BUTTON), "Could not load hard contract");
            setup.recipient.setPos(setup.mount.position().add(2, 0, 0));
            long seed = 0;
            for (; seed < 1000; seed++) {
                setup.player.getRandom().setSeed(seed);
                if (setup.player.getRandom().nextInt(100) < hard.featherChance()) {
                    break;
                }
            }
            setup.player.getRandom().setSeed(seed);
            helper.assertTrue(ContractManager.deliver(setup.player, setup.recipient, setup.data, setup.progress)
                    && !ContractManager.deliver(setup.player, setup.recipient, setup.data, setup.progress),
                    "Hard contract could not be delivered exactly once");
            var restored = reload(helper, setup.data).players.get(setup.player.getUUID()).contract;
            helper.assertTrue(restored.emeraldPaid && restored.rewardPaid && !restored.featherPending
                    && setup.player.getInventory().countItem(Items.EMERALD) == 46
                    && setup.player.getInventory().countItem(FoomEconomy.AETHER_FEATHER.get()) == 1,
                    "Feather reward or persisted payout state is incorrect");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void guardianCannotTakeContractCargo(GameTestHelper helper) {
        Setup setup = setup(helper);
        var guardian = helper.spawn(Foom.BONE_GUARDIAN_FOOM.get(), 7, 1, 7);
        guardian.setNoAi(true);
        guardian.tame(setup.player);
        setup.player.setPos(guardian.position());
        helper.assertTrue(ContractManager.slotState(setup.player, guardian, 0) == ContractManager.SLOT_UNAVAILABLE
                && !ContractManager.load(setup.player, guardian, 0)
                && !guardian.setContractCargo(0, SealedCargo.seal(setup.contract)),
                "Guardian could load a contract");
        setup.contract.berth = new CargoContract.Berth(guardian.getUUID(), guardian.level().dimension().location(), 0);
        ContractManager.reconcileMount(guardian);
        helper.assertTrue(setup.contract.active() && setup.contract.berth == null,
                "An old guardian berth blocked the active contract");
        helper.runAfterDelay(3, () -> {
            var menu = installAndOpen(helper, setup, 0);
            helper.assertTrue(menu.clickMenuButton(setup.player, CargoMenu.LOAD_CONTRACT_BUTTON)
                    && setup.contract.berth.mount().equals(setup.mount.getUUID()),
                    "An ordinary foom could not load the contract");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void deadlineUsesExactly24000PlayerTicks(GameTestHelper helper) {
        Setup setup = setup(helper);
        helper.runAfterDelay(3, () -> {
            CargoMenu menu = installAndOpen(helper, setup, 0);
            menu.getSlot(0).set(new ItemStack(Items.DIAMOND, 2));
            helper.assertTrue(menu.clickMenuButton(setup.player, CargoMenu.LOAD_CONTRACT_BUTTON), "Could not load test shipment");
            for (int i = 0; i < CargoContract.DELIVERY_TICKS - 1; i++) {
                ContractManager.tickPlayer(setup.player);
            }
            helper.assertTrue(setup.contract.remaining == 1 && setup.contract.active()
                    && setup.player.hasMessage("time_warning", 3), "The timer or warnings fired at the wrong time");
            ContractManager.tickPlayer(setup.player);
            helper.assertTrue(setup.contract.remaining == 0 && setup.contract.status == Status.FAILED
                    && setup.mount.getContractCargo(0).isEmpty() && menu.getSlot(0).getItem().is(Items.DIAMOND)
                    && !setup.contract.rewardPaid, "Expiry did not remove just the contract shipment");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void offlineTimerAndUnloadedCargoSurviveAndExpireSafely(GameTestHelper helper) {
        Setup setup = setup(helper);
        helper.runAfterDelay(3, () -> {
            CargoMenu menu = installAndOpen(helper, setup, 0);
            menu.getSlot(0).set(new ItemStack(Items.COAL, 5));
            helper.assertTrue(menu.clickMenuButton(setup.player, CargoMenu.LOAD_CONTRACT_BUTTON), "Could not load test shipment");
            setup.contract.remaining = 2;
            CompoundTag mountTag = setup.mount.saveWithoutId(new CompoundTag());
            setup.mount.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            helper.runAfterDelay(20, () -> {
                ContractSavedData reloaded = reload(helper, setup.data);
                CargoContract resumed = reloaded.players.get(setup.player.getUUID()).contract;
                helper.assertTrue(resumed.remaining == 2 && resumed.active() && resumed.berth.equals(setup.contract.berth)
                        && resumed.id.equals(setup.contract.id), "The offline countdown or contract changed across a save");
                ContractManager.tickPlayer(setup.player);
                ContractManager.tickPlayer(setup.player);
                Caterpillar restored = Foom.CATERPILLAR.get().create(helper.getLevel());
                helper.assertTrue(restored != null, "Could not restore the foom");
                restored.load(mountTag);
                helper.assertTrue(SealedCargo.matches(restored.getContractCargo(0), setup.contract),
                        "The contract slot was not saved with the entity");
                helper.assertTrue(helper.getLevel().addFreshEntity(restored), "Could not rejoin the unloaded foom");
                helper.assertTrue(restored.getContractCargo(0).isEmpty() && setup.contract.status == Status.FAILED,
                        "The expired shipment survived entity load");
                helper.runAfterDelay(3, () -> {
                    setup.player.setPos(restored.getParts()[0].position());
                    restored.getParts()[0].interact(setup.player, HAND);
                    helper.assertTrue(setup.player.containerMenu.getSlot(0).getItem().getCount() == 5,
                            "Unloading or expiry changed ordinary cargo");
                    helper.succeed();
                });
            });
        });
    }

    @GameTest(template = TEMPLATE)
    public static void lostActorsInvalidateTheContract(GameTestHelper helper) {
        Setup setup = setup(helper);
        helper.runAfterDelay(3, () -> {
            CargoMenu menu = installAndOpen(helper, setup, 0);
            helper.assertTrue(menu.clickMenuButton(setup.player, CargoMenu.LOAD_CONTRACT_BUTTON), "Could not load test shipment");
            setup.recipient.discard();
            helper.assertTrue(setup.contract.status == Status.FAILED && setup.mount.getContractCargo(0).isEmpty(),
                    "Losing the recipient did not invalidate the shipment");
            Villager replacement = villager(helper, 7, VillagerProfession.FARMER);
            setup.progress.contract = createContract(setup.player, replacement);
            ContractManager.accept(setup.data, setup.progress.contract);
            helper.assertTrue(menu.clickMenuButton(setup.player, CargoMenu.LOAD_CONTRACT_BUTTON), "Could not load the next shipment");
            setup.mount.discard();
            helper.assertTrue(setup.progress.contract.status == Status.FAILED && !setup.progress.contract.rewardPaid,
                    "Losing the loaded mount did not fail the contract");
            helper.succeed();
        });
    }

    private static Setup setup(GameTestHelper helper) {
        for (int x = 0; x < 10; x++) {
            for (int z = 0; z < 10; z++) {
                helper.setBlock(x, 0, z, Blocks.STONE);
            }
        }
        TestPlayer player = new TestPlayer(helper);
        ContractManager.login(player);
        ContractSavedData data = ContractSavedData.get(player.server);
        var progress = data.players.get(player.getUUID());
        Villager recipient = villager(helper, 6, VillagerProfession.FARMER);
        CargoContract contract = createContract(player, recipient);
        progress.contract = contract;
        ContractManager.accept(data, contract);
        Caterpillar mount = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 7);
        mount.tame(player);
        mount.setNoAi(true);
        return new Setup(player, data, progress, contract, recipient, mount);
    }

    private static CargoContract createContract(TestPlayer player, Villager recipient) {
        return new CargoContract(UUID.randomUUID(), player.getUUID(), UUID.randomUUID(), recipient.getUUID(),
                BlockPos.ZERO, new BlockPos(480, 0, 0), CargoContract.Goods.WHEAT, "farmer", 12, 19);
    }

    private static CargoMenu installAndOpen(GameTestHelper helper, Setup setup, int index) {
        Entity part = setup.mount.getParts()[index];
        setup.player.setPos(part.position().add(1.2, 0, 0));
        setup.player.setItemInHand(HAND, new ItemStack(Foom.CARGO_MODULE.get()));
        helper.assertTrue(part.interact(setup.player, HAND).consumesAction(), "Could not install module");
        helper.assertTrue(part.interact(setup.player, HAND).consumesAction() && setup.player.containerMenu instanceof CargoMenu,
                "Could not open the installed module");
        return (CargoMenu) setup.player.containerMenu;
    }

    private static Villager villager(GameTestHelper helper, int x, VillagerProfession profession) {
        Villager villager = helper.spawn(EntityType.VILLAGER, x, 1, 4);
        villager.setVillagerData(villager.getVillagerData().setProfession(profession));
        villager.setNoAi(true);
        return villager;
    }

    private static void setPlayerFacing(GameTestHelper helper, TestPlayer player, int x) {
        player.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(x + 0.5, 1, 4.5)));
        player.setYRot(-90);
        player.setXRot(0);
    }

    private static ContractSavedData reload(GameTestHelper helper, ContractSavedData data) {
        return ContractSavedData.load(data.save(new CompoundTag(), helper.getLevel().registryAccess()),
                helper.getLevel().registryAccess());
    }

    private record Setup(TestPlayer player, ContractSavedData data, ContractSavedData.Progress progress,
                         CargoContract contract, Villager recipient, Caterpillar mount) {}

    private static final class TestPlayer extends ServerPlayer {
        private final List<Component> messages = new ArrayList<>();

        TestPlayer(GameTestHelper helper) {
            super(helper.getLevel().getServer(), helper.getLevel(), new GameProfile(UUID.randomUUID(), "contract-test"),
                    ClientInformation.createDefault());
        }

        @Override
        public OptionalInt openMenu(MenuProvider provider) {
            containerMenu = provider.createMenu(1, getInventory(), this);
            return OptionalInt.of(1);
        }

        @Override
        public void sendSystemMessage(Component message) {
            messages.add(message);
        }

        boolean hasMessage(String key, long times) {
            return messages.stream().flatMap(message -> java.util.stream.Stream.concat(
                    java.util.stream.Stream.of(message), message.getSiblings().stream()))
                    .filter(message -> message.getContents() instanceof TranslatableContents translated
                            && translated.getKey().equals("foom.contract." + key)).count() == times;
        }
    }
}
