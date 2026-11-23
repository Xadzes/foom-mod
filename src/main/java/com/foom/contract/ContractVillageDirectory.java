package com.foom.contract;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

final class ContractVillageDirectory {
    private static final int MAX_RESIDENTS = 4096;
    private final Map<UUID, Resident> residents = new LinkedHashMap<>();

    record Resident(UUID id, BlockPos village, String profession, Long lastChunk) {}

    static BlockPos villageOf(ServerLevel level, Villager villager) {
        BlockPos position = villager.blockPosition();
        ChunkPos pos = new ChunkPos(position);
        var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
        if (chunk == null) {
            return null;
        }
        var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        BlockPos closest = null;
        for (var entry : chunk.getAllReferences().entrySet()) {
            if (structures.getHolder(structures.getId(entry.getKey())).filter(h -> h.is(StructureTags.VILLAGE)).isEmpty()) {
                continue;
            }
            for (long reference : entry.getValue()) {
                ChunkPos center = new ChunkPos(reference);
                var startChunk = level.getChunkSource().getChunkNow(center.x, center.z);
                if (startChunk == null) {
                    continue;
                }
                var start = startChunk.getStartForStructure(entry.getKey());
                if (start != null && start.isValid() && AABB.of(start.getBoundingBox()).inflate(8).contains(villager.position())) {
                    BlockPos anchor = center.getMiddleBlockPosition(0);
                    if (closest == null || VillageSearch.distanceSquared(anchor, position)
                            < VillageSearch.distanceSquared(closest, position)) {
                        closest = anchor;
                    }
                }
            }
        }
        return closest;
    }

    Resident observe(ServerLevel level, Villager villager, ContractSavedData data) {
        BlockPos village = villageOf(level, villager);
        String profession = ContractCargoCatalog.profession(villager);
        if (village == null || !villager.isAlive() || villager.isBaby() || !ContractCargoCatalog.supports(profession)) {
            return null;
        }
        Resident resident = new Resident(villager.getUUID(), village, profession, villager.chunkPosition().toLong());
        if (!resident.equals(residents.get(resident.id))) {
            if (!residents.containsKey(resident.id) && residents.size() >= MAX_RESIDENTS) {
                residents.remove(residents.keySet().iterator().next());
            }
            residents.put(resident.id, resident);
            data.setDirty();
        }
        return resident;
    }

    void remove(UUID id, ContractSavedData data) {
        if (residents.remove(id) != null) {
            data.setDirty();
        }
    }

    Resident lookup(UUID id) {
        return residents.get(id);
    }

    boolean available(ServerLevel level, Resident resident) {
        var entity = level.getEntity(resident.id);
        if (entity == null) {
            return resident.lastChunk == null || !level.areEntitiesLoaded(resident.lastChunk);
        }
        return entity instanceof Villager villager && villager.isAlive()
                && !villager.isBaby() && ContractCargoCatalog.supports(ContractCargoCatalog.profession(villager))
                && resident.village.equals(villageOf(level, villager));
    }

    Resident destination(ServerLevel level, Resident sender, ContractDifficulty difficulty, java.util.function.Predicate<BlockPos> eligible) {
        return residents.values().stream()
                .filter(resident -> !resident.village.equals(sender.village))
                .filter(resident -> difficulty.accepts(Math.sqrt(VillageSearch.distanceSquared(sender.village, resident.village))))
                .filter(resident -> eligible.test(resident.village) && available(level, resident))
                .min(Comparator.<Resident, Boolean>comparing(resident -> !resident.profession.equals(sender.profession))
                        .thenComparingLong(resident -> VillageSearch.distanceSquared(sender.village, resident.village))
                        .thenComparing(Resident::id))
                .orElse(null);
    }

    Resident replacement(ServerLevel level, CargoContract contract) {
        return residents.values().stream().filter(resident -> resident.village.equals(contract.destination))
                .filter(resident -> !resident.id.equals(contract.recipient) && available(level, resident))
                .min(Comparator.<Resident, Boolean>comparing(resident -> !resident.profession.equals(contract.senderProfession))
                        .thenComparing(Resident::id)).orElse(null);
    }

    ListTag save() {
        ListTag entries = new ListTag();
        for (Resident resident : residents.values()) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Id", resident.id);
            entry.putLong("Village", resident.village.asLong());
            entry.putString("Profession", resident.profession);
            if (resident.lastChunk != null) {
                entry.putLong("LastChunk", resident.lastChunk);
            }
            entries.add(entry);
        }
        return entries;
    }

    void load(ListTag entries) {
        for (Tag tag : entries) {
            if (residents.size() >= MAX_RESIDENTS) {
                break;
            }
            CompoundTag entry = (CompoundTag) tag;
            String profession = entry.getString("Profession");
            if (entry.hasUUID("Id") && entry.contains("Village", Tag.TAG_LONG) && ContractCargoCatalog.supports(profession)) {
                UUID id = entry.getUUID("Id");
                Long lastChunk = entry.contains("LastChunk", Tag.TAG_LONG) ? entry.getLong("LastChunk") : null;
                residents.put(id, new Resident(id, BlockPos.of(entry.getLong("Village")), profession, lastChunk));
            }
        }
    }
}
