package com.foom.economy;

import com.foom.Foom;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.foom.menu.TradeMenu;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.common.util.FakePlayer;

@GameTestHolder("foom_roads")
@PrefixGameTestTemplate(false)
public final class TradeChecks {
    @GameTest(template = "caterpillar_check")
    public static void bothCatalogsArePresentWithoutManualReload(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        for (var shop : TradeCatalog.Shop.values()) {
            var offers = TradeCatalog.offers(server, shop);
            helper.assertTrue(!offers.isEmpty() && offers.values().stream().allMatch(o -> o.price() > 0
                    && !o.result().isEmpty()), shop + " " + TradeCatalog.diagnostics(server, shop));
        }
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void oldMasterOpensCoinShopAndRejectsDuplicateOrClosedRequests(GameTestHelper helper) {
        var level = helper.getLevel();
        var legacy = EntityType.VILLAGER.create(level);
        legacy.setVillagerData(legacy.getVillagerData().setProfession(FoomMaster.PROFESSION.get()).setLevel(3));
        legacy.setVillagerXp(25);
        legacy.getOffers().add(new MerchantOffer(new ItemCost(Items.EMERALD, 2),
                new ItemStack(FoomEconomy.FOOM_CRYSTAL.get()), 8, 2, 0.05F));
        var master = helper.spawn(EntityType.VILLAGER, 4, 1, 4);
        master.load(legacy.saveWithoutId(new CompoundTag()));
        master.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(4.5, 1, 4.5)));
        master.setNoAi(true);
        var player = new ShopPlayer(helper);
        player.setPos(master.position().add(0, 0, -2));
        var savedCoin = new CompoundTag();
        savedCoin.putByte("Slot", (byte) 0);
        savedCoin.putString("id", "foom:foom_coin");
        savedCoin.putInt("count", 64);
        var oldInventory = new ListTag();
        oldInventory.add(savedCoin);
        player.getInventory().load(oldInventory);
        helper.assertTrue(player.getInventory().getItem(0).is(FoomEconomy.FOOM_COIN.get())
                && TradePurchase.balance(player.getInventory()) == 64, "Existing currency did not load at its saved value");
        helper.assertTrue(master.getOffers().size() == 1, "The fixture lost its old emerald offer");
        player.interactOn(master, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.containerMenu instanceof TradeMenu && master.getOffers().isEmpty()
                && master.getVillagerData().getProfession() == FoomMaster.PROFESSION.get()
                && master.getVillagerData().getLevel() == 3 && master.getVillagerXp() == 25,
                "The old master did not switch menus while retaining profession and XP");
        var market = (TradeMenu) player.containerMenu;
        var id = FoomEconomy.id("master/small_magic_crystal");
        helper.assertTrue(market.purchase(player, UUID.randomUUID(), 1, id) == TradePurchase.Result.UNAVAILABLE,
                "The server accepted a foreign session");
        helper.assertTrue(market.purchase(player, market.session(), 1, id) == TradePurchase.Result.SUCCESS
                && market.balance() == 56 && player.getInventory().countItem(Foom.SMALL_MAGIC_CRYSTAL.get()) == 8,
                "Master purchase did not update inventory and balance");
        helper.assertTrue(market.purchase(player, market.session(), 1, id) == TradePurchase.Result.UNAVAILABLE
                && market.purchase(player, market.session(), 2, id) == TradePurchase.Result.UNAVAILABLE,
                "The shop accepted a replay or same-tick repeat");
        player.setPos(player.position().add(0, 0, -15));
        helper.assertTrue(!market.stillValid(player) && market.purchase(player, market.session(), 3, id)
                == TradePurchase.Result.UNAVAILABLE, "The master accepted an out-of-range purchase");
        player.setPos(master.position().add(0, 0, -2));
        player.containerMenu = player.inventoryMenu;
        helper.assertTrue(market.purchase(player, market.session(), 3, id) == TradePurchase.Result.UNAVAILABLE
                && TradePurchase.balance(player.getInventory()) == 56, "The closed menu accepted a purchase");

