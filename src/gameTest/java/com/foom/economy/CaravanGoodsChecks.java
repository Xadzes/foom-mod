package com.foom.economy;

import com.foom.Foom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CaravanGoodsChecks {
    @GameTest(template = "caterpillar_check")
    public static void caravanGoodsUseCompatibleEnchantmentsAndConfiguredPrices(GameTestHelper helper) {
        var level = helper.getLevel();
        var settings = TradeCatalog.caravanSettings(level.getServer());
        helper.assertTrue(settings != null, "Caravan trade configuration did not load");
        var unbreaking = "minecraft:unbreaking";
        helper.assertTrue(settings.price(10, List.of(Map.entry(unbreaking, 1))) == 15
                && settings.price(100, List.of(Map.entry(unbreaking, 4))) == 150
                && settings.price(135, List.of(Map.entry(unbreaking, 5))) == 210, "Wrong helm price");
        var random = RandomSource.create(88);
        boolean elevated = false;
        for (int attempt = 0; attempt < 160; attempt++) {
            var offers = settings.generate(level, random);
            helper.assertTrue(offers.size() >= 8 && offers.size() <= 16
                    && offers.stream().map(offer -> offer.result().getItem()).distinct().count() == offers.size(),
                    "Invalid caravan assortment size or duplicate products");
            for (var offer : offers) {
                var item = offer.result();
                var enchants = item.get(DataComponents.ENCHANTMENTS);
                if (enchants == null || enchants.isEmpty()) continue;
                helper.assertTrue(offer.stock() == 1 && item.getCount() == 1, "Enchanted equipment must sell singly");
                var entries = new ArrayList<>(enchants.entrySet());
                for (int i = 0; i < entries.size(); i++) {
                    var entry = entries.get(i);
                    helper.assertTrue(entry.getKey().value().isSupportedItem(item), "Unsupported enchantment");
                    if (entry.getIntValue() > entry.getKey().value().getMaxLevel()) {
                        helper.assertTrue(entry.getKey().is(Enchantments.UNBREAKING) && entry.getIntValue() <= 5,
                                "Unexpected enchantment above vanilla cap");
                        elevated = true;
                    }
                    for (int j = i + 1; j < entries.size(); j++) {
                        helper.assertTrue(Enchantment.areCompatible(entry.getKey(), entries.get(j).getKey()),
                                "Mutually exclusive enchantments");
                    }
                }
            }
        }
        helper.assertTrue(elevated, "Seeded assortments never generated a permitted elevated level");
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void finiteCaravanStockPersistsGoodsAndCannotSellTwice(GameTestHelper helper) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var inventory = player.getInventory();
        var registries = helper.getLevel().registryAccess();
        var helmet = new ItemStack(Items.DIAMOND_HELMET);
        var enchantment = registries.registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.UNBREAKING);
        EnchantmentHelper.updateEnchantments(helmet, mutable -> mutable.set(enchantment, 4));
        var id = FoomEconomy.id("caravan/test_helmet");
        var stock = new CaravanStock();
        stock.replace(List.of(new TradeCatalog.Offer(id, helmet, 150, "armor", 1)));
        var restored = new CaravanStock();
        restored.load(stock.save(registries), registries);
        var coins = FoomEconomy.FOOM_COIN.get();
        for (int slot = 0; slot < 3; slot++) inventory.setItem(slot, new ItemStack(coins, 64));
        helper.assertTrue(restored.buy(inventory, id) == TradePurchase.Result.SUCCESS
                && TradePurchase.balance(inventory) == 42
                && inventory.items.stream().anyMatch(stack -> ItemStack.matches(stack, helmet)),
                "Sale lost the purchased enchantment, stack, or price");
        stock.load(restored.save(registries), registries);
        helper.assertTrue(stock.buy(inventory, id) == TradePurchase.Result.UNAVAILABLE
                && TradePurchase.balance(inventory) == 42 && inventory.countItem(Items.DIAMOND_HELMET) == 1,
                "Reopened stock allowed another sale");
        helper.succeed();
    }
}
