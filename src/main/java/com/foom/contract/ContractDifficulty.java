package com.foom.contract;

public enum ContractDifficulty {
    EASY(200, 600, 15, new Reward(10, 15), new Ambush(0, 0, 0, 0), 0),
    MEDIUM(600, 1500, 25, new Reward(20, 35), new Ambush(12, 1, 3, 2), 15),
    HARD(1500, 3000, 40, new Reward(40, 55), new Ambush(30, 2, 5, 4), 35);

    final int minDistance;
    final int maxDistance;
    final int deliveryMinutes;
    final Reward reward;
    final Ambush ambush;
    final int featherChancePercent;

    ContractDifficulty(int minDistance, int maxDistance, int deliveryMinutes, Reward reward, Ambush ambush,
                       int featherChancePercent) {
        this.minDistance = minDistance;
        this.maxDistance = maxDistance;
        this.deliveryMinutes = deliveryMinutes;
        this.reward = reward;
        this.ambush = ambush;
        this.featherChancePercent = featherChancePercent;
    }

    int rewardAt(double distance) {
        double progress = net.minecraft.util.Mth.clamp((distance - minDistance) / (maxDistance - minDistance), 0, 1);
        return reward.min + (int) Math.round(progress * (reward.max - reward.min));
    }

    public int ambushChance() { return ambush.chancePercent(); }

    int deliveryTicks() {
        return deliveryMinutes * 60 * 20;
    }

    boolean accepts(double distance) {
        return distance >= minDistance && distance <= maxDistance;
    }

    static ContractDifficulty read(String value) {
        for (ContractDifficulty difficulty : values()) {
            if (difficulty.name().equals(value)) {
                return difficulty;
            }
        }
        return null;
    }

    record Reward(int min, int max) {}

    record Ambush(int chancePercent, int minGroupSize, int maxGroupSize, int maxGroups) {}
}
