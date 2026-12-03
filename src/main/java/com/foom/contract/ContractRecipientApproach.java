package com.foom.contract;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.schedule.Activity;

final class ContractRecipientApproach {
    private static final int DETECT_SQUARED = 25 * 25;
    private static final int STOP_SQUARED = 3 * 3;
    private static final int CARGO_SQUARED = 12 * 12;
    private static final int UPDATE_INTERVAL = 10;
    private final Map<UUID, Approach> byPlayer = new HashMap<>();
    private final Map<UUID, Approach> byRecipient = new HashMap<>();

    void tick(ServerPlayer player, CargoContract contract) {
        UUID owner = player.getUUID();
        var approach = byPlayer.get(owner);
        if (approach == null && player.tickCount % UPDATE_INTERVAL != 0) return;
        if (contract.recipient == null || !owner.equals(contract.owner) || !player.isAlive() || player.isSpectator()
                || player.serverLevel() != player.server.overworld()
                || !(player.serverLevel().getEntity(contract.recipient) instanceof Villager recipient)
                || !recipient.isAlive() || recipient.isBaby() || recipient.isNoAi()) {
            release(owner);
            return;
        }
        var mount = ContractManager.findMount(player.server, contract.berth);
        if (mount == null || !mount.isAlive() || mount.level() != player.level() || !owner.equals(mount.getOwnerUUID())
                || mount.distanceToSqr(player) > CARGO_SQUARED
                || !SealedCargo.matches(mount.getContractCargo(contract.berth.segment()), contract)) {
            release(owner);
            return;
        }
        Entity target = player.getVehicle() == mount ? mount : player;
        double distance = recipient.distanceToSqr(target);
        if (distance > DETECT_SQUARED) {
            release(owner);
            return;
        }
        if (approach == null || approach.recipient != recipient || approach.contract != contract) {
            release(owner);
            if (byRecipient.containsKey(recipient.getUUID())
                    || !ContractManager.validRecipient(player.serverLevel(), recipient, contract)) return;
            approach = new Approach(contract, recipient);
            byPlayer.put(owner, approach);
            byRecipient.put(recipient.getUUID(), approach);
        }
        approach.move(target, distance, player.tickCount);
    }

    boolean assigned(CargoContract contract, Villager villager) {
        var approach = byRecipient.get(villager.getUUID());
        return approach != null && approach.contract == contract && approach.recipient == villager;
    }

    void release(UUID owner) {
        var approach = byPlayer.remove(owner);
        if (approach != null) {
            byRecipient.remove(approach.recipient.getUUID());
            approach.clearNavigation();
        }
    }

    private static final class Approach {
        private final CargoContract contract;
        private final Villager recipient;
        private WalkTarget target;
        private int nextUpdate;

        private Approach(CargoContract contract, Villager recipient) {
            this.contract = contract;
            this.recipient = recipient;
        }

        private void move(Entity courier, double distance, int tick) {
            var brain = recipient.getBrain();
            if (recipient.isSleeping() || recipient.isTrading() || brain.isActive(Activity.PANIC)
                    || brain.isActive(Activity.HIDE) || brain.isActive(Activity.RAID) || brain.isActive(Activity.PRE_RAID)
                    || brain.hasMemoryValue(MemoryModuleType.HURT_BY)
                    || brain.hasMemoryValue(MemoryModuleType.NEAREST_HOSTILE)) {
                clearNavigation();
                return;
            }
            if (distance <= STOP_SQUARED) {
                brain.eraseMemory(MemoryModuleType.WALK_TARGET);
                recipient.getNavigation().stop();
                target = null;
                nextUpdate = tick;
            } else if (tick >= nextUpdate) {
                nextUpdate = tick + UPDATE_INTERVAL;
                var position = courier.blockPosition();
                if (target == null || brain.getMemory(MemoryModuleType.WALK_TARGET).orElse(null) != target
                        || target.getTarget().currentBlockPosition().distSqr(position) > 4) {
                    target = new WalkTarget(position, 0.6F, 1);
                    brain.setMemory(MemoryModuleType.WALK_TARGET, target);
                }
            }
        }

        private void clearNavigation() {
            var brain = recipient.getBrain();
            if (target != null && brain.getMemory(MemoryModuleType.WALK_TARGET).orElse(null) == target) {
                brain.eraseMemory(MemoryModuleType.WALK_TARGET);
                recipient.getNavigation().stop();
            }
            target = null;
        }
    }
}
