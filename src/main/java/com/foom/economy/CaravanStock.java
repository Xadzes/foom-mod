package com.foom.economy;

import com.foom.economy.TradeCatalog.Offer;
import com.foom.economy.TradePurchase.Result;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class CaravanStock {
    private final Map<ResourceLocation, Offer> offers = new LinkedHashMap<>();

    public void replace(Collection<Offer> assortment) {
        offers.clear();
        for (Offer offer : assortment) offers.put(offer.id(), offer);
    }

    public Collection<Offer> offers() { return offers.values(); }

    public Result buy(Inventory inventory, ResourceLocation id) {
        Offer offer = offers.get(id);
        if (offer == null || offer.stock() <= 0
                || !offer.result().getItem().isEnabled(inventory.player.level().enabledFeatures())) return Result.UNAVAILABLE;
        Result result = TradePurchase.buy(inventory, offer);
        if (result == Result.SUCCESS) {
            offers.put(id, new Offer(id, offer.result(), offer.price(), offer.category(), offer.stock() - 1));
        }
        return result;
    }

    public ListTag save(HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Offer offer : offers.values()) {
            CompoundTag tag = new CompoundTag();
            tag.putString("Id", offer.id().toString());
            tag.put("Item", offer.result().save(registries));
            tag.putInt("Price", offer.price());
            tag.putInt("Stock", offer.stock());
            tag.putString("Category", offer.category());
            list.add(tag);
        }
        return list;
    }

    public void load(ListTag list, HolderLookup.Provider registries) {
        offers.clear();
        for (Tag element : list) {
            CompoundTag tag = (CompoundTag) element;
            ResourceLocation id = ResourceLocation.tryParse(tag.getString("Id"));
            ItemStack item = ItemStack.parseOptional(registries, tag.getCompound("Item"));
            int price = tag.getInt("Price");
            int stock = tag.getInt("Stock");
            String category = tag.getString("Category");
            if (id != null && !item.isEmpty() && price > 0 && stock >= 0 && category.matches("[a-z][a-z0-9_]{0,63}")) {
                offers.put(id, new Offer(id, item, price, category, stock));
            }
        }
    }
}
