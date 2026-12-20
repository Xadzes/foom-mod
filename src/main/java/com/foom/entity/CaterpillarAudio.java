package com.foom.entity;

import com.foom.FoomSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;

import net.minecraft.world.phys.Vec3;

final class CaterpillarAudio {
    private static final int MIN_AMBIENT_INTERVAL = 15 * 20;
    private static final int MAX_AMBIENT_INTERVAL = 35 * 20;
    private static final int MIN_STEP_INTERVAL = 12;

    private long nextAmbientSoundTime;
    private long lastPurrTime = -100;
    private long nextStepSoundTime;
    private Vec3 movementStart = Vec3.ZERO;
    private boolean groundedAtMovementStart;

    void beforeMove(Vec3 position, boolean grounded) {
        movementStart = position;
        groundedAtMovementStart = grounded;
    }

    void playStep(Caterpillar mount) {
        long now = mount.level().getGameTime();
        if (!mount.level().isClientSide() && mount.isAlive() && groundedAtMovementStart
                && mount.onGround() && !mount.isInLiquid()
                && mount.position().subtract(movementStart).horizontalDistanceSqr() > 1.0E-6
                && now >= nextStepSoundTime) {
            nextStepSoundTime = now + MIN_STEP_INTERVAL;
            mount.playCaterpillarSound(FoomSounds.STEP.get(), 0.32F);
        }
    }

    void tickAmbient(Caterpillar mount, long now) {
        if (now >= nextAmbientSoundTime && mount.isAlive() && mount.habit() != CaterpillarHabits.Action.SLEEP && mount.habit().voiceTick < 0) {
            boolean wasScheduled = nextAmbientSoundTime != 0;
            nextAmbientSoundTime = now + mount.getRandom().nextIntBetweenInclusive(MIN_AMBIENT_INTERVAL, MAX_AMBIENT_INTERVAL);
            if (wasScheduled) {
                mount.playCaterpillarSound(mount instanceof BoneGuardianFoom ? FoomSounds.Voice.GUARDIAN.ambient.get() : FoomSounds.AMBIENT.get(), 0.38F);
            }
        }
    }

    void delayAmbient(long now) {
        nextAmbientSoundTime = Math.max(nextAmbientSoundTime, now + MIN_AMBIENT_INTERVAL);
    }

    void playPurr(Caterpillar mount) {
        long now = mount.level().getGameTime();
        if (now - lastPurrTime < 55) return;
        if (mount.level().getEntitiesOfClass(Caterpillar.class, mount.getBoundingBox().inflate(7),
                other -> other != mount && now - other.audio().lastPurrTime < 35).isEmpty()) {
            lastPurrTime = now;
            mount.playSound(FoomSounds.PURR.get(), 0.22F, FoomGesture.voice(mount));
        }
    }

    static float voicePitch(Caterpillar mount) {
        float lengthPitch = 1.0F + (4 - mount.getSegmentCount()) * 0.12F;
        return lengthPitch * (0.96F + mount.getRandom().nextFloat() * 0.08F);
    }

    static void play(Caterpillar mount, SoundEvent sound, float volume) {
        if (mount.level() instanceof ServerLevel serverLevel && !mount.isSilent()) {
            serverLevel.playSound(null, mount, sound, mount.getSoundSource(), volume, mount.getVoicePitch());
        }
    }
}
