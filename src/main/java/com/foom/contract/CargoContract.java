package com.foom.contract;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.npc.VillagerProfession;

public final class CargoContract {
    public static final int DELIVERY_TICKS = 24_000;

    public enum Goods {
        IRON(VillagerProfession.TOOLSMITH, VillagerProfession.ARMORER),
        WHEAT(VillagerProfession.FARMER),
        PAPER(VillagerProfession.LIBRARIAN),
        COAL(VillagerProfession.WEAPONSMITH),
        LOGS(VillagerProfession.FLETCHER);

        private final VillagerProfession[] professions;

        Goods(VillagerProfession... professions) {
            this.professions = professions;
        }

        boolean accepts(VillagerProfession profession) {
            for (VillagerProfession candidate : professions) {
                if (candidate == profession) {
                    return true;
                }
            }
            return false;
        }

        public Component title() {
            return Component.translatable("foom.contract.title." + name().toLowerCase(java.util.Locale.ROOT));
        }

        public Component description() {
            return Component.translatable("foom.contract.goods." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    public enum Status {
        OFFERED, ACTIVE, FAILED, COMPLETED
    }

    public record Berth(UUID mount, ResourceLocation dimension, int segment) {
        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("Mount", mount);
            tag.putString("Dimension", dimension.toString());
            tag.putInt("Segment", segment);
            return tag;
        }

        static Berth load(CompoundTag tag) {
            return new Berth(tag.getUUID("Mount"), ResourceLocation.parse(tag.getString("Dimension")), tag.getInt("Segment"));
        }
    }

    final UUID id;
    final UUID owner;
    final UUID sender;
    UUID recipient;
    final BlockPos origin;
    final BlockPos destination;
    final Goods goods;
    String profession;
    final int volume;
    final int reward;
    int remaining = DELIVERY_TICKS;
    Status status = Status.OFFERED;
    Berth berth;
    boolean rewardPaid;
    boolean emeraldPaid; // Legacy save flag for the main reward, now paid in Foom Coin.
    boolean featherPending;
    ContractDifficulty difficulty;
    String cargoId = "";
    String senderProfession = "";
    long acceptedAt = -1;
    long finishedAt = -1;
    long deadline = -1;
    boolean recipientLost;
    boolean villageDestination;
    UUID villageId;
    ResourceLocation villageDimension;
    boolean failureNotified;
    String failureReason = "expired";
    ContractAmbushState ambush = ContractAmbushState.EMPTY;
    transient net.minecraft.world.phys.Vec3 travelSample;
    transient long travelSampleTick;

    CargoContract(UUID id, UUID owner, UUID sender, UUID recipient, BlockPos origin, BlockPos destination,
                  Goods goods, String profession, int volume, int reward) {
        this.id = id;
        this.owner = owner;
        this.sender = sender;
        this.recipient = recipient;
        this.origin = origin;
        this.destination = destination;
        this.goods = goods;
        this.profession = profession;
        this.volume = volume;
        this.reward = reward;
    }

    static int rewardFor(int volume, BlockPos origin, BlockPos destination) {
        double distance = Math.hypot((double) origin.getX() - destination.getX(), (double) origin.getZ() - destination.getZ());
        return Mth.clamp(4 + volume + (int) (distance / 128), 1, 64);
    }

    int featherChance() {
        if (difficulty != null) {
            return difficulty.featherChancePercent;
        }
        if (reward >= 40) {
            return 35;
        }
        return reward >= 28 ? 15 : 0;
    }

    double distance() {
        return Math.sqrt(VillageSearch.distanceSquared(origin, destination));
    }

    void updateClock(long now) {
        if (deadline >= 0 && status == Status.ACTIVE) {
            remaining = (int) Math.min(difficulty.deliveryTicks(), Math.max(0L, deadline - now));
        }
    }

    public static String formatTime(int ticks) {
        int seconds = (ticks + 19) / 20;
        return String.format(java.util.Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }

    boolean active() {
        return status == Status.ACTIVE && remaining > 0;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", id);
        tag.putUUID("Owner", owner);
        tag.putUUID("Sender", sender);
        if (recipient != null) {
            tag.putUUID("Recipient", recipient);
        }
        tag.putLong("Origin", origin.asLong());
        tag.putLong("Destination", destination.asLong());
        tag.putString("Goods", goods.name());
        tag.putString("Profession", profession);
        tag.putInt("Volume", volume);
        tag.putInt("Reward", reward);
        tag.putInt("Remaining", remaining);
        tag.putString("Status", status.name());
        tag.putBoolean("RewardPaid", rewardPaid);
        tag.putBoolean("EmeraldPaid", emeraldPaid);
        tag.putBoolean("FeatherPending", featherPending);
        if (difficulty != null) {
            tag.putString("Difficulty", difficulty.name());
            tag.putString("CargoId", cargoId);
            tag.putString("SenderProfession", senderProfession);
            tag.putLong("AcceptedAt", acceptedAt);
            tag.putLong("FinishedAt", finishedAt);
            tag.putLong("Deadline", deadline);
            tag.putBoolean("RecipientLost", recipientLost);
            tag.putBoolean("VillageDestination", villageDestination);
            if (villageId != null && villageDimension != null) {
                tag.putUUID("VillageId", villageId);
                tag.putString("VillageDimension", villageDimension.toString());
            }
            tag.putBoolean("FailureNotified", failureNotified);
            tag.putString("FailureReason", failureReason);
            tag.put("Ambush", ambush.save());
        }
        if (berth != null) {
            tag.put("Berth", berth.save());
        }
        return tag;
    }

    static CargoContract load(CompoundTag tag) {
        boolean villageDestination = tag.getBoolean("VillageDestination");
        UUID recipient = villageDestination && !tag.hasUUID("Recipient") ? null : tag.getUUID("Recipient");
        BlockPos origin = BlockPos.of(tag.getLong("Origin"));
        BlockPos destination = BlockPos.of(tag.getLong("Destination"));
        Status status = Status.valueOf(tag.getString("Status"));
        ContractDifficulty difficulty = ContractDifficulty.read(tag.getString("Difficulty"));
        int reward = status == Status.OFFERED && difficulty != null
                ? difficulty.rewardAt(Math.sqrt(VillageSearch.distanceSquared(origin, destination)))
                : Mth.clamp(tag.getInt("Reward"), 1, 64);
        CargoContract contract = new CargoContract(tag.getUUID("Id"), tag.getUUID("Owner"),
                tag.getUUID("Sender"), recipient, origin, destination, Goods.valueOf(tag.getString("Goods")),
                tag.getString("Profession"), Mth.clamp(tag.getInt("Volume"), 5, 30), reward);
        contract.difficulty = difficulty;
        if (villageDestination && contract.difficulty == null) {
            throw new IllegalArgumentException("A village delivery requires a difficulty");
        }
        contract.villageDestination = villageDestination;
        if (tag.hasUUID("VillageId")) {
            contract.villageId = tag.getUUID("VillageId");
            contract.villageDimension = ResourceLocation.tryParse(tag.getString("VillageDimension"));
        }
        if (contract.difficulty != null) {
            contract.cargoId = tag.getString("CargoId");
            contract.senderProfession = tag.getString("SenderProfession");
            contract.acceptedAt = tag.contains("AcceptedAt") ? tag.getLong("AcceptedAt") : -1;
            contract.finishedAt = tag.contains("FinishedAt") ? tag.getLong("FinishedAt") : -1;
            contract.deadline = tag.contains("Deadline") ? tag.getLong("Deadline") : -1;
            contract.recipientLost = tag.getBoolean("RecipientLost");
            contract.failureNotified = tag.getBoolean("FailureNotified");
            if (tag.contains("FailureReason")) {
                contract.failureReason = tag.getString("FailureReason");
            }
            contract.ambush = ContractAmbushState.load(tag.getCompound("Ambush"));
        }
        contract.remaining = Mth.clamp(tag.getInt("Remaining"), 0,
                contract.difficulty == null ? DELIVERY_TICKS : contract.difficulty.deliveryTicks());
        contract.status = status;
        contract.rewardPaid = tag.getBoolean("RewardPaid");
        contract.emeraldPaid = contract.rewardPaid || tag.getBoolean("EmeraldPaid");
        contract.featherPending = !contract.rewardPaid && tag.getBoolean("FeatherPending");
        if (tag.contains("Berth")) {
            contract.berth = Berth.load(tag.getCompound("Berth"));
        }
        return contract;
    }
}
