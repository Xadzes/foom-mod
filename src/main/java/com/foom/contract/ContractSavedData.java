package com.foom.contract;

import com.mojang.logging.LogUtils;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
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
        boolean guideGiven;
        boolean guideKitClaimed;
        BlockPos guideFound;
        BlockPos guideTracked;
        long nextGuideSearch;
        CargoContract contract;
        long nextSearch;
        long nextSurvey;
        long nextCrystalRefresh;
        long stationOfferUntil;
        BlockPos stationOfferBeacon;
        UUID stationOffer;
        long nextCrystalTeleport;
        final Deque<UUID> recentVillages = new ArrayDeque<>(3);

        void rememberVillage(UUID village) {
            recentVillages.addFirst(village);
            if (recentVillages.size() > 3) recentVillages.removeLast();
        }
        final Map<UUID, ContractGenerator.Board> boards = new HashMap<>();
    }

    final Map<UUID, Progress> players = new HashMap<>();
    final ContractGenerator discovery = new ContractGenerator();
    final ContractRecipientApproach approach = new ContractRecipientApproach();
    final Map<UUID, BlockPos> networkWaiting = new HashMap<>();
    final Map<UUID, BlockPos> guideWaiting = new HashMap<>();
    final ContractVillageDirectory villages = new ContractVillageDirectory();
    private final PriorityQueue<Deadline> deadlines = new PriorityQueue<>(Comparator.comparingLong(Deadline::tick));

    private record Deadline(long tick, UUID owner, UUID contract) {}

    void trackDeadline(CargoContract contract) {
        if (contract.status == CargoContract.Status.ACTIVE && contract.deadline >= 0) {
            deadlines.add(new Deadline(contract.deadline, contract.owner, contract.id));
        }
    }

    void expireDue(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        while (!deadlines.isEmpty() && deadlines.peek().tick <= now) {
            Deadline due = deadlines.remove();
            Progress progress = players.get(due.owner);
            if (progress != null && progress.contract != null && progress.contract.id.equals(due.contract)) {
                ContractManager.expire(server, this, progress);
            }
        }
    }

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
            entry.putBoolean("GuideGiven", progress.guideGiven);
            entry.putBoolean("GuideKitClaimed", progress.guideKitClaimed);
            if (progress.guideFound != null) entry.putLong("GuideFound", progress.guideFound.asLong());
            if (progress.guideTracked != null) entry.putLong("GuideTracked", progress.guideTracked.asLong());
            if (progress.village != null) {
                entry.putLong("Village", progress.village.asLong());
            }
            entry.putLong("NextCrystalTeleport", progress.nextCrystalTeleport);
            if (progress.contract != null) {
                entry.put("Contract", progress.contract.save());
            }
            ListTag boards = new ListTag();
            progress.boards.forEach((sender, board) -> {
                CompoundTag saved = new CompoundTag();
                saved.putUUID("Sender", sender);
                saved.putLong("Day", board.day());
                ListTag offers = new ListTag();
                board.offers().forEach(offer -> offers.add(offer.save()));
                saved.put("Offers", offers);
                boards.add(saved);
            });
            entry.put("Boards", boards);
            ListTag recent = new ListTag();
            progress.recentVillages.forEach(village -> recent.add(new net.minecraft.nbt.IntArrayTag(net.minecraft.core.UUIDUtil.uuidToIntArray(village))));
            entry.put("RecentVillages", recent);
            entries.add(entry);
        });
        tag.put("Players", entries);
        tag.put("Villages", villages.save());
        return tag;
    }

    static ContractSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        ContractSavedData data = new ContractSavedData();
        data.villages.load(tag.getList("Villages", Tag.TAG_COMPOUND));
        for (Tag value : tag.getList("Players", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) value;
            if (!entry.hasUUID("Player")) {
                continue;
            }
            UUID owner = entry.getUUID("Player");
            Progress progress = new Progress();
            progress.guideGiven = entry.getBoolean("GuideGiven");
            progress.guideKitClaimed = entry.getBoolean("GuideKitClaimed");
            if (entry.contains("GuideFound", Tag.TAG_LONG)) progress.guideFound = BlockPos.of(entry.getLong("GuideFound"));
            if (entry.contains("GuideTracked", Tag.TAG_LONG)) progress.guideTracked = BlockPos.of(entry.getLong("GuideTracked"));
            if (entry.contains("Village", Tag.TAG_LONG)) {
                progress.village = BlockPos.of(entry.getLong("Village"));
            }
            progress.nextCrystalTeleport = entry.getLong("NextCrystalTeleport");
            if (entry.contains("Contract", Tag.TAG_COMPOUND)) {
                try {
                    CargoContract contract = CargoContract.load(entry.getCompound("Contract"));
                    if (contract.owner.equals(owner)) {
                        progress.contract = contract;
                        data.trackDeadline(contract);
                    }
                } catch (IllegalArgumentException exception) {
                    LOGGER.warn("Could not read FOOM cargo contract for {}", owner, exception);
                }
            }
            for (Tag valueBoard : entry.getList("Boards", Tag.TAG_COMPOUND)) {
                CompoundTag saved = (CompoundTag) valueBoard;
                if (!saved.hasUUID("Sender")) {
                    continue;
                }
                UUID sender = saved.getUUID("Sender");
                List<CargoContract> offers = new ArrayList<>(3);
                for (Tag valueOffer : saved.getList("Offers", Tag.TAG_COMPOUND)) {
                    try {
                        CargoContract offer = CargoContract.load((CompoundTag) valueOffer);
                        if (offers.size() < 3 && offer.status == CargoContract.Status.OFFERED
                                && offer.owner.equals(owner) && offer.sender.equals(sender) && offer.difficulty != null) {
                            offers.add(offer);
                        }
                    } catch (IllegalArgumentException exception) {
                        LOGGER.warn("Could not read FOOM cargo offer for {}", owner, exception);
                    }
                }
                progress.boards.put(sender, new ContractGenerator.Board(saved.getLong("Day"), List.copyOf(offers)));
            }
            var recent = entry.getList("RecentVillages", Tag.TAG_INT_ARRAY);
            for (int index = Math.min(3, recent.size()) - 1; index >= 0; index--) {
                int[] id = recent.getIntArray(index);
                if (id.length == 4) progress.rememberVillage(net.minecraft.core.UUIDUtil.uuidFromIntArray(id));
            }
            if (recent.isEmpty() && progress.contract != null && progress.contract.status == CargoContract.Status.COMPLETED) {
                progress.rememberVillage(ContractGenerator.destinationId(progress.contract));
            }
            data.players.put(owner, progress);
        }
        return data;
    }
}
