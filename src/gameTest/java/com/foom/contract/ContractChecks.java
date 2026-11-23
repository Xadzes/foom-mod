package com.foom.contract;

import com.foom.economy.FoomEconomy;

import com.foom.Foom;
import com.foom.contract.CargoContract.Status;
import com.foom.contract.ContractNetwork.Marker;
import com.foom.entity.Caterpillar;
import com.foom.entity.Crystallix;
import com.foom.entity.CrystallixVariant;
import com.google.gson.JsonParser;
import com.foom.menu.CargoMenu;
import com.mojang.authlib.GameProfile;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ClientInformation;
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
import net.minecraft.world.level.block.Blocks;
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
        helper.assertTrue(inventory.countItem(Foom.CATERPILLAR_SPAWN_EGG.get()) == 1
                && inventory.countItem(Items.SADDLE) == 1
                && inventory.countItem(Foom.CONCENTRATED_MAGIC_CRYSTAL.get()) == 6
                && inventory.countItem(Foom.CARGO_MODULE.get()) == 1, "Starter kit contents are incorrect");

        for (int slot = 0; slot < inventory.items.size(); slot++) {
            inventory.setItem(slot, new ItemStack(Items.STONE, 64));
        }
        commands.performPrefixedCommand(operator, "foom kit start");
        var drops = level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(2))
                .stream().map(ItemEntity::getItem).toList();
        helper.assertTrue(drops.size() == 4 && drops.stream().mapToInt(ItemStack::getCount).sum() == 9,
                "An overflowing kit did not drop all its contents");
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
        int[][] expected = {{200, 600, 18_000, 5, 10, 0, 0, 0}, {600, 1500, 30_000, 15, 28, 15, 12, 2},
                {1500, 3000, 48_000, 35, 60, 35, 30, 4}};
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

    @GameTest(template = TEMPLATE)
    public static void dailyBoardUsesRealDirectoryAndKeepsAcceptedTermsOnReload(GameTestHelper helper) {
        var data = new ContractSavedData();
        UUID owner = UUID.randomUUID();
        data.begin(owner);
        var progress = data.players.get(owner);
        for (String profession : PROFESSION_IDS) {
            UUID sender = UUID.randomUUID();
            var origin = new ContractVillageDirectory.Resident(sender, BlockPos.ZERO, profession, null);
            helper.assertTrue(ContractGenerator.generateBoard(helper.getLevel(), owner, origin, data.villages, 9).offers().isEmpty(),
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
            var board = ContractGenerator.generateBoard(helper.getLevel(), owner, origin, data.villages, 9);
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
