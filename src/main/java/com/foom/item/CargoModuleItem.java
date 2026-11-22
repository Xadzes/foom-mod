package com.foom.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class CargoModuleItem extends Item {
    private final Type type;

    public CargoModuleItem(Type type) {
        super(new Item.Properties().stacksTo(1));
        this.type = type;
    }

    public Type type() {
        return type;
    }

    @Override
    public boolean canFitInsideContainerItems(ItemStack stack) {
        return false;
    }

    public enum Type {
        WOOD(1, 10),
        IRON(2, 16),
        DIAMOND(3, 32);

        private final int id;
        private final int capacity;

        Type(int id, int capacity) {
            this.id = id;
            this.capacity = capacity;
        }

        public int id() {
            return id;
        }

        public int capacity() {
            return capacity;
        }

        public int rows() {
            return (capacity + 8) / 9;
        }

        public static Type byId(int id) {
            return switch (id) {
                case 1 -> WOOD;
                case 2 -> IRON;
                case 3 -> DIAMOND;
                default -> null;
            };
        }
    }
}
