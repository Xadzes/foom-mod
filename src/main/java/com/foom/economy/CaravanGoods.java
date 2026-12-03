package com.foom.economy;

import com.foom.economy.TradeCatalog.Offer;
import com.google.gson.Gson;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

public final class CaravanGoods {
    static final ResourceLocation FILE = FoomEconomy.id("caravan/settings");
    private static final Gson GSON = new Gson();

    record Product(String item, String category, int price, int weight, int stock, boolean equipment) {}

    public record Settings(int minimumOffers, int maximumOffers, int restockTicks,
                           List<Integer> enchantmentCountWeights, List<Integer> levelWeights, List<Integer> surcharges,
                           Map<String, Integer> maximumLevels, Map<String, Double> multipliers, List<Product> products) {
        static Settings read(com.google.gson.JsonElement json) {
            Settings settings = GSON.fromJson(json, Settings.class);
            if (settings.minimumOffers < 8 || settings.maximumOffers > 16
                    || settings.minimumOffers > settings.maximumOffers || settings.restockTicks < 1
                    || !validWeights(settings.enchantmentCountWeights, 1, 5)
                    || !validWeights(settings.levelWeights, 1, 10)
                    || settings.surcharges.size() != settings.levelWeights.size()
                    || settings.surcharges.stream().anyMatch(price -> price < 0 || price > 10000)
                    || settings.maximumLevels.values().stream().anyMatch(level -> level < 1 || level > settings.levelWeights.size())
                    || settings.multipliers.values().stream().anyMatch(value -> !(value > 0 && value <= 50))) {
                throw new IllegalArgumentException("Invalid caravan settings");
            }
            var items = new HashSet<String>();
            for (Product product : settings.products) {
                ResourceLocation id = ResourceLocation.parse(product.item);
                if (!id.getNamespace().equals("minecraft") || !BuiltInRegistries.ITEM.containsKey(id)
                        || id.getPath().equals("air") || !items.add(product.item)
                        || !product.category.matches("[a-z][a-z0-9_]{0,63}")
                        || product.price < 1 || product.price > 10000 || product.weight < 1 || product.weight > 10000
                        || product.stock < 1 || product.stock > 10000 || product.equipment && product.stock != 1) {
                    throw new IllegalArgumentException("Invalid caravan product " + product.item);
                }
            }
            if (items.size() < settings.maximumOffers) throw new IllegalArgumentException("Too few caravan products");
            return settings;
        }

        private static boolean validWeights(List<Integer> weights, int minimum, int maximum) {
            return weights.size() >= minimum && weights.size() <= maximum
                    && weights.stream().allMatch(weight -> weight > 0 && weight <= 10000);
        }

        int price(int base, List<Map.Entry<String, Integer>> enchantments) {
            int total = base;
            for (var entry : enchantments) {
                total += (int) Math.round(surcharges.get(entry.getValue() - 1) * multipliers.getOrDefault(entry.getKey(), 1.0));
            }
            return total;
        }

        public List<Offer> generate(ServerLevel level, RandomSource random) {
            var pool = new ArrayList<>(products.stream().filter(product ->
                    BuiltInRegistries.ITEM.get(ResourceLocation.parse(product.item)).isEnabled(level.enabledFeatures())).toList());
            int count = Math.min(pool.size(), random.nextIntBetweenInclusive(minimumOffers, maximumOffers));
            var offers = new ArrayList<Offer>(count);
            var enchantments = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).holders()
                    .filter(holder -> holder.key().location().getNamespace().equals("minecraft")).toList();
            for (int index = 0; index < count; index++) {
                Product product = pool.remove(weighted(random, pool.stream().map(Product::weight).toList()));
                ItemStack stack = BuiltInRegistries.ITEM.get(ResourceLocation.parse(product.item)).getDefaultInstance();
                var applied = new ArrayList<Map.Entry<String, Integer>>();
                if (product.equipment) enchant(stack, enchantments, applied, random);
                int stock = product.equipment ? 1 : random.nextIntBetweenInclusive(1, product.stock);
                offers.add(new Offer(FoomEconomy.id("caravan/" + index), stack, price(product.price, applied),
                        product.category, stock));
            }
            return Collections.unmodifiableList(offers);
        }

        private void enchant(ItemStack stack, List<Holder.Reference<Enchantment>> enchantments,
                             List<Map.Entry<String, Integer>> applied, RandomSource random) {
            int count = weighted(random, enchantmentCountWeights);
            if (count == 0) return;
            var choices = new ArrayList<>(enchantments.stream().filter(holder -> holder.value().isSupportedItem(stack)).toList());
            EnchantmentHelper.updateEnchantments(stack, mutable -> {
                for (int i = 0; i < count && !choices.isEmpty(); i++) {
                    var holder = choices.remove(weighted(random, choices.stream().map(candidate -> candidate.value().getWeight()).toList()));
                    String id = holder.key().location().toString();
                    int max = Math.min(levelWeights.size(), maximumLevels.getOrDefault(id, holder.value().getMaxLevel()));
                    int rank = weighted(random, levelWeights.subList(0, max)) + 1;
                    mutable.set(holder, rank);
                    applied.add(Map.entry(id, rank));
                    choices.removeIf(other -> !Enchantment.areCompatible(holder, other));
                }
            });
        }
    }

    static Settings load(com.google.gson.JsonElement json) {
        if (json == null) return null;
        try {
            return Settings.read(json);
        } catch (RuntimeException exception) {
            LogUtils.getLogger().warn("Invalid caravan trade configuration", exception);
            return null;
        }
    }

    private static int weighted(RandomSource random, List<Integer> weights) {
        int roll = random.nextInt(weights.stream().mapToInt(Integer::intValue).sum());
        int index = 0;
        while ((roll -= weights.get(index)) >= 0) index++;
        return index;
    }

    private CaravanGoods() {}
}
