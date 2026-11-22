package com.foom.equipment;

import com.foom.equipment.EquipmentLayout.Category;
import com.foom.equipment.EquipmentLayout.Point;
import java.util.Set;
import net.minecraft.world.item.ItemStack;

public interface FoomEquipmentItem {
    Category equipmentCategory();

    default boolean canEquip(ItemStack stack) {
        return true;
    }

    default Set<Point> extraMounts(ItemStack stack) {
        return Set.of();
    }
}
