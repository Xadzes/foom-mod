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
    final UUID recipient;
    final BlockPos origin;
    final BlockPos destination;
    final Goods goods;
    final String profession;
    final int volume;
    final int reward;
    int remaining = DELIVERY_TICKS;
    Status status = Status.OFFERED;
    Berth berth;
    boolean rewardPaid;
    boolean emeraldPaid;
    boolean featherPending;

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
        if (reward >= 40) {
            return 35;
        }
        return reward >= 28 ? 15 : 0;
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
        tag.putUUID("Recipient", recipient);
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
        if (berth != null) {
            tag.put("Berth", berth.save());
        }
        return tag;
    }

    static CargoContract load(CompoundTag tag) {
        CargoContract contract = new CargoContract(tag.getUUID("Id"), tag.getUUID("Owner"),
                tag.getUUID("Sender"), tag.getUUID("Recipient"), BlockPos.of(tag.getLong("Origin")),
                BlockPos.of(tag.getLong("Destination")), Goods.valueOf(tag.getString("Goods")),
                tag.getString("Profession"), Mth.clamp(tag.getInt("Volume"), 5, 30),
                Mth.clamp(tag.getInt("Reward"), 1, 64));
        contract.remaining = Mth.clamp(tag.getInt("Remaining"), 0, DELIVERY_TICKS);
        contract.status = Status.valueOf(tag.getString("Status"));
        contract.rewardPaid = tag.getBoolean("RewardPaid");
        contract.emeraldPaid = contract.rewardPaid || tag.getBoolean("EmeraldPaid");
        contract.featherPending = !contract.rewardPaid && tag.getBoolean("FeatherPending");
        if (tag.contains("Berth")) {
            contract.berth = Berth.load(tag.getCompound("Berth"));
        }
        return contract;
    }
}
