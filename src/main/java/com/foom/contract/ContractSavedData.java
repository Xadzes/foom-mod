package com.foom.contract;

import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.slf4j.Logger;

final class ContractSavedData extends SavedData {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Factory<ContractSavedData> FACTORY = new Factory<>(ContractSavedData::new, ContractSavedData::load);

    static final class Progress {
        BlockPos village;
        CargoContract contract;
        long nextSearch;
    }

    final Map<UUID, Progress> players = new HashMap<>();
    final ContractGenerator discovery = new ContractGenerator();

    static ContractSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "foom_contracts");
    }

    boolean begin(UUID player) {
        if (players.putIfAbsent(player, new Progress()) != null) {
            return false;
        }
        setDirty();
        return true;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag entries = new ListTag();
        players.forEach((uuid, progress) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Player", uuid);
            if (progress.village != null) {
                entry.putLong("Village", progress.village.asLong());
            }
            if (progress.contract != null) {
                entry.put("Contract", progress.contract.save());
            }
            entries.add(entry);
        });
        tag.put("Players", entries);
        return tag;
    }

    static ContractSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        ContractSavedData data = new ContractSavedData();
        for (Tag value : tag.getList("Players", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) value;
            if (!entry.hasUUID("Player")) {
                continue;
            }
            UUID owner = entry.getUUID("Player");
            Progress progress = new Progress();
            if (entry.contains("Village", Tag.TAG_LONG)) {
                progress.village = BlockPos.of(entry.getLong("Village"));
            }
            if (entry.contains("Contract", Tag.TAG_COMPOUND)) {
                try {
                    CargoContract contract = CargoContract.load(entry.getCompound("Contract"));
                    if (contract.owner.equals(owner)) {
                        progress.contract = contract;
                    }
                } catch (IllegalArgumentException exception) {
                    LOGGER.warn("Could not read FOOM cargo contract for {}", owner, exception);
                }
            }
            data.players.put(owner, progress);
        }
        return data;
    }
}
