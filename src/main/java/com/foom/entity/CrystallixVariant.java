package com.foom.entity;

public enum CrystallixVariant {
    MELEE(14.0, 2.25),
    RANGED(10.0, 1.5);

    // Vanilla player walking speed on land, before sprinting or status effects.
    private static final double PLAYER_WALK_SPEED = 0.1F;
    private final double maxHealth;
    private final double walkMultiplier;

    CrystallixVariant(double maxHealth, double walkMultiplier) {
        this.maxHealth = maxHealth;
        this.walkMultiplier = walkMultiplier;
    }

    double maxHealth() {
        return maxHealth;
    }

    double movementSpeed() {
        return PLAYER_WALK_SPEED * walkMultiplier;
    }

    String id() {
        return this == RANGED ? "ranged" : "melee";
    }

    static CrystallixVariant byId(String id) {
        return "ranged".equals(id) ? RANGED : MELEE;
    }
}
