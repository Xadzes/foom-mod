package com.foom.contract;

import com.foom.entity.Caterpillar;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class ContractVillagers {
    public static final int REACH = 5;

    private ContractVillagers() {}

    static void interact(ServerPlayer player, UUID target) {
        if (player.isSpectator() || player.level().dimension() != Level.OVERWORLD
                || !(player.serverLevel().getEntity(target) instanceof Villager villager)
                || !lookingAt(player, villager)) {
            return;
        }
        ContractSavedData data = ContractSavedData.get(player.server);
        ContractSavedData.Progress progress = data.players.get(player.getUUID());
        if (progress == null) {
            return;
        }
        ContractManager.expire(player.server, data, progress);
        CargoContract contract = progress.contract;
        if (contract != null && contract.status == CargoContract.Status.OFFERED && contract.sender.equals(target)) {
            ContractManager.sync(player, contract, true);
        } else if (contract != null && contract.active()) {
            if (contract.difficulty != null || target.equals(contract.recipient)) {
                ContractManager.deliver(player, villager, data, progress);
            }
        } else if (ContractManager.needsOffer(progress)
                && data.villages.observe(player.serverLevel(), villager, data) != null) {
            long now = player.serverLevel().getGameTime();
            if (now >= progress.nextSurvey) {
                ContractGenerator.survey(player, data);
                progress.nextSurvey = now + 100;
            }
            data.discovery.openBoard(player, villager, data, progress, true);
        }
    }

    static boolean canTalk(ServerPlayer player, Villager villager) {
        return villager.isAlive() && villager.level() == player.level()
                && villager.getBoundingBox().distanceToSqr(player.getEyePosition()) <= REACH * REACH
                && player.hasLineOfSight(villager);
    }

    static boolean openFromGuide(ServerPlayer player, ContractSavedData data, ContractSavedData.Progress progress) {
        var level = player.serverLevel();
        var legacy = progress.contract;
        if (legacy != null && legacy.status == CargoContract.Status.OFFERED
                && level.getEntity(legacy.sender) instanceof Villager sender && canTalk(player, sender)) {
            ContractManager.sync(player, legacy, true);
            return true;
        }
        if (!ContractManager.needsOffer(progress)) return false;
        var sender = level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(REACH),
                        candidate -> canTalk(player, candidate) && data.villages.observe(level, candidate, data) != null)
                .stream().min(java.util.Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
        if (sender == null) return false;
        data.discovery.openBoard(player, sender, data, progress, false);
        return true;
    }

    static void decide(ServerPlayer player, UUID id, boolean accept) {
        if (player.isSpectator() || player.level().dimension() != Level.OVERWORLD) {
            return;
        }
        ContractSavedData data = ContractSavedData.get(player.server);
        ContractSavedData.Progress progress = data.players.get(player.getUUID());
        if (progress == null) {
            return;
        }
        ContractManager.expire(player.server, data, progress);
        CargoContract contract = progress.contract;
        boolean legacy = contract != null && contract.status == CargoContract.Status.OFFERED && contract.id.equals(id);
        if (!legacy) {
            if (!ContractManager.needsOffer(progress) || !accept) {
                return;
            }
            long day = ContractGenerator.currentDay(player.serverLevel());
            contract = progress.boards.values().stream().filter(board -> board.day() == day)
                    .flatMap(board -> board.offers().stream()).filter(offer -> offer.id.equals(id))
                    .findFirst().orElse(null);
        }
        if (contract == null || !contract.owner.equals(player.getUUID()) || contract.status != CargoContract.Status.OFFERED
                || !(player.serverLevel().getEntity(contract.sender) instanceof Villager sender)
                || !sender.isAlive()) {
            return;
        }
        boolean atStation = !legacy && CrystalNetwork.authorizes(player, progress, contract);
        if (!atStation && !canTalk(player, sender)) return;
        if (!contract.villageDestination
                && player.serverLevel().getEntity(contract.recipient) instanceof Villager recipient && !recipient.isAlive()) {
            return;
        }
        if (accept && !legacy) {
            if (!ContractGenerator.hasDestination(player.serverLevel(), data, contract)
                    || !contract.senderProfession.equals(ContractCargoCatalog.profession(sender))
                    || !atStation && !contract.origin.equals(ContractVillageDirectory.villageOf(player.serverLevel(), sender))) {
                ContractManager.tell(player, "offer_unavailable");
                return;
            }
            if (!hasFreeBerth(player)) {
                ContractManager.tell(player, "need_free_berth");
                return;
            }
        }
        if (accept && ContractManager.accept(data, contract)) {
            if (!legacy) {
                var board = progress.boards.get(contract.sender);
                progress.boards.put(contract.sender, new ContractGenerator.Board(board.day(),
                        board.offers().stream().filter(offer -> offer.status == CargoContract.Status.OFFERED).toList()));
                contract.acceptedAt = player.server.overworld().getGameTime();
                contract.deadline = contract.acceptedAt + contract.remaining;
                progress.contract = contract;
                data.trackDeadline(contract);
            }
            ContractManager.tell(player, "accepted");
            ContractManager.tell(player, "destination", contract.destination.getX(), contract.destination.getZ());
            ContractManager.sync(player, contract, false);
        } else if (!accept) {
            progress.contract = null;
            progress.nextSearch = player.level().getGameTime() + 400;
            data.setDirty();
            ContractManager.sync(player, null, false);
        }
    }

    private static boolean hasFreeBerth(ServerPlayer player) {
        for (Caterpillar mount : player.serverLevel().getEntitiesOfClass(Caterpillar.class,
                player.getBoundingBox().inflate(12), mount -> mount.isAlive() && mount.isTame()
                        && player.getUUID().equals(mount.getOwnerUUID()) && mount.distanceToSqr(player) <= 144)) {
            for (int segment = 0; segment < mount.getSegmentCount(); segment++) {
                if (mount.getCargoModuleType(segment) != null && !ContractManager.validateSlot(mount, segment)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean lookingAt(Player player, Villager villager) {
        if (!villager.isAlive() || villager.level() != player.level()) {
            return false;
        }
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(REACH));
        var box = villager.getBoundingBox();
        Vec3 hit = box.contains(eye) ? eye : box.clip(eye, end).orElse(null);
        return hit != null && player.level().clip(new ClipContext(eye, hit,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }
}
