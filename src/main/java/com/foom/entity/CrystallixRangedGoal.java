package com.foom.entity;

import java.util.EnumSet;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;

final class CrystallixRangedGoal extends Goal {
    static final double MIN_RANGE = 8.0;
    static final double MAX_RANGE = 12.0;
    private static final int REPATH_INTERVAL = 10;
    private final Crystallix mob;
    private int repath;

    CrystallixRangedGoal(Crystallix mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return mob.getVariant() == CrystallixVariant.RANGED && mob.isCombatTarget(mob.getTarget());
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
        repath = 0;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (!mob.isCombatTarget(target)) {
            return;
        }
        mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
        double distance = mob.distanceToSqr(target);
        boolean visible = mob.getSensing().hasLineOfSight(target);
        if (visible && distance >= MIN_RANGE * MIN_RANGE && distance <= MAX_RANGE * MAX_RANGE) {
            mob.getNavigation().stop();
            mob.tryShoot(target);
            repath = 0;
        } else if (--repath <= 0) {
            repath = REPATH_INTERVAL;
            if (distance < MIN_RANGE * MIN_RANGE) {
                var retreat = DefaultRandomPos.getPosAway(mob, 8, 3, target.position());
                if (retreat != null) {
                    mob.getNavigation().moveTo(retreat.x, retreat.y, retreat.z, 1.0);
                    return;
                }
            }
            if (!visible || distance > MAX_RANGE * MAX_RANGE) {
                mob.getNavigation().moveTo(target, 1.0);
            }
        }
    }
}
