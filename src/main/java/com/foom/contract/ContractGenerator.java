package com.foom.contract;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;

final class ContractGenerator {
    private static final TicketType<UUID> SURVEY = TicketType.create("foom_village_survey", UUID::compareTo, 360);
    private static final int PROBE_TICKS = 300;
    private static final int MAX_PROBES = 8;
    private final Queue<UUID> waiting = new ArrayDeque<>();
    private final Set<UUID> queued = new HashSet<>();
    private Search current;

    private static final class Search {
        final UUID owner;
        Iterator<VillageSearch.Candidate> candidates;
        int probes;
        final Set<ChunkPos> visited = new HashSet<>();
        BlockPos target;
        AABB bounds;
        int ticketRadius;
        long deadline;

        Search(UUID owner) {
            this.owner = owner;
        }

        void release(ServerLevel level) {
            if (target != null) {
                level.getChunkSource().removeRegionTicket(SURVEY, new ChunkPos(target), ticketRadius, owner);
                target = null;
                bounds = null;
            }
        }
    }

    void request(UUID owner) {
        if ((current == null || !current.owner.equals(owner)) && queued.add(owner)) {
            waiting.add(owner);
        }
    }

    void cancel(ServerLevel level, UUID owner) {
        if (current != null && current.owner.equals(owner)) {
            current.release(level);
            current = null;
        }
        if (queued.remove(owner)) {
            waiting.remove(owner);
        }
    }

