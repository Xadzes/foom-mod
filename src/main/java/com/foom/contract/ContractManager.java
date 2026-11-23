package com.foom.contract;

import com.foom.economy.FoomEconomy;
import com.foom.entity.Caterpillar;
import java.util.Comparator;
import com.foom.crystal.CrystalNetworkData;
import net.minecraft.world.phys.Vec3;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.npc.Villager;

public final class ContractManager {
    public static final int SLOT_UNAVAILABLE = 0;
    public static final int SLOT_CAN_LOAD = 1;
    public static final int SLOT_LOADED = 2;
    private static final double DELIVERY_RANGE = 12;

    private ContractManager() {}

    static void login(ServerPlayer player) {
        ContractSavedData data = ContractSavedData.get(player.server);
        if (data.begin(player.getUUID())) {
            tell(player, "welcome");
            tell(player, "quest");
        }
        ContractSavedData.Progress progress = data.players.get(player.getUUID());
        progress.nextSearch = 0;
        if (progress.contract != null && progress.contract.status == CargoContract.Status.FAILED
                && progress.contract.deadline >= 0 && !progress.contract.failureNotified) {
            notifyFailure(player, data, progress.contract, progress.contract.failureReason);
        }
        expire(player.server, data, progress);
        sync(player, progress.contract, false);
        payReward(player, data, progress.contract);
        if (progress.village != null && needsOffer(progress)) {
            tell(player, "start_coords", progress.village.getX(), progress.village.getZ());
        }
    }

    static boolean needsOffer(ContractSavedData.Progress progress) {
        CargoContract contract = progress.contract;
        return contract == null || contract.status == CargoContract.Status.FAILED
                || contract.status == CargoContract.Status.COMPLETED && contract.rewardPaid;
    }

    static void tickPlayer(ServerPlayer player) {
        ContractSavedData data = ContractSavedData.get(player.server);
        ContractSavedData.Progress progress = data.players.get(player.getUUID());
        if (progress == null) {
            return;
        }
        CargoContract contract = progress.contract;
        if (contract != null && contract.status == CargoContract.Status.ACTIVE) {
            tickActive(player, data, progress);
            return;
        }
        if (player.tickCount % 20 != 0) {
            return;
        }
        payReward(player, data, contract);
        if (needsOffer(progress) && player.level() == player.server.overworld()
                && player.level().getGameTime() >= progress.nextSearch) {
            data.discovery.request(player.getUUID());
        }
    }

    static void tickActive(ServerPlayer player, ContractSavedData data, ContractSavedData.Progress progress) {
        CargoContract contract = progress.contract;
        if (contract.deadline >= 0) {
            if (expire(player.server, data, progress)) {
                return;
            }
            if (player.tickCount % 20 == 0) {
                if (contract.villageDestination) {
                    resolveVillageRecipient(player, data, contract);
                } else {
                    updateRecipient(player.server.overworld(), data, contract);
                }
            }
            ContractAmbushes.travel(player, data, contract);
        } else {
            if (contract.remaining > 0) {
                --contract.remaining;
                data.setDirty();
            }
            if (contract.remaining == 0) {
                fail(player.server, data, progress, "expired");
                return;
            }
        }
        if (contract.remaining == 6000 || contract.remaining == 1200 || contract.remaining == 200) {
            tell(player, "time_warning", CargoContract.formatTime(contract.remaining));
        }
        if (contract.remaining % 20 == 0) {
            sync(player, contract, false);
        }
    }

    static boolean expire(MinecraftServer server, ContractSavedData data, ContractSavedData.Progress progress) {
        CargoContract contract = progress.contract;
        if (contract == null || contract.status != CargoContract.Status.ACTIVE || contract.deadline < 0) {
            return false;
        }
        contract.updateClock(server.overworld().getGameTime());
        if (contract.remaining == 0) {
            fail(server, data, progress, "expired");
            return true;
        }
        return false;
    }

