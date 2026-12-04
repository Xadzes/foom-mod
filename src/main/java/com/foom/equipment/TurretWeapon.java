package com.foom.equipment;

import com.foom.crystal.CrystalRegistry;
import com.foom.economy.FoomEconomy;
import com.foom.item.CrystalTurretItem;
import java.util.function.Supplier;
import net.minecraft.world.item.Item;

public enum TurretWeapon {
    CRYSTAL("turret", () -> FoomEconomy.FOOM_CRYSTAL.get(), 24, 4, 200, 3, 14, 0xFFC05AFF),
    FIRE("fire_turret", () -> CrystalRegistry.FIRE_CRYSTAL.get(), 10, 4, 120, 10, 0, 0xFFFF7137),
    WATER("water_turret", () -> CrystalRegistry.WATER_CRYSTAL.get(), 16, 6, 60, 10, 0, 0xFF66F1FF),
    EARTH("earth_turret", () -> CrystalRegistry.EARTH_CRYSTAL.get(), 10, 7.5F, 80, 10, 0, 0xFFC9EF55);

    public static final int CAPACITY = 30;
    public static final int ENERGY_PER_CRYSTAL = 10;

    public final String model;
    public final double range;
    public final float damage;
    public final int cooldown;
    public final int cost;
    public final int charge;
    public final int glow;
    private final Supplier<Item> ammo;

    TurretWeapon(String model, Supplier<Item> ammo, double range, float damage, int cooldown, int cost,
                 int charge, int glow) {
        this.model = model;
        this.ammo = ammo;
        this.range = range;
        this.damage = damage;
        this.cooldown = cooldown;
        this.cost = cost;
        this.charge = charge;
        this.glow = glow;
    }

    public int capacity() {
        return this == EARTH ? 4 * ENERGY_PER_CRYSTAL : CAPACITY;
    }

    public Item ammo() {
        return ammo.get();
    }

    public static TurretWeapon of(Item item) {
        return item instanceof CrystalTurretItem turret ? turret.weapon() : null;
    }
}
