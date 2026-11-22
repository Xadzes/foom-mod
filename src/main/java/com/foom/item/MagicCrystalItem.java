package com.foom.item;

import net.minecraft.world.item.Item;

public final class MagicCrystalItem extends Item {
    private final int tier;

    public MagicCrystalItem(int tier) {
        super(new Item.Properties());
        this.tier = tier;
    }

    public int tier() {
        return tier;
    }
}
