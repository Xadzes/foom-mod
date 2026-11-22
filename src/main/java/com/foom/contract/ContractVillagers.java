package com.foom.contract;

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
        if (progress == null || progress.contract == null) {
            return;
        }
        CargoContract contract = progress.contract;
        if (contract.status == CargoContract.Status.OFFERED && contract.sender.equals(target)) {
            ContractManager.sync(player, contract, true);
        } else if (contract.active() && contract.recipient.equals(target)) {
            ContractManager.deliver(player, villager, data, progress);
        }
    }

    static void decide(ServerPlayer player, UUID id, boolean accept) {
        if (player.isSpectator() || player.level().dimension() != Level.OVERWORLD) {
            return;
        }
        ContractSavedData data = ContractSavedData.get(player.server);
        ContractSavedData.Progress progress = data.players.get(player.getUUID());
        if (progress == null || progress.contract == null) {
            return;
        }
        CargoContract contract = progress.contract;
        if (!contract.id.equals(id) || contract.status != CargoContract.Status.OFFERED
                || !(player.serverLevel().getEntity(contract.sender) instanceof Villager sender)
                || !sender.isAlive() || sender.getBoundingBox().distanceToSqr(player.getEyePosition()) > REACH * REACH
                || !player.hasLineOfSight(sender)) {
            return;
        }
        if (player.serverLevel().getEntity(contract.recipient) instanceof Villager recipient && !recipient.isAlive()) {
            return;
        }
        if (accept && ContractManager.accept(data, contract)) {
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