    void tick(ServerLevel level, ContractSavedData data) {
        long now = level.getGameTime();
        if (now % 20 != 0) {
            return;
        }
        if (current == null) {
            UUID owner = waiting.poll();
            if (owner == null) {
                return;
            }
            queued.remove(owner);
            current = new Search(owner);
        }
        Search search = current;
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(search.owner);
        ContractSavedData.Progress progress = data.players.get(search.owner);
        if (player == null || player.level() != level || progress == null || !ContractManager.needsOffer(progress)) {
            finish(level);
            return;
        }

        if (progress.village == null) {
            if (search.candidates == null) {
                search.candidates = VillageSearch.candidates(level, player.blockPosition()).iterator();
            }
            if (!search.candidates.hasNext()) {
                ContractManager.tell(player, "no_village");
                progress.nextSearch = now + 2400;
                finish(level);
                return;
            }
            VillageSearch.Candidate candidate = search.candidates.next();
            if (candidate.exists(level)) {
                progress.village = candidate.anchor();
                data.setDirty();
                ContractManager.tell(player, "start_coords", progress.village.getX(), progress.village.getZ());
                progress.nextSearch = now + 40;
                finish(level);
            }
            return;
        }

        BlockPos origin = progress.village;
        if (!withinVillageApproach(player, origin)) {
            finish(level);
            return;
        }
        Villager sender = villagers(level, villageBounds(level, origin)).stream()
                .filter(ContractGenerator::isEmployed)
                .min(java.util.Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
        if (sender == null) {
            progress.nextSearch = now + 400;
            finish(level);
            return;
        }
        if (search.target == null) {
            if (search.candidates == null) {
                search.candidates = VillageSearch.candidates(level, origin).iterator();
            }
            if (search.probes >= MAX_PROBES || !search.candidates.hasNext()) {
                progress.nextSearch = now + 2400;
                ContractManager.tell(player, "no_route");
                finish(level);
                return;
            }
            VillageSearch.Candidate candidate = search.candidates.next();
            if (!new ChunkPos(origin).equals(candidate.chunk()) && !search.visited.contains(candidate.chunk())
                    && candidate.exists(level)) {
                search.visited.add(candidate.chunk());
                ++search.probes;
                search.target = candidate.anchor();
                search.deadline = now + PROBE_TICKS;
                ticket(level, search, 2);
            }
            return;
        }

        if (now >= search.deadline) {
            search.release(level);
            return;
        }
        if (search.bounds == null) {
            BoundingBox bounds = structureBounds(level, search.target);
            if (bounds == null) {
                return;
            }
            search.bounds = villageArea(bounds);
            ChunkPos center = new ChunkPos(search.target);
            int span = Math.max(
                    Math.max(center.x - ((bounds.minX() - 8) >> 4), ((bounds.maxX() + 8) >> 4) - center.x),
                    Math.max(center.z - ((bounds.minZ() - 8) >> 4), ((bounds.maxZ() + 8) >> 4) - center.z));
            int radius = Math.min(8, 2 + span);
            level.getChunkSource().removeRegionTicket(SURVEY, center, search.ticketRadius, search.owner);
            ticket(level, search, radius);
        }
        CargoContract contract = createOffer(player.getUUID(), sender, origin, search.target,
                villagers(level, search.bounds), level.random);
        if (contract != null) {
            progress.contract = contract;
            data.setDirty();
            ContractManager.tell(player, "offer_ready");
            ContractManager.sync(player, contract, false);
            finish(level);
        }
    }

    static CargoContract createOffer(UUID owner, Villager sender, BlockPos origin, BlockPos destination,
                                     List<Villager> inhabitants, net.minecraft.util.RandomSource random) {
        List<Villager> recipients = inhabitants.stream()
                .filter(villager -> !villager.getUUID().equals(sender.getUUID()))
                .filter(villager -> goodsFor(villager) != null).toList();
        if (recipients.isEmpty()) {
            return null;
        }
        Villager recipient = recipients.get(random.nextInt(recipients.size()));
        int volume = 5 + random.nextInt(26);
        return new CargoContract(UUID.randomUUID(), owner, sender.getUUID(), recipient.getUUID(), origin, destination,
                goodsFor(recipient), BuiltInRegistries.VILLAGER_PROFESSION.getKey(recipient.getVillagerData().getProfession())
                        .getPath(), volume, CargoContract.rewardFor(volume, origin, destination));
    }

    static boolean withinVillageApproach(ServerPlayer player, BlockPos pos) {
        return Math.hypot(player.getX() - pos.getX(), player.getZ() - pos.getZ()) <= 96;
    }

    private static CargoContract.Goods goodsFor(Villager villager) {
        for (CargoContract.Goods goods : CargoContract.Goods.values()) {
            if (goods.accepts(villager.getVillagerData().getProfession())) {
                return goods;
            }
        }
        return null;
    }

    private static boolean isEmployed(Villager villager) {
        VillagerProfession profession = villager.getVillagerData().getProfession();
        return profession != VillagerProfession.NONE && profession != VillagerProfession.NITWIT;
    }

    private static List<Villager> villagers(ServerLevel level, AABB bounds) {
        return bounds == null ? List.of() : level.getEntitiesOfClass(Villager.class, bounds, Villager::isAlive);
    }

    private static AABB villageBounds(ServerLevel level, BlockPos anchor) {
        BoundingBox bounds = structureBounds(level, anchor);
        return bounds == null ? null : villageArea(bounds);
    }

    private static AABB villageArea(BoundingBox bounds) {
        return new AABB(bounds.minX() - 8, bounds.minY() - 8, bounds.minZ() - 8,
                bounds.maxX() + 9, bounds.maxY() + 9, bounds.maxZ() + 9);
    }

    private static BoundingBox structureBounds(ServerLevel level, BlockPos anchor) {
        ChunkPos pos = new ChunkPos(anchor);
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
        if (chunk == null) {
            return null;
        }
        var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (StructureStart start : chunk.getAllStarts().values()) {
            if (start.isValid() && structures.getHolder(structures.getId(start.getStructure()))
                    .filter(holder -> holder.is(StructureTags.VILLAGE)).isPresent()) {
                return start.getBoundingBox();
            }
        }
        return null;
    }

    private static void ticket(ServerLevel level, Search search, int distance) {
        search.ticketRadius = distance;
        level.getChunkSource().addRegionTicket(SURVEY, new ChunkPos(search.target), distance, search.owner);
    }

    private void finish(ServerLevel level) {
        current.release(level);
        current = null;
    }
}
