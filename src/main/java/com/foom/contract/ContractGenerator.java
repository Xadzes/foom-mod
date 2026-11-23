package com.foom.contract;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.AABB;

final class ContractGenerator {
    private final LinkedHashSet<UUID> waiting = new LinkedHashSet<>();

    record Board(long day, List<CargoContract> offers) {}

    void request(UUID owner) {
        waiting.add(owner);
    }

    void cancel(UUID owner) {
        waiting.remove(owner);
    }

    void tick(ServerLevel level, ContractSavedData data) {
        long now = level.getGameTime();
        if (now % 20 != 0 || waiting.isEmpty()) {
            return;
        }
        UUID owner = waiting.removeFirst();
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
        ContractSavedData.Progress progress = data.players.get(owner);
        if (player == null || player.level() != level || progress == null || !ContractManager.needsOffer(progress)) {
            return;
        }
        Villager sender = survey(player, data);
        progress.nextSurvey = now + 100;
        if (progress.village == null) {
            progress.village = sender == null
                    ? VillageSearch.candidates(level, player.blockPosition()).stream()
                            .filter(candidate -> candidate.exists(level)).findFirst()
                            .map(candidate -> candidate.chunk().getMiddleBlockPosition(0)).orElse(null)
                    : ContractVillageDirectory.villageOf(level, sender);
            if (progress.village == null) {
                ContractManager.tell(player, "no_village");
                progress.nextSearch = now + 2400;
                return;
            }
            data.setDirty();
            ContractManager.tell(player, "start_coords", progress.village.getX(), progress.village.getZ());
        }
        progress.nextSearch = now + 400;
        if (sender != null) {
            List<CargoContract> offers = visibleOffers(player, sender, data, progress);
            ContractNetwork.showBoard(player, offers, false);
        } else {
            ContractManager.sync(player, null, false);
        }
    }

    static Villager survey(ServerPlayer player, ContractSavedData data) {
        ServerLevel level = player.serverLevel();
        AABB area = player.getBoundingBox().inflate(80, 32, 80);
        Villager nearest = null;
        for (Villager villager : level.getEntitiesOfClass(Villager.class, area, Villager::isAlive)) {
            if (data.villages.observe(level, villager, data) != null
                    && (nearest == null || player.distanceToSqr(villager) < player.distanceToSqr(nearest))) {
                nearest = villager;
            }
        }
        return nearest;
    }

    static long currentDay(ServerLevel level) {
        // Monotonic across sleeping and /time changes.
        return Math.floorDiv(level.getGameTime(), 24_000);
    }

    static List<CargoContract> visibleOffers(ServerPlayer player, Villager sender, ContractSavedData data,
                                             ContractSavedData.Progress progress) {
        String profession = ContractCargoCatalog.profession(sender);
        return board(player, sender, data, progress).offers().stream()
                .filter(offer -> offer.senderProfession.equals(profession) && hasDestination(player.serverLevel(), data, offer))
                .toList();
    }

    static boolean hasDestination(ServerLevel level, ContractSavedData data, CargoContract offer) {
        var recipient = data.villages.lookup(offer.recipient);
        return recipient != null && recipient.village().equals(offer.destination) && data.villages.available(level, recipient);
    }

    static Board board(ServerPlayer player, Villager sender, ContractSavedData data, ContractSavedData.Progress progress) {
        ServerLevel level = player.serverLevel();
        long day = currentDay(level);
        Board cached = progress.boards.get(sender.getUUID());
        if (cached != null && cached.day == day) {
            return cached;
        }
        var origin = data.villages.observe(level, sender, data);
        if (origin == null) {
            return new Board(day, List.of());
        }
        Board result = generateBoard(level, player.getUUID(), origin, data.villages, day);
        // An empty board can become available once a second village has been discovered.
        if (!result.offers().isEmpty()) {
            progress.boards.values().removeIf(board -> board.day() != day);
            progress.boards.put(sender.getUUID(), result);
            data.setDirty();
        }
        return result;
    }

    static Board generateBoard(ServerLevel level, UUID owner, ContractVillageDirectory.Resident origin,
                               ContractVillageDirectory villages, long day) {
        List<CargoContract> offers = new ArrayList<>(3);
        RandomSource random = RandomSource.create(day ^ origin.id().getMostSignificantBits()
                ^ origin.id().getLeastSignificantBits() ^ owner.getLeastSignificantBits());
        for (ContractDifficulty difficulty : ContractDifficulty.values()) {
            var recipient = villages.destination(level, origin, difficulty);
            if (recipient == null) {
                continue;
            }
            List<String> cargo = ContractCargoCatalog.cargo(origin.profession(), difficulty);
            double distance = Math.sqrt(VillageSearch.distanceSquared(origin.village(), recipient.village()));
            var offer = new CargoContract(UUID.randomUUID(), owner, origin.id(), recipient.id(),
                    origin.village(), recipient.village(), CargoContract.Goods.IRON, recipient.profession(),
                    5 + random.nextInt(26), difficulty.rewardAt(distance));
            offer.difficulty = difficulty;
            offer.remaining = difficulty.deliveryTicks();
            offer.cargoId = cargo.get(random.nextInt(cargo.size()));
            offer.senderProfession = origin.profession();
            offers.add(offer);
        }
        return new Board(day, List.copyOf(offers));
    }

    static CargoContract createOffer(UUID owner, Villager sender, BlockPos origin, BlockPos destination,
                                     List<Villager> inhabitants, RandomSource random) {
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
        return VillageSearch.distanceSquared(player.blockPosition(), pos) <= 96 * 96;
    }

    private static CargoContract.Goods goodsFor(Villager villager) {
        for (CargoContract.Goods goods : CargoContract.Goods.values()) {
            if (goods.accepts(villager.getVillagerData().getProfession())) {
                return goods;
            }
        }
        return null;
    }
}
