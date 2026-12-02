package com.foom.item;

import com.foom.equipment.EquipmentLayout.Category;
import com.foom.equipment.FoomEquipmentItem;
import com.foom.equipment.TurretWeapon;
import com.foom.client.TurretItemRenderer;
import java.util.function.Consumer;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

public final class CrystalTurretItem extends Item implements FoomEquipmentItem {
    private final TurretWeapon weapon;

    public CrystalTurretItem(TurretWeapon weapon) {
        super(new Properties().stacksTo(1));
        this.weapon = weapon;
    }

    public TurretWeapon weapon() {
        return weapon;
    }

    @Override
    public Category equipmentCategory() {
        return Category.WEAPON;
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return TurretItemRenderer.instance();
            }
        });
    }
}
