package com.foom.entity;

import com.foom.FoomSounds.Voice;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Transient physical worker. The road owns its identity and position across chunk unloads. */
public final class RoadBuilder extends PathfinderMob {
    public static final byte WORK = 68;
    public int workTicks;

    public RoadBuilder(EntityType<? extends RoadBuilder> type, Level level) {
        super(type, level);
        setCustomName(Component.literal("Зодчий"));
        setNoAi(true);
        setNoGravity(true);
        setPersistenceRequired();
        noPhysics = true;
        setHealth(getMaxHealth());
    }

    private Voice voice() { return Voice.BUILDER; }
    @Override protected SoundEvent getAmbientSound() { return voice().ambient.get(); }
    @Override public int getAmbientSoundInterval() { return 340; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return voice().hurt.get(); }
    @Override protected SoundEvent getDeathSound() { return voice().death.get(); }

    private int nextWork;

    public void work() {
        if (tickCount < nextWork || level().isClientSide) return;
        nextWork = tickCount + 10;
        level().broadcastEntityEvent(this, WORK);
        playSound(voice().action.get(), .32F, .96F + random.nextFloat() * .08F);
    }

    @Override public void handleEntityEvent(byte event) {
        if (event == WORK) workTicks = 10;
        else super.handleEntityEvent(event);
    }

    @Override public void tick() {
        super.tick();
        if (workTicks > 0) workTicks--;
    }

    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeLeashed() { return false; }
    @Override public InteractionResult interactAt(Player player, Vec3 pos, InteractionHand hand) { return InteractionResult.FAIL; }
    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) { return InteractionResult.FAIL; }
    @Override public void travel(Vec3 input) { setDeltaMovement(Vec3.ZERO); }
}
