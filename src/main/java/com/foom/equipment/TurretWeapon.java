package com.foom.equipment;

import com.foom.crystal.CrystalRegistry;
import com.foom.economy.FoomEconomy;
import com.foom.item.CrystalTurretItem;
import java.util.function.Supplier;
import net.minecraft.world.item.Item;

public enum TurretWeapon {
    CRYSTAL("turret", "ether", 60, 1, 10, () -> FoomEconomy.FOOM_CRYSTAL.get(), 24, 4, 200, 3, 14, 0xFFC05AFF),
    FIRE("fire_turret", "fire", 60, 1, 20, () -> CrystalRegistry.FIRE_CRYSTAL.get(), 10, 4, 120, 10, 0, 0xFFFF7137),
    WATER("water_turret", "water", 0, 1, 0, () -> CrystalRegistry.WATER_CRYSTAL.get(), 16, 6, 60, 10, 0, 0xFF66F1FF),
    EARTH("earth_turret", "earth", 0, 3, 0, () -> CrystalRegistry.EARTH_CRYSTAL.get(), 10, 7.5F, 80, 10, 0, 0xFFC9EF55);

    public static final int CAPACITY = 30;
    public static final int ENERGY_PER_CRYSTAL = 10;

    public final String model;
    public final String element;
    public final int durationTicks, volleys, damageInterval;
    public final double range;
    public final float damage;
    public final int cooldown;
    public final int cost;
    public final int charge;
    public final int glow;
    private final Supplier<Item> ammo;

    TurretWeapon(String model, String element, int durationTicks, int volleys, int damageInterval, Supplier<Item> ammo, double range, float damage, int cooldown, int cost,
                 int charge, int glow) {
        this.model = model;
        this.element = element;
        this.durationTicks = durationTicks;
        this.volleys = volleys;
        this.damageInterval = damageInterval;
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

    public WeaponRack.Size size() { return WeaponRack.Size.MEDIUM; }

    public static TurretWeapon of(Item item) {
        return item instanceof CrystalTurretItem turret ? turret.weapon() : null;
    }
}
