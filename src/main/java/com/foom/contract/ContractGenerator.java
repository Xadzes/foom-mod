package com.foom.contract;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Collection;
import java.util.function.Predicate;
import com.foom.crystal.CrystalNetworkData;
import net.minecraft.world.level.Level;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

final class ContractGenerator {
    private final LinkedHashSet<UUID> waiting = new LinkedHashSet<>();
    private final ContractVillageRoutes routes = new ContractVillageRoutes();

    record Board(long day, List<CargoContract> offers) {}

    void request(UUID owner) {
        waiting.add(owner);
    }

    void cancel(UUID owner) {
        waiting.remove(owner);
        routes.cancel(owner);
    }

    void tick(ServerLevel level, ContractSavedData data) {
        routes.tick(level, request -> {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(request.player());
            if (player != null && player.level() == level && !player.isSpectator()
                    && level.getEntity(request.sender()) instanceof Villager sender
                    && (request.requireAim() ? ContractVillagers.lookingAt(player, sender)
                            : GuideNetwork.hasBook(player) && ContractVillagers.canTalk(player, sender))) {
                var progress = data.players.get(player.getUUID());
                if (progress != null && ContractManager.needsOffer(progress)) {
                    openBoard(player, sender, data, progress, request.requireAim());
                }
            }
        });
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
            List<CargoContract> offers = visibleOffers(player, sender, data, progress, null);
            if (offers == null) {
                progress.nextSearch = now + 20;
            } else {
                ContractNetwork.showBoard(player, offers, false);
            }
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

    Map<ContractDifficulty, BlockPos> networkRoutes(ServerLevel level, BlockPos origin) {
        return routes.lookup(level, origin, null);
    }

    java.util.Optional<BlockPos> nearestVillage(ServerLevel level, BlockPos origin) {
        return routes.nearest(level, origin);
    }

    static long currentDay(ServerLevel level) {
        // Monotonic across sleeping and /time changes.
        return Math.floorDiv(level.getGameTime(), 24_000);
    }

    void openBoard(ServerPlayer player, Villager sender, ContractSavedData data, ContractSavedData.Progress progress, boolean requireAim) {
        var request = new ContractVillageRoutes.Request(player.getUUID(), sender.getUUID(), requireAim);
        List<CargoContract> offers = visibleOffers(player, sender, data, progress, request);
        if (offers == null) {
            if (requireAim) ContractManager.tell(player, "route_searching");
            else GuideNetwork.boardStatus(player, progress, GuideNetwork.Notice.BOARD_WAITING);
        } else if (offers.isEmpty() && !requireAim) {
            GuideNetwork.boardStatus(player, progress, GuideNetwork.Notice.NO_OFFERS);
        } else {
            ContractNetwork.showBoard(player, offers, true);
        }
    }

    private List<CargoContract> visibleOffers(ServerPlayer player, Villager sender, ContractSavedData data,
                                               ContractSavedData.Progress progress, ContractVillageRoutes.Request request) {
        Board board = board(player, sender, data, progress, request);
        if (board == null) {
            return null;
        }
        String profession = ContractCargoCatalog.profession(sender);
        return board.offers().stream()
                .filter(offer -> offer.senderProfession.equals(profession) && hasDestination(player.serverLevel(), data, offer))
                .toList();
    }

    static boolean hasDestination(ServerLevel level, ContractSavedData data, CargoContract offer) {
        if (offer.villageDestination) {
            return !offer.origin.equals(offer.destination)
                    && level.getWorldBorder().isWithinBounds(new ChunkPos(offer.destination))
                    && offer.difficulty.accepts(offer.distance());
        }
        var recipient = data.villages.lookup(offer.recipient);
        return recipient != null && recipient.village().equals(offer.destination) && data.villages.available(level, recipient);
    }

    Board board(ServerPlayer player, Villager sender, ContractSavedData data,
                ContractSavedData.Progress progress, ContractVillageRoutes.Request request) {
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
        return board(level, player.getUUID(), data, progress, origin, day, request);
    }

    Board stationBoard(ServerPlayer player, Villager sender, BlockPos stationVillage, ContractSavedData data,
                       ContractSavedData.Progress progress) {
        var level = player.serverLevel();
        long day = currentDay(level);
        Board cached = progress.boards.get(sender.getUUID());
        if (cached != null && cached.day == day) return cached;
        var origin = new ContractVillageDirectory.Resident(sender.getUUID(), stationVillage,
                ContractCargoCatalog.profession(sender), sender.chunkPosition().toLong());
        return board(level, player.getUUID(), data, progress, origin, day, null);
    }

    private Board board(ServerLevel level, UUID player, ContractSavedData data, ContractSavedData.Progress progress,
                        ContractVillageDirectory.Resident origin, long day, ContractVillageRoutes.Request request) {
        var destinations = routes.choices(level, origin.village(), request);
        if (destinations == null) {
            return null;
        }
        Board result = generateBoard(level, player, origin, data.villages, destinations, progress.recentVillages, day);
        if (!result.offers().isEmpty()) {
            progress.boards.values().removeIf(board -> board.day() != day);
            progress.boards.put(origin.id(), result);
            data.setDirty();
        }
        return result;
    }

    static UUID destinationId(CargoContract contract) {
        return contract.villageId != null ? contract.villageId : CrystalNetworkData.nodeId(Level.OVERWORLD, contract.destination);
    }

    static Board generateBoard(ServerLevel level, UUID owner, ContractVillageDirectory.Resident origin,
                               ContractVillageDirectory villages, Map<ContractDifficulty, List<BlockPos>> destinations,
                               Collection<UUID> recent, long day) {
        List<CargoContract> offers = new ArrayList<>(3);
        RandomSource random = RandomSource.create(day ^ origin.id().getMostSignificantBits()
                ^ origin.id().getLeastSignificantBits() ^ owner.getLeastSignificantBits());
        for (ContractDifficulty difficulty : ContractDifficulty.values()) {
            Predicate<BlockPos> fresh = pos -> !recent.contains(CrystalNetworkData.nodeId(level.dimension(), pos));
            var routes = destinations.getOrDefault(difficulty, List.of());
            BlockPos destination = routes.stream().filter(fresh).findFirst().orElse(null);
            var recipient = villages.destination(level, origin, difficulty,
                    destination == null ? fresh : destination::equals);
            if (destination == null && recipient != null) destination = recipient.village();
            if (destination == null && !routes.isEmpty()) destination = routes.getFirst();
            if (destination == null) {
                recipient = villages.destination(level, origin, difficulty, pos -> true);
                if (recipient != null) destination = recipient.village();
            }
            if (destination == null) {
                continue;
            }
            List<String> cargo = ContractCargoCatalog.cargo(origin.profession(), difficulty);
            double distance = Math.sqrt(VillageSearch.distanceSquared(origin.village(), destination));
            var offer = new CargoContract(UUID.randomUUID(), owner, origin.id(), recipient == null ? null : recipient.id(),
                    origin.village(), destination, CargoContract.Goods.IRON, recipient == null ? "" : recipient.profession(),
                    5 + random.nextInt(26), difficulty.rewardAt(distance));
            offer.villageDestination = true;
            offer.villageId = CrystalNetworkData.nodeId(level.dimension(), destination);
            offer.villageDimension = level.dimension().location();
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
