package com.foom.caravan;

import com.foom.road.RoadNetwork;
import com.foom.road.RoadNetwork.Road;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

final class CaravanData extends SavedData {
    String spawnStatus = "ожидание первой попытки";
    private static final Factory<CaravanData> FACTORY = new Factory<>(CaravanData::new, CaravanData::load);
    final Map<UUID, Caravan> caravans = new LinkedHashMap<>();

    enum Role {
        TRADER(0), LEADER(0), CARGO(5), GUARD(9);

        final int offset;
        Role(int offset) { this.offset = offset; }
    }

    enum Phase { TRAVELLING, RESTING, BLOCKED, RETREATING }

    static final class Member {
        final UUID id;
        // A snapshot is authoritative only while parked. During an ordinary chunk unload it is
        // held until the rest of the group can be parked or until this member loads again.
        CompoundTag parked;

        Member(UUID id) { this.id = id; }
    }

    static final class Caravan {
        final UUID id;
        final EnumMap<Role, Member> members = new EnumMap<>(Role.class);
        UUID origin;
        UUID destination;
        int step;
        int epoch;
        int failedAttempts;
        Phase phase = Phase.TRAVELLING;
        boolean abstracted;
        long nextAction;
        long restockAt;
        long lastAttackAt;
        UUID lastAttacker;
        BlockPos lastAttackPosition;
        long expires;
        long threatCooldown;
        long waypointSince;
        boolean bypass;

        Caravan(UUID id, UUID origin, UUID destination) {
            this.id = id;
            this.origin = origin;
            this.destination = destination;
        }

        Road road(RoadNetwork roads) { return roads.road(new RoadNetwork.Key(origin, destination)); }

        BlockPos point(Road road, int index) {
            int last = road.points().size() - 1;
            int clamped = Math.clamp(index, 0, last);
            return road.points().get(origin.equals(road.key().first()) ? clamped : last - clamped);
        }

        void reverse(Road road) {
            UUID oldOrigin = origin;
            origin = destination;
            destination = oldOrigin;
            step = road.points().size() - 1 - step;
        }

        Role role(UUID memberId) {
            for (var entry : members.entrySet()) if (entry.getValue().id.equals(memberId)) return entry.getKey();
            return null;
        }
    }

    static CaravanData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, "foom_caravans");
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Caravan caravan : caravans.values()) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Id", caravan.id);
            entry.putUUID("From", caravan.origin);
            entry.putUUID("To", caravan.destination);
            entry.putInt("Step", caravan.step);
            entry.putInt("Epoch", caravan.epoch);
            entry.putInt("Attempts", caravan.failedAttempts);
            entry.putString("Phase", caravan.phase.name());
            entry.putBoolean("Abstracted", caravan.abstracted);
            entry.putLong("NextAction", caravan.nextAction);
            entry.putLong("RestockAt", caravan.restockAt);
            if (caravan.lastAttacker != null) {
                entry.putUUID("LastAttacker", caravan.lastAttacker);
                entry.putLong("LastAttackAt", caravan.lastAttackAt);
                entry.putLong("LastAttackPosition", caravan.lastAttackPosition.asLong());
            }
            entry.putLong("Expires", caravan.expires);
            entry.putLong("ThreatCooldown", caravan.threatCooldown);
            CompoundTag members = new CompoundTag();
            caravan.members.forEach((role, member) -> {
                CompoundTag saved = new CompoundTag();
                saved.putUUID("Id", member.id);
                if (member.parked != null) saved.put("Parked", member.parked);
                members.put(role.name(), saved);
            });
            entry.put("Members", members);
            list.add(entry);
        }
        tag.put("Caravans", list);
        return tag;
    }

    static CaravanData load(CompoundTag tag, HolderLookup.Provider registries) {
        CaravanData data = new CaravanData();
        for (Tag value : tag.getList("Caravans", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) value;
            if (!entry.hasUUID("Id") || !entry.hasUUID("From") || !entry.hasUUID("To")) continue;
            UUID from = entry.getUUID("From");
            UUID to = entry.getUUID("To");
            if (from.equals(to)) continue;
            Caravan caravan = new Caravan(entry.getUUID("Id"), from, to);
            caravan.step = Math.max(0, entry.getInt("Step"));
            caravan.epoch = entry.getInt("Epoch");
            caravan.failedAttempts = entry.getInt("Attempts");
            try {
                caravan.phase = Phase.valueOf(entry.getString("Phase"));
            } catch (IllegalArgumentException ignored) {
                caravan.phase = Phase.BLOCKED;
            }
            caravan.abstracted = entry.getBoolean("Abstracted");
            caravan.nextAction = entry.getLong("NextAction");
            caravan.restockAt = entry.getLong("RestockAt");
            if (entry.hasUUID("LastAttacker")) {
                caravan.lastAttacker = entry.getUUID("LastAttacker");
                caravan.lastAttackAt = entry.getLong("LastAttackAt");
                caravan.lastAttackPosition = BlockPos.of(entry.getLong("LastAttackPosition"));
            }
            caravan.expires = entry.getLong("Expires");
            caravan.threatCooldown = entry.getLong("ThreatCooldown");
            var members = entry.getCompound("Members");
            for (Role role : Role.values()) {
                CompoundTag saved = members.getCompound(role.name());
                if (!saved.hasUUID("Id")) continue;
                Member member = new Member(saved.getUUID("Id"));
                if (saved.contains("Parked", Tag.TAG_COMPOUND)) member.parked = saved.getCompound("Parked");
                caravan.members.put(role, member);
            }
            if (caravan.members.containsKey(Role.TRADER) && caravan.members.containsKey(Role.LEADER)) {
                data.caravans.put(caravan.id, caravan);
            }
        }
        return data;
    }
}
