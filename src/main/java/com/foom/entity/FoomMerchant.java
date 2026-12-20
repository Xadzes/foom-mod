package com.foom.entity;

import com.foom.Foom;
import com.foom.economy.TradePurchase;
import com.foom.entity.CaterpillarGenome.*;
import java.util.EnumMap;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

public final class FoomMerchant extends PathfinderMob {
    private static final String SELLER = "FoomSeller";
    private static final String CHOICE = "FoomPurchase";
    private static final int[] PRICE = {0, 50, 150, 300};
    private static final ChatFormatting[] COLOR = {ChatFormatting.WHITE, ChatFormatting.WHITE,
            ChatFormatting.AQUA, ChatFormatting.LIGHT_PURPLE};

    public FoomMerchant(EntityType<? extends FoomMerchant> type, Level level) {
        super(type, level);
        setNoAi(true);
        setPersistenceRequired();
        setInvulnerable(true);
        setCustomName(Component.translatable("entity.foom.foom_merchant"));
        setCustomNameVisible(true);
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide && tickCount % 4 == 0) {
            level().addParticle(net.minecraft.core.particles.ParticleTypes.WITCH,
                    getX() - .94, getY()+1.03, getZ()-.38, .01, .05, -.01);
            if (tickCount % 40 < 12) level().addParticle(net.minecraft.core.particles.ParticleTypes.DRAGON_BREATH,
                    getX(), getY()+1.8, getZ()-.77, .01, -.02, -.04);
        }
    }

    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeLeashed() { return false; }
    @Override public void travel(Vec3 input) { setDeltaMovement(Vec3.ZERO); }

    private static Component label(int tier) {
        return Component.translatable("foom.stall." + tier, PRICE[tier]).withStyle(COLOR[tier]);
    }

    public static void stock(WorldGenLevel world, BlockPos pos, UUID merchant, int tier) {
        var pet = Foom.CATERPILLAR.get().create(world.getLevel());
        if (pet == null) return;
        var random = pet.getRandom();
        var genes = CaterpillarGenome.randomNatural(random, false);
        var selected = new EnumMap<MutationSlot, Organ>(MutationSlot.class);
        for (var slot : MutationSlot.values()) {
            if (selected.size() >= tier - 1) break;
            var organ = CaterpillarGenome.randomMutation(Form.LAND, genes.element(), slot, selected, random);
            if (organ != null) selected.put(slot, organ);
        }
        pet.setGenome(new CaterpillarGenome(genes.element(), Lineage.COMMON, genes.bodyGene(), Form.LAND,
                selected, genes.scale(), genes.pattern(), genes.glowColor(), genes.eyeColor()));
        pet.setAppearance(CaterpillarVariant.random(random, genes.element()), CaterpillarAppearance.randomTraits(random));
        pet.setEyeShape(CaterpillarEyeShape.random(random));
        pet.setSegmentCounts(Caterpillar.MIN_BODY_SEGMENTS, tier + 2);
        pet.setHealth(pet.getMaxHealth());
        pet.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 180, 0);
        pet.setYBodyRot(180);
        pet.setYHeadRot(180);
        pet.initializeHerdPose();
        pet.setPersistenceRequired();
        pet.setInvulnerable(true);
        pet.setNoAi(true);
        pet.setSaleTier(tier);
        pet.getPersistentData().putUUID(SELLER, merchant);
        pet.setCustomName(label(tier));
        pet.setCustomNameVisible(true);
        world.addFreshEntity(pet);
    }

    static InteractionResult select(Caterpillar pet, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer buyer && hand == InteractionHand.MAIN_HAND && !buyer.isSpectator()
                && pet.saleTier() <= 3 && pet.distanceToSqr(buyer) <= 144 && !pet.isTame()) {
            var choice = new net.minecraft.nbt.CompoundTag();
            choice.putUUID("Pet", pet.getUUID());
            choice.putLong("Until", buyer.level().getGameTime() + 600);
            buyer.getPersistentData().put(CHOICE, choice);
            buyer.displayClientMessage(Component.translatable("foom.stall.confirm", label(pet.saleTier())), false);
        }
        return InteractionResult.sidedSuccess(pet.level().isClientSide());
    }

    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer buyer && hand == InteractionHand.MAIN_HAND && !buyer.isSpectator()
                && distanceToSqr(buyer) <= 36 && isAlive()) {
            var choice = buyer.getPersistentData().getCompound(CHOICE);
            buyer.getPersistentData().remove(CHOICE);
            var level = (ServerLevel) level();
            if (!choice.hasUUID("Pet") || choice.getLong("Until") < level.getGameTime()
                    || !(level.getEntity(choice.getUUID("Pet")) instanceof Caterpillar pet)
                    || !pet.isAlive() || pet.isTame() || pet.saleTier() < 1 || pet.saleTier() > 3
                    || !pet.getPersistentData().hasUUID(SELLER) || !getUUID().equals(pet.getPersistentData().getUUID(SELLER))
                    || distanceToSqr(pet) > 144) {
                buyer.displayClientMessage(Component.translatable("foom.stall.choose"), false);
            } else {
                int price = PRICE[pet.saleTier()];
                if (TradePurchase.balance(buyer.getInventory()) < price) {
                    buyer.displayClientMessage(Component.translatable("foom.stall.short", price), true);
                } else if (!EventHooks.onAnimalTame(pet, buyer) && !pet.isTame() && pet.isAlive()
                        && TradePurchase.pay(buyer.getInventory(), price)) {
                    pet.setSaleTier(0);
                    pet.getPersistentData().remove(SELLER);
                    pet.setCustomNameVisible(false);
                    pet.setCustomName(null);
                    pet.setNoAi(false);
                    pet.setInvulnerable(false);
                    pet.tame(buyer);
                    FoomCompanions.tamed(buyer, pet);
                    level.broadcastEntityEvent(pet, (byte) 7);
                    buyer.displayClientMessage(Component.translatable("foom.stall.sold", price), false);
                }
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide());
    }
}
