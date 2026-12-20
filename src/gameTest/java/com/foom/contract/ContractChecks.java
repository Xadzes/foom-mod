package com.foom.contract;

import com.foom.economy.FoomEconomy;
import com.foom.economy.FoomMaster;
import com.foom.crystal.CrystalBeacon;
import com.foom.crystal.CrystalBeaconBlock;
import com.foom.crystal.CrystalNetworkData;
import com.foom.crystal.CrystalRegistry;
import com.foom.world.VillageStationPiece;

import com.foom.Foom;
import com.foom.entity.GameTestPlayers;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import com.foom.contract.CargoContract.Status;
import com.foom.contract.ContractNetwork.Marker;
import com.foom.entity.Caterpillar;
import com.foom.entity.Crystallix;
import com.foom.entity.CrystallixVariant;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Point;
import com.google.gson.JsonParser;
import com.foom.menu.CargoMenu;
import com.mojang.authlib.GameProfile;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.DesertPyramidPiece;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ContractChecks {
    private static final String TEMPLATE = "caterpillar_check";
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    @GameTest(template = TEMPLATE)
    public static void starterKitGivesTheRequestedItems(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "kit-test"));
        player.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(3.5, 1, 3.5)));
        var commands = level.getServer().getCommands();
        var source = player.createCommandSourceStack().withSuppressedOutput();
        commands.performPrefixedCommand(source.withPermission(0), "foom kit start");
        helper.assertTrue(player.getInventory().isEmpty(), "An unprivileged player received the kit");

        var operator = source.withPermission(2);
        commands.performPrefixedCommand(operator, "foom kit start");
        var inventory = player.getInventory();
        helper.assertTrue(inventory.countItem(Foom.CATERPILLAR_SPAWN_EGG.get()) == 0
                && inventory.countItem(Items.SADDLE) == 1
                && inventory.countItem(Foom.SMALL_MAGIC_CRYSTAL.get()) == 6
                && inventory.countItem(FoomEconomy.FOOM_CRYSTAL.get()) == 0
                && inventory.countItem(Foom.CARGO_MODULE.get()) == 1, "Starter kit contents are incorrect");

        for (int slot = 0; slot < inventory.items.size(); slot++) {
            inventory.setItem(slot, new ItemStack(Items.STONE, 64));
        }
        commands.performPrefixedCommand(operator, "foom kit start");
        var drops = level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(2))
                .stream().map(ItemEntity::getItem).toList();
        helper.assertTrue(drops.size() == 3 && drops.stream().mapToInt(ItemStack::getCount).sum() == 8,
                "An overflowing kit did not drop all its contents");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void guideBookAndStarterGearAreIssuedOnlyOnce(GameTestHelper helper) {
        var player = new TestPlayer(helper);
        var event = new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(player);
        ContractEvents.login(event);
        ContractEvents.login(event);
        var data = ContractSavedData.get(player.server);
        var inventory = player.getInventory();
        var request = new GuideNetwork.Request(GuideNetwork.Action.CLAIM, null);
        inventory.selected = 1;
        GuideNetwork.handle(player, request);
        helper.assertTrue(inventory.countItem(Foom.FOOM_GUIDE.get()) == 1
                && inventory.countItem(Foom.SMALL_MAGIC_CRYSTAL.get()) == 0,
                "Login duplicated the guide or a player claimed gear without holding it");

        inventory.selected = 0;
        GuideNetwork.handle(player, request);
        GuideNetwork.handle(player, request);
        helper.assertTrue(inventory.countItem(Foom.SMALL_MAGIC_CRYSTAL.get()) == 6
                && inventory.countItem(FoomEconomy.FOOM_CRYSTAL.get()) == 0
                && inventory.countItem(Items.SADDLE) == 1 && inventory.countItem(Foom.CARGO_MODULE.get()) == 1
                && inventory.countItem(Foom.CATERPILLAR_SPAWN_EGG.get()) == 0,
                "The non-operator kit was missing, repeated, or contained the spawn egg");

        var restored = reload(helper, data);
        var flags = restored.players.get(player.getUUID());
        helper.assertTrue(flags.guideGiven && flags.guideKitClaimed && !GuideGear.claimKit(player, restored),
                "Guide or claim state did not survive a save");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void guideOffersRespectReachAndCancellationIsBoundToTheActiveId(GameTestHelper helper) {
        Setup setup = setup(helper);
        var player = setup.player;
        player.setItemInHand(HAND, new ItemStack(Foom.FOOM_GUIDE.get()));
        player.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 1, 1.5)));
        helper.assertTrue(!ContractVillagers.canTalk(player, setup.recipient),
                "Opening from the guide bypassed the sender's reach");
        var progress = setup.progress;
        helper.assertTrue(!ContractVillagers.openFromGuide(player, setup.data, progress),
                "Guide opened a second board while the first contract was active");
        GuideNetwork.handle(player, new GuideNetwork.Request(GuideNetwork.Action.CANCEL_DELIVERY, UUID.randomUUID()));
        helper.assertTrue(progress.contract.active(), "The guide cancelled a different contract");
        GuideNetwork.handle(player, new GuideNetwork.Request(GuideNetwork.Action.CANCEL_DELIVERY, setup.contract.id));
        helper.assertTrue(progress.contract.status == Status.FAILED
                && ContractNetwork.view(progress.contract, false).marker() == Marker.NONE,
                "The guide did not use the ordinary cancellation and cleanup");
        helper.succeed();
    }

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
                    && setup.player.getInventory().countItem(FoomEconomy.FOOM_COIN.get()) == setup.contract.reward
                    && setup.player.getInventory().countItem(Items.EMERALD) == 0
                    && setup.player.getInventory().countItem(FoomEconomy.AETHER_FEATHER.get()) == 0,
                    "An incorrect Foom Coin reward was issued");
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
                    && setup.player.getInventory().countItem(FoomEconomy.FOOM_COIN.get()) == 46
                    && setup.player.getInventory().countItem(FoomEconomy.AETHER_FEATHER.get()) == 1,
                    "Feather reward or persisted payout state is incorrect");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void legacyContractPaysCoinsOnceWhenInventoryIsFull(GameTestHelper helper) {
        Setup setup = setup(helper);
        setup.contract.difficulty = ContractDifficulty.EASY;
        var saved = setup.contract.save();
        saved.putString("Status", Status.OFFERED.name());
        var offer = CargoContract.load(saved);
        helper.assertTrue(offer.reward == ContractDifficulty.EASY.rewardAt(offer.distance()),
                "A saved offer kept the old reward schedule");

        saved.putString("Status", Status.ACTIVE.name());
        var accepted = CargoContract.load(saved);
        helper.assertTrue(accepted.reward == 19, "A previously accepted contract lost its fixed reward");
        accepted.status = Status.COMPLETED;

        var inventory = setup.player.getInventory();
        for (int slot = 0; slot < inventory.items.size(); slot++) {
            inventory.setItem(slot, new ItemStack(Items.STONE, 64));
        }
        inventory.setItem(0, new ItemStack(Items.EMERALD, 5));

        var alreadyPaid = accepted.save();
        alreadyPaid.putBoolean("EmeraldPaid", true);
        var legacyPaid = CargoContract.load(alreadyPaid);
        ContractRewards.pay(setup.player, setup.data, legacyPaid);
        ContractRewards.pay(setup.player, setup.data, accepted);
        ContractRewards.pay(setup.player, setup.data, CargoContract.load(accepted.save()));

        var coins = helper.getLevel().getEntitiesOfClass(ItemEntity.class, setup.player.getBoundingBox().inflate(2),
                entity -> entity.getItem().is(FoomEconomy.FOOM_COIN.get()));
        helper.assertTrue(coins.size() == 1 && coins.getFirst().getItem().getCount() == 19
                && accepted.rewardPaid && accepted.emeraldPaid && legacyPaid.rewardPaid
                && inventory.countItem(Items.EMERALD) == 5,
                "The old payout flag, overflow drop, or existing emeralds were not preserved");
        helper.succeed();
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

    @GameTest(template = TEMPLATE)
    public static void allProfessionsHaveLocalizedCargoForEveryTier(GameTestHelper helper) throws Exception {
        var keys = new HashSet<String>();
        for (String profession : PROFESSION_IDS) {
            helper.assertTrue(ContractCargoCatalog.supports(profession), "Unrecognized profession " + profession);
            for (ContractDifficulty difficulty : ContractDifficulty.values()) {
                List<String> cargo = ContractCargoCatalog.cargo(profession, difficulty);
                helper.assertTrue(cargo.size() == 2 && keys.addAll(cargo), "Wrong cargo pool for " + profession);
            }
        }
        helper.assertTrue(keys.size() == 84, "Cargo IDs collide");
        for (String language : List.of("ru_ru", "en_us")) {
            try (var stream = ContractChecks.class.getResourceAsStream("/assets/foom/lang/" + language + ".json")) {
                helper.assertTrue(stream != null, "Missing language " + language);
                var translations = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
                for (String id : keys) {
                    helper.assertTrue(translations.has("foom.contract.cargo." + id), "Untranslated cargo " + id);
                }
            }
        }
        helper.succeed();
    }

    private static final List<String> PROFESSION_IDS = List.of("minecraft:armorer", "minecraft:toolsmith",
            "minecraft:weaponsmith", "minecraft:cartographer", "minecraft:fisherman", "minecraft:farmer",
            "minecraft:butcher", "minecraft:shepherd", "minecraft:fletcher", "minecraft:leatherworker",
            "minecraft:librarian", "minecraft:cleric", "minecraft:mason", "foom:foom_master");

    @GameTest(template = TEMPLATE)
    public static void difficultyUsesConfiguredTicksAndDistanceRewards(GameTestHelper helper) {
        int[][] expected = {{200, 600, 18_000, 10, 15, 0, 0, 0}, {600, 1500, 30_000, 20, 35, 15, 12, 2},
                {1500, 3000, 48_000, 40, 55, 35, 30, 4}};
        for (ContractDifficulty difficulty : ContractDifficulty.values()) {
            int[] row = expected[difficulty.ordinal()];
            helper.assertTrue(difficulty.minDistance == row[0] && difficulty.maxDistance == row[1]
                    && difficulty.deliveryTicks() == row[2] && difficulty.rewardAt(row[0]) == row[3]
                    && difficulty.rewardAt(row[1]) == row[4] && difficulty.featherChancePercent == row[5]
                    && difficulty.ambush.chancePercent() == row[6] && difficulty.ambush.maxGroups() == row[7],
                    "Incorrect balance for " + difficulty);
            helper.assertTrue(difficulty.rewardAt((row[0] + row[1]) / 2.0) == (row[3] + row[4] + 1) / 2,
                    "Wrong interpolation for " + difficulty);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 140)
    public static void firstVillageOffersDeliveryToAnUnloadedVillage(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        TestPlayer player = new TestPlayer(helper);
        ContractManager.login(player);
        var data = ContractSavedData.get(player.server);
        var progress = data.players.get(player.getUUID());
        Villager sender = villager(helper, 6, VillagerProfession.FARMER);
        setPlayerFacing(helper, player, 2);

        ChunkPos sourceChunk = sender.chunkPosition();
        BlockPos origin = sourceChunk.getMiddleBlockPosition(0);
        var candidate = VillageSearch.candidates(level, origin).stream()
                .filter(route -> {
                    double distance = Math.sqrt(VillageSearch.distanceSquared(origin, route.anchor()));
                    return Arrays.stream(ContractDifficulty.values()).anyMatch(tier -> tier.accepts(distance))
                            && level.getChunkSource().getChunkNow(route.chunk().x, route.chunk().z) == null;
                }).findFirst().orElseThrow();
        Structure village = candidate.villages().getFirst().value();
        installVillageStart(level, level.getChunk(sourceChunk.x, sourceChunk.z), village, sender.blockPosition());
        var destination = level.getChunk(candidate.chunk().x, candidate.chunk().z, ChunkStatus.STRUCTURE_STARTS);
        installVillageStart(level, destination, village, candidate.anchor().atY(sender.getBlockY()));
        helper.assertTrue(ContractVillageDirectory.villageOf(level, sender).equals(origin)
                && level.getChunkSource().getChunkNow(candidate.chunk().x, candidate.chunk().z) == null,
                "The destination must have structure data only");

        Caterpillar mount = helper.spawn(Foom.CATERPILLAR.get(), 3, 1, 6);
        mount.tame(player);
        mount.setNoAi(true);
        helper.assertTrue(mount.equipment().install(player, new Address(0, Point.TOP), new ItemStack(Foom.CARGO_MODULE.get())),
                "Could not prepare the cargo foom");

        ContractVillagers.interact(player, sender.getUUID());
        helper.assertTrue(player.hasMessage("route_searching", 1),
                "Opening the board did not queue a first-village search");
        helper.runAfterDelay(60, () -> {
            var board = data.discovery.board(player, sender, data, progress, null);
            helper.assertTrue(board != null, "The search did not finish");
            var offer = board.offers().stream().filter(job -> job.destination.equals(candidate.anchor()))
                    .findFirst().orElseThrow();
            var registry = CrystalNetworkData.get(level);
            var detected = registry.node(level.dimension(), candidate.anchor());
            var routes = data.discovery.networkRoutes(level, origin);
            helper.assertTrue(detected != null && !detected.activated() && detected.id().equals(offer.villageId)
                    && routes != null && routes.containsValue(candidate.anchor())
                    && routes == data.discovery.networkRoutes(level, origin),
                    "An unloaded village was treated as an activated station or the route was not cached");
            helper.assertTrue(offer.villageDestination && offer.recipient == null && data.villages.save().stream()
                    .map(tag -> (CompoundTag) tag).noneMatch(tag -> tag.getLong("Village") == candidate.anchor().asLong()),
                    "The offer depended on a visited resident");
            helper.assertTrue(level.getChunkSource().getChunkNow(candidate.chunk().x, candidate.chunk().z) == null,
                    "The board loaded a full chunk at the destination");
            ContractVillagers.decide(player, offer.id, true);
            helper.assertTrue(progress.contract == offer && offer.active(), "The first village offer could not be accepted");
            ContractVillagers.decide(player, offer.id, true);
            helper.assertTrue(progress.contract == offer && offer.active(), "Reacceptance replaced the active offer");
            player.setPos(mount.getParts()[0].position().add(1, 0, 0));
            helper.assertTrue(ContractManager.load(player, mount, 0), "Could not load cargo for a village destination");
            helper.assertTrue(!ContractManager.deliver(player, sender, data, progress)
                    && SealedCargo.matches(mount.getContractCargo(0), offer), "The sending village accepted the delivery");
            var saved = CargoContract.load(offer.save());
            helper.assertTrue(saved.villageDestination && saved.recipient == null && saved.berth.equals(offer.berth)
                    && saved.destination.equals(offer.destination), "The pending recipient did not survive a save");
            var view = ContractNetwork.view(saved, false);
            helper.assertTrue(view.marker() == Marker.RECIPIENT && view.villager() == null
                    && view.destination().equals(candidate.anchor()), "The compass lost an unassigned destination");
            helper.succeed();
        });
    }

    private static void installVillageStart(ServerLevel level, ChunkAccess chunk, Structure village, BlockPos center) {
        var piece = new DesertPyramidPiece(RandomSource.create(42), center.getX() - 4, center.getZ() - 4);
        piece.getBoundingBox().move(0, center.getY() - piece.getBoundingBox().minY(), 0);
        var start = new StructureStart(village, chunk.getPos(), 0, new PiecesContainer(List.of(piece)));
        chunk.setStartForStructure(village, start);
        chunk.addReferenceForStructure(village, chunk.getPos().toLong());
        level.onStructureStartsAvailable(chunk);
    }

    @GameTest(template = TEMPLATE)
    public static void dailyBoardUsesRealDirectoryAndKeepsAcceptedTermsOnReload(GameTestHelper helper) {
        var data = new ContractSavedData();
        UUID owner = UUID.randomUUID();
        data.begin(owner);
        var progress = data.players.get(owner);
        for (String profession : PROFESSION_IDS) {
            UUID sender = UUID.randomUUID();
            var origin = new ContractVillageDirectory.Resident(sender, BlockPos.ZERO, profession, null);
            helper.assertTrue(ContractGenerator.generateBoard(helper.getLevel(), owner, origin, data.villages, Map.of(), List.of(), 9).offers().isEmpty(),
                    "Created an offer without a known destination");
        }
        UUID sameProfession = UUID.randomUUID();
        var entries = new ListTag();
        UUID fallback = UUID.randomUUID();
        entries.add(resident(fallback, 300, "minecraft:cleric"));
        entries.add(resident(sameProfession, 460, "minecraft:farmer"));
        entries.add(resident(UUID.randomUUID(), 1100, "minecraft:fisherman"));
        entries.add(resident(UUID.randomUUID(), 2190, "foom:foom_master"));
        entries.add(resident(UUID.randomUUID(), 111, "minecraft:farmer"));
        data.villages.load(entries);
        for (String profession : PROFESSION_IDS) {
            UUID sender = UUID.randomUUID();
            var origin = new ContractVillageDirectory.Resident(sender, BlockPos.ZERO, profession, null);
            var board = ContractGenerator.generateBoard(helper.getLevel(), owner, origin, data.villages, Map.of(), List.of(), 9);
            helper.assertTrue(board.offers().size() == 3 && board.offers().get(0).recipient.equals(
                    profession.equals("minecraft:farmer") ? sameProfession : fallback),
                    "Wrong route count or same-profession priority");
            for (CargoContract offer : board.offers()) {
                helper.assertTrue(offer.senderProfession.equals(profession)
                        && ContractCargoCatalog.cargo(profession, offer.difficulty).contains(offer.cargoId)
                        && offer.difficulty.accepts(offer.distance()), "Unrelated cargo or route picked");
            }
            progress.boards.put(sender, board);
        }
        ContractSavedData restored = reload(helper, data);
        helper.assertTrue(restored.players.get(owner).boards.size() == 14
                && restored.villages.lookup(sameProfession) != null, "Boards or the village index were lost");
        helper.succeed();
    }

    private static CompoundTag resident(UUID id, int x, String profession) {
        var tag = new CompoundTag();
        tag.putUUID("Id", id);
        tag.putLong("Village", new BlockPos(x, 0, 0).asLong());
        tag.putString("Profession", profession);
        return tag;
    }

    @GameTest(template = TEMPLATE)
    public static void offlineDeadlineExpiresLoadedCargoAfterSaveRoundTrip(GameTestHelper helper) {
        Setup setup = setup(helper);
        setup.contract.difficulty = ContractDifficulty.MEDIUM;
        setup.contract.cargoId = "farmer_3";
        setup.contract.senderProfession = "minecraft:farmer";
        setup.contract.acceptedAt = helper.getLevel().getGameTime();
        setup.contract.deadline = setup.contract.acceptedAt + 15;
        helper.runAfterDelay(3, () -> {
            CargoMenu menu = installAndOpen(helper, setup, 0);
            helper.assertTrue(ContractManager.load(setup.player, setup.mount, 0), "Could not load the professional cargo");
            ItemStack manifest = setup.mount.getContractCargo(0).copy();
            manifest.set(DataComponents.CUSTOM_NAME, Component.literal("Renamed cargo"));
            helper.assertTrue(SealedCargo.matches(manifest, setup.contract), "A cosmetic name changed the cargo ID");
            CompoundTag tampered = manifest.get(DataComponents.CUSTOM_DATA).copyTag();
            tampered.putString("CargoId", "farmer_4");
            manifest.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tampered));
            helper.assertTrue(!SealedCargo.matches(manifest, setup.contract), "Tampered cargo was accepted");
            menu.getSlot(0).set(new ItemStack(Items.STONE, 5));
            var restored = reload(helper, setup.data);
            CargoContract resumed = restored.players.get(setup.player.getUUID()).contract;
            helper.assertTrue(resumed.difficulty == ContractDifficulty.MEDIUM && resumed.berth.equals(setup.contract.berth)
                    && resumed.deadline == setup.contract.deadline && resumed.featherChance() == 15,
                    "Difficulty, cargo binding or real deadline changed after reload");
            helper.runAfterDelay(15, () -> {
                restored.expireDue(setup.player.server);
                helper.assertTrue(resumed.status == Status.FAILED && resumed.remaining == 0 && !resumed.rewardPaid
                        && setup.mount.getContractCargo(0).isEmpty() && menu.getSlot(0).getItem().getCount() == 5,
                        "Offline deadline did not invalidate only the sealed cargo");
                helper.succeed();
            });
        });
    }

    @GameTest(template = TEMPLATE)
    public static void ambushCompositionProgressAndPersistence(GameTestHelper helper) {
        RandomSource random = RandomSource.create(4);
        for (ContractDifficulty difficulty : List.of(ContractDifficulty.MEDIUM, ContractDifficulty.HARD)) {
            int min = difficulty == ContractDifficulty.MEDIUM ? 1 : 2;
            int max = difficulty == ContractDifficulty.MEDIUM ? 3 : 5;
            for (int trial = 0; trial < 250; trial++) {
                int size = ContractAmbushes.groupSize(difficulty.ambush, random);
                var variants = Crystallix.packVariants(size, random);
                helper.assertTrue(size >= min && size <= max && variants.size() == size
                        && variants.stream().filter(variant -> variant == CrystallixVariant.RANGED).count() <= 1,
                        "Invalid ambush composition");
            }
        }
        helper.assertTrue(!ContractAmbushes.countsAsTravel(0, 5) && !ContractAmbushes.countsAsTravel(50, 5)
                && !ContractAmbushes.countsAsTravel(2, 50) && ContractAmbushes.countsAsTravel(2, 5),
                "Standing still, discontinuous samples or teleportation counted as travel");
        var state = new ContractAmbushState(1270, -80.5, 2, Set.of(UUID.randomUUID(), UUID.randomUUID()), 100, 9999);
        helper.assertTrue(state.equals(ContractAmbushState.load(state.save())), "An active ambush was corrupted by a reload");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void ambushSurfaceRejectsVillagesRoofLavaAndBuiltFloors(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(4, 4, 4)).atY(level.getMaxBuildHeight() - 12);
        UUID id = UUID.randomUUID();
        var contract = new CargoContract(id, id, id, id, pos.offset(-200, 0, 0), pos.offset(500, 0, 0),
                CargoContract.Goods.WHEAT, "farmer", 10, 15);
        try {
            level.setBlockAndUpdate(pos.below(), Blocks.GRASS_BLOCK.defaultBlockState());
            helper.assertTrue(ContractAmbushes.validSurface(level, pos, contract), "Open natural ground was rejected");
            helper.assertTrue(ContractAmbushes.safe(level, contract.origin, contract)
                    && ContractAmbushes.safe(level, contract.destination, contract), "A village is outside its safety zone");
            level.setBlockAndUpdate(pos.above(4), Blocks.STONE.defaultBlockState());
            helper.assertTrue(!ContractAmbushes.validSurface(level, pos, contract), "A roofed position was accepted");
            level.setBlockAndUpdate(pos.above(4), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(pos, Blocks.LAVA.defaultBlockState());
            helper.assertTrue(!ContractAmbushes.validSurface(level, pos, contract), "Lava was accepted");
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(pos.below(), Blocks.OAK_PLANKS.defaultBlockState());
            helper.assertTrue(!ContractAmbushes.validSurface(level, pos, contract), "A constructed floor was accepted");
        } finally {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(pos.below(), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(pos.above(4), Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void guardianRejectsSealedCargoAndActiveAmbushKeepsItsIdentity(GameTestHelper helper) {
        Setup setup = setup(helper);
        var guardian = helper.spawn(Foom.BONE_GUARDIAN_FOOM.get(), 3, 1, 2);
        guardian.tame(setup.player);
        helper.assertTrue(!guardian.supportsCargo() && !guardian.setContractCargo(0, SealedCargo.seal(setup.contract))
                && ContractManager.slotState(setup.player, guardian, 0) == ContractManager.SLOT_UNAVAILABLE
                && !ContractManager.load(setup.player, guardian, 0), "The Guardian accepted a sealed manifest");
        var enemy = helper.spawn(Foom.CRYSTALLIX.get(), 5, 1, 5);
        long expiry = helper.getLevel().getGameTime() + 100;
        enemy.prepareAmbush(CrystallixVariant.RANGED, setup.contract.id, setup.player.getUUID(),
                setup.mount.getUUID(), expiry);
        setup.contract.ambush = new ContractAmbushState(0, 0, 1, Set.of(enemy.getUUID()), 0, expiry);
        var saved = enemy.saveWithoutId(new CompoundTag());
        var restored = Foom.CRYSTALLIX.get().create(helper.getLevel());
        restored.load(saved);
        helper.assertTrue(restored.belongsToAmbush(setup.contract.id)
                && setup.player.getUUID().equals(restored.ambushOwner()) && restored.getVariant() == CrystallixVariant.RANGED,
                "A saved enemy lost its ambush or role");
        helper.assertTrue(ContractManager.activeAmbush(helper.getLevel(), setup.player.getUUID(), setup.contract.id,
                enemy.getUUID()), "Active encounter not recognized");
        ContractAmbushes.finish(helper.getLevel(), setup.contract);
        helper.assertTrue(enemy.isRemoved() && setup.contract.ambush.activeGroupMembers().isEmpty(),
                "Ending an encounter left a live member or pending state");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void newBoardsAvoidLastThreeDeliveriesAndAllowRepeatsWhenNeeded(GameTestHelper helper) {
        var data = new ContractSavedData();
        UUID owner = UUID.randomUUID();
        UUID stranger = UUID.randomUUID();
        data.begin(owner);
        data.begin(stranger);
        var level = helper.getLevel();
        var anchor = BlockPos.ZERO;
        var origin = new ContractVillageDirectory.Resident(UUID.randomUUID(), anchor, "minecraft:farmer", null);
        var choices = List.of(anchor.offset(240, 0, 0), anchor.offset(320, 0, 0),
                anchor.offset(400, 0, 0), anchor.offset(480, 0, 0));
        var history = data.players.get(owner);
        history.rememberVillage(CrystalNetworkData.nodeId(level.dimension(), anchor.offset(560, 0, 0)));
        for (BlockPos choice : choices.subList(0, 3)) {
            history.rememberVillage(CrystalNetworkData.nodeId(level.dimension(), choice));
        }
        var restored = reload(helper, data);
        var recent = restored.players.get(owner).recentVillages;
        var routes = Map.of(ContractDifficulty.EASY, choices);
        var offer = ContractGenerator.generateBoard(level, owner, origin, data.villages, routes, recent, 0).offers().getFirst();
        var other = ContractGenerator.generateBoard(level, stranger, origin, data.villages, routes,
                restored.players.get(stranger).recentVillages, 0).offers().getFirst();
        var repeat = ContractGenerator.generateBoard(level, owner, origin, data.villages,
                Map.of(ContractDifficulty.EASY, choices.subList(0, 3)), recent, 0).offers().getFirst();
        helper.assertTrue(recent.size() == 3 && offer.destination.equals(choices.getLast())
                && other.destination.equals(choices.getFirst()) && repeat.destination.equals(choices.getFirst()),
                "Route choice did not respect private recent history or the fallback rule");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void activePresentationUsesServerTimeAndClearsOnCompletion(GameTestHelper helper) {
        Setup setup = setup(helper);
        setup.contract.remaining = 897;
        var active = ContractNetwork.view(setup.contract, false);
        helper.assertTrue(active.marker() == Marker.RECIPIENT && active.remaining() == 897
                && active.details().remaining() == 897, "Delivery presentation differs from the server timer");
        setup.contract.status = Status.COMPLETED;
        helper.assertTrue(ContractNetwork.view(setup.contract, false).marker() == Marker.NONE,
                "The delivery marker or HUD survived completion");
        helper.succeed();
    }

    @GameTest(template = "dance_floor", batch = "master_house")
    public static void masterWorkshopKeepsAccessAcrossChunkLimits(GameTestHelper helper) {
        var level = helper.getLevel();
        var floor = helper.absolutePos(new BlockPos(12, 1, 10));
        var house = new VillageStationPiece(floor, floor, "plains");
        var bounds = house.getBoundingBox();
        int split = floor.getX();
        house.place(level, new net.minecraft.world.level.levelgen.structure.BoundingBox(
                bounds.minX(), bounds.minY(), bounds.minZ(), split, bounds.maxY(), bounds.maxZ()));
        helper.assertTrue(level.isEmptyBlock(floor.offset(2, 1, 2)), "Structure crossed the placement limit");
        house.place(level, new net.minecraft.world.level.levelgen.structure.BoundingBox(
                split+1, bounds.minY(), bounds.minZ(), bounds.maxX(), bounds.maxY(), bounds.maxZ()));
        helper.assertTrue(level.getBlockEntity(floor.above()) instanceof CrystalBeacon beacon
                        && level.getBlockState(beacon.workbench()).is(FoomEconomy.CRYSTAL_WORKBENCH.get())
                        && level.getBlockState(floor.offset(-2,1,2)).is(FoomEconomy.CRYSTAL_TRADE_TERMINAL.get())
                        && level.getBlockState(floor.offset(-2,2,2)).is(FoomEconomy.CRYSTAL_TRADE_TERMINAL.get()),
                "Workshop lost equipment across placement boundary");
        for (int y=1;y<=2;y++) {
            helper.assertTrue(level.isEmptyBlock(floor.offset(1,y,0)) && level.isEmptyBlock(floor.offset(1,y,2))
                    && level.getBlockState(floor.offset(1,y,1)).is(Blocks.SPRUCE_DOOR), "Blocked workshop entrance");
        }
        helper.assertTrue(level.getBlockState(floor.offset(-2,1,5)).is(Blocks.CYAN_BED)
                && level.getBlockState(floor.offset(-2,1,4)).is(Blocks.CYAN_BED), "Bedroom incomplete");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void vanillaVillageStartContainsOneNonOverlappingStation(GameTestHelper helper) {
        var level = helper.getLevel();
        var chunkSource = level.getChunkSource();
        var generator = chunkSource.getGenerator();
        var registry = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
        // One extra entrance row. Footings no longer lower the terrain adaptation box.
        for(String style:java.util.List.of("plains","savanna","desert","snowy","taiga")){
            var village = registry.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace("village_"+style));
            var start = village.generate(level.registryAccess(), generator, generator.getBiomeSource(), chunkSource.randomState(),
                    level.getServer().getStructureManager(), 420660L, new ChunkPos(0, 0), 0, level, biome -> true);
            var stations = start.getPieces().stream().filter(VillageStationPiece.class::isInstance).toList();
            helper.assertTrue(start.isValid() && stations.size() == 1, "The jigsaw start lacks exactly one station");
            var box = stations.getFirst().getBoundingBox();
            helper.assertTrue(box.getXSpan() == 9 && box.getZSpan() == 12 && box.getYSpan() == 10 && start.getPieces().stream().noneMatch(piece ->
                            piece != stations.getFirst() && piece.getBoundingBox().intersects(box.minX(), box.minZ(), box.maxX(), box.maxZ())),
                    "Incorrect apron bounds or overlapping station "+style);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 120)
    public static void crystalBeaconRegistersAndKeepsOneWorkingMaster(GameTestHelper helper) {
        var level = helper.getLevel();
        helper.setBlock(6, 1, 6, FoomEconomy.CRYSTAL_WORKBENCH.get());
        for (int x = 2; x <= 6; x++) {
            for (int z = 2; z <= 6; z++) {
                helper.setBlock(x, 0, z, Blocks.STONE);
            }
        }
        BlockPos position = helper.absolutePos(new BlockPos(4, 1, 4));
        helper.assertTrue(CrystalRegistry.BEACON.get().placeAt(level, position, 2), "Station beacon could not be placed");
        BlockPos village = new ChunkPos(position).getMiddleBlockPosition(0);
        CrystalBeacon beacon = (CrystalBeacon) level.getBlockEntity(position);
        beacon.setStation(village, "plains");
        helper.runAfterDelay(30, () -> {
            var registry = CrystalNetworkData.get(level);
            var node = registry.station(level, position);
            helper.assertTrue(node != null && node.activated() && node.village().equals(village),
                    "A generated beacon did not activate the node");
            var reloaded = CrystalNetworkData.load(registry.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
            helper.assertTrue(node.equals(reloaded.station(level, position)), "Node identity did not survive save and load");
            var master = level.getEntity(beacon.masterId());
            helper.assertTrue(master instanceof Villager villager && villager.getVillagerData().getProfession() == FoomMaster.PROFESSION.get()
                    && villager.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.JOB_SITE)
                    .filter(site -> site.pos().equals(beacon.workbench())).isPresent(), "The Master has no station job site");
            var saved = beacon.saveWithoutMetadata(level.registryAccess());
            helper.assertTrue(saved.getBoolean("MasterSpawned"), "Station did not persist its one-time master flag");
            beacon.loadWithComponents(saved, level.registryAccess());
            helper.runAfterDelay(30, () -> {
                helper.assertTrue(level.getEntity(beacon.masterId()) == master, "Reload replaced the original Master");
                var player = new TestPlayer(helper);
                ContractManager.login(player);
                player.setPos(position.getX() + 0.5, position.getY(), position.getZ() - 2.5);
                var progress = ContractSavedData.get(player.server).players.get(player.getUUID());
                helper.assertTrue(CrystalNetwork.station(player, position) != null, "Test player cannot reach the beacon");
                CrystalNetwork.handle(player, new CrystalNetwork.Request(position, CrystalNetwork.Action.REFRESH, null));
                long cooldown = progress.nextCrystalRefresh;
                CrystalNetwork.handle(player, new CrystalNetwork.Request(position, CrystalNetwork.Action.REFRESH, null));
                helper.assertTrue(cooldown > level.getGameTime() && cooldown == progress.nextCrystalRefresh,
                        "Repeated refresh requests bypassed the cooldown");
                var offer = new CargoContract(UUID.randomUUID(), player.getUUID(), master.getUUID(), null,
                        village, village.offset(320, 0, 0), CargoContract.Goods.IRON, "", 10, 7);
                offer.difficulty = ContractDifficulty.EASY;
                offer.villageDestination = true;
                offer.villageId = CrystalNetworkData.nodeId(level.dimension(), offer.destination);
                progress.boards.put(master.getUUID(), new ContractGenerator.Board(ContractGenerator.currentDay(level), List.of(offer)));
                CrystalNetwork.handle(player, new CrystalNetwork.Request(position, CrystalNetwork.Action.CONTRACTS, UUID.randomUUID()));
                helper.assertTrue(progress.stationOffer == null, "An invented route was accepted");
                CrystalNetwork.handle(player, new CrystalNetwork.Request(position, CrystalNetwork.Action.CONTRACTS, offer.villageId));
                helper.assertTrue(offer.id.equals(progress.stationOffer), "A real board route did not acquire station authorization");
                level.destroyBlock(position.above(), false);
                var removed = registry.station(level, position);
                helper.assertTrue(removed == null || !removed.activated(), "Breaking the apex left the station active");
                helper.succeed();
            });
        });
    }

    @GameTest(template = TEMPLATE)
    public static void tallCrystalBeaconPlacementAndDrops(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(4, 1, 4));
        BlockPos top = base.above();
        var player = new TestPlayer(helper);
        player.setPos(Vec3.atBottomCenterOf(base.west(2)));
        var item = CrystalRegistry.BEACON_ITEM.get();
        player.setItemInHand(HAND, new ItemStack(item, 2));
        level.setBlockAndUpdate(base.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(top, Blocks.STONE.defaultBlockState());
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(base), Direction.UP, base.below(), false);
        var use = new UseOnContext(player, HAND, hit);
        helper.assertTrue(!item.useOn(use).consumesAction() && level.getBlockState(base).isAir()
                && level.getBlockState(top).is(Blocks.STONE) && player.getItemInHand(HAND).getCount() == 2,
                "Blocked apex consumed the item or replaced a block");
        level.setBlockAndUpdate(top, Blocks.AIR.defaultBlockState());

        for (BlockPos broken : List.of(base, top)) {
            helper.assertTrue(item.useOn(use).consumesAction(), "Beacon item did not place");
            var upper = level.getBlockState(top);
            helper.assertTrue(upper == CrystalRegistry.BEACON.get().defaultBlockState()
                    .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER)
                    && level.getBlockEntity(base) instanceof CrystalBeacon && level.getBlockEntity(top) == null,
                    "Beacon did not form two halves with a single block entity");
            helper.assertTrue(upper.getCollisionShape(level, top).max(Direction.Axis.Y) == CrystalBeaconBlock.CRYSTAL_TOP - 1,
                    "Upper collision did not reach the apex");

            level.destroyBlock(broken, true);
            helper.assertTrue(level.getBlockState(base).isAir() && level.getBlockState(top).isAir(),
                    "Breaking a half left a dangling part");
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(base).inflate(2), entity -> entity.getItem().is(item));
            helper.assertTrue(drops.stream().mapToInt(drop -> drop.getItem().getCount()).sum() == 1,
                    "Breaking one half must drop one beacon");
            drops.forEach(ItemEntity::discard);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void settlementAnnouncementUsesCurrentNameAndArrivalHysteresis(GameTestHelper helper) {
        var level = helper.getLevel();
        var position = helper.absolutePos(new BlockPos(4, 180, 4));
        var beacon = new CrystalBeacon(position, CrystalRegistry.BEACON.get().defaultBlockState());
        beacon.setStation(position.offset(17, 0, 17), "plains");
        var registry = CrystalNetworkData.get(level);
        registry.activate(level, beacon);
        try {
            var station = registry.station(level, position);
            var player = new TestPlayer(helper);
            var visit = new CrystalStationAnnouncements.Visit();
            var center = net.minecraft.world.phys.Vec3.atCenterOf(position);
            player.setPos(center.add(60.01, 0, 0));
            helper.assertTrue(visit.arrival(player) == null, "Station announced outside 60 blocks");
            registry.rename(station.id(), "Переименованное");
            player.setPos(center.add(60, 0, 0));
            var arrival = visit.arrival(player);
            helper.assertTrue(arrival != null && arrival.number() == station.number()
                    && arrival.name().equals("Переименованное"), "Announcement lost the station number or current name");
            player.setPos(center.add(120, 0, 0));
            visit.arrival(player);
            player.setPos(center);
            helper.assertTrue(visit.arrival(player) == null, "Station announced again after a departure of exactly 120 blocks");
            player.setPos(center.add(120.01, 0, 0));
            visit.arrival(player);
            player.setPos(center);
            helper.assertTrue(visit.arrival(player) != null, "Return after a departure beyond 120 blocks did not announce");
            helper.succeed();
        } finally {
            registry.deactivate(level, position);
        }
    }

    @GameTest(template = TEMPLATE)
    public static void stationDeliveryRejectsOtherNodesAndConsumesCargoOnce(GameTestHelper helper) {
        Setup setup = setup(helper);
        var level = helper.getLevel();
        setup.recipient.discard();
        setup.progress.contract = setup.contract;
        setup.contract.status = Status.ACTIVE;
        setup.contract.difficulty = ContractDifficulty.EASY;
        setup.contract.cargoId = "farmer_1";
        setup.contract.senderProfession = "minecraft:farmer";
        setup.contract.villageDestination = true;
        setup.contract.villageId = CrystalNetworkData.nodeId(level.dimension(), setup.contract.destination);
        setup.contract.villageDimension = level.dimension().location();
        helper.runAfterDelay(3, () -> {
            installAndOpen(helper, setup, 0);
            helper.assertTrue(ContractManager.load(setup.player, setup.mount, 0), "Could not load the shipment");
            var station = new CrystalNetworkData.Node(setup.contract.villageId, 1, level.dimension(),
                    setup.contract.destination, setup.mount.blockPosition(), "plains", 0);
            var wrong = new CrystalNetworkData.Node(UUID.randomUUID(), 2, level.dimension(),
                    station.village(), station.beacon(), "plains", 0);
            helper.assertTrue(!ContractManager.deliverAtStation(setup.player, wrong, setup.data, setup.progress)
                    && SealedCargo.matches(setup.mount.getContractCargo(0), setup.contract), "A different node took the shipment");
            helper.assertTrue(ContractManager.deliverAtStation(setup.player, station, setup.data, setup.progress)
                    && !ContractManager.deliverAtStation(setup.player, station, setup.data, setup.progress)
                    && setup.player.getInventory().countItem(FoomEconomy.FOOM_COIN.get()) == setup.contract.reward,
                    "Station delivery did not pay exactly once");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 160)
    public static void recipientApproachesOnlyTheCourierAndYieldsToDanger(GameTestHelper helper) {
        var recipient = villager(helper, 6, VillagerProfession.FARMER);
        var owner = GameTestPlayers.join(helper, net.minecraft.world.level.GameType.SURVIVAL);
        var stranger = GameTestPlayers.join(helper, net.minecraft.world.level.GameType.SURVIVAL);
        var data = ContractSavedData.get(owner.server);
        var progress = data.players.get(owner.getUUID());
        var contract = createContract(owner, recipient);
        progress.contract = contract;
        ContractManager.accept(data, contract);
        var mount = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 7);
        mount.tame(owner);
        mount.setNoAi(true);
        var approach = data.approach;
        var target = helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 1, 4.5));
        recipient.setNoAi(false);
        owner.setPos(target);
        var address = new Address(0, Point.TOP);
        helper.assertTrue(mount.equipment().install(owner, address, new ItemStack(Foom.CARGO_MODULE.get())),
                "Could not install the cargo module");
        contract.berth = new CargoContract.Berth(mount.getUUID(), helper.getLevel().dimension().location(), 0);
        approach.tick(owner, contract);
        helper.assertTrue(!approach.assigned(contract, recipient), "Recipient followed before cargo was loaded");
        helper.assertTrue(mount.setContractCargo(0, SealedCargo.seal(contract)), "Could not load cargo");
        stranger.setPos(recipient.position().add(0, 0, 4));
        approach.tick(stranger, contract);
        helper.assertTrue(!approach.assigned(contract, recipient), "Recipient followed another player");
        approach.tick(owner, contract);
        helper.assertTrue(approach.assigned(contract, recipient), "Recipient did not select the courier");
        helper.assertTrue(recipient.getBrain().getMemory(MemoryModuleType.WALK_TARGET).orElseThrow().getTarget()
                .currentBlockPosition().equals(owner.blockPosition()), "Wrong walking target");

        var other = villager(helper, 8, VillagerProfession.FARMER);
        helper.assertTrue(!approach.assigned(contract, other), "Unrelated villager followed the courier");
        var initial = recipient.position();
        helper.startSequence().thenWaitUntil(() -> {
            owner.tickCount++;
            approach.tick(owner, contract);
            helper.assertTrue(recipient.distanceToSqr(owner) <= 9 && recipient.position().distanceToSqr(initial) > 1,
                    "Recipient has not walked to within three blocks");
        }).thenExecute(() -> {
            helper.assertTrue(recipient.getNavigation().isDone(), "Recipient kept walking during handoff");
            owner.setItemInHand(HAND, new ItemStack(Items.SADDLE));
            mount.mobInteract(owner, HAND);
            owner.setPos(mount.position());
            helper.assertTrue(owner.startRiding(mount), "Could not mount the courier");
            mount.setPos(recipient.position().add(0, 0, 5));
            owner.tickCount += 10;
            approach.tick(owner, contract);
            // The villager can refresh its brain while walking if its profession changes.
            var memory = recipient.getBrain();
            helper.assertTrue(memory.getMemory(MemoryModuleType.WALK_TARGET)
                    .filter(walk -> walk.getTarget().currentBlockPosition().equals(mount.blockPosition())).isPresent(),
                    "Mounted route did not target the foom");

            var threat = EntityType.ZOMBIE.create(helper.getLevel());
            memory.setMemory(MemoryModuleType.NEAREST_HOSTILE, threat);
            var flee = new WalkTarget(recipient.blockPosition().west(5), 1.0F, 0);
            memory.setMemory(MemoryModuleType.WALK_TARGET, flee);
            approach.tick(owner, contract);
            helper.assertTrue(memory.getMemory(MemoryModuleType.WALK_TARGET).orElse(null) == flee, "Recipient lost its escape route");
            memory.eraseMemory(MemoryModuleType.NEAREST_HOSTILE);

            mount.setPos(recipient.position().add(26, 0, 0));
            owner.setPos(mount.position());
            approach.tick(owner, contract);
            helper.assertTrue(!approach.assigned(contract, recipient), "Recipient followed past 25 blocks");
            mount.setPos(recipient.position().add(3, 0, 0));
            owner.setPos(mount.position());
            owner.tickCount += 10 - owner.tickCount % 10;
            approach.tick(owner, contract);
            helper.assertTrue(approach.assigned(contract, recipient)
                    && ContractManager.deliver(owner, recipient, data, progress)
                    && !approach.assigned(contract, recipient), "Delivery did not end the approach");
            owner.stopRiding();
            owner.server.getPlayerList().remove(owner);
            owner.server.getPlayerList().remove(stranger);
        }).thenSucceed();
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

    private static CargoContract createContract(ServerPlayer player, Villager recipient) {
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