    static void resolveVillageRecipient(ServerPlayer player, ContractSavedData data, CargoContract contract) {
        ServerLevel level = player.serverLevel();
        if (level != player.server.overworld() || !ContractGenerator.withinVillageApproach(player, contract.destination)) {
            return;
        }
        if (contract.recipient != null && level.getEntity(contract.recipient) instanceof Villager current
                && isVillageRecipient(level, current, contract)) {
            return;
        }
        var replacement = level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(48, 24, 48),
                        villager -> isVillageRecipient(level, villager, contract))
                .stream().min(Comparator.<Villager, Boolean>comparing(villager ->
                                !contract.senderProfession.equals(ContractCargoCatalog.profession(villager)))
                        .thenComparing(villager -> !ContractCargoCatalog.supports(ContractCargoCatalog.profession(villager)))
                        .thenComparingDouble(player::distanceToSqr)).orElse(null);
        if (replacement != null) {
            setVillageRecipient(contract, replacement);
            data.setDirty();
            sync(player, contract, false);
        }
    }

    private static boolean isVillageRecipient(ServerLevel level, Villager villager, CargoContract contract) {
        return villager.level() == level && villager.isAlive() && !villager.isBaby()
                && contract.destination.equals(ContractVillageDirectory.villageOf(level, villager));
    }

    private static void setVillageRecipient(CargoContract contract, Villager villager) {
        contract.recipient = villager.getUUID();
        String profession = ContractCargoCatalog.profession(villager);
        contract.profession = ContractCargoCatalog.supports(profession) ? profession : "";
    }

    static void updateRecipient(ServerLevel level, ContractSavedData data, CargoContract contract) {
        if (contract.difficulty == null) {
            return;
        }
        if (level.getEntity(contract.recipient) instanceof Villager villager
                && (!villager.isAlive() || !ContractCargoCatalog.supports(ContractCargoCatalog.profession(villager))
                    || !contract.destination.equals(ContractVillageDirectory.villageOf(level, villager)))) {
            contract.recipientLost = true;
        }
        var known = data.villages.lookup(contract.recipient);
        if (!contract.recipientLost && known != null && !data.villages.available(level, known)) {
            contract.recipientLost = true;
            data.setDirty();
        }
        if (contract.recipientLost) {
            var replacement = data.villages.replacement(level, contract);
            if (replacement != null) {
                contract.recipient = replacement.id();
                contract.profession = replacement.profession();
                contract.recipientLost = false;
                data.setDirty();
                ServerPlayer owner = level.getServer().getPlayerList().getPlayer(contract.owner);
                if (owner != null) {
                    tell(owner, "replacement");
                    sync(owner, contract, false);
                }
            }
        }
    }

    static boolean cancel(ServerPlayer player) {
        ContractSavedData data = ContractSavedData.get(player.server);
        var progress = data.players.get(player.getUUID());
        if (progress != null && !expire(player.server, data, progress)
                && progress.contract != null && progress.contract.active()) {
            fail(player.server, data, progress, "cancelled");
            return true;
        }
        tell(player, "no_active");
        return false;
    }

    static void reportOrRetry(ServerPlayer player) {
        ContractSavedData data = ContractSavedData.get(player.server);
        ContractSavedData.Progress progress = data.players.get(player.getUUID());
        if (progress == null) {
            login(player);
            progress = data.players.get(player.getUUID());
        }
        expire(player.server, data, progress);
        CargoContract contract = progress.contract;
        if (contract != null && contract.active()) {
            tell(player, "destination", contract.destination.getX(), contract.destination.getZ());
            sync(player, contract, true);
            return;
        }
        if (!needsOffer(progress)) {
            if (contract.status == CargoContract.Status.OFFERED) {
                tell(player, "start_coords", contract.origin.getX(), contract.origin.getZ());
                sync(player, contract, false);
           } else {
                payReward(player, data, contract);
            }
            return;
        }
        if (player.level() != player.server.overworld()) {
            tell(player, "overworld");
            return;
        }
        if (player.level().getGameTime() < progress.nextSearch
                && (progress.village == null || ContractGenerator.withinVillageApproach(player, progress.village))) {
            tell(player, "searching");
            return;
        }
        if (progress.village != null && !ContractGenerator.withinVillageApproach(player, progress.village)) {
            progress.village = null;
            data.setDirty();
        }
        progress.nextSearch = 0;
        data.discovery.request(player.getUUID());
        tell(player, "searching");
    }

    public static int slotState(ServerPlayer player, Caterpillar mount, int segment) {
        if (!mount.canAccessContractSlot(player, segment)) {
            return SLOT_UNAVAILABLE;
        }
        if (validateSlot(mount, segment)) {
            return SLOT_LOADED;
        }
        CargoContract contract = getContract(player.server, player.getUUID());
        return contract != null && contract.active() && contract.berth == null ? SLOT_CAN_LOAD : SLOT_UNAVAILABLE;
    }

    static void reconcileMount(Caterpillar mount) {
        for (int segment = 0; segment < mount.bodyCapacity(); segment++) {
            validateSlot(mount, segment);
        }
        UUID owner = mount.getOwnerUUID();
        MinecraftServer server = mount.getServer();
        if (owner == null || server == null || !mount.isTame()) {
            return;
        }
        CargoContract contract = getContract(server, owner);
        if (contract != null && contract.active() && contract.berth != null
                && berth(mount, contract.berth.segment()).equals(contract.berth)
                && mount.getContractCargo(contract.berth.segment()).isEmpty()) {
            if (!mount.setContractCargo(contract.berth.segment(), SealedCargo.seal(contract))) {
                contract.berth = null;
                ContractSavedData.get(server).setDirty();
            }
        }
    }

    public static boolean load(ServerPlayer player, Caterpillar mount, int segment) {
        if (slotState(player, mount, segment) != SLOT_CAN_LOAD) {
            return false;
        }
        ContractSavedData data = ContractSavedData.get(player.server);
        CargoContract contract = data.players.get(player.getUUID()).contract;
        ItemStack manifest = SealedCargo.seal(contract);
        if (!mount.setContractCargo(segment, manifest)) {
            return false;
        }
        contract.berth = berth(mount, segment);
        data.setDirty();
        tell(player, "loaded");
        tell(player, "destination", contract.destination.getX(), contract.destination.getZ());
        sync(player, contract, false);
        return true;
    }

    public static boolean validateSlot(Caterpillar mount, int segment) {
        ItemStack stack = mount.getContractCargo(segment);
        if (stack.isEmpty()) {
            return false;
        }
        MinecraftServer server = mount.getServer();
        UUID owner = mount.getOwnerUUID();
        CargoContract contract = server == null || owner == null ? null : getContract(server, owner);
        if (contract != null && mount.isTame() && contract.active() && berth(mount, segment).equals(contract.berth)
                && SealedCargo.matches(stack, contract)) {
            return true;
        }
        mount.setContractCargo(segment, ItemStack.EMPTY);
        return false;
    }

    public static boolean activeAmbush(ServerLevel level, UUID owner, UUID id, UUID member) {
        if (level != level.getServer().overworld()) {
            return false;
        }
        CargoContract contract = getContract(level.getServer(), owner);
        return contract != null && contract.active() && contract.id.equals(id)
                && contract.ambush.activeGroupMembers().contains(member);
    }

    static CargoContract getContract(MinecraftServer server, UUID owner) {
        ContractSavedData.Progress progress = ContractSavedData.get(server).players.get(owner);
        if (progress == null) {
            return null;
        }
        CargoContract contract = progress.contract;
        if (contract != null) {
            contract.updateClock(server.overworld().getGameTime());
        }
        return contract;
    }

    static void actorRemoved(ServerLevel level, Entity entity) {
        ContractSavedData data = ContractSavedData.get(level.getServer());
        if (entity instanceof Caterpillar mount && mount.getOwnerUUID() != null) {
            ContractSavedData.Progress progress = data.players.get(mount.getOwnerUUID());
            if (progress != null && progress.contract != null && progress.contract.active()
                    && progress.contract.berth != null && progress.contract.berth.mount().equals(entity.getUUID())) {
                fail(level.getServer(), data, progress, "mount_lost");
            }
        } else if (entity instanceof Villager) {
            UUID removed = entity.getUUID();
            data.villages.remove(removed, data);
            for (ContractSavedData.Progress progress : data.players.values()) {
                CargoContract contract = progress.contract;
                if (contract == null) {
                    continue;
                }
                if (contract.status == CargoContract.Status.OFFERED
                        && (contract.sender.equals(removed) || removed.equals(contract.recipient))) {
                    progress.contract = null;
                    data.setDirty();
                    ServerPlayer owner = level.getServer().getPlayerList().getPlayer(contract.owner);
                    if (owner != null) {
                        sync(owner, null, false);
                    }
                } else if (contract.active() && removed.equals(contract.recipient)) {
                    if (contract.villageDestination) {
                        contract.recipient = null;
                        contract.profession = "";
                        data.setDirty();
                    } else if (contract.difficulty == null) {
                        fail(level.getServer(), data, progress, "recipient_lost");
                   } else {
                        contract.recipientLost = true;
                        data.setDirty();
                        updateRecipient(level, data, contract);
                    }
                }
            }
        }
    }

    static boolean accept(ContractSavedData data, CargoContract contract) {
        if (contract.status != CargoContract.Status.OFFERED) {
            return false;
        }
        contract.status = CargoContract.Status.ACTIVE;
        data.setDirty();
        return true;
    }

    static boolean deliver(ServerPlayer player, Entity recipient, ContractSavedData data, ContractSavedData.Progress progress) {
        if (expire(player.server, data, progress)) {
            return false;
        }
        CargoContract contract = progress.contract;
        if (contract == null || !contract.owner.equals(player.getUUID()) || !contract.active() || contract.rewardPaid
                || recipient.level() != player.level() || !validRecipient(player.server.overworld(), recipient, contract)) {
            return false;
        }
        return finishDelivery(player, recipient.position(), recipient instanceof Villager villager ? villager : null, data, progress);
    }

    static boolean matchesStation(ServerLevel level, CrystalNetworkData.Node node, CargoContract contract) {
        return contract != null && contract.active() && contract.villageDestination && node.activated()
                && node.dimension().equals(level.dimension()) && contract.destination.equals(node.village())
                && (contract.villageId == null || contract.villageId.equals(node.id())
                        && level.dimension().location().equals(contract.villageDimension));
    }

    static boolean deliverAtStation(ServerPlayer player, CrystalNetworkData.Node node, ContractSavedData data,
                                    ContractSavedData.Progress progress) {
        if (expire(player.server, data, progress) || !matchesStation(player.serverLevel(), node, progress.contract)
                || !player.getUUID().equals(progress.contract.owner)) return false;
        var level = player.serverLevel();
        var nearby = new net.minecraft.world.phys.AABB(node.beacon()).inflate(112, 64, 112);
        if (!level.getEntitiesOfClass(Villager.class, nearby, villager -> isVillageRecipient(level, villager, progress.contract)).isEmpty()) {
            tell(player, "station_use_villager");
            return false;
        }
        return finishDelivery(player, Vec3.atCenterOf(node.beacon()), null, data, progress);
    }

    private static boolean finishDelivery(ServerPlayer player, Vec3 location, Villager recipient,
                                          ContractSavedData data, ContractSavedData.Progress progress) {
        CargoContract contract = progress.contract;
        Caterpillar mount = findMount(player.server, contract.berth);
        if (mount == null || !mount.isAlive() || !player.getUUID().equals(mount.getOwnerUUID()) || player.level() != mount.level()
                || mount.distanceToSqr(location) > DELIVERY_RANGE * DELIVERY_RANGE
                || !validateSlot(mount, contract.berth.segment())) {
            tell(player, "bring_mount");
            return false;
        }
        if (contract.villageDestination && recipient != null) {
            setVillageRecipient(contract, recipient);
        }
        mount.setContractCargo(contract.berth.segment(), ItemStack.EMPTY);
        contract.berth = null;
        contract.status = CargoContract.Status.COMPLETED;
        progress.rememberVillage(ContractGenerator.destinationId(contract));
        contract.finishedAt = player.server.overworld().getGameTime();
        ContractAmbushes.finish(player.server.overworld(), contract);
        int featherChance = contract.featherChance();
        contract.featherPending = featherChance > 0 && player.getRandom().nextInt(100) < featherChance;
        progress.village = null;
        progress.nextSearch = player.level().getGameTime() + 200;
        data.setDirty();
        sync(player, contract, false);
        payReward(player, data, contract);
        return true;
    }

    private static boolean validRecipient(ServerLevel level, Entity entity, CargoContract contract) {
        if (contract.villageDestination) {
            return entity instanceof Villager villager
                    && (contract.villageDimension == null || level.dimension().location().equals(contract.villageDimension))
                    && isVillageRecipient(level, villager, contract);
        }
        if (contract.difficulty == null) {
            return contract.recipient.equals(entity.getUUID());
        }
        if (!(entity instanceof Villager villager) || !villager.isAlive() || villager.isBaby()
                || !ContractCargoCatalog.supports(ContractCargoCatalog.profession(villager))
                || !contract.destination.equals(ContractVillageDirectory.villageOf(level, villager))) {
            return false;
        }
        return contract.recipient.equals(entity.getUUID()) || contract.recipientLost
                || level.getEntity(contract.recipient) == null;
    }

    private static void fail(MinecraftServer server, ContractSavedData data, ContractSavedData.Progress progress, String reason) {
        CargoContract contract = progress.contract;
        contract.status = CargoContract.Status.FAILED;
        contract.finishedAt = server.overworld().getGameTime();
        contract.failureReason = reason;
        ContractAmbushes.finish(server.overworld(), contract);
        Caterpillar mount = findMount(server, contract.berth);
        if (mount != null && Objects.equals(mount.getOwnerUUID(), contract.owner)
                && SealedCargo.matches(mount.getContractCargo(contract.berth.segment()), contract)) {
            mount.setContractCargo(contract.berth.segment(), ItemStack.EMPTY);
        }
        contract.berth = null;
        progress.nextSearch = server.overworld().getGameTime() + 100;
        data.setDirty();
        ServerPlayer player = server.getPlayerList().getPlayer(contract.owner);
        if (player != null) {
            notifyFailure(player, data, contract, reason);
            sync(player, contract, false);
        }
    }

    private static void notifyFailure(ServerPlayer player, ContractSavedData data, CargoContract contract, String reason) {
        player.sendSystemMessage(Component.translatable("foom.contract." + reason).withStyle(ChatFormatting.RED));
        contract.failureNotified = true;
        data.setDirty();
    }

    private static CargoContract.Berth berth(Caterpillar mount, int segment) {
        return new CargoContract.Berth(mount.getUUID(), mount.level().dimension().location(), segment);
    }

    static Caterpillar findMount(MinecraftServer server, CargoContract.Berth berth) {
        if (berth == null) {
            return null;
        }
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, berth.dimension()));
        return level != null && level.getEntity(berth.mount()) instanceof Caterpillar mount ? mount : null;
    }

    private static void payReward(ServerPlayer player, ContractSavedData data, CargoContract contract) {
        if (contract == null || contract.status != CargoContract.Status.COMPLETED || contract.rewardPaid) {
            return;
        }
        if (!contract.emeraldPaid) {
            if (!giveReward(player, new ItemStack(Items.EMERALD, contract.reward))) {
                return;
            }
            contract.emeraldPaid = true;
            data.setDirty();
            player.sendSystemMessage(Component.translatable("foom.contract.completed", contract.reward)
                    .withStyle(ChatFormatting.GREEN));
        }
        if (contract.featherPending) {
            if (!giveReward(player, new ItemStack(FoomEconomy.AETHER_FEATHER.get()))) {
                return;
            }
            contract.featherPending = false;
            player.sendSystemMessage(Component.translatable("foom.contract.aether_feather_reward")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        contract.rewardPaid = true;
        data.setDirty();
    }

    private static boolean giveReward(ServerPlayer player, ItemStack reward) {
        int slot = player.getInventory().getFreeSlot();
        if (slot >= 0 && player.getInventory().add(slot, reward)) {
            return true;
        }
        ItemEntity drop = new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), reward);
        drop.setDefaultPickUpDelay();
        drop.setTarget(player.getUUID());
        return player.level().addFreshEntity(drop);
    }

    static void sync(ServerPlayer player, CargoContract contract, boolean open) {
        ContractNetwork.sync(player, contract, open);
    }

    public static void tell(Player player, String message, Object... args) {
        player.sendSystemMessage(Component.literal("[FOOM] ").withStyle(ChatFormatting.LIGHT_PURPLE)
                .append(Component.translatable("foom.contract." + message, args)
                        .withStyle(message.equals("bring_mount") ? ChatFormatting.YELLOW : ChatFormatting.WHITE)));
    }
}