        var ordinary = helper.spawn(EntityType.VILLAGER, 6, 1, 4);
        ordinary.setVillagerData(ordinary.getVillagerData().setProfession(VillagerProfession.ARMORER));
        helper.assertTrue(!ordinary.getOffers().isEmpty() && ordinary.getOffers().stream()
                .allMatch(offer -> offer.getBaseCostA().is(Items.EMERALD) || offer.getResult().is(Items.EMERALD)),
                "Vanilla villager trades changed");
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void terminalSellsBooksAndRejectsRemovedBlock(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new net.minecraft.core.BlockPos(4, 1, 4));
        var terminal = FoomEconomy.CRYSTAL_TRADE_TERMINAL.get();
        terminal.placeAt(level, pos, Direction.NORTH, 3);
        var player = new ShopPlayer(helper);
        player.setPos(Vec3.atBottomCenterOf(pos.north(2)));
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        helper.assertTrue(level.getBlockState(pos).useWithoutItem(level, player, hit).consumesAction()
                && player.containerMenu instanceof TradeMenu, "Terminal did not open its own shop");
        var lowerMenu = (TradeMenu) player.containerMenu;
        var inventory = player.getInventory();
        inventory.setItem(0, new ItemStack(FoomEconomy.FOOM_COIN.get(), 64));
        inventory.setItem(1, new ItemStack(FoomEconomy.FOOM_COIN.get(), 44));
        helper.assertTrue(lowerMenu.purchase(player, lowerMenu.session(), 1, FoomEconomy.id("market/arrow"))
                == TradePurchase.Result.SUCCESS && lowerMenu.balance() == 100
                && inventory.countItem(Items.ARROW) == 64, "Lower half did not sell arrows");
        player.containerMenu = player.inventoryMenu;
        var upperHit = new BlockHitResult(Vec3.atCenterOf(pos.above()), Direction.NORTH, pos.above(), false);
        helper.assertTrue(level.getBlockState(pos.above()).useWithoutItem(level, player, upperHit).consumesAction()
                && player.containerMenu instanceof TradeMenu, "Upper half did not open the terminal shop");
        var offers = TradeCatalog.offers(level.getServer(), TradeCatalog.Shop.MARKET);
        helper.assertTrue(offers.size() == 22 && level.getRecipeManager().byKey(FoomEconomy.id("crystal_trade_terminal")).isPresent(),
                "Missing vanilla stock or terminal recipe");
        var levels = Map.of("efficiency", 3, "unbreaking", 3, "mending", 1, "fortune", 3, "protection", 4, "sharpness", 5);
        levels.forEach((key, rank) -> {
            var book = offers.get(FoomEconomy.id("market/" + key)).result();
            var enchantments = book.get(DataComponents.STORED_ENCHANTMENTS);
            helper.assertTrue(book.is(Items.ENCHANTED_BOOK) && enchantments != null && enchantments.size() == 1
                    && enchantments.entrySet().stream().anyMatch(entry -> entry.getKey().is(
                            net.minecraft.resources.ResourceLocation.withDefaultNamespace(key)) && entry.getIntValue() == rank),
                    "Wrong stored enchantment in " + key);
        });
        var menu = (TradeMenu) player.containerMenu;
        helper.assertTrue(!lowerMenu.session().equals(menu.session()), "Reopened terminal reused the old session");
        helper.assertTrue(menu.purchase(player, menu.session(), 1, FoomEconomy.id("master/turret_mount"))
                == TradePurchase.Result.UNAVAILABLE, "Terminal accepted the other catalog's ID");
        helper.runAfterDelay(1, () -> {
            var mending = FoomEconomy.id("market/mending");
            helper.assertTrue(menu.purchase(player, menu.session(), 2, mending) == TradePurchase.Result.SUCCESS
                    && menu.balance() == 10 && inventory.countItem(Items.ENCHANTED_BOOK) == 1, "Mending purchase failed");
            var restored = new ShopPlayer(helper).getInventory();
            restored.load(inventory.save(new ListTag()));
            helper.assertTrue(TradePurchase.balance(restored) == 10 && restored.items.stream().anyMatch(stack ->
                    ItemStack.matches(stack, offers.get(mending).result())), "Purchased book or coin balance did not persist");
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            helper.assertTrue(!menu.stillValid(player) && menu.purchase(player, menu.session(), 3, FoomEconomy.id("market/arrow"))
                    == TradePurchase.Result.UNAVAILABLE, "Removed terminal still sold items");
            helper.succeed();
        });
    }

    @GameTest(template = "caterpillar_check")
    public static void stationarySessionRecoversAfterRejectedPurchase(GameTestHelper helper) {
        var player = new ShopPlayer(helper);
        var inventory = player.getInventory();
        var coins = FoomEconomy.FOOM_COIN.get();
        var id = FoomEconomy.id("master/small_magic_crystal");
        var product = Foom.SMALL_MAGIC_CRYSTAL.get();
        var access = new AtomicBoolean(true);
        helper.assertTrue(TradeMenu.open(player, TradeCatalog.Shop.MASTER, buyer -> access.get()),
                "Could not open master session");
        var menu = (TradeMenu) player.containerMenu;
        var session = menu.session();
        helper.assertTrue(TradeCatalog.offers(player.server, TradeCatalog.Shop.MASTER).get(id).stock() == -1,
                "Stationary stock must be unlimited");
        inventory.setItem(0, new ItemStack(coins, 24));
        access.set(false);
        helper.assertTrue(menu.purchase(player, session, 1, id) == TradePurchase.Result.UNAVAILABLE
                && TradePurchase.balance(inventory) == 24 && inventory.countItem(product) == 0,
                "Denied request changed the inventory");
        access.set(true);
        helper.assertTrue(menu.purchase(player, session, 2, id) == TradePurchase.Result.SUCCESS
                && menu.balance() == 16 && inventory.countItem(product) == 8,
                "A temporary access denial stalled the session");
        helper.runAfterDelay(1, () -> helper.assertTrue(menu.purchase(player, session, 2, id)
                == TradePurchase.Result.UNAVAILABLE && menu.purchase(player, session, 3, id)
                == TradePurchase.Result.SUCCESS && menu.balance() == 8 && inventory.countItem(product) == 16,
                "Replay or second purchase changed the expected balance or reward"));
        helper.runAfterDelay(2, () -> {
            inventory.setItem(0, new ItemStack(coins, 7));
            helper.assertTrue(menu.purchase(player, session, 4, id) == TradePurchase.Result.NOT_ENOUGH_COINS
                    && TradePurchase.balance(inventory) == 7 && inventory.countItem(product) == 16,
                    "Insufficient balance changed the inventory");
        });
        helper.runAfterDelay(3, () -> {
            inventory.setItem(0, new ItemStack(coins, 9));
            for (int slot = 1; slot < inventory.items.size(); slot++) {
                inventory.setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
            }
            helper.assertTrue(menu.purchase(player, session, 5, id) == TradePurchase.Result.INVENTORY_FULL
                    && TradePurchase.balance(inventory) == 9 && inventory.countItem(product) == 0,
                    "Full inventory changed the balance or reward");
            helper.succeed();
        });
    }

    @GameTest(template = "caterpillar_check")
    public static void caravanSessionSellsLastItemOnlyOnce(GameTestHelper helper) {
        var player = new ShopPlayer(helper);
        var inventory = player.getInventory();
        inventory.setItem(0, new ItemStack(FoomEconomy.FOOM_COIN.get(), 12));
        var id = FoomEconomy.id("caravan/test_arrow");
        var stock = new CaravanStock();
        stock.replace(java.util.List.of(new TradeCatalog.Offer(id, new ItemStack(Items.ARROW, 2), 5, "supplies", 1)));
        helper.assertTrue(TradeMenu.openCaravan(player, stock, buyer -> true), "Could not open caravan session");
        var menu = (TradeMenu) player.containerMenu;
        helper.assertTrue(menu.purchase(player, menu.session(), 1, id) == TradePurchase.Result.SUCCESS
                && menu.balance() == 7 && inventory.countItem(Items.ARROW) == 2
                && stock.offers().iterator().next().stock() == 0, "Sale did not consume the last unit of stock");
        helper.runAfterDelay(1, () -> {
            helper.assertTrue(menu.purchase(player, menu.session(), 1, id) == TradePurchase.Result.UNAVAILABLE
                    && menu.purchase(player, menu.session(), 2, id) == TradePurchase.Result.UNAVAILABLE
                    && TradePurchase.balance(inventory) == 7 && inventory.countItem(Items.ARROW) == 2,
                    "Replay or exhausted stock changed the inventory");
            helper.succeed();
        });
    }

    @GameTest(template = "caterpillar_check")
    public static void terminalPlacementAndBreakingKeepOneCompleteBlock(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new net.minecraft.core.BlockPos(4, 1, 4));
        var player = new ShopPlayer(helper);
        var item = FoomEconomy.CRYSTAL_TRADE_TERMINAL_ITEM.get();
        player.setPos(Vec3.atBottomCenterOf(pos.west(2)));
        player.setYRot(-90);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, 2));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false);
        var use = new UseOnContext(player, InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(!item.useOn(use).consumesAction() && level.getBlockState(pos).isAir()
                && level.getBlockState(pos.above()).is(Blocks.STONE), "Placement overwrote a blocked upper cell");
        level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());

        for (var broken : new net.minecraft.core.BlockPos[]{pos.above(), pos}) {
            helper.assertTrue(item.useOn(use).consumesAction(), "Terminal item did not place");
            var lower = level.getBlockState(pos);
            var upper = level.getBlockState(pos.above());
            helper.assertTrue(lower.is(FoomEconomy.CRYSTAL_TRADE_TERMINAL.get())
                    && lower.getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.WEST
                    && lower.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
                    && upper == lower.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER)
                    && lower.getLightEmission() == 12 && upper.getLightEmission() == 12,
                    "Terminal has mismatched parts, facing or light");
            var shape = upper.getCollisionShape(level, pos.above());
            helper.assertTrue(!shape.isEmpty() && shape.max(Direction.Axis.Y) == 1
                    && !upper.getShape(level, pos.above()).isEmpty(), "Upper terminal lost collision or selection");

            level.destroyBlock(broken, true);
            helper.assertTrue(level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir(),
                    "Breaking a half left part of the terminal behind");
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2),
                    entity -> entity.getItem().is(item));
            helper.assertTrue(drops.stream().mapToInt(drop -> drop.getItem().getCount()).sum() == 1,
                    "Breaking a half must drop one terminal");
            drops.forEach(ItemEntity::discard);
        }
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void tradeIsAtomicAndUsesMainInventory(GameTestHelper helper) {
        var inventory = helper.makeMockPlayer(GameType.SURVIVAL).getInventory();
        var coin = FoomEconomy.FOOM_COIN.get();
        var offer = new TradeCatalog.Offer(FoomEconomy.id("market/arrow"), new ItemStack(Items.ARROW, 64),
                75, "consumables");
        inventory.setItem(0, new ItemStack(coin, 20));
        inventory.setItem(20, new ItemStack(coin, 64));
        inventory.offhand.set(0, new ItemStack(coin, 64));
        helper.assertTrue(TradePurchase.buy(inventory, offer) == TradePurchase.Result.SUCCESS
                && TradePurchase.balance(inventory) == 9 && inventory.countItem(Items.ARROW) == 64
                && inventory.offhand.get(0).getCount() == 64, "Split payment was incorrect");
        helper.assertTrue(TradePurchase.buy(inventory, offer) == TradePurchase.Result.NOT_ENOUGH_COINS
                && TradePurchase.balance(inventory) == 9 && inventory.countItem(Items.ARROW) == 64,
                "Insufficient balance altered inventory");

        for (int slot = 0; slot < inventory.items.size(); slot++) {
            inventory.setItem(slot, new ItemStack(Items.STONE, 64));
        }
        inventory.setItem(0, new ItemStack(coin, 30));
        inventory.setItem(1, new ItemStack(Items.ARROW, 63));
        offer = new TradeCatalog.Offer(offer.id(), offer.result(), 8, offer.category());
        helper.assertTrue(TradePurchase.buy(inventory, offer) == TradePurchase.Result.INVENTORY_FULL
                && TradePurchase.balance(inventory) == 30 && inventory.countItem(Items.ARROW) == 63,
                "Full inventory received a partial purchase");
        inventory.setItem(0, new ItemStack(coin, 8));
        helper.assertTrue(TradePurchase.buy(inventory, offer) == TradePurchase.Result.SUCCESS
                && TradePurchase.balance(inventory) == 0 && inventory.countItem(Items.ARROW) == 127,
                "Purchase did not reuse the paid coin slot");
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void tradeDecodesRegistryBackedComponents(GameTestHelper helper) {
        var id = FoomEconomy.id("market/efficiency");
        var registries = helper.getLevel().registryAccess();
        var offer = TradeCatalog.parse(registries, id, JsonParser.parseString("""
                {"price":35,"category":"books","result":{"id":"minecraft:enchanted_book",
                    "components":{"minecraft:stored_enchantments":{"levels":{"minecraft:efficiency":3}}}}}
                """));
        var enchantments = offer.result().get(DataComponents.STORED_ENCHANTMENTS);
        helper.assertTrue(offer.id().equals(id) && offer.price() == 35 && offer.result().is(Items.ENCHANTED_BOOK)
                && enchantments != null && enchantments.entrySet().stream().anyMatch(
                        entry -> entry.getKey().is(Enchantments.EFFICIENCY) && entry.getIntValue() == 3),
                "Trade lost its enchantment");
        offer.result().shrink(1);
        helper.assertTrue(offer.result().getCount() == 1, "The catalog stack was mutated");
        helper.assertTrue(TradeCatalog.parse(registries, id, JsonParser.parseString("{\"enabled\":false}")) == null,
                "Disabled offer was still available");
        helper.succeed();
    }

    static final class ShopPlayer extends FakePlayer {
        ShopPlayer(GameTestHelper helper) {
            super(helper.getLevel(), new GameProfile(UUID.randomUUID(), "shop-test"));
        }

        @Override
        public OptionalInt openMenu(MenuProvider provider, Consumer<RegistryFriendlyByteBuf> writer) {
            containerMenu = provider.createMenu(1, getInventory(), this);
            return OptionalInt.of(1);
        }
    }
}
