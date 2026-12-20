package com.foom.entity;

import com.foom.equipment.TurretWeapon;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class BanditConfig {
    public static final ModConfigSpec SPEC;
    static final ModConfigSpec.IntValue LIMIT;
    static final ModConfigSpec.IntValue INTERVAL;
    static final ModConfigSpec.IntValue CHANCE;
    static final ModConfigSpec.IntValue DENSITY_RADIUS;
    static final ModConfigSpec.IntValue SETTLEMENT_RADIUS;
    static final ModConfigSpec.IntValue LIFETIME;
    static final ModConfigSpec.IntValue PURSUIT;
    static final ModConfigSpec.IntValue ACCOMPANIMENT;
    static final ModConfigSpec.IntValue[] WEAPON_WEIGHTS;
    static final Tier[] TIERS;

    record Tier(ModConfigSpec.IntValue weight, ModConfigSpec.IntValue minimumSegments, ModConfigSpec.IntValue maximumSegments,
                ModConfigSpec.IntValue maximumTurrets, ModConfigSpec.IntValue energy, ModConfigSpec.IntValue equipmentChance,
                ModConfigSpec.IntValue reward, ModConfigSpec.IntValue trophyChance) {}

    static {
        var builder = new ModConfigSpec.Builder();
        LIMIT = builder.defineInRange("maximumActive", 8, 0, 40);
        INTERVAL = builder.defineInRange("spawnIntervalTicks", 400, 40, 12000);
        CHANCE = builder.defineInRange("spawnChancePercent", 45, 0, 100);
        DENSITY_RADIUS = builder.defineInRange("groupSpacingBlocks", 56, 16, 200);
        SETTLEMENT_RADIUS = builder.defineInRange("settlementBufferBlocks", 48, 16, 160);
        LIFETIME = builder.defineInRange("lifetimeTicks", 18000, 200, 72000);
        PURSUIT = builder.defineInRange("pursuitRadiusBlocks", 56, 28, 120);
        ACCOMPANIMENT = builder.defineInRange("chiefEscortChancePercent", 35, 0, 100);
        WEAPON_WEIGHTS = new ModConfigSpec.IntValue[]{
                builder.defineInRange("crystalTurretWeight", 50, 1, 100),
                builder.defineInRange("fireTurretWeight", 25, 1, 100),
                builder.defineInRange("waterTurretWeight", 25, 1, 100),
                builder.defineInRange("earthTurretWeight", 15, 0, 100)
        };
        TIERS = new Tier[]{tier(builder, "weak", 65, 3, 3, 1, 12, 0, 6, 8),
                tier(builder, "veteran", 29, 4, 5, 2, 21, 65, 14, 14),
                tier(builder, "chief", 6, 5, 5, 3, 30, 90, 28, 25)};
        SPEC = builder.build();
    }

    private static Tier tier(ModConfigSpec.Builder builder, String key, int weight, int minimum, int maximum,
                             int turrets, int energy, int equipment, int reward, int trophy) {
        builder.push(key);
        var tier = new Tier(builder.defineInRange("weight", weight, 0, 100),
                builder.defineInRange("minimumSegments", minimum, Caterpillar.MIN_BODY_SEGMENTS, Caterpillar.MAX_BODY_SEGMENTS),
                builder.defineInRange("maximumSegments", maximum, Caterpillar.MIN_BODY_SEGMENTS, Caterpillar.MAX_BODY_SEGMENTS),
                builder.defineInRange("maximumTurrets", turrets, 1, 6),
                builder.defineInRange("energyPerTurret", energy, 10, TurretWeapon.CAPACITY),
                builder.defineInRange("extraEquipmentChancePercent", equipment, 0, 100),
                builder.defineInRange("maximumFumars", reward, 1, 64),
                builder.defineInRange("equipmentTrophyChancePercent", trophy, 0, 100));
        builder.pop();
        return tier;
    }

    static int chooseTier(RandomSource random) {
        int total = TIERS[0].weight.get() + TIERS[1].weight.get() + TIERS[2].weight.get();
        if (total == 0) return -1;
        int roll = random.nextInt(total);
        for (int i = 0; i < TIERS.length; i++) {
            if ((roll -= TIERS[i].weight.get()) < 0) return i;
        }
        throw new IllegalStateException("Invalid bandit tier weights");
    }

    static TurretWeapon chooseWeapon(RandomSource random) {
        int total = 0;
        for (var weight : WEAPON_WEIGHTS) total += weight.get();
        int roll = random.nextInt(total);
        for (var weapon : new TurretWeapon[]{TurretWeapon.CRYSTAL, TurretWeapon.FIRE, TurretWeapon.WATER, TurretWeapon.EARTH}) {
            if ((roll -= WEAPON_WEIGHTS[weapon.ordinal()].get()) < 0) return weapon;
        }
        throw new IllegalStateException("Invalid bandit weapon weights");
    }

    private BanditConfig() {}
}
