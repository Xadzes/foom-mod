package com.foom.economy;

import com.foom.Foom;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.foom.menu.TradeMenu;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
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
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.common.util.FakePlayer;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TradeChecks {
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
        var terminal = FoomEconomy.CRYSTAL_TRADE_TERMINAL.get().defaultBlockState();
        level.setBlockAndUpdate(pos, terminal);
        var player = new ShopPlayer(helper);
        player.setPos(Vec3.atBottomCenterOf(pos.north(2)));
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        helper.assertTrue(terminal.useWithoutItem(level, player, hit).consumesAction()
                && player.containerMenu instanceof TradeMenu, "Terminal did not open its own shop");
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
        var inventory = player.getInventory();
        inventory.setItem(0, new ItemStack(FoomEconomy.FOOM_COIN.get(), 64));
        inventory.setItem(1, new ItemStack(FoomEconomy.FOOM_COIN.get(), 36));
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
