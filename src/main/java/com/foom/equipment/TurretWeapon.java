package com.foom.equipment;

import com.foom.Foom;
import com.foom.item.CrystalTurretItem;
import java.util.function.Supplier;
import net.minecraft.world.item.Item;

public enum TurretWeapon {
    CRYSTAL("turret", "ether", 60, 1, 10, () -> Foom.ETHER_BATTERY.get(), 24, 4, 200, 3, 14, 0xFFC05AFF),
    FIRE("fire_turret", "fire", 60, 1, 20, () -> Foom.FIRE_CANISTER.get(), 10, 4, 120, 10, 0, 0xFFFF7137),
    WATER("water_turret", "water", 0, 1, 0, () -> Foom.WATER_CANISTER.get(), 16, 6, 60, 10, 0, 0xFF66F1FF),
    EARTH("earth_turret", "earth", 0, 3, 0, () -> Foom.EARTH_MAGAZINE.get(), 10, 7.5F, 80, 10, 0, 0xFFC9EF55),
    SPUTNIK("sputnik", "ether", WeaponRack.Size.SMALL, () -> Foom.ETHER_BATTERY.get(), 20, 3, 18, 2, 0xFFC05AFF),
    SPEAR("spear", "ether", WeaponRack.Size.LARGE, () -> Foom.ETHER_BATTERY.get(), 32, 16, 115, 10, 0xFFC05AFF),
    SPARK("spark", "fire", WeaponRack.Size.SMALL, () -> Foom.FIRE_CANISTER.get(), 15, 3, 12, 2, 0xFFFF7137),
    VOLCANO("volcano", "fire", WeaponRack.Size.LARGE, () -> Foom.FIRE_CANISTER.get(), 26, 9, 145, 10, 0xFFFF7137),
    HAMMER("hammer", "earth", WeaponRack.Size.SMALL, () -> Foom.EARTH_MAGAZINE.get(), 13, 5, 35, 4, 0xFFFFB347),
    CATACLYSM("cataclysm", "earth", WeaponRack.Size.LARGE, () -> Foom.EARTH_MAGAZINE.get(), 14, 12, 145, 10, 0xFFFFB347),
    DROP("drop", "water", WeaponRack.Size.SMALL, () -> Foom.WATER_CANISTER.get(), 16, 3, 20, 2, 0xFF66F1FF),
    WHIRLPOOL("whirlpool", "water", WeaponRack.Size.LARGE, () -> Foom.WATER_CANISTER.get(), 18, 4, 120, 10, 0xFF66F1FF),
    ICICLE("icicle", "ice", WeaponRack.Size.SMALL, () -> Foom.ICE_MAGAZINE.get(), 18, 4, 22, 3, 0xFFBDEFFF),
    CRYOSTASIS("cryostasis", "ice", WeaponRack.Size.MEDIUM, () -> Foom.ICE_MAGAZINE.get(), 22, 8, 44, 6, 0xFFBDEFFF),
    ABSOLUTE_ZERO("absolute_zero", "ice", WeaponRack.Size.LARGE, () -> Foom.ICE_MAGAZINE.get(), 13, 6, 150, 10, 0xFFBDEFFF),
    DISCHARGE("discharge", "lightning", WeaponRack.Size.SMALL, () -> Foom.LIGHTNING_BATTERY.get(), 16, 5, 25, 3, 0xFFFFDE46),
    CASCADE("cascade", "lightning", WeaponRack.Size.MEDIUM, () -> Foom.LIGHTNING_BATTERY.get(), 18, 6, 55, 6, 0xFFFFDE46),
    THUNDERER("thunderer", "lightning", WeaponRack.Size.LARGE, () -> Foom.LIGHTNING_BATTERY.get(), 26, 14, 135, 10, 0xFFFFDE46),
    PARASITE("parasite", "darkness", WeaponRack.Size.SMALL, () -> Foom.DARKNESS_CHARGE.get(), 16, 3, 45, 4, 0xFFE34781),
    VAMPIRE("vampire", "darkness", WeaponRack.Size.MEDIUM, () -> Foom.DARKNESS_CHARGE.get(), 17, 4, 65, 8, 0xFFE34781),
    DEVOURER("devourer", "darkness", WeaponRack.Size.LARGE, () -> Foom.DARKNESS_CHARGE.get(), 14, 4, 110, 10, 0xFFE34781);

    public static final int CAPACITY = 30;
    public static final int ENERGY_PER_PACK = 10;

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
        return this == EARTH ? 4 * ENERGY_PER_PACK : CAPACITY;
    }

    public Item ammo() {
        return ammo.get();
    }

    private WeaponRack.Size rackSize;

    TurretWeapon(String model, String element, WeaponRack.Size size, Supplier<Item> ammo,
                 int range, float damage, int cooldown, int cost, int glow) {
        this(model, element, switch (model) {
            case "vampire", "whirlpool", "parasite", "volcano", "devourer" -> 40;
            default -> 0;
        }, 1, switch (model) {
            case "vampire", "devourer" -> 10;
            case "volcano", "parasite" -> 20;
            default -> 0;
        }, ammo, range, damage, cooldown, cost, 0, glow);
        this.rackSize = size;
    }

    public boolean additional() { return rackSize != null; }
    public WeaponRack.Size size() { return additional() ? rackSize : WeaponRack.Size.MEDIUM; }
    public String geometry() { return "armament/" + model; }

    public static TurretWeapon of(Item item) {
        return item instanceof CrystalTurretItem turret ? turret.weapon() : null;
    }
}
