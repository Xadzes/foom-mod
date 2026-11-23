package com.foom.contract;

import java.util.Set;
import java.util.UUID;

record ContractAmbushState(int travelTicks, double progressBlocks, int spawnedGroups, Set<UUID> activeGroupMembers) {
    static final int CHECK_INTERVAL_TICKS = 90 * 20;
    static final int MIN_PROGRESS_BLOCKS = 100;

    ContractAmbushState {
        activeGroupMembers = Set.copyOf(activeGroupMembers);
    }
}