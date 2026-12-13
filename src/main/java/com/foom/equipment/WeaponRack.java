package com.foom.equipment;

import com.foom.equipment.EquipmentLayout.Point;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

public enum WeaponRack {
    LIGHT(Size.SMALL, null, null),
    TWIN_LIGHT(Size.SMALL, Size.SMALL, null),
    MEDIUM(Size.MEDIUM, null, null),
    MIXED(Size.MEDIUM, Size.SMALL, null),
    TWIN_MEDIUM(Size.MEDIUM, Size.MEDIUM, null),
    HEAVY(null, null, Size.LARGE),
    DEFENSIVE(null, null, Size.SHIELD);

    public enum Size {
        SMALL, MEDIUM, LARGE, SHIELD;

        public boolean accepts(Size size) {
            return this == size || this == MEDIUM && size == SMALL;
        }
    }

    private final Size left, right, center;

    WeaponRack(Size left, Size right, Size center) {
        this.left = left;
        this.right = right;
        this.center = center;
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT) + "_rack";
    }

    public boolean asymmetric() { return left != right; }

    public Size socket(Point point, boolean mirrored) {
        return switch (point) {
            case PORT -> mirrored ? right : left;
            case STARBOARD -> mirrored ? left : right;
            case CENTER -> center;
            default -> null;
        };
    }

    public static WeaponRack of(ItemStack stack) {
        return stack.getItem() instanceof RackItem item ? item.rack : null;
    }

    public static boolean mirrored(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBoolean("foom_mirrored");
    }

    public static void flip(ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            if (tag.getBoolean("foom_mirrored")) tag.remove("foom_mirrored");
            else tag.putBoolean("foom_mirrored", true);
        });
    }

    public static final class RackItem extends Item implements FoomEquipmentItem {
        public final WeaponRack rack;

        public RackItem(WeaponRack rack) {
            super(new Properties().stacksTo(1));
            this.rack = rack;
        }

        @Override public EquipmentLayout.Category equipmentCategory() { return EquipmentLayout.Category.RACK; }
    }
}
