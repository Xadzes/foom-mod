package com.foom.contract;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;

record ContractAmbushState(int travelTicks, double progressBlocks, int spawnedGroups, Set<UUID> activeGroupMembers,
                           long lastCheck, long groupExpires) {
    static final int CHECK_INTERVAL_TICKS = 90 * 20;
    static final int MIN_PROGRESS_BLOCKS = 100;
    static final ContractAmbushState EMPTY = new ContractAmbushState(0, 0, 0, Set.of(), -1, -1);

    ContractAmbushState {
        activeGroupMembers = Set.copyOf(activeGroupMembers);
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("TravelTicks", travelTicks);
        tag.putDouble("ProgressBlocks", progressBlocks);
        tag.putInt("SpawnedGroups", spawnedGroups);
        tag.putLong("LastCheck", lastCheck);
        tag.putLong("GroupExpires", groupExpires);
        int index = 0;
        for (UUID member : activeGroupMembers) {
            tag.putUUID("Member" + index++, member);
        }
        return tag;
    }

    static ContractAmbushState load(CompoundTag tag) {
        Set<UUID> members = new HashSet<>();
        for (int index = 0; index < 5; index++) {
            String key = "Member" + index;
            if (tag.hasUUID(key)) {
                members.add(tag.getUUID(key));
            }
        }
        return new ContractAmbushState(Math.max(0, tag.getInt("TravelTicks")), tag.getDouble("ProgressBlocks"),
                Math.max(0, tag.getInt("SpawnedGroups")), members, tag.getLong("LastCheck"), tag.getLong("GroupExpires"));
    }
}
