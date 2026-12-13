package com.foom.entity;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

final class CaterpillarStamina {
    static final int MAX = 100;
    static final int JUMP_COST = 25;
    static final int SPRINTING = 128;
    static final int EXHAUSTED = 256;
    private static final int SCALE = 400;
    private static final int RECOVERY_DELAY = 60;
    private static final int RESTART = 20 * SCALE;
    private final Caterpillar mount;
    private int points = MAX * SCALE;
    private long recoverAt;
    private long nextLoadCheck;
    private int loadPercent = 100;
    private Player sprintRider;
    private boolean exhausted;
    private boolean sprinting;
    private Vec3 lastPosition;
    private float oldRun, run;

    CaterpillarStamina(Caterpillar mount) { this.mount = mount; }

    void request(Player rider, boolean active) {
        if (mount.getControllingPassenger() == rider && !rider.isSpectator() && mount.isAlive()) {
            sprintRider = active ? rider : null;
        }
    }

    void clearRequest() { sprintRider = null; }

    boolean canSprint(Player rider) {
        return rider == sprintRider && rider == mount.getControllingPassenger() && rider.zza > 0.01F
                && mount.onGround() && !mount.isInLiquid() && !mount.abilities().springMotion()
                && !mount.equipment().hasUpgrade(com.foom.item.FoomUpgradeItem.Upgrade.ICARUS_WINGS)
                && !mount.abilities().preparingJump() && (mount.level().isClientSide()
                        ? !mount.isExhausted() : points > 0 && !exhausted);
    }

    boolean canPayJump() {
        return mount.level().isClientSide() ? mount.stamina() >= JUMP_COST && !mount.isExhausted()
                : points >= JUMP_COST * SCALE && !exhausted;
    }

    boolean canSpend(int cost) { return !exhausted && points >= cost * SCALE; }

    void pay(ServerLevel level, int cost) {
        spend(level, cost * SCALE);
        publish();
    }

    void payJump(ServerLevel level) {
        spend(level, JUMP_COST * SCALE);
        sprinting = false;
        publish();
    }

    void tick(ServerLevel level) {
        Vec3 position = mount.position();
        boolean walking = lastPosition != null && position.subtract(lastPosition).horizontalDistanceSqr() > 0.0004;
        lastPosition = position;
        var rider = mount.getControllingPassenger();
        if (rider != sprintRider) clearRequest();
        boolean running = walking && rider instanceof Player player && canSprint(player);
        advance(level, running, walking, mount.habit() == CaterpillarHabits.Action.SLEEP);
        tickVisuals();
    }

    void tickVisuals() {
        oldRun = run;
        run = Mth.approach(run, mount.isFoomSprinting() ? 1 : 0, 0.18F);
    }

    float runAmount(float partial) { return Mth.lerp(partial, oldRun, run); }

    void advance(ServerLevel level, boolean running, boolean walking, boolean sleeping) {
        long now = level.getGameTime();
        boolean before = sprinting;
        boolean wasExhausted = exhausted;
        if (running && points > 0 && !exhausted) {
            if (!before || now >= nextLoadCheck) {
                loadPercent = mount.equipment().sprintLoadPercent();
                nextLoadCheck = now + 10;
            }
            int drain = CaterpillarStats.sprintDrainPerSecond(mount.genome()) * SCALE / 20;
            spend(level, drain * loadPercent / 100);
            sprinting = !exhausted;
            if (sprinting && walking && (now + mount.getId()) % 5 == 0) dust(level);
        } else {
            sprinting = false;
            if (now >= recoverAt && points < MAX * SCALE) {
                int rate = sleeping ? 10 : walking ? 2 : 5;
                points = Math.min(MAX * SCALE, points + rate * SCALE / 20);
                if (points >= RESTART) exhausted = false;
            }
        }
        if (before != sprinting || wasExhausted != exhausted || (now + mount.getId()) % 5 == 0) publish();
    }

    private void spend(ServerLevel level, int amount) {
        points = Math.max(0, points - amount);
        recoverAt = level.getGameTime() + RECOVERY_DELAY;
        if (points == 0 && !exhausted) {
            exhausted = true;
            mount.setExhaustedAt(level.getGameTime());
            mount.playSound(SoundEvents.POLAR_BEAR_AMBIENT, 0.26F, 1.14F);
        }
    }

    private void dust(ServerLevel level) {
        var state = mount.getBlockStateOn();
        if (!mount.onGround() || mount.isInLiquid() || state.isAir()) return;
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), mount.getX(), mount.getY() + 0.08,
                mount.getZ(), 3, 0.48, 0.03, 0.32, 0.05);
    }

    private void publish() {
        int displayed = points / SCALE;
        mount.setStaminaState(displayed | (sprinting ? SPRINTING : 0) | (exhausted ? EXHAUSTED : 0));
    }

    void save(CompoundTag tag) {
        tag.putInt("StaminaUnits", points);
        tag.putBoolean("StaminaExhausted", exhausted);
        tag.putInt("StaminaRecovery", (int) Mth.clamp(recoverAt - mount.level().getGameTime(), 0L, RECOVERY_DELAY));
    }

    void load(CompoundTag tag) {
        points = tag.contains("StaminaUnits") ? Mth.clamp(tag.getInt("StaminaUnits"), 0, MAX * SCALE) : MAX * SCALE;
        exhausted = points < RESTART && (points == 0 || tag.getBoolean("StaminaExhausted"));
        recoverAt = mount.level().getGameTime() + Mth.clamp(tag.getInt("StaminaRecovery"), 0, RECOVERY_DELAY);
        sprinting = false;
        lastPosition = null;
        clearRequest();
        mount.setExhaustedAt(-1);
        publish();
    }
}
