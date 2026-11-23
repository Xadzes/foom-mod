package com.foom.item;

import com.foom.economy.FoomEconomy;
import com.foom.equipment.EquipmentLayout.Category;
import com.foom.equipment.FoomEquipmentItem;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

public final class FoomUpgradeItem extends Item implements FoomEquipmentItem {
    public enum Upgrade {
        TREE_EATER, WATER_WALKERS, FEATHER_GLIDER, LAVA_WALKERS, ICARUS_WINGS;

        private final ResourceLocation itemId = FoomEconomy.id(name().toLowerCase(Locale.ROOT));

        public ResourceLocation itemId() {
            return itemId;
        }
    }

    private final Upgrade upgrade;

    public FoomUpgradeItem(Upgrade upgrade) {
        super(new Properties().stacksTo(1));
        this.upgrade = upgrade;
    }

    public Upgrade upgrade() {
        return upgrade;
    }

    @Override
    public Category equipmentCategory() {
        return Category.UPGRADE;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flags) {
        super.appendHoverText(stack, context, tooltip, flags);
        tooltip.add(Component.translatable(getDescriptionId(stack) + ".tooltip"));
    }
}
