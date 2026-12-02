package com.foom.item;

import com.foom.economy.FoomEconomy;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;

public final class ElementalArmorItem extends ArmorItem {
    public static final double FIRE_DEFENSE = 7.2;
    public static final double WATER_DEFENSE = 2.5;
    public static final ResourceLocation FIRE_ARMOR_PROTECTION = FoomEconomy.id("fire_armor");
    public static final ResourceLocation WATER_HELMET_PROTECTION = FoomEconomy.id("water_helmet");
    private static final ItemAttributeModifiers FIRE_MODIFIERS = ItemAttributeModifiers.builder()
            .add(Attributes.ARMOR, new AttributeModifier(FIRE_ARMOR_PROTECTION, FIRE_DEFENSE,
                    AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.CHEST)
            .build();
    private static final ItemAttributeModifiers WATER_MODIFIERS = ItemAttributeModifiers.builder()
            .add(Attributes.ARMOR, new AttributeModifier(WATER_HELMET_PROTECTION, WATER_DEFENSE,
                    AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.HEAD)
            .build();

    public ElementalArmorItem(Holder<ArmorMaterial> material, Type type) {
        super(material, type, new Properties().durability(type.getDurability(15)));
    }

    public static ArmorMaterial material(String texture, Type type, int defense) {
        return material(FoomEconomy.id(texture), type, defense);
    }

    public static ArmorMaterial material(ResourceLocation texture, Type type, int defense) {
        var iron = ArmorMaterials.IRON.value();
        return new ArmorMaterial(Map.of(type, defense), iron.enchantmentValue(), iron.equipSound(),
                iron.repairIngredient(), List.of(new ArmorMaterial.Layer(texture)),
                iron.toughness(), iron.knockbackResistance());
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers() {
        return switch (type) {
            case CHESTPLATE -> FIRE_MODIFIERS;
            case HELMET -> WATER_MODIFIERS;
            default -> super.getDefaultAttributeModifiers();
        };
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flags) {
        super.appendHoverText(stack, context, tooltip, flags);
        tooltip.add(Component.translatable(getDescriptionId(stack) + ".tooltip"));
    }
}
