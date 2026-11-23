package com.foom.contract;

enum ContractDifficulty {
    EASY(200, 600, 15, new Reward(4, 0.01, 5, 10), new Ambush(0, 0, 0, 0), 0),
    MEDIUM(600, 1500, 25, new Reward(9, 0.014, 15, 28), new Ambush(12, 1, 3, 2), 15),
    HARD(1500, 3000, 40, new Reward(18, 0.016, 35, 60), new Ambush(30, 2, 5, 4), 35);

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

    record Reward(int base, double distanceMultiplier, int min, int max) {}

    record Ambush(int chancePercent, int minGroupSize, int maxGroupSize, int maxGroups) {}
}