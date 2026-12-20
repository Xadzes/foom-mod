package com.foom.caravan;

import com.foom.FoomSounds.Voice;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import com.foom.entity.Caterpillar;
import com.foom.entity.NpcFoomRider;
import com.foom.economy.CaravanGoods;
import com.foom.economy.CaravanStock;
import com.foom.menu.TradeMenu;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class CaravanTrader extends Villager implements NpcFoomRider {
    @Nullable Vec3 waypoint;
    final CaravanStock stock = new CaravanStock();
    @Nullable private ServerPlayer customer;

    public CaravanTrader(EntityType<? extends Villager> type, Level level) {
        super(type, level);
        setNoAi(true);
        setPersistenceRequired();
    }

    @Override
    public boolean canControlFoom(Caterpillar mount) {
        return getUUID().equals(mount.getOwnerUUID());
    }

    @Override
    public boolean canOperateFoomWeapons(Caterpillar mount) {
        return canControlFoom(mount) && !trading();
    }

    @Override
    @Nullable
    public Vec3 foomWaypoint(Caterpillar mount) { return waypoint; }

    @Override public void rideTick() {
        super.rideTick();
        NpcFoomRider.faceRoute(this, customer);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!canTrade(player)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer serverPlayer && !trading()
                && TradeMenu.openCaravan(serverPlayer, stock, this::canTrade)) {
            customer = serverPlayer;
            if (tickCount >= nextGreeting) {
                nextGreeting = tickCount + 60;
                playSound(voice().action.get(), .62F, getVoicePitch());
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    private Voice voice() { return Voice.TRADER; }
    @Override protected SoundEvent getAmbientSound() { return voice().ambient.get(); }
    @Override public int getAmbientSoundInterval() { return 240; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return voice().hurt.get(); }
    @Override protected SoundEvent getDeathSound() { return voice().death.get(); }

    private int nextGreeting;

    private boolean canTrade(Player player) {
        return isAlive() && player.level() == level() && distanceToSqr(player) <= 36
                && player.hasLineOfSight(this) && hurtTime == 0
                && getVehicle() instanceof Caterpillar mount && mount.isAlive();
    }

    boolean trading() {
        if (customer == null) return false;
        if (customer.containerMenu instanceof TradeMenu menu && menu.tradesWith(stock) && menu.stillValid(customer)) return true;
        customer = null;
        return false;
    }

    void closeCaravanTrade() {
        if (trading()) customer.closeContainer();
        customer = null;
    }

    void restock(ServerLevel level, CaravanGoods.Settings settings) {
        stock.replace(settings.generate(level, random));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.put("FoomAssortment", stock.save(registryAccess()));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        stock.load(tag.getList("FoomAssortment", Tag.TAG_COMPOUND), registryAccess());
    }
}
