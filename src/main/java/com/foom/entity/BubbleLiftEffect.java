package com.foom.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class BubbleLiftEffect extends MobEffect {
    public BubbleLiftEffect() {
        super(MobEffectCategory.HARMFUL, 0x66F1FF);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return true;
    }

    @Override
    public boolean applyEffectTick(LivingEntity target, int amplifier) {
        if (!ElementalTurretAttacks.canLift(target)) return false;
        if (target.level() instanceof ServerLevel level) {
            Vec3 motion = target.getDeltaMovement();
            target.setDeltaMovement(motion.x * 0.8, 0.13, motion.z * 0.8);
            target.resetFallDistance();
            if (target.tickCount % 4 == 0) {
                ElementalTurretAttacks.bubbleParticles(level, target.getBoundingBox().getCenter(),
                        Math.max(0.38, target.getBbHeight() * 0.6));
            }
        }
        return true;
    }
}
